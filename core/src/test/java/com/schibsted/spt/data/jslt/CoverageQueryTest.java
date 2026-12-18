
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
import static org.junit.Assert.assertTrue;

import tools.jackson.databind.JsonNode;

/**
 * Runs every QueryTest case with coverage switched on, so any change
 * in results caused by the instrumentation fails here. One test: the
 * cases are the same ones QueryTest runs, not new ones.
 */
public class CoverageQueryTest {

  private static Expression compileWithCoverage(String query) {
    return new Parser(new StringReader(query))
      .withSource("<inline>")
      .withCoverageListener(new CoverageListener() {
          public int declare(CoveragePoint point) {
            return 0;
          }
          public void hit(int point) {
          }
        })
      .compile();
  }

  @Test
  public void testEveryQueryCaseGivesTheSameResultWithCoverage() {
    int cases = 0;
    List<String> failures = new ArrayList();
    for (Object[] c : QueryTest.data()) {
      cases++;
      try {
        QueryTest.check((String) c[0], (String) c[1], (String) c[2],
                        (Map<String, JsonNode>) c[3],
                        CoverageQueryTest::compileWithCoverage);
      } catch (RuntimeException | AssertionError e) {
        failures.add(e.getMessage());
      }
    }
    assertTrue(cases + " cases, " + failures.size() + " differ with coverage on:\n" +
               String.join("\n", failures), cases > 0 && failures.isEmpty());
  }
}
