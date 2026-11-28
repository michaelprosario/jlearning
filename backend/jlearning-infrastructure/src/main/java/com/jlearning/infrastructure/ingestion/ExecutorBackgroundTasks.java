package com.jlearning.infrastructure.ingestion;

import com.jlearning.core.shared.port.BackgroundTasks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Runs manual and new-source ingestion off the request thread. One worker is enough: the ingestion
 * lock lets only one run execute at a time anyway.
 */
@Component
public class ExecutorBackgroundTasks implements BackgroundTasks, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ExecutorBackgroundTasks.class);

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "ingestion-worker");
        thread.setDaemon(true);
        return thread;
    });

    @Override
    public void submit(Runnable task) {
        executor.execute(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.error("Background ingestion task failed", e);
            }
        });
    }

    @Override
    public void destroy() throws InterruptedException {
        executor.shutdownNow();
        executor.awaitTermination(10, TimeUnit.SECONDS);
    }
}
