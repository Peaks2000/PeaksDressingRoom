// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** Saves the player's own Bedrock look into an empty slot when a LAN world sends it. */
final class AutoCapture {
    static final int ALREADY_SAVED = -1, FULL = -2;

    private final Path off;

    AutoCapture(Path config) {
        this.off = config.resolve("auto-capture.off");
    }

    boolean enabled() {
        return Files.notExists(off);
    }

    void enabled(boolean enabled) throws IOException {
        if (enabled) {
            Files.deleteIfExists(off);
        } else {
            Files.createDirectories(off.getParent());
            Files.writeString(off, "Saving Bedrock looks automatically is turned off.\n");
        }
    }

    /** The slot used, or ALREADY_SAVED or FULL. Never replaces a file. */
    static int store(Wardrobe wardrobe, Look look) throws IOException {
        UUID wanted = identity(look);
        int empty = FULL;
        for (int slot = 0; slot < Wardrobe.SLOTS; slot++) {
            if (!wardrobe.exists(slot)) {
                if (empty == FULL) empty = slot;
                continue;
            }
            try {
                if (identity(wardrobe.read(slot)).equals(wanted)) return ALREADY_SAVED;
            } catch (IOException unreadable) {
                // Leave a damaged slot alone.
            }
        }
        if (empty != FULL) {
            var name = "Bedrock look " + (empty + 1);
            wardrobe.store(empty, new Look(name, look.skin(), look.slim(), look.cape()));
        }
        return empty;
    }

    // Only what you can see counts. Bedrock can resend one outfit under a new skin ID or other metadata.
    private static UUID identity(Look look) {
        var skin = look.skin();
        var visible = new StringBuilder().append(look.slim()).append('|').append(skin.geometryData())
                .append('|').append(skin.skinResourcePatch()).append('|');
        add(visible, skin.skinData());
        if (look.cape()) add(visible, skin.capeData());
        skin.animations().forEach(animation -> add(visible, animation.image()));
        return UUID.nameUUIDFromBytes(visible.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void add(StringBuilder visible, BufferedImage image) {
        if (image != null)
            visible.append(image.getWidth()).append('x').append(image.getHeight()).append(':').append(Look.pixels(image));
        visible.append('|');
    }
}
