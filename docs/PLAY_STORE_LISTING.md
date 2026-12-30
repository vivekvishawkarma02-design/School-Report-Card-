# Google Play Store Listing Specification (`School Report Card` — C4)

Use this document alongside `/store_listing/store_listing.md`, `store_listing/icon_512x512.png`, and `store_listing/feature_graphic_1024x500.png` when submitting the Main app to Google Play Console.

---

## 1. Identity & Category

- **App Title (`18 / 30` chars):** `School Report Card`
- **Package ID:** `com.vivek.schoolreportcard`
- **Category:** `Education`
- **Pricing:** `Free` *(Contains Ads; Offers In-App Purchases for optional School Subscription tiers & Transport GPS vehicle slots)*
- **Target Audience:** **`18 and over`** (School Owners, Principals, Office Operators, Teachers). **Not directed at children under 18.**

---

## 2. Short Description (`<= 80` chars)

- **English (`en-IN`, 78 chars):**
  `Manage school attendance, marks, fees & printable A4 report cards — offline.`
- **Hindi (`hi-IN`, 77 chars):**
  `स्कूल हाज़िरी, अंक, फीस और प्रिंट रिपोर्ट कार्ड बनाएं — बिना इंटरनेट भी चले।`

---

## 3. Full Description Summary (Play Policy Compliant — Zero Exaggeration)

- **Multi-School Role Access:** Separate roles (`OWNER`, `OFFICE_OPERATOR`, `TEACHER`, `OTHER`, plus Transport-only `DRIVER` and `HELPER` linking via Companion Transport app), per-school scoping, invite codes, and approval queue.
- **Academics & A4 PDF Report Cards:** Subject marks, Co-Scholastic grades, Result Analysis, Marksheet Registers, printable Unit Test / Half-Yearly / Annual PDFs, and batch ZIP export.
- **Attendance, Timetable & Substitutions:** Daily student attendance, teacher workload scopes, clash-free timetables, leave tracking, and daily substitution slips.
- **Fees, Cash Book, Library, Curriculum, Stock & Transport:** Class fee structures, offline-numbered fee receipts, dues & concessions, daily cash book, library book circulation & loans, chapter curriculum tracker, gate passes, CSV/XLSX bulk student import, full JSON/CSV manual backups, and Transport route & bus/van plan management.
- **Companion Sync (Optional):** Secure, isolated summary sync to Parent app (`childSummaries`) and Driver Transport app (`busSummaries`) governed strictly by Tenant/Role security rules.
- **Free Tier & Optional Plans:** Free plan (`Aarambh`, up to 200 active students) displays workplace-safe non-intrusive ads and includes 1 Free Bus + 1 Free Van manual transport slot; optional paid School Subscription removes all in-app ads and unlocks higher student capacity, and optional paid Transport slots unlock live 2-minute GPS tracking (Driver app) and remove ads for that vehicle.

---

## 4. Play Console Pre-Submission Declarations

| Console Section | Answer | Notes |
|---|---|---|
| **Contains Ads** | **Yes** | Shown on FREE / expired-to-FREE organisations after 24h install grace, with child-directed treatment `false` and `G` max rating. |
| **Uses Advertising ID (`AD_ID`)** | **Yes** (`Advertising or marketing`) | Declared in manifest strictly for Google Mobile Ads SDK on FREE orgs. |
| **In-App Purchases** | **Yes** | Optional Google Play Billing school subscriptions. |
| **App Access (Reviewers)** | **Restricted access** | Provide an active demo Email + OTP/Google demo account + Organisation Code so reviewers can test all workflows. |
| **Privacy Policy & Account Deletion URLs** | **Hosted HTTPS URLs** | Host `legal-site/privacy-policy.html` & `legal-site/account-deletion.html` and configure exact URLs in `LegalConfig.kt` before building release AAB. |
