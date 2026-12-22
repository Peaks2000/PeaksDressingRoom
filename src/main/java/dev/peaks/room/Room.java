// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.viaversion.viafabricplus.settings.impl.BedrockSettings;
import com.viaversion.viafabricplus.protocoltranslator.ProtocolTranslator;
import com.viaversion.viafabricplus.settings.type.ButtonSetting;
import com.viaversion.viafabricplus.util.bedrock.*;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.raphimc.viabedrock.protocol.model.SkinData;

public final class Room implements ClientModInitializer {
    public static final Component TITLE = Component.literal("Dressing Room");
    private static volatile long wearRequest;
    private record Equipped(UserConnection connection, UUID uuid, BedrockSkinAppearance appearance) {}
    private static volatile Equipped equipped;
    private static final LinkedHashMap<UUID, Look> recent = new LinkedHashMap<>();
    private static String recentOwner;
    private static volatile UserConnection active;

    @Override
    public void onInitializeClient() {
        new ButtonSetting(BedrockSettings.INSTANCE, TITLE.copy(), () -> open(Minecraft.getInstance().gui.screen()));
        new ButtonSetting(BedrockSettings.INSTANCE, Component.translatableWithFallback(
                "bedrock_settings.viafabricplus.peaks_auto_capture", "Save Bedrock looks automatically"), Room::toggleAutoCapture) {
            @Override
            public MutableComponent displayValue() {
                return Component.literal("Save Bedrock looks automatically: " + (CAPTURE.enabled() ? "On" : "Off"));
            }
        };
        new ButtonSetting(BedrockSettings.INSTANCE, Component.translatableWithFallback(
                "bedrock_settings.viafabricplus.peaks_preview_cache", "Cache cosmetic previews"), Room::togglePreviewCache) {
            @Override
            public MutableComponent displayValue() {
                return Component.literal("Cache cosmetic previews: " + (Thumbnails.CACHE.enabled() ? "On" : "Off"));
            }
        };
    }

    static final AutoCapture CAPTURE = new AutoCapture(
            net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("peaks-dressing-room"));
    private static final SystemToast.SystemToastId CAPTURE_TOAST = new SystemToast.SystemToastId();

    static void toggleAutoCapture() {
        try {
            CAPTURE.enabled(!CAPTURE.enabled());
        } catch (java.io.IOException e) {
            System.getLogger("PeaksRoom").log(System.Logger.Level.WARNING, "Could not change automatic saving", e);
        }
    }

    // Render thread.
    private static void capture(String owner, Look look) {
        if (!CAPTURE.enabled()) return;
        var client = Minecraft.getInstance();
        String message;
        try {
            int slot = AutoCapture.store(Account.wardrobe(owner), look);
            if (slot == AutoCapture.ALREADY_SAVED) return;
            message = slot == AutoCapture.FULL ? "All " + Wardrobe.SLOTS + " slots are full. Delete one, then rejoin."
                    : "Saved to slot " + (slot + 1) + ".";
            if (slot >= 0 && client.gui.screen() instanceof DressingScreen screen) screen.captured(slot);
        } catch (java.io.IOException | RuntimeException e) {
            System.getLogger("PeaksRoom").log(System.Logger.Level.WARNING, "Could not save the Bedrock look", e);
            return;
        }
        SystemToast.addOrUpdate(client.gui.toastManager(), CAPTURE_TOAST,
                Component.literal("Your Bedrock look"), Component.literal(message));
    }

    static void togglePreviewCache() {
        try {
            Thumbnails.CACHE.enabled(!Thumbnails.CACHE.enabled());
        } catch (java.io.IOException e) {
            System.getLogger("PeaksRoom").log(System.Logger.Level.WARNING, "Could not change preview caching", e);
        }
    }

    public static void clearPreviews() {
        Minecraft.getInstance().execute(Thumbnails::clear);
    }

    public static void open(Screen parent) {
        var account = Account.linked();
        Minecraft.getInstance().gui.setScreen(account == null ? new SignInScreen(parent) : new DressingScreen(parent, account));
    }

    public static boolean isPlayingBedrock() {
        return LiveSkin.route(ProtocolTranslator.getPlayNetworkUserConnection()) != null;
    }

