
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
import java.util.Map;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import tools.jackson.databind.ObjectMapper;

/**
 * Tests for the Coverage listener, starting with the example in
 * https://github.com/schibsted/jslt/issues/151
 */
public class CoverageReportTest {
  private static ObjectMapper mapper = new ObjectMapper();

  private static final String JSLT =
    "{\n" +
    "  \"output_key\": if (.key == \"value1\") \"output_value1\" else \"output_value2\"\n" +
    "}";

  private static Expression compile(String jslt, String source, Coverage c) {
    return new Parser(new StringReader(jslt)).withSource(source)
      .withCoverageListener(c).compile();
  }

  // one test; each check below is a method so a failure names it
  @Test
  public void testCoverageReport() {
    halfOfTheBranchesFromTheIssue();
    secondInputCoversTheRest();
    resetKeepsTheDeclaredPoints();
    equalPointsFromSeveralCompilesCountOnce();
    reportSeparatesSources();
    sharedImportOfSeveralRootsIsOneSource();
    coverageGrowsAsTheTestsOfASuiteRun();
    diamondImportIsCountedOnceAndKeepsEveryEdge();
    noPointsMeansFullCoverage();
  }

  private void halfOfTheBranchesFromTheIssue() {
    Coverage c = new Coverage();
    Expression e = compile(JSLT, "issue151.jslt", c);
    e.apply(mapper.readTree("{ \"key\": \"value1\" }"));

    assertEquals("4 of 5 positions, 1 of 2 branch outcomes covered", c.getSummary());
    assertEquals(0.5, c.getBranchCoverage(), 0.0001);
    assertEquals(2, c.getUncovered().size()); // the false outcome and its value
    assertTrue(c.report().contains("issue151.jslt: positions 4/5 (80%), branches 1/2 (50%)"));
    assertTrue(c.report().contains("if=false"));
  }

  private void secondInputCoversTheRest() {
    Coverage c = new Coverage();
    Expression e = compile(JSLT, "issue151.jslt", c);
    e.apply(mapper.readTree("{ \"key\": \"value1\" }"));
    e.apply(mapper.readTree("{ \"key\": \"other\" }"));

    assertEquals(1.0, c.getBranchCoverage(), 0.0001);
    assertEquals(1.0, c.getPositionCoverage(), 0.0001);
    assertTrue(c.getUncovered().isEmpty());
  }

  private void resetKeepsTheDeclaredPoints() {
    Coverage c = new Coverage();
    Expression e = compile(JSLT, "issue151.jslt", c);
    e.apply(mapper.readTree("{ \"key\": \"value1\" }"));
    int total = c.getPoints().size();
    c.reset();

    assertEquals(total, c.getPoints().size());
    assertEquals(total, c.getUncovered().size());
  }

  private void equalPointsFromSeveralCompilesCountOnce() {
    Coverage c = new Coverage();
    compile(JSLT, "same.jslt", c);
    int once = c.getPoints().size();
    compile(JSLT, "same.jslt", c);
    assertEquals(once, c.getPoints().size());
  }

  private void reportSeparatesSources() {
    Coverage c = new Coverage();
    compile("if (.a) 1 else 2", "one.jslt", c);
    compile("if (.b) 1 else 2", "two.jslt", c);
    String report = c.report();
    assertTrue(report.contains("one.jslt: "));
    assertTrue(report.contains("two.jslt: "));
  }

  private void noPointsMeansFullCoverage() {
    assertEquals(1.0, new Coverage().getBranchCoverage(), 0.0001);
    assertEquals("", new Coverage().report());
  }

  private void sharedImportOfSeveralRootsIsOneSource() {
    Coverage c = new Coverage();
    ResourceResolver resolver = jslt -> new StringReader("def f(x) if ($x) 1 else 2");
    String root = "import \"common.jslt\" as c\nc:f(.a)";
    Expression a = new Parser(new StringReader(root)).withSource("a.jslt")
      .withResourceResolver(resolver).withCoverageListener(c).compile();
    Expression b = new Parser(new StringReader(root)).withSource("b.jslt")
      .withResourceResolver(resolver).withCoverageListener(c).compile();
    a.apply(mapper.readTree("{\"a\": true}"));
    b.apply(mapper.readTree("{\"a\": false}"));

    String report = c.report();
    assertEquals(1, report.split("common.jslt:", -1).length - 1);
    assertTrue(report.contains("a.jslt:") && report.contains("b.jslt:"));
    assertTrue(c.getBranchCoverage() == 1.0); // true from a, false from b
    assertEquals("{a.jslt=[common.jslt], b.jslt=[common.jslt]}", c.getImports().toString());
    assertTrue(report.contains("  imports common.jslt\n"));
  }

  private void coverageGrowsAsTheTestsOfASuiteRun() {
    Coverage c = new Coverage();
    Expression e = compile("{\"size\": if (.n < 10) \"small\" else if (.n < 100) \"medium\" else \"large\"}", "size.jslt", c);
    String[] suite = {"{\"n\": 5}", "{\"n\": 50}", "{\"n\": 500}"};
    double[] expected = {0.25, 0.75, 1.0}; // branch outcomes hit after each test

    for (int ix = 0; ix < suite.length; ix++) {
      e.apply(mapper.readTree(suite[ix]));
      assertEquals(expected[ix], c.getBranchCoverage(), 0.0001);
    }
    assertTrue(c.getUncovered().isEmpty());
  }

  private void diamondImportIsCountedOnceAndKeepsEveryEdge() {
    Map<String, String> files = Map.of(
      "common.jslt", "def f(x) if ($x) 1 else 2",
      "mid.jslt", "import \"common.jslt\" as c\ndef g(x) c:f($x)");
    Coverage c = new Coverage();
    ResourceResolver resolver = jslt -> new StringReader(files.get(jslt));
    String root = "import \"common.jslt\" as c\nimport \"mid.jslt\" as m\nc:f(.a) + m:g(.a)";
    new Parser(new StringReader(root)).withSource("root.jslt")
      .withResourceResolver(resolver).withCoverageListener(c).compile();

    assertEquals("{mid.jslt=[common.jslt], root.jslt=[common.jslt, mid.jslt]}",
                 c.getImports().toString());
    assertEquals(1, c.report().split("common.jslt:", -1).length - 1);
  }
}
