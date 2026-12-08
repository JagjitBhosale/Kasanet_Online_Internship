package com.onlineinternshipin.dao;

import com.onlineinternshipin.model.TestReportFilter;
import com.onlineinternshipin.model.TestReportRow;
import com.onlineinternshipin.model.TestReportSummary;
import com.onlineinternshipin.utility.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class TestReportDAO {
    private static final String FROM_AND_WHERE =
            " FROM test_attempts a JOIN test_series s ON s.id = a.test_series_id "
                    + "WHERE a.status IN ('SUBMITTED', 'TIMED_OUT') ";

    public List<TestReportRow> getReports(TestReportFilter filter) throws SQLException {
        Query query = buildQuery(filter);
        String sql = "SELECT a.id, a.student_name_snapshot, a.student_email_snapshot, "
                + "a.college_name_snapshot, s.title, a.submitted_at, a.questions_attempted, "
                + "a.total_questions, a.correct_answers, a.incorrect_answers, a.percentage, a.result_status"
                + FROM_AND_WHERE + query.where + " ORDER BY a.submitted_at DESC, a.id DESC LIMIT ? OFFSET ?";
        List<TestReportRow> reports = new ArrayList<>();
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = bindFilters(statement, query, 1);
            statement.setInt(index++, filter.getPageSize());
            statement.setLong(index, (long) (filter.getPage() - 1) * filter.getPageSize());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    reports.add(mapRow(rows));
                }
            }
        }
        return reports;
    }

    public List<TestReportRow> getReportsForExport(TestReportFilter filter) throws SQLException {
        Query query = buildQuery(filter);
        String sql = "SELECT a.id, a.student_name_snapshot, a.student_email_snapshot, "
                + "a.college_name_snapshot, s.title, a.submitted_at, a.questions_attempted, "
                + "a.total_questions, a.correct_answers, a.incorrect_answers, a.percentage, a.result_status"
                + FROM_AND_WHERE + query.where + " ORDER BY a.submitted_at DESC, a.id DESC";
        List<TestReportRow> reports = new ArrayList<>();
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindFilters(statement, query, 1);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    reports.add(mapRow(rows));
                }
            }
        }
        return reports;
    }

    public long getReportCount(TestReportFilter filter) throws SQLException {
        Query query = buildQuery(filter);
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*)" + FROM_AND_WHERE + query.where)) {
            bindFilters(statement, query, 1);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    public TestReportSummary getSummary(TestReportFilter filter) throws SQLException {
        Query query = buildQuery(filter);
        String sql = "SELECT COUNT(*) AS total, "
                + "COALESCE(SUM(CASE WHEN a.result_status = 'PASS' THEN 1 ELSE 0 END), 0) AS pass_count, "
                + "COALESCE(SUM(CASE WHEN a.result_status = 'FAIL' THEN 1 ELSE 0 END), 0) AS fail_count"
                + FROM_AND_WHERE + query.where;
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindFilters(statement, query, 1);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                TestReportSummary summary = new TestReportSummary();
                summary.setTotalReports(rows.getLong("total"));
                summary.setPassCount(rows.getLong("pass_count"));
                summary.setFailCount(rows.getLong("fail_count"));
                return summary;
            }
        }
    }

    private Query buildQuery(TestReportFilter filter) {
        Query query = new Query();
        if (filter.getSeriesId() != null && filter.getSeriesId() > 0) {
            query.where.append(" AND a.test_series_id = ?");
            query.parameters.add(filter.getSeriesId());
        }
        if (filter.getResultStatus() != null && !filter.getResultStatus().isEmpty()) {
            String result = filter.getResultStatus().trim().toUpperCase(java.util.Locale.ROOT);
            if (!"PASS".equals(result) && !"FAIL".equals(result)) {
                throw new IllegalArgumentException("Result status must be PASS or FAIL.");
            }
            query.where.append(" AND a.result_status = ?");
            query.parameters.add(result);
        }
        if (filter.getSearch() != null && !filter.getSearch().trim().isEmpty()) {
            String search = filter.getSearch().trim();
            if (search.length() > 200) {
                throw new IllegalArgumentException("Search text must be 200 characters or fewer.");
            }
            query.where.append(" AND (a.student_name_snapshot LIKE ? OR a.student_email_snapshot LIKE ? "
                    + "OR a.college_name_snapshot LIKE ?)");
            String pattern = "%" + search + "%";
            query.parameters.add(pattern);
            query.parameters.add(pattern);
            query.parameters.add(pattern);
        }
        if (filter.getFromDate() != null && !filter.getFromDate().trim().isEmpty()) {
            validateDate(filter.getFromDate());
            query.where.append(" AND a.submitted_at >= ?");
            query.parameters.add(filter.getFromDate().trim() + " 00:00:00");
        }
        if (filter.getToDate() != null && !filter.getToDate().trim().isEmpty()) {
            validateDate(filter.getToDate());
            query.where.append(" AND a.submitted_at < DATE_ADD(?, INTERVAL 1 DAY)");
            query.parameters.add(filter.getToDate().trim());
        }
        return query;
    }

    private int bindFilters(PreparedStatement statement, Query query, int startIndex)
            throws SQLException {
        int index = startIndex;
        for (Object value : query.parameters) {
            if (value instanceof Integer) {
                statement.setInt(index++, (Integer) value);
            } else {
                statement.setString(index++, String.valueOf(value));
            }
        }
        return index;
    }

    private void validateDate(String value) {
        try {
            java.time.LocalDate.parse(value.trim());
        } catch (java.time.format.DateTimeParseException ex) {
            throw new IllegalArgumentException("Report dates must use YYYY-MM-DD format.", ex);
        }
    }

    private TestReportRow mapRow(ResultSet rows) throws SQLException {
        TestReportRow report = new TestReportRow();
        report.setAttemptId(rows.getLong("id"));
        report.setStudentName(rows.getString("student_name_snapshot"));
        report.setStudentEmail(rows.getString("student_email_snapshot"));
        report.setCollegeName(rows.getString("college_name_snapshot"));
        report.setCertificationName(rows.getString("title"));
        report.setExaminationDate(rows.getTimestamp("submitted_at"));
        report.setQuestionsAttempted(rows.getInt("questions_attempted"));
        report.setTotalQuestions(rows.getInt("total_questions"));
        report.setCorrectAnswers(rows.getInt("correct_answers"));
        report.setIncorrectAnswers(rows.getInt("incorrect_answers"));
        report.setPercentage(rows.getBigDecimal("percentage"));
        report.setResultStatus(rows.getString("result_status"));
        return report;
    }

    private static final class Query {
        private final StringBuilder where = new StringBuilder();
        private final List<Object> parameters = new ArrayList<>();
    }
}