    static void wear(Look look, Consumer<String> status) {
        var account = Account.linked();
        if (account == null) {
            status.accept("Link your Bedrock account before applying a skin.");
            return;
        }
        long request = ++wearRequest;
        var connection = ProtocolTranslator.getPlayNetworkUserConnection();
        var route = LiveSkin.route(connection);
        if (route == null || active != connection || connection.getProtocolInfo().getUuid() == null) {
            status.accept("Saved for your next direct Bedrock join.");
            return;
        }
        var client = Minecraft.getInstance();
        var uuid = connection.getProtocolInfo().getUuid();
        boolean useJava = look == null;
        // The existing Java skin capture can wait briefly for Mojang's texture loader.
        CompletableFuture.supplyAsync(() -> useJava ? LiveSkin.javaSkin(connection) : look)
                .whenComplete((selection, error) -> client.execute(() -> {
                    if (wearRequest != request) return;
                    if (error != null || selection == null || !account.current() || active != connection
                            || ProtocolTranslator.getPlayNetworkUserConnection() != connection) {
                        status.accept("Saved. Reconnect to Bedrock to wear it.");
                        return;
                    }
                    connection.getChannel().eventLoop().execute(() -> {
                        if (wearRequest != request) return;
                        if (!account.current() || active != connection || !connection.getChannel().isActive()) {
                            client.execute(() -> {
                                if (wearRequest == request) status.accept("Saved for your next direct Bedrock join.");
                            });
                            return;
                        }
                        String message;
                        try {
                            var appearance = selection.appearance();
                            if (LiveSkin.send(connection, route, uuid, LiveSkin.wardrobeSkin(selection, appearance), selection.name())) {
                                equipped = useJava ? null : new Equipped(connection, uuid, appearance);
                                BedrockSkinBridge.installAppearance(connection, uuid, appearance);
                                message = "Skin sent. The Bedrock server controls who can see it.";
                            } else {
                                message = "Saved. Reconnect to apply the skin on this server.";
                            }
                        } catch (Exception e) {
                            System.getLogger("PeaksRoom").log(System.Logger.Level.WARNING,
                                    "Bedrock skin update could not be sent", e);
                            message = "Saved. The live update failed. Reconnect to wear it.";
                        }
                        final String result = message;
                        client.execute(() -> {
                            if (wearRequest == request) status.accept(result);
                        });
                    });
                }));
    }

    public static void begin(UserConnection c) {
        if (active != c) {
            active = c;
            equipped = null;
        }
    }
    public static void end(UserConnection c) {
        if (active == c) {
            active = null;
            equipped = null;
        }
    }

    public static boolean login(UserConnection c, Map<String, Object> claims) {
        if (c == null || c != active || LiveSkin.READING_JAVA_SKIN.isBound())
            return false;
        try {
            var account = Account.linked();
            if (account == null) return false;
            var wardrobe = Account.wardrobe(account.owner());
            int slot = wardrobe.active();
            if (slot < 0)
                return false;
            var look = wardrobe.read(slot);
            if (look == null || c != active || !account.current())
                return false;
            var uuid = c.getProtocolInfo().getUuid();
            if (uuid == null)
                return false;
            var selection = new Equipped(c, uuid, look.appearance());
            var updated = look.claims(selection.appearance);
            equipped = selection;
            BedrockSkinBridge.installAppearance(c, uuid, selection.appearance);
            claims.putAll(updated);
            return true;
        } catch (Exception e) {
            equipped = null;
            System.getLogger("PeaksRoom")
                    .log(System.Logger.Level.WARNING, "Could not equip the saved look. Using Peaks defaults.");
            return false;
        }
    }
    public static boolean selected(UserConnection c, UUID id) {
        var s = equipped;
        return s != null && s.connection == c && s.uuid.equals(id);
    }
    public static boolean ignoreEcho(UserConnection c, UUID id, BedrockSkinAppearance skin) {
        var s = equipped;
        return s != null && s.connection == c && s.uuid.equals(id) && s.appearance != skin;
    }

    // Direct LAN carries the piece and tint data. Proxy forwarding only carries renderable fields.
    public static void observe(UserConnection c, UUID uuid, SkinData data) {
        if (c == null || c != active || uuid == null || uuid.equals(c.getProtocolInfo().getUuid()) || data == null)
            return;
        remember(uuid, () -> Look.fromBedrock(data));
    }

    public static void observeProxy(UUID uuid, BedrockSkinAppearance appearance) {
        remember(uuid, () -> Look.fromProxy(appearance));
    }

    private static void remember(UUID uuid, java.util.function.Supplier<Look> decode) {
        try {
            var account = Account.current();
            if (uuid == null || !Account.ownId(account, uuid)) return;
            var key = Account.owner(account);
            var look = decode.get();
            // Different proxy looks can have identical or empty piece IDs.
            var fingerprint = look.fingerprint();
            Minecraft.getInstance().execute(() -> {
                if (Account.current() != account || !key.equals(Account.owner(account))) return;
                if (!key.equals(recentOwner)) {
                    recent.clear();
                    recentOwner = key;
                }
                recent.putFirst(fingerprint, look);
                capture(key, look);
                while (recent.size() > Wardrobe.SLOTS) recent.pollLastEntry();
            });
        } catch (RuntimeException ignored) {
            // A partial appearance must not interrupt Peaks' normal fallback or packet processing.
        }
    }

    static List<Look> imports(String owner) {
        return owner.equals(recentOwner) ? List.copyOf(recent.values()) : List.of();
    }
}
