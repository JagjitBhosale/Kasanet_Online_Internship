<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<%--
================================================================================
  FRONTEND VIEW: Admin Panel - Test Series & Question Bank Management
  URL Route:     GET /admin/tests  (optional ?seriesId=<id>&editQuestionId=<id>&editSeriesId=<id>)
================================================================================
  BACKEND INTEGRATION CONTRACT (AdminTestSeriesServlet.doGet):
  Required Request Attributes:
    - seriesList       : List<TestSeries> (all series with questionCount)
    - selectedSeries   : TestSeries (currently active series)
    - selectedSeriesId : Integer
    - questionBanks    : Map<Integer, List<TestQuestion>> (all certification question banks)
    - questionList     : List<TestQuestion> (questions for selectedSeriesId)
    - csrfToken        : String (SessionUtil.getOrCreateCsrfToken(request))
  Optional Attributes:
    - editQuestion     : TestQuestion (populated when ?editQuestionId=<id>)
    - editSeries       : TestSeries (populated when ?editSeriesId=<id>)
    - successMessage   : String
    - errorMessage     : String
    - loadError        : String

  FORM ACTIONS EXPECTED BY THIS PAGE (all POST /admin/tests with csrfToken):
    1. action="saveSeries"      -> testSeriesId (0 for create), code, shortName, title,
                                   passingPercentage, questionsPerExam, description, isPublished
    2. action="toggleSeries"    -> testSeriesId, published ("true"|"false")
    3. action="updatePassing"   -> testSeriesId, passingPercentage
    4. action="saveQuestion"    -> testSeriesId, questionId, questionType, questionText, typed builder fields;
                                   the servlet constructs separate display data and answer-key JSON.
    5. action="toggleQuestion"  -> testSeriesId, questionId, active
    6. action="deleteQuestion"  -> testSeriesId, questionId
    7. action="resetQuestions"  -> testSeriesId (clears all questions for selected series)
    8. action="importExcel"      -> testSeriesId, excelWorkbook (.xlsx); displays a per-question import report.
================================================================================
--%>
<%
    if (!com.onlineinternshipin.utility.SessionUtil.requireAdmin(request, response)) {
        return;
    }
    boolean backendMode = request.getAttribute("seriesList") != null
            || request.getAttribute("loadError") != null;
    pageContext.setAttribute("backendMode", backendMode);
    if (!backendMode) {
        response.sendRedirect(request.getContextPath() + "/admin/tests");
        return;
    }
