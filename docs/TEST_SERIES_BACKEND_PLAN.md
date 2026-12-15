# Online Test Series Management System — Backend Implementation Plan

This document records the Test Series backend implementation and its remaining deployment validation. Questions can be authored with the visual admin builder or imported from an `.xlsx` workbook through the admin question-bank page. The additive V006 schema, Java models/DAOs/servlets, and typed-question JSP flows are present. A live MySQL migration and authenticated browser flow have not been verified.

---

## 1. Frontend Files & Integration Overview

The JSPs are controller-backed views. Requests use the explicit servlet mappings in `WebContent/WEB-INF/web.xml`; direct JSP access redirects to the controller routes.

| Route | JSP File | Role |
|---|---|---|
| `/test-series`, `/tests` | `WebContent/views/test-series.jsp` | Student |
| `/test-series?view=exam&attemptId=...&q=1` | `WebContent/views/test-runner.jsp` | Student |
| `/test-series?view=result&attemptId=...` | `WebContent/views/test-result.jsp` | Student |
| `/test-series?view=downloadPdf&attemptId=...` | PDF download | Student |
| `/test-series?view=downloadHistoryPdf` | All-time attempt history PDF | Student |
| `/admin/tests` | `WebContent/views/admin-tests.jsp` | Admin |
| `/admin/test-reports` | `WebContent/views/admin-test-reports.jsp` | Admin |

The admin question editor supports single-answer MCQ, multiple-answer MCQ, multi-statement Yes/No, multi-statement True/False, matching, dropdown, sentence completion, and image-based questions. The student runner renders and saves typed responses, resumes the server-timed attempt, and submits results through the controller. No live database-backed browser run has been performed in this environment.

---

## 2. Step 1 — Database Layer (`Database/migrations/V006__add_test_series_schema.sql`)

V006 is the next version after V005 and requires MySQL 5.7.8+ for JSON columns. The existing dump tables (`test_subject_table`, `subject_level_table`, `subject_topics_test`, `topics_test_question`, `test_info_table`, and `test_result_table`) are not compatible certification-series structures. V006 adds separate tables and leaves those legacy tables and rows untouched.

### `test_series`

Stores series metadata, configurable passing percentage, publication state, and a per-series question count defaulting to 40. The selected count is captured in `test_attempts.total_questions` when an attempt starts, so later admin edits do not change existing attempts. The migration seeds the five required codes idempotently. Seed rows start unpublished until real question banks are loaded; it does not invent questions or grading keys.

### `test_questions` and `test_question_answer_keys`

`test_questions` stores `test_series_id`, `question_type`, `question_text`, a JSON `question_data` presentation payload, points, and active state. Supported `question_type` values are `SINGLE_MCQ`, `MULTI_MCQ`, `YES_NO`, `TRUE_FALSE`, `MATCH`, `DROPDOWN`, `SENTENCE_COMPLETION`, and `IMAGE_BASED`. JSON carries each question's display structure:

- Single-answer MCQ: two to ten options with stable IDs; the key selects one.
- Multiple-answer MCQ: two to ten options with stable IDs; responses and keys contain option-ID sets.
- Yes/No and True/False: at least two statements with stable IDs and an individual answer for each statement.
- Match: left/right item lists; responses and keys map each left ID to a right ID.
- Dropdown: blanks with stable IDs and per-blank choices; responses and keys map blank IDs to choices.
- Sentence completion: stable blank IDs, prompts, accepted-answer sets, and configurable case, punctuation, and whitespace normalization.
- Image-based: an immutable media asset ID in display data plus a non-image `responseType` for one supported response shape. Image data is orthogonal to the grading-key representation.

The answer key is constructed and validated server-side and stored separately from question display data. Matching, statement, dropdown, and sentence-completion questions award proportional credit for correctly answered subparts; multi-answer MCQs require the exact correct option set.

`test_media_assets` holds immutable managed storage keys and content metadata. `test_question_media` relates bank assets to display roles; `test_attempt_question_media` snapshots those references for an attempt. Restrict asset deletion while either association exists so bank edits cannot break completed image-question history.

