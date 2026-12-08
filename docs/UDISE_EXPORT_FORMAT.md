# UDISE+ CSV Export Format Specification

**Module:** `UdiseExportEngine` (`com.example.domain.UdiseExportEngine`) & `UdiseExportScreen` (`com.example.ui.UdiseExportScreen`)  
**Route:** `AppRoutes.ROUTE_UDISE_EXPORT` (`udise_export`), reachable from **Manage → Data & Backup → UDISE+ Export** and **Reports → UDISE+ Student CSV Export**.

## 1. Access & Audit Controls
- **Access Gate:** School Owner or staff with `AppModule.STUDENTS` edit access (matching `canEditStudentRegister || canEdit(AppModule.STUDENTS)`), scoped to the active school (`OrgAccessEvaluator.canAccessSchool`).
- **On-Demand Reads:** Never opens persistent listeners. When opened, triggers bounded `.whereEqualTo("schoolId", schoolDocId).limit(50)` pagination via `ensureAllStudentInfoLoadedForSchool`.
- **Audit Trail:** Each completed CSV Save or Share logs an audit entry with `action = "UDISE_EXPORT"`, `targetType = "backupExport"`, student count, and whether `aadhaarLast4` was included (**zero PII** in audit log).

## 2. File Format & Chunking Guarantees
- **Encoding:** UTF-8 with leading Byte Order Mark (`\uFEFF`) so Hindi / Devanagari names and labels open cleanly in Microsoft Excel and LibreOffice Calc.
- **Chunked Generation:** Builds CSV rows in bounded chunks of `200` students (`UdiseExportEngine.CHUNK_SIZE`) on a background dispatcher with cooperative coroutine cancellation and determinate progress updates shown via `FeedbackController` (`LogoLoading`).
- **Aadhaar Minimisation (DPDP Act):**
  - `aadhaarLast4` is **UNCHECKED (excluded) by default**.
  - Selecting `Aadhaar Last 4 Digits (DPDP opt-in)` opens an explicit DPDP confirmation dialog before enabling the column.
  - Full 12-digit Aadhaar numbers are **never** stored or exported anywhere.

## 3. Validation Checks Before Export
`UdiseExportEngine.validateForUdiseExport` flags:
1. Missing Class or Section on active (and optionally Left/TC) students.
2. Any missing items among the 12 mandatory UDISE+ fields (`StudentInfoValidator.computeCompleteness`).
3. Format violations (`pen` 11 digits, `apaarId` 12 digits, `aadhaarLast4` 4 digits, `pincode` 6 digits, `bankIfsc`, `parentEmail`, `tcDate`).
4. Duplicate non-empty `pen` or `apaarId` within the exported school scope.

Partial exports remain allowed: the final `UDISE+ Status` column explicitly labels rows as `"Complete"` or `"Incomplete (<missing reasons>)"`. Each flagged student row provides a direct **"Fix"** action that opens `UnifiedStudentProfileScreen` directly on the **Complete Info** (`COMPLETE_INFO`) tab.
