# Curriculum / Syllabus CSV Import Format

This format is **universal** and works for **any board, medium, or class** (CBSE, ICSE, State Boards, IB, Cambridge, madrasas, coaching institutes, or custom school syllabi). Nothing about any board or syllabus is hardcoded in the app.

## 1. File Encoding & Syntax
- **Encoding**: UTF-8 (UTF-8 with BOM `\uFEFF` from Excel / Google Sheets is automatically stripped).
- **Scripts**: Full Unicode support including **Hindi / Devanagari** and regional languages.
- **Line endings**: Both `LF` (`\n`) and `CRLF` (`\r\n`) are supported.
- **Quoting**: Full RFC-4180 CSV rules — fields containing commas `,`, semicolons `;`, quotes `""`, or embedded newlines must be wrapped in double quotes `"..."` with doubled internal quotes `""`.

## 2. Columns & Header Aliases
Headers are matched **case-insensitively** (spaces, underscores, and hyphens are ignored).

| Canonical Header | Accepted Aliases | Required | Format & Limits |
|---|---|---|---|
| `class` | `class_name`, `classname`, `grade`, `std`, `standard`, `कक्षा` | **Yes** | Non-empty text, max `80` chars (e.g., `Class 6`, `10`, `Grade IX`, `UKG`). |
| `subject` | `subject_name`, `subjectname`, `विषय` | **Yes** | Non-empty text, max `80` chars (e.g., `Mathematics`, `हिन्दी`, `Science`). |
| `chapter_order` | `order`, `unit_order`, `chapter_no`, `unit_no`, `sr_no`, `sno`, `क्रम` | Optional | Positive integer (`1..60`). If omitted, assigned sequentially per `(class, subject)`. |
| `chapter_title` | `title`, `chapter`, `unit`, `unit_title`, `chapter_name`, `अध्याय` | **Yes** | Non-empty text, max `120` chars. |
| `topics` | `subtopics`, `sub_topics`, `topic_list`, `उपविषय` | Optional | Semicolon `;` or pipe `\|` separated list. Max **`20` topics** per chapter (`<= 80` chars each). |
| `planned_start` | `start_date`, `planned_start_date`, `start`, `प्रारंभ_तिथि` | Optional | ISO date `YYYY-MM-DD` (e.g. `2026-04-06`). |
| `planned_end` | `end_date`, `planned_end_date`, `end`, `समाप्ति_तिथि` | Optional | ISO date `YYYY-MM-DD` (must be `>= planned_start` when both are set). |
| `planned_periods` | `periods`, `lectures`, `classes`, `कालांश` | Optional | Integer `0..500`. Defaults to `0`. |

## 3. Limits & Validation
- **Max chapters per `(class, subject)` plan**: `60`. Extra rows beyond `60` are reported as row-level errors and skipped.
- **Max topics per chapter**: `20`.
- **Zero student PII**: Curriculum plans store only class/subject/chapter structure and teacher progress — never student names, phone numbers, or personal data.
- **Row-level errors**: Invalid rows are reported with their exact CSV row number without crashing the import; all valid rows are still previewed and can be imported.

## 4. Idempotent Re-Import (Preserving Teacher Progress)
Re-importing a CSV for the same `(school, session, class, subject)` is **safe and idempotent**:
- Chapters are matched to existing chapters by normalized title (case- and whitespace-insensitive) or chapter order.
- Existing `status` (`NOT_STARTED` / `IN_PROGRESS` / `COMPLETED`), `actualCompletedDate`, `completedByUid`, and `teacherNote` are **preserved** on matching chapters — zero duplicate chapters are created and teacher progress is not lost.

## 5. Universal Sample CSV
```csv
class,subject,chapter_order,chapter_title,topics,planned_start,planned_end,planned_periods
Class 6,Mathematics,1,Whole Numbers,"Place value; Number line; Properties, commutative & associative",2026-04-06,2026-04-20,10
Class 6,Mathematics,2,Playing with Numbers,"Factors & multiples; Prime numbers; HCF and LCM",2026-04-21,2026-05-08,12
Class 6,हिन्दी,1,भाषा और व्याकरण,"वर्णमाला; संज्ञा; सर्वनाम",2026-04-06,2026-04-18,8
Class 6,हिन्दी,2,"कविता: प्रकृति का संदेश","भावार्थ; शब्दार्थ; प्रश्नोत्तर",2026-04-20,2026-05-02,7
```
