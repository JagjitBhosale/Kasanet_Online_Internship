<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%--
================================================================================
  FRONTEND VIEW: Student Examination Runner (40 Questions, 1 at a time)
  URL Route:     GET /test-series?view=exam&attemptId=<id>&q=<1..40>
================================================================================
  BACKEND INTEGRATION CONTRACT (TestSeriesServlet):
  Required Request Attributes:
    - attempt           : TestAttempt (attemptId, testSeriesTitle, testSeriesShortName,
                          totalQuestions [40], passingPercentage)
    - questions         : List<TestAttemptAnswer> (40 randomized questions;
                          MUST NOT expose correctOption while IN_PROGRESS!)
                          Fields: questionOrder, answered (boolean), markedForReview (boolean)
    - currentQ          : Integer (1..40)
    - currentQuestion   : TestAttemptAnswer (questionOrder, questionText,
                          option1, option2, option3, option4, option5 [nullable],
                          selectedOption [Integer 1..5 or null], markedForReview)
    - attemptedCount    : Integer
    - notAttemptedCount : Integer
    - reviewCount       : Integer
    - csrfToken         : String

  AJAX / FORM ENDPOINTS CALLED BY THIS PAGE:
    - Save / Reset Answer: POST /test-series
      Params: csrfToken, action ("saveAnswer" | "resetAnswer"),
              attemptId, questionOrder, selectedOption ("1".."5" or ""),
              markedForReview ("true" | "false")
      Expected AJAX JSON Response:
        { "success": true, "attemptedCount": 12, "notAttemptedCount": 28, "reviewCount": 3 }
    - Submit Examination: POST /test-series
      Params: csrfToken, action="submit", attemptId, questionOrder, selectedOption
      Expected Redirect: /test-series?view=result&attemptId=<id>
