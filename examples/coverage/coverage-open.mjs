// Runs a JSLT program with coverage, renders what its inputs reached as linked HTML pages with coverage-html.jslt, and opens the root page.
// usage: node coverage-open.mjs [program.jslt input.json...] [--no-open]   (no arguments: coverage-demo; run `npm install` in examples/coverage/ once)
//        node coverage-open.mjs dump.json                                  (a dump made by toJson instead, from the Java library for instance)
import { execFile } from "node:child_process";
import { mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { basename, dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { compile, readTree, toJS, Coverage } from "jslt-js";

const read = (name) => readFileSync(new URL(name, import.meta.url), "utf8");
const render = compile(read("coverage-html.jslt"), "coverage-html.jslt", { resolver: { resolve: read } });
const pageName = (source) => source.replace(/[^A-Za-z0-9._-]/g, "_") + ".html";

// the coverage dump of running a program on inputs; the text of each file it imports is read through resolve
function produce(name, text, resolve, inputs) {
  const sources = { [name]: text };
  const coverage = new Coverage();
  const program = compile(text, name, { coverageListener: coverage, resolver: { resolve: (file) => (sources[file] = resolve(file)) } });
  for (const input of inputs) program.applyInput(readTree(input));
  return JSON.parse(coverage.toJson(sources));
}

const args = process.argv.slice(2);
const given = args.filter((a) => !a.startsWith("--"));
const [first, ...inputs] = given.length ? given : ["main.jslt", "input.json"].map((name) => fileURLToPath(new URL("coverage-demo/" + name, import.meta.url)));
const dump = first.endsWith(".jslt")
  ? produce(basename(first), readFileSync(first, "utf8"), (file) => readFileSync(join(dirname(first), file), "utf8"), inputs.map((f) => readFileSync(f, "utf8")))
  : JSON.parse(readFileSync(first, "utf8"));
if (!dump.sources) throw new Error("the dump has no sources: make it with toJson(sources), with the text of each file");

const pages = toJS(render.applyInput(readTree(JSON.stringify(dump))));
const dir = mkdtempSync(join(tmpdir(), "jslt-coverage-"));
for (const [name, html] of Object.entries(pages)) writeFileSync(join(dir, name), html);

const imported = Object.values(dump.imports ?? {}).flat();
const root = join(dir, pageName(Object.keys(dump.sources).find((name) => !imported.includes(name)) ?? Object.keys(dump.sources)[0]));
console.log(root);
if (!args.includes("--no-open")) {
  const [cmd, ...rest] = process.platform === "darwin" ? ["open"] : process.platform === "win32" ? ["cmd", "/c", "start", ""] : ["xdg-open"];
  execFile(cmd, [...rest, root], (err) => err && console.error(`could not open the browser (${err.message}); open the file above`));
}
