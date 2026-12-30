package org.example.app.exception;

import java.io.IOException;

public class InvalidPdfException extends Exception {
    public InvalidPdfException(IOException cause) {
        super("Unable to read PDF input", cause);
    }
}
