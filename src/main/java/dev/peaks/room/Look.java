// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.google.gson.*;
import com.viaversion.viafabricplus.protocoltranslator.impl.provider.viabedrock.ViaFabricPlusSkinProvider;
import com.viaversion.viafabricplus.util.bedrock.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.types.primitive.ImageType;

public record Look(String name, SkinData skin, boolean slim, boolean cape) {
    static final int MAX_BYTES = 8 * 1024 * 1024;
    static final Gson JSON =
            new GsonBuilder()
                    .disableHtmlEscaping()
                    .registerTypeAdapter(BufferedImage.class,
                            (JsonSerializer<BufferedImage>) (im, t, c) -> {
                                var data = new JsonObject();
                                data.addProperty("width", im.getWidth());
                                data.addProperty("height", im.getHeight());
                                data.addProperty("rgba", pixels(im));
                                return data;
                            })
                    .registerTypeAdapter(BufferedImage.class,
                            (JsonDeserializer<BufferedImage>) (j, t, c) -> {
                                var data = j.getAsJsonObject();
                                int w = data.get("width").getAsInt(), h = data.get("height").getAsInt();
                                require(w > 0 && w <= 2048 && h > 0 && h <= 2048);
                                byte[] rgba = Base64.getDecoder().decode(data.get("rgba").getAsString());
                                require(rgba.length == w * h * 4);
                                var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                                for (int i = 0, k = 0; i < w * h; i++, k += 4)
                                    image.setRGB(i % w, i / w,
                                            (rgba[k + 3] << 24) | ((rgba[k] & 255) << 16)
                                                    | ((rgba[k + 1] & 255) << 8) | (rgba[k + 2] & 255));
                                return image;
                            })
                    .create();

    public Look {
        require(name != null && name.length() <= 32 && !name.isBlank() && skin != null);
        require(skin.skinData() != null && skin.animations() != null && skin.animations().size() <= 16);
        require(skin.personaPieces() != null && skin.personaPieces().size() <= 128 && skin.tintColors() != null
                && skin.tintColors().size() <= 128);
        require(skin.geometryData() != null && skin.geometryData().length() <= 1048576
                && skin.skinResourcePatch() != null);
        long area = area(skin.skinData()) + area(skin.capeData());
        for (var a : skin.animations()) {
            require(a.image() != null && a.frames() >= 1 && a.frames() <= 128 && a.frames() == (int) a.frames());
            area += area(a.image());
        }
        require(area <= 1048576);
    }

