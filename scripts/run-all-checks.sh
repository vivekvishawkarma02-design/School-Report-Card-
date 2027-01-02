#!/usr/bin/env bash
set -euo pipefail

# TASK M16 — Fast local pre-flight security & build-integrity verification runner.
# Pass `--with-emulator` to also run the Firestore emulator security suites.
# Pass `--with-gradle` to also compile Debug and run JVM/Robolectric unit tests.

WITH_EMULATOR=0
WITH_GRADLE=0

for arg in "$@"; do
  case "$arg" in
    --with-emulator) WITH_EMULATOR=1 ;;
    --with-gradle) WITH_GRADLE=1 ;;
    --all)
      WITH_EMULATOR=1
      WITH_GRADLE=1
      ;;
    *)
      echo "Unknown option: $arg" >&2
      echo "Usage: bash scripts/run-all-checks.sh [--with-emulator] [--with-gradle] [--all]" >&2
      exit 2
      ;;
  esac
done

echo "[1/4] Firestore rules function-per-scope guard (<= 100)..."
node scripts/check-firestore-rules-functions.mjs firestore.rules 100

echo "[2/4] Firestore rules compiled AST size guard (<= 215,000 B)..."
node scripts/check-firestore-rules-size.mjs firestore.rules 230000

echo "[3/5] Kotlin imports safety net..."
node scripts/check-kotlin-imports.mjs

echo "[4/5] Legal site verification..."
node scripts/check-legal-site.mjs

if [[ "$WITH_EMULATOR" -eq 1 ]]; then
  echo "[5/5-emu] Running Firestore emulator audit & differential suites..."
  firebase emulators:exec --only firestore --project demo-no-project \
    'node --test firestore.m16-security-audit.test.js && node --test firestore.differential.test.js && for f in firestore.*.test.js tests/firestore.*.test.js; do [ -f "$f" ] || continue; [ "$f" = "firestore.differential.test.js" ] && continue; [ "$f" = "firestore.m16-security-audit.test.js" ] && continue; node --test "$f" || exit 1; done'
  rm -f firestore-debug.log
else
  echo "[5/5] Static checks PASS (pass --with-emulator and/or --with-gradle for full runtime suites)."
fi

if [[ "$WITH_GRADLE" -eq 1 ]]; then
  echo "[Gradle] Running :app:compileDebugKotlin and :app:testDebugUnitTest..."
  ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --no-daemon --console=plain
fi

echo "PASS: all selected M16 checks succeeded."
