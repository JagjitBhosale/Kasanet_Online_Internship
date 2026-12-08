<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Performance and Completion Certificate</title>
    <style>
        .page { width: 100%; max-width: 1180px; margin: 0 auto; }
        h1 { margin: 0; font-size: 24px; }
        h2 { margin: 0 0 16px; font-size: 17px; }
        .intro { margin: 5px 0 20px; color: #64748b; }
        .card { margin-bottom: 18px; padding: 22px; background: #fff; border: 1px solid #e2e8f0; border-radius: 10px; }
        .fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px 20px; }
        label { display: block; margin-bottom: 6px; font-weight: 600; }
        input, select { width: 100%; min-height: 41px; padding: 8px 11px; border: 1px solid #cbd5e1; border-radius: 6px; background: #fff; color: #1e293b; font: inherit; }
        .rating-grid { width: 100%; border-collapse: collapse; }
        .rating-grid th, .rating-grid td { padding: 10px; border: 1px solid #dbe2ea; text-align: left; }
        .rating-grid th { background: #f1f5f9; }
        .rating-grid td:first-child { width: 42%; font-weight: 600; }
        .checks { display: grid; gap: 12px; }
        .check { display: flex; align-items: center; gap: 10px; margin: 0; font-weight: 500; }
        .check input { width: 18px; min-height: 18px; height: 18px; margin: 0; }
        .actions { display: flex; justify-content: flex-end; gap: 10px; }
        button { min-height: 42px; padding: 0 20px; border: 0; border-radius: 6px; cursor: pointer; font: inherit; font-weight: 600; }
        .primary { background: #c62828; color: #fff; }
        .secondary { background: #fff; border: 1px solid #cbd5e1; color: #334155; }
        @media (max-width: 620px) {
            .fields { grid-template-columns: 1fr; }
            .card { padding: 16px; }
            .rating-grid th, .rating-grid td { padding: 7px 5px; font-size: 12px; }
        }
    </style>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/assets/css/student-portal.css?v=admin-shell-20261208">
</head>
<body class="admin-panel-layout">
    <jsp:include page="/WEB-INF/includes/admin-shell.jsp">
        <jsp:param name="active" value="performance-certificate"/>
        <jsp:param name="title" value="Performance and Completion Certificate"/>
    </jsp:include>
        <main class="page-content">
        <div class="page">
            <h1>Performance and Completion Certificate</h1>
            <p class="intro">Enter the student’s details and evaluation to generate the certificate PDF.</p>
            <form method="post" action="${pageContext.request.contextPath}/admin/performance-certificate" target="_blank" accept-charset="UTF-8">
                <section class="card">
                    <h2>Student Details</h2>
                    <div class="fields">
                        <div><label for="studentName">Mr. / Miss. (Student Name)</label><input id="studentName" name="studentName" maxlength="100" required></div>
                        <div><label for="collegeName">College Name</label><input id="collegeName" name="collegeName" maxlength="100" required></div>
                        <div><label for="branch">Branch</label><input id="branch" name="branch" maxlength="100" required></div>
                        <div><label for="issueDate">Date of Issue</label><input id="issueDate" name="issueDate" maxlength="60" placeholder="e.g. 04 Dec 2026" required></div>
                        <div><label for="overallRating">Overall Performance (out of 5)</label><input id="overallRating" name="overallRating" type="number" min="1" max="5" step="0.1" value="4.0" required></div>
                        <div><label for="grade">Grade</label><select id="grade" name="grade" required><option value="A">A</option><option value="B">B</option><option value="A+">A+</option></select></div>
                    </div>
                </section>

                <section class="card">
                    <h2>Performance Evaluation</h2>
                    <div style="overflow-x:auto;">
                        <table class="rating-grid">
                            <thead><tr><th>Evaluation Area</th><th>Rating (1–5)</th><th>Comments</th></tr></thead>
                            <tbody>
                                <tr><td>Attendance</td><td><select name="rating_attendance" required><option value="">Select</option><option>1</option><option>2</option><option>3</option><option selected>4</option><option>5</option></select></td><td><select name="comment_attendance" required><option>Good</option><option>Excellent</option><option>Average</option></select></td></tr>
                                <tr><td>Punctuality</td><td><select name="rating_punctuality" required><option value="">Select</option><option>1</option><option>2</option><option>3</option><option selected>4</option><option>5</option></select></td><td><select name="comment_punctuality" required><option>Good</option><option>Excellent</option><option>Average</option></select></td></tr>
                                <tr><td>Quality of Work</td><td><select name="rating_qualityOfWork" required><option value="">Select</option><option>1</option><option>2</option><option>3</option><option selected>4</option><option>5</option></select></td><td><select name="comment_qualityOfWork" required><option>Good</option><option>Excellent</option><option selected>Average</option></select></td></tr>
                                <tr><td>Communication</td><td><select name="rating_communication" required><option value="">Select</option><option>1</option><option>2</option><option>3</option><option selected>4</option><option>5</option></select></td><td><select name="comment_communication" required><option>Good</option><option>Excellent</option><option>Average</option></select></td></tr>
                            </tbody>
                        </table>
                    </div>
                </section>

                <section class="card">
                    <h2>Employability Assessment</h2>
                    <div class="checks">
                        <label class="check"><input type="checkbox" name="employability" value="highlyRecommended">Highly Recommended for Employment</label>
                        <label class="check"><input type="checkbox" name="employability" value="recommended" checked>Recommended for Employment</label>
                        <label class="check"><input type="checkbox" name="employability" value="furtherTraining">Recommended with Further Training</label>
                        <label class="check"><input type="checkbox" name="employability" value="internshipCompleted" checked>Internship Successfully Completed</label>
                    </div>
                </section>

                <div class="actions">
                    <button type="reset" class="secondary">Reset</button>
                    <button type="submit" class="primary">Generate Certificate PDF</button>
                </div>
            </form>
        </div>
        </main>
    </div>
</body>
</html>
