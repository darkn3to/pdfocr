package org.example.app.services;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.example.app.exception.InvalidPdfException;
import org.example.app.model.OcrPage;
import org.springframework.stereotype.Service;

@Service
public class PdfOcrService {
    private final PageOcrService pageOcrService;

    public PdfOcrService(PageOcrService pageOcrService) {
        this.pageOcrService = pageOcrService;
    }

    public void convertFile(String sourcePath, String destinationPath, boolean parallel) throws Exception {
        byte[] converted = convert(Files.readAllBytes(new File(sourcePath).toPath()), parallel);
        File directory = destinationPath.equals(".")
                ? new File(System.getProperty("user.dir"))
                : new File(destinationPath).getAbsoluteFile();
        File output = new File(directory, "modified_" + new File(sourcePath).getName());
        Files.write(output.toPath(), converted);
        System.out.println("Modified PDF saved successfully at: " + output.getAbsolutePath());
    }

    public byte[] convert(byte[] pdfBytes, boolean parallel) throws Exception {
        long startTime = System.currentTimeMillis();
        PDDocument loaded;
        try {
            loaded = Loader.loadPDF(pdfBytes);
        } catch (IOException e) {
            throw new InvalidPdfException(e);
        }

        try (PDDocument source = loaded;
             PDDocument output = new PDDocument()) {
            SearchablePdfWriter writer = new SearchablePdfWriter(output);
            int pageCount = source.getNumberOfPages();
            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                output.addPage(writer.createPage(source.getPage(pageIndex).getMediaBox()));
            }

            PDFRenderer renderer = new PDFRenderer(source);
            pageOcrService.process(renderer, pageCount, parallel, page -> {
                writer.addPage(output.getPage(page.pageIndex()), page);
            });

            ByteArrayOutputStream result = new ByteArrayOutputStream();
            output.save(result);
            System.out.println("Time taken: " + (System.currentTimeMillis() - startTime) + "ms");
            return result.toByteArray();
        }
    }
}
