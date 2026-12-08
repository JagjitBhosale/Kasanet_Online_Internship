# Test Series Frontend Audit

> Historical snapshot: This audit records the frontend/backend state before Test Series backend implementation began. See `TEST_SERIES_BACKEND_PLAN.md` for the current implementation and remaining validation status.

## Scope and evidence

This audit covers the Test Series JSPs, their inline JavaScript and form actions, `web.xml`, Java controller/DAO/model code, and the database dump. The requested `Test Series.docx` was not present anywhere in the workspace, so the detailed requirements supplied in the task prompt were used as the SRS. `docs/TEST_SERIES_BACKEND_PLAN.md` was also reviewed as existing integration guidance.

The status values below describe what is actually present in the repository. A visible control is not treated as a working backend feature. “Completed” in the frontend column means the UI behavior is implemented in the browser preview where noted; it does not mean data is stored or trusted by the server.

## Requirement audit

| Requirement | Frontend status | Backend status | Remarks |
|---|---|---|---|
| Admin: five specified certification test series | Partially Completed | Not Implemented | The student catalog and admin preview contain five hard-coded certification entries. The admin live-data screen expects a `seriesList` attribute, but no Test Series controller supplies it. |
| Admin: create and edit test series, select certification, separate question banks | Partially Completed | Not Implemented | Admin JSP contains series forms, a series selector, and per-series question-bank areas. In the current JSP-mapped preview mode, these do not create or load persistent series or banks. |
| Admin: add, edit, delete, reset questions | Partially Completed | Not Implemented | Preview-mode question controls add, edit, delete, and reset in page-memory arrays only. Live-data forms post to the JSP-mapped route; no controller or DAO processes these actions. |
| Admin: five answer options per question | Partially Completed | Not Implemented | Options 1–4 are required but Option 5 is explicitly optional. The student preview renders five sample options; the backend-mode runner only renders Option 5 when supplied. |
| Admin: select correct answer from options 1–5 | Completed | Not Implemented | The JSP has a required dropdown for values 1–5 and a client-side check when Option 5 is selected. No server-side persistence or validation exists for this feature. |
| Admin: validate required fields | Partially Completed | Not Implemented | Browser `required` constraints and a JavaScript check cover the visible form; there is no Test Series server validation. |
| Admin: configure passing percentage | Partially Completed | Not Implemented | Percentage fields and save forms are present in the admin JSP. They do not update a stored threshold. Preview result calculation uses a fixed 70%. |
| Admin: publish/unpublish test series | Partially Completed | Not Implemented | Publish/unpublish controls are present in the expected live-data view, but no endpoint handles them. |
| Student: display available test series and separate Start Test buttons | Partially Completed | Not Implemented | Five catalog cards and separate links are present in static preview mode. Each launches the same generated question preview, not a series-specific bank. |
| Student: exactly 40 questions per examination | Partially Completed | Not Implemented | The preview hard-codes a 40-question UI. Questions 2–40 are generated placeholder text; no server checks the question count. |
| Student: randomized question order | Not Implemented | Not Implemented | Preview questions are addressed sequentially by question number; no randomized selection or ordering exists. |
| Student: one question at a time with five answer choices | Completed | Not Implemented | The runner preview displays one question and five sample choices. Actual examination data is not connected. |
| Student: next, previous, reset answer, question status/navigation, and answer persistence | Completed | Not Implemented | Browser preview implements navigation, answer reset, review status, a 40-question palette, and `sessionStorage` state. This is browser-only state, not server persistence. |
| Student: submit exam with confirmation | Completed | Not Implemented | Preview confirmation and result navigation work client-side. The live form action has no Test Series handler. |
| Results: student/certification, counts, marks, percentage, PASS/FAIL | Partially Completed | Not Implemented | The result JSP contains the requested fields and calculates a preview result in JavaScript. The preview uses a fixed passing threshold and sample calculation, not authoritative exam results. |
| Results: configurable pass threshold and examination history | Partially Completed | Not Implemented | A history table and percentage display are present; preview history is a single hard-coded sample row. Threshold configuration is not persisted. |
| Admin reports: required student, certification, date, answer-count, percentage, and status fields | Completed | Not Implemented | All requested columns are present in the report JSP; preview rows are hard-coded samples. |
| Admin reports: search and filtering | Completed | Not Implemented | Preview filtering works in the browser over the sample rows. The live GET form is not backed by a report endpoint. |
| Admin reports: CSV/Excel export | Partially Completed | Not Implemented | Client-side CSV export is implemented for the rendered table. No Excel file export or server-backed report export exists. |
| Timer: 40-minute duration, visible countdown, start-on-exam, survives navigation and refresh | Not Implemented | Not Implemented | No timer, deadline field, countdown UI, or persistent start time exists. |
| Timer: automatic submission, server deadline enforcement, anti-tampering, and duplicate-submit protection | Not Implemented | Not Implemented | No server-side attempt lifecycle exists. JavaScript alone cannot satisfy these security and correctness requirements. |

