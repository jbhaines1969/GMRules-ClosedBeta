#!/usr/bin/env node
// Undeclared-identifier check for the web UI JavaScript.
//
// Why: app.js is one large browser script with no bundler and no lint step.
// A value declared in one screen function and read from another throws only at
// run time (this broke the Character Generator Point Buy screen). This script
// parses each file with Acorn, builds every scope, and reports names that are
// read but declared in no enclosing scope.
//
// Usage, from the repo root:
//   node tools/web-js-scope-check/check-web-scope.js [file ...]
//
// With no file arguments it checks every .js file and every .html file under
// gmrules-builder/src/main/resources/web/. Inline <script> blocks in HTML are
// parsed too, with line numbers mapped back to the HTML file. External
// <script src=...> tags and non-JavaScript blocks (for example
// application/json templates) are skipped.
//
// Acorn is the only dependency. It is installed into the ignored
// target/js-scope-tools/ directory on first use, so nothing in the repo needs
// node_modules and `mvn clean` only removes a cache.
//
// Exit codes: 0 clean, 1 findings, 2 the checker could not run.
//
// Limits: this finds undeclared names only. It does not find use before a
// let/const line in the same scope, wrong-but-declared names, or typos that
// match a real browser global.

const fs = require("fs");
const path = require("path");
const { execFileSync } = require("child_process");

const repoRoot = path.resolve(__dirname, "../..");
const toolRoot = path.join(repoRoot, "target", "js-scope-tools");
const webDir = path.join(repoRoot, "gmrules-builder", "src", "main", "resources", "web");
const ACORN_VERSION = "8.19.2";

const browserGlobals = new Set([
  "window", "document", "console", "fetch", "setTimeout", "clearTimeout", "setInterval",
  "clearInterval", "localStorage", "sessionStorage", "location", "history", "navigator",
  "alert", "confirm", "prompt", "URL", "URLSearchParams", "Blob", "File", "FormData",
  "FileReader", "crypto", "requestAnimationFrame", "cancelAnimationFrame", "CustomEvent",
  "Event", "Node", "Element", "HTMLElement", "Option", "MutationObserver",
  "IntersectionObserver", "ResizeObserver", "Date", "Math", "JSON", "Object", "Array",
  "String", "Number", "Boolean", "RegExp", "Error", "TypeError", "RangeError", "Promise",
  "Set", "Map", "WeakMap", "WeakSet", "Symbol", "Intl", "Infinity", "NaN", "undefined",
  "globalThis", "atob", "btoa", "TextEncoder", "TextDecoder", "AbortController",
  "performance", "structuredClone", "queueMicrotask", "Image", "Audio", "EventSource",
  "WebSocket", "XMLHttpRequest", "matchMedia", "getComputedStyle", "addEventListener",
  "removeEventListener", "scrollTo", "scrollBy", "innerWidth", "innerHeight",
  "devicePixelRatio", "isSecureContext", "indexedDB", "ClipboardItem", "Notification",
  "ArrayBuffer", "Uint8Array", "Uint32Array", "Int32Array", "Float32Array", "Float64Array",
  "encodeURIComponent", "decodeURIComponent", "parseInt", "parseFloat", "isNaN", "isFinite",
  "ReadableStream", "Response", "Request", "Headers", "self"
]);

function loadAcorn() {
  const candidates = [
    "acorn",
    path.join(toolRoot, "node_modules", "acorn")
  ];
  for (const candidate of candidates) {
    try {
      return require(candidate);
    } catch (error) {
      // try the next location
    }
  }
  console.log("Installing acorn " + ACORN_VERSION + " into target/js-scope-tools/ ...");
  try {
    if (!fs.existsSync(toolRoot)) fs.mkdirSync(toolRoot, { recursive: true });
    execFileSync(
      "npm",
      ["install", "acorn@" + ACORN_VERSION, "--prefix", toolRoot, "--no-audit", "--no-fund",
        "--loglevel", "error"],
      { stdio: "inherit" }
    );
    return require(path.join(toolRoot, "node_modules", "acorn"));
  } catch (error) {
    console.error("Could not install acorn. Run this yourself, then retry:");
    console.error("  npm install acorn@" + ACORN_VERSION + " --prefix target/js-scope-tools");
    process.exit(2);
  }
}

