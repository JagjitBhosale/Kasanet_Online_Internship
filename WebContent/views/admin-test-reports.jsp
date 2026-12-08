<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<%--
================================================================================
  FRONTEND VIEW: Admin Panel - Student Test Reports
  URL Route:     GET /admin/test-reports  (optional ?seriesId=<id>&resultStatus=<PASS|FAIL>&search=<q>)
================================================================================
  BACKEND INTEGRATION CONTRACT (AdminTestSeriesServlet.doGet):
  Required Request Attributes:
    - seriesList         : List<TestSeries> (for certification filter dropdown)
    - reportRows         : List<TestReportRow> (submitted exams joined with student & test_series)
                           Fields: studentName, studentEmail, collegeName,
                                   certificationName, examinationDate,
                                   questionsAttempted, totalQuestions,
                                   correctAnswers, incorrectAnswers,
                                   percentage, resultStatus ("PASS" / "FAIL")
    - totalReports       : Integer
    - passCount          : Integer
    - failCount          : Integer
    - filterSeriesId     : Integer (or 0)
    - filterResultStatus : String ("", "PASS", or "FAIL")
    - searchQuery        : String
================================================================================
--%>
<%
    if (!com.onlineinternshipin.utility.SessionUtil.requireAdmin(request, response)) {
        return;
    }
    boolean backendMode = request.getAttribute("reportRows") != null
            || request.getAttribute("loadError") != null;
    pageContext.setAttribute("backendMode", backendMode);
    if (!backendMode) {
        response.sendRedirect(request.getContextPath() + "/admin/test-reports");
        return;
    }