`test_question_answer_keys` is a separate, server-only table keyed by `question_id`. Never include its data in runner queries, response DTOs, JSP attributes, active-exam response JSON, or page source. Validate both the question type and its JSON shape in server code; MySQL 5.7 does not provide portable JSON-schema constraints for this contract.

### `test_attempts`

Stores ownership, student identity snapshots, series, question/result counts, score, passing-percentage snapshot, status, and timing:

| Column | Purpose |
|---|---|
| `started_at` | Database-server start time, set once when the attempt is created |
| `deadline_at` | Fixed, stored deadline; set to start + 2,400 seconds and reused on resume |
| `submitted_at` | Finalization timestamp for either manual or timed submission |
| `status` | `IN_PROGRESS`, `SUBMITTED`, or `TIMED_OUT` |
| `duration_seconds` | Per-attempt duration snapshot; 2,400 seconds for the required 40 minutes |

The attempt row has indexes for student/status/deadline, deadline/status, and series/report queries. Student and series foreign keys use `RESTRICT` to protect completed history.

### `test_attempt_questions` and `test_attempt_question_keys`

Each attempt question stores its randomized position, nullable link to the current bank question, type/text/display-data snapshots, student's typed response snapshot, review state, and grading outcome. A unique `(attempt_id, question_order)` index enforces one row per position. Deleting a bank question sets the nullable bank reference to `NULL` while preserving the attempt snapshot and its media associations.

The corresponding `test_attempt_question_keys` row stores a separate immutable answer-key snapshot. This preserves grading and review history when a question bank is edited or reset while keeping the key out of the student-facing attempt-question rows.

The exact DDL, indexes, foreign keys, immutable media-reference tables, and safe series seed rows are in V006. Do not alter `Database/onlineinternship.sql`, drop/truncate tables, or seed placeholder questions.

---

## 3. Java Models (`src/com/onlineinternshipin/model/`)

The implementation includes JavaBeans with the getter names used by the JSP EL expressions:

1. **`TestSeries.java`**
   - `testSeriesId` (`int`), `code` (`String`), `title` (`String`), `shortName` (`String`), `description` (`String`), `passingPercentage` (`BigDecimal`), `published` (`boolean`), `questionCount` (`int`).
   - Helper getters: `isReadyForExam()` (`published && questionCount >= 40`), `getQuestionsNeeded()` (`Math.max(0, 40 - questionCount)`).
2. **`TestQuestion.java`**
   - `questionId` (`int`), `testSeriesId` (`int`), `questionType` (`String`), `questionText` (`String`), `questionData` (validated structured JSON), `points` (`BigDecimal`), and active state.
   - Admin-side bank records may carry the separate answer key. Student runner snapshots omit it; the attempt key is loaded only during finalization or result review.
3. **`TestAttempt.java`**
   - `attemptId` (`long`), `studentId` (`int`), `testSeriesId` (`int`), series display fields, student identity snapshots, question/score counts, `passingPercentageSnapshot` (`BigDecimal`), `percentage` (`BigDecimal`), `resultStatus`, `status`, `durationSeconds`, `startedAt`, `deadlineAt`, and nullable `submittedAt`.
   - Helper getters: `isSubmitted()`, `isPassed()` (`"PASS".equalsIgnoreCase(resultStatus)`).
4. **`TestAttemptQuestion.java`**
   - `attemptQuestionId` (`long`), `questionOrder`, question type/text/data snapshots, typed response snapshot, `markedForReview`, nullable `correct`, earned marks, and associated media.
   - Never include the separate `answer_key_snapshot` value in this student-facing object. Load it only through grading code after submission.
5. **`TestReportRow.java`**
   - `studentName`, `studentEmail`, `collegeName`, `certificationName`, `examinationDate`, `questionsAttempted`, `totalQuestions`, `correctAnswers`, `incorrectAnswers`, `percentage`, `resultStatus`.

---

## 4. JDBC Data Access Objects (`src/com/onlineinternshipin/dao/`)

Use `DBConnection.getConnection()` and parameterized `PreparedStatement` queries:

