// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import java.io.*;
import java.nio.file.*;
import java.util.*;

record Wardrobe(Path folder) {
    static final int SLOTS = 30;
    private Path file(int slot) {
        if (slot < 0 || slot >= SLOTS)
            throw new IllegalArgumentException();
        return folder.resolve("look-" + (slot + 1) + ".json");
    }
    private void write(Path target, String data) throws IOException {
        Files.createDirectories(folder);
        var tmp = Files.createTempFile(folder, "saving-", ".tmp");
        try {
            Files.writeString(tmp, data);
            if (Files.size(tmp) > Look.MAX_BYTES)
                throw new IOException("Outfit too large");
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
    boolean exists(int slot) {
        return Files.exists(file(slot));
    }
    void delete(int slot) throws IOException {
        if (active() == slot)
            select(-1);
        Files.deleteIfExists(file(slot));
    }
    void store(int slot, Look look) throws IOException {
        look.checked().claims();
        write(file(slot), Look.JSON.toJson(look));
    }
    Look read(int slot) throws IOException {
        var path = file(slot);
        if (Files.notExists(path))
            return null;
        return readFile(path);
    }
    static Look readFile(Path path) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > Look.MAX_BYTES)
            throw new IOException("Oversize");
        try (var stream = Files.newInputStream(path)) {
            var bytes = stream.readNBytes(Look.MAX_BYTES + 1);
            Look.require(bytes.length <= Look.MAX_BYTES);
            return Look.JSON.fromJson(new String(bytes, java.nio.charset.StandardCharsets.UTF_8), Look.class)
                    .checked();
        } catch (RuntimeException e) {
            throw new IOException("Damaged outfit", e);
        }
    }
    int active() {
        try {
            var path = folder.resolve("active.txt");
            if (Files.size(path) < 5) {
                int slot = Integer.parseInt(Files.readString(path));
                if (slot >= 0 && slot < SLOTS)
                    return slot;
            }
        } catch (IOException | NumberFormatException ignored) {
        }
        return -1;
    }
    void select(int slot) throws IOException {
        if (slot != -1 && read(slot) == null)
            throw new IOException("Empty slot");
        write(folder.resolve("active.txt"), Integer.toString(slot));
    }
}
