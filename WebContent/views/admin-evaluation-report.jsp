<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Internship Evaluation Report - Admin Portal</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" rel="stylesheet">
    <style>
        * { box-sizing: border-box; }
        body { margin: 0; background: #f8fafc; color: #1e293b; font: 14px/1.5 Inter, "Segoe UI", Arial, sans-serif; }
        .sidebar { position: fixed; inset: 0 auto 0 0; width: 260px; background: #263238; color: #cfd8dc; }
        .brand { display: flex; align-items: center; min-height: 72px; padding: 14px 20px; background: #c62828; color: white; font-weight: 700; }
        .brand span { display: block; font-size: 12px; font-weight: 500; }
        .menu { list-style: none; margin: 0; padding: 14px 0; }
        .menu a { display: block; padding: 13px 20px; color: inherit; text-decoration: none; }
        .menu a:hover, .menu a.active { background: #1e293b; color: white; }
        .main { margin-left: 260px; min-height: 100vh; }
        .topbar { display: flex; justify-content: space-between; align-items: center; gap: 20px; padding: 17px 28px; background: white; border-bottom: 1px solid #e2e8f0; }
        .topbar a { color: #334155; text-decoration: none; }
        .page { max-width: 1220px; margin: 28px auto; padding: 0 24px; }
        h1 { margin: 0; font-size: 24px; }
        .intro { margin: 5px 0 20px; color: #64748b; }
        .card { margin-bottom: 18px; padding: 22px; background: white; border: 1px solid #e2e8f0; border-radius: 10px; box-shadow: 0 2px 6px rgba(15, 23, 42, .04); }
        h2 { margin: 0 0 16px; font-size: 17px; }
        .fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 15px 20px; }
        label { display: block; margin-bottom: 6px; font-weight: 600; }
        input, select, textarea { width: 100%; min-height: 40px; padding: 9px 11px; border: 1px solid #cbd5e1; border-radius: 6px; background: white; color: #1e293b; font: inherit; }
        textarea { min-height: 84px; resize: vertical; }
        .wide { grid-column: 1 / -1; }
        .table-wrap { overflow-x: auto; }
        table { width: 100%; border-collapse: collapse; }
        th, td { padding: 9px 10px; border: 1px solid #dbe2ea; text-align: left; vertical-align: middle; }
        th { background: #f1f5f9; font-size: 13px; }
        td:first-child { min-width: 260px; font-weight: 500; }
        td:nth-child(2) { min-width: 210px; }
        td:last-child { width: 115px; }
        .actions { display: flex; justify-content: flex-end; gap: 10px; }
        button { min-height: 42px; padding: 0 20px; border: 0; border-radius: 6px; cursor: pointer; font: inherit; font-weight: 600; }
        .primary { background: #c62828; color: white; }
        .secondary { background: white; border: 1px solid #cbd5e1; color: #334155; }
        @media (max-width: 900px) {
            .sidebar { position: static; width: 100%; }
            .menu { display: flex; flex-wrap: wrap; }
            .menu a { padding: 10px 12px; }
            .main { margin-left: 0; }
            .topbar { padding: 14px 18px; }
        }
        @media (max-width: 620px) {
            .fields { grid-template-columns: 1fr; }
            .wide { grid-column: auto; }
            .page { padding: 0 12px; margin-top: 18px; }
            .card { padding: 16px; }
            .topbar { align-items: flex-start; flex-direction: column; }
        }

        /* Match the shared admin layout only on this page. */
        :root {
            --sidebar-bg: #263238;
            --sidebar-header: #c62828;
            --sidebar-text: #cfd8dc;
            --border-color: #e2e8f0;
        }
        .sidebar {
            width: 260px;
            min-height: 100vh;
            background-color: var(--sidebar-bg);
            color: var(--sidebar-text);
            z-index: 100;
            box-shadow: 2px 0 10px rgba(0, 0, 0, 0.15);
        }
        .sidebar-header {
            min-height: 72px;
            padding: 16px 20px;
            display: flex;
            align-items: center;
            gap: 12px;
            background-color: var(--sidebar-header);
            color: #fff;
        }
        .sidebar-header img {
            height: 38px;
            width: auto;
            max-width: 44px;
            border-radius: 6px;
            background: #fff;
            padding: 3px;
            object-fit: contain;
        }
        .sidebar-header-text h2 { margin: 0; font-size: 1.05rem; line-height: 1.2; }
        .sidebar-header-text span { display: block; font-size: .75rem; opacity: .85; text-transform: uppercase; letter-spacing: .5px; }
        .sidebar-menu { list-style: none; margin: 0; padding: 14px 0; }
        .sidebar-menu-item { margin-bottom: 2px; }
        .sidebar-link {
            display: flex;
            align-items: center;
            gap: 12px;
            padding: 13px 22px;
            color: var(--sidebar-text);
            text-decoration: none;
            font-size: .92rem;
            font-weight: 500;
            border-left: 4px solid transparent;
        }
        .sidebar-link:hover { color: #fff; background: rgba(255,255,255,.06); }
        .sidebar-link.active { color: #fff; background: rgba(0,0,0,.28); border-left-color: #ef4444; font-weight: 600; }
        .sidebar-link-icon { width: 22px; text-align: center; font-size: 1.15rem; }
        .main-wrapper {
            flex: 1;
            margin-left: 260px;
            min-width: 0;
            min-height: 100vh;
        }
        body { display: flex; }
        .topbar {
            height: 56px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            padding: 0 24px;
            background: #fff;
            border-bottom: 1px solid var(--border-color);
            box-shadow: 0 1px 3px rgba(0,0,0,.06);
            position: sticky;
            top: 0;
            z-index: 90;
        }
        .topbar-left { display: flex; align-items: center; font-size: .95rem; font-weight: 600; color: #1e293b; }
        .btn-toggle-sidebar {
            display: none;
            margin-right: 10px;
            padding: 6px 10px;
            border: 1px solid var(--border-color);
            border-radius: 6px;
            background: #fff;
            color: #1e293b;
            cursor: pointer;
        }
        .topbar-right { display: flex; align-items: center; gap: 16px; }
        .user-pill { display: flex; align-items: center; gap: 8px; font-size: .88rem; font-weight: 600; color: #1e293b; white-space: nowrap; }
        .user-avatar { width: 32px; height: 32px; border-radius: 50%; background: #e2e8f0; display: grid; place-items: center; color: #475569; }
        .topbar .nav-btn { display: inline-flex; align-items: center; justify-content: center; min-height: 38px; padding: 6px 14px; border-radius: 6px; font-size: .84rem; line-height: 1; font-weight: 600; text-decoration: none; }
        .topbar .nav-btn-outline { color: #1976d2; border: 1px solid #bfdbfe; background: #eff6ff; }
        .topbar .nav-btn-outline:hover { background: #dbeafe; }
        .topbar .nav-btn-danger { color: #ffffff; border: 0; background: #d32f2f; }
        .topbar .nav-btn-danger:hover { background: #c62828; }
        .topbar .nav-btn-outline { min-width: 96px; }
        .topbar .nav-btn-danger { min-width: 98px; }
        .page-content { padding: 24px 28px; }
        .page-content h1 { font-size: 1.55rem; }
        .card { border-radius: 8px; box-shadow: 0 1px 3px rgba(0,0,0,.06); }
        @media (max-width: 992px) {
            .sidebar { position: fixed; transform: translateX(-260px); }
            .sidebar.mobile-open { transform: translateX(0); }
            .main-wrapper { margin-left: 0; }
            .btn-toggle-sidebar { display: inline-flex; }
            .topbar-left { display: flex; align-items: center; }
        }
        @media (max-width: 620px) {
            .topbar { height: auto; min-height: 56px; padding: 10px 12px; flex-direction: row; align-items: center; }
            .topbar-right { flex-wrap: wrap; gap: 8px; }
            .page-content { padding: 18px 12px; }
        }
    </style>
</head>
<body>
    <aside class="sidebar">
        <div class="sidebar-header">
            <img src="${pageContext.request.contextPath}/assets/images/logo.png" alt="My Internship Technologies Logo">
            <div class="sidebar-header-text">
                <h2>My Internship</h2>
                <span>Technologies</span>
            </div>
        </div>
        <ul class="sidebar-menu">
            <li class="sidebar-menu-item"><a class="sidebar-link" href="${pageContext.request.contextPath}/admin"><span class="sidebar-link-icon">🎓</span> Student Details</a></li>
            <li class="sidebar-menu-item"><a class="sidebar-link" href="${pageContext.request.contextPath}/admin/assignments"><span class="sidebar-link-icon">📝</span> Assignment Management</a></li>
            <li class="sidebar-menu-item"><a class="sidebar-link" href="${pageContext.request.contextPath}/admin/courses"><span class="sidebar-link-icon">🎥</span> Courses &amp; Lectures</a></li>
            <li class="sidebar-menu-item"><a class="sidebar-link active" href="${pageContext.request.contextPath}/admin/evaluation-report"><span class="sidebar-link-icon">📋</span> Internship Evaluation Report</a></li>
            <li class="sidebar-menu-item"><a class="sidebar-link" href="${pageContext.request.contextPath}/admin?tab=offer-letter"><span class="sidebar-link-icon">📄</span> Certification</a></li>
        </ul>
    </aside>
    <div class="main-wrapper">
        <header class="topbar">
            <div class="topbar-left">
                <button type="button" class="btn-toggle-sidebar" onclick="toggleSidebar()" title="Toggle Sidebar">☰</button>
                <span>Online Internship Administration / Internship Evaluation Report</span>
            </div>
            <div class="topbar-right">
                <div class="user-pill">
                    <div class="user-avatar">${not empty sessionScope.userName ? sessionScope.userName.substring(0,1).toUpperCase() : 'A'}</div>
                    <span><c:out value="${not empty sessionScope.userName ? sessionScope.userName : 'Admin'}"/></span>
                </div>
                <a class="nav-btn nav-btn-outline" href="${pageContext.request.contextPath}/" target="_blank">Public Site</a>
                <a class="nav-btn nav-btn-danger" href="${pageContext.request.contextPath}/logout">Logout</a>
            </div>
        </header>
        <main class="page page-content">
            <h1>Internship Evaluation Report</h1>
            <p class="intro">Enter the evaluation details to generate a three-page PDF matching the uploaded report.</p>
            <form method="post" action="${pageContext.request.contextPath}/admin/evaluation-report" target="_blank" accept-charset="UTF-8">
                <section class="card">
                    <h2>1. Student Information</h2>
                    <div class="fields">
                        <div><label for="studentName">Student Name</label><input id="studentName" name="studentName" maxlength="120" required></div>
                        <div><label for="collegeName">College Name</label><input id="collegeName" name="collegeName" maxlength="180" required></div>
                        <div><label for="branchDepartment">Branch / Department</label><input id="branchDepartment" name="branchDepartment" maxlength="120" required></div>
                        <div><label for="city">City</label><input id="city" name="city" maxlength="100" required></div>
                        <div><label for="internshipDuration">Internship Duration</label><input id="internshipDuration" name="internshipDuration" maxlength="100" placeholder="e.g. 3 months" required></div>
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
                    <h2>3. Internship Performance Evaluation</h2>
                    <div class="table-wrap">
                        <table>
                            <thead><tr><th>Evaluation Criteria</th><th>Status</th><th>Rating (1-5)</th></tr></thead>
                            <tbody>
                                <tr><td>Attendance</td><td><input name="status0" value="100%" maxlength="40" required aria-label="Attendance status"></td><td><select name="rating0" required aria-label="Attendance rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option selected>5</option></select></td></tr>
                                <tr><td>Punctuality &amp; Discipline</td><td><input name="status1" value="100%" maxlength="40" required aria-label="Punctuality and discipline status"></td><td><select name="rating1" required aria-label="Punctuality and discipline rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Understanding of Project Requirements</td><td><input name="status2" value="Completed" maxlength="40" required aria-label="Project requirements status"></td><td><select name="rating2" required aria-label="Project requirements rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Project Assignment</td><td><input name="status3" value="Completed" maxlength="40" required aria-label="Project assignment status"></td><td><select name="rating3" required aria-label="Project assignment rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Project Task Completion</td><td><input name="status4" value="Completed" maxlength="40" required aria-label="Task completion status"></td><td><select name="rating4" required aria-label="Task completion rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Technical Skills &amp; Practical Implementation</td><td><input name="status5" maxlength="40" required aria-label="Technical skills status"></td><td><select name="rating5" required aria-label="Technical skills rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Problem-Solving Ability</td><td><input name="status6" maxlength="40" required aria-label="Problem solving status"></td><td><select name="rating6" required aria-label="Problem solving rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Communication &amp; Teamwork</td><td><input name="status7" maxlength="40" required aria-label="Communication and teamwork status"></td><td><select name="rating7" required aria-label="Communication and teamwork rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Internship Report Submission</td><td><input name="status8" value="Completed" maxlength="40" required aria-label="Report submission status"></td><td><select name="rating8" required aria-label="Report submission rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>College Internship Presentation</td><td><input name="status9" value="Completed / Pending" maxlength="40" required aria-label="College presentation status"></td><td><select name="rating9" required aria-label="College presentation rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                                <tr><td>Global Certification Performance</td><td><input name="status10" value="Achieved / Pending" maxlength="40" required aria-label="Certification performance status"></td><td><select name="rating10" required aria-label="Certification performance rating"><option value="">Select</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td></tr>
                            </tbody>
                        </table>
                    </div>
                    <div style="max-width:260px;margin-top:16px;">
                        <label for="overallRating">Overall Rating (out of 5)</label>
                        <select id="overallRating" name="overallRating" required><option value="">Select rating</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select>
                    </div>
                </section>

                <section class="card">
                    <h2>6. Final Recommendation</h2>
                    <div class="fields">
                        <div>
                            <label for="internshipStatus">Internship Status</label>
                            <select id="internshipStatus" name="internshipStatus" required>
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
                    <button class="primary" type="submit">Generate PDF</button>
                </div>
            </form>
        </main>
    </div>
    <script>
        function toggleSidebar() {
            document.querySelector('.sidebar').classList.toggle('mobile-open');
        }
    </script>
</body>
</html>