1. **`TestSeriesDAO.java`** handles series metadata plus question-bank CRUD, typed validation, and image associations. All question-bank additions and edits are individual manual submissions.
2. **`TestAttemptDAO.java`**
   - `startAttempt(int studentId, int testSeriesId)`:
     - In one transaction, resume any existing unexpired in-progress attempt without changing its `started_at` or `deadline_at`. For a new attempt, verify the series is published and has at least its configured number of valid active questions (default 40), snapshot the series/student data, randomly select that configured number of questions, and insert ordered display/response snapshots plus separate answer-key snapshots.
     - Use database time for `started_at` and set `deadline_at` to the stored start time plus 2,400 seconds. Never calculate a replacement deadline during resume.
   - `getAttemptQuestionsForRunner(int attemptId, int studentId)`:
     - Select display and response snapshots only. Do not query or serialize `test_attempt_question_keys` or `test_question_answer_keys` for an active exam.
   - `saveAnswer(int attemptId, int studentId, int questionOrder, String responseJson, Boolean markedForReview)`:
     - Validate the response shape against the stored question type, verify ownership and `status = 'IN_PROGRESS'`, and compare database time with the persisted `deadline_at` inside the transaction. Reject changes at or after the deadline and finalize the attempt as timed out; never extend its deadline.
   - `submitAttempt(int attemptId, int studentId)`:
     - Inside a transaction, `SELECT ... FROM test_attempts WHERE id = ? AND student_id = ? FOR UPDATE`.
     - If already finalized, return the persisted result without grading again. Otherwise use database time: manually submit before the deadline or finalize as `TIMED_OUT` at/after it.
     - Grade each typed response against the separate attempt key snapshot, compute counts/marks/percentage against the attempt's saved passing threshold, and atomically store final status and `submitted_at`.
   - `getSubmittedAttemptAnswersForReview(int attemptId, int studentId)` (only after `SUBMITTED` or `TIMED_OUT`).
   - `getSubmittedAttemptsByStudent(int studentId)` (student history, including timed-out results).
3. **`TestReportDAO.java`** filters and paginates submitted reports and supplies filtered export rows and summary counts.

---

## 5. Step 4 — Servlets & Integration Contracts (`src/com/onlineinternshipin/controller/`)

### A. `TestSeriesServlet` (`/test-series`, `/tests`)
- **Security:** `SessionUtil.requireLogin` + `SessionUtil.isStudent` (redirect admins to `/admin/tests`). Validate `SessionUtil.isValidCsrfToken` on all `POST` requests.
- **`GET /test-series` (Catalog):**
  - Sets `seriesList`, `inProgressMap`, `attemptHistory`, `csrfToken` -> forwards to `/views/test-series.jsp`.
- **`GET /test-series?view=exam&attemptId=<id>&q=<1..40>` (Exam Runner):**
  - Verifies attempt belongs to logged-in student. If finalized (`SUBMITTED` or `TIMED_OUT`), redirects to `?view=result&attemptId=<id>`.
  - Sets the fixed `deadlineAt`, server-derived remaining time, student-safe question snapshots, `currentQ`, counts, and `csrfToken` -> forwards to `/views/test-runner.jsp`. Never set an answer key on the request.
- **`GET /test-series?view=result&attemptId=<id>` (Result Screen):**
  - Verifies attempt belongs to logged-in student and is finalized.
  - Sets the attempt, current student profile, and its chronological attempt number -> forwards to `/views/test-result.jsp`. The result page shows summary status and percentage without answer review.
- **`GET /test-series?view=downloadPdf&attemptId=<id>` (Score Report):**
  - Uses the attempt ID as the unique Test ID, verifies ownership and finalized status, then streams a formatted, no-cache PDF with student identity, test series, attempt number, completion date, percentage, and PASS/FAIL status. It does not contain answer review. The report link is available from the result screen and submitted-attempt history.
- **`GET /test-series?view=downloadHistoryPdf` (All-time History Report):**
  - Exports the logged-in student's complete submitted-attempt history with student profile, total/pass/fail counts, per-series attempt number, test ID, completion date, percentage, and result. Long histories paginate; no answer review is included.
