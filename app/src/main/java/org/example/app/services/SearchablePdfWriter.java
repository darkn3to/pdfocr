package org.example.app.services;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.example.app.model.OcrPage;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

public class SearchablePdfWriter {
    private final PDDocument output;
    private final PDType0Font font;

    public SearchablePdfWriter(PDDocument output) throws IOException {
        this.output = output;
        this.font = PDType0Font.load(output, new File("DejaVuSans.ttf"));
    }

    public PDPage createPage(PDRectangle sourceMediaBox) {
        boolean landscape = sourceMediaBox.getWidth() > sourceMediaBox.getHeight();
        return new PDPage(landscape
                ? new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth())
                : PDRectangle.A4);
    }

    public void addPage(PDPage page, OcrPage ocrPage) throws IOException {
        BufferedImage image = ocrPage.image();
        float scaleX = page.getMediaBox().getWidth() / image.getWidth();
        float scaleY = page.getMediaBox().getHeight() / image.getHeight();
        PDImageXObject background = LosslessFactory.createFromImage(output, image);
        Document hocr = Jsoup.parse(ocrPage.hocr());
        Elements lines = hocr.select(".ocr_line");

        try (PDPageContentStream content = new PDPageContentStream(output, page)) {
            content.drawImage(background, 0, 0, page.getMediaBox().getWidth(), page.getMediaBox().getHeight());
            content.beginText();
            content.appendRawCommands("3 Tr ");
            content.setFont(font, 12);
            for (Element line : lines) {
                float fontSize = lineFontSize(line.attr("title"), scaleY);
                if (fontSize <= 0) {
                    continue;
                }
                for (Element word : line.select(".ocrx_word")) {
                    WordPosition position = wordPosition(word.attr("title"));
                    if (position == null || position.confidence() <= 5.0f) {
                        continue;
                    }
                    float x = position.left() * scaleX;
                    float y = (image.getHeight() - position.bottom()) * scaleY;
                    content.setFont(font, fontSize);
                    content.newLineAtOffset(x, y);
                    content.showText(word.text());
                    content.newLineAtOffset(-x, -y);
                }
            }
            content.endText();
        }
    }

    private float lineFontSize(String title, float scaleY) {
        for (String part : title.split(";")) {
            String value = part.trim();
            if (value.startsWith("x_size ")) {
                try {
                    return Float.parseFloat(value.substring(7)) * scaleY * 0.92f;
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
        }
        return 0;
    }

    private WordPosition wordPosition(String title) {
        String[] parts = title.split(";");
        if (parts.length < 2) {
            return null;
        }
        String[] box = parts[0].trim().replaceFirst("^bbox\\s+", "").split("\\s+");
        String confidence = parts[1].trim().replaceFirst("^x_wconf\\s+", "");
        if (box.length < 4) {
            return null;
        }
        try {
            return new WordPosition(
                    Integer.parseInt(box[0]),
                    Integer.parseInt(box[3]),
                    Float.parseFloat(confidence));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private record WordPosition(int left, int bottom, float confidence) {}
}