## Existing project implementation

- **Test Series JSPs:** `test-series.jsp`, `test-runner.jsp`, `test-result.jsp`, `admin-tests.jsp`, and `admin-test-reports.jsp` exist. They explicitly branch between expected “backend mode” request attributes and static preview mode.
- **Preview JavaScript:** It is embedded in the JSPs; no external Test Series JavaScript file exists. The runner generates placeholder questions and persists preview answers in tab-scoped `sessionStorage`. The report screen filters sample records and exports CSV client-side.
- **Servlet routes:** `web.xml` maps `/test-series` and `/tests`, `/admin/tests`, and `/admin/test-reports` to JSP files as temporary preview routes. No Test Series-specific Java Servlet, DAO, or model exists. `QuestionBankServlet` serves a separate subject-based question-bank page and does not implement certification tests.
- **Existing database objects:** The dump contains a legacy subject/topic test flow, detailed below. It is not a compatible schema for the certification Test Series. No dedicated certification-series, attempt, deadline, typed question, or snapshot schema exists in the dump or migrations V001-V005.
- **Project layout:** Java sources are under `src/com/onlineinternshipin/{controller,dao,model,utility,test}`; JSP views and `WEB-INF/web.xml` are under `WebContent`; shared CSS is under `WebContent/assets/css`; database scripts and migrations are under `Database`; project documentation is under `docs`.

## Follow-up: Assignment module removal

The Assignment admin/student JSPs, controllers, DAO, model, PDF-storage utility, sidebar links, dashboard cards/section, home-page claims, report-export rows, and servlet mappings have been removed. The `HomeStats` DTO and assignment-only statistics query were also removed after confirming there were no remaining consumers. Assignment-specific Java integration-test setup was removed. Existing database tables/records and the historical V004/V005 migrations remain unchanged; this task performs no database deletion.

## Existing database audit and migration decision

The following objects were inspected in `Database/onlineinternship.sql`, including their later index, auto-increment, and foreign-key clauses. No `test_series`, `test_questions`, attempt, timer, or completed-exam snapshot table is defined there. Migrations V001-V005 also contain no Test Series schema; V006 is the next migration version.

| Existing table | Dump columns | Primary key and indexes | Foreign keys | Fit for certification Test Series |
|---|---|---|---|---|
| `admintest` | `uid`, `sid`, `date` | No primary key or secondary index declared | None | A small legacy admin/date record; no series, question, attempt, or result structure. |
| `question` | `qid`, `que` | PK `qid` (auto-increment); no secondary index | None | Stores only generic question text. |
| `test_subject_table` | `sid`, `sname` | PK `sid` (auto-increment) | None | Subject names are not certification series and have no publication or pass-threshold fields. |
| `subject_level_table` | `lid`, `sid`, `lname` | PK `lid` (auto-increment); index `foregin_key1_idx(sid)` | `sid` → `test_subject_table.sid` (`ON DELETE/UPDATE CASCADE`) | Legacy subject/level hierarchy, not a series bank. |
| `subject_topics_test` | `tid`, `lid`, `topic_name` | PK `tid` (auto-increment); index `foreign_key2_idx(lid)` | `lid` → `subject_level_table.lid` (`ON DELETE/UPDATE CASCADE`) | Topic container only; no certification, exam duration, or attempt settings. |
| `topics_test_question` | `qid`, `tid`, `question`, `option1`–`option4`, `answer` | PK `qid` (auto-increment); index `foreign_key3_idx(tid)` | `tid` → `subject_topics_test.tid` (`ON DELETE/UPDATE CASCADE`) | Four fixed options and one raw answer field cannot represent all requested types or safely separate grading keys. |
| `test_info_table` | `tifid`, `tid`, `uid`, `qid`, `answer` | PK `tifid` (auto-increment); index `fkt3_idx(tid)` | Only `tid` → `subject_topics_test.tid` (`ON DELETE/UPDATE CASCADE`); no FK for `uid` or `qid` | A per-topic answer row without an attempt identity, ownership constraint, question FK, deadline, or snapshot. |
| `test_result_table` | `rid`, `tid`, `uid`, `result`, `lid`, `ans`, `notans`, `sid`, `level` | PK `rid` (auto-increment); index `result_fk_idx(tid)` | Only `tid` → `subject_topics_test.tid` (`ON DELETE/UPDATE CASCADE`); no FK for student, level, or subject identifiers | Basic legacy result counts; no certification attempt lifecycle, score percentage/pass threshold, timestamps, or immutable question/answer history. |
| `unanseredque` | `qid`, `id`, `que` | PK `qid` (auto-increment); no secondary index | None | Unlinked legacy unanswered-question storage; no attempt association or snapshot guarantees. |

