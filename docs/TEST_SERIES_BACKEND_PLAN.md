# Online Test Series Management System — Backend Implementation Plan

This plan explains how the backend team should implement the MySQL schema, Java Models, JDBC DAOs, Servlets, and `web.xml` wiring so that the completed frontend JSPs connect seamlessly without modifying frontend code.

---

## 1. Frontend Files & Integration Overview

All frontend pages support two modes automatically:
- **Preview Mode** (active right now while `<jsp-file>` mappings are in `WebContent/WEB-INF/web.xml` and request attributes are not yet set).
- **Live Backend Mode** (automatically activates as soon as the Servlets set the required `request.setAttribute(...)` values and forward to the JSPs).

| Route | JSP File | Role |
|---|---|---|
| `/test-series`, `/tests` | `WebContent/views/test-series.jsp` | Student |
| `/test-series?view=exam&attemptId=...&q=1` | `WebContent/views/test-runner.jsp` | Student |
| `/test-series?view=result&attemptId=...` | `WebContent/views/test-result.jsp` | Student |
| `/admin/tests` | `WebContent/views/admin-tests.jsp` | Admin |
| `/admin/test-reports` | `WebContent/views/admin-test-reports.jsp` | Admin |

---

## 2. Step 1 — Database Layer (`Database/migrations/V006__add_test_series_schema.sql`)

Create a new additive migration `Database/migrations/V006__add_test_series_schema.sql` (linked to existing `student(id)` with `InnoDB` and `utf8mb4`):

### Table 1: `test_series`
| Column | Type | Notes |
|---|---|---|
| `id` | `INT(11) PK AUTO_INCREMENT` | Primary key |
| `code` | `VARCHAR(50) UNIQUE NOT NULL` | e.g. `AZ-900`, `AI-901`, `PL-900`, `DP-900`, `CISCO-CYBER` |
| `title` | `VARCHAR(255) NOT NULL` | Full title (e.g. `Microsoft AZ-900 – Azure Fundamentals`) |
| `short_name` | `VARCHAR(100) NOT NULL` | Short badge/display label (e.g. `AZ-900`) |
| `description` | `TEXT NULL` | Certification summary |
| `questions_per_exam` | `INT(11) NOT NULL DEFAULT 40` | Fixed 40 per SRS |
| `passing_percentage` | `DECIMAL(5,2) NOT NULL DEFAULT 70.00` | Admin-configurable threshold |
| `is_published` | `TINYINT(1) NOT NULL DEFAULT 1` | Controls visibility on Student panel |
| `created_at`, `updated_at` | `TIMESTAMP` | Audit timestamps |

Seed the 5 required certification series using `INSERT IGNORE INTO test_series (...) VALUES (...)`:
1. `AZ-900` — `Microsoft AZ-900 – Azure Fundamentals`
2. `AI-901` — `Microsoft AI-901 – Azure AI Fundamentals`
3. `PL-900` — `Microsoft PL-900 – Power Platform Fundamentals`
4. `DP-900` — `Microsoft DP-900 – Azure Data Fundamentals`
5. `CISCO-CYBER` — `Cisco – Cybersecurity` (short_name: `Cisco Cybersecurity`)

### Table 2: `test_questions`
| Column | Type | Notes |
|---|---|---|
| `id` | `INT(11) PK AUTO_INCREMENT` | Primary key |
| `test_series_id` | `INT(11) NOT NULL` | `FK -> test_series(id) ON DELETE CASCADE` |
| `question_text` | `LONGTEXT NOT NULL` | Unlimited-length question text |
| `option_1` .. `option_4` | `TEXT NOT NULL` | First 4 required options |
| `option_5` | `TEXT NULL` | Optional 5th option |
| `correct_option` | `TINYINT(1) NOT NULL` | Value `1` to `5` |
| `created_at`, `updated_at` | `TIMESTAMP` | Audit timestamps |

### Table 3: `test_attempts`
| Column | Type | Notes |
|---|---|---|
| `id` | `INT(11) PK AUTO_INCREMENT` | Attempt ID |
| `student_id` | `INT(11) NOT NULL` | `FK -> student(id) ON DELETE CASCADE` |
| `test_series_id` | `INT(11) NOT NULL` | `FK -> test_series(id) ON DELETE CASCADE` |
| `total_questions` | `INT(11) NOT NULL DEFAULT 40` | 40 |
| `questions_attempted` | `INT(11) NOT NULL DEFAULT 0` | Count of answered questions |
| `questions_not_attempted` | `INT(11) NOT NULL DEFAULT 0` | Count of unanswered questions |
| `correct_answers` | `INT(11) NOT NULL DEFAULT 0` | Count of correct answers |
| `incorrect_answers` | `INT(11) NOT NULL DEFAULT 0` | `questions_attempted - correct_answers` |
| `total_marks`, `max_marks` | `INT(11) NOT NULL` | Score out of 40 |
| `passing_percentage` | `DECIMAL(5,2) NOT NULL` | Snapshot of series passing % at attempt start |
| `percentage` | `DECIMAL(5,2) NOT NULL DEFAULT 0.00` | `(correct_answers / total_questions) * 100` |
| `result_status` | `VARCHAR(10) NULL` | `PASS` or `FAIL` |
| `status` | `VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS'` | `IN_PROGRESS` or `SUBMITTED` |
| `started_at`, `submitted_at` | `TIMESTAMP` | Exam start and submission times |

