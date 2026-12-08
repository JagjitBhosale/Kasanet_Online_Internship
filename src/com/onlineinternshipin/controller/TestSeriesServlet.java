package com.onlineinternshipin.controller;

import com.google.gson.Gson;
import com.onlineinternshipin.dao.TestAttemptDAO;
import com.onlineinternshipin.dao.TestSeriesDAO;
import com.onlineinternshipin.model.TestAttempt;
import com.onlineinternshipin.model.TestAttemptQuestion;
import com.onlineinternshipin.model.TestAttemptSaveResult;
import com.onlineinternshipin.model.TestSeries;
import com.onlineinternshipin.utility.SessionUtil;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public class TestSeriesServlet extends HttpServlet {
    private static final Logger LOGGER = Logger.getLogger(TestSeriesServlet.class.getName());
    private static final String ERROR_FLASH_KEY = "testSeriesStudentError";
    private static final Gson GSON = new Gson();

    private final TestSeriesDAO seriesDAO = new TestSeriesDAO();
    private final TestAttemptDAO attemptDAO = new TestAttemptDAO();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!requireStudent(request, response)) {
            return;
        }
        try {
            String view = request.getParameter("view");
            if ("exam".equalsIgnoreCase(view)) {
                showExam(request, response);
            } else if ("result".equalsIgnoreCase(view)) {
                showResult(request, response);
            } else {
                showCatalog(request, response);
            }
        } catch (IllegalArgumentException ex) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        } catch (SQLException ex) {
            LOGGER.log(Level.SEVERE, "Unable to load Test Series page.", ex);
            if ("exam".equalsIgnoreCase(request.getParameter("view"))) {
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                        "The examination could not be loaded.");
            } else if ("result".equalsIgnoreCase(request.getParameter("view"))) {
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                        "The examination result could not be loaded.");
            } else {
                request.setAttribute("loadError", "Test Series data could not be loaded. Please try again later.");
                request.setAttribute("seriesList", java.util.Collections.emptyList());
                request.setAttribute("csrfToken", SessionUtil.getOrCreateCsrfToken(request));
                request.getRequestDispatcher("/views/test-series.jsp").forward(request, response);
            }
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!requireStudent(request, response)) {
            return;
        }
        if (!SessionUtil.isValidCsrfToken(request, request.getParameter("csrfToken"))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Invalid form security token.");
            return;
        }
        Integer studentId = SessionUtil.getUserId(request);
        String action = request.getParameter("action");
        try {
            if ("start".equals(action)) {
                long attemptId = attemptDAO.startAttempt(studentId,
                        parseRequiredPositiveInt(request.getParameter("testSeriesId"), "Test series"));
                response.sendRedirect(examUrl(request, attemptId, 1));
            } else if ("saveAnswer".equals(action) || "resetAnswer".equals(action)) {
                saveAnswer(request, response, studentId, "resetAnswer".equals(action));
            } else if ("submit".equals(action)) {
                submit(request, response, studentId);
            } else {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unsupported examination action.");
            }
        } catch (TestAttemptDAO.AttemptNotExpiredException ex) {
            if (isAjax(request)) {
                sendJson(response, HttpServletResponse.SC_CONFLICT, errorPayload(
                        "The server deadline has not yet been reached.", false, ex.getRemainingSeconds()));
            } else {
                long attemptId = parsePositiveLong(request.getParameter("attemptId"));
                int questionOrder = parsePositiveInt(request.getParameter("questionOrder"));
                flashError(request.getSession(), "The server deadline has not yet been reached.");
                response.sendRedirect(examUrl(request, attemptId, questionOrder));
            }
        } catch (IllegalArgumentException ex) {
            if (isAjax(request)) {
                sendJson(response, HttpServletResponse.SC_BAD_REQUEST,
                        errorPayload(ex.getMessage(), false, 0));
            } else {
                flashError(request.getSession(), ex.getMessage());
                response.sendRedirect(request.getContextPath() + "/test-series");
            }
        } catch (SQLException ex) {
            LOGGER.log(Level.SEVERE, "Test Series request failed.", ex);
            if (isAjax(request)) {
                sendJson(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                        errorPayload("Your examination request could not be saved.", false, 0));
            } else {
                flashError(request.getSession(),
                        "Your examination request could not be saved. Please try again.");
                response.sendRedirect(request.getContextPath() + "/test-series");
            }
        }
    }

    private boolean requireStudent(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (!SessionUtil.requireLogin(request, response)) {
            return false;
        }
        if (SessionUtil.isAdmin(request)) {
            response.sendRedirect(request.getContextPath() + "/admin/tests");
            return false;
        }
        if (!SessionUtil.isStudent(request)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return false;
        }
        return true;
    }

    private void showCatalog(HttpServletRequest request, HttpServletResponse response)
            throws SQLException, ServletException, IOException {
        int studentId = SessionUtil.getUserId(request);
        List<TestSeries> seriesList = seriesDAO.getPublishedTestSeries();
        request.setAttribute("seriesList", seriesList);
        request.setAttribute("inProgressMap", attemptDAO.getInProgressBySeries(studentId));
        request.setAttribute("attemptHistory", attemptDAO.getAttemptHistory(studentId));
        request.setAttribute("csrfToken", SessionUtil.getOrCreateCsrfToken(request));
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object error = session.getAttribute(ERROR_FLASH_KEY);
            if (error instanceof String) {
                request.setAttribute("errorMessage", error);
                session.removeAttribute(ERROR_FLASH_KEY);
            }
        }
        request.getRequestDispatcher("/views/test-series.jsp").forward(request, response);
    }

    private void showExam(HttpServletRequest request, HttpServletResponse response)
            throws SQLException, ServletException, IOException {
        int studentId = SessionUtil.getUserId(request);
        long attemptId = parsePositiveLong(request.getParameter("attemptId"));
        TestAttempt attempt = attemptDAO.getAttempt(studentId, attemptId);
        if (attempt == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Examination attempt was not found.");
            return;
        }
        if (attempt.isSubmitted()) {
            response.sendRedirect(resultUrl(request, attemptId));
            return;
        }
        if (attempt.getRemainingSeconds() <= 0) {
            attemptDAO.submitAttempt(studentId, attemptId, 0, null, false, true);
            response.sendRedirect(resultUrl(request, attemptId));
            return;
        }
        List<TestAttemptQuestion> questions =
                attemptDAO.getAttemptQuestionsForRunner(attemptId, studentId);
        if (questions.size() != attempt.getTotalQuestions()) {
            throw new SQLException("The stored examination snapshot does not contain the configured number of questions.");
        }
        int currentQuestionNumber = parsePositiveInt(request.getParameter("q"));
        if (currentQuestionNumber > questions.size()) {
            currentQuestionNumber = 1;
        }
        TestAttemptQuestion currentQuestion = questions.get(currentQuestionNumber - 1);
        int attempted = 0;
        int review = 0;
        for (TestAttemptQuestion question : questions) {
            if (question.isAnswered()) {
                attempted++;
            }
            if (question.isMarkedForReview()) {
                review++;
            }
        }
        request.setAttribute("attempt", attempt);
        request.setAttribute("questions", questions);
        request.setAttribute("currentQuestion", currentQuestion);
        request.setAttribute("currentQ", currentQuestionNumber);
        request.setAttribute("attemptedCount", attempted);
        request.setAttribute("notAttemptedCount", questions.size() - attempted);
        request.setAttribute("reviewCount", review);
        request.setAttribute("csrfToken", SessionUtil.getOrCreateCsrfToken(request));
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object error = session.getAttribute(ERROR_FLASH_KEY);
            if (error instanceof String) {
                request.setAttribute("errorMessage", error);
                session.removeAttribute(ERROR_FLASH_KEY);
            }
        }
        request.getRequestDispatcher("/views/test-runner.jsp").forward(request, response);
    }

    private void showResult(HttpServletRequest request, HttpServletResponse response)
            throws SQLException, ServletException, IOException {
        int studentId = SessionUtil.getUserId(request);
        long attemptId = parsePositiveLong(request.getParameter("attemptId"));
        TestAttempt attempt = attemptDAO.getAttempt(studentId, attemptId);
        if (attempt == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Examination result was not found.");
            return;
        }
        if (!attempt.isSubmitted()) {
            response.sendRedirect(examUrl(request, attemptId, 1));
            return;
        }
        request.setAttribute("attempt", attempt);
        request.setAttribute("reviewAnswers",
                attemptDAO.getSubmittedAttemptAnswersForReview(attemptId, studentId));
        request.getRequestDispatcher("/views/test-result.jsp").forward(request, response);
    }

    private void saveAnswer(HttpServletRequest request, HttpServletResponse response,
                            int studentId, boolean reset) throws SQLException, IOException {
        long attemptId = parsePositiveLong(request.getParameter("attemptId"));
        int questionOrder = parseRequiredPositiveInt(request.getParameter("questionOrder"), "Question");
        boolean marked = "true".equalsIgnoreCase(request.getParameter("markedForReview"));
        TestAttemptSaveResult result = attemptDAO.saveAnswer(studentId, attemptId, questionOrder,
                request.getParameter("responseJson"), marked, reset);
        if (isAjax(request)) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("success", !result.isTimedOut());
            payload.put("timedOut", result.isTimedOut());
            payload.put("attemptedCount", result.getAttemptedCount());
            payload.put("notAttemptedCount", result.getNotAttemptedCount());
            payload.put("reviewCount", result.getReviewCount());
            payload.put("remainingSeconds", result.getRemainingSeconds());
            payload.put("redirectUrl", resultUrl(request, attemptId));
            sendJson(response, result.isTimedOut()
                    ? HttpServletResponse.SC_CONFLICT : HttpServletResponse.SC_OK, payload);
            return;
        }
        if (result.isTimedOut()) {
            response.sendRedirect(resultUrl(request, attemptId));
        } else {
            int nextQuestion = parsePositiveInt(request.getParameter("navQ"));
            response.sendRedirect(examUrl(request, attemptId,
                    nextQuestion > 0 ? nextQuestion : questionOrder));
        }
    }

    private void submit(HttpServletRequest request, HttpServletResponse response, int studentId)
            throws SQLException, IOException {
        long attemptId = parsePositiveLong(request.getParameter("attemptId"));
        boolean timeoutRequest = "timeout".equalsIgnoreCase(request.getParameter("submissionReason"));
        int questionOrder = parseRequiredPositiveInt(request.getParameter("questionOrder"), "Question");
        boolean marked = "true".equalsIgnoreCase(request.getParameter("markedForReview"));
        TestAttempt attempt = attemptDAO.submitAttempt(studentId, attemptId, questionOrder,
                request.getParameter("responseJson"), marked, timeoutRequest);
        if (attempt == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Examination attempt was not found.");
            return;
        }
        if (isAjax(request)) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("success", true);
            payload.put("resultUrl", resultUrl(request, attemptId));
            payload.put("status", attempt.getStatus());
            sendJson(response, HttpServletResponse.SC_OK, payload);
        } else {
            response.sendRedirect(resultUrl(request, attemptId));
        }
    }

    private Map<String, Object> errorPayload(String message, boolean timedOut, long remainingSeconds) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("success", false);
        payload.put("timedOut", timedOut);
        payload.put("message", message == null ? "The examination request failed." : message);
        payload.put("remainingSeconds", remainingSeconds);
        return payload;
    }

    private void sendJson(HttpServletResponse response, int status, Object payload) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(GSON.toJson(payload));
    }

    private boolean isAjax(HttpServletRequest request) {
        return "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))
                || (request.getHeader("Accept") != null
                && request.getHeader("Accept").toLowerCase(java.util.Locale.ROOT).contains("application/json"));
    }

    private int parsePositiveInt(String value) {
        if (value == null || value.trim().isEmpty()) {
            return 1;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Question number must be a positive number.", ex);
        }
        throw new IllegalArgumentException("Question number must be a positive number.");
    }

    private int parseRequiredPositiveInt(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(label + " selection is invalid.");
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed <= 0) {
                throw new IllegalArgumentException(label + " selection is invalid.");
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(label + " selection is invalid.", ex);
        }
    }

    private long parsePositiveLong(String value) {
        try {
            long parsed = Long.parseLong(value);
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
            // A malformed attempt id is treated as not found.
        }
        return -1;
    }

    private String examUrl(HttpServletRequest request, long attemptId, int questionOrder) {
        return request.getContextPath() + "/test-series?view=exam&attemptId="
                + attemptId + "&q=" + questionOrder;
    }

    private String resultUrl(HttpServletRequest request, long attemptId) {
        return request.getContextPath() + "/test-series?view=result&attemptId=" + attemptId;
    }

    private void flashError(HttpSession session, String message) {
        session.setAttribute(ERROR_FLASH_KEY, message);
    }
}
