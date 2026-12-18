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

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Tests for the coverage examples in examples/coverage/, which are plain JSLT
 * and are used unchanged by jslt-js, with the same sample files.
 */
public class CoverageExampleTest {
  private static ObjectMapper mapper = new ObjectMapper();
  private static final Path EXAMPLES = Path.of("..", "examples", "coverage");
  private static final Path FIXTURES = Path.of("src", "test", "resources", "coverage");

  private static String read(Path dir, String name) {
    try {
      return Files.readString(dir.resolve(name));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String read(String name) {
    return read(EXAMPLES, name);
  }

  private static String fixture(String name) {
    return read(FIXTURES, name);
  }

  private static Expression example(String name) {
    return new Parser(new StringReader(read(name))).withSource(name)
      .withResourceResolver(n -> new StringReader(read(n))).compile();
  }

  // one test; each check below is a method so a failure names it
  @Test
  public void testCoverageExamples() {
    dumpOfTheDemoIsTheExpectedFile();
    rangesOfTheDemo();
    htmlPagesOfTheDemo();
  }

  // the public demo program (examples/coverage/coverage-demo), run here with coverage
  private static JsonNode demoDump() {
    Coverage c = new Coverage();
    new Parser(new StringReader(read("coverage-demo/main.jslt"))).withSource("main.jslt")
      .withResourceResolver(n -> new StringReader(read("coverage-demo/" + n)))
      .withCoverageListener(c).compile().apply(mapper.readTree(read("coverage-demo/input.json")));
    return mapper.readTree(c.toJson(Map.of("main.jslt", read("coverage-demo/main.jslt"), "index.jslt", read("coverage-demo/index.jslt"))));
  }

  // what jslt-js dumped for the same program
  private void dumpOfTheDemoIsTheExpectedFile() {
    assertEquals(mapper.readTree(fixture("coverage-sample.json")), demoDump());
  }

  private void rangesOfTheDemo() {
    JsonNode dump = demoDump();
    Expression ranges = example("coverage-ranges.jslt");

    // reparsed, since the numbers computed in JSLT are long nodes where the file has int nodes
    JsonNode got = ranges.apply(input(dump, "main.jslt", dump.get("sources").get("main.jslt").asString()));
    assertEquals(mapper.readTree(fixture("coverage-sample-ranges.json")), mapper.readTree(got.toString()));
    assertEquals("[]", ranges.apply(input(dump, "main.jslt", "1")).toString()); // a text the points are not from
    assertEquals("[]", ranges.apply(input(dump, "other.jslt", "1")).toString());
  }

  private static ObjectNode input(JsonNode dump, String source, String text) {
    ObjectNode in = mapper.createObjectNode();
    in.put("source", source);
    in.put("text", text);
    in.set("points", dump.get("points"));
    return in;
  }

  private void htmlPagesOfTheDemo() {
    JsonNode pages = example("coverage-html.jslt").apply(demoDump());

    assertEquals(List.of("index.jslt.html", "main.jslt.html"), new ArrayList<>(pages.propertyNames()));
    for (String name : pages.propertyNames())
      assertEquals(name, fixture("coverage-sample/" + name), pages.get(name).asString());
    String main = pages.get("main.jslt.html").asString();
    assertTrue(main.contains("<nav><a href=\"index.jslt.html\">index.jslt</a> <b>main.jslt</b></nav>"));
    assertTrue(main.contains("&quot;&lt;b&gt;&amp;&quot;"));
  }
}
