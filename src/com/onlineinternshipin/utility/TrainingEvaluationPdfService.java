package com.onlineinternshipin.utility;

import com.onlineinternshipin.model.TrainingEvaluationReport;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import javax.imageio.ImageIO;
import javax.servlet.ServletContext;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TrainingEvaluationPdfService {

    private static final int RENDER_DPI = 180;
    private static final float PAGE_W = PDRectangle.A4.getWidth();
    private static final float PAGE_H = PDRectangle.A4.getHeight();
    private static final float MARGIN_LEFT = 54f;
    private static final float MARGIN_RIGHT = 54f;
    private static final float CONTENT_W = PAGE_W - MARGIN_LEFT - MARGIN_RIGHT;
    private static final float HEADER_H = 70f;
    private static final float FOOTER_H = 24f;
    private static final float CONTENT_TOP = HEADER_H + 14f;
    private static final float HEADER_IMG_H = CONTENT_W / (1299f / 130f);
    private static final Color KASNET_ORANGE = new Color(0xE8, 0x60, 0x1C);
    private static final Color KASNET_DARK = new Color(0x27, 0x2F, 0x64);
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMMM uuuu", Locale.ENGLISH);
    private static final String PATH_HEADER = "/WEB-INF/company-header.jpg";
    private static final String PATH_STAMP = "/WEB-INF/company-stamp.jpg";
    private static final String PATH_SIGNATURE = "/WEB-INF/company-signature.jpg";

    private volatile BufferedImage cachedHeader;
    private volatile BufferedImage cachedStamp;
    private volatile BufferedImage cachedSignature;

    public byte[] generate(ServletContext context, TrainingEvaluationReport report) throws IOException {
        loadImages(context);
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            addPage(document, renderPage1(report));
            addPage(document, renderPage2());
            addPage(document, renderPage3(report));
            document.save(output);
            return output.toByteArray();
        }
    }

    private void loadImages(ServletContext context) throws IOException {
        if (cachedHeader != null) return;
        synchronized (this) {
            if (cachedHeader != null) return;
            cachedHeader = loadImage(context, PATH_HEADER);
            cachedStamp = loadImage(context, PATH_STAMP);
            cachedSignature = loadImage(context, PATH_SIGNATURE);
        }
    }

    private static BufferedImage loadImage(ServletContext context, String path) throws IOException {
        try (InputStream input = context.getResourceAsStream(path)) {
            return input == null ? null : ImageIO.read(input);
        }
    }

    private static void addPage(PDDocument document, BufferedImage image) throws IOException {
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        PDImageXObject pageImage = JPEGFactory.createFromImage(document, image, 0.93f);
        try (PDPageContentStream content = new PDPageContentStream(document, page)) {
            content.drawImage(pageImage, 0, 0, PAGE_W, PAGE_H);
        } finally {
            image.flush();
        }
    }

    private BufferedImage renderPage1(TrainingEvaluationReport report) {
        BufferedImage image = newPage();
        Graphics2D graphics = gfx(image);
        drawHeaderFooter(graphics);

        float y = CONTENT_TOP + 6;
        drawCentred(graphics, "TRAINING EVALUATION REPORT & COMPANY RECOMMENDATION",
                y, font(Font.BOLD, 13), KASNET_DARK);
        y += 7;
        graphics.setColor(KASNET_ORANGE);
        graphics.setStroke(new BasicStroke(1.4f));
        graphics.draw(new Line2D.Float(MARGIN_LEFT, y, PAGE_W - MARGIN_RIGHT, y));
        graphics.setColor(Color.BLACK);
        y += 15;

        y = sectionHeader(graphics, "1.  Student Information", y);
        y = fieldRow(graphics, "Student Name", report.studentName, y);
        y = fieldRow(graphics, "College Name", report.collegeName, y);
        y = fieldRow(graphics, "Branch / Department", report.branchDepartment, y);
        y = fieldRow(graphics, "City", report.city, y);
        y = fieldRow(graphics, "Training Duration", report.trainingDuration, y);
        y += 5;

        y = sectionHeader(graphics, "2.  Global Certification Details", y);
        y = fieldRow(graphics, "Global Certification Name", report.certificationName, y);
        y = fieldRow(graphics, "Certification Score", report.certificationScore, y);
        y = fieldRow(graphics, "Date of Achievement", DATE_FMT.format(report.certificationDate), y);
        y += 5;

        y = sectionHeader(graphics, "3.  Training Performance Evaluation", y);
        y += 2;
        y = drawEvaluationTable(graphics, report, y);
        y += 12;
        graphics.setFont(font(Font.BOLD, 10));
        graphics.setColor(KASNET_DARK);
        String overall = "Overall Rating:  " + report.overallRating.stripTrailingZeros().toPlainString() + " / 5";
        graphics.drawString(overall, MARGIN_LEFT, y);
        drawStars(graphics, (int) Math.round(report.overallRating.doubleValue()),
                MARGIN_LEFT + graphics.getFontMetrics().stringWidth(overall) + 10, y - 9, 11);

        graphics.dispose();
        return image;
    }

    private BufferedImage renderPage2() {
        BufferedImage image = newPage();
        Graphics2D graphics = gfx(image);
        drawHeaderFooter(graphics);
        float y = CONTENT_TOP + 4;

        y = sectionHeader(graphics, "4.  Overall Performance Assessment", y);
        y += 2;
        y = paragraph(graphics, "The candidate has participated in the Training program conducted by KasNet "
                + "Technologies Pvt. Ltd. and has demonstrated commitment to learning, professional "
                + "discipline, and project-based development.", y);
        y += 6;
        y = paragraph(graphics, "The candidate's performance has been assessed based on attendance, "
                + "punctuality, understanding of project requirements, assignment completion, technical "
                + "implementation, documentation, presentation, and global certification achievements.", y);
        y += 6;
        y = paragraph(graphics, "The above ratings reflect the candidate's evaluated performance during the "
                + "internship period.", y);
        y += 14;

        y = sectionHeader(graphics, "5.  Recommendation to the Company", y);
        y += 2;
        y = paragraph(graphics, "Based on the candidate's Training evaluation, project work, technical "
                + "competencies, and professional conduct, KasNet Technologies Pvt. Ltd. recommends the "
                + "candidate for consideration for suitable entry-level employment opportunities.", y);
        y += 6;
        y = paragraph(graphics, "The candidate may be considered for relevant roles in Software Development, "
                + "Cloud Computing, Data Analytics, Business Intelligence, or other suitable IT domains, "
                + "depending on the candidate's demonstrated skills, qualifications, and the company's "
                + "requirements.", y);
        y += 6;
        paragraph(graphics, "We encourage the candidate to continue developing technical expertise, "
                + "communication skills, problem-solving abilities, and professional competencies to "
                + "succeed in the corporate environment.", y);

        graphics.dispose();
        return image;
    }

    private BufferedImage renderPage3(TrainingEvaluationReport report) {
        BufferedImage image = newPage();
        Graphics2D graphics = gfx(image);
        drawHeaderFooter(graphics);
        float y = CONTENT_TOP + 4;

        y = sectionHeader(graphics, "6.  Final Recommendation", y);
        y = fieldRow(graphics, "Training Status", report.trainingStatus, y);
        y = fieldRow(graphics, "Company Recommendation", report.companyRecommendation, y);
        y = fieldRow(graphics, "Key Strengths", report.keyStrengths, y);
        y = fieldRow(graphics, "Areas for Improvement", report.improvementAreas, y);
        y = fieldRow(graphics, "Evaluator's Remarks", report.evaluatorRemarks, y);
        y += 12;

        graphics.setFont(font(Font.BOLD, 10));
        graphics.setColor(KASNET_DARK);
        graphics.drawString("For KasNet Technologies Pvt. Ltd.", MARGIN_LEFT, y);
        y += 5;

        float imageWidth = 130f;
        float signatureHeight = cachedSignature == null ? 60f
                : imageWidth * cachedSignature.getHeight() / (float) cachedSignature.getWidth();
        float stampSize = 100f;
        float imageY = y + 4;
        if (cachedSignature != null) {
            drawImage(graphics, cachedSignature, MARGIN_LEFT, imageY, imageWidth, signatureHeight);
        }
        if (cachedStamp != null) {
            drawImage(graphics, cachedStamp, PAGE_W - MARGIN_RIGHT - stampSize, imageY, stampSize, stampSize);
        }

        float detailsY = imageY + Math.max(signatureHeight, stampSize) + 8;
        detailsY = miniField(graphics, "Evaluator Name", report.evaluatorName, detailsY);
        detailsY = miniField(graphics, "Designation", report.designation, detailsY);
        detailsY = miniField(graphics, "Signature", report.signature, detailsY);
        miniField(graphics, "Date", DATE_FMT.format(report.evaluationDate), detailsY);

        graphics.dispose();
        return image;
    }

    private void drawHeaderFooter(Graphics2D graphics) {
        if (cachedHeader != null) {
            drawImage(graphics, cachedHeader, MARGIN_LEFT, 10f, CONTENT_W, HEADER_IMG_H);
        } else {
            drawCentred(graphics, "KasNet Technologies Pvt. Ltd.", 36f, font(Font.BOLD, 14), KASNET_DARK);
        }

        graphics.setColor(KASNET_DARK);
        graphics.setStroke(new BasicStroke(1.1f));
        graphics.draw(new Line2D.Float(MARGIN_LEFT, HEADER_H + 1f, PAGE_W - MARGIN_RIGHT, HEADER_H + 1f));

        float barY = PAGE_H - FOOTER_H;
        graphics.setColor(KASNET_ORANGE);
        graphics.fillRect(Math.round(MARGIN_LEFT), Math.round(barY),
                Math.round(CONTENT_W), Math.round(FOOTER_H));
        graphics.setFont(font(Font.BOLD, 11));
        graphics.setColor(Color.WHITE);
        FontMetrics metrics = graphics.getFontMetrics();
        String url = "www.kasnetinc.com";
        graphics.drawString(url, (PAGE_W - metrics.stringWidth(url)) / 2f,
                barY + FOOTER_H / 2f + metrics.getAscent() / 2f - 1f);
        graphics.setColor(Color.BLACK);
        graphics.setStroke(new BasicStroke(0.5f));
    }

    private float sectionHeader(Graphics2D graphics, String text, float y) {
        graphics.setColor(KASNET_ORANGE);
        graphics.fillRect(Math.round(MARGIN_LEFT), Math.round(y - 11f), 3, 15);
        graphics.setFont(font(Font.BOLD, 11));
        graphics.setColor(KASNET_DARK);
        graphics.drawString(text, MARGIN_LEFT + 8f, y);
        y += 3;
        graphics.setColor(new Color(0xCC, 0xCC, 0xCC));
        graphics.setStroke(new BasicStroke(0.4f));
        graphics.draw(new Line2D.Float(MARGIN_LEFT, y, PAGE_W - MARGIN_RIGHT, y));
        graphics.setColor(Color.BLACK);
        return y + 11;
    }

    private float fieldRow(Graphics2D graphics, String label, String value, float y) {
        Font labelFont = font(Font.BOLD, 9);
        Font valueFont = font(Font.PLAIN, 9);
        float labelWidth = 148f;
        float valueX = MARGIN_LEFT + labelWidth;
        float valueWidth = PAGE_W - MARGIN_RIGHT - valueX;

        graphics.setFont(labelFont);
        graphics.setColor(KASNET_DARK);
        graphics.drawString(label + " :", MARGIN_LEFT, y);
        graphics.setFont(valueFont);
        graphics.setColor(Color.BLACK);
        List<String> lines = wrap(value == null ? "" : value, graphics.getFontMetrics(valueFont), valueWidth);
        if (lines.isEmpty()) lines.add("");
        float lineY = y;
        for (String line : lines) {
            graphics.drawString(line, valueX, lineY);
            graphics.setColor(new Color(0xBB, 0xBB, 0xBB));
            graphics.setStroke(new BasicStroke(0.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    1f, new float[] {2f, 2f}, 0f));
            graphics.draw(new Line2D.Float(valueX, lineY + 2.5f, valueX + valueWidth, lineY + 2.5f));
            graphics.setStroke(new BasicStroke(0.5f));
            graphics.setColor(Color.BLACK);
            lineY += 13f;
        }
        return Math.max(y + 17f, lineY + 2f);
    }

    private float miniField(Graphics2D graphics, String label, String value, float y) {
        graphics.setFont(font(Font.BOLD, 9));
        graphics.setColor(KASNET_DARK);
        graphics.drawString(label + ":", MARGIN_LEFT, y);
        graphics.setFont(font(Font.PLAIN, 9));
        graphics.setColor(Color.BLACK);
        graphics.drawString(value == null ? "" : value, MARGIN_LEFT + 90f, y);
        return y + 14f;
    }

    private float paragraph(Graphics2D graphics, String text, float y) {
        Font paragraphFont = font(Font.PLAIN, 10);
        graphics.setFont(paragraphFont);
        graphics.setColor(Color.BLACK);
        FontMetrics metrics = graphics.getFontMetrics(paragraphFont);
        List<String> lines = wrap(text, metrics, CONTENT_W);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (i == lines.size() - 1) {
                graphics.drawString(line, MARGIN_LEFT, y);
            } else {
                drawJustified(graphics, line, metrics, MARGIN_LEFT, y, CONTENT_W);
            }
            y += 14f;
        }
        return y;
    }

    private void drawJustified(Graphics2D graphics, String line, FontMetrics metrics,
                               float x, float y, float maxWidth) {
        String[] words = line.trim().split(" +");
        if (words.length <= 1) {
            graphics.drawString(line, x, y);
            return;
        }
        float wordWidth = 0f;
        for (String word : words) {
            wordWidth += metrics.stringWidth(word);
        }
        float gap = (maxWidth - wordWidth) / (words.length - 1);
        float currentX = x;
        for (String word : words) {
            graphics.drawString(word, currentX, y);
            currentX += metrics.stringWidth(word) + gap;
        }
    }

    private float drawEvaluationTable(Graphics2D graphics, TrainingEvaluationReport report, float top) {
        int rowCount = TrainingEvaluationReport.CRITERIA.length + 1;
        float rowHeight = 19f;
        float firstColumn = MARGIN_LEFT;
        float secondColumn = MARGIN_LEFT + CONTENT_W * 0.59f;
        float thirdColumn = MARGIN_LEFT + CONTENT_W * 0.80f;
        float tableHeight = rowHeight * rowCount;

        graphics.setColor(KASNET_DARK);
        graphics.fillRect(Math.round(firstColumn), Math.round(top), Math.round(CONTENT_W), Math.round(rowHeight));
        graphics.setStroke(new BasicStroke(0.7f));
        graphics.drawRect(Math.round(firstColumn), Math.round(top), Math.round(CONTENT_W), Math.round(tableHeight));
        for (float x : new float[] {secondColumn, thirdColumn}) {
            graphics.draw(new Line2D.Float(x, top, x, top + tableHeight));
        }
        graphics.setColor(new Color(0xCC, 0xCC, 0xCC));
        graphics.setStroke(new BasicStroke(0.4f));
        for (int row = 1; row < rowCount; row++) {
            float y = top + rowHeight * row;
            graphics.draw(new Line2D.Float(firstColumn, y, firstColumn + CONTENT_W, y));
        }

        Font headerFont = font(Font.BOLD, 8.5f);
        graphics.setColor(Color.WHITE);
        drawCenteredCell(graphics, "Evaluation Criteria", firstColumn + 5, top,
                secondColumn - firstColumn - 10, rowHeight, headerFont);
        drawCenteredCell(graphics, "Status", secondColumn + 4, top,
                thirdColumn - secondColumn - 8, rowHeight, headerFont);
        drawCenteredCell(graphics, "Rating (1-5)", thirdColumn + 4, top,
                firstColumn + CONTENT_W - thirdColumn - 8, rowHeight, headerFont);

        Color alternate = new Color(0xF4, 0xF7, 0xFF);
        Font bodyFont = font(Font.PLAIN, 8.5f);
        for (int index = 0; index < TrainingEvaluationReport.CRITERIA.length; index++) {
            float rowTop = top + rowHeight * (index + 1);
            graphics.setColor(index % 2 == 0 ? Color.WHITE : alternate);
            graphics.fillRect(Math.round(firstColumn) + 1, Math.round(rowTop) + 1,
                    Math.round(CONTENT_W) - 1, Math.round(rowHeight) - 1);
            graphics.setColor(Color.BLACK);
            drawCenteredCell(graphics, TrainingEvaluationReport.CRITERIA[index],
                    firstColumn + 5, rowTop, secondColumn - firstColumn - 10, rowHeight, bodyFont);
            drawCenteredCell(graphics, report.evaluations.get(index).status,
                    secondColumn + 4, rowTop, thirdColumn - secondColumn - 8, rowHeight, bodyFont);
            drawRatingBadge(graphics, report.evaluations.get(index).rating, thirdColumn, rowTop,
                    firstColumn + CONTENT_W - thirdColumn, rowHeight);
        }
        return top + tableHeight;
    }

    private void drawRatingBadge(Graphics2D graphics, int rating, float cellX, float cellY,
                                 float cellWidth, float cellHeight) {
        Color background = rating >= 5 ? new Color(0x27, 0xAE, 0x60)
                : rating >= 4 ? new Color(0x2E, 0x86, 0xC1)
                : rating >= 3 ? new Color(0xF3, 0x9C, 0x12) : new Color(0xC0, 0x39, 0x2B);
        float badgeWidth = 20f;
        float badgeHeight = 11f;
        float badgeX = cellX + (cellWidth - badgeWidth) / 2f;
        float badgeY = cellY + (cellHeight - badgeHeight) / 2f;
        graphics.setColor(background);
        graphics.fillRoundRect(Math.round(badgeX), Math.round(badgeY),
                Math.round(badgeWidth), Math.round(badgeHeight), 4, 4);
        graphics.setFont(font(Font.BOLD, 8f));
        graphics.setColor(Color.WHITE);
        FontMetrics metrics = graphics.getFontMetrics();
        String text = String.valueOf(rating);
        graphics.drawString(text, badgeX + (badgeWidth - metrics.stringWidth(text)) / 2f,
                badgeY + (badgeHeight + metrics.getAscent() - metrics.getDescent()) / 2f - 1f);
    }

    private void drawCenteredCell(Graphics2D graphics, String text, float x, float rowTop,
                                  float maxWidth, float rowHeight, Font font) {
        Font fitted = font;
        float size = font.getSize2D();
        FontMetrics metrics = graphics.getFontMetrics(fitted);
        while (metrics.stringWidth(text) > maxWidth && size > 6f) {
            size = Math.max(6f, size - 0.5f);
            fitted = font.deriveFont(size);
            metrics = graphics.getFontMetrics(fitted);
        }
        graphics.setFont(fitted);
        graphics.drawString(text, x, rowTop + (rowHeight + metrics.getAscent() - metrics.getDescent()) / 2f - 1f);
    }

    private void drawStars(Graphics2D graphics, int rating, float x, float y, float size) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int index = 0; index < 5; index++) {
            graphics.setColor(index < rating ? new Color(0xF3, 0x9C, 0x12) : new Color(0xCC, 0xCC, 0xCC));
            drawStar(graphics, x + index * (size + 2), y, size);
        }
    }

    private void drawStar(Graphics2D graphics, float centerX, float centerY, float size) {
        int[] x = new int[10];
        int[] y = new int[10];
        float outer = size / 2f;
        float inner = outer * 0.4f;
        for (int point = 0; point < 10; point++) {
            double angle = Math.PI / 2 + point * Math.PI / 5;
            float radius = point % 2 == 0 ? outer : inner;
            x[point] = Math.round(centerX + radius * (float) Math.cos(angle));
            y[point] = Math.round(centerY + size / 2f - radius * (float) Math.sin(angle));
        }
        graphics.fillPolygon(x, y, 10);
    }

    private void drawImage(Graphics2D graphics, BufferedImage image, float x, float y, float width, float height) {
        graphics.drawImage(image, Math.round(x), Math.round(y), Math.round(width), Math.round(height), null);
    }

    private void drawCentred(Graphics2D graphics, String text, float y, Font font, Color color) {
        graphics.setFont(font);
        graphics.setColor(color);
        FontMetrics metrics = graphics.getFontMetrics(font);
        graphics.drawString(text, (PAGE_W - metrics.stringWidth(text)) / 2f, y);
    }

    private static BufferedImage newPage() {
        float scale = RENDER_DPI / 72f;
        BufferedImage image = new BufferedImage((int) Math.ceil(PAGE_W * scale),
                (int) Math.ceil(PAGE_H * scale), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        graphics.dispose();
        return image;
    }

    private static Graphics2D gfx(BufferedImage image) {
        Graphics2D graphics = image.createGraphics();
        float scale = RENDER_DPI / 72f;
        graphics.scale(scale, scale);
        graphics.setColor(Color.BLACK);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.setStroke(new BasicStroke(0.5f));
        return graphics;
    }

    private static Font font(int style, float size) {
        return new Font("Times New Roman", style, 10).deriveFont(style, size);
    }

    private static List<String> wrap(String text, FontMetrics metrics, float maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) return lines;
        String normalized = text.replace('\r', ' ').replace('\n', ' ').trim();
        StringBuilder line = new StringBuilder();
        for (String token : normalized.split("\\s+")) {
            if (line.length() == 0) {
                line.append(token);
                continue;
            }
            String candidate = line + " " + token;
            if (metrics.stringWidth(candidate) <= maxWidth) {
                line.append(' ').append(token);
                continue;
            }
            lines.add(line.toString());
            line.setLength(0);
            String remaining = token;
            while (metrics.stringWidth(remaining) > maxWidth) {
                int split = 1;
                while (split < remaining.length()
                        && metrics.stringWidth(remaining.substring(0, split + 1)) <= maxWidth) {
                    split++;
                }
                lines.add(remaining.substring(0, split));
                remaining = remaining.substring(split);
            }
            line.append(remaining);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }
}
