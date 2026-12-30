package org.example.app.model;

@FunctionalInterface
public interface OcrPageConsumer {
    void accept(OcrPage page) throws Exception;
}
