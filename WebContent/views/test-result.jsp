<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<%--
================================================================================
  FRONTEND VIEW: Student Examination Result Screen
  URL Route:     GET /test-series?view=result&attemptId=<id>
================================================================================
  BACKEND INTEGRATION CONTRACT (TestSeriesServlet):
  Required Request Attributes:
    - student       : User (fullName)
    - attempt       : TestAttempt (studentName, studentBranch, collegeName,
                      testSeriesTitle, attemptNumber, seriesAttemptCount,
                      percentage, resultStatus ["PASS"/"FAIL"], submittedAt)
    - reviewQuestions: List<TestAttemptQuestion> (submitted response and answer review)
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
    boolean backendMode = request.getAttribute("attempt") != null;
    pageContext.setAttribute("backendMode", backendMode);
    if (!backendMode) {
        response.sendRedirect(request.getContextPath() + "/test-series");
        return;
    }
    String previewSeries = request.getParameter("series");
    if (previewSeries == null || previewSeries.trim().isEmpty()) {
        previewSeries = "AI-901";
    }
    pageContext.setAttribute("previewSeries", previewSeries.trim());
%>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Examination Result - My Internship Technologies Portal</title>
    <style>
        *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
        body {
            background: #f4f7fc;
            color: #1e293b;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
            line-height: 1.55;
        }
        .container { max-width: 1120px; margin: 28px auto 56px; padding: 0 20px; }
        .result-banner {
            border-radius: 14px;
            padding: 26px 30px;
            color: #ffffff;
            margin-bottom: 24px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            flex-wrap: wrap;
            gap: 18px;
            box-shadow: 0 8px 24px rgba(15, 23, 42, 0.14);
        }
        .banner-pass { background: linear-gradient(135deg, #065f46 0%, #16a34a 100%); }
        .banner-fail { background: linear-gradient(135deg, #991b1b 0%, #dc2626 100%); }
        .result-banner h1 { font-size: 1.55rem; font-weight: 800; margin-bottom: 4px; }
        .result-banner p { font-size: 0.95rem; opacity: 0.94; }
        .result-badge-box {
            background: rgba(255, 255, 255, 0.18);
            border: 1px solid rgba(255, 255, 255, 0.35);
            border-radius: 10px;
            padding: 12px 22px;
            text-align: center;
        }
        .result-badge-status { font-size: 1.65rem; font-weight: 800; letter-spacing: 0.04em; }
        .result-badge-sub { font-size: 0.82rem; opacity: 0.92; }
        .panel {
            background: #ffffff;
            border: 1px solid #dce5f2;
            border-radius: 14px;
            padding: 24px;
            margin-bottom: 24px;
            box-shadow: 0 4px 14px rgba(15, 23, 42, 0.05);
        }
        .panel h2 { font-size: 1.18rem; font-weight: 700; color: #172554; margin-bottom: 16px; }
        .summary-grid {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
            gap: 12px;
        }
        .summary-item {
            padding: 14px 16px;
            border: 1px solid #e2e8f0;
            border-left: 4px solid #3b82f6;
            border-radius: 10px;
            background: #f8fafc;
        }
        .summary-label {
            display: block;
            font-size: 0.76rem;
            font-weight: 700;
            color: #64748b;
            text-transform: uppercase;
            letter-spacing: 0.04em;
            margin-bottom: 4px;
        }
        .summary-value { font-size: 1.05rem; font-weight: 700; color: #0f172a; }
        .action-row { display: flex; gap: 12px; flex-wrap: wrap; margin-top: 20px; }
        .btn {
            display: inline-flex;
            align-items: center;
            justify-content: center;
            min-height: 42px;
            padding: 9px 18px;
            border-radius: 8px;
            font-weight: 700;
            font-size: 0.92rem;
            text-decoration: none;
        }
        .btn-primary { background: #1d4ed8; color: #ffffff; }
        .btn-primary:hover { background: #1e40af; }
        .btn-secondary { background: #ffffff; color: #1e3a8a; border: 1px solid #cbd5e1; }
        .btn-secondary:hover { background: #f1f5f9; }
        .review-intro { color: #64748b; margin: -6px 0 16px; }
        .review-list { display: grid; gap: 14px; }
        .review-card {
            padding: 18px;
            border: 1px solid #dbe3ef;
            border-left: 4px solid #94a3b8;
            border-radius: 10px;
            background: #ffffff;
        }
        .review-card.correct { border-left-color: #16a34a; }
        .review-card.partial { border-left-color: #d97706; }
        .review-card.incorrect { border-left-color: #dc2626; }
        .review-heading {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 12px;
        }
        .review-heading h3 { color: #172554; font-size: 1rem; }
        .review-status {
            flex: 0 0 auto;
            padding: 4px 10px;
            border-radius: 999px;
            font-size: 0.78rem;
            font-weight: 750;
        }
        .status-correct { color: #166534; background: #dcfce7; }
        .status-partial { color: #92400e; background: #fef3c7; }
        .status-incorrect { color: #991b1b; background: #fee2e2; }
        .status-unanswered { color: #475569; background: #e2e8f0; }
        .review-question {
            margin: 14px 0;
            color: #1e293b;
            font-weight: 600;
            white-space: pre-wrap;
            overflow-wrap: anywhere;
        }
        .review-images { display: flex; flex-wrap: wrap; gap: 10px; margin: 12px 0; }
        .review-images img {
            max-width: min(100%, 420px);
            max-height: 320px;
            border: 1px solid #dbe3ef;
            border-radius: 8px;
            object-fit: contain;
        }
        .answer-grid {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
            gap: 12px;
        }
        .answer-box {
            min-width: 0;
            padding: 12px 14px;
            border: 1px solid #e2e8f0;
            border-radius: 8px;
            background: #f8fafc;
        }
        .answer-label {
            display: block;
            margin-bottom: 5px;
            color: #64748b;
            font-size: 0.76rem;
            font-weight: 750;
            letter-spacing: 0.03em;
            text-transform: uppercase;
        }
        .answer-rows { margin: 0; padding: 0; list-style: none; }
        .answer-row {
            padding: 8px 0;
            border-bottom: 1px solid #e2e8f0;
            color: #0f172a;
            white-space: pre-wrap;
            overflow-wrap: anywhere;
        }
        .answer-row:first-child { padding-top: 2px; }
        .answer-row:last-child { padding-bottom: 2px; border-bottom: 0; }
        @media (max-width: 560px) {
            .review-card { padding: 14px; }
            .review-heading { align-items: flex-start; }
        }
        .alert-preview {
            padding: 12px 15px; border-radius: 8px; margin-bottom: 18px;
            color: #1e40af; background: #eff6ff; border: 1px solid #bfdbfe; font-size: 0.9rem;
        }
    </style>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/student-portal.css">
</head>
<body>
    <jsp:include page="/views/student-navigation.jsp">
        <jsp:param name="active" value="test-series"/>
    </jsp:include>

    <main class="container">
        <c:choose>
            <%-- LIVE BACKEND MODE --%>
            <c:when test="${backendMode}">
                <section class="result-banner ${attempt.passed ? 'banner-pass' : 'banner-fail'}">
                    <div>
                        <h1>
                            <c:choose>
                                <c:when test="${attempt.status == 'TIMED_OUT'}">Time expired; examination submitted.</c:when>
                                <c:otherwise>Examination completed successfully.</c:otherwise>
                            </c:choose>
                        </h1>
                        <p>
                            <c:out value="${attempt.testSeriesTitle}"/>
                            &middot; Completed on
                            <fmt:timeZone value="Asia/Kolkata">
                                <fmt:formatDate value="${attempt.submittedAt}" pattern="dd MMM yyyy, hh:mm a"/> IST
                            </fmt:timeZone>
                        </p>
                    </div>
                    <div class="result-badge-box">
                        <div class="result-badge-status"><c:out value="${attempt.resultStatus}"/></div>
                        <div class="result-badge-sub">
                            <fmt:formatNumber value="${attempt.percentage}" minFractionDigits="2" maxFractionDigits="2"/>%
                            (Pass: <fmt:formatNumber value="${attempt.passingPercentage}" maxFractionDigits="0"/>%)
                        </div>
                    </div>
                </section>

                <section class="panel">
                    <h2>Examination Result Summary</h2>
                    <div class="summary-grid">
                        <div class="summary-item">
                            <span class="summary-label">Test ID</span>
                            <span class="summary-value"><c:out value="${attempt.attemptId}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Test Series ID</span>
                            <span class="summary-value"><c:out value="${attempt.testSeriesId}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Student Name</span>
                            <span class="summary-value"><c:out value="${attempt.studentName}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Branch</span>
                            <span class="summary-value"><c:out value="${empty attempt.studentBranch ? 'Not provided' : attempt.studentBranch}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">College Name</span>
                            <span class="summary-value"><c:out value="${empty attempt.collegeName ? 'Not provided' : attempt.collegeName}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Test Series</span>
                            <span class="summary-value"><c:out value="${attempt.testSeriesShortName}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Attempt</span>
                            <span class="summary-value"><c:out value="${attempt.attemptNumber}"/> of <c:out value="${attempt.seriesAttemptCount}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Percentage</span>
                            <span class="summary-value"><fmt:formatNumber value="${attempt.percentage}" minFractionDigits="2" maxFractionDigits="2"/>%</span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Final Result</span>
                            <span class="summary-value" style="color:${attempt.passed ? '#15803d' : '#dc2626'};"><c:out value="${attempt.resultStatus}"/></span>
                        </div>
                    </div>

                    <div class="action-row">
                        <a class="btn btn-primary" href="${pageContext.request.contextPath}/test-series?view=downloadPdf&amp;attemptId=${attempt.attemptId}">Download Score Report (PDF)</a>
                        <a class="btn btn-primary" href="${pageContext.request.contextPath}/test-series">Back to Test Series</a>
                        <a class="btn btn-secondary" href="${pageContext.request.contextPath}/home">Back to Home</a>
                    </div>
                </section>

                <section class="panel" aria-labelledby="answerReviewTitle">
                    <h2 id="answerReviewTitle">Question Review</h2>
                    <p class="review-intro">Review your answer and the correct answer for each question.</p>
                    <c:choose>
                        <c:when test="${not empty reviewQuestions}">
                            <div class="review-list">
                                <c:forEach items="${reviewQuestions}" var="reviewQuestion">
                                    <c:choose>
                                        <c:when test="${not reviewQuestion.answered}">
                                            <c:set var="reviewCardClass" value="unanswered"/>
                                            <c:set var="reviewStatusClass" value="status-unanswered"/>
                                            <c:set var="reviewStatusText" value="Not answered"/>
                                        </c:when>
                                        <c:when test="${reviewQuestion.correct}">
                                            <c:set var="reviewCardClass" value="correct"/>
                                            <c:set var="reviewStatusClass" value="status-correct"/>
                                            <c:set var="reviewStatusText" value="Correct"/>
                                        </c:when>
                                        <c:when test="${reviewQuestion.earnedMarks gt 0}">
                                            <c:set var="reviewCardClass" value="partial"/>
                                            <c:set var="reviewStatusClass" value="status-partial"/>
                                            <c:set var="reviewStatusText" value="Partially correct"/>
                                        </c:when>
                                        <c:otherwise>
                                            <c:set var="reviewCardClass" value="incorrect"/>
                                            <c:set var="reviewStatusClass" value="status-incorrect"/>
                                            <c:set var="reviewStatusText" value="Incorrect"/>
                                        </c:otherwise>
                                    </c:choose>
                                    <article class="review-card ${reviewCardClass}">
                                        <div class="review-heading">
                                            <h3>Question <c:out value="${reviewQuestion.questionOrder}"/></h3>
                                            <span class="review-status ${reviewStatusClass}">
                                                <c:out value="${reviewStatusText}"/>
                                            </span>
                                        </div>
                                        <div class="review-question"><c:out value="${reviewQuestion.questionText}"/></div>
                                        <c:if test="${not empty reviewQuestion.media}">
                                            <div class="review-images">
                                                <c:forEach items="${reviewQuestion.media}" var="reviewMedia">
                                                    <img src="${pageContext.request.contextPath}/test-media?id=${reviewMedia.mediaAssetId}&amp;attemptId=${attempt.attemptId}"
                                                         alt="Image for question ${reviewQuestion.questionOrder}">
                                                </c:forEach>
                                            </div>
                                        </c:if>
                                        <div class="answer-grid">
                                            <div class="answer-box">
                                                <span class="answer-label">Your answer</span>
                                                <c:choose>
                                                    <c:when test="${not empty reviewQuestion.answerDisplayItems}">
                                                        <ul class="answer-rows">
                                                            <c:forEach items="${reviewQuestion.answerDisplayItems}" var="answerItem">
                                                                <li class="answer-row"><c:out value="${answerItem}"/></li>
                                                            </c:forEach>
                                                        </ul>
                                                    </c:when>
                                                    <c:otherwise>
                                                        <div class="answer-row"><c:out value="${reviewQuestion.answerDisplay}"/></div>
                                                    </c:otherwise>
                                                </c:choose>
                                            </div>
                                            <div class="answer-box">
                                                <span class="answer-label">Correct answer</span>
                                                <c:choose>
                                                    <c:when test="${not empty reviewQuestion.correctAnswerDisplayItems}">
                                                        <ul class="answer-rows">
                                                            <c:forEach items="${reviewQuestion.correctAnswerDisplayItems}" var="correctAnswerItem">
                                                                <li class="answer-row"><c:out value="${correctAnswerItem}"/></li>
                                                            </c:forEach>
                                                        </ul>
                                                    </c:when>
                                                    <c:otherwise>
                                                        <div class="answer-row"><c:out value="${reviewQuestion.correctAnswerDisplay}"/></div>
                                                    </c:otherwise>
                                                </c:choose>
                                            </div>
                                        </div>
                                    </article>
                                </c:forEach>
                            </div>
                        </c:when>
                        <c:otherwise>
                            <p>No question-level answer details are available for this attempt.</p>
                        </c:otherwise>
                    </c:choose>
                </section>

            </c:when>

            <%-- FRONTEND PREVIEW MODE --%>
            <c:otherwise>
                <div class="alert-preview">
                    <strong>Frontend Preview Mode:</strong> Result summary computed from your preview submission (server-side evaluation runs once <code>TestSeriesServlet</code> is connected).
                </div>

                <section class="result-banner banner-pass" id="previewBanner">
                    <div>
                        <h1>Examination Completed Successfully.</h1>
                        <p id="previewSubtitle"><c:out value="${previewSeries}"/> Mock Certification</p>
                    </div>
                    <div class="result-badge-box">
                        <div class="result-badge-status" id="previewBadgeStatus">PASS</div>
                        <div class="result-badge-sub" id="previewBadgeSub">80.00% (Pass: 70%)</div>
                    </div>
                </section>

                <section class="panel">
                    <h2>Examination Result Summary</h2>
                    <div class="summary-grid">
                        <div class="summary-item">
                            <span class="summary-label">Student Name</span>
                            <span class="summary-value"><c:out value="${not empty sessionScope.userName ? sessionScope.userName : 'Student'}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Test Series</span>
                            <span class="summary-value" id="resSeries"><c:out value="${previewSeries}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Percentage</span>
                            <span class="summary-value" id="resPct">80.00%</span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Final Result</span>
                            <span class="summary-value" id="resStatus">PASS</span>
                        </div>
                    </div>
                    <div class="action-row">
                        <a class="btn btn-primary" href="${pageContext.request.contextPath}/test-series">Back to Test Series</a>
                        <a class="btn btn-secondary" href="${pageContext.request.contextPath}/home">Back to Home</a>
                    </div>
                </section>

                <script>
                    (function () {
                        try {
                            var raw = sessionStorage.getItem("preview_result_latest");
                            if (!raw) return;
                            var data = JSON.parse(raw);
                            var pct = ((data.correct / data.total) * 100);
                            var pass = pct >= 70;
                            var status = pass ? "PASS" : "FAIL";

                            var banner = document.getElementById("previewBanner");
                            banner.className = "result-banner " + (pass ? "banner-pass" : "banner-fail");
                            document.getElementById("previewSubtitle").textContent = data.series + " Mock Certification (Preview)";
                            document.getElementById("previewBadgeStatus").textContent = status;
                            document.getElementById("previewBadgeSub").textContent = pct.toFixed(2) + "% (Pass: 70%)";

                            document.getElementById("resSeries").textContent = data.series;
                            document.getElementById("resPct").textContent = pct.toFixed(2) + "%";
                            var statusEl = document.getElementById("resStatus");
                            statusEl.textContent = status;
                            statusEl.style.color = pass ? "#15803d" : "#dc2626";
                        } catch (e) {}
                    })();
                </script>
            </c:otherwise>
        </c:choose>
    </main>
</body>
</html>
