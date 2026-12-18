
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

import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Several expressions that import one module, compiled and applied in
 * parallel into one Coverage, must give the same result as doing it
 * one after the other.
 */
public class CoverageConcurrencyTest {
  private static final ObjectMapper mapper = new ObjectMapper();
  private static final int SPECS = 8;
  private static final int ROUNDS = 100;

  private static final String COMMON =
    "def pick(x) if ($x > 10) \"big\" else if ($x > 0) \"small\" else \"none\"\n" +
    "def label(s) if ($s) uppercase($s) else \"-\"\n" +
    "def never(x) if ($x) 1 else 2\n"; // no spec calls it, so some points stay uncovered

  private static String spec(int ix) {
    return "import \"common.jslt\" as c\n" +
      "{\"spec" + ix + "\": c:pick(.n), \"label\": c:label(.s)}";
  }

  // each spec drives a different mix of the branches of the shared module
  private static JsonNode input(int ix) {
    int[] ns = {20, 5, -1};
    String s = ix % 2 == 0 ? ", \"s\": \"x\"" : "";
    return mapper.readTree("{\"n\": " + ns[ix % 3] + s + "}");
  }

  private static Expression compile(int ix, Coverage coverage) {
    return new Parser(new StringReader(spec(ix))).withSource("spec" + ix + ".jslt")
      .withResourceResolver(name -> new StringReader(COMMON))
      .withCoverageListener(coverage).compile();
  }

  private static Set<CoveragePoint> covered(Coverage coverage) {
    Set<CoveragePoint> covered = new HashSet<>(coverage.getPoints());
    covered.removeAll(coverage.getUncovered());
    return covered;
  }

  private static int pointsOf(Coverage coverage, String source) {
    int n = 0;
    for (CoveragePoint p : coverage.getPoints())
      if (source.equals(p.getSource()))
        n++;
    return n;
  }

  @Test
  public void parallelCompileAndApplyEqualsSequential() throws Exception {
    Coverage sequential = new Coverage();
    for (int ix = 0; ix < SPECS; ix++)
      compile(ix, sequential).apply(input(ix));
    Set<CoveragePoint> expectedPoints = new HashSet<>(sequential.getPoints());
    Set<CoveragePoint> expectedCovered = covered(sequential);
    int commonPoints = pointsOf(sequential, "common.jslt");
    assertTrue(commonPoints > 0);
    assertTrue(expectedCovered.size() < expectedPoints.size());

    ExecutorService pool = Executors.newFixedThreadPool(SPECS);
    try {
      for (int round = 0; round < ROUNDS; round++) {
        Coverage shared = new Coverage();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> done = new ArrayList<>();
        for (int ix = 0; ix < SPECS; ix++) {
          final int spec = ix;
          done.add(pool.submit((Callable<Void>) () -> {
            start.await();
            Expression e = compile(spec, shared);
            for (int i = 0; i < 20; i++)
              e.apply(input(spec));
            return null;
          }));
        }
        start.countDown();
        for (Future<?> f : done)
          f.get();

        assertEquals(expectedPoints, new HashSet<>(shared.getPoints()));
        assertEquals(commonPoints, pointsOf(shared, "common.jslt"));
        assertEquals(expectedCovered, covered(shared));
        assertEquals(sequential.getSummary(), shared.getSummary());
        Map<String, Set<String>> imports = shared.getImports();
        assertEquals(SPECS, imports.size());
        for (Set<String> children : imports.values())
          assertEquals(Set.of("common.jslt"), children);
        String report = shared.report();
        assertEquals(report.indexOf("common.jslt: "), report.lastIndexOf("common.jslt: "));
      }
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  public void manyPointsAcrossChunksKeepEveryHit() throws Exception {
    // enough points to span several hit chunks, declared from many threads at once
    int threads = 8;
    Coverage coverage = new Coverage();
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    try {
      List<Future<Integer>> ids = new ArrayList<>();
      CountDownLatch start = new CountDownLatch(1);
      for (int t = 0; t < threads; t++) {
        final int thread = t;
        ids.add(pool.submit(() -> {
          start.await();
          int last = 0;
          for (int i = 0; i < 1000; i++) {
            int id = coverage.declare(new CoveragePoint("s" + thread, i + 1, 1, i + 1, 2, "Literal", null));
            coverage.hit(id);
            last = id;
          }
          return last;
        }));
      }
      start.countDown();
      for (Future<Integer> f : ids)
        f.get();
    } finally {
      pool.shutdownNow();
    }
    assertEquals(threads * 1000, coverage.getPoints().size());
    assertEquals(0, coverage.getUncovered().size());
  }
}
