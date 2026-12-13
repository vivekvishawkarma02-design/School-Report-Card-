#!/usr/bin/env node
/**
 * Unit tests for scripts/check-firestore-rules-functions.mjs.
 * Run: node --test scripts/test-check-firestore-rules-functions.mjs
 */

import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { execFileSync } from "node:child_process";
import { analyzeRulesFunctions } from "./check-firestore-rules-functions.mjs";

const SCRIPT_PATH = path.resolve("scripts/check-firestore-rules-functions.mjs");

test("counts functions accurately across database, org, nested match scopes, ignoring comments & strings", () => {
  const sample = `
rules_version = '2';
// function fakeTop() { return true; }
service cloud.firestore {
  function svcHelper() { return true; }
  match /databases/{database}/documents {
    /* function fakeBlockComment() { return false; } */
    function isAuth() {
      let s = "function fakeInString() { return true; }";
      let m = {'a': 1, 'b': 2};
      return request.auth != null && s != "" && m.size() == 2;
    }
    function me() { return request.auth.uid; }

    match /organisations/{O} {
      function orgHelper() { return isAuth(); }
      match /students/{I} {
        function validStu() { return me() != ''; }
        function stuSub() { return validStu(); }
        allow read: if orgHelper() && stuSub();
      }
      match /fees/{I} {
        function validFee() { return true; }
        allow read: if validFee();
      }
    }
  }
}
`;
  const stats = analyzeRulesFunctions(sample);
  assert.equal(stats.totalFunctions, 7);
  assert.equal(stats.serviceLevelCount, 1);
  assert.equal(stats.databaseScopeCount, 2);
  assert.equal(stats.databaseAndAboveCount, 3);
  assert.equal(stats.maxScopeCount, 2);

  const byScope = new Map(stats.scopes.map((s) => [s.scope, s.count]));
  assert.equal(byScope.get("service cloud.firestore"), 1);
  assert.equal(byScope.get("/databases/{database}/documents"), 2);
  assert.equal(byScope.get("/databases/{database}/documents/organisations/{O}"), 1);
  assert.equal(byScope.get("/databases/{database}/documents/organisations/{O}/students/{I}"), 2);
  assert.equal(byScope.get("/databases/{database}/documents/organisations/{O}/fees/{I}"), 1);
});

test("CLI passes when database and match scopes are within limit, and fails when exceeded", () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "fn-guard-test-"));
  try {
    const okRules = path.join(tmpDir, "ok.rules");
    fs.writeFileSync(
      okRules,
      `rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function a() { return true; }
    function b() { return true; }
    match /items/{I} {
      function c() { return a() && b(); }
      function d() { return c(); }
      allow read: if d();
    }
  }
}
`,
      "utf8"
    );

    const outOk = execFileSync("node", [SCRIPT_PATH, okRules, "2"], { encoding: "utf8" });
    assert.match(outOk, /databaseScope=2/);
    assert.match(outOk, /OK:/);

    // Lowering limit to 1 must fail with exit code 2
    let failed = false;
    try {
      execFileSync("node", [SCRIPT_PATH, okRules, "1"], { encoding: "utf8", stdio: "pipe" });
    } catch (err) {
      failed = true;
      assert.equal(err.status, 2);
      assert.match(err.stderr, /FAIL:/);
    }
    assert.ok(failed, "Expected guard to fail when scope count exceeds limit");

    // A nested match block exceeding limit must also fail even when databaseScope <= limit
    const bloatedMatch = path.join(tmpDir, "bloated-match.rules");
    fs.writeFileSync(
      bloatedMatch,
      `rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function top1() { return true; }
    match /organisations/{O} {
      function m1() { return top1(); }
      function m2() { return m1(); }
      function m3() { return m2(); }
      allow read: if m3();
    }
  }
}
`,
      "utf8"
    );
    let nestedFailed = false;
    try {
      execFileSync("node", [SCRIPT_PATH, bloatedMatch, "2"], { encoding: "utf8", stdio: "pipe" });
    } catch (err) {
      nestedFailed = true;
      assert.equal(err.status, 2);
      assert.match(err.stderr, /organisations\/\{O\}/);
    }
    assert.ok(nestedFailed, "Expected guard to fail when a nested match block exceeds limit");
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test("release-firestore-rules emits loud per-scope diagnostic on HTTP 400 'too complex to compile'", async () => {
  const { formatTooComplexCompileDiagnostic } = await import("./release-firestore-rules.mjs");
  const sampleRules = `rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function a() { return true; }
    function b() { return true; }
    match /organisations/{O} {
      function c() { return a() && b(); }
      allow read: if c();
    }
  }
}
`;

  const err400 = new Error("HTTP 400 Bad Request");
  err400.httpStatus = 400;
  err400.responseBody = JSON.stringify({
    error: {
      code: 400,
      status: "INVALID_ARGUMENT",
      message: "Ruleset is too complex to compile. Reduce the number of functions declared in the same scope.",
    },
  });

  const diag = formatTooComplexCompileDiagnostic(err400, "firestore.rules", sampleRules, 100);
  assert.ok(diag, "Expected non-null diagnostic for HTTP 400 too complex to compile");
  assert.match(diag, /^::error::/);
  assert.match(diag, /databaseScope=2/);
  assert.match(diag, /maxScope=2/);
  assert.match(diag, /docs\/RULES_FUNCTION_INVENTORY\.md/);
  assert.match(diag, /Top scopes by function declarations:/);

  // Unrelated 400 or 403 must return null (no false-positive diagnostic)
  const other400 = { httpStatus: 400, responseBody: "Syntax error at line 1" };
  assert.equal(formatTooComplexCompileDiagnostic(other400, "firestore.rules", sampleRules, 100), null);
  const err403 = { httpStatus: 403, responseBody: "too complex to compile" };
  assert.equal(formatTooComplexCompileDiagnostic(err403, "firestore.rules", sampleRules, 100), null);
});

