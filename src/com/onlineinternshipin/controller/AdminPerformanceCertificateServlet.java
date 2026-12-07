package com.onlineinternshipin.controller;

import com.onlineinternshipin.utility.PerformanceCompletionCertificatePdfService;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class AdminPerformanceCertificateServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final Set<String> COMMENTS =
            new HashSet<String>(Arrays.asList("Good", "Excellent", "Average"));
    private static final Set<String> GRADES =
            new HashSet<String>(Arrays.asList("A", "B", "A+"));
    private static final Set<String> EMPLOYABILITY_OPTIONS = new HashSet<String>(Arrays.asList(
            "highlyRecommended", "recommended", "furtherTraining", "internshipCompleted"));

    private final PerformanceCompletionCertificatePdfService pdfService =
            new PerformanceCompletionCertificatePdfService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!isAdmin(request.getSession(false))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        request.getRequestDispatcher("/views/admin-performance-certificate.jsp").forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        if (!isAdmin(request.getSession(false))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        String studentName = required(request, "studentName", 100);
        String collegeName = required(request, "collegeName", 100);
        String branch = required(request, "branch", 100);
        String issueDate = required(request, "issueDate", 60);
        String[] criteria = {"attendance", "punctuality", "qualityOfWork", "communication"};
        int[] ratings = new int[criteria.length];
        String[] comments = new String[criteria.length];
        for (int i = 0; i < criteria.length; i++) {
            ratings[i] = parseRating(request.getParameter("rating_" + criteria[i]));
            comments[i] = required(request, "comment_" + criteria[i], 20);
            if (ratings[i] < 1 || ratings[i] > 5 || !COMMENTS.contains(comments[i])) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST,
                        "Select a rating from 1 to 5 and a valid comment for every evaluation area.");
                return;
            }
        }

        BigDecimal overallRating = parseOverallRating(request.getParameter("overallRating"));
        String grade = required(request, "grade", 2);
        String[] selectedOptions = request.getParameterValues("employability");
        Set<String> selectedEmployability = new HashSet<String>();
        if (selectedOptions != null) {
            selectedEmployability.addAll(Arrays.asList(selectedOptions));
        }
        if (studentName == null || collegeName == null || branch == null || issueDate == null
                || overallRating == null || grade == null || !GRADES.contains(grade)
                || !EMPLOYABILITY_OPTIONS.containsAll(selectedEmployability)) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST,
                    "Complete all certificate fields with valid ratings, grade, and employability selections.");
            return;
        }

        byte[] pdf = pdfService.generate(getServletContext(), studentName, collegeName, branch, issueDate,
                ratings, comments, overallRating, grade, selectedEmployability);
        String safeName = studentName.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition",
                "inline; filename=\"performance_completion_certificate_"
                        + (safeName.isEmpty() ? "student" : safeName) + ".pdf\"");
        response.setContentLength(pdf.length);
        response.getOutputStream().write(pdf);
    }

    private boolean isAdmin(HttpSession session) {
        return session != null && session.getAttribute("userId") != null
                && "ADMIN".equalsIgnoreCase(String.valueOf(session.getAttribute("userRole")));
    }

    private String required(HttpServletRequest request, String name, int maxLength) {
        String value = request.getParameter(name);
        if (value == null) return null;
        value = value.trim();
        return value.isEmpty() || value.length() > maxLength ? null : value;
    }

    private int parseRating(String value) {
        if (value == null) return -1;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private BigDecimal parseOverallRating(String value) {
        if (value == null || !value.matches("[0-5](?:\\.\\d)?")) return null;
        BigDecimal rating = new BigDecimal(value);
        return rating.compareTo(BigDecimal.ONE) >= 0
                && rating.compareTo(BigDecimal.valueOf(5)) <= 0 ? rating : null;
    }
}
