# Class Broadsheet (Tabulation Register) & Blank Award List (Task D5-A)

Read-only reporting extensions for the **Result Analysis** module (`ResultAnalysisScreen` + `ClassBroadsheetEngine` + `ClassBroadsheetPdfGenerator` + `BlankAwardListPdfGenerator`). Zero Firestore writes, zero new listeners, and zero recalculation of marks, totals, percentages, grades, or pass/fail rules.

---

## 1. What Each Report Prints

### A. Class Broadsheet (`ब्रॉडशीट (PDF)` / `Broadsheet (PDF)`)
- **Paper & Layout:** A4 Landscape (`842 x 595 pt`), repeating school header & column header on every page, minimum `7 pt` font, `PdfTypographyAndMoneyHelper` (bundled `noto_sans_devanagari.ttf` + `Asia/Kolkata` IST timestamps).
- **Columns:** `Roll | Name | <Subject 1 (Max)> ... <Subject N (Max)> | Total | % | Grade | Rank | Result | Remarks`.
- **Wide-Subject Auto-Split:** When a class has more subjects than fit cleanly on one landscape width (`> 8` subjects alongside summary columns), subjects automatically split into `Part 1/k .. Part k/k` page groups with `Roll + Name` repeated on every part and summary columns (`Total | % | Grade | Rank | Result | Remarks`) attached to the final part.
- **Footer Summary & Signatures:** Last page of each subject group includes `Subject Average`, `Subject Highest`, and `Subject Pass %` copied from `ResultAnalysisBundle`; the final page also includes the Class Summary bar (`Total / Appeared / Pass / Fail / Pending / Class Pass % / Class Avg %`) and three blank signature lines (`Class Teacher`, `Exam In-charge`, `Principal`).
- **Incomplete Marks Banner:** When `bundle.hasIncompleteMarks` is true, Page 1 displays the incomplete-marks warning banner matching `ResultAnalysisPdfGenerator`.

### B. Class Broadsheet CSV (`ब्रॉडशीट (CSV)` / `Broadsheet (CSV)`)
- **Encoding & Structure:** UTF-8 with BOM (`\uFEFF`), RFC-4180 quoting, OWASP formula-injection guard (cells beginning with `=`, `+`, `-`, `@`, `\t`, `\r` prefixed with `'`).
- **Header Block:** 4 metadata lines (`School`, `Exam`, `Class-Section`, `Session`), 1 blank line, then table header + 1 row per student matching the PDF column order.
- **Default File Name:** `Broadsheet_{class}_{section}_{exam}_{yyyyMMdd}.csv` (IST date, sanitised without spaces or slashes).

### C. Blank Award List (`खाली अवॉर्ड-लिस्ट (PDF)` / `Blank Award List (PDF)`)
- **Paper & Layout:** A4 Portrait (`595 x 842 pt`), one subject (or combined multi-subject page groups) selected via design-system single-scroller picker.
- **Zero Marks Policy:** Never reads or prints any `MarkEntity` or evaluated scores—prints ONLY sorted student roster (`Roll`, `Student Name`), `Max Marks`, blank `Date` line, empty bordered boxes for `Marks Obtained`, `In Words`, and `Remarks`, and `Teacher / Invigilator` + `Exam In-charge` signature lines.

---

## 2. Ranks, Ties, Absent, Exempt & Pending Rules
- **Row Ordering:** Numeric-aware ascending by roll number (`2` before `10`), falling back to student name (case-insensitive) and admission number. Hindi Devanagari names remain completely untruncated in the domain model and CSV; only PDF drawing applies grapheme-safe `PdfTypographyAndMoneyHelper.fitText`.
- **Rank & Tie Rule:** Uses the selected `TieBreakRule` (`COMPETITION_INCLUDE_ALL_TIED` `1, 2, 2, 4`, `DENSE_INCLUDE_ALL_TIED` `1, 2, 2, 3`, or `COMPETITION_STRICT_CUTOFF`) over `(percentage * 100).roundToLong()`, matching `ResultAnalysisEngine.computeToppers`. Only students with complete marks and `PASS` or `FAIL` receive a numeric rank; `PENDING` or incomplete-marks students receive `"—"`.
- **Special Mark Cells:**
  - `Entered(value)`: Numeric score; failed subjects are additionally highlighted in **bold + underlined** text.
  - `Absent`: `"AB"` in English mode, `"अनु."` in Hindi mode (detected only when underlying `MarkEntity` components carry `"AB"` and `obtained == 0.0`).
  - `Exempt`: `"EX"`.
  - `Pending`: `"—"`.
- **Result Column:** Always rendered as explicit text (`PASS` / `FAIL` / `Pending` or `पास` / `फेल` / `बाकी`), never colour-only.

---

## 3. Permissions & Scope Guard
- **Single Class-Section Required:** Export buttons are shown only when both a specific class and a specific section are selected (`selectedClass != "ALL" && selectedSection != "ALL"`); otherwise the UI displays `"ब्रॉडशीट के लिए एक कक्षा-सेक्शन चुनें"`.
- **RBAC:** PDF reports (`Class Broadsheet`, `Blank Award List`) require `ResultAnalysisAccessEvaluator.canViewResultAnalysis(...)` and respect `TeacherAccessScope` filtering. Broadsheet CSV additionally requires `ResultAnalysisAccessEvaluator.canExportCsv(...)` (Owner-only).
- **Empty Scope:** When 0 students are in scope, no empty PDF/CSV is generated; the UI shows `"चयनित फ़िल्टर में कोई छात्र नहीं मिला।"` via `FeedbackController`.

---

## 4. Known Limits (Reserved for Task D5-B)
- No practical / theory component split per subject yet (uses existing `EvaluatedSubjectMetric` / `MarkComponent` totals).
- No per-exam Publish & Lock workflow or fee-defaulter result withholding gate yet.
