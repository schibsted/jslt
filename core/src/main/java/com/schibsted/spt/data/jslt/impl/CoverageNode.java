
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

package com.schibsted.spt.data.jslt.impl;

import java.util.List;
import java.util.Collections;
import tools.jackson.databind.JsonNode;
import com.schibsted.spt.data.jslt.CoverageListener;
import com.schibsted.spt.data.jslt.CoveragePoint;

/**
 * Wraps an expression to report to a CoverageListener when it is
 * evaluated. Only created when the parser has a listener, so ordinary
 * expressions are not affected.
 */
public class CoverageNode extends AbstractNode {
  private ExpressionNode inner;
  private final CoverageListener listener;
  private final int point; // the position, or the true outcome
  private final int whenFalse; // -1 unless this is a condition

  private CoverageNode(ExpressionNode inner, CoverageListener listener,
                       CoveragePoint point, CoveragePoint whenFalse,
                       Location location) {
    super(location);
    this.inner = inner;
    this.listener = listener;
    this.point = listener.declare(point);
    this.whenFalse = whenFalse == null ? -1 : listener.declare(whenFalse);
  }

  /**
   * Reports each evaluation of the expression.
   */
  public static ExpressionNode position(ExpressionNode inner,
                                        CoverageListener listener,
                                        Location loc, int endLine,
                                        int endColumn) {
    return new CoverageNode(inner, listener, point(loc, endLine, endColumn,
      inner.getClass().getSimpleName(), null), null, loc);
  }

  /**
   * Reports the truth value each time the expression is evaluated.
   */
  public static ExpressionNode condition(ExpressionNode inner,
                                         CoverageListener listener,
                                         String kind, Location loc,
                                         int endLine, int endColumn) {
    return new CoverageNode(inner, listener,
                            point(loc, endLine, endColumn, kind, true),
                            point(loc, endLine, endColumn, kind, false), loc);
  }

  private static CoveragePoint point(Location loc, int endLine, int endColumn,
                                     String kind, Boolean outcome) {
    return new CoveragePoint(loc.getSource(), loc.getLine(), loc.getColumn(),
                             endLine, endColumn, kind, outcome);
  }

  public JsonNode apply(Scope scope, JsonNode input) {
    if (whenFalse < 0) {
      listener.hit(point);
      return inner.apply(scope, input);
    }
    JsonNode value = inner.apply(scope, input);
    listener.hit(NodeUtils.isTrue(value) ? point : whenFalse);
    return value;
  }

  public void computeMatchContexts(DotExpression parent) {
    inner.computeMatchContexts(parent);
  }

  public void prepare(PreparationContext ctx) {
    inner.prepare(ctx);
  }

  // stays in the tree, so the wrapped node's own optimizations are kept
  public ExpressionNode optimize() {
    inner = inner.optimize();
    return this;
  }

  public List<ExpressionNode> getChildren() {
    return Collections.singletonList(inner);
  }

  public String toString() {
    return inner.toString();
  }
}
