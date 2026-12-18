
// Copyright 2026 Schibsted Marketplaces Products & Technology As
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and

package com.schibsted.spt.data.jslt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicIntegerArray;
import com.schibsted.spt.data.jslt.impl.NodeUtils;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * A {@link CoverageListener} that remembers which points were declared
 * and which were hit, and reports what was missed. Use one instance
 * for all the expressions of a test run, compiled and applied from any
 * number of threads (equal points, like those of a module imported by
 * several expressions, count once; give each main expression its own
 * source name), and read the result after the threads that applied
 * them are done.
 *
 * <pre>
 * Coverage coverage = new Coverage();
 * Expression e = new Parser(reader).withSource("order.jslt")
 *   .withCoverageListener(coverage).compile();
 * e.apply(input);
 * System.out.println(coverage.report());
 * </pre>
 */
public class Coverage implements CoverageListener {
  private final List<CoveragePoint> points = new ArrayList();
  private final Map<CoveragePoint, Integer> ids = new HashMap();
  // chunks are never reallocated, so a hit cannot be lost while another thread declares points (compiles)
  private static final int CHUNK = 1024;
  private volatile AtomicIntegerArray[] hits = new AtomicIntegerArray[0];
  private final Map<String, Set<String>> imports = new TreeMap();

  public synchronized int declare(CoveragePoint point) {
    Integer id = ids.get(point);
    if (id == null) {
      id = points.size();
      points.add(point);
      ids.put(point, id);
      if (id / CHUNK == hits.length) {
        AtomicIntegerArray[] grown = Arrays.copyOf(hits, hits.length + 1);
        grown[hits.length] = new AtomicIntegerArray(CHUNK);
        hits = grown;
      }
    }
    return id;
  }

  public void hit(int point) {
    AtomicIntegerArray chunk = hits[point / CHUNK];
    // read first: a hot point is hit by every thread, and writing it every time bounces the cache line between cores
    if (chunk.getPlain(point % CHUNK) == 0)
      chunk.lazySet(point % CHUNK, 1);
  }

  private boolean isHit(int point) {
    return hits[point / CHUNK].get(point % CHUNK) != 0;
  }

  public synchronized void imported(String parent, String child) {
    imports.computeIfAbsent(String.valueOf(parent), k -> new TreeSet()).add(child);
  }

  // direct imports per source, named as in the import statements
  public synchronized Map<String, Set<String>> getImports() {
    Map<String, Set<String>> copy = new TreeMap();
    imports.forEach((k, v) -> copy.put(k, Collections.unmodifiableSet(new TreeSet(v))));
    return Collections.unmodifiableMap(copy);
  }

  /**
   * All the points that were declared, in declaration order.
   */
  public synchronized List<CoveragePoint> getPoints() {
    return new ArrayList(points);
  }

  /**
   * The declared points that were never evaluated.
   */
  public synchronized List<CoveragePoint> getUncovered() {
    List<CoveragePoint> missed = new ArrayList();
    for (int ix = 0; ix < points.size(); ix++)
      if (!isHit(ix))
        missed.add(points.get(ix));
    return missed;
  }

  /**
   * Fraction (0 to 1) of the condition outcomes (the true and the false
   * of each if, filter, and, and or) that were hit, or 1.0 if there are
   * no conditions.
   */
  public synchronized double getBranchCoverage() {
    return ratio(true);
  }

  /**
   * Fraction (0 to 1) of the expression positions that were hit, or
   * 1.0 if there are none.
   */
  public synchronized double getPositionCoverage() {
    return ratio(false);
  }

  /**
   * One line for everything declared, like "45 of 55 positions, 3 of 6
   * branch outcomes covered".
   */
  public synchronized String getSummary() {
    int[] n = new int[4];
    for (int ix = 0; ix < points.size(); ix++) {
      int kind = points.get(ix).getOutcome() == null ? 0 : 2;
      n[kind + 1]++;
      if (isHit(ix))
        n[kind]++;
    }
    return summary(n);
  }

  /**
   * Forget which points were hit, keeping the declared ones, to start
   * measuring again.
   */
  public synchronized void reset() {
    for (AtomicIntegerArray chunk : hits)
      for (int ix = 0; ix < CHUNK; ix++)
        chunk.set(ix, 0);
  }

