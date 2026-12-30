# Google Play Account & Data Deletion Guide (C4 / A6)

Play Console **Data safety → Data deletion** requires accurate in-app deletion plus a permanently accessible web deletion URL (`legal-site/account-deletion.html`).

---

## 1. Individual Staff User Account Deletion (In-App + Web)

1. **In-App Flow:** `Manage → Settings → Account → Delete My Account` (`AuthAndOnboardingScreens.kt` / `OrgLifecycleAndTeardownRepository.kt`).
2. **What is Deleted / Updated Immediately:**
   - Removes active membership records across joined organisations (blocked with clear guidance if the user is still the sole active `OWNER` of an organisation with school data — Owner must transfer ownership or delete the organisation first).
   - Deletes `users/{uid}` user profile document.
   - Removes uid from `busSummaries/{busKey}.driverUids` via self-unlink rule where applicable.
   - Deletes the Firebase Authentication account (`user.delete()`), re-authenticating recently if Firebase Auth requires fresh credentials (`FirebaseAuthRecentLoginRequiredException`).
3. **Web Deletion Request URL:**
   - Hosted copy of `legal-site/account-deletion.html` configured in `LegalConfig.DELETE_ACCOUNT_URL`.
   - Allows former users without app access to request manual/verified account removal via support email (`vivekvishawkarma10@gmail.com`).

---

## 2. Full Organisation Teardown (Owner Only)

1. **Preconditions Enforced (`OrgAccessEvaluator.canDeleteOrganisation`):**
   - Caller must be an active `OWNER` (never `OFFICE_OPERATOR`, `TEACHER`, `DRIVER`, `HELPER`, or `REMOVED`).
   - Caller must confirm backup export (`backupSaved == true`) and type the exact `orgCode`.
2. **Verified Complete Teardown Sequence (`OrgCloudRepository` + `OrgLifecycleAndTeardownRepository` — Fixed in M16):**
   - Iterates through all **96** organisation-level subcollections declared in `firestore.rules` (including `feePolicy`, `childSummaries`, `parentLinkCodes`, `transportPlan`, `transportPlanRequests`, `busSummaries`, `busViewers`, `busLive`, `childBusStatus`, `busTrips`, `driverLinkCodes`, plus all M6 Privacy/DPDP collections).
   - For `"subscription"`, performs direct `.document("current").get()` + `.delete()` rather than collection listing (because `firestore.rules` sets `allow list: if false` on `subscription/{I}`), eliminating orphan `subscription/current` docs.
   - Deletes all **5** school subcollections (`students`, `marks`, `markEditLogs`, `coScholastic`, `termInfo`) under every `schools/{S}` document before deleting `schools/{S}`.
   - Deletes non-Owner members first, then Owner member doc, then `orgCodes/{orgCode}`, then `organisations/{orgId}`.
3. **Automated Proof:** Verified dynamically against `firestore.rules` by `OrgDeleteSubcollectionsCompletenessTest.kt`, `FixP1DeleteAndErrorsTest.kt`, `firestore.m16-security-audit.test.js` (`A6`), and `firestore.fix-p1-delete-org.test.js`.

---

## 3. Data Retention Notes

- **Crashlytics:** Retained up to 90 days by Google Firebase Crashlytics; contains zero PII (`CrashLogScrubber` + `AllowedCrashKey` whitelist).
- **Operational Transport Logs (`childBusStatus`, `busTrips`):** Include TTL-ready `expireAt` Timestamp (`~8 days`, capped `<= 10 days`) for automated Firebase TTL cleanup when enabled in Firebase Console.
- **Individual Student Erasure (DPDP Review & Erase Wizard):** Owner-triggered erasure deletes/anonymises student records across school collections, `childSummaries`, `busViewers` allowlists, and student names on `feeReceipts` (anonymising financial receipts without breaking financial ledger totals).
