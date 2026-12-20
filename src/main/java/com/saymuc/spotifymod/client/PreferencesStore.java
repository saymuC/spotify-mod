package com.saymuc.spotifymod.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** Coalesces asynchronous saves. Dragging only commits a final position on release. */
final class PreferencesStore implements AutoCloseable {
    private final Path path;
    private final Consumer<Exception> onError;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "spotify-config");
        t.setDaemon(true);
        return t;
    });
    private volatile PlayerPreferences current;
    private boolean scheduled;
    private boolean closed;
    private boolean writable = true;
    private long revision;

    PreferencesStore(Path path, Consumer<Exception> onError) {
        this.path = path;
        this.onError = onError;
        try { current = ConfigFile.read(path); }
        catch (IOException ex) {
            current = PlayerPreferences.DEFAULT;
            onError.accept(ex);
            // Preserve an unreadable config for recovery rather than silently destroying it.
            try { Files.move(path, path.resolveSibling("config.broken-" + System.currentTimeMillis() + ".json")); }
            catch (IOException backupFailure) { writable = false; onError.accept(backupFailure); }
        }
        if (!Files.exists(path)) schedule();
    }

    PlayerPreferences get() { return current; }

    synchronized void update(UnaryOperator<PlayerPreferences> change) {
        if (closed) return;
        PlayerPreferences next = change.apply(current);
        if (!next.equals(current)) {
            current = next;
            revision++;
            schedule();
        }
    }

    private synchronized void schedule() {
        if (scheduled || closed || !writable) return;
        scheduled = true;
        writer.execute(this::saveLatest);
    }

    private void saveLatest() {
        while (true) {
            final PlayerPreferences snapshot;
            final long version;
            synchronized (this) { snapshot = current; version = revision; }
            try { ConfigFile.write(path, snapshot); }
            catch (IOException | RuntimeException ex) { onError.accept(ex); }
            synchronized (this) {
                if (version == revision) { scheduled = false; return; }
            }
        }
    }

    @Override public void close() {
        synchronized (this) {
            if (closed) return;
            closed = true;
            writer.shutdown();
        }
        try { writer.awaitTermination(3, TimeUnit.SECONDS); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }
}
