package com.onlineinternshipin.controller;

import com.onlineinternshipin.dao.TestSeriesDAO;
import com.onlineinternshipin.model.StoredTestMedia;
import com.onlineinternshipin.model.TestQuestion;
import com.onlineinternshipin.model.TestSeries;
import com.onlineinternshipin.service.TestMediaStorageService;
import com.onlineinternshipin.service.ExcelQuestionImportService;
import com.onlineinternshipin.utility.SessionUtil;
import com.onlineinternshipin.utility.TestQuestionFormBuilder;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public class AdminTestSeriesServlet extends HttpServlet {
    private static final Logger LOGGER = Logger.getLogger(AdminTestSeriesServlet.class.getName());
    private static final String SUCCESS_FLASH_KEY = "testSeriesSuccessMessage";
    private static final String ERROR_FLASH_KEY = "testSeriesErrorMessage";

    private final TestSeriesDAO seriesDAO = new TestSeriesDAO();
    private final TestMediaStorageService mediaStorage = new TestMediaStorageService();
    private final ExcelQuestionImportService excelImporter = new ExcelQuestionImportService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!SessionUtil.requireAdmin(request, response)) {
            return;
        }
        try {
            renderAdmin(request, response);
        } catch (SQLException ex) {
            LOGGER.log(Level.SEVERE, "Unable to load Test Series administration.", ex);
            request.setAttribute("loadError", "Test Series data could not be loaded. Please try again later.");
            request.setAttribute("seriesList", new ArrayList<TestSeries>());
            request.setAttribute("csrfToken", SessionUtil.getOrCreateCsrfToken(request));
            request.getRequestDispatcher("/views/admin-tests.jsp").forward(request, response);
        }
    }

    @Override
    protected void doPost(HttpServletRequest originalRequest, HttpServletResponse response)
            throws ServletException, IOException {
        if (!SessionUtil.requireAdmin(originalRequest, response)) {
            return;
        }

        HttpServletRequest request = originalRequest;

        if (!SessionUtil.isValidCsrfToken(request, request.getParameter("csrfToken"))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Invalid form security token.");
            return;
        }

        int selectedSeriesId = parsePositiveInt(request.getParameter("testSeriesId"), 0);
        try {
            String action = request.getParameter("action");
            if ("saveSeries".equals(action)) {
                saveSeries(request, response);
            } else if ("updatePassing".equals(action)) {
                seriesDAO.updatePassingPercentage(selectedSeriesId,
                        new BigDecimal(requiredParameter(request, "passingPercentage")));
                successAndRedirect(request, response, "Passing percentage updated.", selectedSeriesId);
            } else if ("toggleSeries".equals(action)) {
                seriesDAO.setPublished(selectedSeriesId, parseBoolean(request.getParameter("published")));
                successAndRedirect(request, response, "Test series visibility updated.", selectedSeriesId);
            } else if ("deleteSeries".equals(action)) {
                seriesDAO.deleteTestSeries(selectedSeriesId);
                successAndRedirect(request, response, "Test series deleted.", 0);
            } else if ("saveQuestion".equals(action)) {
                saveQuestion(request, response, selectedSeriesId);
            } else if ("importExcel".equals(action)) {
                importExcel(request, response, selectedSeriesId);
            } else if ("deleteQuestion".equals(action)) {
                seriesDAO.deleteQuestion(selectedSeriesId,
                        parsePositiveInt(request.getParameter("questionId"), -1));
                successAndRedirect(request, response, "Question deleted; existing examination snapshots are preserved.",
                        selectedSeriesId);
            } else if ("toggleQuestion".equals(action)) {
                boolean active = parseBoolean(request.getParameter("active"));
                seriesDAO.setQuestionActive(selectedSeriesId,
                        parsePositiveInt(request.getParameter("questionId"), -1), active);
                successAndRedirect(request, response,
                        active ? "Question activated." : "Question deactivated; examination snapshots are preserved.",
                        selectedSeriesId);
            } else if ("resetQuestions".equals(action)) {
                seriesDAO.resetQuestionBank(selectedSeriesId);
                successAndRedirect(request, response, "Question bank reset; completed examination snapshots are preserved.",
                        selectedSeriesId);
            } else {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unsupported Test Series action.");
            }
        } catch (IllegalArgumentException ex) {
            flash(request.getSession(), ERROR_FLASH_KEY, ex.getMessage());
            redirectToAdmin(response, request, selectedSeriesId);
        } catch (SQLException ex) {
            LOGGER.log(Level.SEVERE, "Test Series administration action failed.", ex);
            flash(request.getSession(), ERROR_FLASH_KEY,
                    "The requested Test Series change could not be saved.");
            redirectToAdmin(response, request, selectedSeriesId);
        }
    }

    private void saveSeries(HttpServletRequest request, HttpServletResponse response)
            throws SQLException, IOException {
        TestSeries series = new TestSeries();
        series.setTestSeriesId(parsePositiveInt(request.getParameter("testSeriesId"), 0));
        series.setCode(requiredParameter(request, "code"));
        series.setShortName(requiredParameter(request, "shortName"));
        series.setTitle(requiredParameter(request, "title"));
        series.setDescription(request.getParameter("description"));
        series.setPassingPercentage(new BigDecimal(requiredParameter(request, "passingPercentage")));
        series.setQuestionsPerExam(parsePositiveInt(
                requiredParameter(request, "questionsPerExam"), 0));
        series.setPublished("true".equalsIgnoreCase(request.getParameter("isPublished")));
        int id = seriesDAO.saveTestSeries(series);
        successAndRedirect(request, response, "Test series saved.", id);
    }

    private void saveQuestion(HttpServletRequest request, HttpServletResponse response, int seriesId)
            throws SQLException, ServletException, IOException {
        if (seriesId <= 0) {
            throw new IllegalArgumentException("Select a certification before saving a question.");
        }
        TestQuestion question = new TestQuestion();
        question.setQuestionId(parsePositiveInt(request.getParameter("questionId"), 0));
        question.setTestSeriesId(seriesId);
        question.setQuestionType(requiredParameter(request, "questionType").toUpperCase(Locale.ROOT));
        question.setQuestionText(requiredParameter(request, "questionText"));
        question.setPoints(BigDecimal.ONE);

        TestQuestionFormBuilder.BuiltQuestion builtQuestion = TestQuestionFormBuilder.build(
                question.getQuestionType(), request.getParameterMap());
        question.setQuestionDataJson(builtQuestion.getQuestionDataJson());
        question.setAnswerKeyJson(builtQuestion.getAnswerKeyJson());

        List<StoredTestMedia> newMedia = new ArrayList<>();
        Part imagePart = request.getPart("questionImage");
        if (imagePart != null && imagePart.getSize() > 0) {
            if (!"IMAGE_BASED".equals(question.getQuestionType())) {
                throw new IllegalArgumentException("Select IMAGE_BASED when attaching question images.");
            }
            newMedia.add(mediaStorage.store(imagePart, request.getServletContext()));
        }
        List<Long> removeMediaIds = parseLongParameters(request.getParameterValues("removeMediaId"));
        try {
            seriesDAO.saveQuestion(question, newMedia, removeMediaIds);
        } catch (SQLException | RuntimeException ex) {
            deleteUncommitted(newMedia, ex);
            throw ex;
        }
        String message = "true".equalsIgnoreCase(request.getParameter("addAnother"))
                ? "Question saved. You can add another question." : "Question saved.";
        successAndRedirect(request, response, message, seriesId);
    }

    private void importExcel(HttpServletRequest request, HttpServletResponse response, int seriesId)
            throws ServletException, IOException, SQLException {
        if (seriesId <= 0) {
            throw new IllegalArgumentException("Select a certification before importing questions.");
        }
        Part workbookPart = request.getPart("excelWorkbook");
        if (workbookPart == null || workbookPart.getSize() <= 0) {
            throw new IllegalArgumentException("Select an .xlsx workbook to import.");
        }
        if (workbookPart.getSize() > ExcelQuestionImportService.MAX_WORKBOOK_BYTES) {
            throw new IllegalArgumentException("Excel workbooks must be 10 MB or smaller.");
        }
        String fileName = workbookPart.getSubmittedFileName();
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new IllegalArgumentException("Upload an Excel .xlsx workbook.");
        }

        ExcelQuestionImportService.ImportResult result;
        try (InputStream input = workbookPart.getInputStream()) {
            result = excelImporter.importWorkbook(input, request.getServletContext());
        } catch (IOException | RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Unable to read an uploaded question workbook.", ex);
            flash(request.getSession(), ERROR_FLASH_KEY, "The Excel workbook could not be read.");
            redirectToAdmin(response, request, seriesId);
            return;
        }

        try {
            if (!result.getQuestions().isEmpty()) {
                seriesDAO.saveQuestionBatch(seriesId, result.getQuestions(), result.getMediaByQuestion());
            }
            result.markImported();
        } catch (SQLException | RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Excel question import transaction failed.", ex);
            List<StoredTestMedia> stagedMedia = new ArrayList<>();
            for (List<StoredTestMedia> media : result.getMediaByQuestion()) {
                stagedMedia.addAll(media);
            }
            deleteUncommitted(stagedMedia, ex);
            String reason = ex.getMessage() == null || ex.getMessage().trim().isEmpty()
                    ? "The database transaction failed." : ex.getMessage();
            result.markDatabaseFailure(reason);
        }
        request.setAttribute("excelImportReport", result);
        renderAdmin(request, response);
    }

    private void renderAdmin(HttpServletRequest request, HttpServletResponse response)
            throws SQLException, ServletException, IOException {
        List<TestSeries> seriesList = seriesDAO.getAllTestSeries();
        int selectedId = parsePositiveInt(request.getParameter("seriesId"), 0);
        if (selectedId <= 0 && !seriesList.isEmpty()) {
            selectedId = seriesList.get(0).getTestSeriesId();
        }
        TestSeries selected = findSeries(seriesList, selectedId);
        if (selected == null && !seriesList.isEmpty()) {
            selected = seriesList.get(0);
            selectedId = selected.getTestSeriesId();
        }
        Map<Integer, List<TestQuestion>> questionBanks = new LinkedHashMap<>();
        List<TestQuestion> questionList = new ArrayList<>();
        for (TestSeries series : seriesList) {
            List<TestQuestion> bankQuestions = seriesDAO.getQuestionsForAdmin(series.getTestSeriesId());
            questionBanks.put(series.getTestSeriesId(), bankQuestions);
            if (series.getTestSeriesId() == selectedId) {
                questionList = bankQuestions;
            }
        }
        request.setAttribute("seriesList", seriesList);
        request.setAttribute("selectedSeries", selected);
        request.setAttribute("selectedSeriesId", selectedId);
        request.setAttribute("questionBanks", questionBanks);
        request.setAttribute("questionList", questionList);
        request.setAttribute("csrfToken", SessionUtil.getOrCreateCsrfToken(request));

        int editSeriesId = parsePositiveInt(request.getParameter("editSeriesId"), 0);
        if (editSeriesId > 0) {
            request.setAttribute("editSeries", findSeries(seriesList, editSeriesId));
        }
        int questionId = parsePositiveInt(request.getParameter("editQuestionId"), 0);
        if (questionId > 0 && selected != null) {
            request.setAttribute("editQuestion", seriesDAO.getQuestionById(selectedId, questionId));
        }

        consumeFlash(request);
        request.getRequestDispatcher("/views/admin-tests.jsp").forward(request, response);
    }

    private TestSeries findSeries(List<TestSeries> list, int seriesId) {
        for (TestSeries series : list) {
            if (series.getTestSeriesId() == seriesId) {
                return series;
            }
        }
        return null;
    }

    private void consumeFlash(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        Object success = session.getAttribute(SUCCESS_FLASH_KEY);
        Object error = session.getAttribute(ERROR_FLASH_KEY);
        if (success instanceof String) {
            request.setAttribute("successMessage", success);
            session.removeAttribute(SUCCESS_FLASH_KEY);
        }
        if (error instanceof String) {
            request.setAttribute("errorMessage", error);
            session.removeAttribute(ERROR_FLASH_KEY);
        }
    }

    private void successAndRedirect(HttpServletRequest request, HttpServletResponse response,
                                    String message, int seriesId) throws IOException {
        flash(request.getSession(), SUCCESS_FLASH_KEY, message);
        redirectToAdmin(response, request, seriesId);
    }

    private void flash(HttpSession session, String key, String message) {
        session.setAttribute(key, message);
    }

    private void redirectToAdmin(HttpServletResponse response, HttpServletRequest request,
                                 int seriesId) throws IOException {
        StringBuilder url = new StringBuilder(request.getContextPath()).append("/admin/tests");
        if (seriesId > 0) {
            url.append("?seriesId=").append(seriesId);
        }
        response.sendRedirect(url.toString());
    }

    private int parsePositiveInt(String value, int fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed > 0 ? parsed : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private List<Long> parseLongParameters(String[] values) {
        List<Long> result = new ArrayList<>();
        if (values == null) {
            return result;
        }
        for (String value : values) {
            try {
                long id = Long.parseLong(value);
                if (id > 0 && !result.contains(id)) {
                    result.add(id);
                }
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid image reference.");
            }
        }
        return result;
    }

    private String requiredParameter(HttpServletRequest request, String name) {
        String value = request.getParameter(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Required field is missing: " + name + ".");
        }
        return value;
    }

    private boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException("Invalid visibility value.");
    }

    private void deleteUncommitted(List<StoredTestMedia> media, Throwable original) {
        for (StoredTestMedia item : media) {
            try {
                mediaStorage.deleteUncommitted(item);
            } catch (IOException cleanupError) {
                original.addSuppressed(cleanupError);
                LOGGER.log(Level.SEVERE, "Unable to remove a staged question image.", cleanupError);
            }
        }
    }
}