- **`POST /test-series`:**
  - `action=start` (`testSeriesId`): calls `startAttempt`, redirects to `?view=exam&attemptId=<id>&q=1` (on error, stores flash message and redirects back to `/test-series`).
  - `action=saveAnswer` / `action=resetAnswer`: validates and saves the type-specific response + review flag through the deadline-checked DAO; for `XMLHttpRequest` returns status/counts and server-derived remaining time, never an answer key.
  - `action=submit`: routes manual and timeout submits through the same locked, idempotent finalization; redirects (PRG) to `?view=result&attemptId=<id>`.

### B. `AdminTestSeriesServlet` (`/admin/tests`) and `AdminTestReportServlet` (`/admin/test-reports`)
- **Security:** `SessionUtil.requireAdmin` + `SessionUtil.isValidCsrfToken` on all `POST` requests. Multipart handling is retained only for an individually authored question's optional image.
- **`GET /admin/tests`:**
  - Sets `seriesList`, `selectedSeries`, `selectedSeriesId`, `questionList`, optional `editQuestion` (`?editQuestionId`), optional `editSeries` (`?editSeriesId`), `csrfToken` -> forwards to `/views/admin-tests.jsp`.
- **`GET /admin/test-reports` (`AdminTestReportServlet`):**
  - Reads certification, result status, search, date, and pagination filters.
  - Sets report rows, summary counts, pagination state, and CSRF token; filtered CSV/XLSX exports use the same filter.
- **`POST /admin/tests` Actions:**
  - `saveSeries`, `toggleSeries`, `updatePassing`, `saveQuestion` (build and validate the structured question data and its separate answer key on the server), `deleteQuestion`, and `resetQuestions`. Persist keys only in the server-only answer-key table.

---

## 6. Servlet mappings (`WebContent/WEB-INF/web.xml`)

> **Stack & Compatibility Constraint:** Target the repository's existing stack without upgrading versions or dependencies: **Java 8 (JDK 1.8)**, **Servlets 3.1 / `javax.servlet.*`** (not `jakarta.servlet`), **JSP 2.3 / JSTL 1.2**, and **MySQL 5.7.8+ / 8.0+** (V006 uses JSON columns). Keep `Database/migrations/V006__add_test_series_schema.sql` strictly additive. Do **not** add `@WebServlet` annotations for `/test-series`, `/tests`, `/admin/tests`, or `/admin/test-reports` unless you remove/replace the corresponding `<jsp-file>` mappings in `WebContent/WEB-INF/web.xml` (duplicate mappings fail Tomcat startup).

The implementation uses explicit servlet mappings (no duplicate `@WebServlet` annotations): `/test-series` and `/tests` map to `TestSeriesServlet`; `/admin/tests` maps to `AdminTestSeriesServlet` with multipart limits; `/admin/test-reports` maps to `AdminTestReportServlet`; and `/test-media` maps to `TestMediaServlet`. `web.xml` parses as XML.

---

## 7. Manual Question Authoring

1. Admins can use visual controls for individual questions; no raw JSON editor is exposed.
2. The server builds and validates the display payload and separate answer key from the submitted component fields. Store answer keys only in `test_question_answer_keys`; never serialize them into student-facing responses.
3. Store image assets outside the public web root as immutable managed files. Configure the root with the `testMediaStorageRoot` context parameter, the `onlineinternship.testMediaRoot` system property, or `ONLINEINTERNSHIP_TEST_MEDIA_ROOT`; the default is under the service account's home directory. Media is delivered only through the authenticated `/test-media` servlet. Retain the asset while any attempt snapshot references it.
4. Verify each series has at least **40 active valid questions** before allowing an exam to start. The five seeded series are unpublished until that condition is met.

## 7.1 Excel Question Import