function analyze(acorn, src, displayPath, lineOffset, fnPrefix, sourceType) {
  let ast;
  try {
    ast = acorn.parse(src, {
      ecmaVersion: 2024,
      sourceType: sourceType || "script",
      locations: true
    });
  } catch (error) {
    console.error(displayPath + ": cannot parse: " + error.message);
    return null;
  }

  // ---- pass 1: scopes and declarations ----
  function newScope(parent, isFunction) {
    return { id: 0, parent, isFunction, names: new Map() };
  }
  const scopeOf = new Map();
  const programScope = newScope(null, true);

  function declareIn(scope, name, kind) {
    for (let s = scope; s; s = s.parent) {
      if (kind === "var" ? s.isFunction : true) {
        if (!s.names.has(name)) s.names.set(name, kind);
        return;
      }
    }
  }

  function declarePattern(pattern, scope, kind) {
    if (!pattern) return;
    switch (pattern.type) {
      case "Identifier":
        declareIn(scope, pattern.name, kind);
        return;
      case "ObjectPattern":
        pattern.properties.forEach((prop) => {
          if (prop.type === "RestElement") declarePattern(prop.argument, scope, kind);
          else declarePattern(prop.value, scope, kind);
        });
        return;
      case "ArrayPattern":
        pattern.elements.forEach((el) => declarePattern(el, scope, kind));
        return;
      case "AssignmentPattern":
        declarePattern(pattern.left, scope, kind);
        return;
      case "RestElement":
        declarePattern(pattern.argument, scope, kind);
        return;
      default:
        return;
    }
  }

  function makeFunctionScope(node, scope) {
    const fnScope = newScope(scope, true);
    if (node.type !== "ArrowFunctionExpression") fnScope.names.set("arguments", "implicit");
    if (node.type === "FunctionExpression" && node.id) declareIn(fnScope, node.id.name, "function");
    node.params.forEach((param) => {
      scopeOf.set(param, fnScope);
      declarePattern(param, fnScope, "param");
    });
    if (node.body && node.body.type === "BlockStatement") {
      const block = newScope(fnScope, false);
      scopeOf.set(node.body, block);
      node.body.body.forEach((child) => collect(child, block));
    } else if (node.body) {
      collect(node.body, fnScope);
    }
    return fnScope;
  }

  function collect(node, scope) {
    if (!node || typeof node.type !== "string") return;
    scopeOf.set(node, scope);

    switch (node.type) {
      case "VariableDeclaration": {
        const kind = node.kind === "var" ? "var" : "block";
        node.declarations.forEach((decl) => {
          scopeOf.set(decl, scope);
          declarePattern(decl.id, scope, kind);
          collect(decl.init, scope);
        });
        return;
      }
      case "FunctionDeclaration": {
        if (node.id) declareIn(scope, node.id.name, "function");
        scopeOf.set(node, makeFunctionScope(node, scope));
        return;
      }
      case "FunctionExpression":
      case "ArrowFunctionExpression": {
        scopeOf.set(node, makeFunctionScope(node, scope));
        return;
      }
      case "ClassDeclaration":
      case "ClassExpression": {
        if (node.type === "ClassDeclaration" && node.id) declareIn(scope, node.id.name, "class");
        const classScope = newScope(scope, false);
        scopeOf.set(node, classScope);
        if (node.type === "ClassExpression" && node.id) classScope.names.set(node.id.name, "class");
        collect(node.superClass, classScope);
        collect(node.body, classScope);
        return;
      }
      case "BlockStatement": {
        const block = newScope(scope, false);
        scopeOf.set(node, block);
        node.body.forEach((child) => collect(child, block));
        return;
      }
      case "ForStatement":
      case "ForInStatement":
      case "ForOfStatement": {
        const loop = newScope(scope, false);
        scopeOf.set(node, loop);
        eachChild(node, (child) => collect(child, loop));
        return;
      }
      case "CatchClause": {
        const catchScope = newScope(scope, false);
        scopeOf.set(node, catchScope);
        declarePattern(node.param, catchScope, "catch");
        collect(node.body, catchScope);
        return;
      }
      case "SwitchStatement": {
        const switchScope = newScope(scope, false);
        scopeOf.set(node, switchScope);
        collect(node.discriminant, switchScope);
        node.cases.forEach((c) => collect(c, switchScope));
        return;
      }
      default:
        eachChild(node, (child) => collect(child, scope));
    }
  }

  function eachChild(node, visit) {
    for (const key of Object.keys(node)) {
      if (key === "type" || key === "start" || key === "end" || key === "loc") continue;
      const value = node[key];
      if (Array.isArray(value)) {
        value.forEach((child) => {
          if (child && typeof child.type === "string") visit(child);
        });
      } else if (value && typeof value.type === "string") {
        visit(value);
      }
    }
  }

  collect(ast, programScope);

  // ---- pass 2: references ----
  const findings = new Map();
  const fnStack = [];

  function resolves(name, scope) {
    for (let s = scope; s; s = s.parent) {
      if (s.names.has(name)) return true;
    }
    return browserGlobals.has(name);
  }

  function report(name, node, kind) {
    if (resolves(name, scopeOf.get(node) || programScope)) return;
    if (!findings.has(name)) findings.set(name, []);
    findings.get(name).push({
      line: node.loc.start.line + lineOffset,
      fn: (fnPrefix || "") + (fnStack.length ? fnStack[fnStack.length - 1] : "<top level>"),
      kind
    });
  }

  function walkPattern(pattern) {
    if (!pattern) return;
    switch (pattern.type) {
      case "Identifier":
        return;
      case "ObjectPattern":
        pattern.properties.forEach((prop) => {
          if (prop.type === "RestElement") {
            walkPattern(prop.argument);
          } else {
            if (prop.computed) walk(prop.key, true);
            walkPattern(prop.value);
          }
        });
        return;
      case "ArrayPattern":
        pattern.elements.forEach((el) => walkPattern(el));
        return;
      case "AssignmentPattern":
        walkPattern(pattern.left);
        walk(pattern.right, true);
        return;
      case "RestElement":
        walkPattern(pattern.argument);
        return;
      default:
        walk(pattern, true);
    }
  }

  function walk(node, isRefTarget) {
    if (!node || typeof node.type !== "string") return;

    switch (node.type) {
      case "Identifier":
        if (isRefTarget !== false) report(node.name, node, "read");
        return;
      case "MemberExpression":
        walk(node.object, true);
        if (node.computed) walk(node.property, true);
        return;
      case "Property":
      case "PropertyDefinition":
      case "MethodDefinition":
        if (node.computed) walk(node.key, true);
        if (node.value) walk(node.value, true);
        return;
      case "LabeledStatement":
        walk(node.body, true);
        return;
      case "BreakStatement":
      case "ContinueStatement":
        return;
      case "FunctionDeclaration":
      case "FunctionExpression":
      case "ArrowFunctionExpression": {
        const label = node.id && node.id.name
          ? node.id.name
          : (node.parentMethod || "<anonymous>");
        fnStack.push(label);
        node.params.forEach((param) => walkPattern(param));
        walk(node.body, true);
        fnStack.pop();
        return;
      }
      case "ClassDeclaration":
      case "ClassExpression":
        walk(node.superClass, true);
        walk(node.body, true);
        return;
      case "VariableDeclarator":
        walkPattern(node.id);
        walk(node.init, true);
        return;
      case "CatchClause":
        walkPattern(node.param);
        walk(node.body, true);
        return;
      case "AssignmentExpression":
        if (node.left.type === "Identifier") {
          report(node.left.name, node.left, "assigned");
          walk(node.right, true);
          return;
        }
        walkPattern(node.left);
        walk(node.right, true);
        return;
      case "UpdateExpression":
        if (node.argument.type === "Identifier") report(node.argument.name, node.argument, "read");
        else walk(node.argument, true);
        return;
      case "ObjectPattern":
      case "ArrayPattern":
      case "AssignmentPattern":
      case "RestElement":
        walkPattern(node);
        return;
      default:
        eachChild(node, (child) => walk(child, true));
    }
  }

  // Name object/class member functions so reports are readable.
  (function tagMembers(node) {
    if (!node || typeof node.type !== "string") return;
    eachChild(node, (child) => {
      if (!child || typeof child.type !== "string") return;
      if ((child.type === "FunctionExpression" || child.type === "ArrowFunctionExpression")
        && !child.id && node.type === "Property" && node.key && !node.computed) {
        child.parentMethod = node.key.name || node.key.value || "<member>";
      }
      tagMembers(child);
    });
  })(ast);

  ast.body.forEach((stmt) => walk(stmt, true));

  return {
    displayPath,
    lines: src.split("\n").length,
    findings
  };
}

