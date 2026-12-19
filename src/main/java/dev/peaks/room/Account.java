// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.google.gson.*;
import com.viaversion.viafabricplus.save.SaveManager;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

final class Account {
    static BedrockAuthManager current() {
        return SaveManager.INSTANCE.getAccountsSave().getBedrockAccount();
    }
    static String owner(BedrockAuthManager account) {
        if (account == null || !account.getMinecraftMultiplayerToken().hasValue())
            return "offline";
        return UUID
                .nameUUIDFromBytes(("peaks-room:" + account.getMinecraftMultiplayerToken().getCached().getXuid())
                                .getBytes(StandardCharsets.UTF_8))
                .toString();
    }
    static Wardrobe wardrobe(String owner) {
        return new Wardrobe(
                FabricLoader.getInstance().getConfigDir().resolve("peaks-dressing-room").resolve(owner));
    }
    static boolean ownId(BedrockAuthManager account, UUID uuid) {
        if (account == null || !account.getMinecraftMultiplayerToken().hasValue())
            return false;
        return uuid.equals(account.getMinecraftMultiplayerToken().getCached().getUuid());
    }
    static final class Missing extends Exception {
        Missing(String text) {
            super(text);
        }
    }

    // The service gives piece references. Never map them onto an unrelated skin or fetch a marketplace pack.
    static JsonArray active(BedrockAuthManager account) throws Exception {
        if (account == null)
            throw new Missing("Sign in through Bedrock settings first.");
        var auth = account.getMinecraftSession().getUpToDate().getAuthorizationHeader();
        var id = account.getPlayFabToken().getUpToDate().getPlayFabId().toLowerCase(Locale.ROOT);
        Look.require(id.matches("[a-f0-9]{1,32}"));
        var url = URI.create(
                "https://persona-secondary.franchise.minecraft-services.net/api/v1.0/appearance/active?ids="
                + id);
        var request = HttpRequest.newBuilder(url)
                              .timeout(Duration.ofSeconds(12))
                              .header("Authorization", auth)
                              .GET()
                              .build();
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build()) {
            var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var in = response.body()) {
                if (response.statusCode() != 200)
                    throw new Missing(
                            "Bedrock service returned " + response.statusCode() + ". Try signing in again.");
                byte[] bytes = in.readNBytes(262145);
                Look.require(bytes.length < 262145);
                return parse(new String(bytes, StandardCharsets.UTF_8), id);
            }
        }
    }
    static JsonArray parse(String json, String id) throws Missing {
        var results = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("result");
        for (var e : results.entrySet())
            if (e.getKey().equalsIgnoreCase(id)) {
                var pieces = e.getValue()
                                     .getAsJsonObject()
                                     .getAsJsonObject("personaCollection")
                                     .getAsJsonArray("universalApp");
                if (pieces != null && !pieces.isEmpty())
                    return pieces;
            }
        throw new Missing("No active cloud look. Try Import.");
    }
    // Bedrock Worlds installs default-cast descriptions beside the dedicated server.
    static String cast(JsonArray pieces) throws Exception {
        var dir = FabricLoader.getInstance().getGameDir().resolve("Bedrock worlds/definitions/persona");
        if (!Files.isDirectory(dir))
            return null;
        try (var files = Files.newDirectoryStream(dir, "*_Dcast.json")) {
            for (var file : files) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 32768)
                    continue;
                var doc = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (pieces.equals(doc.getAsJsonArray("appearance")))
                    return file.getFileName().toString().split("_")[1].trim();
            }
        }
        return null;
    }
    static boolean matches(JsonArray pieces, Look look) {
        if (look == null)
            return false;
        Set<String> wanted = new HashSet<>(), actual = new HashSet<>();
        for (var entry : pieces) {
            var piece = entry.getAsJsonObject();
            if (!piece.has("id"))
                continue;
            var id = piece.get("id").getAsString().split("/", 2);
            if (id.length > 1 && id[1].contains("e"))
                continue;
            wanted.add(id[0].toLowerCase(Locale.ROOT));
        }
        if (wanted.isEmpty())
            return false;
        if (!look.persona())
            return wanted.contains(look.skin().skinId().toLowerCase(Locale.ROOT));
        for (var piece : look.skin().personaPieces())
            if (!piece.type().equalsIgnoreCase("emote"))
                actual.add(piece.id().toLowerCase(Locale.ROOT));
        return wanted.equals(actual);
    }
}
