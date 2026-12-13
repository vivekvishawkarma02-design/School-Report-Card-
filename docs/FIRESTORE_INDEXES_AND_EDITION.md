# Firestore Database Edition & Indexes Guide

> **Named Database (`firebase.json`)**: `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`
> **Configured Edition**: **Firestore Enterprise Edition** (`databaseEdition: ENTERPRISE`)

---

## 1. Why `firestore:indexes` Deploy Returns HTTP 400 on Enterprise Edition

The production named database is running on **Firestore Enterprise Edition**. Unlike **Standard Edition**, Enterprise Edition does not support deploying field-level `fieldOverrides` configuration updates via the Firestore Admin field API:

```text
PUT .../databases/ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954/collectionGroups/childSummaries/fields/guardianUids?updateMask=indexConfig
HTTP Error: 400, Enterprise Edition does not support updating field index configuration.
```

Because `firestore:rules` uses the separate **Firebase Rules REST API (`firebaserules.googleapis.com`)** via `scripts/release-firestore-rules.mjs`, rule releases still work normally on Enterprise Edition and must **not** be blocked by an Enterprise `fieldOverrides` 400.

---

## 2. Why `firestore.indexes.json` Is Kept in the Repository

We intentionally keep `firestore.indexes.json` (both `fieldOverrides` blocks) in source control and **do not delete it**:
1. It is the exact configuration required for any **Standard Edition** staging/clone Firestore database.
2. It documents the collection-group array-contains index contracts that the companion apps depend on.
3. In `.github/workflows/deploy-firebase.yml`, Step **"Deploy Firestore indexes (best effort)"** detects Enterprise Edition via a read-only preflight (`scripts/check-firestore-edition.mjs`) or the `"Enterprise Edition does not support"` log classifier (`scripts/classify-indexes-deploy-error.mjs`), logs a `::warning::` explaining that indexes were skipped, and proceeds to **"Release Firestore rules"**. Any `403`, `409`, or unrelated `400` error still fails the workflow loudly.

---

## 3. Queries Requiring Collection-Group / Composite Indexes

| Query | Feature / Module | Required Index Scope |
|---|---|---|
| `db.collectionGroup("childSummaries").whereArrayContains("guardianUids", uid)` | **Parent App** (`PARENT_DATA_CONTRACT_V1.md` / `ParentLinkRepository`) — fetch all linked children across organisations | `childSummaries` (`COLLECTION_GROUP`) on `guardianUids` (`CONTAINS`) |
| `db.collectionGroup("busSummaries").whereArrayContains("driverUids", uid).whereEqualTo("status", "ACTIVE")` | **Transport (Driver) App** (`DRIVER_DATA_CONTRACT_V1.md` / `DRIVER_LINKING_FLOW.md`, M10) — fetch assigned active buses across organisations | `busSummaries` (`COLLECTION_GROUP`) on `driverUids` (`CONTAINS`) + `status` |
| `db.doc(".../busViewers/{busKey}").get()`, `db.doc(".../busLive/{busKey}").get()`, `db.collection(".../childSummaries").whereIn(FieldPath.documentId(), chunk10)` | **Live Bus & Viewer Allowlist** (M11 — Main App, Driver App, Parent App) | **NONE** — point document lookups and single-field `__name__` `IN` queries require **zero** composite or `fieldOverrides` indexes on Firestore Enterprise Edition |

---

## 4. What To Do If a Query Fails With `"The query requires an index"`

If a live client query throws `FAILED_PRECONDITION: The query requires an index` on Enterprise Edition:

1. **Direct error link (fastest)**: Copy the `https://console.firebase.google.com/...` URL printed directly in the exception / Android Logcat error and open it in a browser signed in as the Firebase project Owner — it pre-populates the exact collection group, fields, and query scope.
2. **Manual creation in Firebase Console**:
   - Open **Firebase Console → Firestore Database** and switch the database dropdown to `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`.
   - Open the **Indexes** tab → create the required index for the query fields and `COLLECTION_GROUP` scope (e.g., `childSummaries`: `guardianUids` Array-contains; `busSummaries`: `driverUids` Array-contains + `status` Ascending).

---

## 5. How to Check Your Database Edition in the Console

- **Firebase Console**: **Firestore Database** → select `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954` → the database overview / Settings header shows **Enterprise** vs **Standard**.
- **Google Cloud Console**: **Firestore → Databases** → inspect the **Edition** column (`Enterprise` vs `Standard`) next to `ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954`.
- **CLI (Owner/Viewer IAM)**:
  ```bash
  gcloud firestore databases describe \
    --database="ai-studio-android-cpirepor-c096c7ab-e70c-4a6e-a857-45480b7c6954" \
    --project="<FIREBASE_PROJECT_ID>"
  ```
  Look for `databaseEdition: ENTERPRISE` (or `STANDARD`).
