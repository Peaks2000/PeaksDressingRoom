// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.stream.Stream;

/** Store preview pictures on disk. Turning caching off deletes them and keeps downloads in memory only. */
final class PreviewCache {
    static final int MAX_BYTES = 2 * 1024 * 1024;
    private final Path folder, off;
    // Bumped by clear(), so a download that started earlier cannot refill the cache.
    private int generation;

    PreviewCache(Path config) {
        this.folder = config.resolve("preview-cache");
        this.off = config.resolve("preview-cache.off");
    }

    interface Fetch {
        byte[] get(URI url) throws IOException, InterruptedException;
    }

    synchronized boolean enabled() {
        return Files.notExists(off);
    }

    synchronized void enabled(boolean enabled) throws IOException {
        if (enabled) {
            Files.deleteIfExists(off);
        } else {
            Files.createDirectories(off.getParent());
            Files.writeString(off, "Preview caching is turned off.\n");
            clear();
        }
    }

    byte[] read(URI url, Fetch fetch) throws IOException, InterruptedException {
        Path file = folder.resolve(name(url));
        int started;
        synchronized (this) {
            started = generation;
            if (enabled() && Files.isRegularFile(file) && Files.size(file) <= MAX_BYTES) return Files.readAllBytes(file);
        }
        byte[] data = fetch.get(url);
        synchronized (this) {
            if (enabled() && started == generation) {
                Files.createDirectories(folder);
                var temporary = Files.createTempFile(folder, "saving-", ".tmp");
                try {
                    Files.write(temporary, data);
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temporary);
                }
            }
        }
        return data;
    }

    synchronized void clear() throws IOException {
        generation++;
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.toList()) Files.deleteIfExists(file);
        }
    }

    private static String name(URI url) {
        try {
            var hash = MessageDigest.getInstance("SHA-256").digest(url.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash) + ".png";
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Previews only come from Microsoft's content hosts, over HTTPS. */
    static boolean trusted(URI url) {
        var host = url.getHost();
        return "https".equalsIgnoreCase(url.getScheme()) && host != null && url.getUserInfo() == null
                && (host.endsWith(".xboxlive.com") || host.endsWith(".playfabcdn.com")
                        || host.endsWith(".minecraft-services.net"));
    }

    static byte[] download(URI url) throws IOException, InterruptedException {
        if (!trusted(url)) throw new IOException("Untrusted preview host");
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()) {
            var response = client.send(HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(15)).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
                byte[] data = body.readNBytes(MAX_BYTES + 1);
                if (data.length > MAX_BYTES) throw new IOException("Preview too large");
                return data;
            }
        }
    }
}
