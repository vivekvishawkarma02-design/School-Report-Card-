#!/usr/bin/env node
/**
 * Counts `function` declarations per scope in a Firestore security rules file
 * (root/service/database level vs inside each `match` block) and fails if the
 * database-level scope (or any single scope) exceeds the configured limit
 * (default: 100).
 *
 * Why: The local Firestore emulator accepts hundreds of functions in one scope,
 * while the production Firebase Rules compiler (`firebaserules.googleapis.com`)
 * rejects rulesets with HTTP 400 INVALID_ARGUMENT:
 *   "Ruleset is too complex to compile. Reduce the number of functions declared
 *    in the same scope (for example, at the service or database level), or move
 *    helper functions into the match blocks that use them."
 *
 * Usage:
 *   node scripts/check-firestore-rules-functions.mjs [rulesFile] [maxPerScope]
 *   node scripts/check-firestore-rules-functions.mjs --file firestore.rules --limit 100 [--json]
 */

import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";

const DEFAULT_LIMIT = 100;

/**
 * Strip comments and replace string literals with spaces while preserving
 * newlines and brace structure so regex/brace scanning is exact.
 */
function sanitizeRulesSource(src) {
  const out = [];
  let i = 0;
  const n = src.length;
  while (i < n) {
    const ch = src[i];
    const next = src[i + 1];
    // Line comment
    if (ch === "/" && next === "/") {
      while (i < n && src[i] !== "\n") {
        out.push(" ");
        i += 1;
      }
      continue;
    }
    // Block comment
    if (ch === "/" && next === "*") {
      out.push(" ", " ");
      i += 2;
      while (i < n && !(src[i] === "*" && src[i + 1] === "/")) {
        out.push(src[i] === "\n" ? "\n" : " ");
        i += 1;
      }
      if (i < n) {
        out.push(" ", " ");
        i += 2;
      }
      continue;
    }
    // String literal ('...' or "...")
    if (ch === "'" || ch === '"') {
      const quote = ch;
      out.push(" ");
      i += 1;
      while (i < n) {
        if (src[i] === "\\") {
          out.push(" ", " ");
          i += 2;
          continue;
        }
        if (src[i] === quote) {
          out.push(" ");
          i += 1;
          break;
        }
        out.push(src[i] === "\n" ? "\n" : " ");
        i += 1;
      }
      continue;
    }
    out.push(ch);
    i += 1;
  }
  return out.join("");
}

function normalizeMatchPath(rawPath) {
  const trimmed = rawPath.trim().replace(/\s+/g, "");
  return trimmed.startsWith("/") ? trimmed : `/${trimmed}`;
}

/**
 * Parses scope blocks and counts `function` declarations per scope.
 */
