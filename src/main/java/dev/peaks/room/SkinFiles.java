// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import net.raphimc.viabedrock.protocol.model.SkinData;

final class SkinFiles {
    private SkinFiles() {}

    @FunctionalInterface
    interface Load {
        Look read() throws IOException;
    }
    record Choice(String name, Load load) {}

    static boolean accepts(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".json") || name.endsWith(".mcpack") || name.endsWith(".zip");
    }

    static List<Choice> choices(Path file) throws IOException {
        if (!Files.isRegularFile(file) || !accepts(file))
            throw new IOException("Choose a skin file.");
        String name = file.getFileName().toString();
        String suffix = name.substring(name.lastIndexOf('.')).toLowerCase(Locale.ROOT);
        if (suffix.equals(".json"))
            return List.of(new Choice(name, () -> Wardrobe.readFile(file)));
        if (suffix.equals(".png")) {
            String title = title(name.substring(0, name.lastIndexOf('.')));
            return List.of(new Choice(title, () -> {
                try (var in = Files.newInputStream(file)) {
                    return Look.png(title, bounded(in, Look.MAX_BYTES), false);
                }
            }));
        }
        return pack(file);
    }

    private static String title(String text) {
        String clean = text.replaceAll("[\\p{Cntrl}§]", "").strip();
        if (clean.isEmpty()) return "Imported skin";
        return clean.substring(0, clean.offsetByCodePoints(0, Math.min(24, clean.codePointCount(0, clean.length()))));
    }

    // Read only selected entries, never unpack a user's archive into the instance.
    private static ByteArrayInputStream bounded(InputStream in, int limit) throws IOException {
        byte[] bytes = in.readNBytes(limit + 1);
        if (bytes.length > limit) throw new IOException("File is too large.");
        return new ByteArrayInputStream(bytes);
    }

    private static ByteArrayInputStream entry(ZipFile zip, String path, int limit) throws IOException {
        var entry = zip.getEntry(path);
        if (entry == null || entry.isDirectory() || entry.getSize() > limit)
            throw new IOException("Missing or oversized skin file.");
        try (var in = zip.getInputStream(entry)) {
            return bounded(in, limit);
        }
    }

    private static String text(ZipFile zip, String path) throws IOException {
        return new String(entry(zip, path, 1048576).readAllBytes(), StandardCharsets.UTF_8);
    }

    private static List<Choice> pack(Path file) throws IOException {
        if (Files.size(file) > 64L * 1024 * 1024) throw new IOException("Pack is too large.");
        try (var zip = new ZipFile(file.toFile())) {
            var manifest = zip.stream().map(ZipEntry::getName)
                    .filter(n -> n.equals("skins.json") || n.endsWith("/skins.json"))
                    .findFirst().orElseThrow(() -> new IOException("Missing skins.json"));
            String root = manifest.substring(0, manifest.length() - "skins.json".length());
            var skins = JsonParser.parseString(text(zip, manifest)).getAsJsonObject().getAsJsonArray("skins");
            if (skins == null || skins.isEmpty() || skins.size() > 1024) throw new IOException("Invalid skin list.");
            List<Choice> result = new ArrayList<>();
            for (var element : skins) {
                if (!element.isJsonObject()) continue;
                var skin = element.getAsJsonObject();
                if (!skin.has("texture") || !skin.has("geometry")
                        || !skin.get("texture").isJsonPrimitive() || !skin.get("geometry").isJsonPrimitive()) continue;
                String texture = skin.get("texture").getAsString();
                String model = skin.get("geometry").getAsString();
                String name = title(skin.has("localization_name") && skin.get("localization_name").isJsonPrimitive()
                        ? skin.get("localization_name").getAsString() : texture);
                result.add(new Choice(name, () -> {
                    try (var selected = new ZipFile(file.toFile())) {
                        var png = entry(selected, root + texture, Look.MAX_BYTES);
                        boolean slim = model.equalsIgnoreCase("geometry.humanoid.customSlim");
                        var base = Look.png(name, png, slim);
                        String data = selected.getEntry(root + "geometry.json") == null ? ""
                                : text(selected, root + "geometry.json");
                        String patch = Look.JSON.toJson(Map.of("geometry", Map.of("default", model)));
                        var raw = new SkinData("", patch, base.skin().skinData(), List.of(), null, data,
                                "0.0.0", "", false, false, false, true, "", "", slim ? "Slim" : "Wide",
                                "#0", List.of(), List.of(), true);
                        return new Look(name, raw, slim, false).checked();
                    }
                }));
            }
            if (result.isEmpty()) throw new IOException("No skins found.");
            return List.copyOf(result);
        }
    }
}
