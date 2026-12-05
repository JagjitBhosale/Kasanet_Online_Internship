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
    4. action="saveQuestion"    -> testSeriesId, questionId (0 for add), questionText,
                                   option1..option4 (required), option5 (optional),
                                   correctOption ("1".."5"; validate option5 present if "5")
    5. action="deleteQuestion"  -> testSeriesId, questionId
    6. action="resetQuestions"  -> testSeriesId (clears all questions for selected series)
    7. action="importQuestions" -> multipart/form-data: testSeriesId, questionsFile (.csv/.xlsx)
================================================================================
--%>
<%
    if (!com.onlineinternshipin.utility.SessionUtil.requireAdmin(request, response)) {
        return;
    }
    boolean backendMode = request.getAttribute("seriesList") != null
            || request.getAttribute("loadError") != null;
    pageContext.setAttribute("backendMode", backendMode);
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
        .notice.preview { color: #1e40af; background: #eff6ff; border: 1px solid #bfdbfe; font-size: .9rem; }
        .table-wrap { overflow-x: auto; }
        table { width: 100%; border-collapse: collapse; min-width: 780px; }
        th, td { text-align: left; padding: 11px 10px; border-bottom: 1px solid #e2e8f0; vertical-align: top; font-size: .88rem; }
        th { background: #f8fafc; color: #475569; font-size: .78rem; text-transform: uppercase; letter-spacing: .03em; }
        .form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 15px; }
        .full { grid-column: 1 / -1; }
        label { display: block; font-size: .88rem; font-weight: 600; margin-bottom: 5px; }
        input[type="text"], input[type="number"], input[type="file"], textarea, select {
            width: 100%; padding: 9px 12px; border: 1px solid #cbd5e1; border-radius: 7px; font: inherit; background: #fff;
        }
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
        .option-preview-list { list-style: none; display: grid; gap: 4px; margin-top: 8px; }
        .option-preview-list li { padding: 4px 8px; border-radius: 5px; background: #f8fafc; font-size: .84rem; }
        .option-preview-list li.is-correct { background: #dcfce7; color: #166534; font-weight: 700; }
        .hint { font-size: .82rem; color: #64748b; margin-top: 4px; }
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
        }
    </style>
</head>
<body>
<div class="sidebar-backdrop" id="sidebarBackdrop" onclick="toggleSidebar()"></div>
<aside class="sidebar" id="sidebar">
    <div class="sidebar-header">
        <img src="${pageContext.request.contextPath}/assets/images/logo.png" alt="My Internship Technologies Logo">
        <div class="sidebar-header-text">
            <h2>My Internship</h2>
            <span>Technologies</span>
        </div>
    </div>
    <ul class="sidebar-menu">
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin" class="sidebar-link">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">🎓</span><span>Student Details</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/assignments" class="sidebar-link">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">📝</span><span>Assignment Management</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/courses" class="sidebar-link">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">🎥</span><span>Courses &amp; Lectures</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/tests" class="sidebar-link active" aria-current="page">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">🧪</span><span>Test Series Management</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/test-reports" class="sidebar-link">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">📊</span><span>Student Test Reports</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/evaluation-report" class="sidebar-link">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">📋</span><span>Internship Evaluation Report</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin?tab=offer-letter" class="sidebar-link">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">📄</span><span>Certification</span></span>
            </a>
        </li>
    </ul>
</aside>

<div class="main-wrapper" id="mainWrapper">
<header class="topbar">
    <div class="topbar-left">
        <button type="button" class="btn-toggle-sidebar" onclick="toggleSidebar()" title="Toggle Sidebar">☰</button>
        <div class="portal-breadcrumb">Online Internship Administration / Test Series Management</div>
    </div>
    <div class="topbar-right">
        <div class="user-pill">
            <span class="user-avatar">${not empty sessionScope.userName ? sessionScope.userName.substring(0, 1).toUpperCase() : 'A'}</span>
            <span>${not empty sessionScope.userName ? sessionScope.userName : 'Admin'}</span>
        </div>
        <a href="${pageContext.request.contextPath}/" class="nav-btn nav-btn-outline" target="_blank">Public Site</a>
        <button type="button" class="nav-btn nav-btn-danger" onclick="handleAdminLogout()">Logout</button>
    </div>
</header>

<main class="page-content">
<div class="page-main">
    <div class="header-row">
        <div>
            <h1>Test Series &amp; Question Bank Management</h1>
            <p class="muted">Configure certification test series, passing percentages, and separate question banks (40 questions required per exam).</p>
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
                            <input type="number" id="seriesQCount" name="questionsPerExam" min="40" max="200" step="1" required
                                   value="<c:out value='${not empty editSeries ? editSeries.questionsPerExam : 40}'/>">
                        </div>
                        <div class="full">
                            <label for="seriesDesc">Description</label>
                            <textarea id="seriesDesc" name="description" style="min-height:70px;"><c:out value="${editSeries.description}"/></textarea>
                        </div>
                        <div class="full check-inline">
                            <input type="checkbox" id="seriesPub" name="isPublished" value="true"
                                   <c:if test="${empty editSeries || editSeries.published}">checked</c:if>>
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

                <form id="questionForm" method="post" action="${pageContext.request.contextPath}/admin/tests" onsubmit="return validateQuestionForm();">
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
                            <label for="qText">Question (Unlimited length) *</label>
                            <textarea id="qText" name="questionText" required placeholder="Enter the full question text..."><c:out value="${editQuestion.questionText}"/></textarea>
                        </div>
                        <div>
                            <label for="opt1">Option 1 *</label>
                            <input type="text" id="opt1" name="option1" required value="<c:out value='${editQuestion.option1}'/>">
                        </div>
                        <div>
                            <label for="opt2">Option 2 *</label>
                            <input type="text" id="opt2" name="option2" required value="<c:out value='${editQuestion.option2}'/>">
                        </div>
                        <div>
                            <label for="opt3">Option 3 *</label>
                            <input type="text" id="opt3" name="option3" required value="<c:out value='${editQuestion.option3}'/>">
                        </div>
                        <div>
                            <label for="opt4">Option 4 *</label>
                            <input type="text" id="opt4" name="option4" required value="<c:out value='${editQuestion.option4}'/>">
                        </div>
                        <div>
                            <label for="opt5">Option 5 (Optional for 4-option MCQs)</label>
                            <input type="text" id="opt5" name="option5" value="<c:out value='${editQuestion.option5}'/>">
                        </div>
                        <div>
                            <label for="correctOpt">Correct Answer (1-5) *</label>
                            <select id="correctOpt" name="correctOption" required>
                                <option value="">-- Select Correct Option --</option>
                                <option value="1" ${editQuestion.correctOption == 1 ? 'selected' : ''}>Option 1</option>
                                <option value="2" ${editQuestion.correctOption == 2 ? 'selected' : ''}>Option 2</option>
                                <option value="3" ${editQuestion.correctOption == 3 ? 'selected' : ''}>Option 3</option>
                                <option value="4" ${editQuestion.correctOption == 4 ? 'selected' : ''}>Option 4</option>
                                <option value="5" ${editQuestion.correctOption == 5 ? 'selected' : ''}>Option 5</option>
                            </select>
                        </div>
                    </div>
                    <div class="actions" style="margin-top:16px;">
                        <button type="submit" class="btn btn-primary">
                            <c:choose><c:when test="${not empty editQuestion}">Update Question</c:when><c:otherwise>Save Question</c:otherwise></c:choose>
                        </button>
                        <button type="button" class="btn btn-secondary" onclick="resetQuestionForm()">Reset Form</button>
                        <c:if test="${not empty editQuestion}">
                            <a href="${pageContext.request.contextPath}/admin/tests?seriesId=${selectedSeriesId}" class="btn btn-secondary">Cancel Edit</a>
                        </c:if>
                    </div>
                </form>

                <div style="margin-top:24px;padding-top:20px;border-top:1px solid #e2e8f0;">
                    <h3 style="font-size:1rem;margin-bottom:8px;">Bulk Import Questions (.xlsx, .xls, or .csv)</h3>
                    <p class="hint" style="margin-bottom:10px;">
                        Columns supported: <code>question, option1, option2, option3, option4, option5 (optional), correct (1-5 or A-E)</code>.
                    </p>
                    <form method="post" action="${pageContext.request.contextPath}/admin/tests" enctype="multipart/form-data"
                          style="display:flex;flex-wrap:wrap;gap:10px;align-items:center;">
                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                        <input type="hidden" name="action" value="importQuestions">
                        <input type="hidden" name="testSeriesId" value="${selectedSeriesId}">
                        <input type="file" name="questionsFile" accept=".csv,.xlsx,.xls" required style="max-width:340px;">
                        <button type="submit" class="btn btn-secondary">Import into <c:out value="${selectedSeries.shortName}"/></button>
                    </form>
                </div>
            </section>

            <section class="panel">
                <div class="header-row">
                    <div>
                        <h2>Question Bank: <c:out value="${selectedSeries.title}"/> (<c:out value="${questionList.size()}"/>)</h2>
                        <p class="muted">Questions are stored separately per certification.</p>
                    </div>
                    <c:if test="${not empty questionList}">
                        <form method="post" action="${pageContext.request.contextPath}/admin/tests"
                              onsubmit="return confirm('Reset ALL questions in ${selectedSeries.shortName}? This will clear the entire question bank for this certification.');">
                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                            <input type="hidden" name="action" value="resetQuestions">
                            <input type="hidden" name="testSeriesId" value="${selectedSeriesId}">
                            <button type="submit" class="btn btn-danger">Reset Question Bank</button>
                        </form>
                    </c:if>
                </div>

                <c:choose>
                    <c:when test="${empty questionList}">
                        <p class="muted">No questions added yet for <c:out value="${selectedSeries.shortName}"/>. Add at least 40 questions to enable student exams.</p>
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
                                    <c:forEach items="${questionList}" var="q" varStatus="st">
                                        <tr>
                                            <td><strong>Q<c:out value="${st.count}"/></strong><br><span class="muted">ID ${q.questionId}</span></td>
                                            <td>
                                                <div style="white-space:pre-wrap;font-weight:600;color:#0f172a;"><c:out value="${q.questionText}"/></div>
                                                <ul class="option-preview-list">
                                                    <li class="${q.correctOption == 1 ? 'is-correct' : ''}">1. <c:out value="${q.option1}"/></li>
                                                    <li class="${q.correctOption == 2 ? 'is-correct' : ''}">2. <c:out value="${q.option2}"/></li>
                                                    <li class="${q.correctOption == 3 ? 'is-correct' : ''}">3. <c:out value="${q.option3}"/></li>
                                                    <li class="${q.correctOption == 4 ? 'is-correct' : ''}">4. <c:out value="${q.option4}"/></li>
                                                    <c:if test="${not empty q.option5}">
                                                        <li class="${q.correctOption == 5 ? 'is-correct' : ''}">5. <c:out value="${q.option5}"/></li>
                                                    </c:if>
                                                </ul>
                                            </td>
                                            <td>
                                                <div class="actions">
                                                    <a href="${pageContext.request.contextPath}/admin/tests?seriesId=${selectedSeriesId}&amp;editQuestionId=${q.questionId}#questionBankSection"
                                                       class="btn btn-sm btn-secondary">Edit</a>
                                                    <form method="post" action="${pageContext.request.contextPath}/admin/tests"
                                                          onsubmit="return confirm('Delete Question ID #${q.questionId}?');">
                                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                        <input type="hidden" name="action" value="deleteQuestion">
                                                        <input type="hidden" name="testSeriesId" value="${selectedSeriesId}">
                                                        <input type="hidden" name="questionId" value="${q.questionId}">
                                                        <button type="submit" class="btn btn-sm btn-danger">Delete</button>
                                                    </form>
                                                </div>
                                            </td>
                                        </tr>
                                    </c:forEach>
                                </tbody>
                            </table>
                        </div>
                    </c:otherwise>
                </c:choose>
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
    function resetQuestionForm() {
        var editId = document.getElementById('previewEditId');
        if (editId) editId.value = '';
        document.getElementById('qText').value = '';
        document.getElementById('opt1').value = '';
        document.getElementById('opt2').value = '';
        document.getElementById('opt3').value = '';
        document.getElementById('opt4').value = '';
        document.getElementById('opt5').value = '';
        document.getElementById('correctOpt').value = '';
    }
    function validateQuestionForm() {
        var opt5 = document.getElementById('opt5').value.trim();
        var correct = document.getElementById('correctOpt').value;
        if (correct === '5' && !opt5) {
            window.alert('Please enter Option 5 text if Option 5 is selected as the Correct Answer.');
            document.getElementById('opt5').focus();
            return false;
        }
        return true;
    }
</script>
</body>
</html>