================================================================================
--%>
<%
    if (!com.onlineinternshipin.utility.SessionUtil.requireLogin(request, response)) {
        return;
    }
    boolean backendMode = request.getAttribute("attempt") != null
            && request.getAttribute("currentQuestion") != null;
    pageContext.setAttribute("backendMode", backendMode);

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
    <title>
        <c:choose>
            <c:when test="${backendMode}"><c:out value="${attempt.testSeriesShortName}"/> Examination - Question <c:out value="${currentQ}"/></c:when>
            <c:otherwise><c:out value="${previewSeries}"/> Examination (Preview)</c:otherwise>
        </c:choose>
    </title>
    <style>
        *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
        body {
            background: #f3f5f9;
            color: #1e293b;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
            line-height: 1.55;
        }
        .exam-header {
            background: #ffffff;
            border-bottom: 1px solid #dbe2ec;
            padding: 14px 24px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            flex-wrap: wrap;
            gap: 14px;
            box-shadow: 0 2px 6px rgba(15, 23, 42, 0.04);
        }
        .exam-title-group h1 { font-size: 1.15rem; font-weight: 800; color: #172554; }
        .exam-title-group p { font-size: 0.86rem; color: #475569; margin-top: 2px; }
        .exam-status-pills { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
        .stat-pill {
            padding: 5px 11px;
            border-radius: 999px;
            font-size: 0.82rem;
            font-weight: 700;
            border: 1px solid #cbd5e1;
            background: #f8fafc;
            color: #334155;
        }
        .stat-pill.answered { background: #ecfdf5; border-color: #a7f3d0; color: #047857; }
        .stat-pill.review { background: #fffbeb; border-color: #fde68a; color: #b45309; }
        .save-indicator { font-size: 0.82rem; color: #64748b; min-width: 90px; text-align: right; }
        .exam-shell {
            max-width: 1280px;
            margin: 24px auto 48px;
            padding: 0 20px;
            display: grid;
            grid-template-columns: minmax(0, 1fr) 310px;
            gap: 22px;
            align-items: start;
        }
        .question-card {
            background: #f7f8fa;
            border: 1px solid #d7dfe9;
            border-radius: 12px;
            padding: 28px 32px;
            box-shadow: 0 6px 18px rgba(15, 23, 42, 0.05);
        }
        .question-top-row {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 12px;
            padding-bottom: 14px;
            margin-bottom: 18px;
            border-bottom: 1px solid #dfe5ee;
        }
        .question-counter { font-size: 0.96rem; font-weight: 700; color: #1e3a8a; }
        .question-text {
            font-size: 1.03rem;
            color: #1f2937;
            white-space: pre-wrap;
            margin-bottom: 22px;
            line-height: 1.65;
        }
        .options-list { display: grid; gap: 10px; margin-bottom: 22px; }
        .option-item {
            display: flex;
            align-items: flex-start;
            gap: 12px;
            padding: 12px 15px;
            border: 1px solid #d8e0eb;
            border-radius: 8px;
            background: #ffffff;
            cursor: pointer;
            transition: border-color 0.15s ease, background 0.15s ease;
        }
        .option-item:hover { border-color: #60a5fa; background: #f8fbff; }
        .option-item.selected { border-color: #1d4ed8; background: #eff6ff; }
        .option-item input[type="radio"] {
            margin-top: 4px;
            width: 17px;
            height: 17px;
            accent-color: #1d4ed8;
            cursor: pointer;
            flex-shrink: 0;
        }
        .option-label-key { font-weight: 700; color: #1e293b; min-width: 22px; }
        .option-label-text { color: #334155; font-size: 0.97rem; white-space: pre-wrap; }
        .exam-tools-row {
            display: flex;
            flex-direction: column;
            align-items: flex-start;
            gap: 14px;
            margin-bottom: 24px;
        }
        .btn-reset-answer {
            display: inline-flex;
            align-items: center;
            gap: 8px;
            padding: 8px 18px;
            border: 0;
            border-radius: 999px;
            background: linear-gradient(180deg, #1d5ca8 0%, #16447d 100%);
            color: #ffffff;
            font: inherit;
            font-size: 0.9rem;
            font-weight: 600;
            cursor: pointer;
            box-shadow: 0 2px 6px rgba(22, 68, 125, 0.28);
        }
        .btn-reset-answer:hover { filter: brightness(1.08); }
        .review-check {
            display: inline-flex;
            align-items: center;
            gap: 8px;
            color: #334155;
            font-size: 0.94rem;
            cursor: pointer;
            user-select: none;
        }
        .review-check input { width: 17px; height: 17px; accent-color: #d97706; cursor: pointer; }
        .nav-actions {
            display: flex;
            align-items: center;
            justify-content: space-between;
            flex-wrap: wrap;
            gap: 12px;
            padding-top: 20px;
            border-top: 1px solid #dfe5ee;
        }
        .nav-left-btns { display: flex; gap: 10px; flex-wrap: wrap; }
        .btn-nav {
            min-height: 42px;
            padding: 9px 18px;
            border-radius: 8px;
            font: inherit;
            font-size: 0.92rem;
            font-weight: 700;
            cursor: pointer;
            text-decoration: none;
            display: inline-flex;
            align-items: center;
            justify-content: center;
        }
        .btn-prev { background: #ffffff; color: #1e3a8a; border: 1px solid #cbd5e1; }
        .btn-prev:hover:not(:disabled) { background: #f1f5f9; }
        .btn-prev:disabled { opacity: 0.5; cursor: not-allowed; }
        .btn-next { background: #1d4ed8; color: #ffffff; border: 0; }
        .btn-next:hover { background: #1e40af; }
        .btn-submit-exam { background: #15803d; color: #ffffff; border: 0; }
        .btn-submit-exam:hover { background: #166534; }
        .palette-card {
            background: #ffffff;
            border: 1px solid #d7dfe9;
            border-radius: 12px;
            padding: 20px;
            box-shadow: 0 6px 18px rgba(15, 23, 42, 0.05);
            position: sticky;
            top: 96px;
        }
        .palette-card h2 { font-size: 1rem; font-weight: 700; color: #172554; margin-bottom: 12px; }
        .legend {
            display: grid;
            grid-template-columns: repeat(2, minmax(0, 1fr));
            gap: 8px;
            margin-bottom: 16px;
            font-size: 0.78rem;
            color: #475569;
        }
        .legend-item { display: flex; align-items: center; gap: 6px; }
        .legend-dot { width: 13px; height: 13px; border-radius: 3px; border: 1px solid #cbd5e1; flex-shrink: 0; }
        .dot-current { background: #1d4ed8; border-color: #1d4ed8; }
        .dot-answered { background: #16a34a; border-color: #16a34a; }
        .dot-review { background: #f59e0b; border-color: #d97706; }
        .dot-unanswered { background: #f1f5f9; border-color: #cbd5e1; }
        .palette-grid {
            display: grid;
            grid-template-columns: repeat(5, minmax(0, 1fr));
            gap: 8px;
            margin-bottom: 18px;
        }
        .q-tile {
            height: 36px;
            border-radius: 6px;
            border: 1px solid #cbd5e1;
            background: #f8fafc;
            color: #334155;
            font-size: 0.85rem;
            font-weight: 700;
            text-decoration: none;
            display: flex;
            align-items: center;
            justify-content: center;
            cursor: pointer;
            transition: transform 0.12s ease;
        }
        .q-tile:hover { transform: translateY(-1px); border-color: #64748b; }
        .q-tile.answered { background: #16a34a; border-color: #15803d; color: #ffffff; }
        .q-tile.review { background: #f59e0b; border-color: #d97706; color: #ffffff; }
        .q-tile.current { box-shadow: 0 0 0 3px #93c5fd; border-color: #1d4ed8; }
        .preview-banner {
            max-width: 1280px;
            margin: 16px auto 0;
            padding: 0 20px;
        }
        .preview-banner-inner {
            padding: 10px 14px;
            border-radius: 8px;
            background: #eff6ff;
            border: 1px solid #bfdbfe;
            color: #1e40af;
            font-size: 0.88rem;
        }
        @media (max-width: 960px) {
            .exam-shell { grid-template-columns: 1fr; }
            .palette-card { position: static; }
        }
        @media (max-width: 560px) {
            .question-card { padding: 20px 16px; }
        }
    </style>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/student-portal.css">
</head>
<body>
    <jsp:include page="/views/student-navigation.jsp">
        <jsp:param name="active" value="test-series"/>
    </jsp:include>

    <c:choose>
        <%-- LIVE BACKEND MODE --%>
        <c:when test="${backendMode}">
            <div class="exam-header">
                <div class="exam-title-group">
                    <h1><c:out value="${attempt.testSeriesTitle}"/></h1>
                    <p>Randomized Examination &middot; Passing Score: <c:out value="${attempt.passingPercentage}"/>%</p>
                </div>
                <div class="exam-status-pills">
                    <span class="stat-pill answered" id="attemptedPill">Attempted: <c:out value="${attemptedCount}"/> / <c:out value="${attempt.totalQuestions}"/></span>
                    <span class="stat-pill" id="unansweredPill">Unanswered: <c:out value="${notAttemptedCount}"/></span>
                    <span class="stat-pill review" id="reviewPill">Review Later: <c:out value="${reviewCount}"/></span>
                    <span class="save-indicator" id="saveStatus">Saved</span>
                </div>
            </div>

            <main class="exam-shell">
                <section class="question-card">
                    <div class="question-top-row">
                        <span class="question-counter">
                            Question <c:out value="${currentQ}"/> of <c:out value="${attempt.totalQuestions}"/>
                        </span>
                        <span style="font-size:0.84rem;color:#64748b;">Select one answer option</span>
                    </div>

                    <div class="question-text"><c:out value="${currentQuestion.questionText}"/></div>

                    <form id="answerForm" method="post" action="${pageContext.request.contextPath}/test-series">
                        <input type="hidden" name="csrfToken" id="csrfTokenInput" value="<c:out value='${csrfToken}'/>">
                        <input type="hidden" name="attemptId" id="attemptIdInput" value="${attempt.attemptId}">
                        <input type="hidden" name="questionOrder" id="questionOrderInput" value="${currentQ}">
                        <input type="hidden" name="action" id="formActionInput" value="saveAnswer">
                        <input type="hidden" name="navQ" id="navQInput" value="${currentQ}">

                        <div class="options-list" id="optionsList">
                            <label class="option-item ${currentQuestion.selectedOption == 1 ? 'selected' : ''}">
                                <input type="radio" name="selectedOption" value="1" ${currentQuestion.selectedOption == 1 ? 'checked' : ''}>
                                <span class="option-label-key">A.</span>
                                <span class="option-label-text"><c:out value="${currentQuestion.option1}"/></span>
                            </label>
                            <label class="option-item ${currentQuestion.selectedOption == 2 ? 'selected' : ''}">
                                <input type="radio" name="selectedOption" value="2" ${currentQuestion.selectedOption == 2 ? 'checked' : ''}>
                                <span class="option-label-key">B.</span>
                                <span class="option-label-text"><c:out value="${currentQuestion.option2}"/></span>
                            </label>
                            <label class="option-item ${currentQuestion.selectedOption == 3 ? 'selected' : ''}">
                                <input type="radio" name="selectedOption" value="3" ${currentQuestion.selectedOption == 3 ? 'checked' : ''}>
                                <span class="option-label-key">C.</span>
                                <span class="option-label-text"><c:out value="${currentQuestion.option3}"/></span>
                            </label>
                            <label class="option-item ${currentQuestion.selectedOption == 4 ? 'selected' : ''}">
                                <input type="radio" name="selectedOption" value="4" ${currentQuestion.selectedOption == 4 ? 'checked' : ''}>
                                <span class="option-label-key">D.</span>
                                <span class="option-label-text"><c:out value="${currentQuestion.option4}"/></span>
                            </label>
                            <c:if test="${not empty currentQuestion.option5}">
                                <label class="option-item ${currentQuestion.selectedOption == 5 ? 'selected' : ''}">
                                    <input type="radio" name="selectedOption" value="5" ${currentQuestion.selectedOption == 5 ? 'checked' : ''}>
                                    <span class="option-label-key">E.</span>
                                    <span class="option-label-text"><c:out value="${currentQuestion.option5}"/></span>
                                </label>
                            </c:if>
                        </div>

                        <div class="exam-tools-row">
                            <button type="button" class="btn-reset-answer" id="resetAnswerBtn">
                                <span aria-hidden="true">&#8635;</span> Reset Answer
                            </button>
                            <label class="review-check">
                                <input type="checkbox" name="markedForReview" id="reviewCheckbox" value="true"
                                       ${currentQuestion.markedForReview ? 'checked' : ''}>
                                <span>Review later</span>
                            </label>
                        </div>

                        <div class="nav-actions">
                            <div class="nav-left-btns">
                                <button type="button" class="btn-nav btn-prev" id="prevBtn" ${currentQ <= 1 ? 'disabled' : ''}>
                                    &larr; Previous Question
                                </button>
                                <c:if test="${currentQ < attempt.totalQuestions}">
                                    <button type="button" class="btn-nav btn-next" id="nextBtn">
                                        Next Question &rarr;
                                    </button>
                                </c:if>
                            </div>
                            <button type="button" class="btn-nav btn-submit-exam" id="submitExamBtn">
                                Submit Exam
                            </button>
                        </div>
                    </form>
                </section>

                <aside class="palette-card" aria-label="Question navigation and status">
                    <h2>Question Navigation</h2>
                    <div class="legend">
                        <span class="legend-item"><span class="legend-dot dot-current"></span> Current</span>
                        <span class="legend-item"><span class="legend-dot dot-answered"></span> Answered</span>
                        <span class="legend-item"><span class="legend-dot dot-review"></span> Review later</span>
                        <span class="legend-item"><span class="legend-dot dot-unanswered"></span> Unanswered</span>
                    </div>
                    <div class="palette-grid" id="paletteGrid">
                        <c:forEach items="${questions}" var="item">
                            <c:set var="tileClass" value="q-tile"/>
                            <c:if test="${item.answered}"><c:set var="tileClass" value="${tileClass} answered"/></c:if>
                            <c:if test="${item.markedForReview}"><c:set var="tileClass" value="${tileClass} review"/></c:if>
                            <c:if test="${item.questionOrder == currentQ}"><c:set var="tileClass" value="${tileClass} current"/></c:if>
                            <a href="${pageContext.request.contextPath}/test-series?view=exam&amp;attemptId=${attempt.attemptId}&amp;q=${item.questionOrder}"
                               class="${tileClass}"
                               data-q="${item.questionOrder}">
                                <c:out value="${item.questionOrder}"/>
                            </a>
                        </c:forEach>
                    </div>
                    <button type="button" class="btn-nav btn-submit-exam" style="width:100%;" onclick="confirmAndSubmitExam()">
                        Submit Exam
                    </button>
                </aside>
            </main>

            <script>
                (function () {
                    var baseUrl = "${pageContext.request.contextPath}/test-series";
                    var attemptId = "${attempt.attemptId}";
                    var currentQ = ${currentQ};
                    var totalQuestions = ${attempt.totalQuestions};
                    var csrfToken = document.getElementById("csrfTokenInput").value;
                    var saveStatus = document.getElementById("saveStatus");
                    var reviewCheckbox = document.getElementById("reviewCheckbox");
                    var optionRadios = document.querySelectorAll('input[name="selectedOption"]');
                    var currentTile = document.querySelector('.q-tile[data-q="' + currentQ + '"]');

                    function getSelectedOption() {
                        for (var i = 0; i < optionRadios.length; i++) {
                            if (optionRadios[i].checked) return optionRadios[i].value;
                        }
                        return "";
                    }

                    function syncOptionHighlight() {
                        document.querySelectorAll(".option-item").forEach(function (lbl) {
                            var radio = lbl.querySelector('input[type="radio"]');
                            lbl.classList.toggle("selected", radio && radio.checked);
                        });
                    }

                    function syncCurrentTile(selectedVal, reviewChecked) {
                        if (!currentTile) return;
                        currentTile.classList.toggle("answered", Boolean(selectedVal));
                        currentTile.classList.toggle("review", Boolean(reviewChecked));
                    }

                    function persistAnswer(actionName, callback) {
                        var selectedVal = actionName === "resetAnswer" ? "" : getSelectedOption();
                        var reviewChecked = reviewCheckbox ? reviewCheckbox.checked : false;
                        saveStatus.textContent = "Saving...";

                        var params = new URLSearchParams();
                        params.append("csrfToken", csrfToken);
                        params.append("action", actionName);
                        params.append("attemptId", attemptId);
                        params.append("questionOrder", currentQ);
                        params.append("selectedOption", selectedVal);
                        params.append("markedForReview", String(reviewChecked));

                        fetch(baseUrl, {
                            method: "POST",
                            headers: {
                                "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
                                "X-Requested-With": "XMLHttpRequest",
                                "Accept": "application/json"
                            },
                            body: params.toString()
                        })
                        .then(function (res) { return res.json(); })
                        .then(function (data) {
                            if (data && data.success) {
                                saveStatus.textContent = "Saved";
                                document.getElementById("attemptedPill").textContent =
                                    "Attempted: " + data.attemptedCount + " / " + totalQuestions;
                                document.getElementById("unansweredPill").textContent =
                                    "Unanswered: " + data.notAttemptedCount;
                                document.getElementById("reviewPill").textContent =
                                    "Review Later: " + data.reviewCount;
                                syncCurrentTile(selectedVal, reviewChecked);
                            } else {
                                saveStatus.textContent = "Error saving";
                            }
                            if (typeof callback === "function") callback();
                        })
                        .catch(function () {
                            saveStatus.textContent = "Offline";
                            if (typeof callback === "function") callback();
                        });
                    }

                    optionRadios.forEach(function (radio) {
                        radio.addEventListener("change", function () {
                            syncOptionHighlight();
                            persistAnswer("saveAnswer");
                        });
                    });
                    if (reviewCheckbox) {
                        reviewCheckbox.addEventListener("change", function () {
                            persistAnswer("saveAnswer");
                        });
                    }
                    var resetBtn = document.getElementById("resetAnswerBtn");
                    if (resetBtn) {
                        resetBtn.addEventListener("click", function () {
                            optionRadios.forEach(function (radio) { radio.checked = false; });
                            syncOptionHighlight();
                            persistAnswer("resetAnswer");
                        });
                    }

                    function navigateToQuestion(targetQ) {
                        persistAnswer("saveAnswer", function () {
                            window.location.href = baseUrl + "?view=exam&attemptId=" + encodeURIComponent(attemptId) + "&q=" + targetQ;
                        });
                    }
                    var prevBtn = document.getElementById("prevBtn");
                    if (prevBtn && !prevBtn.disabled) {
                        prevBtn.addEventListener("click", function () {
                            if (currentQ > 1) navigateToQuestion(currentQ - 1);
                        });
                    }
                    var nextBtn = document.getElementById("nextBtn");
                    if (nextBtn) {
                        nextBtn.addEventListener("click", function () {
                            if (currentQ < totalQuestions) navigateToQuestion(currentQ + 1);
                        });
                    }
                    window.confirmAndSubmitExam = function () {
                        if (window.confirm("Are you sure you want to submit your examination?")) {
                            var form = document.getElementById("answerForm");
                            document.getElementById("formActionInput").value = "submit";
                            form.submit();
                        }
                    };
                    var submitBtn = document.getElementById("submitExamBtn");
                    if (submitBtn) {
                        submitBtn.addEventListener("click", window.confirmAndSubmitExam);
                    }
                })();
            </script>
        </c:when>

        <%-- FRONTEND INTERACTIVE PREVIEW MODE (when TestSeriesServlet is not yet connected) --%>
        <c:otherwise>
            <div class="exam-header">
                <div class="exam-title-group">
                    <h1><c:out value="${previewSeries}"/> Certification Examination</h1>
                    <p>Frontend Preview (40 Questions &middot; Passing Score: 70%)</p>
                </div>
                <div class="exam-status-pills">
                    <span class="stat-pill answered" id="attemptedPill">Attempted: 0 / 40</span>
                    <span class="stat-pill" id="unansweredPill">Unanswered: 40</span>
                    <span class="stat-pill review" id="reviewPill">Review Later: 0</span>
                    <span class="save-indicator">Preview Mode</span>
                </div>
            </div>

            <div class="preview-banner">
                <div class="preview-banner-inner">
                    <strong>Frontend Preview Mode:</strong> Interactive 40-question UI preview. Answers stay saved in browser session storage as you navigate. Connect <code>TestSeriesServlet</code> for database-backed randomized questions and server-side evaluation.
                </div>
            </div>

            <main class="exam-shell">
                <section class="question-card">
                    <div class="question-top-row">
                        <span class="question-counter" id="previewCounter">Question 1 of 40</span>
                        <span style="font-size:0.84rem;color:#64748b;">Select one answer option</span>
                    </div>

                    <div class="question-text" id="previewQuestionText"></div>
                    <div class="options-list" id="previewOptionsList"></div>

                    <div class="exam-tools-row">
                        <button type="button" class="btn-reset-answer" id="previewResetBtn">
                            <span aria-hidden="true">&#8635;</span> Reset Answer
                        </button>
                        <label class="review-check">
                            <input type="checkbox" id="previewReviewCheck">
                            <span>Review later</span>
                        </label>
                    </div>

                    <div class="nav-actions">
                        <div class="nav-left-btns">
                            <button type="button" class="btn-nav btn-prev" id="previewPrevBtn">&larr; Previous Question</button>
                            <button type="button" class="btn-nav btn-next" id="previewNextBtn">Next Question &rarr;</button>
                        </div>
                        <button type="button" class="btn-nav btn-submit-exam" id="previewSubmitBtn">Submit Exam</button>
                    </div>
                </section>

                <aside class="palette-card" aria-label="Question navigation and status">
                    <h2>Question Navigation</h2>
                    <div class="legend">
                        <span class="legend-item"><span class="legend-dot dot-current"></span> Current</span>
                        <span class="legend-item"><span class="legend-dot dot-answered"></span> Answered</span>
                        <span class="legend-item"><span class="legend-dot dot-review"></span> Review later</span>
                        <span class="legend-item"><span class="legend-dot dot-unanswered"></span> Unanswered</span>
                    </div>
                    <div class="palette-grid" id="previewPaletteGrid"></div>
                    <button type="button" class="btn-nav btn-submit-exam" style="width:100%;" onclick="submitPreviewExam()">
                        Submit Exam
                    </button>
                </aside>
            </main>

            <script>
                (function () {
                    var seriesCode = "<c:out value='${previewSeries}'/>";
                    var total = 40;
                    var storageKey = "preview_exam_" + seriesCode;
                    var state = { current: 1, answers: {}, reviews: {} };
                    try {
                        var saved = sessionStorage.getItem(storageKey);
                        if (saved) state = JSON.parse(saved);
                    } catch (e) {}

                    function buildQuestion(idx) {
                        if (idx === 1) {
                            return {
                                text: "You have a website that includes customer reviews.\n\nYou need to store the reviews in English and present the reviews to users in their respective language based on each user's geographical location.\n\nWhich type of natural language processing workload should you use?",
                                options: [
                                    "speech recognition",
                                    "language modeling",
                                    "translation",
                                    "key phrase extraction",
                                    "optical character recognition"
                                ]
                            };
                        }
                        return {
                            text: "[" + seriesCode + " Sample Question " + idx + " of " + total + "]\n\nWhich core capability best satisfies the scenario requirements described for this certification module?",
                            options: [
                                "Option 1 — Managed platform service configuration",
                                "Option 2 — Automated cloud security & identity control",
                                "Option 3 — Scalable data processing pipeline",
                                "Option 4 — Role-based governance policy",
                                "Option 5 — Monitoring and diagnostic telemetry"
                            ]
                        };
                    }

                    function saveState() {
                        try { sessionStorage.setItem(storageKey, JSON.stringify(state)); } catch (e) {}
                    }

                    function render() {
                        var qIdx = state.current;
                        var qData = buildQuestion(qIdx);
                        document.getElementById("previewCounter").textContent = "Question " + qIdx + " of " + total;
                        document.getElementById("previewQuestionText").textContent = qData.text;

                        var optsEl = document.getElementById("previewOptionsList");
                        optsEl.innerHTML = "";
                        var letters = ["A", "B", "C", "D", "E"];
                        var chosen = state.answers[qIdx] || null;

                        qData.options.forEach(function (optText, i) {
                            var optNum = i + 1;
                            var lbl = document.createElement("label");
                            lbl.className = "option-item" + (chosen === optNum ? " selected" : "");
                            var input = document.createElement("input");
                            input.type = "radio";
                            input.name = "previewOption";
                            input.value = optNum;
                            input.checked = (chosen === optNum);
                            input.addEventListener("change", function () {
                                state.answers[qIdx] = optNum;
                                saveState();
                                render();
                            });

                            var keySpan = document.createElement("span");
                            keySpan.className = "option-label-key";
                            keySpan.textContent = letters[i] + ".";

                            var textSpan = document.createElement("span");
                            textSpan.className = "option-label-text";
                            textSpan.textContent = optText;

                            lbl.appendChild(input);
                            lbl.appendChild(keySpan);
                            lbl.appendChild(textSpan);
                            optsEl.appendChild(lbl);
                        });

                        var revCheck = document.getElementById("previewReviewCheck");
                        revCheck.checked = Boolean(state.reviews[qIdx]);

                        document.getElementById("previewPrevBtn").disabled = (qIdx <= 1);
                        document.getElementById("previewNextBtn").style.display = (qIdx >= total) ? "none" : "inline-flex";

                        var attempted = Object.keys(state.answers).length;
                        var revCount = Object.keys(state.reviews).filter(function (k) { return state.reviews[k]; }).length;
                        document.getElementById("attemptedPill").textContent = "Attempted: " + attempted + " / " + total;
                        document.getElementById("unansweredPill").textContent = "Unanswered: " + (total - attempted);
                        document.getElementById("reviewPill").textContent = "Review Later: " + revCount;

                        var grid = document.getElementById("previewPaletteGrid");
                        grid.innerHTML = "";
                        for (var n = 1; n <= total; n++) {
                            (function (num) {
                                var btn = document.createElement("button");
                                btn.type = "button";
                                btn.className = "q-tile";
                                if (state.answers[num]) btn.classList.add("answered");
                                if (state.reviews[num]) btn.classList.add("review");
                                if (num === qIdx) btn.classList.add("current");
                                btn.textContent = num;
                                btn.addEventListener("click", function () {
                                    state.current = num;
                                    saveState();
                                    render();
                                });
                                grid.appendChild(btn);
                            })(n);
                        }
                    }

                    document.getElementById("previewReviewCheck").addEventListener("change", function (e) {
                        state.reviews[state.current] = e.target.checked;
                        saveState();
                        render();
                    });
                    document.getElementById("previewResetBtn").addEventListener("click", function () {
                        delete state.answers[state.current];
                        saveState();
                        render();
                    });
                    document.getElementById("previewPrevBtn").addEventListener("click", function () {
                        if (state.current > 1) { state.current--; saveState(); render(); }
                    });
                    document.getElementById("previewNextBtn").addEventListener("click", function () {
                        if (state.current < total) { state.current++; saveState(); render(); }
                    });

                    window.submitPreviewExam = function () {
                        if (window.confirm("Are you sure you want to submit your examination?")) {
                            var attempted = Object.keys(state.answers).length;
                            var correct = 0;
                            for (var n = 1; n <= total; n++) {
                                if (state.answers[n] && state.answers[n] === 3) correct++;
                            }
                            var payload = {
                                series: seriesCode,
                                total: total,
                                attempted: attempted,
                                notAttempted: total - attempted,
                                correct: correct,
                                incorrect: attempted - correct
                            };
                            try {
                                sessionStorage.setItem("preview_result_latest", JSON.stringify(payload));
                                sessionStorage.removeItem(storageKey);
                            } catch (e) {}
                            window.location.href = "${pageContext.request.contextPath}/test-series?view=result&series="
                                + encodeURIComponent(seriesCode);
                        }
                    };
                    document.getElementById("previewSubmitBtn").addEventListener("click", window.submitPreviewExam);

                    render();
                })();
            </script>
        </c:otherwise>
    </c:choose>
</body>
</html>
