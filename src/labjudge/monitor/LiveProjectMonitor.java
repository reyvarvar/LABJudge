package labjudge.monitor;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class LiveProjectMonitor implements AutoCloseable {
    private final WatchService watcher;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final Map<WatchKey, Path> directories = new HashMap<>();
    private final Runnable rescan;
    private final java.util.function.Consumer<IOException> error;
    private ScheduledFuture<?> pending;
    private volatile boolean paused;
    private volatile boolean closed;

    public LiveProjectMonitor(Path root, Runnable rescan, java.util.function.Consumer<IOException> error) throws IOException {
        if (!Files.isDirectory(root)) throw new IOException("Live monitoring requires a project directory.");
        watcher = root.getFileSystem().newWatchService();
        this.rescan = rescan;
        this.error = error;
        try {
            register(root);
            worker.submit(this::watch);
        } catch (IOException ex) {
            close();
            throw ex;
        }
    }

    private void register(Path root) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, java.nio.file.attribute.BasicFileAttributes attrs)
                    throws IOException {
                if (dir.getFileName() != null && Set.of(".git", ".idea", ".vscode", "bin", "build", "out", "target")
                        .contains(dir.getFileName().toString())) return FileVisitResult.SKIP_SUBTREE;
                var key = dir.register(watcher, StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);
                directories.put(key, dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void watch() {
        try {
            while (!closed) {
                WatchKey key = watcher.take();
                Path directory = directories.get(key);
                for (WatchEvent<?> event : key.pollEvents()) {
                    if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                        schedule();
                        continue;
                    }
                    Path changed = directory.resolve((Path) event.context());
                    if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE
                            && Files.isDirectory(changed, LinkOption.NOFOLLOW_LINKS)) {
                        register(changed);
                        schedule();
                    } else if (changed.toString().endsWith(".java")
                            || event.kind() == StandardWatchEventKinds.ENTRY_DELETE) schedule();
                }
                if (!key.reset()) directories.remove(key);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (ClosedWatchServiceException ignored) {
            // Normal shutdown.
        } catch (IOException ex) {
            error.accept(ex);
        }
    }

    private synchronized void schedule() {
        if (paused || closed) return;
        if (pending != null) pending.cancel(false);
        pending = scheduler.schedule(() -> { if (!paused && !closed) rescan.run(); }, 400, TimeUnit.MILLISECONDS);
    }

    public void pause(boolean value) {
        paused = value;
        if (!value) schedule();
    }

    @Override public synchronized void close() throws IOException {
        closed = true;
        worker.shutdownNow();
        scheduler.shutdownNow();
        watcher.close();
    }
}
