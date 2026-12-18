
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

import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Map;
import java.util.HashMap;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import tools.jackson.databind.ObjectMapper;

/**
 * Tests for Parser.withCoverageListener.
 */
public class CoverageTest {
  private static ObjectMapper mapper = new ObjectMapper();

  private static class Recorder implements CoverageListener {
    List<CoveragePoint> points = new ArrayList();
    Set<CoveragePoint> declared = new HashSet();
    Set<CoveragePoint> hit = new HashSet();

    public int declare(CoveragePoint point) {
      points.add(point);
      declared.add(point);
      return points.size() - 1;
    }

    public void hit(int point) {
      hit.add(points.get(point));
    }

    boolean hit(String kind, Boolean outcome) {
      return contains(hit, kind, outcome);
    }

    boolean declared(String kind, Boolean outcome) {
      return contains(declared, kind, outcome);
    }

    private static boolean contains(Set<CoveragePoint> points, String kind,
                                    Boolean outcome) {
      for (CoveragePoint p : points)
        if (p.getKind().equals(kind) &&
            (outcome == null ? p.getOutcome() == null
             : outcome.equals(p.getOutcome())))
          return true;
      return false;
    }
  }

  private static Expression compile(String jslt, Recorder r) {
    return new Parser(new StringReader(jslt))
      .withSource("test.jslt")
      .withCoverageListener(r)
      .compile();
  }

  private static void apply(Expression e, String json) {
    e.apply(mapper.readTree(json));
  }

  // one test; each check below is a method so a failure names it
  @Test
  public void testCoveragePoints() {
    declaredWithoutRunning();
    ifBranches();
    ifWithoutElseStillHasFalseOutcome();
    shortCircuit();
    filter();
    functionDeclarationBody();
    importedModuleIsCovered();
    pointsHaveSourceAndPosition();
    objectKeysStayLiteral();
    noListenerNoInstrumentation();
  }

  private void declaredWithoutRunning() {
    Recorder r = new Recorder();
    compile("if (.a) \"x\" else \"y\"", r);
    assertTrue(r.declared("if", true));
    assertTrue(r.declared("if", false));
    assertTrue(r.declared("LiteralExpression", null));
    assertTrue(r.hit.isEmpty());
  }

  private void ifBranches() {
    Recorder r = new Recorder();
    Expression e = compile("if (.a) \"x\" else \"y\"", r);

    apply(e, "{\"a\": true}");
    assertTrue(r.hit("if", true));
    assertFalse(r.hit("if", false));
    int afterTrue = r.hit.size();

    apply(e, "{\"a\": false}");
    assertTrue(r.hit("if", false));
    assertEquals(afterTrue + 2, r.hit.size()); // if=false and the else-literal
  }

  private void ifWithoutElseStillHasFalseOutcome() {
    Recorder r = new Recorder();
    Expression e = compile("if (.a) 1", r);
    apply(e, "{\"a\": false}");
    assertTrue(r.hit("if", false));
    assertFalse(r.hit("if", true));
  }

  private void shortCircuit() {
    Recorder r = new Recorder();
    Expression e = compile("{\"v\": (.a and .b)}", r);
    apply(e, "{\"a\": false, \"b\": true}");
    assertTrue(r.hit("and", false));
    assertFalse(r.hit("and", true));

    r = new Recorder();
    e = compile("{\"v\": (.a or .b)}", r);
    apply(e, "{\"a\": true, \"b\": false}");
    assertTrue(r.hit("or", true));
    assertFalse(r.hit("or", false));
  }

  private void filter() {
    Recorder r = new Recorder();
    Expression e = compile("[for (.items) . if (. > 1)]", r);
    apply(e, "{\"items\": [1, 2]}");
    assertTrue(r.hit("filter", true));
    assertTrue(r.hit("filter", false));
  }

  private void functionDeclarationBody() {
    Recorder r = new Recorder();
    Expression e = compile("def f(x) if ($x) \"a\" else \"b\"\nf(.a)", r);
    apply(e, "{\"a\": true}");
    assertTrue(r.hit("if", true));
    assertFalse(r.hit("if", false));
  }

  private void importedModuleIsCovered() {
    Recorder r = new Recorder();
    ResourceResolver resolver = new ResourceResolver() {
        public Reader resolve(String jslt) {
          return new StringReader("def f(x) if ($x) 1 else 2");
        }
      };
    Expression e = new Parser(new StringReader("import \"index.jslt\" as item\nitem:f(.a)"))
      .withSource("main.jslt")
      .withResourceResolver(resolver)
      .withCoverageListener(r)
      .compile();
    apply(e, "{\"a\": false}");

    boolean moduleFalse = false;
    for (CoveragePoint p : r.hit)
      moduleFalse |= "index.jslt".equals(p.getSource()) &&
        p.getKind().equals("if") && Boolean.FALSE.equals(p.getOutcome());
    assertTrue(moduleFalse);
  }

  private void pointsHaveSourceAndPosition() {
    Recorder r = new Recorder();
    compile("{\n  \"a\": if (.x) 1 else 2\n}", r);
    CoveragePoint cond = null;
    for (CoveragePoint p : r.declared)
      if (p.getKind().equals("if") && Boolean.TRUE.equals(p.getOutcome()))
        cond = p;
    assertEquals("test.jslt", cond.getSource());
    assertEquals(2, cond.getLine());
  }

  private void objectKeysStayLiteral() {
    // the matcher's "minus" and static keys rely on literal keys
    Recorder r = new Recorder();
    Expression e = compile("{\"a\": 1, * - b : .}", r);
    assertEquals(mapper.readTree("{\"a\":1,\"c\":3}"),
                 e.apply(mapper.readTree("{\"b\":2,\"c\":3}")));
  }

  private void noListenerNoInstrumentation() {
    // same expression compiled normally behaves the same
    Expression plain = Parser.compileString("if (.a) 1 else 2");
    assertEquals(mapper.readTree("1"), plain.apply(mapper.readTree("{\"a\":true}")));
  }
}