  /**
   * A readable summary per source, with the missed points listed by
   * line and column:
   *
   * <pre>
   * order.jslt: positions 4/5 (80%), branches 1/2 (50%)
   *   2:21 if=false
   *   2:60 LiteralExpression
   * </pre>
   */
  public synchronized String report() {
    Map<String, List<Integer>> bySource = new TreeMap();
    for (int ix = 0; ix < points.size(); ix++)
      bySource.computeIfAbsent(String.valueOf(points.get(ix).getSource()),
                               k -> new ArrayList()).add(ix);

    StringBuilder out = new StringBuilder();
    for (Map.Entry<String, List<Integer>> e : bySource.entrySet()) {
      int[] n = new int[4]; // positions hit/total, branches hit/total
      StringBuilder missed = new StringBuilder();
      List<Integer> ordered = new ArrayList(e.getValue());
      ordered.sort(Comparator.comparingInt((Integer ix) -> points.get(ix).getLine())
                   .thenComparingInt(ix -> points.get(ix).getColumn()));
      for (int ix : ordered) {
        CoveragePoint p = points.get(ix);
        int kind = p.getOutcome() == null ? 0 : 2;
        n[kind + 1]++;
        if (isHit(ix))
          n[kind]++;
        else
          missed.append("  ").append(p.getLine()).append(':')
            .append(p.getColumn()).append(' ').append(p.getKind())
            .append(p.getOutcome() == null ? "" : "=" + p.getOutcome())
            .append('\n');
      }
      out.append(e.getKey()).append(": positions ").append(n[0]).append('/')
        .append(n[1]).append(percent(n[0], n[1])).append(", branches ")
        .append(n[2]).append('/').append(n[3]).append(percent(n[2], n[3]))
        .append('\n');
      if (imports.containsKey(e.getKey()))
        out.append("  imports ").append(String.join(", ", imports.get(e.getKey()))).append('\n');
      out.append(missed);
    }
    return out.toString();
  }

  // The portable dump, the same as in jslt-js: {sources?, imports, points}. sources is the text of each source by name, which the parser does not keep.
  public synchronized String toJson(Map<String, String> sources) {
    ObjectNode out = NodeUtils.mapper.createObjectNode();
    if (sources != null) {
      ObjectNode texts = out.putObject("sources");
      new TreeMap<>(sources).forEach(texts::put);
    }
    ObjectNode edges = out.putObject("imports");
    imports.forEach((parent, children) -> {
        ArrayNode list = edges.putArray(parent);
        children.forEach(list::add);
      });
    // sorted, so the same run gives the same dump here and in jslt-js
    List<Integer> order = new ArrayList();
    for (int ix = 0; ix < points.size(); ix++)
      order.add(ix);
    order.sort(Comparator.comparing((Integer ix) -> String.valueOf(points.get(ix).getSource()))
               .thenComparingInt(ix -> points.get(ix).getLine())
               .thenComparingInt(ix -> points.get(ix).getColumn())
               .thenComparingInt(ix -> points.get(ix).getEndLine())
               .thenComparingInt(ix -> points.get(ix).getEndColumn())
               .thenComparing(ix -> points.get(ix).getKind())
               .thenComparingInt(ix -> points.get(ix).getOutcome() == null ? 0 :
                                 points.get(ix).getOutcome() ? 2 : 1));
    ArrayNode list = out.putArray("points");
    for (int ix : order) {
      CoveragePoint p = points.get(ix);
      ObjectNode point = list.addObject();
      point.put("source", p.getSource());
      point.put("line", p.getLine());
      point.put("column", p.getColumn());
      point.put("endLine", p.getEndLine());
      point.put("endColumn", p.getEndColumn());
      point.put("kind", p.getKind());
      if (p.getOutcome() == null)
        point.putNull("outcome");
      else
        point.put("outcome", p.getOutcome());
      point.put("hit", isHit(ix));
    }
    return out.toString();
  }

  public String toJson() {
    return toJson(null);
  }

  private static String summary(int[] n) {
    return n[0] + " of " + n[1] + " positions, " + n[2] + " of " + n[3] +
      " branch outcomes covered";
  }

  private double ratio(boolean branches) {
    int total = 0;
    int hit = 0;
    for (int ix = 0; ix < points.size(); ix++) {
      if ((points.get(ix).getOutcome() != null) != branches)
        continue;
      total++;
      if (isHit(ix))
        hit++;
    }
    return total == 0 ? 1.0 : (double) hit / total;
  }

  private static String percent(int hit, int total) {
    return total == 0 ? "" : " (" + (100 * hit / total) + "%)";
  }
}
