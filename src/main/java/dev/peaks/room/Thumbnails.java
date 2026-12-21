// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Preview textures for the character creator. Render thread only, apart from the downloads. */
final class Thumbnails {
    record Picture(Identifier id, int width, int height) {}

    static final PreviewCache CACHE =
            new PreviewCache(FabricLoader.getInstance().getConfigDir().resolve("peaks-dressing-room"));
    private static final Map<String, Picture> loaded = new HashMap<>();
    private static final Set<String> requested = new HashSet<>();
    private static final ExecutorService downloads = Executors.newFixedThreadPool(4, task -> {
        var thread = new Thread(task, "Dressing Room previews");
        thread.setDaemon(true);
        return thread;
    });
    private static int generation, next;

    private Thumbnails() {}

    /** The picture, or null while it is still on its way. */
    static Picture get(String url) {
        var picture = loaded.get(url);
        if (picture != null || url.isEmpty() || !requested.add(url)) return picture;
        int started = generation;
        downloads.execute(() -> {
            try {
                var uri = URI.create(url);
                var data = CACHE.read(uri, PreviewCache::download);
                Minecraft.getInstance().execute(() -> {
                    if (generation == started) upload(url, data);
                });
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException failed) {
                // The card keeps its name. A later Sync tries again.
            }
        });
        return null;
    }

    private static void upload(String url, byte[] data) {
        // Check the PNG header before decoding, so an absurd size is never allocated.
        if (data.length < 24) return;
        var header = java.nio.ByteBuffer.wrap(data);
        int width = header.getInt(16), height = header.getInt(20);
        if (width < 1 || height < 1 || width > 1024 || height > 1024) return;
        try (var image = NativeImage.read(data)) {
            var id = Identifier.fromNamespaceAndPath("peaks_dressing_room", "preview/" + next++);
            var texture = TextureResources.from2dImage(id::toString, image);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
            loaded.put(url, new Picture(id, image.getWidth(), image.getHeight()));
        } catch (IOException | RuntimeException unreadable) {
            // Not a picture we can show.
        }
    }

    /** Forgets failed downloads so Sync can retry them. */
    static void retry() {
        requested.retainAll(loaded.keySet());
    }

    static void clear() {
        generation++;
        loaded.values().forEach(picture -> Minecraft.getInstance().getTextureManager().release(picture.id()));
        loaded.clear();
        requested.clear();
        try {
            CACHE.clear();
        } catch (IOException e) {
            System.getLogger("PeaksRoom").log(System.Logger.Level.WARNING, "Could not clear the preview cache", e);
        }
    }
}
