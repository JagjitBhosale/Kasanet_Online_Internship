package com.onlineinternshipin.service;

import com.onlineinternshipin.model.TestAttempt;
import com.onlineinternshipin.model.User;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import javax.servlet.ServletContext;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

public class TestAttemptHistoryPdfService {
    private static final float PAGE_WIDTH = PDRectangle.LETTER.getHeight();
    private static final float PAGE_HEIGHT = PDRectangle.LETTER.getWidth();
    private static final float LEFT = 38;
    private static final float RIGHT = 38;
    private static final float BOTTOM = 36;
    private static final Color NAVY = new Color(26, 35, 126);
    private static final Color BLUE = new Color(37, 99, 235);
    private static final Color PALE_BLUE = new Color(239, 246, 255);
    private static final Color BORDER = new Color(219, 228, 240);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color GREEN = new Color(22, 101, 52);
    private static final Color RED = new Color(153, 27, 27);
    private static final float[] COLUMN_WIDTHS = {94, 78, 156, 110, 110, 168};
    private static final String[] COLUMN_LABELS = {
            "Attempt", "Test ID", "Completed (IST)", "Percentage", "Marks", "Result"
    };

    public byte[] generate(User profile, List<TestAttempt> attempts) throws IOException {
        return generate(profile, attempts, null);
    }

