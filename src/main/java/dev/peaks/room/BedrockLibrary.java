// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.raphimc.minecraftauth.playfab.data.PlayFabConstants;

final class BedrockLibrary {
    private static final URI INVENTORY = URI.create(
            "https://entitlements.mktpl.minecraft-services.net/api/v1.0/player/inventory?includeReceipt=false");
    private static final URI CATALOG = URI.create(
            "https://" + PlayFabConstants.BEDROCK_PLAY_FAB_TITLE_ID + ".playfabapi.com/Catalog/GetItems");

    record Snapshot(JsonArray active, String appearanceStatus, List<Item> items, String inventoryStatus) {}

    record Item(String title, String kind, Set<String> ids) {
        boolean matches(Look look) {
            if (ids.contains(Account.appearanceId(look.skin().skinId()))) return true;
            return look.skin().personaPieces().stream().anyMatch(piece ->
                    ids.contains(Account.appearanceId(piece.id())) || ids.contains(Account.appearanceId(piece.productId())));
        }
    }

    private BedrockLibrary() {}

    static Snapshot read(Account.Link account, String locale) throws InterruptedException {
        String signInError = "Could not refresh your Bedrock account. Relink it in Bedrock settings.";
        final String session;
        try {
            session = account.manager().getMinecraftSession().getUpToDate().getAuthorizationHeader();
        } catch (Exception exception) {
            if (exception instanceof InterruptedException interrupted) throw interrupted;
            return new Snapshot(null, signInError, List.of(), signInError);
        }

        JsonArray active = null;
        String activeStatus = "";
        List<Item> items = List.of();
        String inventoryStatus = "";
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()) {
            // Keep independent outcomes. The catalog can fail while the active outfit still succeeds.
            try {
                var playFab = account.manager().getPlayFabToken().getUpToDate();
                active = Account.active(client, session, playFab.getPlayFabId());
            } catch (InterruptedException exception) {
                throw exception;
            } catch (Account.Missing exception) {
                activeStatus = exception.getMessage();
            } catch (Exception exception) {
                activeStatus = "Bedrock’s active outfit service could not be reached.";
            }
            try {
                var response = Account.request(client,
                        Account.requestTo(INVENTORY).header("Authorization", session).GET().build(), "Bedrock inventory");
                var ids = entitlementIds(response);
                if (!ids.isEmpty()) {
                    var entity = account.manager().getPlayFabToken().getUpToDate().getEntityToken().getToken();
                    var owned = catalog(client, entity, ids);
                    if (owned.isEmpty()) throw new Account.Missing("The catalog did not return details for your owned items.");
                    var parentIds = new LinkedHashSet<String>();
                    for (var item : owned) {
                        if (kind(item) == null) continue;
                        for (var tag : Account.array(item, "Tags"))
                            if (tag instanceof JsonPrimitive value && value.isString() && safeId(value.getAsString()))
                                parentIds.add(value.getAsString());
                    }
                    parentIds.removeAll(ids);
                    List<JsonObject> parents = List.of();
                    try {
                        parents = catalog(client, entity, List.copyOf(parentIds));
                    } catch (InterruptedException exception) {
                        throw exception;
                    } catch (Exception exception) {
                        inventoryStatus = "Some cosmetic names could not be loaded. Try Sync Library again.";
                    }
                    items = resolve(owned, parents, locale);
                }
                if (items.isEmpty() && inventoryStatus.isEmpty()) inventoryStatus = "This account returned no owned cosmetic items.";
            } catch (InterruptedException exception) {
                throw exception;
            } catch (Account.Missing exception) {
                inventoryStatus = exception.getMessage();
            } catch (Exception exception) {
                inventoryStatus = "Bedrock inventory could not be loaded. Try Sync Library again.";
            }
        }
        return new Snapshot(active, activeStatus, items, inventoryStatus);
    }

    static List<String> entitlementIds(JsonObject response) throws Account.Missing {
        var container = Account.object(Account.object(response, "result"), "inventory");
        if (!(container.get("entitlements") instanceof JsonArray verified))
            throw new Account.Missing("Bedrock inventory returned an unexpected response.");
        var ids = new LinkedHashSet<String>();
        for (var element : verified) {
            if (!(element instanceof JsonObject entitlement)) continue;
            var id = Account.text(entitlement, "id");
            if (safeId(id)) ids.add(id);
        }
        if (ids.size() > 4096) throw new Account.Missing("The owned inventory exceeds the supported catalog size.");
        return List.copyOf(ids);
    }

    private static boolean safeId(String value) {
        return value.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    private static List<JsonObject> catalog(HttpClient client, String entity, List<String> ids) throws Exception {
        var items = new ArrayList<JsonObject>();
        for (int start = 0; start < ids.size(); start += 50) {
            var batch = new JsonArray();
            var requested = new LinkedHashSet<>(ids.subList(start, Math.min(start + 50, ids.size())));
            requested.forEach(batch::add);
            var payload = new JsonObject();
            payload.add("Ids", batch);
            var response = Account.request(client, Account.requestTo(CATALOG).header("X-EntityToken", entity)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build(), "Bedrock catalog");
            for (var entry : Account.array(Account.object(response, "data"), "Items"))
                if (entry instanceof JsonObject item && requested.contains(Account.text(item, "Id"))) items.add(item);
        }
        return items;
    }

    static List<Item> resolve(List<JsonObject> owned, List<JsonObject> parents, String locale) {
        var products = new HashMap<String, JsonObject>();
        for (var item : parents) products.put(Account.text(item, "Id"), item);
        var resolved = new LinkedHashMap<String, Item>();
        for (var item : owned) {
            var parent = item;
            String id = Account.text(item, "Id");
            if (id.isBlank()) continue;
            String kind = kind(item);
            for (var tag : Account.array(item, "Tags")) {
                if (!(tag instanceof JsonPrimitive value) || !value.isString()) continue;
                var product = products.get(value.getAsString());
                if (product != null && Account.array(product, "ItemReferences").asList().stream().anyMatch(
                        reference -> reference instanceof JsonObject itemRef && id.equals(Account.text(itemRef, "Id")))) {
                    parent = product;
                    if (kind == null) kind = kind(product);
                    break;
                }
            }
            if (kind == null) continue;
            var name = title(parent, locale);
            if (name.isBlank()) name = title(item, locale);
            if (name.isBlank()) name = kind + " · " + id.substring(0, Math.min(id.length(), 8));
            var ids = new LinkedHashSet<String>();
            addAliases(item, ids);
            addAliases(parent, ids);
            var key = Account.text(parent, "Id");
            var previous = resolved.get(key);
            if (previous != null) ids.addAll(previous.ids());
            resolved.put(key, new Item(name, kind, Set.copyOf(ids)));
        }
        return resolved.values().stream().sorted(Comparator.comparing(Item::title, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static void addAliases(JsonObject item, Set<String> ids) {
        var id = Account.appearanceId(Account.text(item, "Id"));
        if (!id.isBlank()) ids.add(id);
        for (var alias : Account.array(item, "AlternateIds")) {
            if (alias instanceof JsonObject value && "FriendlyId".equalsIgnoreCase(Account.text(value, "Type"))) {
                var friendly = Account.appearanceId(Account.text(value, "Value"));
                if (!friendly.isBlank()) ids.add(friendly);
            }
        }
    }

    private static String kind(JsonObject item) {
        var kind = kindName(Account.text(item, "ContentType"));
        if (kind != null) return kind;
        for (var tag : Account.array(item, "Tags")) if (tag instanceof JsonPrimitive value && value.isString()) {
            kind = kindName(value.getAsString());
            if (kind != null) return kind;
        }
        return null;
    }

    private static String kindName(String type) {
        return switch (type.toLowerCase(Locale.ROOT).replaceAll("[_ -]", "")) {
            case "skinpack" -> "Skin pack";
            case "skin" -> "Skin";
            case "persona", "personapiece", "charactercreator", "charactercreatoritem" -> "Character item";
            case "cape" -> "Cape";
            case "emote" -> "Emote";
            default -> null;
        };
    }

    private static String title(JsonObject item, String locale) {
        var titles = Account.object(item, "Title");
        var language = locale.replace('_', '-').toLowerCase(Locale.ROOT);
        var keys = new LinkedHashSet<>(List.of(language, language.split("-", 2)[0], "en-us", "en", "neutral"));
        keys.addAll(titles.keySet());
        for (var key : keys) {
            for (var actual : titles.keySet()) if (actual.equalsIgnoreCase(key)) {
                var title = Account.text(titles, actual).replaceAll("[\\p{Cntrl}§]", "").strip();
                if (!title.isBlank() && !safeId(title) && !title.toLowerCase(Locale.ROOT).startsWith("mc pack item"))
                    return title;
            }
        }
        return "";
    }
}
