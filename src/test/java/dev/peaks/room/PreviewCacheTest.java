// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import static org.junit.Assert.*;

import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class PreviewCacheTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    private static final URI PICTURE = URI.create("https://xforgeassets001.xboxlive.com/a.png");

    @Test
    public void cachesUntilClearedOrTurnedOff() throws Exception {
        var cache = new PreviewCache(temp.getRoot().toPath());
        var downloads = new AtomicInteger();
        PreviewCache.Fetch fetch = url -> new byte[] {(byte) downloads.incrementAndGet()};
        cache.read(PICTURE, fetch);
        assertEquals(1, cache.read(PICTURE, fetch)[0]);
        cache.clear();
        assertEquals(2, cache.read(PICTURE, fetch)[0]);
        cache.enabled(false);
        assertEquals(0, temp.getRoot().toPath().resolve("preview-cache").toFile().list().length);
        cache.read(PICTURE, fetch);
        assertEquals(4, cache.read(PICTURE, fetch)[0]);
        assertFalse(new PreviewCache(temp.getRoot().toPath()).enabled());
    }

    @Test
    public void clearingDuringADownloadDoesNotRefillTheCache() throws Exception {
        var cache = new PreviewCache(temp.getRoot().toPath());
        cache.read(PICTURE, url -> {
            try {
                cache.clear();
            } catch (java.io.IOException e) {
                throw e;
            }
            return new byte[] {1};
        });
        assertEquals(9, cache.read(PICTURE, url -> new byte[] {9})[0]);
    }

    @Test
    public void onlyMicrosoftHostsOverHttps() {
        assertTrue(PreviewCache.trusted(PICTURE));
        assertFalse(PreviewCache.trusted(URI.create("http://xforgeassets001.xboxlive.com/a.png")));
        assertFalse(PreviewCache.trusted(URI.create("https://xboxlive.com.example.org/a.png")));
    }
}