    public byte[] generate(User profile, List<TestAttempt> attempts,
                           ServletContext servletContext) throws IOException {
        List<TestAttempt> history = attempts == null
                ? java.util.Collections.<TestAttempt>emptyList() : attempts;
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            HistoryWriter writer = new HistoryWriter(document, servletContext);
            try {
                writer.writeReport(profile, history);
            } finally {
                writer.finish();
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private static final class HistoryWriter {
        private final PDDocument document;
        private final ServletContext servletContext;
        private PDPage page;
        private PDPageContentStream content;
        private int pageNumber;
        private int completedAttemptCount;
        private float y;

        private HistoryWriter(PDDocument document, ServletContext servletContext) {
            this.document = document;
            this.servletContext = servletContext;
        }

        private void writeReport(User profile, List<TestAttempt> attempts) throws IOException {
            completedAttemptCount = attempts.size();
            int passed = 0;
            for (TestAttempt attempt : attempts) {
                if (attempt.isPassed()) {
                    passed++;
                }
            }

            startPage(profile, false);
            drawProfile(profile);
            drawSummary(attempts.size(), passed, attempts.size() - passed);
            if (attempts.isEmpty()) {
                drawSectionTitle("TEST SERIES ATTEMPTS");
                drawText("No completed examinations are available yet.",
                        PDType1Font.HELVETICA, 10, MUTED, LEFT + 10, y - 8);
                y -= 32;
            } else {
                for (Map.Entry<String, List<TestAttempt>> series
                        : groupBySeries(attempts).entrySet()) {
                    List<TestAttempt> seriesAttempts = series.getValue();
                    if (y - 95 < BOTTOM) {
                        startPage(profile, true);
                    }
                    drawSeriesHeading(seriesAttempts, false);
                    drawTableHeader();
                    for (int i = 0; i < seriesAttempts.size(); i++) {
                        TestAttempt attempt = seriesAttempts.get(i);
                        List<List<String>> cells = rowCells(attempt);
                        float rowHeight = rowHeight(cells);
                        if (y - rowHeight < BOTTOM) {
                            startPage(profile, true);
                            drawSeriesHeading(seriesAttempts, true);
                            drawTableHeader();
                        }
                        drawRow(cells, rowHeight, i, 5);
                    }
                }
            }
            drawFooter(profile);
        }

        private LinkedHashMap<String, List<TestAttempt>> groupBySeries(
                List<TestAttempt> attempts) {
            LinkedHashMap<String, List<TestAttempt>> grouped =
                    new LinkedHashMap<String, List<TestAttempt>>();
            for (TestAttempt attempt : attempts) {
                String key = attempt.getTestSeriesId() > 0
                        ? "id:" + attempt.getTestSeriesId()
                        : "name:" + value(attempt.getTestSeriesShortName())
                                + "|" + value(attempt.getTestSeriesTitle());
                List<TestAttempt> seriesAttempts = grouped.get(key);
                if (seriesAttempts == null) {
                    seriesAttempts = new ArrayList<TestAttempt>();
                    grouped.put(key, seriesAttempts);
                }
                seriesAttempts.add(attempt);
            }
            return grouped;
        }

        private void startPage(User profile, boolean continuation) throws IOException {
            if (content != null) {
                drawFooter(profile);
                content.close();
            }
            page = new PDPage(new PDRectangle(PAGE_WIDTH, PAGE_HEIGHT));
            document.addPage(page);
            content = new PDPageContentStream(document, page);
            pageNumber++;
            String subtitle = "STUDENT RECORD | GENERATED " + java.time.LocalDate.now()
                    + (continuation ? " | CONTINUED" : "");
            y = TestReportPdfHeader.draw(document, page, content, servletContext,
                    LEFT, RIGHT, "OVERALL STUDENT TEST HISTORY REPORT", subtitle,
                    "COMPLETED ATTEMPTS: " + completedAttemptCount);
        }

        private void drawProfile(User profile) throws IOException {
            drawSectionTitle("STUDENT INFORMATION");
            float gap = 10;
            float totalWidth = PAGE_WIDTH - LEFT - RIGHT;
            float columnWidth = (totalWidth - (gap * 2)) / 3;
            float top = y;
            drawInfoCard("Student Name", studentName(profile), LEFT, top, columnWidth);
            drawInfoCard("Branch", profile == null ? null : profile.getBranch(),
                    LEFT + columnWidth + gap, top, columnWidth);
            drawInfoCard("College Name", profile == null ? null : profile.getCollegeName(),
                    LEFT + ((columnWidth + gap) * 2), top, columnWidth);
            y -= 55;
        }

        private void drawSummary(int total, int passed, int failed) throws IOException {
            drawSectionTitle("OVERALL SUMMARY");
            float gap = 10;
            float width = (PAGE_WIDTH - LEFT - RIGHT - (gap * 2)) / 3;
            float top = y;
            drawSummaryCard("Completed Attempts", String.valueOf(total), LEFT, top, width);
            drawSummaryCard("Passed", String.valueOf(passed), LEFT + width + gap, top, width);
            drawSummaryCard("Failed", String.valueOf(failed),
                    LEFT + ((width + gap) * 2), top, width);
            y -= 53;
        }

        private void drawSectionTitle(String title) throws IOException {
            drawText(title, PDType1Font.HELVETICA_BOLD, 9, NAVY, LEFT, y);
            y -= 18;
        }

        private void drawSeriesHeading(List<TestAttempt> seriesAttempts, boolean continued)
                throws IOException {
            y -= 16;
            TestAttempt firstAttempt = seriesAttempts.get(0);
            String shortName = value(firstAttempt.getTestSeriesShortName());
            String title = value(firstAttempt.getTestSeriesTitle());
            String seriesName = "Not provided".equals(shortName)
                    ? title : shortName + " - " + title;
            String heading = "TEST SERIES: " + seriesName;
            String attemptCount = seriesAttempts.size() + " "
                    + (seriesAttempts.size() == 1 ? "ATTEMPT" : "ATTEMPTS")
                    + (continued ? " | CONTINUED" : "");
            float countWidth = PDType1Font.HELVETICA_BOLD.getStringWidth(attemptCount)
                    * 8 / 1000f;
            float headingWidth = PAGE_WIDTH - LEFT - RIGHT - countWidth - 12;
            drawText(truncate(heading, PDType1Font.HELVETICA_BOLD, 9, headingWidth),
                    PDType1Font.HELVETICA_BOLD, 9, NAVY, LEFT, y);
            drawText(attemptCount, PDType1Font.HELVETICA_BOLD, 8, BLUE,
                    PAGE_WIDTH - RIGHT - countWidth, y);
            y -= 8;
            content.setStrokingColor(BORDER);
            content.setLineWidth(0.7f);
            content.moveTo(LEFT, y);
            content.lineTo(PAGE_WIDTH - RIGHT, y);
            content.stroke();
            y -= 15;
        }

        private void drawInfoCard(String label, String value, float x, float top, float width)
                throws IOException {
            float height = 42;
            content.setNonStrokingColor(PALE_BLUE);
            content.setStrokingColor(BORDER);
            content.addRect(x, top - height, width, height);
            content.fillAndStroke();
            drawText(label.toUpperCase(Locale.ROOT), PDType1Font.HELVETICA_BOLD,
                    7, MUTED, x + 9, top - 14);
            drawText(truncate(value(value), PDType1Font.HELVETICA_BOLD, 9, width - 18),
                    PDType1Font.HELVETICA_BOLD, 9, new Color(15, 23, 42),
                    x + 9, top - 30);
        }

        private void drawSummaryCard(String label, String amount, float x, float top, float width)
                throws IOException {
            float height = 39;
            content.setNonStrokingColor(Color.WHITE);
            content.setStrokingColor(BORDER);
            content.addRect(x, top - height, width, height);
            content.fillAndStroke();
            drawText(label, PDType1Font.HELVETICA, 8, MUTED, x + 10, top - 14);
            drawText(amount, PDType1Font.HELVETICA_BOLD, 13, BLUE, x + 10, top - 30);
        }

        private void drawTableHeader() throws IOException {
            float x = LEFT;
            float height = 25;
            content.setNonStrokingColor(NAVY);
            content.addRect(LEFT, y - height, PAGE_WIDTH - LEFT - RIGHT, height);
            content.fill();
            for (int i = 0; i < COLUMN_LABELS.length; i++) {
                drawText(COLUMN_LABELS[i], PDType1Font.HELVETICA_BOLD,
                        8, Color.WHITE, x + 7, y - 16);
                x += COLUMN_WIDTHS[i];
            }
            y -= height;
        }

        private List<List<String>> rowCells(TestAttempt attempt) throws IOException {
            List<List<String>> cells = new ArrayList<>();
            int attemptNumber = attempt.getAttemptNumber();
            int attemptCount = Math.max(attempt.getSeriesAttemptCount(), attemptNumber);
            cells.add(wrap(attemptNumber > 0
                    ? attemptNumber + " of " + attemptCount : "Not available",
                    COLUMN_WIDTHS[0] - 14));
            cells.add(wrap(String.valueOf(attempt.getAttemptId()), COLUMN_WIDTHS[1] - 14));
            cells.add(wrap(formatDate(attempt.getSubmittedAt()), COLUMN_WIDTHS[2] - 14));
            cells.add(wrap(formatPercentage(attempt.getPercentage()), COLUMN_WIDTHS[3] - 14));
            cells.add(wrap(value(attempt.getTotalMarks()) + " / " + value(attempt.getMaxMarks()),
                    COLUMN_WIDTHS[4] - 14));
            cells.add(wrap(attempt.isPassed() ? "PASS" : "FAIL", COLUMN_WIDTHS[5] - 14));
            return cells;
        }

        private float rowHeight(List<List<String>> cells) {
            int lineCount = 1;
            for (List<String> cell : cells) {
                lineCount = Math.max(lineCount, cell.size());
            }
            return Math.max(30, 12 + (lineCount * 11));
        }

        private void drawRow(List<List<String>> cells, float height, int rowIndex,
                             int resultColumn)
                throws IOException {
            float rowTop = y;
            content.setNonStrokingColor(rowIndex % 2 == 0 ? Color.WHITE : PALE_BLUE);
            content.setStrokingColor(BORDER);
            content.setLineWidth(0.5f);
            content.addRect(LEFT, rowTop - height, PAGE_WIDTH - LEFT - RIGHT, height);
            content.fillAndStroke();

            float x = LEFT;
            for (int i = 0; i < cells.size(); i++) {
                Color textColor = i == resultColumn
                        ? (cells.get(i).get(0).equals("PASS") ? GREEN : RED)
                        : new Color(30, 41, 59);
                float textY = rowTop - 15;
                for (String line : cells.get(i)) {
                    drawText(line, i == resultColumn ? PDType1Font.HELVETICA_BOLD : PDType1Font.HELVETICA,
                            8, textColor, x + 7, textY);
                    textY -= 11;
                }
                x += COLUMN_WIDTHS[i];
            }
            y -= height;
        }

        private void drawFooter(User profile) throws IOException {
            float footerY = 20;
            content.setStrokingColor(BORDER);
            content.setLineWidth(0.6f);
            content.moveTo(LEFT, footerY + 10);
            content.lineTo(PAGE_WIDTH - RIGHT, footerY + 10);
            content.stroke();
            drawText("Student: " + studentName(profile) + "     |     Page " + pageNumber,
                    PDType1Font.HELVETICA, 7, MUTED, LEFT, footerY);
        }

        private String studentName(User profile) {
            if (profile == null) {
                return "Not provided";
            }
            String firstName = profile.getFirstName() == null ? "" : profile.getFirstName().trim();
            String lastName = profile.getLastName() == null ? "" : profile.getLastName().trim();
            String fullName = (firstName + " " + lastName).trim();
            return fullName.isEmpty() ? "Not provided" : fullName;
        }

        private void drawText(String text, PDFont font, float size, Color color,
                              float x, float baseline) throws IOException {
            content.beginText();
            content.setFont(font, size);
            content.setNonStrokingColor(color);
            content.newLineAtOffset(x, baseline);
            content.showText(toPdfText(text));
            content.endText();
        }

        private List<String> wrap(String text, float maxWidth) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : toPdfText(text).split("\\s+")) {
                if (word.isEmpty()) {
                    continue;
                }
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (PDType1Font.HELVETICA.getStringWidth(candidate) * 8 / 1000f > maxWidth
                        && line.length() > 0) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                if (line.length() > 0) {
                    line.append(' ');
                }
                line.append(word);
            }
            lines.add(line.toString());
            return lines;
        }

        private String truncate(String text, PDFont font, float size, float width)
                throws IOException {
            if (font.getStringWidth(text) * size / 1000f <= width) {
                return text;
            }
            String shortened = text;
            while (!shortened.isEmpty()
                    && font.getStringWidth(shortened + "...") * size / 1000f > width) {
                shortened = shortened.substring(0, shortened.length() - 1);
            }
            return shortened + "...";
        }

        private void finish() throws IOException {
            if (content != null) {
                content.close();
                content = null;
            }
        }

        private static String value(Object value) {
            if (value == null) {
                return "Not provided";
            }
            String text = String.valueOf(value);
            return text.trim().isEmpty() ? "Not provided" : text.trim();
        }

        private static String formatPercentage(java.math.BigDecimal percentage) {
            if (percentage == null) {
                return "Not available";
            }
            DecimalFormat format = new DecimalFormat("0.00",
                    DecimalFormatSymbols.getInstance(Locale.US));
            return format.format(percentage) + "%";
        }

        private static String formatDate(Date date) {
            if (date == null) {
                return "Not available";
            }
            SimpleDateFormat format = new SimpleDateFormat("dd MMM yyyy, hh:mm a",
                    Locale.ENGLISH);
            format.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
            return format.format(date);
        }

        private static String toPdfText(String text) {
            String normalized = Normalizer.normalize(text == null ? "" : text,
                    Normalizer.Form.NFKD).replaceAll("\\p{M}", "");
            return normalized.replace('\r', ' ').replace('\n', ' ')
                    .replaceAll("[^\\x20-\\x7E]", "?");
        }
    }
}
