#!/usr/bin/env bash
set -euo pipefail

# Local dry-run tests for scripts/classify-indexes-deploy-error.mjs and the
# workflow's Step (a) retry / skip / fail handling.
# Run: bash scripts/test-deploy-indexes-handling.sh

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CLASSIFIER="$ROOT_DIR/scripts/classify-indexes-deploy-error.mjs"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

assert_decision() {
  local name="$1"
  local expected="$2"
  local sample_log="$3"

  local log_file="$TMP_DIR/${name}.log"
  printf '%s\n' "$sample_log" > "$log_file"

  local actual
  actual="$(node "$CLASSIFIER" --log-file "$log_file")"
  if [ "$actual" != "$expected" ]; then
    echo "FAIL [$name]: expected decision '$expected', got '$actual'" >&2
    exit 1
  fi
  echo "PASS [classifier:$name] -> $actual"
}

# 1. Unit assertions across all required error classes
assert_decision "enterprise_400" "skip" \
  "HTTP Error: 400, Enterprise Edition does not support updating field index configuration."

assert_decision "enterprise_case_insensitive" "skip" \
  "Error on PUT .../collectionGroups/childSummaries/fields/guardianUids: enterprise edition does not support field overrides"

assert_decision "forbidden_403" "fail" \
  "HTTP Error: 403, The caller does not have permission"

assert_decision "transient_503" "retry" \
  "HTTP Error: 503, The service is currently unavailable."

assert_decision "transient_etimedout" "retry" \
  "FetchError: request to https://firestore.googleapis.com failed, reason: connect ETIMEDOUT"

assert_decision "conflict_409" "fail" \
  "HTTP Error: 409, Requested entity already exists"

assert_decision "other_400" "fail" \
  "HTTP Error: 400, Invalid field path in firestore.indexes.json"

assert_decision "unknown_error" "fail" \
  "Unexpected CLI termination with unknown failure"

# 2. Dry-run of the exact Step (a) bash loop (zero network/sleeps)
simulate_step_a() {
  local mode="$1"
  local attempt=0
  local max_attempts=3
  local log_file="$TMP_DIR/sim_${mode}.log"
  local sim_status=""
  local sim_exit=0

  for attempt in $(seq 1 "$max_attempts"); do
    set +e
    case "$mode" in
      enterprise)
        printf '%s\n' "HTTP Error: 400, Enterprise Edition does not support updating field index configuration." > "$log_file"
        sim_exit=1
        ;;
      err_403)
        printf '%s\n' "HTTP Error: 403, Caller does not have permission." > "$log_file"
        sim_exit=1
        ;;
      err_409)
        printf '%s\n' "HTTP Error: 409, Index already exists." > "$log_file"
        sim_exit=1
        ;;
      err_other_400)
        printf '%s\n' "HTTP Error: 400, Malformed index configuration." > "$log_file"
        sim_exit=1
        ;;
      err_503_then_ok)
        if [ "$attempt" -eq 1 ]; then
          printf '%s\n' "HTTP Error: 503, The service is currently unavailable." > "$log_file"
          sim_exit=1
        else
          printf '%s\n' "Deploy complete!" > "$log_file"
          sim_exit=0
        fi
        ;;
      err_503_exhaust)
        printf '%s\n' "HTTP Error: 503, unavailable" > "$log_file"
        sim_exit=1
        ;;
    esac
    set -e

    if [ "$sim_exit" -eq 0 ]; then
      sim_status="deployed:$attempt"
      break
    fi

    local decision
    decision="$(node "$CLASSIFIER" --log-file "$log_file")"
    case "$decision" in
      skip)
        sim_status="skipped:enterprise"
        break
        ;;
      retry)
        if [ "$attempt" -lt "$max_attempts" ]; then
          continue
        fi
        sim_status="failed:retry-exhausted"
        return 1
        ;;
      *)
        sim_status="failed:${decision}:attempt${attempt}"
        return 1
        ;;
    esac
  done

  printf '%s\n' "$sim_status"
  return 0
}

out="$(simulate_step_a enterprise)"
[ "$out" = "skipped:enterprise" ] || { echo "FAIL sim enterprise: $out" >&2; exit 1; }
echo "PASS [sim:enterprise] -> $out (non-fatal skip)"

out="$(simulate_step_a err_503_then_ok)"
[ "$out" = "deployed:2" ] || { echo "FAIL sim 503 retry->ok: $out" >&2; exit 1; }
echo "PASS [sim:503_then_ok] -> $out"

for fail_case in err_403 err_409 err_other_400 err_503_exhaust; do
  set +e
  ( simulate_step_a "$fail_case" ) > "$TMP_DIR/${fail_case}.out"
  rc=$?
  set -e
  if [ "$rc" -eq 0 ]; then
    echo "FAIL [sim:$fail_case]: expected non-zero exit, got 0" >&2
    exit 1
  fi
  echo "PASS [sim:$fail_case] -> exited $rc as expected"
done

# 3. Smoke-check parseDatabaseEdition in check-firestore-edition.mjs
ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
ROOT_DIR="$ROOT_DIR" node -e '
  import { pathToFileURL } from "node:url";
  import path from "node:path";
  import assert from "node:assert/strict";
  const mod = await import(pathToFileURL(path.join(process.env.ROOT_DIR, "scripts/check-firestore-edition.mjs")).href);
  assert.equal(mod.parseDatabaseEdition({ databaseEdition: "ENTERPRISE" }), "ENTERPRISE");
  assert.equal(mod.parseDatabaseEdition({ databaseEdition: "STANDARD" }), "STANDARD");
  assert.equal(mod.parseDatabaseEdition({}), "UNKNOWN");
  console.log("PASS [preflight:parseDatabaseEdition]");
' --input-type=module

echo "ALL_TESTS_PASSED"
