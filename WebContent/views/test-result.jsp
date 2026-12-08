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
    - attempt       : TestAttempt (testSeriesTitle, testSeriesShortName, totalQuestions,
                      questionsAttempted, questionsNotAttempted, correctAnswers,
                      incorrectAnswers, totalMarks, maxMarks, passingPercentage,
                      percentage, resultStatus ["PASS"/"FAIL"], passed [boolean], submittedAt)
    - reviewAnswers : List<TestAttemptQuestion> (loaded for submitted attempts;
                      fields: questionOrder, questionText, answerDisplay,
                      correctAnswerDisplay, answered, correct, and media)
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
        .review-list { display: grid; gap: 14px; }
        .review-item {
            border: 1px solid #e2e8f0;
            border-radius: 10px;
            padding: 18px;
            background: #fcfdff;
        }
        .review-item.correct { border-left: 4px solid #16a34a; }
        .review-item.incorrect { border-left: 4px solid #dc2626; }
        .review-item.skipped { border-left: 4px solid #94a3b8; }
        .review-head {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 10px;
            margin-bottom: 10px;
        }
        .status-tag {
            padding: 3px 10px;
            border-radius: 999px;
            font-size: 0.78rem;
            font-weight: 700;
        }
        .tag-correct { background: #dcfce7; color: #166534; }
        .tag-incorrect { background: #fee2e2; color: #991b1b; }
        .tag-skipped { background: #f1f5f9; color: #475569; }
        .review-q-text { font-weight: 600; color: #1e293b; margin-bottom: 12px; white-space: pre-wrap; }
        .review-answers { display: grid; gap: 6px; font-size: 0.92rem; color: #334155; }
        .exam-question-image { display: block; max-width: 100%; max-height: 360px; object-fit: contain; margin: 0 0 14px; border: 1px solid #dbe2ec; border-radius: 8px; background: #fff; }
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
                            <span class="summary-label">Student Name</span>
                            <span class="summary-value"><c:out value="${attempt.studentName}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Test Series</span>
                            <span class="summary-value"><c:out value="${attempt.testSeriesShortName}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Total Questions</span>
                            <span class="summary-value"><c:out value="${attempt.totalQuestions}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Questions Attempted</span>
                            <span class="summary-value"><c:out value="${attempt.questionsAttempted}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Questions Not Attempted</span>
                            <span class="summary-value"><c:out value="${attempt.questionsUnanswered}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Correct Answers</span>
                            <span class="summary-value" style="color:#15803d;"><c:out value="${attempt.correctAnswers}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Incorrect Answers</span>
                            <span class="summary-value" style="color:#dc2626;"><c:out value="${attempt.incorrectAnswers}"/></span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Total Marks</span>
                            <span class="summary-value"><c:out value="${attempt.totalMarks}"/> / <c:out value="${attempt.maxMarks}"/></span>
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
                        <a class="btn btn-primary" href="${pageContext.request.contextPath}/test-series">Back to Test Series</a>
                        <a class="btn btn-secondary" href="${pageContext.request.contextPath}/home">Back to Home</a>
                    </div>
                </section>

                <section class="panel">
                    <h2>Answer Review (<c:out value="${attempt.totalQuestions}"/> Questions)</h2>
                    <div class="review-list">
                        <c:forEach items="${reviewAnswers}" var="ans">
                            <c:set var="itemState" value="${not ans.answered ? 'skipped' : (ans.correct ? 'correct' : 'incorrect')}"/>
                            <article class="review-item ${itemState}">
                                <div class="review-head">
                                    <strong>Question <c:out value="${ans.questionOrder}"/></strong>
                                    <c:choose>
                                        <c:when test="${not ans.answered}"><span class="status-tag tag-skipped">Not Attempted</span></c:when>
                                        <c:when test="${ans.correct}"><span class="status-tag tag-correct">Correct</span></c:when>
                                        <c:otherwise><span class="status-tag tag-incorrect">Incorrect</span></c:otherwise>
                                    </c:choose>
                                </div>
                                <p class="review-q-text"><c:out value="${ans.questionText}"/></p>
                                <c:forEach items="${ans.media}" var="reviewMedia">
                                    <img class="exam-question-image"
                                         src="${pageContext.request.contextPath}/test-media?id=${reviewMedia.mediaAssetId}&amp;attemptId=${attempt.attemptId}"
                                         alt="Image for question ${ans.questionOrder}">
                                </c:forEach>
                                <div class="review-answers">
                                    <div>
                                        <strong>Your Answer:</strong>
                                        <c:choose>
                                            <c:when test="${ans.answered}">
                                                <c:out value="${ans.answerDisplay}"/>
                                            </c:when>
                                            <c:otherwise><span style="color:#64748b;">Not Attempted</span></c:otherwise>
                                        </c:choose>
                                    </div>
                                    <div style="color:#166534;">
                                        <strong>Correct Answer:</strong>
                                        <c:out value="${ans.correctAnswerDisplay}"/>
                                    </div>
                                </div>
                            </article>
                        </c:forEach>
                    </div>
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
                            <span class="summary-label">Total Questions</span>
                            <span class="summary-value" id="resTotal">40</span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Questions Attempted</span>
                            <span class="summary-value" id="resAttempted">40</span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Questions Not Attempted</span>
                            <span class="summary-value" id="resNotAttempted">0</span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Correct Answers</span>
                            <span class="summary-value" id="resCorrect" style="color:#15803d;">32</span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Incorrect Answers</span>
                            <span class="summary-value" id="resIncorrect" style="color:#dc2626;">8</span>
                        </div>
                        <div class="summary-item">
                            <span class="summary-label">Total Marks</span>
                            <span class="summary-value" id="resMarks">32 / 40</span>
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
                            document.getElementById("resTotal").textContent = data.total;
                            document.getElementById("resAttempted").textContent = data.attempted;
                            document.getElementById("resNotAttempted").textContent = data.notAttempted;
                            document.getElementById("resCorrect").textContent = data.correct;
                            document.getElementById("resIncorrect").textContent = data.incorrect;
                            document.getElementById("resMarks").textContent = data.correct + " / " + data.total;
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