export function analyzeRulesFunctions(rulesText) {
  const clean = sanitizeRulesSource(rulesText);
  const scopes = new Map();
  const ensureScope = (label, kind) => {
    if (!scopes.has(label)) {
      scopes.set(label, { scope: label, kind, count: 0, functions: [] });
    }
    return scopes.get(label);
  };

  // Stack entries: { kind: 'root'|'service'|'match'|'function'|'other', label: string, matchPath: string }
  const stack = [{ kind: "root", label: "<root>", matchPath: "" }];
  ensureScope("<root>", "root");

  const currentScopeEntry = () => {
    for (let k = stack.length - 1; k >= 0; k -= 1) {
      if (stack[k].kind === "match" || stack[k].kind === "service" || stack[k].kind === "root") {
        return stack[k];
      }
    }
    return stack[0];
  };

  let i = 0;
  const n = clean.length;
  let pendingBlock = null; // { kind, label, matchPath, fnName? }

  const isIdentStart = (c) => /[A-Za-z_]/.test(c);
  const isIdentChar = (c) => /[A-Za-z0-9_]/.test(c);

  while (i < n) {
    const ch = clean[i];

    // Inside a function body, only track balanced braces (nested functions aren't valid in rules,
    // and map literals `{ ... }` must not be misread as scopes).
    const insideFunction = stack.some((s) => s.kind === "function");

    if (ch === "{") {
      if (!insideFunction && pendingBlock) {
        if (pendingBlock.kind === "function") {
          const owner = currentScopeEntry();
          const rec = ensureScope(owner.label, owner.kind);
          rec.count += 1;
          rec.functions.push(pendingBlock.fnName);
        } else if (pendingBlock.kind === "match" || pendingBlock.kind === "service") {
          ensureScope(pendingBlock.label, pendingBlock.kind);
        }
        stack.push(pendingBlock);
        pendingBlock = null;
      } else {
        stack.push({ kind: "other", label: "", matchPath: currentScopeEntry().matchPath });
      }
      i += 1;
      continue;
    }

    if (ch === "}") {
      if (stack.length > 1) {
        stack.pop();
      }
      pendingBlock = null;
      i += 1;
      continue;
    }

    if (!insideFunction && isIdentStart(ch)) {
      const prev = i > 0 ? clean[i - 1] : " ";
      if (!isIdentChar(prev) && prev !== ".") {
        let j = i;
        while (j < n && isIdentChar(clean[j])) j += 1;
        const word = clean.slice(i, j);

        if (word === "service") {
          const braceIdx = clean.indexOf("{", j);
          if (braceIdx !== -1) {
            const svcName = clean.slice(j, braceIdx).trim().replace(/\s+/g, " ");
            pendingBlock = {
              kind: "service",
              label: `service ${svcName}`,
              matchPath: "",
            };
            i = braceIdx;
            continue;
          }
        } else if (word === "match") {
          const afterMatch = clean.slice(j);
          const mPath = afterMatch.match(
            /^\s*((?:\/?(?:[A-Za-z0-9_.\-*]+|\{[A-Za-z_][A-Za-z0-9_]*(?:=\*\*)?\}))+)\s*\{/
          );
          if (mPath) {
            const rel = normalizeMatchPath(mPath[1]);
            const parentPath = currentScopeEntry().matchPath;
            const fullPath = `${parentPath}${rel}`;
            pendingBlock = {
              kind: "match",
              label: fullPath,
              matchPath: fullPath,
            };
            i = j + mPath[0].length - 1;
            continue;
          }
        } else if (word === "function") {
          const afterFn = clean.slice(j);
          const m = afterFn.match(/^\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(/);
          if (m) {
            const fnName = m[1];
            const braceIdx = clean.indexOf("{", j + m[0].length);
            if (braceIdx !== -1) {
              pendingBlock = {
                kind: "function",
                label: fnName,
                fnName,
                matchPath: currentScopeEntry().matchPath,
              };
              i = braceIdx;
              continue;
            }
          }
        }
        i = j;
        continue;
      }
    }

    i += 1;
  }

  const scopeList = [...scopes.values()]
    .filter((s) => s.count > 0 || s.scope === "/databases/{database}/documents")
    .sort((a, b) => b.count - a.count || a.scope.localeCompare(b.scope));

  const totalFunctions = scopeList.reduce((acc, s) => acc + s.count, 0);
  const dbScopeEntry = scopes.get("/databases/{database}/documents") || {
    scope: "/databases/{database}/documents",
    kind: "match",
    count: 0,
    functions: [],
  };
  const serviceLevelCount = [...scopes.values()]
    .filter((s) => s.kind === "root" || s.kind === "service")
    .reduce((acc, s) => acc + s.count, 0);
  const databaseAndAboveCount = dbScopeEntry.count + serviceLevelCount;
  const maxScopeEntry = scopeList[0] || { scope: "<none>", count: 0 };

  return {
    totalFunctions,
    databaseScopeCount: dbScopeEntry.count,
    serviceLevelCount,
    databaseAndAboveCount,
    maxScope: maxScopeEntry.scope,
    maxScopeCount: maxScopeEntry.count,
    scopes: scopeList,
    totalScopesWithFunctions: scopeList.filter((s) => s.count > 0).length,
  };
}

function parseCliArgs(argv) {
  const opts = {
    rulesFile: "firestore.rules",
    limit: Number.parseInt(process.env.MAX_RULES_SCOPE_FUNCTIONS || String(DEFAULT_LIMIT), 10),
    json: false,
    top: 15,
  };
  const positionals = [];
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if ((arg === "--file" || arg === "-f") && argv[i + 1]) {
      opts.rulesFile = argv[++i];
    } else if ((arg === "--limit" || arg === "-l") && argv[i + 1]) {
      opts.limit = Number.parseInt(argv[++i], 10);
    } else if (arg === "--top" && argv[i + 1]) {
      opts.top = Number.parseInt(argv[++i], 10);
    } else if (arg === "--json") {
      opts.json = true;
    } else if (!arg.startsWith("-")) {
      positionals.push(arg);
    }
  }
  if (positionals[0]) opts.rulesFile = positionals[0];
  if (positionals[1]) opts.limit = Number.parseInt(positionals[1], 10);
  if (!Number.isFinite(opts.limit) || opts.limit <= 0) {
    throw new Error(`Invalid function limit: ${opts.limit}`);
  }
  return opts;
}

export function formatReport(fileName, stats, limit, topN = 15) {
  const lines = [];
  lines.push(
    `[rules-fn-guard] file=${fileName} totalFunctions=${stats.totalFunctions} databaseScope=${stats.databaseScopeCount} serviceLevel=${stats.serviceLevelCount} maxScopeCount=${stats.maxScopeCount} maxScope=${stats.maxScope} limit=${limit}`
  );
  lines.push("Top scopes by function declarations:");
  const nonEmpty = stats.scopes.filter((s) => s.count > 0);
  if (nonEmpty.length === 0) {
    lines.push("  (no function declarations found)");
  } else {
    for (const entry of nonEmpty.slice(0, topN)) {
      lines.push(`  ${String(entry.count).padStart(4)}  ${entry.scope}`);
    }
  }
  return lines.join("\n");
}

function runCli() {
  const opts = parseCliArgs(process.argv.slice(2));
  const resolved = path.resolve(opts.rulesFile);
  if (!fs.existsSync(resolved)) {
    console.error(`ERROR: Rules file not found: ${resolved}`);
    process.exit(1);
  }
  const src = fs.readFileSync(resolved, "utf8");
  const stats = analyzeRulesFunctions(src);

  if (opts.json) {
    console.log(JSON.stringify({ file: path.basename(resolved), limit: opts.limit, ...stats }, null, 2));
  } else {
    console.log(formatReport(path.basename(resolved), stats, opts.limit, opts.top));
  }

  const violations = [];
  if (stats.databaseAndAboveCount > opts.limit) {
    violations.push(
      `database/service-level scope has ${stats.databaseAndAboveCount} functions (database=${stats.databaseScopeCount}, service/root=${stats.serviceLevelCount}; limit=${opts.limit})`
    );
  }
  for (const s of stats.scopes) {
    if (s.scope !== "/databases/{database}/documents" && s.kind === "match" && s.count > opts.limit) {
      violations.push(`scope ${s.scope} has ${s.count} functions (limit=${opts.limit})`);
    }
  }

  if (violations.length > 0) {
    console.error(`FAIL: ${violations.join("; ")}.`);
    console.error(
      "Move local helper functions into the match blocks that use them; see docs/RULES_FUNCTION_INVENTORY.md."
    );
    process.exit(2);
  }

  if (!opts.json) {
    console.log(
      `OK: Function declarations per scope are within limit (databaseScope=${stats.databaseScopeCount}, maxScope=${stats.maxScopeCount} <= ${opts.limit}, total=${stats.totalFunctions}).`
    );
  }
}

const isMain = (() => {
  if (!process.argv[1]) return false;
  try {
    return import.meta.url === pathToFileURL(fs.realpathSync(process.argv[1])).href;
  } catch {
    return false;
  }
})();

if (isMain) {
  runCli();
}
