
# Using the JSLT API

Some features are only available through the API, and those are
documented here. For details, see [the
javadoc](http://javadoc.io/doc/com.schibsted.spt.data/jslt).

## Object key filter

By default, JSLT omits from the output object keys where the value is
`null` or an empty object or array. In some cases this is not
acceptable, and in those cases you can tweak the behaviour to be
whatever you want.

You can set the filter like this:

```
Expression e = new Parser(reader)
  .withObjectFilter(filter)
  .compile();
```

The filter can be either a string containing JSLT. The JSLT expression
needs to return `true` for the object values that should be included.
So to get the default behaviour you would set the filter to:

```
. == null or . == {} or . == []
```

If you simply want no object keys to ever be omitted, set it to:

```
true
```

If you don't want to set the filter using JSLT, you can implement the
`JsonFilter` interface in Java, and set the filter to be your new
object instead of a JSLT string. (Internally, the parser will
translate your JSLT string to a `JsonFilter` object using the JSLT
expression.)

## Passing values to JSLT

If you have one or more values in your code that you want to pass in
to the JSLT expression, you can do that through the API. Let's say
your code has a setting for the maximum string length of some field,
and you need your JSLT transform to obey that maximum.

To solve that you can do as follows:

```
Expression jslt = Parser.compileString(str);
JsonNode output = jslt.apply(
  Collections.singletonMap("maxLength", (JsonNode) new IntNode(cfg.getMaxLength())),
  input
);
```

Then, in your JSLT transform you can use `maxLength` as though it were
a normal variable, although the value comes from outside the JSLT:

```
{
  ...
  "title" : .document.name[ : $maxLength],
  ...
}
```

## Implementing extension functions

Documented [../extensions.md](here).

## Code coverage

To find out which parts of a JSLT file a set of inputs exercises (for
instance to check that test data covers every branch), compile with
a coverage listener. `Coverage` is one that counts and reports:

```
Coverage coverage = new Coverage();
Expression e = new Parser(reader)
  .withSource("order.jslt")
  .withCoverageListener(coverage)
  .compile();

e.apply(input);
System.out.println(coverage.report());
```

For this JSLT and the input `{ "key": "value1" }`

```
{
  "output_key": if (.key == "value1") "output_value1" else "output_value2"
}
```

the report says that half of the branches were reached, and what was
missed:

```
order.jslt: positions 4/5 (80%), branches 1/2 (50%)
  2:21 if=false
  2:60 LiteralExpression
```

`getBranchCoverage()`, `getPositionCoverage()` and `getUncovered()`
give the same as numbers and `CoveragePoint` objects, `getSummary()` as
one line ("4 of 5 positions, 1 of 2 branch outcomes covered"), and
`reset()` starts measuring again. Use one `Coverage` for all the expressions of a
test run, from as many parsers and threads as you like: equal points, like
those of a module that several expressions import, count once, so give each
main expression its own `withSource` name and import shared modules by the
same name. Read the result after the threads that applied the expressions
are done.

Coverage is abstract and portable by design: the library defines the
hook (`CoverageListener`) and a plain-data dump, and renders nothing
itself, so what you do with the result is up to you. `coverage.toJson()`
returns the dump as a JSON string, and `toJson(Map<String, String>)`
adds the JSLT text of each source, which has to come from the caller,
since the parser does not keep it:

```
{ "sources": { "order.jslt": "...", "common.jslt": "..." },
  "imports": { "order.jslt": ["common.jslt"] },
  "points": [ { "source": "order.jslt", "line": 2, "column": 21,
                "endLine": 2, "endColumn": 40, "kind": "if",
                "outcome": false, "hit": false } ] }
```

Lines and columns are 1-based and the end is inclusive. `outcome` is
`true` or `false` for a condition and `null` for an expression. The
[jslt-js](https://github.com/amkraev697642/jslt-js) produces the same
JSON, so one tool can read the dump of either.

Showing a dump is an example written in JSLT, which runs unchanged on
this library and on jslt-js, so it is also an example of what JSLT can
do. [`examples/coverage/coverage-ranges.jslt`](../examples/coverage/coverage-ranges.jslt)
takes `{ "source": ..., "text": ..., "points": [...] }` and returns the
ranges of the text as `[{ "from", "to", "cls", "title" }]`: `cls` is
`cov-hit` for what ran, `cov-miss` for what never ran and `cov-part` for a
condition where only one of `true` and `false` happened, and `title` is
a hover summary like "3 of 4 positions, 1 of 2 branch outcomes covered;
missed 2:11 if=false". An editor can paint these ranges.
[`examples/coverage/coverage-html.jslt`](../examples/coverage/coverage-html.jslt) takes a
whole dump and returns `{ "<source>.html": "<page>" }`: one static page
per source, with the covered parts on a green background, the parts that
never ran on red, conditions that went one way only on yellow, and links
between a root and its imports. The host writes the pages to files or
serves them; the two JSLT files read and write nothing. To see one, run
`node examples/coverage/coverage-open.mjs dump.json` with a dump from `toJson`.
It runs the same JSLT on [jslt-js](https://github.com/amkraev697642/jslt-js),
so it needs `npm install` in `examples/coverage/` once, writes the pages to a temporary
folder and opens the root page in the browser; `--no-open` only prints
its path. Without a dump it runs the demo program in
[`examples/coverage/coverage-demo`](../examples/coverage/coverage-demo) (a program, the
module it imports and an input) with coverage and renders that, and
`node examples/coverage/coverage-open.mjs program.jslt input.json ...` does the
same for a program and inputs of your own.

![A module of shared functions with its coverage: green ran, red never ran, yellow went one way only](coverage-example.png)

The page of a module that several programs import shows the combined coverage of
them all, when they were compiled against one `Coverage`.

```
Expression render = new Parser(reader).withSource("coverage-html.jslt")
  .withResourceResolver(resolver).compile();   // resolves "coverage-ranges.jslt"
JsonNode pages = render.apply(mapper.readTree(coverage.toJson(sources)));
```

A point is either an expression position, whose kind is the expression
type, like `IfExpression` or `FunctionExpression`, or the outcome of a
condition, which has one point for `true` and one for `false`. The
conditions are the test of an `if`, the `if` filter of a `for` or
object comprehension, and the left side of `and` and `or`. That makes
a branch that never ran, a missing `else`, and an `and` that never
short-circuited all show up as points that were declared but not hit.
Each point has the source name, line and column.

### Roots and imports

The file you compile is the root. Its name comes from `withSource`.
Every `import` in it, and in the imports themselves, is compiled with
the same listener, as a child of the root. A child's source name is the
path exactly as written in the `import` statement, which is also what
the `ResourceResolver` receives, and its lines and columns are relative
to its own file. `report()` and the dump give one section per source,
root and children alike, and the totals include all of them.

With several roots in one `Coverage`, a module that more than one of
them imports is one source: its points are the same points, so it is
counted once and a hit from any root covers it. This only holds when
the roots write the import path the same way, and the root is named
the way imports name files (`withSource("a.jslt")`, not `"/a.jslt"`), so
that source names, the keys of the texts you pass to `toJson` and
resolver paths line up.

Which source imports which is recorded as it is compiled.
`getImports()` returns a map from each source to the set of paths it
imports directly, and `report()` prints them as an `imports` line under
that source. The sections stay flat, one per source, since a module that
several sources import has no single parent. A custom `CoverageListener`
gets the same edges from `imported(parent, child)`, called once per
`import` statement; it does nothing by default.

```
Coverage coverage = new Coverage();
Expression a = new Parser(readerA).withSource("a.jslt").withCoverageListener(coverage).compile();
Expression b = new Parser(readerB).withSource("b.jslt").withCoverageListener(coverage).compile();
// a.jslt and b.jslt both have: import "common.jslt" as c
// report() has sections a.jslt, b.jslt and common.jslt
coverage.getImports(); // {a.jslt=[common.jslt], b.jslt=[common.jslt]}
```

If you want something else than `Coverage`, like keeping the hits per
test, implement `CoverageListener`. Its `declare` is called once for
every point when the expression is compiled and returns a number that
is passed to `hit` every time that point is evaluated, so a listener can
index an array or a `BitSet` with it. The listener is called from
whatever thread applies the expression.

Expressions compiled without a listener are not instrumented, so
there is no cost when this is not used. With one, the expressions are
somewhat slower, and some optimizations of literal values do not
happen; the results are the same.