%>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Student Test Reports - Admin Portal</title>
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
        .page-main { width: min(1280px, 100%); margin: 0 auto; }
        .header-row { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px; margin-bottom: 20px; }
        h1 { font-size: 1.55rem; color: #1e293b; }
        .muted { color: var(--text-muted); font-size: .92rem; }
        .kpi-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 14px; margin-bottom: 20px; }
        .kpi-card { background: #fff; border: 1px solid var(--border-color); border-radius: 10px; padding: 16px 20px; }
        .kpi-val { font-size: 1.55rem; font-weight: 800; color: #0f172a; }
        .kpi-lbl { font-size: .8rem; font-weight: 600; color: var(--text-muted); text-transform: uppercase; letter-spacing: .04em; }
        .panel { background: #fff; border: 1px solid var(--border-color); border-radius: 12px; padding: 22px; margin-bottom: 22px; box-shadow: 0 4px 14px #0f172a0a; }
        .filter-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 12px; align-items: end; }
        label { display: block; font-size: .84rem; font-weight: 600; margin-bottom: 5px; }
        input[type="text"], input[type="date"], select { width: 100%; min-height: 44px; padding: 9px 12px; border: 1px solid #cbd5e1; border-radius: 7px; color: #1e293b; font: inherit; background: #fff; }
        input[type="date"] { color-scheme: light; }
        input:focus, select:focus { outline: none; border-color: #3b82f6; box-shadow: 0 0 0 3px rgba(59,130,246,.14); }
        .btn { display: inline-flex; align-items: center; justify-content: center; border: 0; border-radius: 7px; padding: 9px 15px; font: inherit; font-size: .88rem; font-weight: 600; cursor: pointer; text-decoration: none; gap: 6px; }
        .btn-primary { background: #1d4ed8; color: #fff; }
        .btn-secondary { background: #e0eafe; color: #1e3a8a; }
        .btn-export { background: #16a34a; color: #fff; }
        .table-wrap { overflow-x: auto; }
        table { width: 100%; border-collapse: collapse; min-width: 980px; }
        th, td { text-align: left; padding: 11px 10px; border-bottom: 1px solid #e2e8f0; vertical-align: middle; font-size: .88rem; }
        th { background: #f8fafc; color: #475569; font-size: .78rem; text-transform: uppercase; letter-spacing: .03em; }
        .badge-pass { display: inline-block; padding: 3px 10px; border-radius: 999px; background: #dcfce7; color: #166534; font-weight: 700; font-size: .78rem; }
        .badge-fail { display: inline-block; padding: 3px 10px; border-radius: 999px; background: #fee2e2; color: #991b1b; font-weight: 700; font-size: .78rem; }
        .notice { border-radius: 8px; padding: 12px 16px; margin-bottom: 16px; }
        .notice.error { color: #991b1b; background: #fef2f2; border: 1px solid #fecaca; }
        .notice.preview { color: #1e40af; background: #eff6ff; border: 1px solid #bfdbfe; font-size: .9rem; }
        .sidebar-backdrop { display: none; }
        @media (max-width: 992px) {
            .sidebar { transform: translateX(-260px); }
            .sidebar.mobile-open { transform: translateX(0); }
            .main-wrapper { margin-left: 0; }
            .sidebar-backdrop { position: fixed; inset: 0; z-index: 99; display: none; background: rgba(0,0,0,.5); }
            .sidebar-backdrop.show { display: block; }
        }
    </style>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/student-portal.css?v=admin-shell-20261208">
</head>
<body class="admin-panel-layout">
<jsp:include page="/WEB-INF/includes/admin-shell.jsp">
    <jsp:param name="active" value="test-reports"/>
    <jsp:param name="title" value="Student Test Reports"/>
</jsp:include>

<main class="page-content">
<div class="page-main">
    <c:url var="exportCsvUrl" value="/admin/test-reports">
        <c:param name="format" value="csv"/>
        <c:param name="seriesId" value="${filterSeriesId}"/>
        <c:param name="resultStatus" value="${filterResultStatus}"/>
        <c:param name="search" value="${searchQuery}"/>
        <c:param name="fromDate" value="${fromDateFilter}"/>
        <c:param name="toDate" value="${toDateFilter}"/>
    </c:url>
    <c:url var="exportXlsxUrl" value="/admin/test-reports">
        <c:param name="format" value="xlsx"/>
        <c:param name="seriesId" value="${filterSeriesId}"/>
        <c:param name="resultStatus" value="${filterResultStatus}"/>
        <c:param name="search" value="${searchQuery}"/>
        <c:param name="fromDate" value="${fromDateFilter}"/>
        <c:param name="toDate" value="${toDateFilter}"/>
    </c:url>
    <div class="header-row">
        <div>
            <h1>Student Test Series Reports</h1>
            <p class="muted">View, search, filter, and export certification examination reports.</p>
        </div>
        <div style="display:flex;gap:10px;flex-wrap:wrap;">
            <a href="${pageContext.request.contextPath}/admin/tests" class="btn btn-secondary">&larr; Manage Test Series</a>
            <a href="<c:out value='${exportCsvUrl}'/>" class="btn btn-export">Export CSV</a>
            <a href="<c:out value='${exportXlsxUrl}'/>" class="btn btn-export">Export Excel</a>
        </div>
    </div>

    <c:if test="${not empty loadError}">
        <div class="notice error"><c:out value="${loadError}"/></div>
    </c:if>

    <c:choose>
        <%-- LIVE BACKEND MODE --%>
        <c:when test="${backendMode}">
            <div class="kpi-grid">
                <div class="kpi-card">
                    <div class="kpi-val"><c:out value="${totalReports}"/></div>
                    <div class="kpi-lbl">Submitted Exams</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-val" style="color:#15803d;"><c:out value="${passCount}"/></div>
                    <div class="kpi-lbl">Passed</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-val" style="color:#dc2626;"><c:out value="${failCount}"/></div>
                    <div class="kpi-lbl">Failed</div>
                </div>
            </div>

            <section class="panel">
                <form method="get" action="${pageContext.request.contextPath}/admin/test-reports" class="filter-grid">
                    <div>
                        <label for="filterSeries">Certification</label>
                        <select id="filterSeries" name="seriesId">
                            <option value="">All Certifications</option>
                            <c:forEach items="${seriesList}" var="ts">
                                <option value="${ts.testSeriesId}" ${filterSeriesId == ts.testSeriesId ? 'selected' : ''}>
                                    <c:out value="${ts.title}"/>
                                </option>
                            </c:forEach>
                        </select>
                    </div>
                    <div>
                        <label for="filterResult">PASS / FAIL Status</label>
                        <select id="filterResult" name="resultStatus">
                            <option value="">All Results</option>
                            <option value="PASS" ${filterResultStatus == 'PASS' ? 'selected' : ''}>PASS</option>
                            <option value="FAIL" ${filterResultStatus == 'FAIL' ? 'selected' : ''}>FAIL</option>
                        </select>
                    </div>
                    <div>
                        <label for="searchInput">Student Name / Email / College</label>
                        <input type="text" id="searchInput" name="search" maxlength="200" placeholder="Search student..." value="<c:out value='${searchQuery}'/>">
                    </div>
                    <div>
                        <label for="fromDate">From date</label>
                        <input type="date" id="fromDate" name="fromDate" value="<c:out value='${fromDateFilter}'/>">
                    </div>
                    <div>
                        <label for="toDate">To date</label>
                        <input type="date" id="toDate" name="toDate" value="<c:out value='${toDateFilter}'/>">
                    </div>
                    <div>
                        <label for="pageSize">Rows per page</label>
                        <select id="pageSize" name="pageSize">
                            <option value="100" ${pageSize == 100 ? 'selected' : ''}>100</option>
                            <option value="250" ${pageSize == 250 ? 'selected' : ''}>250</option>
                        </select>
                    </div>
                    <div style="display:flex;gap:8px;">
                        <button type="submit" class="btn btn-primary">Filter</button>
                        <a href="${pageContext.request.contextPath}/admin/test-reports" class="btn btn-secondary">Reset</a>
                    </div>
                </form>
            </section>

            <section class="panel">
                <c:choose>
                    <c:when test="${empty reportRows}">
                        <p class="muted">No submitted examination reports match the selected filters.</p>
                    </c:when>
                    <c:otherwise>
                        <div class="table-wrap">
                            <table id="reportsTable">
                                <thead>
                                    <tr>
                                        <th>Student Name</th>
                                        <th>Student Email</th>
                                        <th>College Name</th>
                                        <th>Certification Name</th>
                                        <th>Examination Date</th>
                                        <th>Questions Attempted</th>
                                        <th>Correct Answers</th>
                                        <th>Incorrect Answers</th>
                                        <th>Percentage</th>
                                        <th>PASS / FAIL Status</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    <c:forEach items="${reportRows}" var="r">
                                        <tr>
                                            <td><strong><c:out value="${r.studentName}"/></strong></td>
                                            <td><c:out value="${r.studentEmail}"/></td>
                                            <td><c:out value="${not empty r.collegeName ? r.collegeName : '-'}"/></td>
                                            <td><c:out value="${r.certificationName}"/></td>
                                            <td>
                                                <fmt:timeZone value="Asia/Kolkata">
                                                    <fmt:formatDate value="${r.examinationDate}" pattern="dd MMM yyyy, hh:mm a"/> IST
                                                </fmt:timeZone>
                                            </td>
                                            <td><c:out value="${r.questionsAttempted}"/> / <c:out value="${r.totalQuestions}"/></td>
                                            <td style="color:#15803d;font-weight:700;"><c:out value="${r.correctAnswers}"/></td>
                                            <td style="color:#dc2626;font-weight:700;"><c:out value="${r.incorrectAnswers}"/></td>
                                            <td><strong><fmt:formatNumber value="${r.percentage}" minFractionDigits="2" maxFractionDigits="2"/>%</strong></td>
                                            <td>
                                                <span class="${r.resultStatus == 'PASS' ? 'badge-pass' : 'badge-fail'}">
                                                    <c:out value="${r.resultStatus}"/>
                                                </span>
                                            </td>
                                        </tr>
                                    </c:forEach>
                                </tbody>
                            </table>
                        </div>
                    </c:otherwise>
                </c:choose>
                <c:if test="${pageCount > 1}">
                    <nav aria-label="Report pages" style="display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap;margin-top:18px;">
                        <c:if test="${currentPage > 1}">
                            <c:url var="previousReportsUrl" value="/admin/test-reports">
                                <c:param name="seriesId" value="${filterSeriesId}"/>
                                <c:param name="resultStatus" value="${filterResultStatus}"/>
                                <c:param name="search" value="${searchQuery}"/>
                                <c:param name="fromDate" value="${fromDateFilter}"/>
                                <c:param name="toDate" value="${toDateFilter}"/>
                                <c:param name="page" value="${currentPage - 1}"/>
                                <c:param name="pageSize" value="${pageSize}"/>
                            </c:url>
                            <a class="btn btn-secondary" href="<c:out value='${previousReportsUrl}'/>">Previous</a>
                        </c:if>
                        <span class="muted">Page <c:out value="${currentPage}"/> of <c:out value="${pageCount}"/> · <c:out value="${totalReports}"/> reports</span>
                        <c:if test="${currentPage < pageCount}">
                            <c:url var="nextReportsUrl" value="/admin/test-reports">
                                <c:param name="seriesId" value="${filterSeriesId}"/>
                                <c:param name="resultStatus" value="${filterResultStatus}"/>
                                <c:param name="search" value="${searchQuery}"/>
                                <c:param name="fromDate" value="${fromDateFilter}"/>
                                <c:param name="toDate" value="${toDateFilter}"/>
                                <c:param name="page" value="${currentPage + 1}"/>
                                <c:param name="pageSize" value="${pageSize}"/>
                            </c:url>
                            <a class="btn btn-secondary" href="<c:out value='${nextReportsUrl}'/>">Next</a>
                        </c:if>
                    </nav>
                </c:if>
            </section>
        </c:when>

        <%-- FRONTEND PREVIEW MODE --%>
        <c:otherwise>
            <div class="notice preview">
                <strong>Frontend Preview Mode:</strong> Displaying sample report rows with client-side filtering &amp; CSV export until <code>AdminTestSeriesServlet</code> provides <code>reportRows</code>.
            </div>

            <div class="kpi-grid">
                <div class="kpi-card"><div class="kpi-val" id="kpiTotal">2</div><div class="kpi-lbl">Submitted Exams</div></div>
                <div class="kpi-card"><div class="kpi-val" id="kpiPass" style="color:#15803d;">1</div><div class="kpi-lbl">Passed</div></div>
                <div class="kpi-card"><div class="kpi-val" id="kpiFail" style="color:#dc2626;">1</div><div class="kpi-lbl">Failed</div></div>
            </div>

            <section class="panel">
                <div class="filter-grid">
                    <div>
                        <label for="previewFilterSeries">Certification</label>
                        <select id="previewFilterSeries" onchange="filterPreviewReports()">
                            <option value="">All Certifications</option>
                            <option value="Microsoft AZ-900">Microsoft AZ-900 – Azure Fundamentals</option>
                            <option value="Microsoft AI-901">Microsoft AI-901 – Azure AI Fundamentals</option>
                            <option value="Microsoft PL-900">Microsoft PL-900 – Power Platform Fundamentals</option>
                            <option value="Microsoft DP-900">Microsoft DP-900 – Azure Data Fundamentals</option>
                            <option value="Cisco">Cisco – Cybersecurity</option>
                        </select>
                    </div>
                    <div>
                        <label for="previewFilterStatus">PASS / FAIL Status</label>
                        <select id="previewFilterStatus" onchange="filterPreviewReports()">
                            <option value="">All Results</option>
                            <option value="PASS">PASS</option>
                            <option value="FAIL">FAIL</option>
                        </select>
                    </div>
                    <div>
                        <label for="previewSearch">Student Name / Email / College</label>
                        <input type="text" id="previewSearch" placeholder="Search student..." oninput="filterPreviewReports()">
                    </div>
                    <div>
                        <button type="button" class="btn btn-secondary" onclick="resetPreviewFilters()">Reset</button>
                    </div>
                </div>
            </section>

            <section class="panel">
                <div class="table-wrap">
                    <table id="reportsTable">
                        <thead>
                            <tr>
                                <th>Student Name</th>
                                <th>Student Email</th>
                                <th>College Name</th>
                                <th>Certification Name</th>
                                <th>Examination Date</th>
                                <th>Questions Attempted</th>
                                <th>Correct Answers</th>
                                <th>Incorrect Answers</th>
                                <th>Percentage</th>
                                <th>PASS / FAIL Status</th>
                            </tr>
                        </thead>
                        <tbody id="previewReportBody">
                            <tr data-cert="Microsoft AI-901 – Azure AI Fundamentals" data-status="PASS">
                                <td><strong>Aarav Patel</strong></td>
                                <td>aarav.patel@example.com</td>
                                <td>VJTI Mumbai</td>
                                <td>Microsoft AI-901 – Azure AI Fundamentals</td>
                                <td>05 Dec 2026, 04:15 PM IST</td>
                                <td>40 / 40</td>
                                <td style="color:#15803d;font-weight:700;">34</td>
                                <td style="color:#dc2626;font-weight:700;">6</td>
                                <td><strong>85.00%</strong></td>
                                <td><span class="badge-pass">PASS</span></td>
                            </tr>
                            <tr data-cert="Microsoft AZ-900 – Azure Fundamentals" data-status="FAIL">
                                <td><strong>Sneha Kulkarni</strong></td>
                                <td>sneha.k@example.com</td>
                                <td>COEP Pune</td>
                                <td>Microsoft AZ-900 – Azure Fundamentals</td>
                                <td>05 Dec 2026, 03:00 PM IST</td>
                                <td>38 / 40</td>
                                <td style="color:#15803d;font-weight:700;">24</td>
                                <td style="color:#dc2626;font-weight:700;">14</td>
                                <td><strong>60.00%</strong></td>
                                <td><span class="badge-fail">FAIL</span></td>
                            </tr>
                        </tbody>
                    </table>
                </div>
            </section>

            <script>
                function filterPreviewReports() {
                    var cert = document.getElementById("previewFilterSeries").value.toLowerCase();
                    var st = document.getElementById("previewFilterStatus").value.toUpperCase();
                    var q = document.getElementById("previewSearch").value.trim().toLowerCase();
                    var rows = document.querySelectorAll("#previewReportBody tr");
                    var total = 0, pass = 0, fail = 0;
                    rows.forEach(function (tr) {
                        var rCert = (tr.dataset.cert || "").toLowerCase();
                        var rStatus = (tr.dataset.status || "").toUpperCase();
                        var txt = (tr.innerText || "").toLowerCase();
                        var ok = (!cert || rCert.indexOf(cert) !== -1)
                              && (!st || rStatus === st)
                              && (!q || txt.indexOf(q) !== -1);
                        tr.style.display = ok ? "" : "none";
                        if (ok) {
                            total++;
                            if (rStatus === "PASS") pass++; else fail++;
                        }
                    });
                    document.getElementById("kpiTotal").textContent = total;
                    document.getElementById("kpiPass").textContent = pass;
                    document.getElementById("kpiFail").textContent = fail;
                }
                function resetPreviewFilters() {
                    document.getElementById("previewFilterSeries").value = "";
                    document.getElementById("previewFilterStatus").value = "";
                    document.getElementById("previewSearch").value = "";
                    filterPreviewReports();
                }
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
    function exportReportsCsv() {
        var table = document.getElementById('reportsTable');
        if (!table) {
            window.alert('No reports available to export.');
            return;
        }
        var csv = '\uFEFF';
        var rows = table.querySelectorAll('tr');
        rows.forEach(function (tr) {
            if (tr.style.display === 'none') return;
            var cols = tr.querySelectorAll('th, td');
            var line = [];
            cols.forEach(function (cell) {
                var txt = (cell.innerText || cell.textContent || '').replace(/\s+/g, ' ').trim();
                if (txt.search(/("|,|\n)/g) >= 0) {
                    txt = '"' + txt.replace(/"/g, '""') + '"';
                }
                line.push(txt);
            });
            csv += line.join(',') + '\r\n';
        });
        var blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
        var url = URL.createObjectURL(blob);
        var a = document.createElement('a');
        a.href = url;
        a.download = 'Student_Test_Reports_' + new Date().toISOString().slice(0, 10) + '.csv';
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        URL.revokeObjectURL(url);
    }
</script>
</body>
</html>