### Table 4: `test_attempt_answers`
| Column | Type | Notes |
|---|---|---|
| `id` | `INT(11) PK AUTO_INCREMENT` | Row ID |
| `attempt_id` | `INT(11) NOT NULL` | `FK -> test_attempts(id) ON DELETE CASCADE` |
| `question_id` | `INT(11) NULL` | `FK -> test_questions(id) ON DELETE SET NULL` (preserves student results if admin resets bank) |
| `question_order` | `INT(11) NOT NULL` | Randomized order `1..40` (`UNIQUE(attempt_id, question_order)`) |
| `question_text_snapshot` | `LONGTEXT NOT NULL` | Frozen question text for this attempt |
| `option_1_snapshot` .. `option_4_snapshot` | `TEXT NOT NULL` | Frozen options 1-4 |
| `option_5_snapshot` | `TEXT NULL` | Frozen optional option 5 |
| `correct_option_snapshot` | `TINYINT(1) NOT NULL` | Server-side grading key (never sent during `IN_PROGRESS`) |
| `selected_option` | `TINYINT(1) NULL` | Student's selected answer `1..5` or `NULL` |
| `marked_for_review` | `TINYINT(1) NOT NULL DEFAULT 0` | `Review later` checkbox state |
| `is_correct` | `TINYINT(1) NOT NULL DEFAULT 0` | Computed on submission |

---

## 3. Step 2 — Java Models (`src/com/onlineinternshipin/model/`)

Create JavaBeans with exact getter names used by the JSP EL expressions:

1. **`TestSeries.java`**
   - `testSeriesId` (`int`), `code` (`String`), `title` (`String`), `shortName` (`String`), `description` (`String`), `questionsPerExam` (`int`), `passingPercentage` (`BigDecimal`), `published` (`boolean`), `questionCount` (`int`).
   - Helper getters: `isReadyForExam()` (`published && questionCount >= questionsPerExam`), `getQuestionsNeeded()` (`Math.max(0, questionsPerExam - questionCount)`).
2. **`TestQuestion.java`**
   - `questionId` (`int`), `testSeriesId` (`int`), `questionText` (`String`), `option1`..`option5` (`String`), `correctOption` (`int`).
3. **`TestAttempt.java`**
   - `attemptId` (`int`), `studentId` (`int`), `testSeriesId` (`int`), `testSeriesCode`, `testSeriesTitle`, `testSeriesShortName`, `totalQuestions`, `questionsAttempted`, `questionsNotAttempted`, `correctAnswers`, `incorrectAnswers`, `totalMarks`, `maxMarks`, `passingPercentage` (`BigDecimal`), `percentage` (`BigDecimal`), `resultStatus` (`String`), `status` (`String`), `startedAt`, `submittedAt`.
   - Helper getters: `isSubmitted()`, `isPassed()` (`"PASS".equalsIgnoreCase(resultStatus)`).
4. **`TestAttemptAnswer.java`**
   - `answerId`, `attemptId`, `questionId`, `questionOrder`, `questionText`, `option1`..`option5`, `selectedOption` (`Integer`, nullable), `markedForReview` (`boolean`), `correctOption` (`Integer`, **null while IN_PROGRESS**), `correct` (`boolean`).
   - Helper methods: `isAnswered()`, `getOptionText(Integer index)`.
5. **`TestReportRow.java`**
   - `studentName`, `studentEmail`, `collegeName`, `certificationName`, `examinationDate`, `questionsAttempted`, `totalQuestions`, `correctAnswers`, `incorrectAnswers`, `percentage`, `resultStatus`.

---

## 4. Step 3 — JDBC Data Access Objects (`src/com/onlineinternshipin/dao/`)

Use `DBConnection.getConnection()` and parameterized `PreparedStatement` queries:

1. **`TestSeriesDAO.java`**
   - `getAllTestSeries()` / `getPublishedTestSeries()` with subquery `COUNT(*)` from `test_questions`.
   - `getById(int id)`, `codeExists(String code, int excludeId)`.
   - `createTestSeries(TestSeries)`, `updateTestSeries(TestSeries)`, `setPublished(int id, boolean)`, `updatePassingPercentage(int id, BigDecimal)`.
