package com.onlineinternshipin.controller;

import com.onlineinternshipin.dao.TestSeriesDAO;
import com.onlineinternshipin.model.TestMediaAsset;
import com.onlineinternshipin.service.TestMediaStorageService;
import com.onlineinternshipin.utility.SessionUtil;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

public class TestMediaServlet extends HttpServlet {
    private final TestSeriesDAO seriesDAO = new TestSeriesDAO();
    private final TestMediaStorageService mediaStorage = new TestMediaStorageService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!SessionUtil.requireLogin(request, response)) {
            return;
        }
        try {
            long assetId = parsePositiveLong(request.getParameter("id"));
            TestMediaAsset asset = seriesDAO.getMediaAsset(assetId);
            if (asset == null || !isAuthorized(request, assetId)) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            String mediaType = asset.getMediaType();
            if (!"image/png".equals(mediaType) && !"image/jpeg".equals(mediaType)
                    && !"image/gif".equals(mediaType)) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            Path file = mediaStorage.resolveStoredPath(request.getServletContext(),
                    asset.getStorageKey());
            if (!Files.isRegularFile(file) || Files.size(file) > TestMediaStorageService.MAX_IMAGE_BYTES) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            response.setContentType(mediaType);
            response.setContentLengthLong(Files.size(file));
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setHeader("Cache-Control", "private, no-store");
            try (java.io.InputStream input = Files.newInputStream(file);
                 java.io.OutputStream output = response.getOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
            }
        } catch (IllegalArgumentException ex) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
        } catch (SQLException ex) {
            throw new ServletException("Question media could not be loaded.", ex);
        }
    }

    private boolean isAuthorized(HttpServletRequest request, long assetId) throws SQLException {
        if (SessionUtil.isAdmin(request)) {
            return seriesDAO.isBankMedia(assetId);
        }
        if (!SessionUtil.isStudent(request)) {
            return false;
        }
        long attemptId = parsePositiveLong(request.getParameter("attemptId"));
        Integer studentId = SessionUtil.getUserId(request);
        return attemptId > 0 && studentId != null
                && seriesDAO.isAttemptMedia(assetId, attemptId, studentId);
    }

    private long parsePositiveLong(String value) {
        if (value == null) {
            return -1;
        }
        try {
            long parsed = Long.parseLong(value);
            return parsed > 0 ? parsed : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }
}