function displayNameOf(file) {
  return path.relative(repoRoot, file).split(path.sep).join("/");
}

const inlineScriptPattern = /<script\b([^>]*)>([\s\S]*?)<\/script>/gi;

// Returns "script", "module", or "" when the block is not JavaScript.
function javascriptSourceType(attributes) {
  const match = /\btype\s*=\s*["']?([^"'\s>]+)["']?/i.exec(attributes || "");
  if (!match) return "script";
  const type = match[1].toLowerCase();
  if (type === "module") return "module";
  if (type === "text/javascript" || type === "application/javascript"
    || type === "application/ecmascript" || type === "text/ecmascript") {
    return "script";
  }
  return "";
}

function checkJavaScriptFile(acorn, file) {
  return analyze(acorn, fs.readFileSync(file, "utf8"), displayNameOf(file), 0, "", "script");
}

function checkHtmlFile(acorn, file) {
  const html = fs.readFileSync(file, "utf8");
  const displayPath = displayNameOf(file);
  const parts = [];
  let block = 0;
  let match;
  inlineScriptPattern.lastIndex = 0;
  while ((match = inlineScriptPattern.exec(html)) !== null) {
    const attributes = match[1] || "";
    if (/\bsrc\s*=/i.test(attributes)) continue;
    const sourceType = javascriptSourceType(attributes);
    if (!sourceType) continue;
    const body = match[2] || "";
    if (!body.trim()) continue;
    block += 1;
    const openTagLength = match[0].indexOf(">") + 1;
    const lineOffset = html.slice(0, match.index + openTagLength).split("\n").length - 1;
    const result = analyze(acorn, body, displayPath, lineOffset, "script #" + block + " ", sourceType);
    if (!result) return null;
    parts.push(result);
  }

  const findings = new Map();
  parts.forEach((part) => {
    part.findings.forEach((hits, name) => {
      if (!findings.has(name)) findings.set(name, []);
      findings.get(name).push(...hits);
    });
  });

  return {
    displayPath,
    lines: html.split("\n").length,
    findings,
    blocks: parts.length
  };
}

