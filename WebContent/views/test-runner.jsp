<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>
<%-- Controller-backed timed runner. The servlet supplies student-safe snapshots; answer keys stay server-side. --%>
<%
    if (!com.onlineinternshipin.utility.SessionUtil.requireLogin(request, response)) {
        return;
    }
    if (com.onlineinternshipin.utility.SessionUtil.isAdmin(request)) {
        response.sendRedirect(request.getContextPath() + "/admin/tests");
        return;
    }
    boolean backendMode = request.getAttribute("attempt") != null
            && request.getAttribute("currentQuestion") != null;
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
        .stat-pill.timer-pill { background: #fff7ed; border-color: #fdba74; color: #9a3412; font-variant-numeric: tabular-nums; min-width: 82px; text-align: center; }
        .stat-pill.timer-pill.timer-warning { background: #fee2e2; border-color: #fca5a5; color: #991b1b; }
        .save-indicator { font-size: 0.82rem; color: #64748b; min-width: 90px; text-align: right; }
        .question-type-label { color: #475569; font-size: .82rem; font-weight: 700; text-transform: capitalize; }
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
        .typed-answer-row { display: grid; grid-template-columns: minmax(0, 1fr) minmax(180px, 40%); align-items: center; gap: 14px; padding: 12px 15px; border: 1px solid #d8e0eb; border-radius: 8px; background: #fff; }
        .typed-answer-row select { width: 100%; padding: 9px 10px; border: 1px solid #cbd5e1; border-radius: 6px; background: #fff; color: #1e293b; font: inherit; }
        .statement-table-wrap { width: 100%; overflow-x: auto; border: 1px solid #d8e0eb; border-radius: 10px; background: #ffffff; }
        .statement-answer-table { width: 100%; min-width: 480px; border-collapse: collapse; text-align: center; }
        .statement-answer-table th,
        .statement-answer-table td { padding: 13px 16px; border-bottom: 1px solid #e2e8f0; }
        .statement-answer-table th { background: #f1f5f9; color: #1e3a8a; font-size: 0.9rem; font-weight: 700; }
        .statement-answer-table th:first-child,
        .statement-answer-table td:first-child { width: 68%; text-align: left; }
        .statement-answer-table td:first-child { color: #334155; }
        .statement-answer-table tbody tr:last-child td { border-bottom: 0; }
        .statement-answer-table tbody tr:hover { background: #f8fbff; }
        .statement-choice { display: inline-flex; align-items: center; justify-content: center; gap: 8px; min-width: 70px; color: #334155; font-weight: 600; cursor: pointer; }
        .statement-choice input { width: 18px; height: 18px; accent-color: #1d4ed8; cursor: pointer; }
        .exam-question-image { display: block; max-width: 100%; max-height: 420px; object-fit: contain; margin: 0 0 20px; border: 1px solid #dbe2ec; border-radius: 8px; background: #fff; }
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
            .typed-answer-row { grid-template-columns: 1fr; gap: 8px; }
            .statement-answer-table th,
            .statement-answer-table td { padding: 11px 12px; }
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
                    <p>Test ID: <c:out value="${attempt.attemptId}"/> &middot; <c:out value="${attempt.totalQuestions}"/>-question randomized examination (1 minute per question) &middot; Passing Score: <c:out value="${attempt.passingPercentage}"/>%</p>
                </div>
                <div class="exam-status-pills">
                    <span class="stat-pill answered" id="attemptedPill">Attempted: <c:out value="${attemptedCount}"/> / <c:out value="${attempt.totalQuestions}"/></span>
                    <span class="stat-pill" id="unansweredPill">Unanswered: <c:out value="${notAttemptedCount}"/></span>
                    <span class="stat-pill review" id="reviewPill">Review Later: <c:out value="${reviewCount}"/></span>
                    <span class="stat-pill timer-pill" id="examTimer" role="timer" aria-live="off"
                          data-remaining-seconds="${attempt.remainingSeconds}"><fmt:formatNumber value="${(attempt.remainingSeconds - (attempt.remainingSeconds mod 60)) div 60}" minIntegerDigits="2" maxFractionDigits="0" groupingUsed="false"/>:<fmt:formatNumber value="${attempt.remainingSeconds mod 60}" minIntegerDigits="2" maxFractionDigits="0" groupingUsed="false"/></span>
                    <span class="save-indicator" id="saveStatus">Saved</span>
                </div>
            </div>
            <c:if test="${not empty errorMessage}">
                <div class="preview-banner">
                    <div class="preview-banner-inner"><c:out value="${errorMessage}"/></div>
                </div>
            </c:if>

            <main class="exam-shell">
                <section class="question-card">
                    <div class="question-top-row">
                        <span class="question-counter">
                            Question <c:out value="${currentQ}"/> of <c:out value="${attempt.totalQuestions}"/>
                        </span>
                        <span class="question-type-label"><c:out value="${currentQuestion.questionType}"/></span>
                    </div>

                    <div class="question-text"><c:out value="${currentQuestion.questionText}"/></div>
                    <c:forEach items="${currentQuestion.media}" var="questionMedia">
                        <img class="exam-question-image"
                             src="${pageContext.request.contextPath}/test-media?id=${questionMedia.mediaAssetId}&amp;attemptId=${attempt.attemptId}"
                             alt="Image for question ${currentQuestion.questionOrder}">
                    </c:forEach>

                    <form id="answerForm" method="post" action="${pageContext.request.contextPath}/test-series">
                        <input type="hidden" name="csrfToken" id="csrfTokenInput" value="<c:out value='${csrfToken}'/>">
                        <input type="hidden" name="attemptId" id="attemptIdInput" value="${attempt.attemptId}">
                        <input type="hidden" name="questionOrder" id="questionOrderInput" value="${currentQ}">
                        <input type="hidden" name="action" id="formActionInput" value="saveAnswer">
                        <input type="hidden" name="submissionReason" id="submissionReasonInput" value="manual">
                        <input type="hidden" name="responseJson" id="responseJsonInput" value="">
                        <textarea id="questionDataJson" hidden><c:out value="${currentQuestion.questionDataJson}"/></textarea>
                        <textarea id="responseSnapshotJson" hidden><c:out value="${currentQuestion.responseJson}"/></textarea>
                        <input type="hidden" id="questionTypeInput" value="<c:out value='${currentQuestion.questionType}'/>">

                        <div class="options-list" id="optionsList" aria-live="polite"></div>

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
                    var currentTile = document.querySelector('.q-tile[data-q="' + currentQ + '"]');
                    var optionsList = document.getElementById("optionsList");
                    var questionData = JSON.parse(document.getElementById("questionDataJson").value);
                    var responseType = document.getElementById("questionTypeInput").value;
                    if (responseType === "IMAGE_BASED") responseType = questionData.responseType;
                    var savedResponseText = document.getElementById("responseSnapshotJson").value;
                    var savedResponse = savedResponseText ? JSON.parse(savedResponseText) : {};
                    var saveChain = Promise.resolve();
                    var submitting = false;
                    var timerElement = document.getElementById("examTimer");
                    var remainingSeconds = parseInt(timerElement.getAttribute("data-remaining-seconds"), 10);
                    var clientDeadline = Date.now() + Math.max(0, remainingSeconds) * 1000;

                    function addChoice(id, text, checked, multiple, displayLabel) {
                        var label = document.createElement("label");
                        label.className = "option-item" + (checked ? " selected" : "");
                        var input = document.createElement("input");
                        input.type = multiple ? "checkbox" : "radio";
                        input.name = "questionChoice";
                        input.value = id;
                        input.checked = checked;
                        var key = document.createElement("span");
                        key.className = "option-label-key";
                        key.textContent = displayLabel ? displayLabel + "." : "";
                        var content = document.createElement("span");
                        content.className = "option-label-text";
                        content.textContent = text;
                        label.appendChild(input);
                        if (displayLabel) label.appendChild(key);
                        label.appendChild(content);
                        optionsList.appendChild(label);
                    }

                    function renderChoices() {
                        optionsList.innerHTML = "";
                        if (responseType === "SINGLE_MCQ" || responseType === "MULTI_MCQ") {
                            var chosen = savedResponse.selectedOptionIds || [];
                            (questionData.options || []).forEach(function (option, optionIndex) {
                                addChoice(option.id, option.text, chosen.indexOf(option.id) >= 0,
                                    responseType === "MULTI_MCQ",
                                    String.fromCharCode(65 + optionIndex));
                            });
                        } else if (responseType === "YES_NO" || responseType === "TRUE_FALSE") {
                            var statementAnswers = savedResponse.answers || {};
                            var choices = responseType === "YES_NO" ? ["YES", "NO"] : ["TRUE", "FALSE"];
                            var statements = questionData.statements || [];
                            if (!statements.length && responseType === "YES_NO") {
                                addChoice("YES", "YES", savedResponse.answer === "YES", false);
                                addChoice("NO", "NO", savedResponse.answer === "NO", false);
                            }
                            if (statements.length) {
                                var choiceLabels = responseType === "YES_NO"
                                    ? ["Yes", "No"] : ["True", "False"];
                                var tableWrap = document.createElement("div");
                                tableWrap.className = "statement-table-wrap";
                                var table = document.createElement("table");
                                table.className = "statement-answer-table";
                                table.setAttribute("aria-label", responseType === "YES_NO"
                                    ? "Statements with Yes or No answers"
                                    : "Statements with True or False answers");
                                var tableHead = document.createElement("thead");
                                var headerRow = document.createElement("tr");
                                ["Statement"].concat(choiceLabels).forEach(function (heading) {
                                    var header = document.createElement("th");
                                    header.scope = "col";
                                    header.textContent = heading;
                                    headerRow.appendChild(header);
                                });
                                tableHead.appendChild(headerRow);
                                table.appendChild(tableHead);

                                var tableBody = document.createElement("tbody");
                                statements.forEach(function (statement, statementIndex) {
                                    var row = document.createElement("tr");
                                    var statementCell = document.createElement("td");
                                    statementCell.textContent = statement.text
                                        || ("Statement " + (statementIndex + 1));
                                    row.appendChild(statementCell);
                                    choices.forEach(function (answer, answerIndex) {
                                        var answerCell = document.createElement("td");
                                        var label = document.createElement("label");
                                        label.className = "statement-choice";
                                        var input = document.createElement("input");
                                        input.type = "radio";
                                        input.name = "statement_" + statement.id;
                                        input.value = answer;
                                        input.setAttribute("data-statement-id", statement.id);
                                        input.checked = statementAnswers[statement.id] === answer;
                                        input.setAttribute("aria-label",
                                            (statement.text || ("Statement " + (statementIndex + 1)))
                                            + " - " + choiceLabels[answerIndex]);
                                        label.appendChild(input);
                                        label.appendChild(document.createTextNode(choiceLabels[answerIndex]));
                                        answerCell.appendChild(label);
                                        row.appendChild(answerCell);
                                    });
                                    tableBody.appendChild(row);
                                });
                                table.appendChild(tableBody);
                                tableWrap.appendChild(table);
                                optionsList.appendChild(tableWrap);
                            }
                        } else if (responseType === "MATCH") {
                            var matches = savedResponse.matches || {};
                            (questionData.leftItems || []).forEach(function (item) {
                                var row = document.createElement("label");
                                row.className = "typed-answer-row";
                                var text = document.createElement("span");
                                text.textContent = item.text || item.label || item.id;
                                var select = document.createElement("select");
                                select.setAttribute("data-left-id", item.id);
                                select.appendChild(new Option("Select a match", ""));
                                (questionData.rightItems || []).forEach(function (choice) {
                                    var option = new Option(choice.text || choice.label || choice.id, choice.id);
                                    option.selected = matches[item.id] === choice.id;
                                    select.appendChild(option);
                                });
                                row.appendChild(text);
                                row.appendChild(select);
                                optionsList.appendChild(row);
                            });
                        } else if (responseType === "DROPDOWN") {
                            var selections = savedResponse.selections || {};
                            (questionData.blanks || []).forEach(function (blank) {
                                var row = document.createElement("label");
                                row.className = "typed-answer-row";
                                var text = document.createElement("span");
                                text.textContent = blank.prompt || blank.text || blank.label || blank.id;
                                var select = document.createElement("select");
                                select.setAttribute("data-blank-id", blank.id);
                                select.appendChild(new Option("Select an answer", ""));
                                (blank.choices || []).forEach(function (choice) {
                                    var option = new Option(choice.text || choice.label || choice.id, choice.id);
                                    option.selected = selections[blank.id] === choice.id;
                                    select.appendChild(option);
                                });
                                row.appendChild(text);
                                row.appendChild(select);
                                optionsList.appendChild(row);
                            });
                        } else if (responseType === "SENTENCE_COMPLETION") {
                            var sentenceAnswers = savedResponse.answers || {};
                            (questionData.blanks || []).forEach(function (blank) {
                                var row = document.createElement("label");
                                row.className = "typed-answer-row";
                                var prompt = document.createElement("span");
                                prompt.textContent = blank.prompt || blank.id;
                                var input = document.createElement("input");
                                input.type = "text";
                                input.maxLength = 2000;
                                input.setAttribute("data-sentence-id", blank.id);
                                input.value = sentenceAnswers[blank.id] || "";
                                row.appendChild(prompt);
                                row.appendChild(input);
                                optionsList.appendChild(row);
                            });
                        }
                        syncOptionHighlight();
                    }

                    function currentResponse() {
                        var response = {};
                        if (responseType === "SINGLE_MCQ" || responseType === "MULTI_MCQ") {
                            var selectedIds = [];
                            optionsList.querySelectorAll('input[name="questionChoice"]:checked')
                                .forEach(function (input) { selectedIds.push(input.value); });
                            if (selectedIds.length) response.selectedOptionIds = selectedIds;
                        } else if (responseType === "YES_NO" || responseType === "TRUE_FALSE") {
                            if (!questionData.statements || !questionData.statements.length) {
                                var yesNo = optionsList.querySelector('input[name="questionChoice"]:checked');
                                if (yesNo) response.answer = yesNo.value;
                            } else {
                                var statementAnswers = {};
                                optionsList.querySelectorAll('input[data-statement-id]:checked')
                                    .forEach(function (input) {
                                        statementAnswers[input.getAttribute("data-statement-id")] = input.value;
                                    });
                                if (Object.keys(statementAnswers).length) response.answers = statementAnswers;
                            }
                        } else if (responseType === "MATCH") {
                            var matches = {};
                            optionsList.querySelectorAll("select[data-left-id]").forEach(function (select) {
                                if (select.value) matches[select.getAttribute("data-left-id")] = select.value;
                            });
                            if (Object.keys(matches).length) response.matches = matches;
                        } else if (responseType === "DROPDOWN") {
                            var selections = {};
                            optionsList.querySelectorAll("select[data-blank-id]").forEach(function (select) {
                                if (select.value) selections[select.getAttribute("data-blank-id")] = select.value;
                            });
                            if (Object.keys(selections).length) response.selections = selections;
                        } else if (responseType === "SENTENCE_COMPLETION") {
                            var sentenceAnswers = {};
                            optionsList.querySelectorAll('input[data-sentence-id]').forEach(function (input) {
                                if (input.value.trim()) {
                                    sentenceAnswers[input.getAttribute("data-sentence-id")] = input.value;
                                }
                            });
                            if (Object.keys(sentenceAnswers).length) response.answers = sentenceAnswers;
                        }
                        var populated = response.selectedOptionIds || response.matches
                            || response.selections || response.answers || response.answer;
                        var json = populated ? JSON.stringify(response) : "";
                        document.getElementById("responseJsonInput").value = json;
                        return json;
                    }

                    function syncOptionHighlight() {
                        optionsList.querySelectorAll(".option-item").forEach(function (label) {
                            var input = label.querySelector("input");
                            label.classList.toggle("selected", Boolean(input && input.checked));
                        });
                    }

                    function syncCurrentTile(answered, reviewChecked) {
                        if (!currentTile) return;
                        currentTile.classList.toggle("answered", answered);
                        currentTile.classList.toggle("review", Boolean(reviewChecked));
                    }

                    function showServerCounts(data) {
                        if (data.timedOut && data.redirectUrl) {
                            submitting = true;
                            window.location.replace(data.redirectUrl);
                            return;
                        }
                        document.getElementById("attemptedPill").textContent =
                            "Attempted: " + data.attemptedCount + " / " + totalQuestions;
                        document.getElementById("unansweredPill").textContent =
                            "Unanswered: " + data.notAttemptedCount;
                        document.getElementById("reviewPill").textContent =
                            "Review Later: " + data.reviewCount;
                        if (typeof data.remainingSeconds === "number") {
                            remainingSeconds = Math.min(remainingSeconds, data.remainingSeconds);
                            clientDeadline = Math.min(clientDeadline, Date.now() + data.remainingSeconds * 1000);
                            updateTimer();
                        }
                    }

                    function persistAnswer(actionName) {
                        var responseJson = actionName === "resetAnswer" ? "" : currentResponse();
                        var reviewChecked = reviewCheckbox.checked;
                        saveStatus.textContent = "Saving...";
                        var params = new URLSearchParams();
                        params.append("csrfToken", csrfToken);
                        params.append("action", actionName);
                        params.append("attemptId", attemptId);
                        params.append("questionOrder", currentQ);
                        params.append("responseJson", responseJson);
                        params.append("markedForReview", String(reviewChecked));
                        var request = saveChain.catch(function () {})
                            .then(function () {
                                return fetch(baseUrl, {
                                    method: "POST",
                                    headers: {
                                        "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
                                        "X-Requested-With": "XMLHttpRequest",
                                        "Accept": "application/json"
                                    },
                                    body: params.toString()
                                });
                            })
                            .then(function (res) {
                                return res.json().then(function (data) {
                                    if (data.timedOut && data.redirectUrl) {
                                        showServerCounts(data);
                                        return data;
                                    }
                                    if (!res.ok || !data.success) {
                                        throw new Error(data.message || "Answer could not be saved.");
                                    }
                                    showServerCounts(data);
                                    saveStatus.textContent = "Saved";
                                    syncCurrentTile(Boolean(responseJson), reviewChecked);
                                    return data;
                                });
                            })
                            .catch(function (error) {
                                saveStatus.textContent = "Save failed";
                                throw error;
                            });
                        saveChain = request.catch(function () {});
                        return request;
                    }

                    function updateTimer() {
                        remainingSeconds = Math.max(0, Math.ceil((clientDeadline - Date.now()) / 1000));
                        var minutes = Math.floor(remainingSeconds / 60);
                        var seconds = remainingSeconds % 60;
                        timerElement.textContent = String(minutes).padStart(2, "0") + ":"
                            + String(seconds).padStart(2, "0");
                        timerElement.classList.toggle("timer-warning", remainingSeconds <= 300);
                        if (remainingSeconds <= 0) autoSubmit();
                    }

                    function autoSubmit() {
                        if (submitting) return;
                        submitting = true;
                        document.getElementById("formActionInput").value = "submit";
                        document.getElementById("submissionReasonInput").value = "timeout";
                        currentResponse();
                        document.getElementById("answerForm").submit();
                    }

                    function navigateToQuestion(targetQ) {
                        if (targetQ < 1 || targetQ > totalQuestions || targetQ === currentQ) return;
                        persistAnswer("saveAnswer").then(function () {
                            window.location.href = baseUrl + "?view=exam&attemptId="
                                + encodeURIComponent(attemptId) + "&q=" + targetQ;
                        }).catch(function () {
                            window.alert("Your answer could not be saved. Please retry before navigating.");
                        });
                    }

                    renderChoices();
                    currentResponse();
                    optionsList.addEventListener("change", function () {
                        syncOptionHighlight();
                        persistAnswer("saveAnswer").catch(function () {});
                    });
                    optionsList.addEventListener("input", function (event) {
                    if (event.target && event.target.hasAttribute("data-sentence-id")) {
                        window.clearTimeout(event.target.saveTimer);
                        event.target.saveTimer = window.setTimeout(function () {
                            persistAnswer("saveAnswer").catch(function () {});
                        }, 350);
                    }
                    });
                    if (reviewCheckbox) {
                        reviewCheckbox.addEventListener("change", function () {
                            persistAnswer("saveAnswer").catch(function () {});
                        });
                    }
                    var resetBtn = document.getElementById("resetAnswerBtn");
                    if (resetBtn) {
                        resetBtn.addEventListener("click", function () {
                            optionsList.querySelectorAll("input").forEach(function (input) { input.checked = false; });
                            optionsList.querySelectorAll('input[type="text"]').forEach(function (input) { input.value = ""; });
                            optionsList.querySelectorAll("select").forEach(function (select) { select.value = ""; });
                            savedResponse = {};
                            syncOptionHighlight();
                            document.getElementById("responseJsonInput").value = "";
                            persistAnswer("resetAnswer").catch(function () {});
                        });
                    }
                    var prevBtn = document.getElementById("prevBtn");
                    if (prevBtn && !prevBtn.disabled) {
                        prevBtn.addEventListener("click", function () {
                            navigateToQuestion(currentQ - 1);
                        });
                    }
                    var nextBtn = document.getElementById("nextBtn");
                    if (nextBtn) {
                        nextBtn.addEventListener("click", function () {
                            navigateToQuestion(currentQ + 1);
                        });
                    }
                    document.querySelectorAll(".q-tile").forEach(function (tile) {
                        tile.addEventListener("click", function (event) {
                            event.preventDefault();
                            navigateToQuestion(parseInt(tile.getAttribute("data-q"), 10));
                        });
                    });
                    window.confirmAndSubmitExam = function () {
                        if (!submitting && window.confirm("Are you sure you want to submit your examination?")) {
                            submitting = true;
                            var form = document.getElementById("answerForm");
                            document.getElementById("formActionInput").value = "submit";
                            document.getElementById("submissionReasonInput").value = "manual";
                            currentResponse();
                            form.submit();
                        }
                    };
                    updateTimer();
                    window.setInterval(updateTimer, 250);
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
                    render();
                })();
            </script>
        </c:otherwise>
    </c:choose>
</body>
</html>
