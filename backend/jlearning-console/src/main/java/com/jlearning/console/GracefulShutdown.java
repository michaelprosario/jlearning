package com.jlearning.console;

import com.jlearning.core.ingestion.port.CancellationSignal;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Ctrl-C and SIGTERM (docs/ingestionConsoleApp.md §8). Spring's own shutdown hook is turned off, so it
 * can't close the MongoDB client under a run that is still saving. This hook instead:
 * <ol>
 *   <li>asks the run to stop (it does so after the current source),</li>
 *   <li>waits for it to save the aborted run and release the ingestion lock, at most {@code maxWait},</li>
 *   <li>then closes the Spring context.</li>
 * </ol>
 * Without this, a killed run would keep the lock until {@code lock-at-most-for} (2h) ran out.
 */
public class GracefulShutdown implements CancellationSignal {

    private final ConsolePrinter printer;
    private final Duration maxWait;
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicReference<CountDownLatch> running = new AtomicReference<>();
    private final AtomicReference<ConfigurableApplicationContext> context = new AtomicReference<>();
    private final AtomicBoolean installed = new AtomicBoolean();

    public GracefulShutdown(ConsolePrinter printer, Duration maxWait) {
        this.printer = printer;
        this.maxWait = maxWait;
    }

    /** Registers the JVM shutdown hook. Calling it again does nothing. */
    public void install(ConfigurableApplicationContext ctx) {
        context.set(ctx);
        if (installed.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(new Thread(this::onShutdown, "ingestion-console-shutdown"));
        }
    }

    @Override
    public boolean isCancellationRequested() {
        return cancelled.get();
    }

    public boolean wasCancelled() {
        return cancelled.get();
    }

    /** Called just before the run starts; the hook will wait for {@link #runEnded}. */
    public void runStarting() {
        running.set(new CountDownLatch(1));
    }

    /** Called once the run is saved, the lock released and the summary printed. */
    public void runEnded() {
        CountDownLatch latch = running.getAndSet(null);
        if (latch != null) {
            latch.countDown();
        }
    }

    void onShutdown() {
        CountDownLatch latch = running.get();
        if (latch != null) {
            cancelled.set(true);
            printer.error("Stopping: the current source will finish, then the run ends and releases its lock"
                    + " (waiting up to " + ConsolePrinter.duration(maxWait.toMillis()) + ").");
            try {
                if (!latch.await(maxWait.toMillis(), TimeUnit.MILLISECONDS)) {
                    printer.error("Gave up waiting. The run stays RUNNING and its lock is held until it expires"
                            + " (jlearning.ingestion.lock-at-most-for); the next run then marks it interrupted.");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        ConfigurableApplicationContext ctx = context.get();
        if (ctx != null && ctx.isActive()) {
            ctx.close();
        }
    }
}