function main() {
  const args = process.argv.slice(2).filter((arg) => !arg.startsWith("-"));
  let files = args.map((arg) => path.resolve(process.cwd(), arg));
  if (!files.length) {
    if (!fs.existsSync(webDir)) {
      console.error("Web source directory not found: " + webDir);
      process.exit(2);
    }
    files = fs.readdirSync(webDir)
      .filter((name) => name.endsWith(".js") || name.endsWith(".html"))
      .sort()
      .map((name) => path.join(webDir, name));
  }

  const acorn = loadAcorn();
  let totalFindings = 0;
  let totalLines = 0;
  let totalBlocks = 0;

  files.forEach((file) => {
    const isHtml = /\.html?$/i.test(file);
    const result = isHtml ? checkHtmlFile(acorn, file) : checkJavaScriptFile(acorn, file);
    if (!result) process.exit(2);
    totalLines += result.lines;
    totalBlocks += result.blocks || 0;
    if (!result.findings.size) return;
    const entries = [...result.findings.entries()]
      .sort((a, b) => a[0].localeCompare(b[0]));
    console.log("\n" + result.displayPath);
    entries.forEach(([name, hits]) => {
      totalFindings += hits.length;
      const kinds = [...new Set(hits.map((hit) => hit.kind))].join("/");
      console.log("  " + name + "  [" + kinds + "] x" + hits.length);
      hits.slice(0, 6).forEach((hit) => {
        console.log("    line " + hit.line + " in " + hit.fn);
      });
      if (hits.length > 6) console.log("    ... " + (hits.length - 6) + " more");
    });
  });

  if (totalFindings) {
    console.log("\n" + totalFindings + " undeclared identifier uses in "
      + files.length + " file(s). Declare each value in the function that reads it,"
      + " or share it through a helper.");
    process.exit(1);
  }
  console.log("Scope check passed: " + files.length + " file(s), "
    + totalLines + " lines, " + totalBlocks + " inline script block(s),"
    + " no undeclared identifiers.");
}

main();
