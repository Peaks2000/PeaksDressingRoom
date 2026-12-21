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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import net.raphimc.minecraftauth.playfab.data.PlayFabConstants;

final class BedrockLibrary {
    private static final URI INVENTORY = URI.create(
            "https://entitlements.mktpl.minecraft-services.net/api/v1.0/player/inventory?includeReceipt=false");
    private static final URI CATALOG = URI.create(
            "https://" + PlayFabConstants.BEDROCK_PLAY_FAB_TITLE_ID + ".playfabapi.com/Catalog/GetItems");
    private static final URI SEARCH = URI.create(
            "https://" + PlayFabConstants.BEDROCK_PLAY_FAB_TITLE_ID + ".playfabapi.com/Catalog/Search");

    /** The groups Bedrock's character creator uses, in its order. */
    enum Category {
        SKIN("Skin", "persona_skin", "persona_body", "persona_arms", "persona_legs"),
        HAIR("Hair", "persona_hair"),
        EYES("Eyes", "persona_eyes"),
        MOUTH("Mouth", "persona_mouth"),
        FACIAL_HAIR("Facial hair", "persona_facial_hair"),
        HEAD("Head", "persona_head"),
        FACE("Face", "persona_face_accessory"),
        TOPS("Tops", "persona_top", "persona_dress"),
        OUTERWEAR("Outerwear", "persona_outerwear"),
        BOTTOMS("Bottoms", "persona_bottom", "persona_high_pants"),
        GLOVES("Gloves", "persona_hand"),
        FOOTWEAR("Footwear", "persona_feet"),
        BACK("Back", "persona_back"),
        CAPES("Capes", "persona_capes"),
        EMOTES("Emotes", "persona_emote"),
        OTHER("Other");

        final String label;
        private final List<String> types;

        Category(String label, String... types) {
            this.label = label;
            this.types = List.of(types);
        }

        static Category of(String pieceType, String kind) {
            for (var category : values())
                if (category.types.contains(pieceType.toLowerCase(Locale.ROOT))) return category;
            return switch (kind) {
                case "Cape" -> CAPES;
                case "Emote" -> EMOTES;
                default -> OTHER;
            };
        }
    }

    record Snapshot(JsonArray active, String appearanceStatus, List<Item> items, String inventoryStatus) {}

    record Item(String title, String kind, Category category, String preview, Set<String> ids) {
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
                    var products = new ArrayList<>(parents);
                    // Character parts are often owned by an id that only its store entry names.
                    if (needsStoreSearch(owned, products)) {
                        try {
                            products.addAll(storeEntries(client, entity, new LinkedHashSet<>(ids)));
                        } catch (InterruptedException exception) {
                            throw exception;
                        } catch (Exception exception) {
                            inventoryStatus = "Some cosmetic names could not be loaded. Try Sync again.";
                            LOG.log(System.Logger.Level.WARNING, "Character store search failed: {0}", exception.getMessage());
                        }
                    }
                    items = resolve(owned, products, locale);
                    var counts = new TreeMap<Category, Integer>();
                    items.forEach(item -> counts.merge(item.category(), 1, Integer::sum));
                    LOG.log(System.Logger.Level.INFO, "Bedrock inventory: {0} owned ids, {1} catalog items, {2} shown {3}",
                            ids.size(), owned.size(), items.size(), counts);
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

    private static final System.Logger LOG = System.getLogger("PeaksRoom");

    static boolean needsStoreSearch(List<JsonObject> owned, List<JsonObject> products) {
        var listed = new HashSet<String>();
        for (var list : List.of(owned, products))
            for (var product : list) {
                if (pieceType(product).isEmpty()) continue;
                listed.add(Account.text(product, "Id"));
                for (var reference : Account.array(product, "ItemReferences"))
                    if (reference instanceof JsonObject value) listed.add(Account.text(value, "Id"));
            }
        return owned.stream().anyMatch(item -> "Character item".equals(kind(item)) && !listed.contains(Account.text(item, "Id")));
    }

