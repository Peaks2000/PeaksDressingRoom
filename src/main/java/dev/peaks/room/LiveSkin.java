// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.util.bedrock.BedrockSkinAppearance;
import com.viaversion.viafabricplus.util.bedrock.BedrockSkinBridge;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.DataValues;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.storage.HandshakeStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

final class LiveSkin {
    static final ScopedValue<Boolean> READING_JAVA_SKIN = ScopedValue.newInstance();
    private static final int SKIN_PROTOCOL = 2259;

    private LiveSkin() {}

    static Class<? extends Protocol> route(UserConnection connection) {
        if (connection == null || connection.getProtocolInfo().getClientState() != State.PLAY
                || connection.getProtocolInfo().getServerState() != State.PLAY) return null;
        for (var protocol : connection.getProtocolInfo().getPipeline().pipes()) {
            if (protocol.getClass().getName().equals(BedrockProtocol.class.getName())) return protocol.getClass();
        }
        return null;
    }

    static int wireVersion(UserConnection connection, Class<? extends Protocol> route) throws ReflectiveOperationException {
        var pipeline = connection.getProtocolInfo().getPipeline();
        if (route == BedrockProtocol.class) {
            var handshake = connection.get(HandshakeStorage.class);
            return handshake == null ? -1 : pipeline.getProtocol(BedrockProtocol.class).wireProtocolVersion(handshake.protocolVersion());
        }
        // Isolated servers have their own copy of the translator, including its handshake storage.
        var type = route.getClassLoader().loadClass(HandshakeStorage.class.getName()).asSubclass(StorableObject.class);
        var handshake = connection.get(type);
        if (handshake == null) return -1;
        int advertised = (int) type.getMethod("protocolVersion").invoke(handshake);
        return (int) route.getMethod("wireProtocolVersion", int.class).invoke(pipeline.getProtocol(route), advertised);
    }

    static boolean send(UserConnection connection, Class<? extends Protocol> route, UUID uuid,
                        SkinData skin, String name) throws Exception {
        if (wireVersion(connection, route) != SKIN_PROTOCOL) return false;
        var packet = PacketWrapper.create(ServerboundBedrockPackets.PLAYER_SKIN, connection);
        packet.write(BedrockTypes.UUID, uuid);
        packet.write(BedrockTypes.SKIN, skin);
        packet.write(BedrockTypes.STRING, name);
        packet.write(BedrockTypes.STRING, "");
        packet.sendToServer(route);
        return true;
    }

    static SkinData wardrobeSkin(Look look, BedrockSkinAppearance appearance) {
        var raw = look.skin();
        String id = "PeaksRoom-" + look.fingerprint();
        String color = raw.skinColor();
        if (color == null || !color.matches("#[0-9a-fA-F]{8}")) color = "#FFFFFFFF";
        var geometry = appearance.geometryData();
        if (geometry.isBlank()) {
            // PLAYER_SKIN validates this field as JSON, even for a plain Java skin.
            geometry = BedrockProtocol.MAPPINGS.getBedrockSkinPacks().get(DataValues.VANILLA_SKIN_PACK_KEY)
                    .content().getSortedJson("geometry.json").toString();
        }
        return new SkinData(id, appearance.skinResourcePatch(), appearance.skinData(), raw.animations(),
                appearance.capeData(), geometry, raw.geometryDataEngineVersion(), raw.animationData(),
                false, appearance.persona(), appearance.capeData() != null && !appearance.persona(), true,
                appearance.capeData() == null ? "" : raw.capeId(), id, appearance.armSize(), color,
                raw.personaPieces(), raw.tintColors(), true);
    }

    static Look javaSkin(UserConnection connection) {
        // Reuse Peaks' signed Java skin preparation. Imported wardrobe choices are skipped for this read.
        Map<String, Object> claims = new HashMap<>();
        ScopedValue.where(READING_JAVA_SKIN, true).run(() -> BedrockSkinBridge.applyClientPlayerSkin(connection, claims));
        if (!(claims.get("SkinId") instanceof String id)) return null;
        var slim = "slim".equals(claims.get("ArmSize"));
        var pixels = image(claims, "Skin");
        var cape = image(claims, "Cape");
        var patch = new String(Base64.getDecoder().decode((String) claims.get("SkinResourcePatch")), StandardCharsets.UTF_8);
        var skin = new SkinData(id, patch, pixels, List.of(), cape, "", "0.0.0", "",
                false, false, cape != null, true, String.valueOf(claims.getOrDefault("CapeId", "")),
                id, slim ? "Slim" : "Wide", "#FFFFFFFF", List.of(), List.of(), true);
        return new Look("Java skin", skin, slim, cape != null);
    }

    private static BufferedImage image(Map<String, Object> claims, String key) {
        if (!(claims.get(key + "Data") instanceof String rgba) || rgba.isEmpty()) return null;
        var json = new JsonObject();
        json.addProperty("rgba", rgba);
        json.addProperty("width", (Number) claims.get(key + "ImageWidth"));
        json.addProperty("height", (Number) claims.get(key + "ImageHeight"));
        return Look.JSON.fromJson(json, BufferedImage.class);
    }
}
