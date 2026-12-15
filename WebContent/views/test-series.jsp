<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<%--
================================================================================
  FRONTEND VIEW: Student Test Series Catalog & History
  URL Route:     GET /test-series  (and /tests)
================================================================================
  BACKEND INTEGRATION CONTRACT (TestSeriesServlet.doGet):
  Required Request Attributes:
    - seriesList     : List<TestSeries> (published series)
                       Fields: testSeriesId, code, title, shortName, description,
                               questionsPerExam (40), passingPercentage,
                               questionCount, readyForExam (boolean), questionsNeeded
    - inProgressMap  : Map<Integer, TestAttempt> (key: testSeriesId -> active attemptId)
    - attemptHistory : List<TestAttempt> (submitted attempts for logged-in student)
                       Fields: attemptId, testSeriesShortName, testSeriesTitle,
                               attemptNumber, seriesAttemptCount, submittedAt, percentage,
                               resultStatus ("PASS"/"FAIL"), passed (boolean)
    - studentProfile : User (fullName, branch, collegeName)
    - totalCompletedAttempts, passedAttemptCount, failedAttemptCount : all-time totals
    - csrfToken      : String (from SessionUtil.getOrCreateCsrfToken(request))
  Optional Attributes:
    - errorMessage   : String (flash error, for example when fewer than the configured number of questions are available)
    - loadError      : String (database unavailable notice)

  FORM ACTIONS EXPECTED BY THIS PAGE:
    - Start Test: POST /test-series
      Params: csrfToken, action="start", testSeriesId
    - View Result: GET /test-series?view=result&attemptId=<id>
    - Resume Exam: GET /test-series?view=exam&attemptId=<id>&q=1
    - Download Full History: GET /test-series?view=downloadHistoryPdf
================================================================================
--%>
<%
    if (!com.onlineinternshipin.utility.SessionUtil.requireLogin(request, response)) {
        return;
    }
    if (com.onlineinternshipin.utility.SessionUtil.isAdmin(request)) {
        response.sendRedirect(request.getContextPath() + "/admin/tests");
        return;
    }

    boolean backendMode = request.getAttribute("seriesList") != null
            || request.getAttribute("loadError") != null;
    pageContext.setAttribute("backendMode", backendMode);

    if (!backendMode) {
        response.sendRedirect(request.getContextPath() + "/test-series");
        return;
    }
