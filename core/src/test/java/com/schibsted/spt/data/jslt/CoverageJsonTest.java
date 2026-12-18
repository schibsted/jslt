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
import java.util.List;
import java.util.Map;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Tests for Coverage.toJson, the dump that jslt-js produces in the same form.
 */
public class CoverageJsonTest {
  private static ObjectMapper mapper = new ObjectMapper();

  private static final String MODULE = "def f(x) if ($x) 1 else 2";
  private static final String MAIN = "import \"index.jslt\" as item\nitem:f(.a)";

  private static Coverage run() {
    Coverage c = new Coverage();
    new Parser(new StringReader(MAIN)).withSource("main.jslt")
      .withResourceResolver(jslt -> new StringReader(MODULE))
      .withCoverageListener(c).compile().apply(mapper.readTree("{\"a\": true}"));
    return c;
  }

  // one test; each check below is a method so a failure names it
  @Test
  public void testCoverageJson() {
    sameJsonAsJsltJs();
    withoutTextsThereAreNoSources();
    hitFlagsFollowTheRun();
  }

  // what jslt-js's Coverage.toJson gives for the same JSLT and input, byte for byte (points are sorted in both)
  private void sameJsonAsJsltJs() {
    String expected = "{\"sources\":{\"index.jslt\":\"def f(x) if ($x) 1 else 2\"," +
      "\"main.jslt\":\"import \\\"index.jslt\\\" as item\\nitem:f(.a)\"}," +
      "\"imports\":{\"main.jslt\":[\"index.jslt\"]},\"points\":[" +
      point("index.jslt", 1, 10, 1, 25, "IfExpression", "null", true) + "," +
      point("index.jslt", 1, 14, 1, 15, "VariableExpression", "null", true) + "," +
      point("index.jslt", 1, 14, 1, 15, "if", "false", false) + "," +
      point("index.jslt", 1, 14, 1, 15, "if", "true", true) + "," +
      point("index.jslt", 1, 18, 1, 18, "LiteralExpression", "null", true) + "," +
      point("index.jslt", 1, 25, 1, 25, "LiteralExpression", "null", false) + "," +
      point("main.jslt", 2, 1, 2, 10, "FunctionExpression", "null", true) + "," +
      point("main.jslt", 2, 8, 2, 9, "DotExpression", "null", true) + "]}";

    assertEquals(expected, run().toJson(Map.of("main.jslt", MAIN, "index.jslt", MODULE)));
  }

  private static String point(String source, int line, int column, int endLine,
                              int endColumn, String kind, String outcome, boolean hit) {
    return "{\"source\":\"" + source + "\",\"line\":" + line + ",\"column\":" + column +
      ",\"endLine\":" + endLine + ",\"endColumn\":" + endColumn + ",\"kind\":\"" + kind +
      "\",\"outcome\":" + outcome + ",\"hit\":" + hit + "}";
  }

  private void withoutTextsThereAreNoSources() {
    JsonNode dump = mapper.readTree(run().toJson());
    assertEquals(List.of("imports", "points"), new ArrayList<>(dump.propertyNames()));
  }

  private void hitFlagsFollowTheRun() {
    Coverage c = run();
    JsonNode dump = mapper.readTree(c.toJson());
    int missed = 0;
    for (JsonNode p : dump.get("points"))
      if (!p.get("hit").asBoolean())
        missed++;
    assertEquals(c.getUncovered().size(), missed);
    assertEquals(c.getPoints().size(), dump.get("points").size());
  }
}
