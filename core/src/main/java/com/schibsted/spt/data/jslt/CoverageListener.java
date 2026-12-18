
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

/**
 * Receives code coverage events from expressions compiled with
 * {@link Parser#withCoverageListener(CoverageListener)}. Expressions compiled
 * without a listener are not instrumented and cost nothing extra.
 * {@link Coverage} is a ready-made listener that counts and reports.
 *
 * <p>Calls to {@link #hit} come from whichever thread applies the
 * expression, so implementations used from several threads must be
 * thread-safe.
 */
public interface CoverageListener {

  /**
   * Called once for every point of the expression (and of the modules
   * it imports) when it is compiled, so the total can be known
   * without running anything. The returned number identifies the
   * point in later calls to {@link #hit}, so that nothing has to be
   * looked up each time a point is evaluated. Return the same number
   * for equal points if they should count as one.
   */
  int declare(CoveragePoint point);

  /**
   * Called each time a declared point is evaluated, with the number
   * {@link #declare} returned for it.
   */
  void hit(int point);

  // import edge, once per import statement while compiling
  default void imported(String parent, String child) {}
}
