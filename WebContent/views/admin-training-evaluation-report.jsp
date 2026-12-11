<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Training Evaluation Report - Admin Portal</title>
    <style>
        .page { width: 100%; max-width: 1180px; margin: 0 auto; }
        h1 { margin: 0; font-size: 24px; }
        h2 { margin: 0 0 16px; font-size: 17px; }
        .intro { margin: 5px 0 20px; color: #64748b; }
        .card { margin-bottom: 18px; padding: 22px; background: #fff; border: 1px solid #e2e8f0; border-radius: 10px; }
        .fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 15px 20px; }
        label { display: block; margin-bottom: 6px; font-weight: 600; }
        input, select, textarea { width: 100%; min-height: 40px; padding: 9px 11px; border: 1px solid #cbd5e1; border-radius: 6px; background: #fff; color: #1e293b; font: inherit; }
        textarea { min-height: 84px; resize: vertical; }
        .wide { grid-column: 1 / -1; }
        .table-wrap { overflow-x: auto; }
        table { width: 100%; border-collapse: collapse; }
        th, td { padding: 9px 10px; border: 1px solid #dbe2ea; text-align: left; vertical-align: middle; }
        th { background: #f1f5f9; font-size: 13px; }
        td:first-child { min-width: 250px; font-weight: 500; }
        td:nth-child(2) { min-width: 190px; }
        td:last-child { width: 120px; }
        .actions { display: flex; justify-content: flex-end; gap: 10px; }
        button { min-height: 42px; padding: 0 20px; border: 0; border-radius: 6px; cursor: pointer; font: inherit; font-weight: 600; }
        .primary { background: #c62828; color: white; }
        .secondary { background: white; border: 1px solid #cbd5e1; color: #334155; }
        .note { padding: 14px 16px; border-left: 4px solid #e8601c; background: #fff7ed; color: #475569; }
        @media (max-width: 620px) {
            .fields { grid-template-columns: 1fr; }
            .wide { grid-column: auto; }
            .card { padding: 16px; }
            th, td { padding: 7px 5px; font-size: 12px; }
        }
    </style>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/student-portal.css?v=admin-shell-20261208">
</head>
<body class="admin-panel-layout">
    <jsp:include page="/WEB-INF/includes/admin-shell.jsp">
        <jsp:param name="active" value="training-evaluation-report"/>
        <jsp:param name="title" value="Training Evaluation Report"/>
    </jsp:include>
    <main class="page-content">
        <div class="page">
            <h1>Training Evaluation Report</h1>
            <p class="intro">Complete the training evaluation to generate the three-page KasNet letterhead report.</p>
            <form method="post" action="${pageContext.request.contextPath}/admin/training-evaluation-report" target="_blank" accept-charset="UTF-8">
                <section class="card">
                    <h2>1. Student Information</h2>
                    <div class="fields">
                        <div><label for="studentName">Student Name</label><input id="studentName" name="studentName" maxlength="120" required></div>
                        <div><label for="collegeName">College Name</label><input id="collegeName" name="collegeName" maxlength="180" required></div>
                        <div><label for="branchDepartment">Branch / Department</label><input id="branchDepartment" name="branchDepartment" maxlength="120" required></div>
                        <div><label for="city">City</label><input id="city" name="city" maxlength="100" required></div>
                        <div><label for="trainingDuration">Training Duration</label><input id="trainingDuration" name="trainingDuration" maxlength="100" placeholder="e.g. 3 months" required></div>
                    </div>
                </section>

                <section class="card">
                    <h2>2. Global Certification Details</h2>
                    <div class="fields">
                        <div><label for="certificationName">Global Certification Name</label><input id="certificationName" name="certificationName" maxlength="180" required></div>
                        <div><label for="certificationScore">Certification Score</label><input id="certificationScore" name="certificationScore" maxlength="60" required></div>
                        <div><label for="certificationDate">Date of Achievement</label><input id="certificationDate" name="certificationDate" type="date" required></div>
                    </div>
                </section>

                <section class="card">
                    <h2>3. Training Performance Evaluation</h2>
                    <div class="table-wrap">
                        <table>
                            <thead><tr><th>Evaluation Criteria</th><th>Status</th><th>Rating (1–5)</th></tr></thead>
                            <tbody>
                                <tr><td>Attendance</td><td><input name="status0" value="100%" maxlength="30" required aria-label="Attendance status"></td><td><select name="rating0" required aria-label="Attendance rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option selected>5</option></select></td></tr>
                                <tr><td>Punctuality &amp; Discipline</td><td><input name="status1" value="100%" maxlength="30" required aria-label="Punctuality and discipline status"></td><td><select name="rating1" required aria-label="Punctuality and discipline rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Understanding of Project Requirements</td><td><input name="status2" value="Completed" maxlength="30" required aria-label="Project requirements status"></td><td><select name="rating2" required aria-label="Project requirements rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Project Assignment</td><td><input name="status3" value="Completed" maxlength="30" required aria-label="Project assignment status"></td><td><select name="rating3" required aria-label="Project assignment rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Project Task Completion</td><td><input name="status4" value="Completed" maxlength="30" required aria-label="Project task completion status"></td><td><select name="rating4" required aria-label="Project task completion rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Technical Skills &amp; Practical Implementation</td><td><input name="status5" maxlength="30" placeholder="Enter status" required aria-label="Technical skills status"></td><td><select name="rating5" required aria-label="Technical skills rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Problem-Solving Ability</td><td><input name="status6" maxlength="30" placeholder="Enter status" required aria-label="Problem-solving status"></td><td><select name="rating6" required aria-label="Problem-solving rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Communication &amp; Teamwork</td><td><input name="status7" maxlength="30" placeholder="Enter status" required aria-label="Communication and teamwork status"></td><td><select name="rating7" required aria-label="Communication and teamwork rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Internship Report Submission</td><td><input name="status8" value="Completed" maxlength="30" required aria-label="Internship report status"></td><td><select name="rating8" required aria-label="Internship report rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>College Internship Presentation</td><td><input name="status9" value="Completed / Pending" maxlength="30" required aria-label="College presentation status"></td><td><select name="rating9" required aria-label="College presentation rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Global Certification Performance</td><td><input name="status10" value="Achieved / Pending" maxlength="30" required aria-label="Global certification performance status"></td><td><select name="rating10" required aria-label="Global certification performance rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                            </tbody>
                        </table>
                    </div>
                    <div style="max-width:260px;margin-top:16px;">
                        <label for="overallRating">Overall Rating (out of 5)</label>
                        <input id="overallRating" name="overallRating" type="number" min="0" max="5" step="0.1" placeholder="e.g. 4.5" required>
                    </div>
                </section>

                <section class="card">
                    <h2>4. Overall Performance Assessment &amp; 5. Recommendation to the Company</h2>
                    <div class="note">
                        <p>The report includes the assessment and company recommendation wording from the supplied Training Evaluation document.</p>
                    </div>
                </section>

                <section class="card">
                    <h2>6. Final Recommendation</h2>
                    <div class="fields">
                        <div>
                            <label for="trainingStatus">Training Status</label>
                            <select id="trainingStatus" name="trainingStatus" required>
                                <option value="Successfully Completed">Successfully Completed</option>
                                <option value="Pending">Pending</option>
                            </select>
                        </div>
                        <div>
                            <label for="companyRecommendation">Company Recommendation</label>
                            <select id="companyRecommendation" name="companyRecommendation" required>
                                <option value="Recommended">Recommended</option>
                                <option value="Recommended with Improvement Areas">Recommended with Improvement Areas</option>
                                <option value="Not Recommended">Not Recommended</option>
                            </select>
                        </div>
                        <div class="wide"><label for="keyStrengths">Key Strengths</label><textarea id="keyStrengths" name="keyStrengths" maxlength="500" required></textarea></div>
                        <div class="wide"><label for="improvementAreas">Areas for Improvement</label><textarea id="improvementAreas" name="improvementAreas" maxlength="500" required></textarea></div>
                        <div class="wide"><label for="evaluatorRemarks">Evaluator's Remarks</label><textarea id="evaluatorRemarks" name="evaluatorRemarks" maxlength="1000" required></textarea></div>
                    </div>
                </section>

                <section class="card">
                    <h2>Evaluator Details</h2>
                    <div class="fields">
                        <div><label for="evaluatorName">Evaluator Name</label><input id="evaluatorName" name="evaluatorName" maxlength="120" required></div>
                        <div><label for="designation">Designation</label><input id="designation" name="designation" maxlength="120" required></div>
                        <div><label for="signature">Signature (typed)</label><input id="signature" name="signature" maxlength="120" required></div>
                        <div><label for="evaluationDate">Date</label><input id="evaluationDate" name="evaluationDate" type="date" required></div>
                    </div>
                </section>
                <div class="actions">
                    <button class="secondary" type="reset">Reset</button>
                    <button class="primary" type="submit">Generate Training Evaluation PDF</button>
                </div>
            </form>
        </div>
    </main>
</div>
</body>
</html>