%>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Test Series - My Internship Technologies Portal</title>
    <style>
        *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
        body {
            background: #f4f7fc;
            color: #1e293b;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
            line-height: 1.5;
        }
        .container { max-width: 1260px; margin: 28px auto 56px; padding: 0 20px; }
        .page-banner {
            background: linear-gradient(135deg, #1a237e 0%, #2563eb 100%);
            color: #ffffff;
            border-radius: 14px;
            padding: 26px 30px;
            margin-bottom: 22px;
            box-shadow: 0 8px 24px rgba(30, 58, 138, 0.16);
        }
        .page-banner h1 { font-size: 1.7rem; font-weight: 800; margin-bottom: 6px; }
        .page-banner p { color: #dbeafe; font-size: 0.96rem; max-width: 780px; }
        .alert {
            padding: 13px 16px;
            border-radius: 9px;
            margin-bottom: 20px;
            font-weight: 500;
            border: 1px solid;
        }
        .alert-error { color: #991b1b; background: #fef2f2; border-color: #fecaca; }
        .alert-preview { color: #1e40af; background: #eff6ff; border-color: #bfdbfe; font-size: 0.9rem; }
        .section-heading {
            font-size: 1.18rem;
            font-weight: 700;
            color: #0f172a;
            margin: 10px 0 16px;
        }
        .series-grid {
            display: grid;
            grid-template-columns: repeat(auto-fill, minmax(330px, 1fr));
            gap: 20px;
            margin-bottom: 36px;
        }
        .series-card {
            background: #ffffff;
            border: 1px solid #dce5f2;
            border-radius: 14px;
            padding: 22px;
            display: flex;
            flex-direction: column;
            justify-content: space-between;
            box-shadow: 0 4px 14px rgba(15, 23, 42, 0.05);
            transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
        }
        .series-card:hover {
            transform: translateY(-2px);
            border-color: #93c5fd;
            box-shadow: 0 10px 24px rgba(30, 58, 138, 0.1);
        }
        .card-top {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 10px;
            margin-bottom: 12px;
        }
        .cert-badge {
            display: inline-block;
            padding: 4px 10px;
            border-radius: 999px;
            background: #eff6ff;
            border: 1px solid #bfdbfe;
            color: #1d4ed8;
            font-size: 0.78rem;
            font-weight: 700;
            letter-spacing: 0.03em;
        }
        .status-pill {
            display: inline-block;
            padding: 4px 10px;
            border-radius: 999px;
            font-size: 0.76rem;
            font-weight: 700;
        }
        .pill-ready { background: #ecfdf5; color: #047857; border: 1px solid #a7f3d0; }
        .pill-pending { background: #fffbeb; color: #b45309; border: 1px solid #fde68a; }
        .series-title { font-size: 1.15rem; font-weight: 700; color: #172554; margin-bottom: 8px; }
        .series-desc { font-size: 0.9rem; color: #64748b; margin-bottom: 16px; }
        .series-meta {
            display: grid;
            grid-template-columns: repeat(3, minmax(0, 1fr));
            gap: 8px;
            padding: 12px;
            border-radius: 10px;
            background: #f8fafc;
            border: 1px solid #e2e8f0;
            margin-bottom: 18px;
            text-align: center;
        }
        .meta-val { display: block; font-size: 0.96rem; font-weight: 700; color: #1e293b; }
        .meta-lbl { display: block; font-size: 0.72rem; color: #64748b; text-transform: uppercase; letter-spacing: 0.04em; }
        .btn-start {
            width: 100%;
            min-height: 42px;
            padding: 10px 16px;
            border: 0;
            border-radius: 8px;
            color: #ffffff;
            background: #1d4ed8;
            font: inherit;
            font-size: 0.94rem;
            font-weight: 700;
            cursor: pointer;
            text-decoration: none;
            display: flex;
            align-items: center;
            justify-content: center;
            transition: background 0.18s ease;
        }
        .btn-start:hover { background: #1e40af; }
        .btn-resume { background: #0f766e; }
        .btn-resume:hover { background: #0d5e57; }
        .btn-disabled {
            width: 100%;
            min-height: 42px;
            padding: 10px 16px;
            border: 1px solid #cbd5e1;
            border-radius: 8px;
            color: #64748b;
            background: #f1f5f9;
            font: inherit;
            font-size: 0.9rem;
            font-weight: 600;
            cursor: not-allowed;
        }
        .history-card {
            background: #ffffff;
            border: 1px solid #dce5f2;
            border-radius: 14px;
            padding: 22px;
            box-shadow: 0 4px 14px rgba(15, 23, 42, 0.05);
        }
        .history-heading-row {
            display: flex;
            align-items: center;
            justify-content: space-between;
            flex-wrap: wrap;
            gap: 12px;
        }
        .btn-history-report {
            display: inline-flex;
            align-items: center;
            min-height: 38px;
            padding: 8px 13px;
            border-radius: 7px;
            background: #1d4ed8;
            color: #ffffff;
            font-size: 0.84rem;
            font-weight: 700;
            text-decoration: none;
        }
        .btn-history-report:hover { background: #1e40af; }
        .student-details {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
            gap: 10px;
            margin: 14px 0 18px;
        }
        .student-detail {
            padding: 12px 14px;
            border: 1px solid #e2e8f0;
            border-radius: 9px;
            background: #f8fafc;
        }
        .student-detail-label {
            display: block;
            color: #64748b;
            font-size: 0.72rem;
            font-weight: 700;
            letter-spacing: 0.04em;
            text-transform: uppercase;
        }
        .student-detail-value {
            display: block;
            margin-top: 3px;
            color: #0f172a;
            font-weight: 700;
            overflow-wrap: anywhere;
        }
        .history-stats {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
            gap: 10px;
            margin: 4px 0 16px;
        }
        .history-stat {
            padding: 11px 14px;
            border-radius: 9px;
            background: #eff6ff;
            color: #1e3a8a;
            font-size: 0.82rem;
        }
        .history-stat strong {
            display: block;
            font-size: 1.15rem;
        }
        .table-wrap { overflow-x: auto; margin-top: 12px; }
        table { width: 100%; border-collapse: collapse; min-width: 820px; }
        th, td {
            padding: 12px 10px;
            border-bottom: 1px solid #e2e8f0;
            text-align: left;
            font-size: 0.9rem;
        }
        th { background: #f8fafc; color: #475569; font-size: 0.8rem; text-transform: uppercase; letter-spacing: 0.03em; }
        .badge-pass {
            display: inline-block; padding: 3px 10px; border-radius: 999px;
            background: #dcfce7; color: #166534; font-weight: 700; font-size: 0.78rem;
        }
        .badge-fail {
            display: inline-block; padding: 3px 10px; border-radius: 999px;
            background: #fee2e2; color: #991b1b; font-weight: 700; font-size: 0.78rem;
        }
        .btn-link {
            display: inline-block;
            padding: 6px 12px;
            border-radius: 6px;
            background: #eff6ff;
            color: #1d4ed8;
            font-weight: 600;
            font-size: 0.84rem;
            text-decoration: none;
        }
        .btn-link:hover { background: #dbeafe; }
        .empty-text { color: #64748b; font-size: 0.94rem; padding: 14px 0; }
    </style>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/student-portal.css">
</head>
<body>
    <jsp:include page="/views/student-navigation.jsp">
        <jsp:param name="active" value="test-series"/>
    </jsp:include>

    <main class="container">
        <section class="page-banner">
            <h1>Certification Test Series</h1>
            <p>Each certification uses its configured question count. Your answers are saved as you navigate between questions.</p>
        </section>

        <c:if test="${not empty loadError}">
            <div class="alert alert-error"><c:out value="${loadError}"/></div>
        </c:if>
        <c:if test="${not empty errorMessage}">
            <div class="alert alert-error"><c:out value="${errorMessage}"/></div>
        </c:if>

        <c:if test="${not backendMode}">
            <div class="alert alert-preview">
                <strong>Frontend Preview Mode:</strong> Showing sample certification cards because the backend controller (<code>TestSeriesServlet</code>) is not yet attached. Clicking <strong>Start Test</strong> launches an interactive 40-question UI preview.
            </div>
        </c:if>

        <h2 class="section-heading">Available Certification Mock Exams</h2>

        <c:choose>
            <%-- LIVE BACKEND MODE --%>
            <c:when test="${backendMode}">
                <c:choose>
                    <c:when test="${empty seriesList}">
                        <div class="history-card">
                            <p class="empty-text">No certification test series are currently published.</p>
                        </div>
                    </c:when>
                    <c:otherwise>
                        <div class="series-grid">
                            <c:forEach items="${seriesList}" var="ts">
                                <c:set var="inProg" value="${inProgressMap[ts.testSeriesId]}"/>
                                <article class="series-card">
                                    <div>
                                        <div class="card-top">
                                            <span class="cert-badge"><c:out value="${ts.shortName}"/></span>
                                            <c:choose>
                                                <c:when test="${ts.readyForExam}">
                                                    <span class="status-pill pill-ready">Ready (<c:out value="${ts.questionsPerExam}"/> Qs)</span>
                                                </c:when>
                                                <c:otherwise>
                                                    <span class="status-pill pill-pending">
                                                        <c:out value="${ts.questionCount}"/> / <c:out value="${ts.questionsPerExam}"/> Questions
                                                    </span>
                                                </c:otherwise>
                                            </c:choose>
                                        </div>
                                        <h3 class="series-title"><c:out value="${ts.title}"/></h3>
                                        <p class="series-desc"><c:out value="${ts.description}"/></p>
                                        <div class="series-meta">
                                            <div>
                                                <span class="meta-val"><c:out value="${ts.questionsPerExam}"/></span>
                                                <span class="meta-lbl">Questions</span>
                                            </div>
                                            <div>
                                                <span class="meta-val"><fmt:formatNumber value="${ts.passingPercentage}" maxFractionDigits="0"/>%</span>
                                                <span class="meta-lbl">Passing Score</span>
                                            </div>
                                            <div>
                                                <span class="meta-val"><c:out value="${ts.questionCount}"/></span>
                                                <span class="meta-lbl">Bank Size</span>
                                            </div>
                                        </div>
                                    </div>
                                    <div>
                                        <c:choose>
                                            <c:when test="${not empty inProg}">
                                                <a class="btn-start btn-resume"
                                                   href="${pageContext.request.contextPath}/test-series?view=exam&amp;attemptId=${inProg.attemptId}&amp;q=1">
                                                    Resume Examination &rarr;
                                                </a>
                                            </c:when>
                                            <c:when test="${ts.readyForExam}">
                                                <form method="post" action="${pageContext.request.contextPath}/test-series">
                                                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                    <input type="hidden" name="action" value="start">
                                                    <input type="hidden" name="testSeriesId" value="${ts.testSeriesId}">
                                                    <button type="submit" class="btn-start">Start Test &rarr;</button>
                                                </form>
                                            </c:when>
                                            <c:otherwise>
                                                <button type="button" class="btn-disabled" disabled
                                                        title="At least ${ts.questionsPerExam} questions are required before starting">
                                                    Requires <c:out value="${ts.questionsPerExam}"/> Questions (<c:out value="${ts.questionsNeeded}"/> more needed)
                                                </button>
                                            </c:otherwise>
                                        </c:choose>
                                    </div>
                                </article>
                            </c:forEach>
                        </div>
                    </c:otherwise>
                </c:choose>

                <section class="history-card">
                    <div class="history-heading-row">
                        <h2 class="section-heading" style="margin-top:0;">My Examination History</h2>
                        <a class="btn-history-report"
                           href="${pageContext.request.contextPath}/test-series?view=downloadHistoryPdf">
                            Download All-Time History PDF
                        </a>
                    </div>
                    <div class="student-details">
                        <div class="student-detail">
                            <span class="student-detail-label">Student Name</span>
                            <span class="student-detail-value">
                                <c:choose>
                                    <c:when test="${not empty studentProfile.fullName}"><c:out value="${studentProfile.fullName}"/></c:when>
                                    <c:otherwise>Not provided</c:otherwise>
                                </c:choose>
                            </span>
                        </div>
                        <div class="student-detail">
                            <span class="student-detail-label">Branch</span>
                            <span class="student-detail-value">
                                <c:choose>
                                    <c:when test="${not empty studentProfile.branch}"><c:out value="${studentProfile.branch}"/></c:when>
                                    <c:otherwise>Not provided</c:otherwise>
                                </c:choose>
                            </span>
                        </div>
                        <div class="student-detail">
                            <span class="student-detail-label">College Name</span>
                            <span class="student-detail-value">
                                <c:choose>
                                    <c:when test="${not empty studentProfile.collegeName}"><c:out value="${studentProfile.collegeName}"/></c:when>
                                    <c:otherwise>Not provided</c:otherwise>
                                </c:choose>
                            </span>
                        </div>
                    </div>
                    <div class="history-stats" aria-label="All-time examination summary">
                        <div class="history-stat">Completed attempts<strong><c:out value="${totalCompletedAttempts}"/></strong></div>
                        <div class="history-stat">Passed<strong><c:out value="${passedAttemptCount}"/></strong></div>
                        <div class="history-stat">Failed<strong><c:out value="${failedAttemptCount}"/></strong></div>
                    </div>
                    <c:choose>
                        <c:when test="${empty attemptHistory}">
                            <p class="empty-text">You have not submitted any test series attempts yet. Select any certification above to get started.</p>
                        </c:when>
                        <c:otherwise>
                            <div class="table-wrap">
                                <table>
                                    <thead>
                                        <tr>
                                            <th>Certification</th>
                                            <th>Attempt</th>
                                            <th>Test ID</th>
                                            <th>Date</th>
                                            <th>Percentage</th>
                                            <th>Result</th>
                                            <th>Action</th>
                                        </tr>
                                    </thead>
                                    <tbody>
                                        <c:forEach items="${attemptHistory}" var="att">
                                            <tr>
                                                <td>
                                                    <strong><c:out value="${att.testSeriesShortName}"/></strong><br>
                                                    <span style="color:#64748b;font-size:0.82rem;"><c:out value="${att.testSeriesTitle}"/></span>
                                                </td>
                                                <td><c:out value="${att.attemptNumber}"/> of <c:out value="${att.seriesAttemptCount}"/></td>
                                                <td><c:out value="${att.attemptId}"/></td>
                                                <td>
                                                    <fmt:timeZone value="Asia/Kolkata">
                                                        <fmt:formatDate value="${att.submittedAt}" pattern="dd MMM yyyy, hh:mm a"/> IST
                                                    </fmt:timeZone>
                                                </td>
                                                <td><strong><fmt:formatNumber value="${att.percentage}" minFractionDigits="2" maxFractionDigits="2"/>%</strong></td>
                                                <td>
                                                    <span class="${att.passed ? 'badge-pass' : 'badge-fail'}">
                                                        <c:out value="${att.resultStatus}"/>
                                                    </span>
                                                </td>
                                                <td>
                                                    <a class="btn-link" href="${pageContext.request.contextPath}/test-series?view=result&amp;attemptId=${att.attemptId}">View Result</a>
                                                    <br>
                                                    <a class="btn-link" href="${pageContext.request.contextPath}/test-series?view=downloadPdf&amp;attemptId=${att.attemptId}">Download PDF</a>
                                                </td>
                                            </tr>
                                        </c:forEach>
                                    </tbody>
                                </table>
                            </div>
                        </c:otherwise>
                    </c:choose>
                </section>
            </c:when>

            <%-- FRONTEND PREVIEW MODE (when Servlet is not yet connected) --%>
            <c:otherwise>
                <div class="series-grid">
                    <article class="series-card">
                        <div>
                            <div class="card-top">
                                <span class="cert-badge">AZ-900</span>
                                <span class="status-pill pill-ready">Ready (40 Qs)</span>
                            </div>
                            <h3 class="series-title">Microsoft AZ-900 – Azure Fundamentals</h3>
                            <p class="series-desc">Cloud concepts, Azure architecture and services, management, governance, security, and cost fundamentals.</p>
                            <div class="series-meta">
                                <div><span class="meta-val">40</span><span class="meta-lbl">Questions</span></div>
                                <div><span class="meta-val">70%</span><span class="meta-lbl">Passing Score</span></div>
                                <div><span class="meta-val">40+</span><span class="meta-lbl">Bank Size</span></div>
                            </div>
                        </div>
                        <a class="btn-start" href="${pageContext.request.contextPath}/test-series?view=exam&amp;series=AZ-900&amp;q=1">Start Test &rarr;</a>
                    </article>

                    <article class="series-card">
                        <div>
                            <div class="card-top">
                                <span class="cert-badge">AI-901</span>
                                <span class="status-pill pill-ready">Ready (40 Qs)</span>
                            </div>
                            <h3 class="series-title">Microsoft AI-901 – Azure AI Fundamentals</h3>
                            <p class="series-desc">AI workloads, machine learning fundamentals, computer vision, natural language processing, and generative AI.</p>
                            <div class="series-meta">
                                <div><span class="meta-val">40</span><span class="meta-lbl">Questions</span></div>
                                <div><span class="meta-val">70%</span><span class="meta-lbl">Passing Score</span></div>
                                <div><span class="meta-val">40+</span><span class="meta-lbl">Bank Size</span></div>
                            </div>
                        </div>
                        <a class="btn-start" href="${pageContext.request.contextPath}/test-series?view=exam&amp;series=AI-901&amp;q=1">Start Test &rarr;</a>
                    </article>

                    <article class="series-card">
                        <div>
                            <div class="card-top">
                                <span class="cert-badge">PL-900</span>
                                <span class="status-pill pill-ready">Ready (40 Qs)</span>
                            </div>
                            <h3 class="series-title">Microsoft PL-900 – Power Platform Fundamentals</h3>
                            <p class="series-desc">Microsoft Dataverse, Power BI, Power Apps, Power Automate, and Power Pages core business value.</p>
                            <div class="series-meta">
                                <div><span class="meta-val">40</span><span class="meta-lbl">Questions</span></div>
                                <div><span class="meta-val">70%</span><span class="meta-lbl">Passing Score</span></div>
                                <div><span class="meta-val">40+</span><span class="meta-lbl">Bank Size</span></div>
                            </div>
                        </div>
                        <a class="btn-start" href="${pageContext.request.contextPath}/test-series?view=exam&amp;series=PL-900&amp;q=1">Start Test &rarr;</a>
                    </article>

                    <article class="series-card">
                        <div>
                            <div class="card-top">
                                <span class="cert-badge">DP-900</span>
                                <span class="status-pill pill-ready">Ready (40 Qs)</span>
                            </div>
                            <h3 class="series-title">Microsoft DP-900 – Azure Data Fundamentals</h3>
                            <p class="series-desc">Core data concepts, relational and non-relational Azure data services, and modern analytics workloads.</p>
                            <div class="series-meta">
                                <div><span class="meta-val">40</span><span class="meta-lbl">Questions</span></div>
                                <div><span class="meta-val">70%</span><span class="meta-lbl">Passing Score</span></div>
                                <div><span class="meta-val">40+</span><span class="meta-lbl">Bank Size</span></div>
                            </div>
                        </div>
                        <a class="btn-start" href="${pageContext.request.contextPath}/test-series?view=exam&amp;series=DP-900&amp;q=1">Start Test &rarr;</a>
                    </article>

                    <article class="series-card">
                        <div>
                            <div class="card-top">
                                <span class="cert-badge">Cisco Cybersecurity</span>
                                <span class="status-pill pill-ready">Ready (40 Qs)</span>
                            </div>
                            <h3 class="series-title">Cisco – Cybersecurity</h3>
                            <p class="series-desc">Cyber threats, network defense, cryptography, access control, endpoint protection, and incident response.</p>
                            <div class="series-meta">
                                <div><span class="meta-val">40</span><span class="meta-lbl">Questions</span></div>
                                <div><span class="meta-val">70%</span><span class="meta-lbl">Passing Score</span></div>
                                <div><span class="meta-val">40+</span><span class="meta-lbl">Bank Size</span></div>
                            </div>
                        </div>
                        <a class="btn-start" href="${pageContext.request.contextPath}/test-series?view=exam&amp;series=Cisco&amp;q=1">Start Test &rarr;</a>
                    </article>
                </div>

                <section class="history-card">
                    <h2 class="section-heading" style="margin-top:0;">My Examination History (Preview)</h2>
                    <div class="table-wrap">
                        <table>
                            <thead>
                                <tr>
                                    <th>Certification</th>
                                    <th>Date</th>
                                    <th>Attempted</th>
                                    <th>Correct</th>
                                    <th>Incorrect</th>
                                    <th>Percentage</th>
                                    <th>Result</th>
                                    <th>Action</th>
                                </tr>
                            </thead>
                            <tbody id="previewHistoryBody">
                                <tr>
                                    <td><strong>AI-901</strong><br><span style="color:#64748b;font-size:0.82rem;">Microsoft AI-901 – Azure AI Fundamentals</span></td>
                                    <td>Preview Sample</td>
                                    <td>40 / 40</td>
                                    <td>32</td>
                                    <td>8</td>
                                    <td><strong>80.00%</strong></td>
                                    <td><span class="badge-pass">PASS</span></td>
                                    <td><a class="btn-link" href="${pageContext.request.contextPath}/test-series?view=result&amp;series=AI-901">View Result</a></td>
                                </tr>
                            </tbody>
                        </table>
                    </div>
                </section>
            </c:otherwise>
        </c:choose>
    </main>
</body>
</html>