    static long area(BufferedImage i) {
        return i == null ? 0 : (long) i.getWidth() * i.getHeight();
    }
    static void require(boolean ok) {
        if (!ok)
            throw new IllegalArgumentException("Unsupported skin");
    }
    static String pixels(BufferedImage image) {
        return Base64.getEncoder().encodeToString(ImageType.getImageData(image));
    }
    static String encode(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
    static String patch(boolean slim) {
        return "{\"geometry\":{\"default\":\"geometry.humanoid.custom" + (slim ? "Slim" : "") + "\"}}";
    }

    static Look png(String name, InputStream input, boolean slim) throws IOException {
        try (var stream = new MemoryCacheImageInputStream(input)) {
            var reader = ImageIO.getImageReadersByFormatName("png").next();
            try {
                reader.setInput(stream);
                int w = reader.getWidth(0);
                require((w == 64 || w == 128 || w == 256) && reader.getHeight(0) == w);
                var im = reader.read(0);
                var data = new SkinData("", patch(slim), im, List.of(), null, "", "0.0.0", "", false, false,
                        false, true, "", "", slim ? "Slim" : "Wide", "#0", List.of(), List.of(), true);
                return new Look(name, data, slim, false);
            } finally {
                reader.dispose();
            }
        }
    }

    static Look fromBedrock(SkinData data) {
        boolean slim = "slim".equalsIgnoreCase(data.armSize())
                || data.skinResourcePatch().toLowerCase(Locale.ROOT).contains("customslim");
        return new Look("Bedrock character", data, slim, data.capeData() != null).checked();
    }

    // The proxy deliberately sends render fields only. No account, purchase or trust data is inferred.
    static Look fromProxy(BedrockSkinAppearance appearance) {
        var animations = appearance.animations().stream()
                .map(a -> new SkinData.AnimationData(a.image(), a.type(), a.frames(), a.expression())).toList();
        var skin = new SkinData("", appearance.skinResourcePatch(), appearance.skinData(), animations,
                appearance.capeData(), appearance.geometryData(), "0.0.0", "", appearance.premium(),
                appearance.persona(), !appearance.persona() && appearance.capeData() != null, true,
                "", "", appearance.armSize(), "#0", List.of(), List.of(), true);
        return fromBedrock(skin);
    }

    Look checked() {
        var model = model();
        if (!model.classic()) {
            require(model.base() != null || model.strips().stream().anyMatch(DressingRoomModel.Strip::body));
        } else {
            int w = skin.skinData().getWidth();
            require(w >= 64 && w <= 1024 && w % 64 == 0 && skin.skinData().getHeight() == w);
        }
        return this;
    }

    Look copy() {
        return JSON.fromJson(JSON.toJson(this), Look.class);
    }

    boolean persona() {
        return skin.persona() || !skin.personaPieces().isEmpty();
    }

    DressingRoomModel model() {
        return DressingRoomModel.select(ViaFabricPlusSkinProvider.appearance(skin));
    }

    BedrockSkinAppearance appearance() {
        var raw = ViaFabricPlusSkinProvider.appearance(skin);
        var model = DressingRoomModel.select(raw);
        String resource = raw.skinResourcePatch();
        String geometry = raw.geometryData();
        if (model.classic()) {
            if (model.strips().isEmpty()) {
                resource = patch(slim);
                // Do not activate a different model when the user changes classic arm width.
                geometry = "";
            } else {
                // Keep animated slots intact when switching the classic arm width.
                var json = JsonParser.parseString(resource).getAsJsonObject();
                json.getAsJsonObject("geometry").addProperty("default",
                        slim ? "geometry.humanoid.customSlim" : "geometry.humanoid.custom");
                resource = json.toString();
            }
        }
        return new BedrockSkinAppearance(raw.skinData(), cape ? raw.capeData() : null, resource,
                geometry, slim ? "slim" : "wide", persona(), skin.premium(), raw.animations());
    }

    static String pieceType(String type) {
        if (type.startsWith("persona_"))
            return type;
        return "persona_" + type.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    UUID fingerprint() {
        String json = JSON.toJson(this);
        require(json.length() <= MAX_BYTES);
        return UUID.nameUUIDFromBytes(json.getBytes(StandardCharsets.UTF_8));
    }

    // Build only skin keys. Keep the host's login, device, version and session fields intact.
    Map<String, Object> claims() {
        return claims(appearance());
    }

    Map<String, Object> claims(BedrockSkinAppearance appearance) {
        var map = new HashMap<String, Object>();
        var im = skin.skinData();
        var data = pixels(im);
        map.put("SkinId", "PeaksRoom-" + fingerprint());
        map.put("SkinData", data);
        map.put("SkinImageWidth", im.getWidth());
        map.put("SkinImageHeight", im.getHeight());
        map.put("SkinResourcePatch", encode(appearance.skinResourcePatch()));
        if (!appearance.geometryData().isBlank()) {
            map.put("SkinGeometryData", encode(appearance.geometryData()));
            map.put("SkinGeometryDataEngineVersion", encode(skin.geometryDataEngineVersion()));
        }
        map.put("SkinAnimationData", encode(skin.animationData()));
        map.put("SkinColor", skin.skinColor());
        map.put("ArmSize", slim ? "slim" : "wide");
        map.put("TrustedSkin", false);
        map.put("PremiumSkin", false);
        map.put("OverrideSkin", true);
        map.put("PersonaSkin", persona());
        map.put("PersonaPieces",
                skin.personaPieces()
                        .stream()
                        .map(p
                                -> Map.of("PieceId", p.id(), "PieceType", pieceType(p.type()), "PackId",
                                        p.packId(), "IsDefault", p.defaultPiece(), "ProductId", p.productId()))
                        .toList());
        map.put("PieceTintColors",
                skin.tintColors()
                        .stream()
                        .map(t -> Map.of("PieceType", pieceType(t.type()), "Colors", t.colors()))
                        .toList());
        map.put("AnimatedImageData",
                skin.animations()
                        .stream()
                        .map(a
                                -> Map.of("Image", pixels(a.image()), "ImageHeight", a.image().getHeight(),
                                        "ImageWidth", a.image().getWidth(), "Type", a.type(), "Frames",
                                        a.frames(), "AnimationExpression", a.expression()))
                        .toList());
        var cloak = cape ? skin.capeData() : null;
        map.put("CapeId", cloak == null ? "" : skin.capeId());
        map.put("CapeData", cloak == null ? "" : pixels(cloak));
        map.put("CapeImageWidth", cloak == null ? 0 : cloak.getWidth());
        map.put("CapeImageHeight", cloak == null ? 0 : cloak.getHeight());
        map.put("CapeOnClassicSkin", cloak != null && !persona());
        return map;
    }
}