2. **`TestQuestionDAO.java`**
   - `getQuestionsByTestSeries(int testSeriesId)`
   - `getQuestionById(int questionId)`
   - `addQuestion(TestQuestion)`, `addQuestionsBatch(int testSeriesId, List<TestQuestion>)` (for bulk Excel/CSV import)
   - `updateQuestion(TestQuestion)`, `deleteQuestion(int questionId, int testSeriesId)`, `resetQuestionBank(int testSeriesId)`
3. **`TestAttemptDAO.java`**
   - `startAttempt(int studentId, int testSeriesId)`:
     - Inside a transaction: check for an existing `IN_PROGRESS` attempt (resume if found); verify `is_published = 1` and `COUNT(*) >= 40`; select 40 questions with `ORDER BY RAND() LIMIT 40`; insert `test_attempts` + 40 snapshot rows in `test_attempt_answers` with `question_order = 1..40`.
   - `getAttemptQuestionsForRunner(int attemptId, int studentId)`:
     - Select all columns **EXCEPT** `correct_option_snapshot` and `is_correct` so correct answers cannot leak to the browser.
   - `saveAnswer(int attemptId, int studentId, int questionOrder, Integer selectedOption, Boolean markedForReview)`:
     - Verify ownership (`student_id`) and `status = 'IN_PROGRESS'`; if `selectedOption == 5`, verify `option_5_snapshot` is non-empty; update `selected_option` and `marked_for_review`.
   - `submitAttempt(int attemptId, int studentId)`:
     - Inside a transaction, `SELECT ... FROM test_attempts WHERE id = ? AND student_id = ? FOR UPDATE`.
     - If already `SUBMITTED`, return the existing `TestAttempt` immediately (prevents duplicate result generation).
     - Otherwise, evaluate each row in `test_attempt_answers`, compute `percentage = (correct * 100.0) / total_questions`, determine `PASS` / `FAIL` against `passing_percentage`, and atomically update `test_attempts` (`status = 'SUBMITTED'`, `submitted_at = NOW()`).
   - `getSubmittedAttemptAnswersForReview(int attemptId, int studentId)` (only when `status = 'SUBMITTED'`).
   - `getSubmittedAttemptsByStudent(int studentId)` (student history).
   - `getAdminTestReports(Integer testSeriesId, String search, String resultStatus)` (joins `test_attempts`, `student`, `test_series`).

---

## 5. Step 4 — Servlets & Integration Contracts (`src/com/onlineinternshipin/controller/`)

### A. `TestSeriesServlet` (`/test-series`, `/tests`)
- **Security:** `SessionUtil.requireLogin` + `SessionUtil.isStudent` (redirect admins to `/admin/tests`). Validate `SessionUtil.isValidCsrfToken` on all `POST` requests.
- **`GET /test-series` (Catalog):**
  - Sets `seriesList`, `inProgressMap`, `attemptHistory`, `csrfToken` -> forwards to `/views/test-series.jsp`.
- **`GET /test-series?view=exam&attemptId=<id>&q=<1..40>` (Exam Runner):**
  - Verifies attempt belongs to logged-in student. If `SUBMITTED`, redirects to `?view=result&attemptId=<id>`.
  - Sets `attempt`, `questions`, `currentQ`, `currentQuestion`, `attemptedCount`, `notAttemptedCount`, `reviewCount`, `csrfToken` -> forwards to `/views/test-runner.jsp`.
- **`GET /test-series?view=result&attemptId=<id>` (Result Screen):**
  - Verifies attempt belongs to logged-in student and `isSubmitted()`.
  - Sets `student` (`UserDAO.getUserById`), `attempt`, `reviewAnswers` -> forwards to `/views/test-result.jsp`.
- **`POST /test-series`:**
  - `action=start` (`testSeriesId`): calls `startAttempt`, redirects to `?view=exam&attemptId=<id>&q=1` (on error, stores flash message and redirects back to `/test-series`).
  - `action=saveAnswer` / `action=resetAnswer`: saves/clears selection + review flag; for `XMLHttpRequest` returns JSON `{"success": true, "attemptedCount": X, "notAttemptedCount": Y, "reviewCount": Z}`.
  - `action=submit`: optionally saves current question, calls `submitAttempt`, redirects (PRG) to `?view=result&attemptId=<id>`.

### B. `AdminTestSeriesServlet` (`/admin/tests`, `/admin/test-reports`)
- **Security:** `SessionUtil.requireAdmin` + `SessionUtil.isValidCsrfToken` on all `POST` requests (use `MultipartRequestUtil.withParsedParameters` for `multipart/form-data` bulk upload).
- **`GET /admin/tests`:**
  - Sets `seriesList`, `selectedSeries`, `selectedSeriesId`, `questionList`, optional `editQuestion` (`?editQuestionId`), optional `editSeries` (`?editSeriesId`), `csrfToken` -> forwards to `/views/admin-tests.jsp`.
