<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<div class="sidebar-backdrop" id="sidebarBackdrop" onclick="adminPanelToggleSidebar()"></div>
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
            <a href="${pageContext.request.contextPath}/admin" class="sidebar-link ${param.active == 'students' ? 'active' : ''}" id="tabNavStudents"
               data-admin-home="${param.adminHome}" aria-current="${param.active == 'students' ? 'page' : 'false'}"
               onclick="return adminPanelNavigateTo('students', this)">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">🎓</span><span>Student Details</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/courses" class="sidebar-link ${param.active == 'courses' ? 'active' : ''}" aria-current="${param.active == 'courses' ? 'page' : 'false'}">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">🎥</span><span>Courses &amp; Lectures</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/tests" class="sidebar-link ${param.active == 'tests' ? 'active' : ''}" aria-current="${param.active == 'tests' ? 'page' : 'false'}">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">🧪</span><span>Test Series Management</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/test-reports" class="sidebar-link ${param.active == 'test-reports' ? 'active' : ''}" aria-current="${param.active == 'test-reports' ? 'page' : 'false'}">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">📊</span><span>Student Test Reports</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/evaluation-report" class="sidebar-link ${param.active == 'evaluation-report' ? 'active' : ''}" aria-current="${param.active == 'evaluation-report' ? 'page' : 'false'}">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">📋</span><span>Internship Evaluation Report</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin?tab=offer-letter" class="sidebar-link ${param.active == 'certification' ? 'active' : ''}" id="tabNavOfferLetter"
               data-admin-home="${param.adminHome}" aria-current="${param.active == 'certification' ? 'page' : 'false'}"
               onclick="return adminPanelNavigateTo('offer-letter', this)">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">📄</span><span>Certification</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/performance-certificate" class="sidebar-link ${param.active == 'performance-certificate' ? 'active' : ''}" aria-current="${param.active == 'performance-certificate' ? 'page' : 'false'}">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">🏅</span><span>Performance and Completion Certificate</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/training-evaluation-report" class="sidebar-link ${param.active == 'training-evaluation-report' ? 'active' : ''}" aria-current="${param.active == 'training-evaluation-report' ? 'page' : 'false'}">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">📑</span><span>Training Evaluation Report</span></span>
            </a>
        </li>
        <li class="sidebar-menu-item">
            <a href="${pageContext.request.contextPath}/admin/training-certificate" class="sidebar-link ${param.active == 'training-certificate' ? 'active' : ''}" aria-current="${param.active == 'training-certificate' ? 'page' : 'false'}">
                <span class="sidebar-link-content"><span class="sidebar-link-icon">🎓</span><span>Training Completion Certificate</span></span>
            </a>
        </li>
    </ul>
</aside>
<div class="main-wrapper" id="mainWrapper">
    <header class="topbar">
        <div class="topbar-left">
            <button type="button" class="btn-toggle-sidebar" onclick="adminPanelToggleSidebar()" title="Toggle Sidebar" aria-label="Toggle Sidebar">☰</button>
            <div class="portal-breadcrumb" id="topbarBreadcrumb">
                Online Internship Administration / <c:out value="${param.title}"/>
            </div>
        </div>
        <div class="topbar-right">
            <div class="user-pill">
                <div class="user-avatar">
                    ${not empty sessionScope.userName ? sessionScope.userName.substring(0, 1).toUpperCase() : 'A'}
                </div>
                <span><c:out value="${not empty sessionScope.userName ? sessionScope.userName : 'Admin'}"/></span>
            </div>
            <a href="${pageContext.request.contextPath}/" class="nav-btn nav-btn-outline" target="_blank" rel="noopener">Public Site</a>
            <button type="button" class="nav-btn nav-btn-danger" onclick="adminPanelLogout()">Logout</button>
        </div>
    </header>
<script>
    window.adminPanelNavigateTo = function (tab, link) {
        if (link && link.getAttribute("data-admin-home") === "true"
                && typeof window.switchAdminTab === "function") {
            window.switchAdminTab(tab);
            return false;
        }
        return true;
    };
    window.adminPanelToggleSidebar = function () {
        var sidebar = document.getElementById("sidebar");
        var wrapper = document.getElementById("mainWrapper");
        var backdrop = document.getElementById("sidebarBackdrop");
        if (!sidebar || !wrapper || !backdrop) return;
        if (window.innerWidth <= 992) {
            sidebar.classList.toggle("mobile-open");
            backdrop.classList.toggle("show");
        } else {
            sidebar.classList.toggle("collapsed");
            wrapper.classList.toggle("full-width");
        }
    };
    window.adminPanelLogout = function () {
        if (window.confirm("Are you sure you want to log out from the Administrator Console?")) {
            window.location.href = "${pageContext.request.contextPath}/logout";
        }
    };
</script>
