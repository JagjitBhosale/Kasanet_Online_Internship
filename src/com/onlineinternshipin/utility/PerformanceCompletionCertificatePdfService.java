package com.onlineinternshipin.utility;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import javax.servlet.ServletContext;
import javax.imageio.ImageIO;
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
import java.util.Set;

public class PerformanceCompletionCertificatePdfService {

    private static final String TEMPLATE_PATH = "/WEB-INF/performance-certificate-template.png";
    private static final Color NAVY = new Color(17, 43, 130);
    private static final Color ORANGE = new Color(244, 77, 20);
    private static final Color WHITE = Color.WHITE;

    public byte[] generate(ServletContext context, String studentName, String collegeName, String branch,
                           String issueDate, int[] ratings, String[] comments, BigDecimal overallRating,
                           String grade, Set<String> employabilityOptions) throws IOException {
        try (InputStream templateStream = context.getResourceAsStream(TEMPLATE_PATH);
             PDDocument document = new PDDocument();
             ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (templateStream == null) {
                throw new IOException("Performance certificate template is missing from WEB-INF.");
            }
            BufferedImage template = ImageIO.read(templateStream);
            if (template == null) {
                throw new IOException("Performance certificate template is not a supported image.");
            }

            BufferedImage certificate = new BufferedImage(
                    template.getWidth(), template.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = certificate.createGraphics();
            graphics.drawImage(template, 0, 0, null);
            template.flush();
            drawCertificateFields(graphics, studentName, collegeName, branch, issueDate,
                    ratings, comments, overallRating, grade, employabilityOptions);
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
                                       String branch, String issueDate, int[] ratings, String[] comments,
                                       BigDecimal overallRating, String grade, Set<String> employabilityOptions) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        drawField(graphics, studentName, 253, 326, 455, 30, 252, 354, 28);
        drawField(graphics, collegeName, 253, 371, 455, 30, 253, 398, 26);
        drawField(graphics, branch, 253, 412, 455, 30, 253, 440, 26);

        int[] rowCenters = {262, 315, 368, 419};
        for (int row = 0; row < rowCenters.length; row++) {
            int y = rowCenters[row];
            graphics.setColor(WHITE);
            graphics.fillRect(955, y - 22, 185, 44);
            for (int star = 0; star < 5; star++) {
                drawStar(graphics, 978 + star * 31, y, 13, star < ratings[row]);
            }

            graphics.setColor(WHITE);
            graphics.fillRect(1155, y - 22, 146, 44);
            graphics.setColor(NAVY);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 21));
            drawCentered(graphics, comments[row], 1155, y + 7, 146);
        }

        graphics.setColor(WHITE);
        graphics.fillRect(790, 516, 150, 39);
        graphics.setColor(NAVY);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 29));
        drawCentered(graphics, overallRating.setScale(1, RoundingMode.HALF_UP).toPlainString()
                + " / 5.0", 785, 550, 160);

        graphics.setColor(WHITE);
        graphics.fillRect(758, 551, 207, 43);
        int roundedRating = overallRating.setScale(0, RoundingMode.HALF_UP).intValue();
        for (int star = 0; star < 5; star++) {
            drawStar(graphics, 787 + star * 38, 572, 16, star < roundedRating);
        }

        graphics.setColor(WHITE);
        graphics.fillRect(907, 592, 39, 39);
        graphics.setColor(ORANGE);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        graphics.drawString(grade, 909, 624);

        drawCheckbox(graphics, 1005, 518, employabilityOptions.contains("highlyRecommended"));
        drawCheckbox(graphics, 1005, 561, employabilityOptions.contains("recommended"));
        drawCheckbox(graphics, 1005, 593, employabilityOptions.contains("furtherTraining"));
        drawCheckbox(graphics, 1005, 625, employabilityOptions.contains("internshipCompleted"));

        drawField(graphics, issueDate, 251, 815, 158, 34, 253, 843, 21);
    }

    private void drawField(Graphics2D graphics, String value, int coverX, int coverY, int coverWidth,
                           int coverHeight, int textX, int baseline, int fontSize) {
        graphics.setColor(WHITE);
        graphics.fillRect(coverX, coverY, coverWidth, coverHeight);
        graphics.setColor(NAVY);
        Font font = new Font(Font.SANS_SERIF, Font.BOLD, fontSize);
        FontMetrics metrics = graphics.getFontMetrics(font);
        while (metrics.stringWidth(value) > coverWidth - 8 && fontSize > 15) {
            fontSize--;
            font = font.deriveFont((float) fontSize);
            metrics = graphics.getFontMetrics(font);
        }
        graphics.setFont(font);
        graphics.drawString(value, textX, baseline);
    }

    private void drawCentered(Graphics2D graphics, String value, int x, int baseline, int width) {
        FontMetrics metrics = graphics.getFontMetrics();
        graphics.drawString(value, x + Math.max(0, (width - metrics.stringWidth(value)) / 2), baseline);
    }

    private void drawCheckbox(Graphics2D graphics, int x, int y, boolean checked) {
        graphics.setColor(WHITE);
        graphics.fillRect(x, y, 23, 23);
        graphics.setColor(ORANGE);
        graphics.setStroke(new BasicStroke(2f));
        graphics.drawRect(x, y, 22, 22);
        if (checked) {
            graphics.setColor(NAVY);
            graphics.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.drawLine(x + 4, y + 11, x + 9, y + 17);
            graphics.drawLine(x + 9, y + 17, x + 20, y + 3);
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
        graphics.setStroke(new BasicStroke(2f));
        graphics.setColor(ORANGE);
        if (filled) graphics.fill(star);
        else graphics.draw(star);
    }
}