- **`GET /admin/test-reports`:**
  - Reads optional `seriesId`, `resultStatus`, `search` params.
  - Sets `seriesList`, `reportRows`, `totalReports`, `passCount`, `failCount`, `filterSeriesId`, `filterResultStatus`, `searchQuery` -> forwards to `/views/admin-test-reports.jsp`.
- **`POST /admin/tests` Actions:**
  - `saveSeries`, `toggleSeries`, `updatePassing`, `saveQuestion` (require `questionText`, `option1`–`option4`, `correctOption` 1–5; require `option5` when `correctOption == 5`), `deleteQuestion`, `resetQuestions`, `importQuestions` (using Apache POI `poi-ooxml-5.2.5.jar` already in `WebContent/WEB-INF/lib/` to import your friends' sorted Excel/CSV question bank).

---

## 6. Step 5 — Wire `WebContent/WEB-INF/web.xml`

> **Stack & Compatibility Constraint:** Target the repository's existing stack without upgrading versions or dependencies: **Java 8 (JDK 1.8)**, **Servlets 3.1 / `javax.servlet.*`** (not `jakarta.servlet`), **JSP 2.3 / JSTL 1.2**, and **MySQL 5.7+ / 8.0+**. Keep `Database/migrations/V006__add_test_series_schema.sql` strictly additive. Do **not** add `@WebServlet` annotations for `/test-series`, `/tests`, `/admin/tests`, or `/admin/test-reports` unless you remove/replace the corresponding `<jsp-file>` mappings in `WebContent/WEB-INF/web.xml` (duplicate mappings fail Tomcat startup).

In `WebContent/WEB-INF/web.xml`, replace the 3 temporary `<jsp-file>` mappings (`TestSeriesView`, `AdminTestsView`, `AdminTestReportsView`) with the real `<servlet-class>` mappings:

```xml
<servlet>
    <servlet-name>TestSeriesServlet</servlet-name>
    <servlet-class>com.onlineinternshipin.controller.TestSeriesServlet</servlet-class>
</servlet>
<servlet-mapping>
    <servlet-name>TestSeriesServlet</servlet-name>
    <url-pattern>/test-series</url-pattern>
    <url-pattern>/tests</url-pattern>
</servlet-mapping>

<servlet>
    <servlet-name>AdminTestSeriesServlet</servlet-name>
    <servlet-class>com.onlineinternshipin.controller.AdminTestSeriesServlet</servlet-class>
    <multipart-config>
        <max-file-size>10485760</max-file-size>
        <max-request-size>11534336</max-request-size>
        <file-size-threshold>524288</file-size-threshold>
    </multipart-config>
</servlet>
<servlet-mapping>
    <servlet-name>AdminTestSeriesServlet</servlet-name>
    <url-pattern>/admin/tests</url-pattern>
    <url-pattern>/admin/test-reports</url-pattern>
</servlet-mapping>
```

---

## 7. Importing Friends' Sorted Questions into MySQL

1. Format your friends' sorted question sheets (`.xlsx` or `.csv`) with columns:
   `question, option1, option2, option3, option4, option5, correct` (`1`–`5` or `A`–`E`).
2. Either:
   - Upload each sheet directly through **Admin Panel → Test Series Management → Bulk Import Questions**, or
   - Generate `INSERT INTO test_questions (...)` SQL statements under `Database/seed_test_series.sql` and run them against `onlineinternship`.
3. Verify each of the 5 test series (`AZ-900`, `AI-901`, `PL-900`, `DP-900`, `CISCO-CYBER`) has at least **40 questions** before testing student exams.

---

## 8. Verification Checklist After Backend Implementation

- [ ] Test series with `< 40` questions cannot be started (`Start Test` blocked in UI and rejected by `TestAttemptDAO.startAttempt`).
- [ ] Starting an exam loads exactly `40` randomized questions belonging only to that certification, 1 question at a time.
- [ ] `correct_option` is absent from `test-runner.jsp` network responses and page source during `IN_PROGRESS`.
- [ ] `Next Question`, `Previous Question`, `Reset Answer`, `Review later`, and Question Palette retain answers across navigation and page refresh.
- [ ] Confirming `"Are you sure you want to submit your examination?"` grades once, blocks duplicate submissions/answer edits, and shows `PASS`/`FAIL` matching the admin's passing %.
- [ ] Admin Test Reports (`/admin/test-reports`) lists all required fields and filters by certification, student name, and PASS/FAIL status.
