package com.onlineinternshipin.dao;

import com.onlineinternshipin.model.StoredTestMedia;
import com.onlineinternshipin.model.TestMediaAsset;
import com.onlineinternshipin.model.TestQuestion;
import com.onlineinternshipin.model.TestQuestionOption;
import com.onlineinternshipin.model.TestQuestionType;
import com.onlineinternshipin.model.TestSeries;
import com.onlineinternshipin.utility.DBConnection;
import com.onlineinternshipin.utility.TestQuestionData;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

public class TestSeriesDAO {
    private static final Logger LOGGER = Logger.getLogger(TestSeriesDAO.class.getName());
    private static final String SERIES_SELECT =
            "SELECT s.id, s.code, s.title, s.short_name, s.description, s.passing_percentage, "
                    + "s.questions_per_exam, s.is_published, COUNT(q.id) AS question_count "
                    + "FROM test_series s LEFT JOIN test_questions q "
                    + "ON q.test_series_id = s.id AND q.is_active = 1 ";

    public List<TestSeries> getAllTestSeries() throws SQLException {
        return getTestSeries(false);
    }

    public List<TestSeries> getPublishedTestSeries() throws SQLException {
        return getTestSeries(true);
    }

    private List<TestSeries> getTestSeries(boolean publishedOnly) throws SQLException {
        String sql = SERIES_SELECT + (publishedOnly ? "WHERE s.is_published = 1 " : "")
                + "GROUP BY s.id ORDER BY s.title";
        List<TestSeries> result = new ArrayList<>();
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                result.add(mapSeries(rows));
            }
        }
        return result;
    }

    public TestSeries getById(int seriesId) throws SQLException {
        String sql = SERIES_SELECT + "WHERE s.id = ? GROUP BY s.id";
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, seriesId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? mapSeries(rows) : null;
            }
        }
    }

    public List<TestQuestion> getQuestionsByTestSeries(int seriesId) throws SQLException {
        return getQuestionsByTestSeries(seriesId, false);
    }

    public List<TestQuestion> getQuestionsForAdmin(int seriesId) throws SQLException {
        return getQuestionsByTestSeries(seriesId, true);
    }

    private List<TestQuestion> getQuestionsByTestSeries(int seriesId, boolean includeInactive)
            throws SQLException {
        String sql = "SELECT q.id, q.test_series_id, q.question_type, q.question_text, "
                + "q.question_data, q.points, q.is_active, k.answer_key, "
                + "m.media_asset_id, a.media_type, a.storage_key, m.display_order "
                + "FROM test_questions q "
                + "LEFT JOIN test_question_answer_keys k ON k.question_id = q.id "
                + "LEFT JOIN test_question_media m ON m.question_id = q.id "
                + "LEFT JOIN test_media_assets a ON a.id = m.media_asset_id "
                + "WHERE q.test_series_id = ? " + (includeInactive ? "" : "AND q.is_active = 1 ")
                + "ORDER BY q.id, m.display_order";
        Map<Integer, TestQuestion> questions = new java.util.LinkedHashMap<>();
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, seriesId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    int questionId = rows.getInt("id");
                    TestQuestion question = questions.get(questionId);
                    if (question == null) {
                        question = mapQuestion(rows);
                        questions.put(questionId, question);
                    }
                    long mediaId = rows.getLong("media_asset_id");
                    if (!rows.wasNull()) {
                        TestMediaAsset media = new TestMediaAsset();
                        media.setMediaAssetId(mediaId);
                        media.setMediaType(rows.getString("media_type"));
                        media.setStorageKey(rows.getString("storage_key"));
                        media.setDisplayOrder(rows.getInt("display_order"));
                        question.getMedia().add(media);
                    }
                }
            }
        }
        return new ArrayList<>(questions.values());
    }

    public TestQuestion getQuestionById(int seriesId, int questionId) throws SQLException {
        for (TestQuestion question : getQuestionsForAdmin(seriesId)) {
            if (question.getQuestionId() == questionId) {
                return question;
            }
        }
        return null;
    }

    public void setQuestionActive(int seriesId, int questionId, boolean active) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                lockSeriesRow(connection, seriesId);
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE test_questions SET is_active = ? WHERE id = ? AND test_series_id = ?")) {
                    statement.setBoolean(1, active);
                    statement.setInt(2, questionId);
                    statement.setInt(3, seriesId);
                    if (statement.executeUpdate() != 1) {
                        throw new IllegalArgumentException("The selected question no longer exists.");
                    }
                }

                if (active) {
                    try (PreparedStatement check = connection.prepareStatement(
                            "SELECT question_type, question_text, question_data, points "
                                    + "FROM test_questions WHERE id = ?")) {
                        check.setInt(1, questionId);
                        try (ResultSet rows = check.executeQuery()) {
                            if (!rows.next()) {
                                throw new IllegalArgumentException("The selected question no longer exists.");
                            }
                            TestQuestion question = new TestQuestion();
                            question.setQuestionType(rows.getString("question_type"));
                            question.setQuestionText(rows.getString("question_text"));
                            question.setQuestionDataJson(rows.getString("question_data"));
                            question.setPoints(rows.getBigDecimal("points"));
                            String answerKey = getAnswerKey(connection, questionId);
                            TestQuestionData.validateOrThrow(question.getQuestionType(),
                                    question.getQuestionText(), question.getQuestionDataJson(),
                                    answerKey, countQuestionMedia(connection, questionId));
                        }
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    private String getAnswerKey(Connection connection, int questionId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT answer_key FROM test_question_answer_keys WHERE question_id = ?")) {
            statement.setInt(1, questionId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("The selected question has no answer key.");
                }
                return rows.getString("answer_key");
            }
        }
    }

    public int saveTestSeries(TestSeries series) throws SQLException {
        validateSeries(series);
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                int id = series.getTestSeriesId();
                if (id > 0) {
                    if (series.isPublished()) {
                        requirePublishable(connection, id, series.getQuestionsPerExam());
                    }
                    String sql = "UPDATE test_series SET code = ?, title = ?, short_name = ?, "
                            + "description = ?, passing_percentage = ?, questions_per_exam = ?, "
                            + "is_published = ? WHERE id = ?";
                    try (PreparedStatement statement = connection.prepareStatement(sql)) {
                        bindSeries(statement, series);
                        statement.setInt(8, id);
                        if (statement.executeUpdate() != 1) {
                            throw new IllegalArgumentException("The selected test series no longer exists.");
                        }
                    }
                } else {
                    if (series.isPublished()) {
                        throw new IllegalArgumentException("Create the test series as unpublished first.");
                    }
                    String sql = "INSERT INTO test_series "
                            + "(code, title, short_name, description, passing_percentage, "
                            + "questions_per_exam, is_published) VALUES (?, ?, ?, ?, ?, ?, 0)";
                    try (PreparedStatement statement = connection.prepareStatement(sql,
                            Statement.RETURN_GENERATED_KEYS)) {
                        statement.setString(1, series.getCode().trim());
                        statement.setString(2, series.getTitle().trim());
                        statement.setString(3, series.getShortName().trim());
                        statement.setString(4, trimToNull(series.getDescription()));
                        statement.setBigDecimal(5, series.getPassingPercentage());
                        statement.setInt(6, series.getQuestionsPerExam());
                        statement.executeUpdate();
                        try (ResultSet keys = statement.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException("The database did not return a test series id.");
                            }
                            id = keys.getInt(1);
                        }
                    }
                }
                connection.commit();
                return id;
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    public void updatePassingPercentage(int seriesId, BigDecimal percentage) throws SQLException {
        if (percentage == null || percentage.compareTo(BigDecimal.ONE) < 0
                || percentage.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("Passing percentage must be between 1 and 100.");
        }
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE test_series SET passing_percentage = ? WHERE id = ?")) {
            statement.setBigDecimal(1, percentage);
            statement.setInt(2, seriesId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("The selected test series no longer exists.");
            }
        }
    }

    public void setPublished(int seriesId, boolean published) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (published) {
                    requirePublishable(connection, seriesId);
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE test_series SET is_published = ? WHERE id = ?")) {
                    statement.setBoolean(1, published);
                    statement.setInt(2, seriesId);
                    if (statement.executeUpdate() != 1) {
                        throw new IllegalArgumentException("The selected test series no longer exists.");
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    public void deleteTestSeries(int seriesId) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement lock = connection.prepareStatement(
                        "SELECT id FROM test_series WHERE id = ? FOR UPDATE")) {
                    lock.setInt(1, seriesId);
                    try (ResultSet rows = lock.executeQuery()) {
                        if (!rows.next()) {
                            throw new IllegalArgumentException("The selected test series no longer exists.");
                        }
                    }
                }
                try (PreparedStatement attempts = connection.prepareStatement(
                        "SELECT COUNT(*) FROM test_attempts WHERE test_series_id = ?")) {
                    attempts.setInt(1, seriesId);
                    try (ResultSet rows = attempts.executeQuery()) {
                        rows.next();
                        if (rows.getLong(1) > 0) {
                            throw new IllegalArgumentException(
                                    "This series has examination history and cannot be deleted.");
                        }
                    }
                }
                try (PreparedStatement questions = connection.prepareStatement(
                        "DELETE FROM test_questions WHERE test_series_id = ?")) {
                    questions.setInt(1, seriesId);
                    questions.executeUpdate();
                }
                try (PreparedStatement series = connection.prepareStatement(
                        "DELETE FROM test_series WHERE id = ?")) {
                    series.setInt(1, seriesId);
                    if (series.executeUpdate() != 1) {
                        throw new IllegalArgumentException("The selected test series no longer exists.");
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    public int saveQuestion(TestQuestion question, List<StoredTestMedia> newMedia,
                            List<Long> removeMediaIds) throws SQLException {
        if (question == null) {
            throw new IllegalArgumentException("Question data is required.");
        }
        List<StoredTestMedia> additions = newMedia == null
                ? Collections.<StoredTestMedia>emptyList() : newMedia;
        List<Long> removals = removeMediaIds == null
                ? Collections.<Long>emptyList() : removeMediaIds;
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                lockSeriesRow(connection, question.getTestSeriesId());
                int currentMediaCount = 0;
                if (question.getQuestionId() > 0) {
                    try (PreparedStatement existing = connection.prepareStatement(
                            "SELECT id FROM test_questions WHERE id = ? AND test_series_id = ? FOR UPDATE")) {
                        existing.setInt(1, question.getQuestionId());
                        existing.setInt(2, question.getTestSeriesId());
                        try (ResultSet rows = existing.executeQuery()) {
                            if (!rows.next()) {
                                throw new IllegalArgumentException("The selected question no longer exists.");
                            }
                        }
                    }
                    currentMediaCount = countQuestionMedia(connection, question.getQuestionId());
                }
                Set<Long> uniqueRemovals = new HashSet<>(removals);
                int removed = removeQuestionMedia(connection, question.getQuestionId(), uniqueRemovals);
                int finalMediaCount = currentMediaCount - removed + additions.size();
                TestQuestionData.validateOrThrow(question.getQuestionType(), question.getQuestionText(),
                        question.getQuestionDataJson(), question.getAnswerKeyJson(), finalMediaCount);
                int questionId = upsertQuestion(connection, question);
                int nextMediaOrder = nextMediaOrder(connection, questionId);
                for (StoredTestMedia media : additions) {
                    long mediaId = insertMediaAsset(connection, media);
                    addQuestionMedia(connection, questionId, mediaId, nextMediaOrder++);
                }
                connection.commit();
                return questionId;
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    public void saveQuestionBatch(int seriesId, List<TestQuestion> questions,
                                  List<List<StoredTestMedia>> mediaByQuestion) throws SQLException {
        if (seriesId <= 0 || questions == null || mediaByQuestion == null
                || questions.size() != mediaByQuestion.size()) {
            throw new IllegalArgumentException("Question import data is invalid.");
        }
        if (questions.isEmpty()) {
            return;
        }
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                lockSeriesRow(connection, seriesId);
                for (int i = 0; i < questions.size(); i++) {
                    TestQuestion question = questions.get(i);
                    if (question == null || question.getQuestionId() > 0) {
                        throw new IllegalArgumentException("Imported questions must be new records.");
                    }
                    List<StoredTestMedia> additions = mediaByQuestion.get(i) == null
                            ? Collections.<StoredTestMedia>emptyList() : mediaByQuestion.get(i);
                    question.setTestSeriesId(seriesId);
                    TestQuestionData.validateOrThrow(question.getQuestionType(), question.getQuestionText(),
                            question.getQuestionDataJson(), question.getAnswerKeyJson(), additions.size());
                    int questionId = upsertQuestion(connection, question);
                    int mediaOrder = nextMediaOrder(connection, questionId);
                    for (StoredTestMedia media : additions) {
                        long mediaId = insertMediaAsset(connection, media);
                        addQuestionMedia(connection, questionId, mediaId, mediaOrder++);
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    public void deleteQuestion(int seriesId, int questionId) throws SQLException {
        deleteQuestionBySeries(seriesId, questionId);
    }

    public void resetQuestionBank(int seriesId) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                lockSeriesRow(connection, seriesId);
                try (PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM test_questions WHERE test_series_id = ?")) {
                    statement.setInt(1, seriesId);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    public TestMediaAsset getMediaAsset(long assetId) throws SQLException {
        String sql = "SELECT id, storage_key, media_type FROM test_media_assets WHERE id = ?";
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, assetId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                TestMediaAsset asset = new TestMediaAsset();
                asset.setMediaAssetId(rows.getLong("id"));
                asset.setStorageKey(rows.getString("storage_key"));
                asset.setMediaType(rows.getString("media_type"));
                return asset;
            }
        }
    }

    public boolean isBankMedia(long assetId) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 1 FROM test_question_media WHERE media_asset_id = ? LIMIT 1")) {
            statement.setLong(1, assetId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    public boolean isAttemptMedia(long assetId, long attemptId, int studentId) throws SQLException {
        String sql = "SELECT 1 FROM test_attempt_question_media m "
                + "JOIN test_attempt_questions q ON q.id = m.attempt_question_id "
                + "JOIN test_attempts a ON a.id = q.attempt_id "
                + "WHERE m.media_asset_id = ? AND a.id = ? AND a.student_id = ? "
                + "AND a.status IN ('IN_PROGRESS', 'SUBMITTED', 'TIMED_OUT') LIMIT 1";
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, assetId);
            statement.setLong(2, attemptId);
            statement.setInt(3, studentId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    private void deleteQuestionBySeries(int seriesId, int questionId) throws SQLException {
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                lockSeriesRow(connection, seriesId);
                try (PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM test_questions WHERE id = ? AND test_series_id = ?")) {
                    statement.setInt(1, questionId);
                    statement.setInt(2, seriesId);
                    if (statement.executeUpdate() != 1) {
                        throw new IllegalArgumentException("The selected question no longer exists in this series.");
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                rollback(connection, ex);
                throw ex;
            }
        }
    }

    private void requirePublishable(Connection connection, int seriesId) throws SQLException {
        requirePublishable(connection, seriesId, null);
    }

    private void requirePublishable(Connection connection, int seriesId,
                                    Integer requestedQuestionsPerExam) throws SQLException {
        int questionsPerExam;
        try (PreparedStatement series = connection.prepareStatement(
                "SELECT id, questions_per_exam FROM test_series WHERE id = ? FOR UPDATE")) {
            series.setInt(1, seriesId);
            try (ResultSet rows = series.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("The selected test series no longer exists.");
                }
                questionsPerExam = requestedQuestionsPerExam == null
                        ? rows.getInt("questions_per_exam") : requestedQuestionsPerExam;
            }
        }
        if (questionsPerExam <= 0) {
            throw new IllegalArgumentException("Questions per exam must be at least 1.");
        }
        String sql = "SELECT q.question_type, q.question_text, q.question_data, k.answer_key, "
                + "(SELECT COUNT(*) FROM test_question_media m WHERE m.question_id = q.id) AS media_count "
                + "FROM test_questions q LEFT JOIN test_question_answer_keys k ON k.question_id = q.id "
                + "WHERE q.test_series_id = ? AND q.is_active = 1";
        int validCount = 0;
        try (PreparedStatement questions = connection.prepareStatement(sql)) {
            questions.setInt(1, seriesId);
            try (ResultSet rows = questions.executeQuery()) {
                while (rows.next()) {
                    if (TestQuestionData.validate(rows.getString("question_type"),
                            rows.getString("question_data"), rows.getString("answer_key"),
                            rows.getInt("media_count")).isEmpty()
                            && rows.getString("question_text") != null
                            && !rows.getString("question_text").trim().isEmpty()) {
                        validCount++;
                    }
                }
            }
        }
        if (validCount < questionsPerExam) {
            throw new IllegalArgumentException("At least " + questionsPerExam
                    + " valid active questions are required before publishing.");
        }
    }

    private int upsertQuestion(Connection connection, TestQuestion question) throws SQLException {
        String sql;
        boolean update = question.getQuestionId() > 0;
        if (update) {
            sql = "UPDATE test_questions SET question_type = ?, question_text = ?, question_data = ?, "
                    + "points = ?, is_active = ? WHERE id = ? AND test_series_id = ?";
        } else {
            sql = "INSERT INTO test_questions "
                    + "(test_series_id, question_type, question_text, question_data, points, is_active) "
                    + "VALUES (?, ?, ?, ?, ?, ?)";
        }
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            int index = 1;
            if (!update) {
                statement.setInt(index++, question.getTestSeriesId());
            }
            statement.setString(index++, TestQuestionType.fromValue(question.getQuestionType()).name());
            statement.setString(index++, question.getQuestionText().trim());
            statement.setString(index++, question.getQuestionDataJson());
            statement.setBigDecimal(index++, question.getPoints() == null ? BigDecimal.ONE : question.getPoints());
            statement.setBoolean(index++, question.isActive());
            if (update) {
                statement.setInt(index++, question.getQuestionId());
                statement.setInt(index, question.getTestSeriesId());
                if (statement.executeUpdate() != 1) {
                    throw new IllegalArgumentException("The selected question no longer exists.");
                }
            } else {
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("The database did not return a question id.");
                    }
                    question.setQuestionId(keys.getInt(1));
                }
            }
        }
        String keySql = "INSERT INTO test_question_answer_keys (question_id, answer_key) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE answer_key = VALUES(answer_key)";
        try (PreparedStatement key = connection.prepareStatement(keySql)) {
            key.setInt(1, question.getQuestionId());
            key.setString(2, question.getAnswerKeyJson());
            key.executeUpdate();
        }
        return question.getQuestionId();
    }

    private int removeQuestionMedia(Connection connection, int questionId, Set<Long> removals)
            throws SQLException {
        if (questionId <= 0 || removals.isEmpty()) {
            return 0;
        }
        int removed = 0;
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM test_question_media WHERE question_id = ? AND media_asset_id = ?")) {
            for (Long assetId : removals) {
                statement.setInt(1, questionId);
                statement.setLong(2, assetId);
                removed += statement.executeUpdate();
            }
        }
        return removed;
    }

    private int countQuestionMedia(Connection connection, int questionId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM test_question_media WHERE question_id = ?")) {
            statement.setInt(1, questionId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getInt(1);
            }
        }
    }

    private int nextMediaOrder(Connection connection, int questionId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COALESCE(MAX(display_order), 0) + 1 FROM test_question_media WHERE question_id = ?")) {
            statement.setInt(1, questionId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getInt(1);
            }
        }
    }

    private long insertMediaAsset(Connection connection, StoredTestMedia media) throws SQLException {
        String sql = "INSERT INTO test_media_assets "
                + "(storage_key, media_type, byte_size, sha256) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, media.getStorageKey());
            statement.setString(2, media.getMediaType());
            statement.setLong(3, media.getByteSize());
            statement.setString(4, media.getSha256());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The database did not return a media asset id.");
                }
                return keys.getLong(1);
            }
        }
    }

    private void addQuestionMedia(Connection connection, int questionId, long mediaId, int order)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO test_question_media (question_id, media_role, display_order, media_asset_id) "
                        + "VALUES (?, 'QUESTION_IMAGE', ?, ?)")) {
            statement.setInt(1, questionId);
            statement.setInt(2, order);
            statement.setLong(3, mediaId);
            statement.executeUpdate();
        }
    }

    private void ensureSeriesExists(Connection connection, int seriesId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM test_series WHERE id = ?")) {
            statement.setInt(1, seriesId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("The selected test series no longer exists.");
                }
            }
        }
    }

    private void lockSeriesRow(Connection connection, int seriesId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM test_series WHERE id = ? FOR UPDATE")) {
            statement.setInt(1, seriesId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("The selected test series no longer exists.");
                }
            }
        }
    }

    private TestSeries mapSeries(ResultSet rows) throws SQLException {
        TestSeries series = new TestSeries();
        series.setTestSeriesId(rows.getInt("id"));
        series.setCode(rows.getString("code"));
        series.setTitle(rows.getString("title"));
        series.setShortName(rows.getString("short_name"));
        series.setDescription(rows.getString("description"));
        series.setPassingPercentage(rows.getBigDecimal("passing_percentage"));
        series.setQuestionsPerExam(rows.getInt("questions_per_exam"));
        series.setPublished(rows.getBoolean("is_published"));
        series.setQuestionCount(rows.getInt("question_count"));
        return series;
    }

    private TestQuestion mapQuestion(ResultSet rows) throws SQLException {
        TestQuestion question = new TestQuestion();
        question.setQuestionId(rows.getInt("id"));
        question.setTestSeriesId(rows.getInt("test_series_id"));
        question.setQuestionType(rows.getString("question_type"));
        question.setQuestionText(rows.getString("question_text"));
        question.setQuestionDataJson(rows.getString("question_data"));
        question.setAnswerKeyJson(rows.getString("answer_key"));
        question.setPoints(rows.getBigDecimal("points"));
        question.setActive(rows.getBoolean("is_active"));
        if (question.getQuestionDataJson() != null && question.getAnswerKeyJson() != null) {
            question.setOptions(TestQuestionData.readOptions(
                    question.getQuestionDataJson(), question.getAnswerKeyJson()));
        }
        return question;
    }

    private void validateSeries(TestSeries series) {
        if (series == null || series.getCode() == null || series.getCode().trim().isEmpty()
                || series.getCode().trim().length() > 50) {
            throw new IllegalArgumentException("Series code is required (maximum 50 characters).");
        }
        if (series.getTitle() == null || series.getTitle().trim().isEmpty()
                || series.getTitle().trim().length() > 255) {
            throw new IllegalArgumentException("Certification title is required (maximum 255 characters).");
        }
        if (series.getShortName() == null || series.getShortName().trim().isEmpty()
                || series.getShortName().trim().length() > 100) {
            throw new IllegalArgumentException("Short display name is required (maximum 100 characters).");
        }
        if (series.getPassingPercentage() == null
                || series.getPassingPercentage().compareTo(BigDecimal.ONE) < 0
                || series.getPassingPercentage().compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("Passing percentage must be between 1 and 100.");
        }
        if (series.getQuestionsPerExam() <= 0) {
            throw new IllegalArgumentException("Questions per exam must be at least 1.");
        }
        if (series.getQuestionsPerExam() > Integer.MAX_VALUE / TestSeries.SECONDS_PER_QUESTION) {
            throw new IllegalArgumentException("The configured exam duration is too long.");
        }
    }

    private void bindSeries(PreparedStatement statement, TestSeries series) throws SQLException {
        statement.setString(1, series.getCode().trim());
        statement.setString(2, series.getTitle().trim());
        statement.setString(3, series.getShortName().trim());
        statement.setString(4, trimToNull(series.getDescription()));
        statement.setBigDecimal(5, series.getPassingPercentage());
        statement.setInt(6, series.getQuestionsPerExam());
        statement.setBoolean(7, series.isPublished());
    }

    private String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private void rollback(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackError) {
            original.addSuppressed(rollbackError);
            LOGGER.severe("Test Series transaction rollback failed: " + rollbackError.getMessage());
        }
    }
}
