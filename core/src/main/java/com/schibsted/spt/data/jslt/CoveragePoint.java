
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

import java.util.Objects;

/**
 * A place in JSLT source that coverage is reported for. There are two
 * kinds: an expression position (the kind is the name of the
 * expression type, like <code>IfExpression</code>, and the outcome is
 * null), and a condition outcome (the kind is the construct,
 * <code>if</code>, <code>filter</code>, <code>and</code> or
 * <code>or</code>, and the outcome is the boolean it evaluated to, so
 * each condition has one point for true and one for false).
 */
public final class CoveragePoint {
  private final String source;
  private final int line;
  private final int column;
  private final int endLine; // of the last character
  private final int endColumn;
  private final String kind;
  private final Boolean outcome;
  private final int hash; // listeners tend to look points up on every hit

  /**
   * Points are created by the parser; this is public only because the
   * parser lives in another package.
   */
  public CoveragePoint(String source, int line, int column, int endLine,
                       int endColumn, String kind, Boolean outcome) {
    this.source = source;
    this.line = line;
    this.column = column;
    this.endLine = endLine;
    this.endColumn = endColumn;
    this.kind = kind;
    this.outcome = outcome;
    this.hash = Objects.hash(source, line, column, endLine, endColumn, kind,
                        outcome);
  }

  /** The source name given to the parser, or null if there was none. */
  public String getSource() {
    return source;
  }

  public int getLine() {
    return line;
  }

  public int getColumn() {
    return column;
  }

  /** Line of the last character of the expression. */
  public int getEndLine() {
    return endLine;
  }

  /** Column of the last character of the expression. */
  public int getEndColumn() {
    return endColumn;
  }

  public String getKind() {
    return kind;
  }

  /** Null for an expression position, else the condition's value. */
  public Boolean getOutcome() {
    return outcome;
  }

  public boolean equals(Object other) {
    if (!(other instanceof CoveragePoint))
      return false;
    CoveragePoint p = (CoveragePoint) other;
    return line == p.line && column == p.column &&
      endLine == p.endLine && endColumn == p.endColumn &&
      Objects.equals(source, p.source) && kind.equals(p.kind) &&
      Objects.equals(outcome, p.outcome);
  }

  public int hashCode() {
    return hash;
  }

  public String toString() {
    return (source == null ? "" : source + ':') + line + ':' + column + ' ' +
      kind + (outcome == null ? "" : "=" + outcome);
  }
}
