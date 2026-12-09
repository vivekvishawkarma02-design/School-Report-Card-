# Student Document Tracker (M10)

## Overview
The Student Document Tracker tracks school-defined document checklists per student (e.g., Birth Certificate, TC, Previous Report Card, Medical Fitness) with **strict metadata-only privacy**:
- Tracks `status` (`PENDING`, `RECEIVED`, `NOT_REQUIRED`, `EXPIRED`), `receivedDateIso`, optional `expiryDateIso`, `originalHeld` flag, and a short sanitized note (`<= 80` chars).
- **Strictly NO photos, PDFs, Base64 blobs, URIs, Aadhaar numbers, PAN numbers, phone numbers, or bank details** (enforced in `StudentDocumentEngine.validateNoteShort`, `WhatsAppPrivacySanitizer`, and `firestore.rules`).
- **Strictly excluded from `childSummaries`** — zero document data is ever synced to or readable by the Parent app.

## Firestore Collections (under `/organisations/{orgId}/`)
1. `documentTypes/{docTypeId}` — School-defined document types with `required`, `applicableTo` (`ALL`, `NEW_ADMISSIONS_ONLY`, `SELECTED_CLASSES`, `TRANSPORT_ONLY`), `applicableClasses`, `hasExpiry`, `sortOrder`, `active`. Zero hard-coded defaults; optional user-triggered Quick Start templates available in UI.
2. `studentDocuments/{studentId}` — One compact document per student with `entries` map (`<= 60` keys) keyed by `docTypeId`.

## Integration Points
- **Student Profile (`UnifiedStudentProfileScreen`)**: Dedicated `Documents` tab with summary chips, one-tap status toggles, original-held & expiry editor, privacy notice, and WhatsApp reminder (lists pending document *names* only, sanitized via `WhatsAppPrivacySanitizer`).
- **Student Register (`StudentRegisterScreen`)**: `"Documents pending"` filter chip (on-demand paginated fetch, `limit(50)`), Bulk Mark dialog (chunked batches `<= 400`), Manage Document Types dialog, and class-wise Pending Documents A4 PDF & formula-safe CSV exports.
- **Admission (`StudentRegisterAddEditDialog`)**: Compact admission document checklist preview listing required documents configured for the school.
- **Leaving / TC (`LeaveSchoolConfirmDialog`)**: Prominent warning banner (`"Documents to Return"`) listing all documents marked `originalHeld && RECEIVED` so the office hands back originals on leaving.

## Read & Write Budget
- **0 persistent listeners** — all reads are on-demand (`fetchDocumentTypes`, `getStudentDocuments`, paginated `fetchStudentDocumentsPage` at 50 docs/page) and tracked via `ReadMeter.recordOneShotGet`.
- Bulk mark writes in atomic chunks of `<= 400` documents.
