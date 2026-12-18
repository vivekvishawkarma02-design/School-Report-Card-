# Documentation Index — School Report Card (Main App)

Central index of architecture, security, rules, product contracts, Play Store readiness, and release documentation.

---

## Security, Audit & Release Readiness (M16 + Previous Audits)

- `docs/SECURITY_AUDIT_M16.md` — Final M16 security audit findings table, secret inventory, and CI recommendations
- `docs/FIRESTORE_QUERY_INDEX_INVENTORY.md` — Main, Parent & Driver query/index inventory and `IDX-01` (`FAILED_PRECONDITION`) handling
- `docs/APP_CHECK_ENFORCEMENT_PLAN.md` — Step-by-step App Check rollout & instant rollback across Main + Parent + Driver
- `docs/R8_REVIEW.md` — Review of `app/proguard-rules.pro` and Crashlytics mapping upload
- `docs/PERFORMANCE_AND_COST_M16.md` — Startup path, active listener inventory, 500-student cost estimate, memory & APK caps
- `docs/RELEASE_CHECKLIST_MAIN.md` — Pre-release checks, versioning, Play App Signing SHA-256 & staged rollout
- `docs/KNOWN_LIMITATIONS.md` — Deferred operational steps & constraints
- `docs/MODULE_DEPTH_AUDIT.md` & `docs/audit/*` — **AUDIT-M1** read-only 31-module × 18-criteria production depth inventory, UI-vs-rules permission matrix (`PERMISSION_MATRIX.md`), unfinished/placeholder inventory (`UNFINISHED_CODE.md`), reconciliation audit (`RECONCILIATION_CHECKS.md`), Parent/Driver contract gaps (`PARENT_DRIVER_CONTRACT_GAPS.md`), and 9-task roadmap + rules AST slimming plan (`PROPOSED_TASK_SPLIT.md`)
- `docs/LOGIC_AUDIT_L1A.md` & `docs/LOGIC_AUDIT_L1B.md` — Earlier core logic & ad-safety audits
- `CHANGELOG.md` — Milestone history (M4–M17, UI-M1–UI-M7, HOTFIX-M1, AUDIT-M1, D1, D7a)

## Play Store, Privacy & Legal

- `docs/PLAY_STORE_LISTING.md` & `store_listing/store_listing.md` — Play Store metadata, target audience (`18+`), screenshots checklist
- `docs/PLAY_DATA_SAFETY.md` — Play Console Data Safety & M15 Ads declaration
- `docs/PLAY_DATA_DELETION.md` — User & full-org deletion guarantee
- `docs/PRIVACY_POLICY_DRAFT.md` — Draft Privacy Policy (`LAWYER/CA MUST APPROVE`)
- `docs/TERMS_DRAFT.md` — Draft Terms of Service (`LAWYER/CA MUST APPROVE`)
- `docs/PRIVACY_AND_DPDP.md` — In-app Privacy & DPDP compliance governance (M6)
- `PLAY_STORE_STEPS.md`, `PLAY_DATA_SAFETY.md`, `PLAY_BILLING_STEPS.md`, `ADMOB_STEPS.md` — Step-by-step Owner console guides

## Firestore Rules & Architecture

- `docs/UI_DESIGN_SYSTEM.md` — Shared Material 3 UI tokens, component catalog, feedback/motion specs, action-verb glossary, and screen migration checklist (UI-M1–UI-M7)
- `docs/UI_DIALOG_AUDIT.md` — Complete 105-modal dialog & sheet inventory, single-scroller invariant audit, 40% backdrop scrim, and Robolectric test suite (UI-M7)
- `docs/UI_STRING_CLEANUP.md` — Single-language string cleanup inventory, IST date/time formatters, topbar deduplication, and statutory acronym allow-list (UI-M6)
- `docs/UI_SCREEN_STATUS.md` — Complete 53-screen migration inventory (`Migrated` / `Not`) for the Main app
- `docs/ARCHITECTURE_MAP.md` & `docs/AUDIT_STRUCTURE.md` — Module layout and file size/naming guardrails
- `docs/FIRESTORE_RULES_MAP.md` — Collection path to rules helper map
- `docs/RULES_FUNCTION_INVENTORY.md` & `docs/RULES_SLIM_4.md` & `docs/RULES_SLIM_3.md` — Scope limits (`<= 100` functions per scope) & AST size guard
- `docs/FIRESTORE_INDEXES_AND_EDITION.md` — Firestore Enterprise vs Standard Edition index behavior
- `docs/ROLE_PERMISSION_MATRIX.md` — Organisation roles (`OWNER`, `OFFICE_OPERATOR`, `TEACHER`, `OTHER`, `DRIVER`, `HELPER`)

## Feature Contracts & Companion Bridges

- `docs/PARENT_DATA_CONTRACT_V1.md`, `docs/PARENT_LINKING_FLOW.md`, `docs/PARENT_SUMMARY_TRIGGERS.md`, `docs/BUS_ROUTES_CONTRACT.md` — Parent app `childSummaries`, public `busRoutes`, & linking bridge
- `docs/DRIVER_DATA_CONTRACT_V1.md`, `docs/BUS_CONTRACT_V1_1.md`, `docs/FOLLOWUP_T9_AND_PBUS.md`, `docs/DRIVER_LINKING_FLOW.md`, `docs/BUS_SUMMARY_TRIGGERS.md`, `docs/DRIVER_ONBOARDING_FOR_SCHOOLS.md`, `docs/TRANSPORT_BACKEND_RULES.md`, `docs/TRANSPORT_PLAN.md`, `docs/TRANSPORT_PLAN_ACTIVATION.md` — Transport Driver app (`busSummaries`, `busLive`, `busViewers`, `busRoutes`, `childBusStatus`, `busTrips`, paid GPS/ad-free vehicle slots, v1.1 transition & follow-ups)
- `docs/ADS_ELIGIBILITY.md`, `docs/ADS_M15_AUDIT.md`, `docs/ADS_POLICY_AND_PLACEMENTS.md`, `docs/ADS_REMOTE_CONFIG_KEYS.md` — Ads policy & M15 rules
- `docs/APP_CHECK_MAIN.md` — Client App Check configuration (`app_check_enabled`)
- `docs/LIBRARY_DESIGN.md`, `docs/LIBRARY_CSV_FORMAT.md`, `docs/CURRICULUM_CSV_FORMAT.md`, `docs/STUDENT_DOCUMENT_TRACKER.md`, `docs/STUDENT_INFO_FIELDS.md`, `docs/UDISE_EXPORT_FORMAT.md`, `docs/UNIVERSAL_STOCK.md`, `docs/BROADSHEET_AND_AWARD_LIST.md` — School management modules & formats
