package com.onlineinternshipin.utility;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import javax.imageio.ImageIO;
import javax.servlet.ServletContext;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;

public class TrainingCompletionCertificatePdfService {

    private static final String TEMPLATE_PATH = "/WEB-INF/training-certificate-template.png";
    private static final Color NAVY = new Color(17, 43, 130);
    private static final Color ORANGE = new Color(244, 77, 20);
    private static final Color WHITE = Color.WHITE;
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);

    public byte[] generate(ServletContext context, String studentName, String collegeName,
                           String branch, String trainingTitle, String projectWork,
                           int[] ratings, String[] comments, BigDecimal overallRating,
                           String grade, Set<String> employabilityOptions,
                           LocalDate achievementDate) throws IOException {
        try (InputStream templateStream = context.getResourceAsStream(TEMPLATE_PATH);
             PDDocument document = new PDDocument();
             ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (templateStream == null) {
                throw new IOException("Training certificate template is missing from WEB-INF.");
            }
            BufferedImage template = ImageIO.read(templateStream);
            if (template == null) {
                throw new IOException("Training certificate template is not a supported image.");
            }

            BufferedImage certificate = new BufferedImage(
                    template.getWidth(), template.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = certificate.createGraphics();
            graphics.drawImage(template, 0, 0, null);
            template.flush();
            drawCertificateFields(graphics, studentName, collegeName, branch, trainingTitle,
                    projectWork, ratings, comments, overallRating, grade, employabilityOptions, achievementDate);
            graphics.dispose();

            float pageWidth = 792f;
            float pageHeight = pageWidth * certificate.getHeight() / certificate.getWidth();
            PDPage page = new PDPage(new PDRectangle(pageWidth, pageHeight));
            document.addPage(page);
            PDImageXObject pageImage = LosslessFactory.createFromImage(document, certificate);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.drawImage(pageImage, 0, 0, pageWidth, pageHeight);
            }
            certificate.flush();
            document.save(bytes);
            return bytes.toByteArray();
        }
    }

    private void drawCertificateFields(Graphics2D graphics, String studentName, String collegeName,
                                       String branch, String trainingTitle, String projectWork,
                                       int[] ratings, String[] comments, BigDecimal overallRating,
                                       String grade, Set<String> employabilityOptions,
                                       LocalDate achievementDate) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        drawLinedField(graphics, studentName, 280, 341, 520, 35, 285, 374, 36, 380);
        drawLinedField(graphics, collegeName, 280, 389, 520, 34, 285, 421, 34, 425);
        drawLinedField(graphics, branch, 280, 435, 520, 34, 285, 468, 34, 471);
        drawCenteredField(graphics, trainingTitle, 125, 536, 650, 46, 571, 39, NAVY);
        drawProjectDescription(graphics, projectWork);

        int[] rowCenters = {286, 345, 404, 460};
        for (int row = 0; row < rowCenters.length; row++) {
            int y = rowCenters[row];
            graphics.setColor(WHITE);
            graphics.fillRect(1062, y - 25, 215, 50);
            for (int star = 0; star < 5; star++) {
                drawStar(graphics, 1091 + star * 37, y, 14, star < ratings[row]);
            }

            graphics.setColor(WHITE);
            graphics.fillRect(1285, y - 25, 174, 50);
            graphics.setColor(NAVY);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
            drawCentered(graphics, comments[row], 1285, y + 8, 174);
        }

        graphics.setColor(WHITE);
        graphics.fillRect(850, 554, 228, 47);
        graphics.setColor(NAVY);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 38));
        drawCentered(graphics, overallRating.setScale(1, RoundingMode.HALF_UP).toPlainString()
                + " / 5.0", 850, 595, 228);

        graphics.setColor(WHITE);
        graphics.fillRect(846, 601, 237, 49);
        int roundedRating = overallRating.setScale(0, RoundingMode.HALF_UP).intValue();
        for (int star = 0; star < 5; star++) {
            drawStar(graphics, 884 + star * 41, 623, 20, star < roundedRating);
        }

        graphics.setColor(WHITE);
        graphics.fillRect(1008, 651, 72, 43);
        graphics.setColor(NAVY);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 36));
        drawCentered(graphics, grade, 1008, 684, 72);

        drawCheckbox(graphics, 1121, 561, employabilityOptions.contains("highlyRecommended"));
        drawCheckbox(graphics, 1121, 601, employabilityOptions.contains("recommended"));
        drawCheckbox(graphics, 1121, 641, employabilityOptions.contains("furtherTraining"));
        drawCheckbox(graphics, 1121, 681, employabilityOptions.contains("internshipCompleted"));

        graphics.setColor(WHITE);
        graphics.fillRect(130, 743, 628, 52);
        int lowerRating = overallRating.setScale(0, RoundingMode.HALF_UP).intValue();
        for (int star = 0; star < 5; star++) {
            drawStar(graphics, 188 + star * 76, 770, 29, star < lowerRating);
        }
        graphics.setColor(NAVY);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 42));
        drawCentered(graphics, overallRating.setScale(1, RoundingMode.HALF_UP).toPlainString()
                + " / 5.0", 548, 785, 200);

        drawLinedField(graphics, DATE_FORMAT.format(achievementDate), 398, 876, 250, 31, 401, 903, 25, 909);
    }

    private void drawProjectDescription(Graphics2D graphics, String projectWork) {
        graphics.setColor(WHITE);
        graphics.fillRect(65, 625, 755, 86);
        graphics.setColor(NAVY);
        int fontSize = 31;
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, fontSize);
        String firstLine = "During Training, Candidate worked on the Real " + projectWork;
        String secondLine = "and Completed the all Project requirements.";
        FontMetrics metrics = graphics.getFontMetrics(font);
        while (Math.max(metrics.stringWidth(firstLine), metrics.stringWidth(secondLine)) > 745
                && fontSize > 15) {
            fontSize--;
            font = font.deriveFont((float) fontSize);
            metrics = graphics.getFontMetrics(font);
        }
        graphics.setFont(font);
        graphics.drawString(firstLine,
                65 + Math.max(0, (755 - metrics.stringWidth(firstLine)) / 2), 663);
        graphics.drawString(secondLine,
                65 + Math.max(0, (755 - metrics.stringWidth(secondLine)) / 2), 699);
    }

    private void drawLinedField(Graphics2D graphics, String value, int coverX, int coverY, int coverWidth,
                                int coverHeight, int textX, int baseline, int fontSize, int lineY) {
        graphics.setColor(WHITE);
        graphics.fillRect(coverX, coverY, coverWidth, coverHeight);
        graphics.setColor(NAVY);
        Font font = new Font(Font.SANS_SERIF, Font.BOLD, fontSize);
        FontMetrics metrics = graphics.getFontMetrics(font);
        while (metrics.stringWidth(value) > coverWidth - 8 && fontSize > 10) {
            fontSize--;
            font = font.deriveFont((float) fontSize);
            metrics = graphics.getFontMetrics(font);
        }
        graphics.setFont(font);
        graphics.drawString(value, textX, baseline);
        graphics.setColor(NAVY);
        graphics.setStroke(new BasicStroke(2.5f));
        graphics.drawLine(coverX + 5, lineY, coverX + coverWidth - 5, lineY);
    }

    private void drawCenteredField(Graphics2D graphics, String value, int x, int y, int width, int height,
                                   int baseline, int fontSize, Color color) {
        graphics.setColor(WHITE);
        graphics.fillRect(x, y, width, height);
        graphics.setColor(color);
        Font font = new Font(Font.SANS_SERIF, Font.BOLD, fontSize);
        FontMetrics metrics = graphics.getFontMetrics(font);
        while (metrics.stringWidth(value) > width - 12 && fontSize > 10) {
            fontSize--;
            font = font.deriveFont((float) fontSize);
            metrics = graphics.getFontMetrics(font);
        }
        graphics.setFont(font);
        drawCentered(graphics, value, x, baseline, width);
    }

    private void drawCentered(Graphics2D graphics, String value, int x, int baseline, int width) {
        FontMetrics metrics = graphics.getFontMetrics();
        graphics.drawString(value, x + Math.max(0, (width - metrics.stringWidth(value)) / 2), baseline);
    }

    private void drawCheckbox(Graphics2D graphics, int x, int y, boolean checked) {
        graphics.setColor(WHITE);
        graphics.fillRect(x, y, 30, 30);
        graphics.setColor(ORANGE);
        graphics.setStroke(new BasicStroke(2.5f));
        graphics.drawRect(x, y, 28, 28);
        if (checked) {
            graphics.setColor(NAVY);
            graphics.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.drawLine(x + 5, y + 14, x + 12, y + 22);
            graphics.drawLine(x + 12, y + 22, x + 25, y + 4);
        }
    }

    private void drawStar(Graphics2D graphics, double centerX, double centerY, double radius, boolean filled) {
        Path2D star = new Path2D.Double();
        for (int point = 0; point < 10; point++) {
            double angle = -Math.PI / 2 + point * Math.PI / 5;
            double pointRadius = point % 2 == 0 ? radius : radius * 0.46;
            double x = centerX + Math.cos(angle) * pointRadius;
            double y = centerY + Math.sin(angle) * pointRadius;
            if (point == 0) star.moveTo(x, y);
            else star.lineTo(x, y);
        }
        star.closePath();
        graphics.setStroke(new BasicStroke(2.5f));
        graphics.setColor(ORANGE);
        if (filled) graphics.fill(star);
        else graphics.draw(star);
    }
}
