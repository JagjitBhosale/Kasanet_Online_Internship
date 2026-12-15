package com.onlineinternshipin.dao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.onlineinternshipin.model.TestAttempt;
import com.onlineinternshipin.model.TestAttemptQuestion;
import com.onlineinternshipin.model.TestAttemptSaveResult;
import com.onlineinternshipin.model.TestMediaAsset;
import com.onlineinternshipin.model.TestQuestion;
import com.onlineinternshipin.model.TestSeries;
import com.onlineinternshipin.utility.DBConnection;
import com.onlineinternshipin.utility.TestQuestionData;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

public class TestAttemptDAO {
    private static final Logger LOGGER = Logger.getLogger(TestAttemptDAO.class.getName());
    private static final Gson GSON = new Gson();
    private static final SecureRandom RANDOM = new SecureRandom();

    public long startAttempt(int studentId, int seriesId) throws SQLException {
        if (studentId <= 0 || seriesId <= 0) {
            throw new IllegalArgumentException("A valid student and test series are required.");
        }
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                TestSeries series = lockPublishedSeries(connection, seriesId);
                ActiveAttempt active = findActiveAttempt(connection, studentId, seriesId);
                if (active != null && !active.expired) {
                    connection.commit();
                    return active.attemptId;
                }
                if (active != null) {
                    finalizeAttempt(connection, active.attemptId, true);
                }

                StudentSnapshot student = readStudent(connection, studentId);
                List<BankQuestion> questions = loadValidBankQuestions(connection, seriesId);
                int questionsPerExam = series.getQuestionsPerExam();
                if (questions.size() < questionsPerExam) {
                    throw new IllegalArgumentException("This certification requires at least "
                            + questionsPerExam + " valid active questions.");
                }
                Collections.shuffle(questions, RANDOM);
                List<BankQuestion> selected = new ArrayList<>(
                        questions.subList(0, questionsPerExam));
                BigDecimal maxMarks = BigDecimal.ZERO;
                for (BankQuestion question : selected) {
                    maxMarks = maxMarks.add(question.question.getPoints() == null
                            ? BigDecimal.ONE : question.question.getPoints());
                }
                long attemptId = insertAttempt(connection, studentId, series, student, maxMarks);
                for (int i = 0; i < selected.size(); i++) {
                    insertQuestionSnapshot(connection, attemptId, i + 1, selected.get(i));
                }
                connection.commit();
                return attemptId;
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    public TestAttempt getAttempt(int studentId, long attemptId) throws SQLException {
        String sql = "SELECT a.*, s.title AS series_title, s.short_name AS series_short_name, "
                + "GREATEST(TIMESTAMPDIFF(SECOND, NOW(), a.deadline_at), 0) AS remaining_seconds, "
                + "(a.deadline_at > NOW() AND TIMESTAMPDIFF(SECOND, NOW(), a.deadline_at) = 0) AS under_one_second "
                + "FROM test_attempts a JOIN test_series s ON s.id = a.test_series_id "
                + "WHERE a.id = ? AND a.student_id = ?";
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, attemptId);
            statement.setInt(2, studentId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                TestAttempt attempt = mapAttempt(rows);
                if (rows.getBoolean("under_one_second")) {
                    attempt.setRemainingSeconds(1);
                }
                return attempt;
            }
        }
    }

    public List<TestAttemptQuestion> getAttemptQuestionsForRunner(long attemptId, int studentId)
            throws SQLException {
        String sql = "SELECT q.id, q.question_order, q.question_type_snapshot, q.question_text_snapshot, "
                + "q.question_data_snapshot, q.response_snapshot, q.marked_for_review "
                + "FROM test_attempt_questions q JOIN test_attempts a ON a.id = q.attempt_id "
                + "WHERE q.attempt_id = ? AND a.student_id = ? ORDER BY q.question_order";
        Map<Long, TestAttemptQuestion> questions = new java.util.LinkedHashMap<>();
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, attemptId);
            statement.setInt(2, studentId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    TestAttemptQuestion question = mapAttemptQuestion(rows, false);
                    questions.put(question.getAttemptQuestionId(), question);
                }
            }
            loadAttemptMedia(connection, attemptId, questions);
        }
        return new ArrayList<>(questions.values());
    }

    public TestAttemptSaveResult saveAnswer(int studentId, long attemptId, int questionOrder,
                                            String responseJson, boolean markedForReview,
                                            boolean clearAnswer) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                AttemptLock lock = lockAttempt(connection, attemptId, studentId);
                if (!"IN_PROGRESS".equals(lock.status)) {
                    throw new IllegalArgumentException("This examination has already been submitted.");
                }
                if (lock.expired) {
                    finalizeAttempt(connection, attemptId, true);
                    TestAttemptSaveResult timedOut = saveCounts(connection, attemptId, 0, true);
                    connection.commit();
                    return timedOut;
                }
                AttemptQuestionShape shape = getAttemptQuestionShape(connection, attemptId, questionOrder);
                if (shape == null) {
                    throw new IllegalArgumentException("The selected question does not belong to this examination.");
                }
                boolean shouldClearAnswer = clearAnswer
                        || responseJson == null || responseJson.trim().isEmpty();
                String normalizedResponse = null;
                if (!shouldClearAnswer) {
                    List<String> responseErrors = TestQuestionData.validateResponse(
                            shape.questionType, shape.questionDataJson, responseJson);
                    if (!responseErrors.isEmpty()) {
                        throw new IllegalArgumentException(String.join(" ", responseErrors));
                    }
                    normalizedResponse = normalizeResponse(shape.questionType,
                            shape.questionDataJson, responseJson);
                }
                String sql = shouldClearAnswer
                        ? "UPDATE test_attempt_questions SET response_snapshot = NULL, marked_for_review = ? "
                            + "WHERE attempt_id = ? AND question_order = ?"
                        : "UPDATE test_attempt_questions SET response_snapshot = COALESCE(?, response_snapshot), "
                            + "marked_for_review = ? WHERE attempt_id = ? AND question_order = ?";
                try (PreparedStatement update = connection.prepareStatement(sql)) {
                    int index = 1;
                    if (!shouldClearAnswer) {
                        update.setString(index++, normalizedResponse);
                    }
                    update.setBoolean(index++, markedForReview);
                    update.setLong(index++, attemptId);
                    update.setInt(index, questionOrder);
                    if (update.executeUpdate() != 1) {
                        throw new IllegalArgumentException("The selected question could not be saved.");
                    }
                }
                TestAttemptSaveResult result = saveCounts(connection, attemptId, lock.remainingSeconds, false);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    public TestAttempt submitAttempt(int studentId, long attemptId, int questionOrder,
                                     String responseJson, boolean markedForReview,
                                     boolean timeoutRequest) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                AttemptLock lock = lockAttempt(connection, attemptId, studentId);
                if (!"IN_PROGRESS".equals(lock.status)) {
                    connection.commit();
                    return getAttempt(studentId, attemptId);
                }
                if (timeoutRequest && !lock.expired) {
                    throw new AttemptNotExpiredException(lock.remainingSeconds);
                }
                if (!lock.expired && questionOrder > 0) {
                    AttemptQuestionShape shape = getAttemptQuestionShape(connection, attemptId, questionOrder);
                    if (shape == null) {
                        throw new IllegalArgumentException("The selected question does not belong to this examination.");
                    }
                    if (responseJson == null || responseJson.trim().isEmpty()) {
                        try (PreparedStatement update = connection.prepareStatement(
                                "UPDATE test_attempt_questions SET response_snapshot = NULL, marked_for_review = ? "
                                        + "WHERE attempt_id = ? AND question_order = ?")) {
                            update.setBoolean(1, markedForReview);
                            update.setLong(2, attemptId);
                            update.setInt(3, questionOrder);
                            update.executeUpdate();
                        }
                    } else {
                        List<String> errors = TestQuestionData.validateResponse(
                                shape.questionType, shape.questionDataJson, responseJson);
                        if (!errors.isEmpty()) {
                            throw new IllegalArgumentException(String.join(" ", errors));
                        }
                        try (PreparedStatement update = connection.prepareStatement(
                                "UPDATE test_attempt_questions SET response_snapshot = ?, marked_for_review = ? "
                                        + "WHERE attempt_id = ? AND question_order = ?")) {
                            update.setString(1,
                                    normalizeResponse(shape.questionType, shape.questionDataJson, responseJson));
                            update.setBoolean(2, markedForReview);
                            update.setLong(3, attemptId);
                            update.setInt(4, questionOrder);
                            if (update.executeUpdate() != 1) {
                                throw new IllegalArgumentException("The current answer could not be saved.");
                            }
                        }
                    }
                }
                finalizeAttempt(connection, attemptId, lock.expired);
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
        return getAttempt(studentId, attemptId);
    }

    public List<TestAttempt> getAttemptHistory(int studentId) throws SQLException {
        String sql = "SELECT a.*, s.title AS series_title, s.short_name AS series_short_name, 0 AS remaining_seconds "
                + "FROM test_attempts a JOIN test_series s ON s.id = a.test_series_id "
                + "WHERE a.student_id = ? AND a.status IN ('SUBMITTED', 'TIMED_OUT') "
                + "ORDER BY a.submitted_at DESC, a.id DESC";
        List<TestAttempt> result = new ArrayList<>();
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, studentId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    result.add(mapAttempt(rows));
                }
            }
        }
        Map<Integer, Integer> attemptsBySeries = new HashMap<>();
        for (TestAttempt attempt : result) {
            attemptsBySeries.put(attempt.getTestSeriesId(),
                    attemptsBySeries.getOrDefault(attempt.getTestSeriesId(), 0) + 1);
        }
        Map<Integer, Integer> seenBySeries = new HashMap<>();
        for (TestAttempt attempt : result) {
            int seriesId = attempt.getTestSeriesId();
            int seen = seenBySeries.getOrDefault(seriesId, 0);
            int total = attemptsBySeries.get(seriesId);
            attempt.setAttemptNumber(total - seen);
            attempt.setSeriesAttemptCount(total);
            seenBySeries.put(seriesId, seen + 1);
        }
        return result;
    }

    public Map<Integer, TestAttempt> getInProgressBySeries(int studentId) throws SQLException {
        String sql = "SELECT a.*, s.title AS series_title, s.short_name AS series_short_name, "
                + "GREATEST(TIMESTAMPDIFF(SECOND, NOW(), a.deadline_at), 0) AS remaining_seconds, "
                + "(a.deadline_at > NOW() AND TIMESTAMPDIFF(SECOND, NOW(), a.deadline_at) = 0) AS under_one_second "
                + "FROM test_attempts a JOIN test_series s ON s.id = a.test_series_id "
                + "WHERE a.student_id = ? AND a.status = 'IN_PROGRESS' ORDER BY a.started_at DESC";
        Map<Integer, TestAttempt> result = new HashMap<>();
        List<Long> expired = new ArrayList<>();
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, studentId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    TestAttempt attempt = mapAttempt(rows);
                    if (rows.getBoolean("under_one_second")) {
                        attempt.setRemainingSeconds(1);
                    }
                    if (attempt.getRemainingSeconds() == 0) {
                        expired.add(attempt.getAttemptId());
                    } else {
                        result.putIfAbsent(attempt.getTestSeriesId(), attempt);
                    }
                }
            }
        }
        for (Long attemptId : expired) {
            submitAttempt(studentId, attemptId, 0, null, false, true);
        }
        return result;
    }

    public List<TestAttemptQuestion> getSubmittedAttemptAnswersForReview(long attemptId, int studentId)
            throws SQLException {
        String sql = "SELECT q.id, q.question_order, q.question_type_snapshot, q.question_text_snapshot, "
                + "q.question_data_snapshot, q.response_snapshot, q.marked_for_review, q.is_correct, "
                + "q.earned_marks, k.answer_key_snapshot "
                + "FROM test_attempt_questions q JOIN test_attempts a ON a.id = q.attempt_id "
                + "JOIN test_attempt_question_keys k ON k.attempt_question_id = q.id "
                + "WHERE q.attempt_id = ? AND a.student_id = ? "
                + "AND a.status IN ('SUBMITTED', 'TIMED_OUT') ORDER BY q.question_order";
        Map<Long, TestAttemptQuestion> questions = new java.util.LinkedHashMap<>();
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, attemptId);
            statement.setInt(2, studentId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    TestAttemptQuestion question = mapAttemptQuestion(rows, true);
                    String answerKey = rows.getString("answer_key_snapshot");
                    question.setCorrectAnswerDisplayItems(TestQuestionData.formatAnswerItems(
                            question.getQuestionType(), question.getQuestionDataJson(), answerKey));
                    question.setAnswerDisplayItems(TestQuestionData.formatAnswerItems(
                            question.getQuestionType(), question.getQuestionDataJson(),
                            question.getResponseJson()));
                    question.setCorrectAnswerDisplay(TestQuestionData.formatAnswer(
                            question.getQuestionType(), question.getQuestionDataJson(), answerKey));
                    question.setAnswerDisplay(TestQuestionData.formatAnswer(
                            question.getQuestionType(), question.getQuestionDataJson(),
                            question.getResponseJson()));
                    questions.put(question.getAttemptQuestionId(), question);
                }
            }
            loadAttemptMedia(connection, attemptId, questions);
        }
        return new ArrayList<>(questions.values());
    }

    public static class AttemptNotExpiredException extends IllegalArgumentException {
        private final long remainingSeconds;

        public AttemptNotExpiredException(long remainingSeconds) {
            super("The examination deadline has not yet been reached.");
            this.remainingSeconds = remainingSeconds;
        }

        public long getRemainingSeconds() {
            return remainingSeconds;
        }
    }

    private TestSeries lockPublishedSeries(Connection connection, int seriesId) throws SQLException {
        String sql = "SELECT id, code, title, short_name, description, passing_percentage, "
                + "questions_per_exam, is_published "
                + "FROM test_series WHERE id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, seriesId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("The selected test series does not exist.");
                }
                if (!rows.getBoolean("is_published")) {
                    throw new IllegalArgumentException("This test series is not currently available.");
                }
                TestSeries series = new TestSeries();
                series.setTestSeriesId(rows.getInt("id"));
                series.setCode(rows.getString("code"));
                series.setTitle(rows.getString("title"));
                series.setShortName(rows.getString("short_name"));
                series.setDescription(rows.getString("description"));
                series.setPassingPercentage(rows.getBigDecimal("passing_percentage"));
                series.setQuestionsPerExam(rows.getInt("questions_per_exam"));
                series.setPublished(true);
                return series;
            }
        }
    }

    private ActiveAttempt findActiveAttempt(Connection connection, int studentId, int seriesId)
            throws SQLException {
        String sql = "SELECT id, deadline_at <= NOW() AS expired FROM test_attempts "
                + "WHERE student_id = ? AND test_series_id = ? AND status = 'IN_PROGRESS' "
                + "ORDER BY id DESC LIMIT 1 FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, studentId);
            statement.setInt(2, seriesId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                ActiveAttempt attempt = new ActiveAttempt();
                attempt.attemptId = rows.getLong("id");
                attempt.expired = rows.getBoolean("expired");
                return attempt;
            }
        }
    }

    private StudentSnapshot readStudent(Connection connection, int studentId) throws SQLException {
        String sql = "SELECT id, fname, lname, email, gradcollegename FROM student WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, studentId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("Student account could not be found.");
                }
                StudentSnapshot snapshot = new StudentSnapshot();
                String firstName = rows.getString("fname");
                String lastName = rows.getString("lname");
                snapshot.name = ((firstName == null ? "" : firstName.trim()) + " "
                        + (lastName == null ? "" : lastName.trim())).trim();
                if (snapshot.name.isEmpty()) {
                    snapshot.name = rows.getString("email");
                }
                snapshot.email = rows.getString("email");
                snapshot.collegeName = rows.getString("gradcollegename");
                return snapshot;
            }
        }
    }

    private List<BankQuestion> loadValidBankQuestions(Connection connection, int seriesId)
            throws SQLException {
        String sql = "SELECT q.id, q.test_series_id, q.question_type, q.question_text, q.question_data, "
                + "q.points, q.is_active, k.answer_key, "
                + "(SELECT COUNT(*) FROM test_question_media m WHERE m.question_id = q.id) AS media_count "
                + "FROM test_questions q LEFT JOIN test_question_answer_keys k ON k.question_id = q.id "
                + "WHERE q.test_series_id = ? AND q.is_active = 1";
        List<BankQuestion> valid = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, seriesId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    TestQuestion question = new TestQuestion();
                    question.setQuestionId(rows.getInt("id"));
                    question.setTestSeriesId(rows.getInt("test_series_id"));
                    question.setQuestionType(rows.getString("question_type"));
                    question.setQuestionText(rows.getString("question_text"));
                    question.setQuestionDataJson(rows.getString("question_data"));
                    question.setAnswerKeyJson(rows.getString("answer_key"));
                    question.setPoints(rows.getBigDecimal("points"));
                    question.setActive(rows.getBoolean("is_active"));
                    if (question.getQuestionText() == null || question.getQuestionText().trim().isEmpty()
                            || !TestQuestionData.validate(question.getQuestionType(),
                            question.getQuestionDataJson(), question.getAnswerKeyJson(),
                            rows.getInt("media_count")).isEmpty()) {
                        continue;
                    }
                    valid.add(new BankQuestion(question, question.getAnswerKeyJson()));
                }
            }
        }
        return valid;
    }

    private long insertAttempt(Connection connection, int studentId, TestSeries series,
                               StudentSnapshot student, BigDecimal maxMarks) throws SQLException {
        int durationSeconds = series.getDurationSeconds();
        String sql = "INSERT INTO test_attempts "
                + "(student_id, test_series_id, student_name_snapshot, student_email_snapshot, "
                + "college_name_snapshot, total_questions, questions_unanswered, max_marks, "
                + "passing_percentage_snapshot, status, duration_seconds, started_at, deadline_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'IN_PROGRESS', ?, NOW(), "
                + "DATE_ADD(NOW(), INTERVAL ? SECOND))";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, studentId);
            statement.setInt(2, series.getTestSeriesId());
            statement.setString(3, student.name);
            statement.setString(4, student.email);
            statement.setString(5, student.collegeName);
            statement.setInt(6, series.getQuestionsPerExam());
            statement.setInt(7, series.getQuestionsPerExam());
            statement.setBigDecimal(8, maxMarks);
            statement.setBigDecimal(9, series.getPassingPercentage());
            statement.setInt(10, durationSeconds);
            statement.setInt(11, durationSeconds);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The database did not return an attempt id.");
                }
                return keys.getLong(1);
            }
        }
    }

    private void insertQuestionSnapshot(Connection connection, long attemptId, int order,
                                        BankQuestion bank) throws SQLException {
        JsonObject snapshot = TestQuestionData.parseObject(bank.question.getQuestionDataJson(), "Question data");
        snapshot.addProperty("_pointsSnapshot", bank.question.getPoints() == null
                ? BigDecimal.ONE.toPlainString() : bank.question.getPoints().toPlainString());
        String sql = "INSERT INTO test_attempt_questions "
                + "(attempt_id, question_id, question_order, question_type_snapshot, "
                + "question_text_snapshot, question_data_snapshot) VALUES (?, ?, ?, ?, ?, ?)";
        long attemptQuestionId;
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, attemptId);
            statement.setInt(2, bank.question.getQuestionId());
            statement.setInt(3, order);
            statement.setString(4, bank.question.getQuestionType());
            statement.setString(5, bank.question.getQuestionText());
            statement.setString(6, GSON.toJson(snapshot));
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The database did not return an attempt-question id.");
                }
                attemptQuestionId = keys.getLong(1);
            }
        }
        try (PreparedStatement key = connection.prepareStatement(
                "INSERT INTO test_attempt_question_keys (attempt_question_id, answer_key_snapshot) VALUES (?, ?)")) {
            key.setLong(1, attemptQuestionId);
            key.setString(2, bank.answerKeyJson);
            key.executeUpdate();
        }
        String mediaSql = "SELECT m.media_role, m.display_order, m.media_asset_id "
                + "FROM test_question_media m WHERE m.question_id = ? ORDER BY m.display_order";
        try (PreparedStatement mediaRows = connection.prepareStatement(mediaSql)) {
            mediaRows.setInt(1, bank.question.getQuestionId());
            try (ResultSet media = mediaRows.executeQuery();
                 PreparedStatement insert = connection.prepareStatement(
                         "INSERT INTO test_attempt_question_media "
                                 + "(attempt_question_id, media_role, display_order, media_asset_id) "
                                 + "VALUES (?, ?, ?, ?)")) {
                while (media.next()) {
                    insert.setLong(1, attemptQuestionId);
                    insert.setString(2, media.getString("media_role"));
                    insert.setInt(3, media.getInt("display_order"));
                    insert.setLong(4, media.getLong("media_asset_id"));
                    insert.executeUpdate();
                }
            }
        }
    }

    private AttemptLock lockAttempt(Connection connection, long attemptId, int studentId)
            throws SQLException {
        String sql = "SELECT student_id, status, deadline_at <= NOW() AS expired, "
                + "GREATEST(TIMESTAMPDIFF(SECOND, NOW(), deadline_at), 0) AS remaining_seconds, "
                + "(deadline_at > NOW() AND TIMESTAMPDIFF(SECOND, NOW(), deadline_at) = 0) AS under_one_second "
                + "FROM test_attempts WHERE id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, attemptId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next() || rows.getInt("student_id") != studentId) {
                    throw new IllegalArgumentException("Examination attempt was not found for this student.");
                }
                AttemptLock lock = new AttemptLock();
                lock.status = rows.getString("status");
                lock.expired = rows.getBoolean("expired");
                lock.remainingSeconds = rows.getLong("remaining_seconds");
                if (rows.getBoolean("under_one_second")) {
                    lock.remainingSeconds = 1;
                }
                return lock;
            }
        }
    }

    private AttemptQuestionShape getAttemptQuestionShape(Connection connection, long attemptId,
                                                         int questionOrder) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT question_type_snapshot, question_data_snapshot FROM test_attempt_questions "
                        + "WHERE attempt_id = ? AND question_order = ?")) {
            statement.setLong(1, attemptId);
            statement.setInt(2, questionOrder);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                AttemptQuestionShape shape = new AttemptQuestionShape();
                shape.questionType = rows.getString("question_type_snapshot");
                shape.questionDataJson = TestQuestionData.forStudent(
                        rows.getString("question_data_snapshot"));
                return shape;
            }
        }
    }

    private String normalizeResponse(String questionType, String questionDataJson, String responseJson) {
        JsonObject data = TestQuestionData.parseObject(questionDataJson, "Question data");
        JsonObject response = TestQuestionData.parseObject(responseJson, "Response");
        String effectiveType = questionType;
        if ("IMAGE_BASED".equalsIgnoreCase(questionType)) {
            effectiveType = data.get("responseType").getAsString();
        }
        JsonObject normalized = new JsonObject();
        switch (effectiveType.toUpperCase(java.util.Locale.ROOT)) {
            case "SINGLE_MCQ":
            case "MULTI_MCQ":
                normalized.add("selectedOptionIds", response.getAsJsonArray("selectedOptionIds"));
                break;
            case "YES_NO":
            case "TRUE_FALSE":
                if (response.has("answers")) {
                    JsonObject answers = new JsonObject();
                    for (Map.Entry<String, JsonElement> entry : response.getAsJsonObject("answers").entrySet()) {
                        answers.addProperty(entry.getKey(),
                                entry.getValue().getAsString().toUpperCase(java.util.Locale.ROOT));
                    }
                    normalized.add("answers", answers);
                } else {
                    normalized.addProperty("answer",
                            response.get("answer").getAsString().toUpperCase(java.util.Locale.ROOT));
                }
                break;
            case "MATCH":
                normalized.add("matches", response.getAsJsonObject("matches"));
                break;
            case "DROPDOWN":
                normalized.add("selections", response.getAsJsonObject("selections"));
                break;
            case "SENTENCE_COMPLETION":
                normalized.add("answers", response.getAsJsonObject("answers"));
                break;
            default:
                throw new IllegalArgumentException("Unsupported response type.");
        }
        return GSON.toJson(normalized);
    }

    private void finalizeAttempt(Connection connection, long attemptId, boolean timedOut)
            throws SQLException {
        String currentStatus;
        try (PreparedStatement attempt = connection.prepareStatement(
                "SELECT status, deadline_at <= NOW() AS expired, max_marks, passing_percentage_snapshot "
                        + "FROM test_attempts WHERE id = ? FOR UPDATE")) {
            attempt.setLong(1, attemptId);
            try (ResultSet rows = attempt.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("Examination attempt no longer exists.");
                }
                currentStatus = rows.getString("status");
                if (!"IN_PROGRESS".equals(currentStatus)) {
                    return;
                }
                timedOut = timedOut || rows.getBoolean("expired");
            }
        }

        int attempted = 0;
        int correct = 0;
        BigDecimal totalMarks = BigDecimal.ZERO;
        String sql = "SELECT q.id, q.question_type_snapshot, q.question_data_snapshot, "
                + "q.response_snapshot, k.answer_key_snapshot FROM test_attempt_questions q "
                + "JOIN test_attempt_question_keys k ON k.attempt_question_id = q.id "
                + "WHERE q.attempt_id = ? ORDER BY q.question_order";
        try (PreparedStatement questions = connection.prepareStatement(sql)) {
            questions.setLong(1, attemptId);
            try (ResultSet rows = questions.executeQuery();
                 PreparedStatement update = connection.prepareStatement(
                         "UPDATE test_attempt_questions SET is_correct = ?, earned_marks = ? WHERE id = ?")) {
                while (rows.next()) {
                    String response = rows.getString("response_snapshot");
                    boolean answered = response != null && !response.trim().isEmpty();
                    Boolean isCorrect = null;
                    BigDecimal earned = BigDecimal.ZERO;
                    if (answered) {
                        attempted++;
                        String type = rows.getString("question_type_snapshot");
                        String questionData = TestQuestionData.forStudent(
                                rows.getString("question_data_snapshot"));
                        BigDecimal fraction = TestQuestionData.scoreFraction(type, questionData,
                                rows.getString("answer_key_snapshot"), response);
                        isCorrect = fraction.compareTo(BigDecimal.ONE) == 0;
                        JsonObject storedData = TestQuestionData.parseObject(
                                rows.getString("question_data_snapshot"), "Question data");
                        JsonElement marks = storedData.get("_pointsSnapshot");
                        BigDecimal questionMarks = marks == null
                                ? BigDecimal.ONE : new BigDecimal(marks.getAsString());
                        earned = questionMarks.multiply(fraction).setScale(4, RoundingMode.HALF_UP);
                        totalMarks = totalMarks.add(earned);
                        if (isCorrect) {
                            correct++;
                        }
                    }
                    update.setObject(1, isCorrect);
                    update.setBigDecimal(2, earned);
                    update.setLong(3, rows.getLong("id"));
                    update.executeUpdate();
                }
            }
        }

        int totalQuestions;
        BigDecimal maxMarks;
        BigDecimal passingPercentage;
        try (PreparedStatement attempt = connection.prepareStatement(
                "SELECT total_questions, max_marks, passing_percentage_snapshot "
                        + "FROM test_attempts WHERE id = ?")) {
            attempt.setLong(1, attemptId);
            try (ResultSet rows = attempt.executeQuery()) {
                rows.next();
                totalQuestions = rows.getInt("total_questions");
                maxMarks = rows.getBigDecimal("max_marks");
                passingPercentage = rows.getBigDecimal("passing_percentage_snapshot");
            }
        }
        int incorrect = attempted - correct;
        int unanswered = totalQuestions - attempted;
        BigDecimal percentage = maxMarks == null || maxMarks.compareTo(BigDecimal.ZERO) <= 0
                ? BigDecimal.ZERO
                : totalMarks.multiply(new BigDecimal("100")).divide(maxMarks, 2, RoundingMode.HALF_UP);
        String resultStatus = percentage.compareTo(passingPercentage) >= 0 ? "PASS" : "FAIL";
        String status = timedOut ? "TIMED_OUT" : "SUBMITTED";
        String updateSql = "UPDATE test_attempts SET questions_attempted = ?, questions_unanswered = ?, "
                + "correct_answers = ?, incorrect_answers = ?, total_marks = ?, percentage = ?, "
                + "result_status = ?, status = ?, submitted_at = NOW() "
                + "WHERE id = ? AND status = 'IN_PROGRESS'";
        try (PreparedStatement update = connection.prepareStatement(updateSql)) {
            update.setInt(1, attempted);
            update.setInt(2, unanswered);
            update.setInt(3, correct);
            update.setInt(4, incorrect);
            update.setBigDecimal(5, totalMarks);
            update.setBigDecimal(6, percentage);
            update.setString(7, resultStatus);
            update.setString(8, status);
            update.setLong(9, attemptId);
            if (update.executeUpdate() != 1) {
                throw new SQLException("The examination result could not be finalized.");
            }
        }
    }

    private TestAttemptSaveResult saveCounts(Connection connection, long attemptId,
                                             long remainingSeconds, boolean timedOut) throws SQLException {
        String sql = "SELECT COUNT(CASE WHEN response_snapshot IS NOT NULL THEN 1 END) AS attempted, "
                + "COUNT(CASE WHEN marked_for_review = 1 THEN 1 END) AS review_count, "
                + "COUNT(*) AS total FROM test_attempt_questions WHERE attempt_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, attemptId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                TestAttemptSaveResult result = new TestAttemptSaveResult();
                result.setAttemptedCount(rows.getInt("attempted"));
                result.setNotAttemptedCount(rows.getInt("total") - rows.getInt("attempted"));
                result.setReviewCount(rows.getInt("review_count"));
                result.setRemainingSeconds(remainingSeconds);
                result.setTimedOut(timedOut);
                return result;
            }
        }
    }

    private TestAttempt mapAttempt(ResultSet rows) throws SQLException {
        TestAttempt attempt = new TestAttempt();
        attempt.setAttemptId(rows.getLong("id"));
        attempt.setStudentId(rows.getInt("student_id"));
        attempt.setTestSeriesId(rows.getInt("test_series_id"));
        attempt.setStudentName(rows.getString("student_name_snapshot"));
        attempt.setStudentEmail(rows.getString("student_email_snapshot"));
        attempt.setCollegeName(rows.getString("college_name_snapshot"));
        attempt.setTestSeriesTitle(rows.getString("series_title"));
        attempt.setTestSeriesShortName(rows.getString("series_short_name"));
        attempt.setStatus(rows.getString("status"));
        attempt.setTotalQuestions(rows.getInt("total_questions"));
        attempt.setQuestionsAttempted(rows.getInt("questions_attempted"));
        attempt.setQuestionsUnanswered(rows.getInt("questions_unanswered"));
        attempt.setCorrectAnswers(rows.getInt("correct_answers"));
        attempt.setIncorrectAnswers(rows.getInt("incorrect_answers"));
        attempt.setTotalMarks(rows.getBigDecimal("total_marks"));
        attempt.setMaxMarks(rows.getBigDecimal("max_marks"));
        attempt.setPassingPercentage(rows.getBigDecimal("passing_percentage_snapshot"));
        attempt.setPercentage(rows.getBigDecimal("percentage"));
        attempt.setResultStatus(rows.getString("result_status"));
        attempt.setStartedAt(rows.getTimestamp("started_at"));
        attempt.setDeadlineAt(rows.getTimestamp("deadline_at"));
        attempt.setSubmittedAt(rows.getTimestamp("submitted_at"));
        attempt.setRemainingSeconds(rows.getLong("remaining_seconds"));
        return attempt;
    }

    private TestAttemptQuestion mapAttemptQuestion(ResultSet rows, boolean includeGrade)
            throws SQLException {
        TestAttemptQuestion question = new TestAttemptQuestion();
        question.setAttemptQuestionId(rows.getLong("id"));
        question.setQuestionOrder(rows.getInt("question_order"));
        question.setQuestionType(rows.getString("question_type_snapshot"));
        question.setQuestionText(rows.getString("question_text_snapshot"));
        question.setQuestionDataJson(TestQuestionData.forStudent(
                rows.getString("question_data_snapshot")));
        question.setResponseJson(rows.getString("response_snapshot"));
        question.setMarkedForReview(rows.getBoolean("marked_for_review"));
        if (includeGrade) {
            boolean correct = rows.getBoolean("is_correct");
            question.setCorrect(rows.wasNull() ? null : correct);
            question.setEarnedMarks(rows.getBigDecimal("earned_marks"));
        }
        return question;
    }

    private void loadAttemptMedia(Connection connection, long attemptId,
                                  Map<Long, TestAttemptQuestion> questions) throws SQLException {
        if (questions.isEmpty()) {
            return;
        }
        String sql = "SELECT m.attempt_question_id, a.id, a.media_type, a.storage_key, m.display_order "
                + "FROM test_attempt_question_media m JOIN test_media_assets a ON a.id = m.media_asset_id "
                + "JOIN test_attempt_questions q ON q.id = m.attempt_question_id "
                + "WHERE q.attempt_id = ? ORDER BY q.question_order, m.display_order";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, attemptId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    TestAttemptQuestion question = questions.get(rows.getLong("attempt_question_id"));
                    if (question != null) {
                        TestMediaAsset media = new TestMediaAsset();
                        media.setMediaAssetId(rows.getLong("id"));
                        media.setMediaType(rows.getString("media_type"));
                        media.setStorageKey(rows.getString("storage_key"));
                        media.setDisplayOrder(rows.getInt("display_order"));
                        question.getMedia().add(media);
                    }
                }
            }
        }
    }

    private void rollback(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackError) {
            original.addSuppressed(rollbackError);
            LOGGER.severe("Test attempt transaction rollback failed: " + rollbackError.getMessage());
        }
    }

    private static final class ActiveAttempt {
        private long attemptId;
        private boolean expired;
    }

    private static final class StudentSnapshot {
        private String name;
        private String email;
        private String collegeName;
    }

    private static final class BankQuestion {
        private final TestQuestion question;
        private final String answerKeyJson;

        private BankQuestion(TestQuestion question, String answerKeyJson) {
            this.question = question;
            this.answerKeyJson = answerKeyJson;
        }
    }

    private static final class AttemptLock {
        private String status;
        private boolean expired;
        private long remainingSeconds;
    }

    private static final class AttemptQuestionShape {
        private String questionType;
        private String questionDataJson;
    }
}
