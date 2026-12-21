// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.google.gson.*;
import com.viaversion.viafabricplus.save.SaveManager;
import java.io.IOException;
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
        var xuid = account.getMinecraftMultiplayerToken().getCached().getXuid();
        if (xuid == null || xuid.isBlank()) return "offline";
        return UUID
                .nameUUIDFromBytes(("peaks-room:" + xuid)
                                .getBytes(StandardCharsets.UTF_8))
                .toString();
    }
    record Link(BedrockAuthManager manager, String owner, String displayName) {
        boolean current() {
            return manager == Account.current() && owner.equals(Account.owner(manager));
        }
    }

    static Link linked() {
        var manager = current();
        String key = owner(manager);
        if (key.equals("offline")) return null;
        return new Link(manager, key, manager.getMinecraftMultiplayerToken().getCached().getDisplayName());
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

    // Active appearance metadata and inventory are read-only and fetched independently.
    static JsonArray active(HttpClient client, String session, String playerId)
            throws IOException, InterruptedException, Missing {
        var id = playerId.toLowerCase(Locale.ROOT);
        if (!id.matches("[a-f0-9]{1,32}")) throw new Missing("The linked Bedrock account ID was unavailable.");
        var url = URI.create("https://persona-secondary.franchise.minecraft-services.net/api/v1.0/appearance/active?ids=" + id);
        var response = request(client, requestTo(url).header("Authorization", session).GET().build(), "Bedrock appearance");
        return parse(response, id);
    }

    static HttpRequest.Builder requestTo(URI uri) {
        return HttpRequest.newBuilder(uri).header("Accept", "application/json").timeout(Duration.ofSeconds(15));
    }

    static JsonObject request(HttpClient client, HttpRequest request, String service)
            throws IOException, InterruptedException, Missing {
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (var body = response.body()) {
            if (response.statusCode() == 401 || response.statusCode() == 403)
                throw new Missing(service + " denied access. Relink your Bedrock account.");
            if (response.statusCode() == 429)
                throw new Missing(service + " is busy. Try syncing again shortly.");
            if (response.statusCode() != 200)
                throw new Missing(service + " returned HTTP " + response.statusCode() + ".");
            int limit = 8 * 1024 * 1024;
            byte[] bytes = body.readNBytes(limit + 1);
            if (bytes.length > limit) throw new Missing(service + " returned too much data.");
            try {
                return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException e) {
                throw new Missing(service + " returned an unreadable response.");
            }
        }
    }

    static JsonArray parse(String json, String id) throws Missing {
        return parse(JsonParser.parseString(json).getAsJsonObject(), id);
    }

    private static JsonArray parse(JsonObject response, String id) throws Missing {
        var results = object(response, "result");
        for (var entry : results.entrySet()) {
            if (!entry.getKey().equalsIgnoreCase(id) || !(entry.getValue() instanceof JsonObject profile)) continue;
            var pieces = object(profile, "personaCollection").get("universalApp");
            if (pieces instanceof JsonArray array && !array.isEmpty()) return array;
            break;
        }
        throw new Missing("No active Bedrock outfit was returned for this account.");
    }

    static JsonObject object(JsonObject parent, String field) {
        return parent.get(field) instanceof JsonObject value ? value : new JsonObject();
    }

    static JsonArray array(JsonObject parent, String field) {
        return parent.get(field) instanceof JsonArray value ? value : new JsonArray();
    }

    static String text(JsonObject parent, String field) {
        return parent.get(field) instanceof JsonPrimitive value && value.isString() ? value.getAsString().strip() : "";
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
    static String appearanceId(String value) {
        return value.split("/", 2)[0].strip().toLowerCase(Locale.ROOT);
    }

    private static boolean isEmote(String type) {
        return "emote".equalsIgnoreCase(type) || "persona_emote".equalsIgnoreCase(type);
    }

    static boolean matches(JsonArray pieces, Look look) {
        if (look == null) return false;
        Set<String> wanted = new HashSet<>(), actual = new HashSet<>();
        for (var entry : pieces) {
            if (!(entry instanceof JsonObject piece)) continue;
            var reference = text(piece, "id");
            var parts = reference.split("/", 2);
            if ((parts.length == 2 && parts[1].equalsIgnoreCase("e"))
                    || isEmote(text(piece, "type")) || isEmote(text(piece, "pieceType"))) continue;
            var id = appearanceId(reference);
            if (!id.isEmpty()) wanted.add(id);
        }
        if (wanted.isEmpty()) return false;
        if (!look.persona()) return wanted.equals(Set.of(appearanceId(look.skin().skinId())));
        for (var piece : look.skin().personaPieces())
            if (!isEmote(piece.type())) actual.add(appearanceId(piece.id()));
        return wanted.equals(actual);
    }
}