1. From `/admin/tests`, select an `.xlsx` workbook and a certification. Uploads are limited to 10 MB and are protected by the existing admin and CSRF checks.
2. The importer reads the named question worksheets, validates headers and rows, groups Yes/No, True/False, Matching, Dropdown, and Sentence Completion records by `Question_ID`, and saves valid questions through a single JDBC transaction.
3. Multiple correct MCQ answers are preserved in the answer-key JSON. Rows in `Review_Required` are skipped and displayed with their review reason. The result panel shows detected, imported, failed, skipped, and review counts with per-record details.
4. Image questions must contain an image embedded in the workbook and anchored to the question row (or match its package filename). Embedded image bytes are stored through the existing managed-media service, outside the public web root. Unsupported response shapes or invalid image references are reported and not inserted.
5. To verify extraction without a database, compile the Java project and run `com.onlineinternshipin.test.TestSeriesQuestionDataTest`; the test covers grouped records, multiple correct answers, embedded images, and review-sheet skipping. A live admin upload and database transaction still require an authenticated deployment and MySQL with V006 applied.

---

## 8. Database-backed Integration Verification Still Required

The checks below require an isolated MySQL instance with V006 applied; they have not been claimed as complete based only on Java compilation and unit checks.

- [ ] Test series with `< 40` questions cannot be started (`Start Test` blocked in UI and rejected by `TestAttemptDAO.startAttempt`).
- [ ] Starting an exam loads exactly `40` randomized active questions belonging only to that certification, 1 question at a time, and stores the original question/data/key snapshots.
- [ ] Single/multiple MCQ, multi-statement Yes/No and True/False, match, dropdown, sentence completion, and image-backed questions validate and grade by their type-specific shapes, including partial credit.
- [ ] Answer keys and key snapshots are absent from runner DTOs, `test-runner.jsp` attributes, network responses, and page source during `IN_PROGRESS`.
- [ ] `Next Question`, `Previous Question`, `Reset Answer`, `Review later`, and Question Palette retain answers across navigation and page refresh.
- [ ] Refresh/resume reuses the saved `started_at` and `deadline_at`; no request can change the attempt's saved question-count-based duration.
- [ ] Answer saves at/after the deadline are rejected; manual and timeout submissions share an idempotent finalization path and show `PASS`/`FAIL` against the attempt's saved passing threshold.
- [ ] Admin Test Reports (`/admin/test-reports`) lists all required fields and filters by certification, student name, and PASS/FAIL status.

---

## 9. Implemented Requirement — Server-Enforced Question-Count-Based Timer

The timer is implemented in the attempt DAO and student runner. Browser time is display-only; the stored database deadline is authoritative.

1. **Start and resume:** The V006 `test_attempts` row stores `started_at`, `deadline_at`, `submitted_at`, `status`, and a duration snapshot equal to the configured question count multiplied by 60 seconds. Set the start using database-server time and the deadline to exactly that duration later in the initial transaction. If an `IN_PROGRESS` attempt is resumed, return its existing deadline; never rewrite it on refresh, navigation, or resume.
2. **Display:** Include remaining time or the deadline in runner data and display a clear countdown. Browser JavaScript may update the display and request timeout submission, but must not set, persist, or extend the authoritative deadline.
3. **Enforcement:** Check server/database time against the stored deadline for every answer-save and submit operation. At or after the deadline, reject answer changes and finalize the attempt; a client clock change, timer pause, refresh, or delayed request must not grant extra time.
4. **Automatic submission:** When the countdown reaches zero, the browser should send the normal submission request. The server must also enforce the deadline on incoming requests so that a modified or inactive browser cannot continue answering.
5. **Idempotent finalization:** Use one transactional submit path for manual and timed submissions. Lock the attempt row, check its current state, grade once, set `status` to `SUBMITTED` for a manual submit before the deadline or `TIMED_OUT` at/after it, set `submitted_at`, and return the saved result when already finalized. This handles manual-submit and timeout races without duplicate grading.
6. **Verification still required:** Test first start, resume, refresh, navigation, client clock/timer manipulation, answer changes immediately before and at/after the deadline, delayed timeout requests, manual early submission, and concurrent manual/automatic submissions against an isolated database. Assert that only the server deadline determines acceptance and the attempt has one final result.
