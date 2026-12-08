package com.onlineinternshipin.controller;

import com.onlineinternshipin.dao.TestReportDAO;
import com.onlineinternshipin.dao.TestSeriesDAO;
import com.onlineinternshipin.model.TestReportFilter;
import com.onlineinternshipin.model.TestReportRow;
import com.onlineinternshipin.model.TestReportSummary;
import com.onlineinternshipin.model.TestSeries;
import com.onlineinternshipin.utility.SessionUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

public class AdminTestReportServlet extends HttpServlet {
    private static final Logger LOGGER = Logger.getLogger(AdminTestReportServlet.class.getName());
    private final TestReportDAO reportDAO = new TestReportDAO();
    private final TestSeriesDAO seriesDAO = new TestSeriesDAO();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!SessionUtil.requireAdmin(request, response)) {
            return;
        }
        try {
            TestReportFilter filter = readFilter(request);
            String format = request.getParameter("format");
            if ("csv".equalsIgnoreCase(format)) {
                exportCsv(filter, response);
                return;
            }
            if ("xlsx".equalsIgnoreCase(format)) {
                exportXlsx(filter, response);
                return;
            }
            if (format != null && !format.trim().isEmpty()) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unsupported report export format.");
                return;
            }

            List<TestSeries> seriesList = seriesDAO.getAllTestSeries();
            List<TestReportRow> rows = reportDAO.getReports(filter);
            TestReportSummary summary = reportDAO.getSummary(filter);
            long totalReports = summary.getTotalReports();
            int pageCount = (int) Math.max(1,
                    (totalReports + filter.getPageSize() - 1) / filter.getPageSize());
            request.setAttribute("seriesList", seriesList);
            request.setAttribute("reportRows", rows);
            request.setAttribute("totalReports", totalReports);
            request.setAttribute("passCount", summary.getPassCount());
            request.setAttribute("failCount", summary.getFailCount());
            request.setAttribute("filterSeriesId", filter.getSeriesId() == null ? 0 : filter.getSeriesId());
            request.setAttribute("filterResultStatus", filter.getResultStatus());
            request.setAttribute("searchQuery", filter.getSearch());
            request.setAttribute("fromDateFilter", filter.getFromDate());
            request.setAttribute("toDateFilter", filter.getToDate());
            request.setAttribute("currentPage", filter.getPage());
            request.setAttribute("pageCount", pageCount);
            request.setAttribute("pageSize", filter.getPageSize());
            request.setAttribute("csrfToken", SessionUtil.getOrCreateCsrfToken(request));
            request.getRequestDispatcher("/views/admin-test-reports.jsp").forward(request, response);
        } catch (IllegalArgumentException ex) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            LOGGER.log(Level.SEVERE, "Unable to load Admin Test Reports.", ex);
            if (request.getParameter("format") != null) {
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                        "The report export could not be generated.");
                return;
            }
            request.setAttribute("loadError", "Test reports could not be loaded. Please try again later.");
            request.setAttribute("reportRows", new ArrayList<TestReportRow>());
            request.setAttribute("seriesList", new ArrayList<TestSeries>());
            request.setAttribute("csrfToken", SessionUtil.getOrCreateCsrfToken(request));
            request.getRequestDispatcher("/views/admin-test-reports.jsp").forward(request, response);
        }
    }

    private TestReportFilter readFilter(HttpServletRequest request) {
        TestReportFilter filter = new TestReportFilter();
        String seriesId = request.getParameter("seriesId");
        if (seriesId != null && !seriesId.trim().isEmpty() && !"0".equals(seriesId.trim())) {
            int parsed = parsePositiveInt(seriesId, "Certification");
            filter.setSeriesId(parsed);
        }
        String status = request.getParameter("resultStatus");
        filter.setResultStatus(status == null ? "" : status.trim().toUpperCase(Locale.ROOT));
        String search = request.getParameter("search");
        filter.setSearch(search == null ? "" : search.trim());
        filter.setFromDate(emptyToNull(request.getParameter("fromDate")));
        filter.setToDate(emptyToNull(request.getParameter("toDate")));
        filter.setPage(parsePositiveInt(request.getParameter("page"), "Page", 1));
        filter.setPageSize(parsePositiveInt(request.getParameter("pageSize"), "Page size", 100));
        return filter;
    }

    private void exportCsv(TestReportFilter filter, HttpServletResponse response)
            throws SQLException, IOException {
        List<TestReportRow> rows = reportDAO.getReportsForExport(filter);
        response.setContentType("text/csv");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"Student_Test_Reports.csv\"");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Cache-Control", "private, no-store");
        java.io.PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writeCsvRow(writer, reportHeaders());
        for (TestReportRow row : rows) {
            writeCsvRow(writer, reportValues(row));
        }
        writer.flush();
    }

    private void exportXlsx(TestReportFilter filter, HttpServletResponse response)
            throws SQLException, IOException {
        List<TestReportRow> rows = reportDAO.getReportsForExport(filter);
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"Student_Test_Reports.xlsx\"");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Cache-Control", "private, no-store");
        SXSSFWorkbook workbook = new SXSSFWorkbook(100);
        try {
            Sheet sheet = workbook.createSheet("Test Reports");
            Row header = sheet.createRow(0);
            List<String> headers = reportHeaders();
            for (int i = 0; i < headers.size(); i++) {
                header.createCell(i).setCellValue(headers.get(i));
            }
            int rowNumber = 1;
            for (TestReportRow report : rows) {
                Row row = sheet.createRow(rowNumber++);
                List<String> values = reportValues(report);
                for (int i = 0; i < values.size(); i++) {
                    row.createCell(i).setCellValue(spreadsheetSafe(values.get(i)));
                }
            }
            workbook.write(response.getOutputStream());
        } finally {
            workbook.close();
            workbook.dispose();
        }
    }

    private List<String> reportHeaders() {
        List<String> headers = new ArrayList<>();
        headers.add("Student Name");
        headers.add("Student Email");
        headers.add("College Name");
        headers.add("Certification");
        headers.add("Examination Date");
        headers.add("Questions Attempted");
        headers.add("Total Questions");
        headers.add("Correct Answers");
        headers.add("Incorrect Answers");
        headers.add("Percentage");
        headers.add("PASS / FAIL");
        return headers;
    }

    private List<String> reportValues(TestReportRow report) {
        List<String> values = new ArrayList<>();
        values.add(report.getStudentName());
        values.add(report.getStudentEmail());
        values.add(report.getCollegeName());
        values.add(report.getCertificationName());
        Date date = report.getExaminationDate();
        values.add(date == null ? "" : new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(date));
        values.add(String.valueOf(report.getQuestionsAttempted()));
        values.add(String.valueOf(report.getTotalQuestions()));
        values.add(String.valueOf(report.getCorrectAnswers()));
        values.add(String.valueOf(report.getIncorrectAnswers()));
        values.add(report.getPercentage() == null ? "0.00" : report.getPercentage().toPlainString());
        values.add(report.getResultStatus());
        return values;
    }

    private void writeCsvRow(java.io.PrintWriter writer, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(csvCell(values.get(i)));
        }
        writer.write("\r\n");
    }

    private String csvCell(String value) {
        String safe = spreadsheetSafe(value);
        if (safe == null) {
            safe = "";
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private String spreadsheetSafe(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0) {
            return "'" + value;
        }
        return value;
    }

    private int parsePositiveInt(String value, String label) {
        return parsePositiveInt(value, label, 0);
    }

    private int parsePositiveInt(String value, String label, int fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(label + " must be a positive number.", ex);
        }
        throw new IllegalArgumentException(label + " must be a positive number.");
    }

    private String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}
