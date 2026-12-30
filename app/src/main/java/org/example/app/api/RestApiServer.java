package org.example.app.api;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.example.app.controller.OcrController;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "pdfocr.api", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RestApiServer implements DisposableBean, InitializingBean {
    private static final int REQUEST_THREADS =
            Math.max(2, Math.min(Runtime.getRuntime().availableProcessors(), 4));

    private final OcrController controller;
    private final int port;
    private final ExecutorService requestExecutor;
    private HttpServer server;

    public RestApiServer(OcrController controller, @Value("${pdfocr.api.port:8080}") int port) {
        this.controller = controller;
        this.port = port;
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "pdfocr-http-worker");
            thread.setDaemon(false);
            return thread;
        };
        this.requestExecutor = new ThreadPoolExecutor(
                REQUEST_THREADS,
                REQUEST_THREADS,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(REQUEST_THREADS * 4),
                threadFactory,
                new ThreadPoolExecutor.CallerRunsPolicy());
    }

    @Override
    public void afterPropertiesSet() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/", exchange -> {
            try (exchange) {
                controller.handle(exchange);
            }
        });
        server.setExecutor(requestExecutor);
        server.start();
    }

    @Override
    public void destroy() {
        if (server != null) {
            server.stop(1);
        }
        requestExecutor.shutdown();
        try {
            if (!requestExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                requestExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            requestExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