%>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Test Series Management - Admin Portal</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&display=swap" rel="stylesheet">
    <style>
        *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
        :root {
            --sidebar-bg: #263238;
            --sidebar-text: #cfd8dc;
            --sidebar-header: #c62828;
            --accent: #1976d2;
            --danger: #d32f2f;
            --bg-page: #f8fafc;
            --border-color: #e2e8f0;
            --text-main: #1e293b;
            --text-muted: #64748b;
            --font: 'Inter', -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Arial, sans-serif;
        }
        body { min-height: 100vh; display: flex; overflow-x: hidden; font-family: var(--font); line-height: 1.5; background: var(--bg-page); color: var(--text-main); }
        .sidebar { position: fixed; top: 0; bottom: 0; left: 0; z-index: 100; display: flex; width: 260px; min-height: 100vh; flex-direction: column; background: var(--sidebar-bg); color: var(--sidebar-text); box-shadow: 2px 0 10px rgba(0,0,0,.15); transition: all .28s ease; }
        .sidebar.collapsed { transform: translateX(-260px); }
        .sidebar-header { display: flex; align-items: center; gap: 12px; padding: 16px 20px; border-bottom: 1px solid rgba(0,0,0,.12); color: #fff; background: var(--sidebar-header); }
        .sidebar-header img { width: auto; max-width: 44px; height: 38px; padding: 3px; border-radius: 6px; background: #fff; object-fit: contain; }
        .sidebar-header-text h2 { font-size: 1.05rem; font-weight: 700; line-height: 1.2; }
        .sidebar-header-text span { font-size: .75rem; letter-spacing: .5px; text-transform: uppercase; opacity: .85; }
        .sidebar-menu { flex: 1; padding: 14px 0; list-style: none; overflow-y: auto; }
        .sidebar-menu-item { margin-bottom: 2px; }
        .sidebar-link { display: flex; align-items: center; justify-content: space-between; padding: 13px 22px; border-left: 4px solid transparent; color: var(--sidebar-text); font-size: .92rem; font-weight: 500; text-decoration: none; transition: all .2s ease; }
        .sidebar-link-content { display: flex; align-items: center; gap: 12px; }
        .sidebar-link-icon { display: inline-block; width: 22px; font-size: 1.1rem; text-align: center; }
        .sidebar-link:hover { color: #fff; background: rgba(255,255,255,.06); }
        .sidebar-link.active { border-left-color: #ef4444; color: #fff; background: rgba(0,0,0,.28); font-weight: 600; }
        .main-wrapper { display: flex; min-width: 0; flex: 1; flex-direction: column; margin-left: 260px; transition: margin-left .28s ease; }
        .main-wrapper.full-width { margin-left: 0; }
        .topbar { position: sticky; top: 0; z-index: 90; display: flex; height: 56px; align-items: center; justify-content: space-between; padding: 0 24px; border-bottom: 1px solid var(--border-color); background: #fff; box-shadow: 0 1px 3px rgba(0,0,0,.06); }
        .topbar-left, .topbar-right { display: flex; align-items: center; gap: 14px; }
        .btn-toggle-sidebar { display: flex; align-items: center; justify-content: center; padding: 6px 10px; border: 1px solid var(--border-color); border-radius: 6px; color: var(--text-main); background: none; font-size: 1.2rem; cursor: pointer; }
        .portal-breadcrumb { font-size: .95rem; font-weight: 600; }
        .user-pill { display: flex; align-items: center; gap: 8px; font-size: .88rem; font-weight: 600; }
        .user-avatar { display: flex; width: 32px; height: 32px; align-items: center; justify-content: center; border-radius: 50%; color: #475569; background: #e2e8f0; font-size: .85rem; font-weight: 700; }
        .nav-btn { padding: 6px 14px; border-radius: 6px; font-size: .84rem; font-weight: 600; text-decoration: none; border: 0; cursor: pointer; font-family: inherit; }
        .nav-btn-outline { border: 1px solid #bfdbfe; color: var(--accent); background: #eff6ff; }
        .nav-btn-danger { color: #fff; background: var(--danger); }
        .page-content { flex: 1; padding: 24px 28px; }
        .page-main { width: min(1220px, 100%); margin: 0 auto; }
        .header-row { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px; margin-bottom: 20px; }
        h1 { font-size: 1.55rem; color: #1e293b; }
        .muted { color: var(--text-muted); font-size: .92rem; }
        .panel { background: #fff; border: 1px solid var(--border-color); border-radius: 12px; padding: 22px; margin-bottom: 22px; box-shadow: 0 4px 14px #0f172a0a; }
        .panel h2 { font-size: 1.12rem; margin-bottom: 14px; color: #0f172a; }
        .notice { border-radius: 8px; padding: 12px 16px; margin-bottom: 16px; font-weight: 500; }
        .notice.success { color: #065f46; background: #ecfdf5; border: 1px solid #a7f3d0; }
        .notice.error { color: #991b1b; background: #fef2f2; border: 1px solid #fecaca; }
        .table-wrap { overflow-x: auto; }
        table { width: 100%; border-collapse: collapse; min-width: 780px; }
        th, td { text-align: left; padding: 11px 10px; border-bottom: 1px solid #e2e8f0; vertical-align: top; font-size: .88rem; }
        th { background: #f8fafc; color: #475569; font-size: .78rem; text-transform: uppercase; letter-spacing: .03em; }
        .form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 15px; }
        .full { grid-column: 1 / -1; }
        label { display: block; font-size: .88rem; font-weight: 600; margin-bottom: 5px; }
        input[type="text"], input[type="search"], input[type="number"], input[type="file"], textarea, select {
            width: 100%; padding: 9px 12px; border: 1px solid #cbd5e1; border-radius: 7px; font: inherit; background: #fff;
        }
        input:focus, textarea:focus, select:focus { outline: none; border-color: #3b82f6; box-shadow: 0 0 0 3px rgba(59,130,246,.14); }
        textarea { min-height: 110px; resize: vertical; }
        .check-inline { display: flex; align-items: center; gap: 8px; font-weight: 600; }
        .check-inline input { width: auto; }
        .btn { display: inline-flex; align-items: center; justify-content: center; border: 0; border-radius: 7px; padding: 9px 15px; font: inherit; font-size: .88rem; font-weight: 600; cursor: pointer; text-decoration: none; gap: 6px; }
        .btn-sm { padding: 6px 11px; font-size: .82rem; }
        .btn-primary { background: #1d4ed8; color: #fff; }
        .btn-primary:hover { background: #1e40af; }
        .btn-secondary { background: #e0eafe; color: #1e3a8a; }
        .btn-secondary:hover { background: #c7d9fc; }
        .btn-danger { background: #fee2e2; color: #991b1b; }
        .btn-danger:hover { background: #fecaca; }
        .btn-success { background: #dcfce7; color: #166534; }
        .actions { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
        .badge { display: inline-block; padding: 3px 9px; border-radius: 999px; font-size: .76rem; font-weight: 700; }
        .badge-ready { background: #dcfce7; color: #166534; }
        .badge-warn { background: #fef3c7; color: #92400e; }
        .badge-pub { background: #dbeafe; color: #1e40af; }
        .badge-draft { background: #f1f5f9; color: #475569; }
        .selected-row { background: #eff6ff; }
        .question-bank-filter-grid { display: grid; grid-template-columns: minmax(260px, 1.6fr) repeat(2, minmax(180px, 1fr)); gap: 14px; align-items: end; padding: 16px; margin-bottom: 16px; border: 1px solid #e2e8f0; border-radius: 10px; background: #f8fafc; }
        .question-bank-filter-grid label { display: block; margin-bottom: 6px; color: #334155; font-size: .82rem; font-weight: 700; }
        .question-bank-filter-grid input[type="search"],
        .question-bank-filter-grid select { min-height: 44px; border-radius: 8px; background: #fff; }
        .question-bank-filter-grid input[type="search"]::placeholder { color: #94a3b8; }
        .question-bank-list { display: grid; gap: 12px; }
        .question-bank-accordion { overflow: hidden; border: 1px solid #dbe3ee; border-radius: 10px; background: #fff; }
        .question-bank-accordion[open] { border-color: #bfdbfe; box-shadow: 0 4px 14px rgba(15,23,42,.05); }
        .question-bank-summary { display: flex; align-items: center; gap: 14px; min-height: 68px; padding: 14px 18px; list-style: none; cursor: pointer; }
        .question-bank-summary::-webkit-details-marker { display: none; }
        .question-bank-summary:hover { background: #f8fafc; }
        .question-bank-summary::after { display: grid; width: 28px; height: 28px; flex: 0 0 28px; place-items: center; border: 1px solid #cbd5e1; border-radius: 50%; color: #1e3a8a; background: #fff; content: "+"; font-size: 1.1rem; font-weight: 700; }
        .question-bank-accordion[open] .question-bank-summary::after { content: "-"; }
        .question-bank-summary-main { display: grid; min-width: 0; gap: 2px; margin-right: auto; }
        .question-bank-title { color: #0f172a; font-size: .98rem; font-weight: 700; }
        .question-bank-code { color: #64748b; font-size: .8rem; }
        .question-bank-count { flex: 0 0 auto; padding: 4px 10px; border-radius: 999px; color: #1e40af; background: #dbeafe; font-size: .78rem; font-weight: 700; }
        .question-bank-content { padding: 16px; border-top: 1px solid #e2e8f0; }
        .question-bank-content .header-row { margin-bottom: 12px; }
        .question-bank-empty { padding: 14px; border-radius: 8px; color: #64748b; background: #f8fafc; font-size: .9rem; }
        .question-filter-empty td { padding: 16px; color: #64748b; text-align: center; }
        .option-preview-list { list-style: none; display: grid; gap: 4px; margin-top: 8px; }
        .option-preview-list li { padding: 4px 8px; border-radius: 5px; background: #f8fafc; font-size: .84rem; }
        .option-preview-list li.is-correct { background: #dcfce7; color: #166534; font-weight: 700; }
        .hint { font-size: .82rem; color: #64748b; margin-top: 4px; }
        .typed-hint { padding: 12px; border-radius: 8px; background: #f8fafc; color: #475569; font-size: .84rem; }
        .question-image-preview { max-width: 220px; max-height: 160px; object-fit: contain; border: 1px solid #cbd5e1; border-radius: 6px; background: #fff; }
        .builder-section { padding: 14px; margin-bottom: 14px; border: 1px solid #e2e8f0; border-radius: 9px; background: #f8fafc; }
        .builder-section h3 { margin-bottom: 10px; font-size: 1rem; }
        .builder-row { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) auto; align-items: end; gap: 10px; padding: 10px 0; border-bottom: 1px solid #e2e8f0; }
        .builder-row:last-child { border-bottom: 0; }
        .builder-row label { margin-bottom: 4px; }
        .builder-row-actions { display: flex; flex-wrap: wrap; gap: 5px; }
        .builder-row-actions button { padding: 6px 9px; border: 1px solid #cbd5e1; border-radius: 6px; color: #334155; background: #fff; cursor: pointer; }
        .builder-choice { display: flex; align-items: center; gap: 8px; margin: 8px 0; }
        .builder-choice input[type="text"] { flex: 1; }
        .builder-preview-actions { margin-top: 12px; }
        .question-preview { margin-top: 12px; padding: 14px; border: 1px solid #bfdbfe; border-radius: 8px; background: #eff6ff; }
        .question-preview p { margin: 5px 0; white-space: pre-wrap; }
        .builder-radio-label { display: flex; align-items: center; gap: 6px; font-size: .8rem; }
        .sidebar-backdrop { display: none; }
        @media (max-width: 992px) {
            .sidebar { transform: translateX(-260px); }
            .sidebar.mobile-open { transform: translateX(0); }
            .main-wrapper { margin-left: 0; }
            .sidebar-backdrop { position: fixed; inset: 0; z-index: 99; display: none; background: rgba(0,0,0,.5); }
            .sidebar-backdrop.show { display: block; }
        }
        @media (max-width: 680px) {
            .form-grid { grid-template-columns: 1fr; }
            .full { grid-column: auto; }
            .builder-row { grid-template-columns: 1fr; }
            .question-bank-filter-grid { grid-template-columns: 1fr; }
            .question-bank-summary { flex-wrap: wrap; padding: 13px 14px; }
            .question-bank-count { order: 2; }
        }
    </style>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/student-portal.css?v=admin-shell-20261208">
</head>
<body class="admin-panel-layout">
<jsp:include page="/WEB-INF/includes/admin-shell.jsp">
    <jsp:param name="active" value="tests"/>
    <jsp:param name="title" value="Test Series Management"/>
</jsp:include>

<main class="page-content">
<div class="page-main">
    <div class="header-row">
        <div>
            <h1>Test Series &amp; Question Bank Management</h1>
            <p class="muted">Configure certification test series, passing percentages, question counts, and separate question banks.</p>
        </div>
        <div class="actions">
            <a href="${pageContext.request.contextPath}/admin/test-reports" class="btn btn-secondary">View Student Test Reports &rarr;</a>
        </div>
    </div>

    <c:if test="${not empty successMessage}">
        <div class="notice success"><c:out value="${successMessage}"/></div>
    </c:if>
    <c:if test="${not empty errorMessage}">
        <div class="notice error"><c:out value="${errorMessage}"/></div>
    </c:if>
    <c:if test="${not empty loadError}">
        <div class="notice error"><c:out value="${loadError}"/></div>
    </c:if>
    <c:if test="${not empty excelImportReport}">
        <section class="panel" aria-live="polite">
            <h2>Excel Import Results</h2>
            <p class="muted">
                Detected: <strong><c:out value="${excelImportReport.totalQuestionsDetected}"/></strong> |
                Imported: <strong><c:out value="${excelImportReport.importedQuestions}"/></strong> |
                Failed: <strong><c:out value="${excelImportReport.failedQuestions}"/></strong> |
                Skipped: <strong><c:out value="${excelImportReport.skippedQuestions}"/></strong> |
                Manual review: <strong><c:out value="${excelImportReport.manualReviewQuestions}"/></strong>
            </p>
            <c:if test="${not empty excelImportReport.details}">
                <div class="table-wrap" style="margin-top:14px;">
                    <table>
                        <thead><tr><th>Question ID</th><th>Worksheet</th><th>Status</th><th>Details</th></tr></thead>
                        <tbody>
                            <c:forEach items="${excelImportReport.details}" var="item">
                                <tr>
                                    <td><c:out value="${empty item.questionId ? '-' : item.questionId}"/></td>
                                    <td><c:out value="${item.sheet}"/></td>
                                    <td><c:out value="${item.skipped ? 'Skipped / review required' : (item.failure ? 'Failed' : 'Notice')}"/></td>
                                    <td><c:out value="${item.reason}"/></td>
                                </tr>
                            </c:forEach>
                        </tbody>
                    </table>
                </div>
            </c:if>
        </section>
    </c:if>

    <c:choose>
        <%-- LIVE BACKEND MODE --%>
        <c:when test="${backendMode}">
            <c:if test="${empty loadError}">
            <section class="panel">
                <h2>Certification Test Series</h2>
                <div class="table-wrap">
                    <table>
                        <thead>
                            <tr>
                                <th>Code</th>
                                <th>Certification Name</th>
                                <th>Question Bank</th>
                                <th>Passing %</th>
                                <th>Visibility</th>
                                <th>Actions</th>
                            </tr>
                        </thead>
                        <tbody>
                            <c:forEach items="${seriesList}" var="ts">
                                <tr class="${ts.testSeriesId == selectedSeriesId ? 'selected-row' : ''}">
                                    <td><strong><c:out value="${ts.shortName}"/></strong><br><span class="muted"><c:out value="${ts.code}"/></span></td>
                                    <td><strong><c:out value="${ts.title}"/></strong></td>
                                    <td>
                                        <span class="badge ${ts.questionCount >= ts.questionsPerExam ? 'badge-ready' : 'badge-warn'}">
                                            <c:out value="${ts.questionCount}"/> / <c:out value="${ts.questionsPerExam}"/> questions
                                        </span>
                                    </td>
                                    <td>
                                        <form method="post" action="${pageContext.request.contextPath}/admin/tests" style="display:flex;gap:6px;align-items:center;max-width:170px;">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                            <input type="hidden" name="action" value="updatePassing">
                                            <input type="hidden" name="testSeriesId" value="${ts.testSeriesId}">
                                            <input type="number" name="passingPercentage" min="1" max="100" step="0.5"
                                                   value="<fmt:formatNumber value='${ts.passingPercentage}' maxFractionDigits='2' groupingUsed='false'/>"
                                                   aria-label="Passing percentage" style="padding:5px 8px;width:82px;">
                                            <button type="submit" class="btn btn-sm btn-secondary">Save</button>
                                        </form>
                                    </td>
                                    <td>
                                        <span class="badge ${ts.published ? 'badge-pub' : 'badge-draft'}">
                                            <c:out value="${ts.published ? 'Published' : 'Unpublished'}"/>
                                        </span>
                                    </td>
                                    <td>
                                        <div class="actions">
                                            <a href="${pageContext.request.contextPath}/admin/tests?seriesId=${ts.testSeriesId}#questionBankSection"
                                               class="btn btn-sm btn-primary">Manage Questions</a>
                                            <a href="${pageContext.request.contextPath}/admin/tests?seriesId=${ts.testSeriesId}&amp;editSeriesId=${ts.testSeriesId}#seriesFormPanel"
                                               class="btn btn-sm btn-secondary">Edit</a>
                                            <form method="post" action="${pageContext.request.contextPath}/admin/tests">
                                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                <input type="hidden" name="action" value="toggleSeries">
                                                <input type="hidden" name="testSeriesId" value="${ts.testSeriesId}">
                                                <input type="hidden" name="published" value="${!ts.published}">
                                                <button type="submit" class="btn btn-sm ${ts.published ? 'btn-danger' : 'btn-success'}">
                                                    <c:out value="${ts.published ? 'Unpublish' : 'Publish'}"/>
                                                </button>
                                            </form>
                                        </div>
                                    </td>
                                </tr>
                            </c:forEach>
                        </tbody>
                    </table>
                </div>
            </section>

            <section class="panel" id="seriesFormPanel">
                <h2><c:choose><c:when test="${not empty editSeries}">Edit Test Series</c:when><c:otherwise>Create New Test Series</c:otherwise></c:choose></h2>
                <form method="post" action="${pageContext.request.contextPath}/admin/tests">
                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                    <input type="hidden" name="action" value="saveSeries">
                    <input type="hidden" name="testSeriesId" value="${not empty editSeries ? editSeries.testSeriesId : 0}">
                    <div class="form-grid">
                        <div>
                            <label for="seriesCode">Code *</label>
                            <input type="text" id="seriesCode" name="code" maxlength="50" required placeholder="e.g. AZ-900"
                                   value="<c:out value='${editSeries.code}'/>">
                        </div>
                        <div>
                            <label for="seriesShortName">Short Display Name *</label>
                            <input type="text" id="seriesShortName" name="shortName" maxlength="100" required placeholder="e.g. AZ-900"
                                   value="<c:out value='${editSeries.shortName}'/>">
                        </div>
                        <div class="full">
                            <label for="seriesTitle">Full Certification Title *</label>
                            <input type="text" id="seriesTitle" name="title" maxlength="255" required placeholder="e.g. Microsoft AZ-900 – Azure Fundamentals"
                                   value="<c:out value='${editSeries.title}'/>">
                        </div>
                        <div>
                            <label for="seriesPassing">Passing Percentage (%) *</label>
                            <input type="number" id="seriesPassing" name="passingPercentage" min="1" max="100" step="0.5" required
                                   value="<c:out value='${not empty editSeries ? editSeries.passingPercentage : 70}'/>">
                        </div>
                        <div>
                            <label for="seriesQCount">Questions Per Exam *</label>
                            <input type="number" id="seriesQCount" name="questionsPerExam" min="1" step="1" required
                                   value="<c:out value='${not empty editSeries ? editSeries.questionsPerExam : 40}'/>">
                            <p class="hint">Default is 40. Each question adds one minute to the exam timer.</p>
                        </div>
                        <div class="full">
                            <label for="seriesDesc">Description</label>
                            <textarea id="seriesDesc" name="description" style="min-height:70px;"><c:out value="${editSeries.description}"/></textarea>
                        </div>
                        <div class="full check-inline">
                            <input type="checkbox" id="seriesPub" name="isPublished" value="true"
                                   <c:if test="${not empty editSeries and editSeries.published}">checked</c:if>>
                            <label for="seriesPub" style="margin:0;">Published (visible to students)</label>
                        </div>
                    </div>
                    <div class="actions" style="margin-top:14px;">
                        <button type="submit" class="btn btn-primary">
                            <c:choose><c:when test="${not empty editSeries}">Update Test Series</c:when><c:otherwise>Create Test Series</c:otherwise></c:choose>
                        </button>
                        <c:if test="${not empty editSeries}">
                            <a href="${pageContext.request.contextPath}/admin/tests?seriesId=${selectedSeriesId}" class="btn btn-secondary">Cancel</a>
                        </c:if>
                    </div>
                </form>
            </section>

            <section class="panel" id="questionBankSection">
                <div class="header-row" style="margin-bottom:16px;">
                    <div>
                        <h2>
                            <c:choose>
                                <c:when test="${not empty editQuestion}">Edit Question #<c:out value="${editQuestion.questionId}"/></c:when>
                                <c:otherwise>Add Question to <c:out value="${selectedSeries.shortName}"/></c:otherwise>
                            </c:choose>
                        </h2>
                        <p class="muted">
                            Selected Series: <strong><c:out value="${selectedSeries.title}"/></strong>
                            (<c:out value="${selectedSeries.questionCount}"/> questions in bank)
                        </p>
                    </div>
                    <div>
                        <form method="get" action="${pageContext.request.contextPath}/admin/tests" style="display:flex;gap:8px;align-items:center;">
                            <label for="switchSeries" style="margin:0;">Switch Series:</label>
                            <select id="switchSeries" name="seriesId" onchange="this.form.submit()" style="width:auto;min-width:240px;">
                                <c:forEach items="${seriesList}" var="ts">
                                    <option value="${ts.testSeriesId}" ${ts.testSeriesId == selectedSeriesId ? 'selected' : ''}>
                                        <c:out value="${ts.title}"/> (<c:out value="${ts.questionCount}"/>)
                                    </option>
                                </c:forEach>
                            </select>
                        </form>
                    </div>
                </div>

                <form method="post" action="${pageContext.request.contextPath}/admin/tests"
                      enctype="multipart/form-data" style="margin-bottom:22px;padding:16px;border:1px solid #dbeafe;border-radius:9px;background:#f8fbff;">
                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                    <input type="hidden" name="action" value="importExcel">
                    <input type="hidden" name="testSeriesId" value="${selectedSeriesId}">
                    <div class="form-grid">
                        <div>
                            <label for="excelWorkbook">Import questions from Excel (.xlsx)</label>
                            <input type="file" id="excelWorkbook" name="excelWorkbook"
                                   accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" required>
                            <p class="hint">Maximum 10 MB. Questions on Review_Required are reported but never imported.</p>
                        </div>
                        <div class="actions" style="align-self:end;">
                            <button type="submit" class="btn btn-primary">Upload and Import</button>
                        </div>
                    </div>
                </form>

                <form id="questionForm" method="post" action="${pageContext.request.contextPath}/admin/tests"
                      enctype="multipart/form-data" onsubmit="return validateQuestionForm();">
                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                    <input type="hidden" name="action" value="saveQuestion">
                    <input type="hidden" name="questionId" value="${not empty editQuestion ? editQuestion.questionId : 0}">
                    <div class="form-grid">
                        <div class="full">
                            <label for="qTestSeries">Test Series *</label>
                            <select id="qTestSeries" name="testSeriesId" required>
                                <c:forEach items="${seriesList}" var="ts">
                                    <option value="${ts.testSeriesId}"
                                            ${(not empty editQuestion ? editQuestion.testSeriesId : selectedSeriesId) == ts.testSeriesId ? 'selected' : ''}>
                                        <c:out value="${ts.title}"/>
                                    </option>
                                </c:forEach>
                            </select>
                        </div>
                        <div class="full">
                            <label for="questionType">Question Type *</label>
                            <select id="questionType" name="questionType" required>
                                <option value="SINGLE_MCQ" ${empty editQuestion or editQuestion.questionType == 'SINGLE_MCQ' ? 'selected' : ''}>Single-answer MCQ</option>
                                <option value="MULTI_MCQ" ${not empty editQuestion and editQuestion.questionType == 'MULTI_MCQ' ? 'selected' : ''}>Multiple-answer MCQ</option>
                                <option value="YES_NO" ${not empty editQuestion and editQuestion.questionType == 'YES_NO' ? 'selected' : ''}>Multiple Yes / No statements</option>
                                <option value="TRUE_FALSE" ${not empty editQuestion and editQuestion.questionType == 'TRUE_FALSE' ? 'selected' : ''}>Multiple True / False statements</option>
                                <option value="MATCH" ${not empty editQuestion and editQuestion.questionType == 'MATCH' ? 'selected' : ''}>Match the following</option>
                                <option value="DROPDOWN" ${not empty editQuestion and editQuestion.questionType == 'DROPDOWN' ? 'selected' : ''}>Dropdown / fill-in-the-blank</option>
                                <option value="SENTENCE_COMPLETION" ${not empty editQuestion and editQuestion.questionType == 'SENTENCE_COMPLETION' ? 'selected' : ''}>Sentence completion</option>
                                <option value="IMAGE_BASED" ${not empty editQuestion and editQuestion.questionType == 'IMAGE_BASED' ? 'selected' : ''}>Image-based question</option>
                            </select>
                        </div>
                        <div class="full">
                            <label for="qText">Question (Unlimited length) *</label>
                            <textarea id="qText" name="questionText" required placeholder="Enter the full question text..."><c:out value="${editQuestion.questionText}"/></textarea>
                        </div>
                        <div class="full question-builder">
                            <input type="hidden" id="questionDataSeed"
                                   value="<c:out value='${editQuestion.questionDataJson}'/>">
                            <input type="hidden" id="answerKeySeed"
                                   value="<c:out value='${editQuestion.answerKeyJson}'/>">
                            <div id="imageResponseTypeWrap" class="builder-section" hidden>
                                <label for="imageResponseType">Image question response type *</label>
                                <select id="imageResponseType" name="imageResponseType">
                                    <option value="SINGLE_MCQ">Single-answer MCQ</option>
                                    <option value="MULTI_MCQ">Multiple-answer MCQ</option>
                                    <option value="YES_NO">Multiple Yes / No statements</option>
                                    <option value="TRUE_FALSE">Multiple True / False statements</option>
                                    <option value="MATCH">Match the following</option>
                                    <option value="DROPDOWN">Dropdown</option>
                                    <option value="SENTENCE_COMPLETION">Sentence completion</option>
                                </select>
                            </div>
                            <div id="questionComponents"></div>
                            <div class="actions builder-preview-actions">
                                <button type="button" class="btn btn-secondary" id="previewQuestionBtn">Preview Question</button>
                            </div>
                            <div id="questionPreview" class="question-preview" hidden aria-live="polite"></div>
                        </div>
                        <div class="full image-upload-field">
                            <label for="questionImage">Question image (PNG, JPEG, or GIF; optional when an image is already attached)</label>
                            <input type="file" id="questionImage" name="questionImage" accept="image/png,image/jpeg,image/gif">
                            <p class="hint">Images are stored as managed assets, never as client-controlled file paths.</p>
                            <c:forEach items="${editQuestion.media}" var="editMedia">
                                <div style="display:inline-grid;gap:6px;margin:8px 10px 0 0;">
                                    <img class="question-image-preview"
                                         src="${pageContext.request.contextPath}/test-media?id=${editMedia.mediaAssetId}"
                                         alt="Existing question image">
                                    <label class="check-inline">
                                        <input type="checkbox" name="removeMediaId" value="${editMedia.mediaAssetId}">
                                        Remove this image
                                    </label>
                                </div>
                            </c:forEach>
                        </div>
                    </div>
                    <div class="actions" style="margin-top:16px;">
                        <button type="submit" class="btn btn-primary" name="addAnother" value="false">
                            <c:choose><c:when test="${not empty editQuestion}">Update Question</c:when><c:otherwise>Save Question</c:otherwise></c:choose>
                        </button>
                        <button type="submit" class="btn btn-secondary" name="addAnother" value="true">Save and Add Another</button>
                        <button type="button" class="btn btn-secondary" onclick="resetQuestionForm()">Reset Form</button>
                        <c:if test="${not empty editQuestion}">
                            <a href="${pageContext.request.contextPath}/admin/tests?seriesId=${selectedSeriesId}" class="btn btn-secondary">Cancel Edit</a>
                        </c:if>
                    </div>
                </form>

            </section>

            <section class="panel" id="questionBankSection">
                <div class="header-row">
                    <div>
                        <h2>Question Banks by Certification</h2>
                        <p class="muted">Expand a certification to view and manage its saved questions.</p>
                    </div>
                </div>

                <div class="question-bank-filter-grid">
                    <div>
                        <label for="questionSearch">Search question text</label>
                        <input type="search" id="questionSearch" placeholder="Search questions...">
                    </div>
                    <div>
                        <label for="questionTypeFilter">Question type</label>
                        <select id="questionTypeFilter">
                            <option value="">All types</option>
                            <option value="SINGLE_MCQ">Single-answer MCQ</option>
                            <option value="MULTI_MCQ">Multiple-answer MCQ</option>
                            <option value="YES_NO">Yes / No statements</option>
                            <option value="TRUE_FALSE">True / False statements</option>
                            <option value="MATCH">Match the following</option>
                            <option value="DROPDOWN">Dropdown</option>
                            <option value="SENTENCE_COMPLETION">Sentence completion</option>
                            <option value="IMAGE_BASED">Image-based</option>
                        </select>
                    </div>
                    <div>
                        <label for="questionStatusFilter">Question status</label>
                        <select id="questionStatusFilter">
                            <option value="">All statuses</option>
                            <option value="true">Active</option>
                            <option value="false">Inactive</option>
                        </select>
                    </div>
                </div>

                <div class="question-bank-list">
                    <c:forEach items="${seriesList}" var="bank">
                        <c:set var="bankQuestions" value="${questionBanks[bank.testSeriesId]}"/>
                        <details class="question-bank-accordion"
                                 ${bank.testSeriesId == selectedSeriesId ? 'open' : ''}>
                            <summary class="question-bank-summary">
                                <span class="question-bank-summary-main">
                                    <span class="question-bank-title"><c:out value="${bank.title}"/></span>
                                    <span class="question-bank-code">
                                        <c:out value="${bank.code}"/>
                                    </span>
                                </span>
                                <span class="question-bank-count">
                                    <c:out value="${bankQuestions.size()}"/> questions
                                </span>
                            </summary>
                            <div class="question-bank-content">
                                <div class="header-row">
                                    <p class="muted">
                                        <strong><c:out value="${bank.shortName}"/></strong>
                                        question bank
                                    </p>
                                    <c:if test="${not empty bankQuestions}">
                                        <form method="post" action="${pageContext.request.contextPath}/admin/tests"
                                              onsubmit="return confirm('Reset all questions in this certification question bank?');">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                            <input type="hidden" name="action" value="resetQuestions">
                                            <input type="hidden" name="testSeriesId" value="${bank.testSeriesId}">
                                            <button type="submit" class="btn btn-danger">Reset Question Bank</button>
                                        </form>
                                    </c:if>
                                </div>
                                <c:choose>
                                    <c:when test="${empty bankQuestions}">
                                        <p class="question-bank-empty">
                                            No questions added yet. Add at least
                                            <c:out value="${bank.questionsPerExam}"/> questions to enable student exams.
                                        </p>
                                    </c:when>
                                    <c:otherwise>
                                        <div class="table-wrap">
                                            <table>
                                                <thead>
                                                    <tr>
                                                        <th style="width:70px;">#</th>
                                                        <th>Question &amp; Options</th>
                                                        <th style="width:165px;">Actions</th>
                                                    </tr>
                                                </thead>
                                                <tbody>
                                                    <c:forEach items="${bankQuestions}" var="q" varStatus="st">
                                                        <tr class="question-bank-row"
                                                            data-question-text="<c:out value='${q.questionText}'/>"
                                                            data-question-type="<c:out value='${q.questionType}'/>"
                                                            data-question-active="${q.active}">
                                                            <td><strong>Q<c:out value="${st.count}"/></strong><br><span class="muted">ID ${q.questionId}</span></td>
                                                            <td>
                                                                <div style="white-space:pre-wrap;font-weight:600;color:#0f172a;"><c:out value="${q.questionText}"/></div>
                                                                <p class="hint">Type: <strong><c:out value="${q.questionType}"/></strong>
                                                                    <span class="badge ${q.active ? 'badge-ready' : 'badge-draft'}"><c:out value="${q.active ? 'Active' : 'Inactive'}"/></span>
                                                                </p>
                                                                <c:if test="${not empty q.options}">
                                                                    <ul class="option-preview-list">
                                                                        <c:forEach items="${q.options}" var="option" varStatus="optionStatus">
                                                                            <li class="${option.correct ? 'is-correct' : ''}">
                                                                                <c:out value="${optionStatus.count}"/>. <c:out value="${option.text}"/>
                                                                            </li>
                                                                        </c:forEach>
                                                                    </ul>
                                                                </c:if>
                                                                <c:if test="${empty q.options}">
                                                                    <p class="hint">Structured question content is managed in the visual editor.</p>
                                                                </c:if>
                                                                <c:forEach items="${q.media}" var="bankMedia">
                                                                    <img class="question-image-preview"
                                                                         src="${pageContext.request.contextPath}/test-media?id=${bankMedia.mediaAssetId}"
                                                                         alt="Question image">
                                                                </c:forEach>
                                                            </td>
                                                            <td>
                                                                <div class="actions">
                                                                    <form method="post" action="${pageContext.request.contextPath}/admin/tests">
                                                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                                        <input type="hidden" name="action" value="toggleQuestion">
                                                                        <input type="hidden" name="testSeriesId" value="${bank.testSeriesId}">
                                                                        <input type="hidden" name="questionId" value="${q.questionId}">
                                                                        <input type="hidden" name="active" value="${!q.active}">
                                                                        <button type="submit" class="btn btn-sm ${q.active ? 'btn-secondary' : 'btn-success'}">
                                                                            <c:out value="${q.active ? 'Deactivate' : 'Activate'}"/>
                                                                        </button>
                                                                    </form>
                                                                    <a href="${pageContext.request.contextPath}/admin/tests?seriesId=${bank.testSeriesId}&amp;editQuestionId=${q.questionId}#questionBankSection"
                                                                       class="btn btn-sm btn-secondary">Edit</a>
                                                                    <form method="post" action="${pageContext.request.contextPath}/admin/tests"
                                                                          onsubmit="return confirm('Delete Question ID #${q.questionId}?');">
                                                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                                        <input type="hidden" name="action" value="deleteQuestion">
                                                                        <input type="hidden" name="testSeriesId" value="${bank.testSeriesId}">
                                                                        <input type="hidden" name="questionId" value="${q.questionId}">
                                                                        <button type="submit" class="btn btn-sm btn-danger">Delete</button>
                                                                    </form>
                                                                </div>
                                                            </td>
                                                        </tr>
                                                    </c:forEach>
                                                    <tr class="question-filter-empty" hidden>
                                                        <td colspan="3">No questions match the selected filters.</td>
                                                    </tr>
                                                </tbody>
                                            </table>
                                        </div>
                                    </c:otherwise>
                                </c:choose>
                            </div>
                        </details>
                    </c:forEach>
                </div>
            </section>
            </c:if>
        </c:when>

        <%-- FRONTEND PREVIEW MODE --%>
        <c:otherwise>
            <div class="notice preview">
                <strong>Frontend Preview Mode:</strong> Interactive UI preview for Admin Test Series &amp; Question Management. Form submissions stay local in browser memory until <code>AdminTestSeriesServlet</code> is connected.
            </div>

            <section class="panel">
                <h2>Certification Test Series</h2>
                <div class="table-wrap">
                    <table>
                        <thead>
                            <tr>
                                <th>Code</th>
                                <th>Certification Name</th>
                                <th>Question Bank</th>
                                <th>Passing %</th>
                                <th>Visibility</th>
                                <th>Actions</th>
                            </tr>
                        </thead>
                        <tbody id="previewSeriesTable">
                            <tr>
                                <td><strong>AZ-900</strong></td>
                                <td><strong>Microsoft AZ-900 – Azure Fundamentals</strong></td>
                                <td><span class="badge badge-warn" id="cnt-AZ-900">1 / 40 questions</span></td>
                                <td><input type="number" value="70" min="1" max="100" style="width:80px;padding:5px 8px;"></td>
                                <td><span class="badge badge-pub">Published</span></td>
                                <td><button type="button" class="btn btn-sm btn-primary" onclick="selectPreviewSeries('AZ-900')">Manage Questions</button></td>
                            </tr>
                            <tr>
                                <td><strong>AI-901</strong></td>
                                <td><strong>Microsoft AI-901 – Azure AI Fundamentals</strong></td>
                                <td><span class="badge badge-warn" id="cnt-AI-901">1 / 40 questions</span></td>
                                <td><input type="number" value="70" min="1" max="100" style="width:80px;padding:5px 8px;"></td>
                                <td><span class="badge badge-pub">Published</span></td>
                                <td><button type="button" class="btn btn-sm btn-primary" onclick="selectPreviewSeries('AI-901')">Manage Questions</button></td>
                            </tr>
                            <tr>
                                <td><strong>PL-900</strong></td>
                                <td><strong>Microsoft PL-900 – Power Platform Fundamentals</strong></td>
                                <td><span class="badge badge-warn" id="cnt-PL-900">0 / 40 questions</span></td>
                                <td><input type="number" value="70" min="1" max="100" style="width:80px;padding:5px 8px;"></td>
                                <td><span class="badge badge-pub">Published</span></td>
                                <td><button type="button" class="btn btn-sm btn-primary" onclick="selectPreviewSeries('PL-900')">Manage Questions</button></td>
                            </tr>
                            <tr>
                                <td><strong>DP-900</strong></td>
                                <td><strong>Microsoft DP-900 – Azure Data Fundamentals</strong></td>
                                <td><span class="badge badge-warn" id="cnt-DP-900">0 / 40 questions</span></td>
                                <td><input type="number" value="70" min="1" max="100" style="width:80px;padding:5px 8px;"></td>
                                <td><span class="badge badge-pub">Published</span></td>
                                <td><button type="button" class="btn btn-sm btn-primary" onclick="selectPreviewSeries('DP-900')">Manage Questions</button></td>
                            </tr>
                            <tr>
                                <td><strong>Cisco Cybersecurity</strong></td>
                                <td><strong>Cisco – Cybersecurity</strong></td>
                                <td><span class="badge badge-warn" id="cnt-CISCO">0 / 40 questions</span></td>
                                <td><input type="number" value="70" min="1" max="100" style="width:80px;padding:5px 8px;"></td>
                                <td><span class="badge badge-pub">Published</span></td>
                                <td><button type="button" class="btn btn-sm btn-primary" onclick="selectPreviewSeries('CISCO')">Manage Questions</button></td>
                            </tr>
                        </tbody>
                    </table>
                </div>
            </section>

            <section class="panel" id="questionBankSection">
                <h2 id="previewFormTitle">Add / Edit Question (<span id="previewSeriesLabel">AI-901</span>)</h2>
                <form id="questionForm" onsubmit="return savePreviewQuestion(event);">
                    <input type="hidden" id="previewEditId" value="">
                    <div class="form-grid">
                        <div class="full">
                            <label for="previewSeriesSelect">Test Series *</label>
                            <select id="previewSeriesSelect" onchange="selectPreviewSeries(this.value)">
                                <option value="AZ-900">Microsoft AZ-900 – Azure Fundamentals</option>
                                <option value="AI-901" selected>Microsoft AI-901 – Azure AI Fundamentals</option>
                                <option value="PL-900">Microsoft PL-900 – Power Platform Fundamentals</option>
                                <option value="DP-900">Microsoft DP-900 – Azure Data Fundamentals</option>
                                <option value="CISCO">Cisco – Cybersecurity</option>
                            </select>
                        </div>
                        <div class="full">
                            <label for="qText">Question (Unlimited length) *</label>
                            <textarea id="qText" required placeholder="Enter full question text..."></textarea>
                        </div>
                        <div><label for="opt1">Option 1 *</label><input type="text" id="opt1" required></div>
                        <div><label for="opt2">Option 2 *</label><input type="text" id="opt2" required></div>
                        <div><label for="opt3">Option 3 *</label><input type="text" id="opt3" required></div>
                        <div><label for="opt4">Option 4 *</label><input type="text" id="opt4" required></div>
                        <div><label for="opt5">Option 5 (Optional for 4-option MCQs)</label><input type="text" id="opt5"></div>
                        <div>
                            <label for="correctOpt">Correct Answer (1-5) *</label>
                            <select id="correctOpt" required>
                                <option value="">-- Select Correct Option --</option>
                                <option value="1">Option 1</option>
                                <option value="2">Option 2</option>
                                <option value="3">Option 3</option>
                                <option value="4">Option 4</option>
                                <option value="5">Option 5</option>
                            </select>
                        </div>
                    </div>
                    <div class="actions" style="margin-top:16px;">
                        <button type="submit" class="btn btn-primary">Save Question</button>
                        <button type="button" class="btn btn-secondary" onclick="resetQuestionForm()">Reset Form</button>
                    </div>
                </form>
            </section>

            <section class="panel">
                <div class="header-row">
                    <h2>Question Bank (<span id="previewListSeries">AI-901</span>)</h2>
                    <button type="button" class="btn btn-danger" onclick="resetPreviewBank()">Reset Question Bank</button>
                </div>
                <div class="table-wrap">
                    <table>
                        <thead><tr><th style="width:70px;">#</th><th>Question &amp; Options</th><th style="width:165px;">Actions</th></tr></thead>
                        <tbody id="previewQuestionBody"></tbody>
                    </table>
                </div>
            </section>

            <script>
                (function () {
                    var currentSeries = "AI-901";
                    var nextId = 100;
                    var banks = {
                        "AZ-900": [{ id: 1, text: "Which Azure service provides serverless event-driven compute?", o1: "Azure Virtual Machines", o2: "Azure Functions", o3: "Azure Storage", o4: "Azure Virtual Network", o5: "", correct: 2 }],
                        "AI-901": [{ id: 2, text: "You have a website that includes customer reviews. You need to store the reviews in English and present them in each user's local language. Which NLP workload should you use?", o1: "speech recognition", o2: "language modeling", o3: "translation", o4: "key phrase extraction", o5: "", correct: 3 }],
                        "PL-900": [], "DP-900": [], "CISCO": []
                    };

                    window.selectPreviewSeries = function (code) {
                        currentSeries = code;
                        document.getElementById("previewSeriesSelect").value = code;
                        document.getElementById("previewSeriesLabel").textContent = code;
                        document.getElementById("previewListSeries").textContent = code;
                        renderBank();
                    };

                    window.savePreviewQuestion = function (e) {
                        e.preventDefault();
                        if (!validateQuestionForm()) return false;
                        var editId = document.getElementById("previewEditId").value;
                        var item = {
                            id: editId ? parseInt(editId, 10) : nextId++,
                            text: document.getElementById("qText").value.trim(),
                            o1: document.getElementById("opt1").value.trim(),
                            o2: document.getElementById("opt2").value.trim(),
                            o3: document.getElementById("opt3").value.trim(),
                            o4: document.getElementById("opt4").value.trim(),
                            o5: document.getElementById("opt5").value.trim(),
                            correct: parseInt(document.getElementById("correctOpt").value, 10)
                        };
                        var arr = banks[currentSeries];
                        if (editId) {
                            var idx = arr.findIndex(function (q) { return q.id === item.id; });
                            if (idx >= 0) arr[idx] = item;
                        } else {
                            arr.unshift(item);
                        }
                        resetQuestionForm();
                        document.getElementById("previewEditId").value = "";
                        renderBank();
                        return false;
                    };

                    window.editPreviewQ = function (id) {
                        var q = banks[currentSeries].find(function (x) { return x.id === id; });
                        if (!q) return;
                        document.getElementById("previewEditId").value = q.id;
                        document.getElementById("qText").value = q.text;
                        document.getElementById("opt1").value = q.o1;
                        document.getElementById("opt2").value = q.o2;
                        document.getElementById("opt3").value = q.o3;
                        document.getElementById("opt4").value = q.o4;
                        document.getElementById("opt5").value = q.o5 || "";
                        document.getElementById("correctOpt").value = String(q.correct);
                        document.getElementById("questionBankSection").scrollIntoView({ behavior: "smooth" });
                    };

                    window.deletePreviewQ = function (id) {
                        if (!window.confirm("Delete Question #" + id + "?")) return;
                        banks[currentSeries] = banks[currentSeries].filter(function (x) { return x.id !== id; });
                        renderBank();
                    };

                    window.resetPreviewBank = function () {
                        if (!window.confirm("Reset ALL questions for " + currentSeries + "?")) return;
                        banks[currentSeries] = [];
                        renderBank();
                    };

                    function esc(str) {
                        var div = document.createElement("div");
                        div.textContent = str;
                        return div.innerHTML;
                    }

                    function renderBank() {
                        Object.keys(banks).forEach(function (k) {
                            var badge = document.getElementById("cnt-" + k);
                            if (badge) {
                                badge.textContent = banks[k].length + " / 40 questions";
                                badge.className = "badge " + (banks[k].length >= 40 ? "badge-ready" : "badge-warn");
                            }
                        });
                        var tbody = document.getElementById("previewQuestionBody");
                        var arr = banks[currentSeries];
                        if (!arr.length) {
                            tbody.innerHTML = '<tr><td colspan="3" class="muted">No questions added yet for ' + esc(currentSeries) + '.</td></tr>';
                            return;
                        }
                        tbody.innerHTML = arr.map(function (q, i) {
                            var opts = [q.o1, q.o2, q.o3, q.o4];
                            if (q.o5) opts.push(q.o5);
                            var optHtml = opts.map(function (o, idx) {
                                return '<li class="' + (q.correct === idx + 1 ? 'is-correct' : '') + '">' + (idx + 1) + '. ' + esc(o) + '</li>';
                            }).join("");
                            return '<tr><td><strong>Q' + (i + 1) + '</strong></td>'
                                + '<td><div style="white-space:pre-wrap;font-weight:600;">' + esc(q.text) + '</div>'
                                + '<ul class="option-preview-list">' + optHtml + '</ul></td>'
                                + '<td><div class="actions">'
                                + '<button type="button" class="btn btn-sm btn-secondary" onclick="editPreviewQ(' + q.id + ')">Edit</button>'
                                + '<button type="button" class="btn btn-sm btn-danger" onclick="deletePreviewQ(' + q.id + ')">Delete</button>'
                                + '</div></td></tr>';
                        }).join("");
                    }
                    renderBank();
                })();
            </script>
        </c:otherwise>
    </c:choose>
</div>
</main>
</div>

<script>
    function toggleSidebar() {
        var sidebar = document.getElementById('sidebar');
        var mainWrapper = document.getElementById('mainWrapper');
        var backdrop = document.getElementById('sidebarBackdrop');
        if (window.innerWidth <= 992) {
            sidebar.classList.toggle('mobile-open');
            backdrop.classList.toggle('show');
        } else {
            sidebar.classList.toggle('collapsed');
            mainWrapper.classList.toggle('full-width');
        }
    }
    function handleAdminLogout() {
        if (window.confirm('Are you sure you want to log out from the Administrator Console?')) {
            window.location.href = '${pageContext.request.contextPath}/logout';
        }
    }
    (function () {
        var typeSelect = document.getElementById('questionType');
        var imageTypeWrap = document.getElementById('imageResponseTypeWrap');
        var imageTypeSelect = document.getElementById('imageResponseType');
        var components = document.getElementById('questionComponents');
        var preview = document.getElementById('questionPreview');
        var idCounter = 0;
        if (!typeSelect || !components) return;

        function parseSeed(id) {
            var value = document.getElementById(id).value;
            if (!value) return {};
            try {
                return JSON.parse(value);
            } catch (error) {
                window.console.error('Unable to load saved question data.', error);
                components.textContent = 'This saved question could not be loaded into the visual editor. Contact an administrator before changing it.';
                return {};
            }
        }

        function newId(prefix) {
            idCounter++;
            return prefix + Date.now().toString(36) + idCounter.toString(36);
        }

        function node(tag, className, text) {
            var element = document.createElement(tag);
            if (className) element.className = className;
            if (text !== undefined) element.textContent = text;
            return element;
        }

        function labeledInput(parent, labelText, name, value, required) {
            var wrapper = node('div');
            var label = node('label', '', labelText);
            var input = node('input');
            input.type = 'text';
            input.name = name;
            input.value = value || '';
            input.required = required !== false;
            label.appendChild(input);
            wrapper.appendChild(label);
            parent.appendChild(wrapper);
            return input;
        }

        function hiddenInput(parent, name, value) {
            var input = node('input');
            input.type = 'hidden';
            input.name = name;
            input.value = value;
            parent.appendChild(input);
            return input;
        }

        function makeActions(row, remove, reorder, onRemove) {
            var actions = node('div', 'builder-row-actions');
            if (reorder) {
                var up = node('button', '', '↑');
                up.type = 'button';
                up.title = 'Move up';
                up.addEventListener('click', function () {
                    if (row.previousElementSibling) row.parentNode.insertBefore(row, row.previousElementSibling);
                    if (reorder) reorder();
                });
                actions.appendChild(up);
                var down = node('button', '', '↓');
                down.type = 'button';
                down.title = 'Move down';
                down.addEventListener('click', function () {
                    if (row.nextElementSibling) row.parentNode.insertBefore(row.nextElementSibling, row);
                    if (reorder) reorder();
                });
                actions.appendChild(down);
            }
            if (remove) {
                var removeButton = node('button', '', 'Remove');
                removeButton.type = 'button';
                removeButton.addEventListener('click', function () {
                    row.remove();
                    if (reorder) reorder();
                    if (onRemove) onRemove();
                });
                actions.appendChild(removeButton);
            }
            row.appendChild(actions);
        }

        function section(title, hint) {
            var panel = node('section', 'builder-section');
            panel.appendChild(node('h3', '', title));
            if (hint) panel.appendChild(node('p', 'hint', hint));
            components.appendChild(panel);
            return panel;
        }

        function addButton(parent, text, callback) {
            var button = node('button', 'btn btn-sm btn-secondary', text);
            button.type = 'button';
            button.addEventListener('click', callback);
            parent.appendChild(button);
            return button;
        }

        function buildOptions(data, key, type) {
            var panel = section('Answer options', type === 'SINGLE_MCQ'
                ? 'Enter four required options. The fifth option is optional.'
                : 'Choose at least two correct options. Each option has a stable ID.');
            var list = node('div');
            panel.appendChild(list);
            var items = (data.options || []).slice();
            if (!items.length) {
                items = ['A', 'B', 'C', 'D'].map(function (id) {
                    return { id: id, text: '' };
                });
            }
            var correctIds = key.correctOptionIds || [];
            var addOptionButton;
            var maximum = type === 'SINGLE_MCQ' ? 5 : 10;

            function updateAddOptionButton() {
                if (!addOptionButton) return;
                var count = list.querySelectorAll('.builder-row').length;
                addOptionButton.disabled = count >= maximum;
                if (type === 'SINGLE_MCQ') {
                    addOptionButton.textContent = count >= 5
                        ? 'Optional fifth option added' : 'Add optional fifth option';
                }
            }

            function refreshOptionLabels() {
                var rows = list.querySelectorAll('.builder-row');
                Array.prototype.forEach.call(rows, function (row, index) {
                    var label = row.querySelector('input[name="optionText"]').parentNode;
                    var optionalFifth = type === 'SINGLE_MCQ' && index === 4;
                    label.firstChild.nodeValue = 'Option ' + String.fromCharCode(65 + index)
                        + ' text' + (optionalFifth ? ' (optional)' : ' *');
                });
            }

            function renderItem(item) {
                var optionIndex = list.querySelectorAll('.builder-row').length;
                var optionalFifth = type === 'SINGLE_MCQ' && optionIndex === 4;
                var row = node('div', 'builder-row');
                hiddenInput(row, 'optionId', item.id || newId('O'));
                var id = row.querySelector('input[name="optionId"]').value;
                var optionLabel = 'Option ' + String.fromCharCode(65 + optionIndex)
                    + ' text' + (optionalFifth ? ' (optional)' : ' *');
                labeledInput(row, optionLabel, 'optionText', item.text, !optionalFifth);
                var choiceWrap = node('div');
                var choiceLabel = node('label', 'builder-radio-label',
                    type === 'MULTI_MCQ' ? 'Correct option' : 'Correct answer');
                var choice = node('input');
                choice.type = type === 'MULTI_MCQ' ? 'checkbox' : 'radio';
                choice.name = 'correctOptionId';
                choice.value = id;
                choice.checked = correctIds.indexOf(id) >= 0;
                choiceLabel.insertBefore(choice, choiceLabel.firstChild);
                choiceWrap.appendChild(choiceLabel);
                row.insertBefore(choiceWrap, row.lastChild);
                list.appendChild(row);
                makeActions(row, type === 'MULTI_MCQ' || optionalFifth, null,
                    function () {
                        refreshOptionLabels();
                        updateAddOptionButton();
                    });
            }
            items.forEach(renderItem);
            addOptionButton = addButton(panel,
                type === 'SINGLE_MCQ' ? 'Add optional fifth option' : 'Add option', function () {
                var count = list.querySelectorAll('.builder-row').length;
                if (count >= maximum) return;
                renderItem({ id: newId('O'), text: '' });
                updateAddOptionButton();
            });
            updateAddOptionButton();
        }

        function buildStatements(data, key, type) {
            var first = type === 'YES_NO' ? 'YES' : 'TRUE';
            var second = type === 'YES_NO' ? 'NO' : 'FALSE';
            var panel = section('Statements', 'Add at least two statements and set the correct answer for each.');
            var list = node('div');
            panel.appendChild(list);
            var answers = key.answers || {};
            var items = (data.statements || []).slice();
            if (!items.length) items = [{ id: 'S1', text: '' }, { id: 'S2', text: '' }];
            function addStatement(item) {
                var row = node('div', 'builder-row');
                hiddenInput(row, 'statementId', item.id || newId('S'));
                var id = row.querySelector('input[name="statementId"]').value;
                labeledInput(row, 'Statement *', 'statementText', item.text, true);
                var answerWrap = node('div');
                var label = node('label', '', 'Correct answer *');
                var select = node('select');
                select.name = 'statementAnswer';
                select.required = true;
                [['', 'Select answer'], [first, first], [second, second]].forEach(function (optionData) {
                    var option = new Option(optionData[1], optionData[0]);
                    option.selected = (answers[id] || '').toUpperCase() === optionData[0];
                    select.appendChild(option);
                });
                label.appendChild(select);
                answerWrap.appendChild(label);
                row.insertBefore(answerWrap, row.lastChild);
                list.appendChild(row);
                makeActions(row, true, null);
            }
            items.forEach(addStatement);
            addButton(panel, 'Add statement', function () {
                addStatement({ id: newId('S'), text: '' });
            });
        }

        function buildMatches(data, key) {
            var panel = section('Matching pairs', 'Create at least two items on each side and assign each left item to one right item.');
            var rightItems = (data.rightItems || []).slice();
            var leftItems = (data.leftItems || []).slice();
            if (!rightItems.length) rightItems = [{ id: 'R1', text: '' }, { id: 'R2', text: '' }];
            if (!leftItems.length) leftItems = [{ id: 'L1', text: '' }, { id: 'L2', text: '' }];
            var rightSection = node('div', 'builder-section');
            rightSection.appendChild(node('h3', '', 'Right-side items'));
            var rightList = node('div');
            rightSection.appendChild(rightList);
            panel.appendChild(rightSection);
            var leftSection = node('div', 'builder-section');
            leftSection.appendChild(node('h3', '', 'Left-side items and answer key'));
            var leftList = node('div');
            leftSection.appendChild(leftList);
            panel.appendChild(leftSection);
            var matches = key.matches || {};

            function refreshMatchChoices() {
                var choices = Array.prototype.slice.call(rightList.querySelectorAll('.builder-row')).map(function (row) {
                    return {
                        id: row.querySelector('input[name="rightId"]').value,
                        text: row.querySelector('input[name="rightText"]').value
                    };
                });
                leftList.querySelectorAll('select').forEach(function (select) {
                    var selected = select.value || matches[select.name.substring(6)] || '';
                    select.innerHTML = '';
                    select.appendChild(new Option('Select a match', ''));
                    choices.forEach(function (choice) {
                        select.appendChild(new Option(choice.text || choice.id, choice.id));
                    });
                    select.value = selected;
                });
            }
            function addRight(item) {
                var row = node('div', 'builder-row');
                hiddenInput(row, 'rightId', item.id || newId('R'));
                labeledInput(row, 'Right item *', 'rightText', item.text, true);
                rightList.appendChild(row);
                makeActions(row, true, refreshMatchChoices);
                row.querySelector('input[name="rightText"]').addEventListener('input', refreshMatchChoices);
                refreshMatchChoices();
            }
            function addLeft(item) {
                var row = node('div', 'builder-row');
                hiddenInput(row, 'leftId', item.id || newId('L'));
                var id = row.querySelector('input[name="leftId"]').value;
                labeledInput(row, 'Left item *', 'leftText', item.text, true);
                var answerWrap = node('div');
                var label = node('label', '', 'Correct match *');
                var select = node('select');
                select.name = 'match_' + id;
                select.required = true;
                label.appendChild(select);
                answerWrap.appendChild(label);
                row.insertBefore(answerWrap, row.lastChild);
                leftList.appendChild(row);
                makeActions(row, true, null);
                select.addEventListener('change', function () { matches[id] = select.value; });
                refreshMatchChoices();
                if (matches[id]) select.value = matches[id];
            }
            rightItems.forEach(addRight);
            leftItems.forEach(addLeft);
            addButton(rightSection, 'Add right item', function () {
                addRight({ id: newId('R'), text: '' });
            });
            addButton(leftSection, 'Add left item', function () {
                addLeft({ id: newId('L'), text: '' });
            });
        }

        function buildDropdowns(data, key) {
            var panel = section('Dropdown blanks', 'Add one or more blanks. Each blank needs at least two choices and one correct choice.');
            var list = node('div');
            panel.appendChild(list);
            var selections = key.selections || {};
            var blanks = (data.blanks || []).slice();
            if (!blanks.length) {
                blanks = [{ id: 'B1', prompt: '', choices: [{ id: 'C1', text: '' }, { id: 'C2', text: '' }] }];
            }
            function addBlank(blank) {
                var blankPanel = node('section', 'builder-section');
                var blankId = blank.id || newId('B');
                hiddenInput(blankPanel, 'blankId', blankId);
                blankPanel.appendChild(node('h3', '', 'Blank ' + blankId));
                labeledInput(blankPanel, 'Blank prompt *', 'blankPrompt', blank.prompt || blank.text, true);
                var choices = node('div');
                blankPanel.appendChild(choices);
                var choiceRows = blank.choices || [{ id: 'C1', text: '' }, { id: 'C2', text: '' }];
                function addChoice(choice) {
                    var row = node('div', 'builder-choice');
                    var choiceId = choice.id || newId('C');
                    hiddenInput(row, 'choiceId_' + blankId, choiceId);
                    labeledInput(row, 'Choice *', 'choiceText_' + blankId, choice.text, true);
                    var radio = node('input');
                    radio.type = 'radio';
                    radio.name = 'dropdownCorrect_' + blankId;
                    radio.value = choiceId;
                    radio.required = true;
                    radio.checked = selections[blankId] === choiceId;
                    row.insertBefore(radio, row.firstChild);
                    var remove = node('button', 'builder-row-actions', 'Remove');
                    remove.type = 'button';
                    remove.addEventListener('click', function () { row.remove(); });
                    row.appendChild(remove);
                    choices.appendChild(row);
                }
                choiceRows.forEach(addChoice);
                addButton(blankPanel, 'Add choice', function () {
                    addChoice({ id: newId('C'), text: '' });
                });
                list.appendChild(blankPanel);
            }
            blanks.forEach(addBlank);
            addButton(panel, 'Add blank', function () {
                addBlank({ id: newId('B'), prompt: '', choices: [{ id: newId('C'), text: '' }, { id: newId('C'), text: '' }] });
            });
        }

        function buildSentenceCompletion(data, key) {
            var panel = section('Sentence blanks', 'Write the sentence in the question field and define each blank plus accepted answers here.');
            var settings = node('div', 'form-grid');
            panel.appendChild(settings);
            [
                ['caseSensitive', 'Case-sensitive answers', !!data.caseSensitive],
                ['ignorePunctuation', 'Ignore punctuation', !!data.ignorePunctuation],
                ['normalizeWhitespace', 'Normalize whitespace', data.normalizeWhitespace !== false]
            ].forEach(function (setting) {
                var wrapper = node('div');
                var label = node('label', '', setting[1]);
                var select = node('select');
                select.name = setting[0];
                select.appendChild(new Option('No', 'false'));
                select.appendChild(new Option('Yes', 'true'));
                select.value = setting[2] ? 'true' : 'false';
                label.appendChild(select);
                wrapper.appendChild(label);
                settings.appendChild(wrapper);
            });
            var list = node('div');
            panel.appendChild(list);
            var acceptedAnswers = key.acceptedAnswers || {};
            var blanks = (data.blanks || []).slice();
            if (!blanks.length) blanks = [{ id: 'B1', prompt: '' }];
            function addBlank(blank) {
                var blankPanel = node('section', 'builder-section');
                var id = blank.id || newId('B');
                hiddenInput(blankPanel, 'sentenceBlankId', id);
                blankPanel.appendChild(node('h3', '', 'Blank ' + id));
                labeledInput(blankPanel, 'Blank prompt *', 'sentenceBlankPrompt', blank.prompt, true);
                var answers = node('div');
                blankPanel.appendChild(answers);
                var values = acceptedAnswers[id] || [''];
                function addAcceptedAnswer(value) {
                    var row = node('div', 'builder-choice');
                    labeledInput(row, 'Accepted answer *', 'acceptedAnswer_' + id, value, true);
                    var remove = node('button', 'builder-row-actions', 'Remove');
                    remove.type = 'button';
                    remove.addEventListener('click', function () { row.remove(); });
                    row.appendChild(remove);
                    answers.appendChild(row);
                }
                values.forEach(addAcceptedAnswer);
                addButton(blankPanel, 'Add accepted answer', function () { addAcceptedAnswer(''); });
                list.appendChild(blankPanel);
            }
            blanks.forEach(addBlank);
            addButton(panel, 'Add blank', function () { addBlank({ id: newId('B'), prompt: '' }); });
        }

        function renderBuilder(data, key, requestedType) {
            components.innerHTML = '';
            var outerType = typeSelect.value;
            var currentType = requestedType || outerType;
            if (outerType === 'IMAGE_BASED') {
                imageTypeWrap.hidden = false;
                if (requestedType) imageTypeSelect.value = requestedType;
                currentType = imageTypeSelect.value;
            } else {
                imageTypeWrap.hidden = true;
            }
            if (currentType === 'SINGLE_MCQ' || currentType === 'MULTI_MCQ') {
                buildOptions(data, key, currentType);
            } else if (currentType === 'YES_NO' || currentType === 'TRUE_FALSE') {
                buildStatements(data, key, currentType);
            } else if (currentType === 'MATCH') {
                buildMatches(data, key);
            } else if (currentType === 'DROPDOWN') {
                buildDropdowns(data, key);
            } else if (currentType === 'SENTENCE_COMPLETION') {
                buildSentenceCompletion(data, key);
            }
            document.querySelector('.image-upload-field').style.display =
                outerType === 'IMAGE_BASED' ? '' : 'none';
        }

        function clearBuilder() {
            renderBuilder({}, {});
            preview.hidden = true;
        }

        window.resetQuestionForm = function () {
            document.getElementById('questionForm').reset();
            renderBuilder(parseSeed('questionDataSeed'), parseSeed('answerKeySeed'));
            preview.hidden = true;
        };

        window.validateQuestionForm = function () {
            var currentType = typeSelect.value === 'IMAGE_BASED' ? imageTypeSelect.value : typeSelect.value;
            var singleOptionCount = components.querySelectorAll('input[name="optionId"]').length;
            if (currentType === 'SINGLE_MCQ' && (singleOptionCount < 4 || singleOptionCount > 5)) {
                window.alert('Single-answer MCQs require four options; the fifth is optional.');
                return false;
            }
            if (currentType === 'MULTI_MCQ'
                    && components.querySelectorAll('input[name="optionId"]').length < 2) {
                window.alert('Multiple-answer MCQs require at least two options.');
                return false;
            }
            var correctOptions = components.querySelectorAll('input[name="correctOptionId"]:checked').length;
            if ((currentType === 'SINGLE_MCQ' && correctOptions !== 1)
                    || (currentType === 'MULTI_MCQ' && correctOptions < 2)) {
                window.alert(currentType === 'SINGLE_MCQ'
                    ? 'Select exactly one correct option.' : 'Select at least two correct options.');
                return false;
            }
            if ((currentType === 'YES_NO' || currentType === 'TRUE_FALSE')
                    && components.querySelectorAll('input[name="statementId"]').length < 2) {
                window.alert('Add at least two statements.');
                return false;
            }
            return true;
        };

        document.getElementById('previewQuestionBtn').addEventListener('click', function () {
            preview.innerHTML = '';
            preview.appendChild(node('strong', '', 'Question preview'));
            preview.appendChild(node('p', '', document.getElementById('qText').value));
            var displayFields = components.querySelectorAll(
                'input[name="optionText"], input[name="statementText"], input[name="leftText"], input[name="rightText"], input[name="blankPrompt"], input[name="sentenceBlankPrompt"]');
            Array.prototype.forEach.call(displayFields, function (field) {
                if (field.value.trim()) preview.appendChild(node('p', '', field.value));
            });
            preview.hidden = false;
        });
        function filterQuestionBank() {
            var search = document.getElementById('questionSearch');
            var typeFilter = document.getElementById('questionTypeFilter');
            var statusFilter = document.getElementById('questionStatusFilter');
            var searchValue = search ? search.value.trim().toLowerCase() : '';
            var typeValue = typeFilter ? typeFilter.value : '';
            var statusValue = statusFilter ? statusFilter.value : '';
            var filtersActive = Boolean(searchValue || typeValue || statusValue);
            var banks = document.querySelectorAll('.question-bank-accordion');
            Array.prototype.forEach.call(banks, function (bank) {
                var rows = bank.querySelectorAll('.question-bank-row');
                var visible = 0;
                Array.prototype.forEach.call(rows, function (row) {
                    var questionText = (row.getAttribute('data-question-text') || '').toLowerCase();
                    var matches = questionText.indexOf(searchValue) >= 0
                        && (!typeValue || row.getAttribute('data-question-type') === typeValue)
                        && (!statusValue || row.getAttribute('data-question-active') === statusValue);
                    row.hidden = !matches;
                    if (matches) visible++;
                });
                var empty = bank.querySelector('.question-filter-empty');
                if (empty) empty.hidden = visible > 0;
                if (filtersActive && visible > 0) bank.open = true;
            });
        }
        ['questionSearch', 'questionTypeFilter', 'questionStatusFilter'].forEach(function (id) {
            var control = document.getElementById(id);
            if (control) control.addEventListener('input', filterQuestionBank);
            if (control) control.addEventListener('change', filterQuestionBank);
        });
        typeSelect.addEventListener('change', clearBuilder);
        imageTypeSelect.addEventListener('change', function () { renderBuilder({}, {}); });
        var seedData = parseSeed('questionDataSeed');
        var seedKey = parseSeed('answerKeySeed');
        renderBuilder(seedData, seedKey, seedData.responseType);
    })();
</script>
</body>
</html>