    /** Pages through the character creator store and keeps the entries for owned items. */
    private static List<JsonObject> storeEntries(HttpClient client, String entity, Set<String> owned) throws Exception {
        var found = new ArrayList<JsonObject>();
        var missing = new HashSet<>(owned);
        String continuation = null;
        for (int page = 0; page < 200 && !missing.isEmpty(); page++) {
            var payload = new JsonObject();
            payload.addProperty("Filter", "contentType eq 'PersonaDurable'");
            payload.addProperty("Count", 50);
            if (continuation != null) payload.addProperty("ContinuationToken", continuation);
            var response = Account.request(client, Account.requestTo(SEARCH).header("X-EntityToken", entity)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build(), "Bedrock store");
            var data = Account.object(response, "data");
            for (var entry : Account.array(data, "Items")) {
                if (!(entry instanceof JsonObject product)) continue;
                boolean mine = missing.remove(Account.text(product, "Id"));
                for (var reference : Account.array(product, "ItemReferences"))
                    if (reference instanceof JsonObject value) mine |= missing.remove(Account.text(value, "Id"));
                if (mine) found.add(product);
            }
            continuation = Account.text(data, "ContinuationToken");
            if (continuation.isEmpty()) break;
        }
        return found;
    }

    private static String pieceType(JsonObject item) {
        return Account.text(Account.object(item, "DisplayProperties"), "pieceType");
    }

    private static String preview(JsonObject item) {
        String fallback = "";
        for (var element : Account.array(item, "Images")) {
            if (!(element instanceof JsonObject image)) continue;
            var url = Account.text(image, "Url");
            if ("Thumbnail".equalsIgnoreCase(Account.text(image, "Type"))
                    || "Thumbnail".equalsIgnoreCase(Account.text(image, "Tag"))) return url;
            if (fallback.isEmpty()) fallback = url;
        }
        return fallback;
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
        var byContent = new HashMap<String, JsonObject>();
        for (var item : parents) {
            products.put(Account.text(item, "Id"), item);
            for (var reference : Account.array(item, "ItemReferences"))
                if (reference instanceof JsonObject value) byContent.putIfAbsent(Account.text(value, "Id"), item);
        }
        var resolved = new LinkedHashMap<String, Item>();
        for (var item : owned) {
            var parent = item;
            String id = Account.text(item, "Id");
            if (id.isBlank()) continue;
            String kind = kind(item);
            for (var tag : Account.array(item, "Tags")) {
                if (!(tag instanceof JsonPrimitive value) || !value.isString()) continue;
                var product = products.get(value.getAsString());
                if (product != null && references(product, id)) {
                    parent = product;
                    break;
                }
            }
            // Only character store entries are matched without a tag, so bundles cannot rename items.
            if (parent == item && byContent.containsKey(id) && !pieceType(byContent.get(id)).isEmpty())
                parent = byContent.get(id);
            if (kind == null) kind = kind(parent);
            if (kind == null) continue;
            var name = title(parent, locale);
            if (name.isBlank()) name = title(item, locale);
            if (name.isBlank()) name = kind + " · " + id.substring(0, Math.min(id.length(), 8));
            var ids = new LinkedHashSet<String>();
            addAliases(item, ids);
            addAliases(parent, ids);
            var type = pieceType(parent).isEmpty() ? pieceType(item) : pieceType(parent);
            var picture = preview(parent).isEmpty() ? preview(item) : preview(parent);
            var key = Account.text(parent, "Id");
            var previous = resolved.get(key);
            if (previous != null) ids.addAll(previous.ids());
            resolved.put(key, new Item(name, kind, Category.of(type, kind), picture, Set.copyOf(ids)));
        }
        return resolved.values().stream().sorted(Comparator.comparing(Item::title, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static boolean references(JsonObject product, String id) {
        return Account.array(product, "ItemReferences").asList().stream().anyMatch(
                reference -> reference instanceof JsonObject value && id.equals(Account.text(value, "Id")));
    }

    private static void addAliases(JsonObject item, Set<String> ids) {
        var id = Account.appearanceId(Account.text(item, "Id"));
        if (!id.isBlank()) ids.add(id);
        // The piece id a worn outfit carries.
        for (var pack : Account.array(Account.object(item, "DisplayProperties"), "packIdentity")) {
            if (pack instanceof JsonObject value) {
                var piece = Account.appearanceId(Account.text(value, "uuid"));
                if (!piece.isBlank()) ids.add(piece);
            }
        }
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
            case "persona", "personadurable", "personapiece", "charactercreator", "charactercreatoritem" -> "Character item";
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