`timeslot` and `Mtimeslot` contain an `exam` text field for scheduling/registration, not an examination question bank or attempt record. They are not candidates for reuse. The existing structures do not implement multiple-answer MCQ, Yes/No, matching, dropdown, or image-supported question payloads; the one existing answer key sits alongside question content. None stores an immutable 40-minute deadline or completed-attempt question/answer snapshots.

Therefore V006 is additive and uses distinct names. It does not alter or migrate these legacy rows. Its typed JSON presentation payload supports each requested interaction shape; answer keys are stored in separate server-only tables, attempts keep question, response, and answer-key snapshots, and immutable media references are retained for image questions. The dump remains protected and unchanged.

## Preview-only and non-functional controls

- The five student catalog cards, question content, and examination-history record are hard-coded preview data.
- Student **Start Test** links open a generated preview, not a saved attempt. The preview has 40 slots, but most are generic placeholders and order is not randomized.
- Admin preview-mode add/edit/delete/reset controls modify only JavaScript arrays and are lost on reload. Live-data question/series save, publish, passing-percentage save, import, delete, and reset forms post to the JSP-mapped route, for which there is no servlet action handler. Query-string “Edit” and “Manage Questions” links cannot load persisted records.
- Admin report filters and CSV export work against the two static example rows only. Export is CSV despite the combined “CSV / Excel” label.
- Runner navigation, answer selection, review marking, reset, confirmation, and preview result display are browser interactions only. They are not submitted to an examination backend.
- The result page’s preview values are calculated from submitted browser state; the history sample itself remains static.

## Pages, components, and improvement needs

- The Test Series catalog, runner, result, admin management, and report JSPs remain. The certification Offer Letter form is a tab within `admin.jsp`; the other retained admin functions have their own route/JSP. Assignment pages were removed in the follow-up cleanup.
- The timer/countdown UI is absent. All exam time requirements need both a visible frontend element and server-owned deadline enforcement.
- Make Option 5 required if the SRS requires five choices for every question; align the question bank and runner presentation with that rule.
- Replace hard-coded series, generated questions, sample history, and sample reports only during the approved backend phase; do not treat these previews as production data.
- Reuse the runner’s question card, option labels, navigation palette, status pills, report table, and existing CSV behavior when implementing the connected flow.
- Admin shell standardization reuses the Student Details sidebar/header design through `WEB-INF/includes/admin-shell.jsp` and the existing `assets/css/student-portal.css`.

## Navigation and verification notes

The shared admin sidebar points to the existing mappings: `/admin`, `/admin/courses`, `/admin/tests`, `/admin/test-reports`, `/admin/evaluation-report`, `/admin?tab=offer-letter`, and `/admin/performance-certificate`. The Assignment module has since been removed from the admin/student navigation and its application routes; its database tables and historical migrations are retained. The Test Series preview route mappings remain distinct; no duplicate mapping was introduced.

Static inspection verifies the route targets and common shell wiring. The local Tomcat server is reachable, and requesting `/OnLineInternship.in/admin` redirects to the login page. No authenticated admin session was available, so page rendering, cross-page navigation, and form interaction could not be exercised in-browser; live database behavior also remains unverified.

## Future implementation plan: authoritative examination timer

Implement this only with the Test Series backend phase:

1. On the first successful `startAttempt`, record a server-generated start instant and fixed deadline (start time plus 40 minutes). A resumed in-progress attempt must reuse the original deadline; refreshing or navigating must never create a new one.
2. Derive remaining time from server timestamps and include the remaining duration/deadline in runner responses. Render a clearly visible countdown; use client JavaScript only to display it and request automatic submission at zero.
3. Check the deadline on every answer-save and submit request using server/database time. Reject answer changes at or after the deadline and ensure a late request cannot extend or restart the attempt.
4. Route both manual and timeout submission through one transactional finalization operation. Lock the attempt row, check its state and deadline, grade once, mark it submitted atomically, and return the existing result for any duplicate/concurrent submission.
5. Test first start and resume, refresh, question navigation, altered client clocks/timers, requests just before/at/after deadline, automatic-submit network delay, manual early submission, and near-simultaneous manual/timeout submissions. Verify the deadline and final status are enforced by the server, not browser state.
