package org.example.app.cli;

import org.example.app.services.PdfOcrService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class PdfOcrCommandLineRunner implements CommandLineRunner {
    private final PdfOcrService ocrService;

    public PdfOcrCommandLineRunner(PdfOcrService ocrService) {
        this.ocrService = ocrService;
    }

    @Override
    public void run(String... args) throws Exception {
        if (args.length == 0 || args[0].startsWith("--")) {
            return;
        }
        if (args.length < 2 || args.length > 3) {
            throw new IllegalArgumentException("Usage: <source_file_path> <destination_directory> [m|n]");
        }
        if (args.length == 3 && (args[2].length() != 1
                || (Character.toLowerCase(args[2].charAt(0)) != 'm'
                && Character.toLowerCase(args[2].charAt(0)) != 'n'))) {
            throw new IllegalArgumentException("Invalid flag. Please use 'm' for multithreading or 'n' for no multithreading.");
        }

        boolean parallel = args.length == 3 && Character.toLowerCase(args[2].charAt(0)) == 'm';
        ocrService.convertFile(args[0], args[1], parallel);
    }
}
