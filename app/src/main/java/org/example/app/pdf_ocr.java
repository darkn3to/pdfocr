package org.example.app;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class pdf_ocr {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(pdf_ocr.class);
        boolean cliMode = args.length > 0 && !args[0].startsWith("--");
        if (cliMode) {
            application.setWebApplicationType(WebApplicationType.NONE);
            application.setDefaultProperties(Map.of("pdfocr.api.enabled", "false"));
        }
        application.run(args);
    }
}
