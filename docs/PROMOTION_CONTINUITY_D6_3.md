# TASK D6-3 — Printable Parent Link-Code Slips (PDF) & Old-Session `BusViewer` Cleanup

## 1. Part 1 Confirmation (Before Implementation)
- **Camera / QR libraries in Main:** **None.** Verified against `app/src/main/AndroidManifest.xml` (no `CAMERA` permission) and `app/build.gradle.kts` (no ZXing / ML Kit barcode / QR library). Slips are strictly text-only PDFs.
- **Link-code contract (`ParentLinkCodeModels.kt` & `firestore.rules:1982–1991`):**
  - Alphabet: `ABCDEFGHJKLMNPQRSTUVWXYZ23456789` (8 characters, no `0`/`O`/`1`/`I`).
  - TTL: `LINK_CODE_TTL_DAYS = 7` (unchanged; rules allow up to 31 days).
  - Max uses: `MAX_USES_PER_CODE = 4` (unchanged; rules guard `F8` allows `<= 4`).
  - Token format in existing WhatsApp share: `<orgId>~<CODE>`. On printable slips, school code and child code are printed separately as easy-to-type boxes.
- **Permission gate:** `ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(profile, schoolDocId)` (active `OWNER`, or `canAccessSchool` with `settings`, `students`, or `studentRegister` at `EDIT`). Applied to **both** UI entry visibility and direct ViewModel / batch-runner calls.
- **Unlinked detection:** Active student in the current active session where `childSummaries/{childKey}` is missing **or** `guardianUids` is empty.
- **Reuse before create:** Any existing `ParentLinkCodeRecord` with `isUsable(nowMs) == true` (non-revoked, unexpired, `usesLeft > 0`) is reused instead of creating a duplicate `parentLinkCodes` document.
- **Batch size & speed cap:** Limited to **1 class/section per run, max 200 students (`MAX_SLIPS_PER_BATCH = 200`)** because `ParentLinkRepository.createLinkCode` writes sequentially per student (`0` new Firestore call sites added; `FIRESTORE_CALL_SITES` remains `850`).
- **Flag rename rationale:** Design doc draft `promotion_qr_fallback_slips_enabled` (default `true`) was renamed to **`promotion_invite_slips_enabled`** with default **`false`**, because D6-3 intentionally produces text-only printable slips with **no QR codes** and keeps the feature safely off until rolled out.

## 2. Slip Word-Mockup (A4 Portrait, 4-Up 2×2 with Dashed Cut Lines)
```text
┌ - - - - - - - - - - - - - - - - - - ┐
│        [School Name from Settings]  │
│       [School Address from Settings]│
│ ─────────────────────────────────── │
│        अभिभावक ऐप से जुड़ें         │
│                                     │
│  छात्र: आरव शर्मा                    │
│  कक्षा: 5-A                         │
│                                     │
│  ┌───────────────────────────────┐  │
│  │          स्कूल कोड            │  │
│  │          AB123456             │  │
│  └───────────────────────────────┘  │
│                                     │
│  ┌───────────────────────────────┐  │
│  │        बच्चे का लिंक कोड       │  │
│  │          WXYZ 2345            │  │
│  └───────────────────────────────┘  │
│                                     │
│         वैध: 30 Dec 2026 तक         │
│         अधिकतम 4 बार उपयोग          │
│ ─────────────────────────────────── │
│  कैसे जोड़ें:                        │
│  1. अभिभावक ऐप खोलें।               │
│  2. ऊपर दिया स्कूल कोड दर्ज करें।   │
│  3. बच्चे का लिंक कोड दर्ज करें।     │
└ - - - - - - - - - - - - - - - - - - ┘
```
Privacy contents on each slip: ONLY child name, class/section, school name/address (from settings), school code (`OrgCodeGenerator.displayCode`), child link code (`XXXX XXXX`), IST expiry date (`Asia/Kolkata`), remaining usage limit, and 3 simple steps. Zero fees, marks, roll/admission numbers, phone numbers, or other child/guardian info. Optional final summary page shows counts (new, reused, skipped already linked, deferred, failed + child name/reason only in PDF — never logged).

## 3. Part 4 — Old-Session `BusViewer` Cleanup Verdict
- **D6-1 status:** `BusViewerEngine.buildViewers` already filters by `activeSession` when `promotion_continuity_v2_enabled == true` (verified in `PromotionBusDoubleCountTest`).
- **Real gap found:** After `applyNewSessionAndPromotion` finishes, `scheduleBusSummarySyncForSchool(..., BusSummaryTrigger.STUDENT_PROFILE_EDIT)` did **not** trigger a `busViewers` rebuild (`viewerTrigger = null`), and `busViewerPublisher`'s in-memory `guardianUidsCache` retained detached old-session `childKey` entries. Also, after `carryParentLinksForPromotion` succeeded, `busViewers` was not refreshed with newly carried guardians.
- **Rules check (`firestore.rules:2073–2092`):** Authorized staff (`J2(O, I)`) may already update/delete `busViewers/{busKey}` — **no `firestore.rules` change needed**.
- **Fix applied (gated behind `promotion_continuity_v2_enabled`):**
  1. `applyPromotionBusViewerCacheCleanup` clears detached old-session `oldStudentDocId` entries from `BusViewerPublisher.guardianUidsCache`.
  2. `scheduleBusViewersSyncForSchool` rebuilds and enqueues `busViewers/{busKey}` after promotion and again with `forceLookup = true` after parent-link carry-forward succeeds (reusing existing `BusViewerPublisher`, `0` new Firestore call sites).
  3. Covered by `PromotionBusViewerCleanupTest` (both `v2 = true` and `v2 = false`).

## 4. Rollout Plan & 7-Day TTL Guidance
1. Keep `promotion_invite_slips_enabled = false` until a pilot school is selected.
2. Enable on **1 small class (10–30 students)** first; preview counts (unlinked, reused vs new), generate PDF, and print on standard A4 paper to verify cut lines and Devanagari rendering.
3. Redeem at least 2 printed slips in the real **Parent App** (one new 8-char school code if available, one reused valid code) to confirm exact code typing and linking flow.
4. **7-day TTL impact:** Printed codes expire 7 days after generation. **Distribute slips promptly (ideally same day or within 2 days)**; any unredeemed slips after 7 days require regenerating a fresh batch for the still-unlinked children only.

## 5. Open Questions & Remaining Items
- **`ORG-CODE-2` / Legacy long school code privacy:** Organisations with legacy codes longer than 20 characters (e.g., email-derived IDs) receive a non-blocking privacy warning before printing slips. Deciding how/when to migrate those organisations to short 8-char aliases remains open (`docs/ORG_CODE_ALIAS_PROPOSAL.md`).
- **Real-device checks pending:** Actual A4 physical printout legibility, Devanagari glyph shaping on Android PDF printer spooler, Parent App manual code entry UX with `XXXX XXXX` spacing, and live Firestore latency/cost measurement for a 200-student batch.
- **Git status:** This workspace has no `.git` directory; manual commit/push by the repository owner is required.
