package io.paradaux.hibernia.framework.platform;

import com.google.inject.Inject;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * NeoForge replacement for the Bukkit scheduler: server-thread hops through
 * {@link MinecraftServer#execute(Runnable)} and a small daemon pool for
 * {@code @Async} commands / background work.
 */
public final class HiberniaScheduler {

    private final HiberniaMod mod;
    private final ExecutorService asyncExecutor;
    private final ScheduledExecutorService scheduledExecutor;

    @Inject
    public HiberniaScheduler(HiberniaMod mod) {
        this.mod = mod;
        AtomicInteger counter = new AtomicInteger();
        this.asyncExecutor = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable,
                    "hibernia-" + mod.modId() + "-async-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.scheduledExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "hibernia-" + mod.modId() + "-scheduled");
            thread.setDaemon(true);
            return thread;
        });
    }

    public boolean isMainThread() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null && server.isSameThread();
    }

    /** Run on the server thread (immediately when already there, otherwise queued on the server). */
    public void runSync(Runnable task) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            mod.logger().warning("Cannot run sync task: no Minecraft server is active");
            return;
        }
        if (server.isSameThread()) {
            task.run();
        } else {
            server.execute(task);
        }
    }

    /** Run on one of the framework's background worker threads. */
    public void runAsync(Runnable task) {
        try {
            asyncExecutor.execute(() -> {
                try {
                    task.run();
                } catch (Throwable t) {
                    mod.logger().log(Level.SEVERE, "Async framework task failed", t);
                }
            });
        } catch (RejectedExecutionException ignored) {
            // Executor is shutting down.
        }
    }

    /** Schedule a one-off background task after a server-tick delay (50 ms per tick). */
    public void runLater(long delayTicks, Runnable task) {
        long delayMillis = Math.max(0L, delayTicks) * 50L;
        try {
            scheduledExecutor.schedule(() -> {
                try {
                    task.run();
                } catch (Throwable t) {
                    mod.logger().log(Level.SEVERE, "Scheduled framework task failed", t);
                }
            }, delayMillis, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignored) {
            // Executor is shutting down.
        }
    }

    /**
     * Schedule a repeating background task using server-tick delays (50 ms per tick).
     * The delay is measured from the end of the previous run, so a slow task never
     * overlaps itself.
     */
    public void runTimer(long initialDelayTicks, long periodTicks, Runnable task) {
        long initialDelayMillis = Math.max(0L, initialDelayTicks) * 50L;
        long periodMillis = Math.max(1L, periodTicks) * 50L;
        try {
            scheduledExecutor.scheduleWithFixedDelay(() -> {
                try {
                    task.run();
                } catch (Throwable t) {
                    mod.logger().log(Level.SEVERE, "Scheduled framework task failed", t);
                }
            }, initialDelayMillis, periodMillis, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignored) {
            // Executor is shutting down.
        }
    }

    public void shutdown() {
        scheduledExecutor.shutdownNow();
        asyncExecutor.shutdownNow();
    }
}
