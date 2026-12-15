package com.onlineinternshipin.service;

import com.onlineinternshipin.model.TestAttempt;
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
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class TestScoreReportPdfService {
    private static final float LEFT_MARGIN = 48;
    private static final float RIGHT_MARGIN = 48;
    private static final float COLUMN_GAP = 12;
    private static final Color NAVY = new Color(26, 35, 126);
    private static final Color BLUE = new Color(37, 99, 235);
    private static final Color LIGHT_BLUE = new Color(239, 246, 255);
    private static final Color BORDER = new Color(219, 228, 240);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color GREEN = new Color(22, 101, 52);
    private static final Color RED = new Color(153, 27, 27);

    public byte[] generate(TestAttempt attempt) throws IOException {
        return generate(attempt, null);
    }

    public byte[] generate(TestAttempt attempt, ServletContext servletContext) throws IOException {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ReportWriter writer = new ReportWriter(document, attempt, servletContext);
            try {
                writer.writeReport(attempt);
            } finally {
                writer.finish();
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private static final class ReportWriter {
        private final PDDocument document;
        private final TestAttempt attempt;
        private final PDPage page;
        private final PDPageContentStream content;
        private final float pageWidth;
        private float y;

        private ReportWriter(PDDocument document, TestAttempt attempt,
                             ServletContext servletContext) throws IOException {
            this.document = document;
            this.attempt = attempt;
            this.page = new PDPage(PDRectangle.LETTER);
            this.document.addPage(page);
            this.content = new PDPageContentStream(document, page);
            this.pageWidth = page.getMediaBox().getWidth();
            drawHeader(servletContext);
        }

        private void writeReport(TestAttempt attempt) throws IOException {
            float fullWidth = pageWidth - LEFT_MARGIN - RIGHT_MARGIN;
            float columnWidth = (fullWidth - COLUMN_GAP) / 2;

            writeSectionHeading("STUDENT INFORMATION");
            writeCardRow(
                    new Field("Student Name", value(attempt.getStudentName()), columnWidth),
                    new Field("Branch", value(attempt.getStudentBranch()), columnWidth));
            writeCardRow(new Field("College Name", value(attempt.getCollegeName()), fullWidth), null);

            writeSectionHeading("TEST DETAILS");
            writeCardRow(new Field("Test Series", value(attempt.getTestSeriesTitle())
                    + " (" + value(attempt.getTestSeriesShortName()) + ")", fullWidth), null);
            writeCardRow(
                    new Field("Test ID", String.valueOf(attempt.getAttemptId()), columnWidth),
                    new Field("Test Series ID", String.valueOf(attempt.getTestSeriesId()), columnWidth));
            String attemptLabel = attempt.getAttemptNumber() > 0
                    ? "Attempt " + attempt.getAttemptNumber() + " of "
                            + Math.max(attempt.getSeriesAttemptCount(), attempt.getAttemptNumber())
                    : "Attempt";
            writeCardRow(
                    new Field("Attempt", attemptLabel, columnWidth),
                    new Field("Completed On", formatDate(attempt.getSubmittedAt()), columnWidth));

            writeSectionHeading("ASSESSMENT BREAKDOWN");
            writeCardRow(
                    new Field("Questions Attempted", attempt.getQuestionsAttempted()
                            + " / " + attempt.getTotalQuestions(), columnWidth),
                    new Field("Correct Answers", String.valueOf(attempt.getCorrectAnswers()),
                            columnWidth));
            writeCardRow(
                    new Field("Wrong Answers", String.valueOf(attempt.getIncorrectAnswers()),
                            columnWidth),
                    new Field("Marks Obtained", value(attempt.getTotalMarks()) + " / "
                            + value(attempt.getMaxMarks()), columnWidth));

            writeSectionHeading("FINAL RESULT");
            drawResultCard(attempt, fullWidth);
        }

        private void drawHeader(ServletContext servletContext) throws IOException {
            y = TestReportPdfHeader.draw(document, page, content, servletContext,
                    LEFT_MARGIN, RIGHT_MARGIN, "INDIVIDUAL TEST RESULT REPORT",
                    "STUDENT RECORD | GENERATED " + java.time.LocalDate.now(),
                    "TEST ID: " + attempt.getAttemptId()
                            + " | TEST SERIES ID: " + attempt.getTestSeriesId());
        }

        private void writeSectionHeading(String title) throws IOException {
            y -= 12;
            drawText(title, PDType1Font.HELVETICA_BOLD, 10, NAVY, LEFT_MARGIN, y);
            y -= 7;
            content.setStrokingColor(BORDER);
            content.setLineWidth(0.8f);
            content.moveTo(LEFT_MARGIN, y);
            content.lineTo(pageWidth - RIGHT_MARGIN, y);
            content.stroke();
            y -= 19;
        }

        private void writeCardRow(Field first, Field second) throws IOException {
            float firstHeight = cardHeight(first);
            float rowHeight = second == null ? firstHeight : Math.max(firstHeight, cardHeight(second));
            drawCard(first, LEFT_MARGIN, y, rowHeight);
            if (second != null) {
                float secondX = LEFT_MARGIN + first.width + COLUMN_GAP;
                drawCard(second, secondX, y, rowHeight);
            }
            y -= rowHeight + 8;
        }

        private float cardHeight(Field field) throws IOException {
            List<String> lines = wrap(value(field.value), PDType1Font.HELVETICA_BOLD,
                    10, field.width - 24);
            return Math.max(42, 30 + (lines.size() * 11));
        }

        private void drawCard(Field field, float x, float top, float height) throws IOException {
            content.setNonStrokingColor(Color.WHITE);
            content.setStrokingColor(BORDER);
            content.setLineWidth(0.8f);
            content.addRect(x, top - height, field.width, height);
            content.fillAndStroke();

            drawText(field.label.toUpperCase(Locale.ROOT), PDType1Font.HELVETICA_BOLD,
                    8, MUTED, x + 12, top - 14);
            List<String> lines = wrap(value(field.value), PDType1Font.HELVETICA_BOLD,
                    10, field.width - 24);
            float textY = top - 29;
            for (String line : lines) {
                drawText(line, PDType1Font.HELVETICA_BOLD, 10, new Color(15, 23, 42),
                        x + 12, textY);
                textY -= 11;
            }
        }

        private void drawResultCard(TestAttempt attempt, float width) throws IOException {
            float height = 80;
            float bottom = y - height;
            content.setNonStrokingColor(LIGHT_BLUE);
            content.setStrokingColor(BORDER);
            content.setLineWidth(0.8f);
            content.addRect(LEFT_MARGIN, bottom, width, height);
            content.fillAndStroke();

            boolean passed = attempt.isPassed();
            Color resultColor = passed ? GREEN : RED;
            String result = passed ? "PASS" : "FAIL";
            float statusX = LEFT_MARGIN + 22;
            drawText("STATUS", PDType1Font.HELVETICA_BOLD, 8, MUTED,
                    statusX, bottom + 57);
            drawText(result, PDType1Font.HELVETICA_BOLD, 19, resultColor,
                    statusX, bottom + 29);

            float percentageX = LEFT_MARGIN + 160;
            drawText("PERCENTAGE", PDType1Font.HELVETICA_BOLD, 8, MUTED,
                    percentageX, bottom + 61);
            drawText(formatPercentage(attempt.getPercentage()), PDType1Font.HELVETICA_BOLD,
                    22, NAVY, percentageX, bottom + 36);
            drawText("Passing score: " + value(attempt.getPassingPercentage()) + "%",
                    PDType1Font.HELVETICA, 9, MUTED, percentageX, bottom + 19);
            y = bottom;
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

        private List<String> wrap(String text, PDFont font, float fontSize, float maxWidth)
                throws IOException {
            List<String> lines = new ArrayList<>();
            for (String paragraph : text.split("\\n", -1)) {
                StringBuilder line = new StringBuilder();
                for (String word : paragraph.split("\\s+")) {
                    if (word.isEmpty()) {
                        continue;
                    }
                    String candidate = line.length() == 0 ? word : line + " " + word;
                    if (font.getStringWidth(candidate) * fontSize / 1000f > maxWidth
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
            }
            return lines;
        }

        private void finish() throws IOException {
            content.close();
        }

        private static String value(Object value) {
            if (value == null) {
                return "Not provided";
            }
            String text = String.valueOf(value);
            return text.trim().isEmpty() ? "Not provided" : toPdfText(text.trim());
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
            SimpleDateFormat format = new SimpleDateFormat("dd MMM yyyy, hh:mm a 'IST'",
                    Locale.ENGLISH);
            format.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
            return format.format(date);
        }

        private static String toPdfText(String text) {
            String normalized = Normalizer.normalize(text == null ? "" : text,
                    Normalizer.Form.NFKD).replaceAll("\\p{M}", "");
            return normalized.replace('\r', '\n').replaceAll("[^\\x20-\\x7E\\n]", "?");
        }
    }

    private static final class Field {
        private final String label;
        private final String value;
        private final float width;

        private Field(String label, String value, float width) {
            this.label = label;
            this.value = value;
            this.width = width;
        }
    }
}
