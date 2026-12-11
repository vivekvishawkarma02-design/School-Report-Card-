# Library Catalog Bulk CSV Import Format (TASK M5)

The Library module supports universal bulk import of books and physical copies via UTF-8 CSV.

## 1. Supported Columns

Header names are normalized (case-insensitive, spaces/punctuation treated as underscores).

| Column Header | Aliases | Required | Validation / Notes |
|---|---|---|---|
| `title` | `book_title`, `bookname`, `book_name`, `name` | **Yes** | 1–200 characters (Hindi Devanagari / English / Unicode supported) |
| `author` | `author_name`, `writer` | **Yes** | 1–120 characters |
| `accession_number` | `accession`, `accession_no`, `acc_no`, `copy_code` | No | Unique per school (`<= 40` chars). If blank, auto-generated sequentially (`<prefix><0001>`). Never reused. |
| `copies` | `copy_count`, `quantity`, `qty` | No | Integer `1..200` (default `1`). Ignored when `accession_number` is given on the row. |
| `publisher` | `publication` | No | `<= 120` chars |
| `edition` | — | No | `<= 40` chars |
| `isbn` | `isbn_13`, `isbn_10` | No | `<= 32` chars; used for grouping and duplicate detection |
| `language` | `medium` | No | `<= 40` chars |
| `category` | `subject_category`, `subject`, `genre` | No | `<= 60` chars |
| `shelf_location` | `shelf`, `rack`, `location` | No | `<= 60` chars |
| `price_rupees` | `price`, `mrp`, `cost_rupees` | No | Whole rupees (`150`) or decimal (`150.50`), parsed directly to exact `Long` paise (`0` to `100,000,000` paise). |

## 2. Parser & Import Guarantees

1. **BOM, Hindi, Quotes & CRLF**:
   - Strips leading UTF-8 BOM (`\uFEFF`) from Excel exports.
   - Preserves Hindi Devanagari and all Unicode text.
   - RFC-4180 compliant: supports commas inside double quotes, escaped quotes (`""`), and `\r\n` (CRLF) or `\n` (LF) line endings.
2. **Idempotent Re-Import**:
   - If a row specifies an `accession_number` that already exists in `existingBooks` or `existingLoans`, it is cleanly skipped (`skippedExistingAccessionsCount++`) without duplicating the copy or overwriting `ISSUED` status.
   - Existing accession numbers are never reused.
3. **50-Copy Document Cap & Automatic Volume/Batch Splitting**:
   - Multiple rows sharing the same `(title, author, isbn)` are grouped into one `LibraryBookRecord` up to **50 copies per document**.
   - If a book has `> 50` copies (e.g. `copies = 120` or >50 single-accession rows), `LibraryCsvEngine` automatically splits overflow copies into linked continuation documents titled `"<Title> (Batch 2)"`, `"<Title> (Batch 3)"`, etc., incrementing `overflowSplitBooksCount`.
4. **Row-Level Error Reporting**:
   - Invalid rows (missing title/author, price format error, out-of-range copy count, oversized fields) are collected as `LibraryCsvRowIssue(rowNumber, message)` while valid rows proceed to preview before committing.
5. **Formula-Safe Exports**:
   - All CSV exports (`library_books.csv`, `library_loans.csv`, Overdue CSV) prefix formula-like values starting with `=`, `+`, `-`, `@`, `\t`, or `\r` with `'`.
