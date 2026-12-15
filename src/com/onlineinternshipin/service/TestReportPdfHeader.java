package com.onlineinternshipin.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import javax.imageio.ImageIO;
import javax.servlet.ServletContext;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;

public final class TestReportPdfHeader {
    public static final Color BRAND_PURPLE = new Color(39, 47, 100);
    public static final Color BRAND_ORANGE = new Color(232, 96, 28);
    private static final String HEADER_IMAGE_PATH = "/WEB-INF/company-header.jpg";

    private TestReportPdfHeader() {
    }

    public static float draw(PDDocument document, PDPage page, PDPageContentStream content,
                             ServletContext servletContext, float left, float right,
                             String title, String subtitle, String details) throws IOException {
        float pageWidth = page.getMediaBox().getWidth();
        float pageHeight = page.getMediaBox().getHeight();
        float width = pageWidth - left - right;
        float headerImageHeight = drawCompanyImage(document, content, servletContext,
                pageHeight, left, width);
        float bannerTop;
        if (headerImageHeight > 0) {
            bannerTop = pageHeight - headerImageHeight - 28;
        } else {
            drawText(content, "KasNet Technologies Pvt. Ltd.",
                    PDType1Font.HELVETICA_BOLD, 16, BRAND_PURPLE, left, pageHeight - 32);
            drawText(content, "Consulting | Technology | Education | E-commerce",
                    PDType1Font.HELVETICA, 8, BRAND_PURPLE, left, pageHeight - 46);
            bannerTop = pageHeight - 64;
        }

        float bannerHeight = 58;
        content.setNonStrokingColor(BRAND_PURPLE);
        content.addRect(left, bannerTop - bannerHeight, width, bannerHeight);
        content.fill();
        content.setNonStrokingColor(BRAND_ORANGE);
        content.addRect(left, bannerTop - bannerHeight, width, 3);
        content.fill();
        drawText(content, title, PDType1Font.HELVETICA_BOLD, 11,
                Color.WHITE, left + 14, bannerTop - 17);
        drawText(content, subtitle, PDType1Font.HELVETICA, 8,
                new Color(255, 242, 232), left + 14, bannerTop - 34);
        if (details != null && !details.trim().isEmpty()) {
            drawText(content, details, PDType1Font.HELVETICA, 7,
                    new Color(255, 242, 232), left + 14, bannerTop - 49);
        }
        return bannerTop - bannerHeight - 22;
    }

    private static float drawCompanyImage(PDDocument document, PDPageContentStream content,
                                          ServletContext servletContext, float pageHeight,
                                          float left, float width) throws IOException {
        if (servletContext == null) {
            return 0;
        }
        try (InputStream input = servletContext.getResourceAsStream(HEADER_IMAGE_PATH)) {
            if (input == null) {
                throw new IOException("The KasNet report header image is missing from WEB-INF.");
            }
            BufferedImage image = ImageIO.read(input);
            if (image == null) {
                throw new IOException("The KasNet report header image could not be decoded.");
            }
            float imageHeight = width * image.getHeight() / image.getWidth();
            PDImageXObject pdfImage = JPEGFactory.createFromImage(document, image, 0.94f);
            content.drawImage(pdfImage, left, pageHeight - imageHeight - 16, width, imageHeight);
            return imageHeight;
        }
    }

    private static void drawText(PDPageContentStream content, String text, PDType1Font font,
                                 float size, Color color, float x, float y) throws IOException {
        content.beginText();
        content.setFont(font, size);
        content.setNonStrokingColor(color);
        content.newLineAtOffset(x, y);
        content.showText(safe(text));
        content.endText();
    }

    private static String safe(String text) {
        String normalized = Normalizer.normalize(text == null ? "" : text,
                Normalizer.Form.NFKD).replaceAll("\\p{M}", "");
        return normalized.replaceAll("[^\\x20-\\x7E]", "?");
    }
}
