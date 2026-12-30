package org.example.app.controller;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.example.app.dto.ApiError;
import org.example.app.dto.HealthResponse;
import org.example.app.exception.InvalidPdfException;
import org.example.app.services.PdfOcrService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OcrController {
    private static final Logger logger = LoggerFactory.getLogger(OcrController.class);
    private static final String HEALTH_PATH = "/api/health";
    private static final String OCR_PATH = "/api/ocr";

    private final PdfOcrService ocrService;
    private final int maxUploadBytes;

    public OcrController(PdfOcrService ocrService,
                         @Value("${pdfocr.api.max-upload-bytes:52428800}") int maxUploadBytes) {
        if (maxUploadBytes < 1 || maxUploadBytes == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("pdfocr.api.max-upload-bytes must be between 1 and 2147483646");
        }
        this.ocrService = ocrService;
        this.maxUploadBytes = maxUploadBytes;
    }

    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();
        if (HEALTH_PATH.equals(path) && "GET".equals(method)) {
            sendJson(exchange, 200, new HealthResponse("ok").toJson());
            return;
        }
        if (OCR_PATH.equals(path) && "POST".equals(method)) {
            handleOcr(exchange);
            return;
        }
        if (HEALTH_PATH.equals(path) || OCR_PATH.equals(path)) {
            exchange.getResponseHeaders().set("Allow", HEALTH_PATH.equals(path) ? "GET" : "POST");
            sendJson(exchange, 405, new ApiError("Method not allowed").toJson());
            return;
        }
        sendJson(exchange, 404, new ApiError("Not found").toJson());
    }

    private void handleOcr(HttpExchange exchange) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        String mediaType = contentType == null ? "" : contentType.split(";", 2)[0].trim();
        if (!"application/pdf".equalsIgnoreCase(mediaType)
                && !"application/octet-stream".equalsIgnoreCase(mediaType)) {
            sendJson(exchange, 415,
                    new ApiError("Content-Type must be application/pdf or application/octet-stream").toJson());
            return;
        }

        String parallelValue = queryParameter(exchange.getRequestURI().getRawQuery(), "parallel");
        boolean parallel = true;
        if (parallelValue != null) {
            if (!"true".equalsIgnoreCase(parallelValue) && !"false".equalsIgnoreCase(parallelValue)) {
                sendJson(exchange, 400, new ApiError("parallel must be true or false").toJson());
                return;
            }
            parallel = Boolean.parseBoolean(parallelValue);
        }

        byte[] pdfBytes = exchange.getRequestBody().readNBytes(maxUploadBytes + 1);
        if (pdfBytes.length > maxUploadBytes) {
            sendJson(exchange, 413, new ApiError("PDF exceeds the configured upload limit").toJson());
            return;
        }
        if (!hasPdfHeader(pdfBytes)) {
            sendJson(exchange, 400, new ApiError("Request body is not a PDF").toJson());
            return;
        }

        byte[] result;
        try {
            result = ocrService.convert(pdfBytes, parallel);
        } catch (InvalidPdfException e) {
            sendJson(exchange, 400, new ApiError(e.getMessage()).toJson());
            return;
        } catch (Exception e) {
            logger.error("PDF OCR processing failed", e);
            sendJson(exchange, 500, new ApiError("PDF processing failed").toJson());
            return;
        }

        exchange.getResponseHeaders().set("Content-Type", "application/pdf");
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"searchable.pdf\"");
        exchange.sendResponseHeaders(200, result.length);
        exchange.getResponseBody().write(result);
    }

    private boolean hasPdfHeader(byte[] bytes) {
        return bytes.length >= 5
                && bytes[0] == '%'
                && bytes[1] == 'P'
                && bytes[2] == 'D'
                && bytes[3] == 'F'
                && bytes[4] == '-';
    }

    private String queryParameter(String query, String name) {
        if (query == null || query.isEmpty()) {
            return null;
        }
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if (name.equals(parts[0])) {
                return parts.length == 2 ? parts[1] : "";
            }
        }
        return null;
    }

    private void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
    }
}
