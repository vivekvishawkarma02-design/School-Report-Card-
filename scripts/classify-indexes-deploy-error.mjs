#!/usr/bin/env node
/**
 * Classifies `firebase deploy --only firestore:indexes` failure logs into one
 * of three explicit actions:
 *   - "skip"  : Database is Firestore Enterprise Edition (HTTP 400
 *               "Enterprise Edition does not support..."); treat as non-fatal
 *               warning so the rules release can proceed.
 *   - "retry" : Transient failure (503 / unavailable / ETIMEDOUT / ECONNRESET /
 *               EAI_AGAIN / socket hang up); retry with backoff.
 *   - "fail"  : Any other non-retryable error (403, 409, other 400, unknown);
 *               fail the workflow loudly.
 */

import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";

const ENTERPRISE_UNSUPPORTED_RE = /enterprise edition does not support/i;
const NON_RETRYABLE_HTTP_RE =
  /HTTP Error:\s*(400|401|403|404|409)\b|\b(?:status|code)\s*[:=]\s*(400|401|403|404|409)\b|PERMISSION_DENIED|ALREADY_EXISTS|FAILED_PRECONDITION/i;
const TRANSIENT_RE =
  /\b503\b|unavailable|ETIMEDOUT|ECONNRESET|EAI_AGAIN|socket hang up/i;

export function classifyIndexesDeployError(logText = "") {
  const text = String(logText || "");

  // Must run BEFORE generic 400/403/409 matching because the Enterprise API
  // returns HTTP Error 400 with "Enterprise Edition does not support ...".
  if (ENTERPRISE_UNSUPPORTED_RE.test(text)) {
    return {
      action: "skip",
      reason: "enterprise-edition",
      message:
        "Firestore Enterprise Edition does not accept field-index overrides; skipping indexes deploy with warning and continuing to rules release.",
    };
  }

  if (NON_RETRYABLE_HTTP_RE.test(text)) {
    return {
      action: "fail",
      reason: "non-retryable-http",
      message: "Non-retryable HTTP/API error (400/401/403/404/409) during indexes deploy.",
    };
  }

  if (TRANSIENT_RE.test(text)) {
    return {
      action: "retry",
      reason: "transient",
      message: "Transient service/network error (503/unavailable/ETIMEDOUT/ECONNRESET).",
    };
  }

  return {
    action: "fail",
    reason: "unknown-non-retryable",
    message: "Unclassified non-retryable error during indexes deploy.",
  };
}

function parseArgs(argv) {
  const opts = { logFile: "", json: false, stdin: false };
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if (arg === "--log-file" && argv[i + 1]) {
      opts.logFile = argv[++i];
    } else if (arg === "--json") {
      opts.json = true;
    } else if (arg === "--stdin") {
      opts.stdin = true;
    }
  }
  return opts;
}

function runCli() {
  const opts = parseArgs(process.argv.slice(2));
  let logText = "";
  if (opts.logFile) {
    logText = fs.readFileSync(path.resolve(opts.logFile), "utf8");
  } else {
    logText = fs.readFileSync(0, "utf8");
  }

  const result = classifyIndexesDeployError(logText);
  if (opts.json) {
    process.stdout.write(`${JSON.stringify(result)}\n`);
  } else {
    process.stdout.write(`${result.action}\n`);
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
