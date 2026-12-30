package org.example.app.services;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.example.app.model.OcrPage;
import org.example.app.model.OcrPageConsumer;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Service;

@Service
public class PageOcrService implements DisposableBean {
    private static final int OCR_THREADS =
            Math.max(1, Math.min(Runtime.getRuntime().availableProcessors(), 4));

    private final ThreadLocal<Tesseract> ocrEngines = ThreadLocal.withInitial(this::createTesseract);
    private final ExecutorService executor = new ThreadPoolExecutor(
            OCR_THREADS,
            OCR_THREADS,
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(OCR_THREADS),
            namedDaemonThreads(),
            new ThreadPoolExecutor.CallerRunsPolicy());

    public void process(PDFRenderer renderer, int pageCount, boolean parallel, OcrPageConsumer consumer)
            throws Exception {
        if (parallel) {
            processParallel(renderer, pageCount, consumer);
        } else {
            processSequential(renderer, pageCount, consumer);
        }
    }

    private void processSequential(PDFRenderer renderer, int pageCount, OcrPageConsumer consumer)
            throws Exception {
        for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
            BufferedImage image = render(renderer, pageIndex);
            String hocr = recognize(ocrEngines.get(), image);
            consumer.accept(new OcrPage(pageIndex, image, hocr));
        }
    }

    private void processParallel(PDFRenderer renderer, int pageCount, OcrPageConsumer consumer)
            throws Exception {
        Queue<PendingPage> pending = new ArrayDeque<>();
        try {
            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                BufferedImage image = render(renderer, pageIndex);
                Future<String> hocr = executor.submit(() -> recognize(ocrEngines.get(), image));
                pending.add(new PendingPage(pageIndex, image, hocr));
                if (pending.size() >= OCR_THREADS) {
                    consumeNext(pending, consumer);
                }
            }
            while (!pending.isEmpty()) {
                consumeNext(pending, consumer);
            }
        } catch (Exception e) {
            pending.forEach(page -> page.hocr().cancel(true));
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw e;
        }
    }

    private void consumeNext(Queue<PendingPage> pending, OcrPageConsumer consumer) throws Exception {
        PendingPage page = pending.remove();
        try {
            consumer.accept(new OcrPage(page.pageIndex(), page.image(), page.hocr().get()));
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof TesseractException tesseractException) {
                throw tesseractException;
            }
            throw new Exception("OCR failed on page " + (page.pageIndex() + 1), cause);
        }
    }

    private BufferedImage render(PDFRenderer renderer, int pageIndex) throws IOException {
        return renderer.renderImageWithDPI(pageIndex, 300);
    }

    private String recognize(Tesseract engine, BufferedImage image) throws TesseractException {
        return engine.doOCR(image);
    }

    private Tesseract createTesseract() {
        Tesseract engine = new Tesseract();
        engine.setDatapath("./tessdata");
        engine.setTessVariable("tessedit_create_hocr", "1");
        return engine;
    }

    private ThreadFactory namedDaemonThreads() {
        return runnable -> {
            Thread thread = new Thread(runnable, "pdfocr-ocr-worker");
            thread.setDaemon(true);
            return thread;
        };
    }

    @Override
    public void destroy() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private record PendingPage(int pageIndex, BufferedImage image, Future<String> hocr) {}
}
