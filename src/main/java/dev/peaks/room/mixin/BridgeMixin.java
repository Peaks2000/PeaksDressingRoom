// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.viaversion.viafabricplus.util.bedrock.*;
import com.viaversion.viaversion.api.connection.UserConnection;
import dev.peaks.room.Room;
import java.util.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BedrockSkinBridge.class, remap = false)
abstract class BridgeMixin {
    @Inject(method = "beginConnection", at = @At("HEAD"))
    private static void room$begin(UserConnection c, CallbackInfo ci) {
        Room.begin(c);
    }
    @Inject(method = "endConnection", at = @At("HEAD"))
    private static void room$end(UserConnection c, CallbackInfo ci) {
        Room.end(c);
    }
    @Inject(method = "applyClientPlayerSkin", at = @At("HEAD"), cancellable = true)
    private static void room$apply(UserConnection c, Map<String, Object> claims, CallbackInfo ci) {
        if (Room.login(c, claims))
            ci.cancel();
    }
    @Inject(method = "installAppearance", at = @At("HEAD"), cancellable = true)
    private static void room$echo(UserConnection c, UUID id, BedrockSkinAppearance skin, CallbackInfo ci) {
        if (Room.ignoreEcho(c, id, skin))
            ci.cancel();
    }
    // Present only on 6.10.5+. Let Peaks assemble, validate and filter the one-way payload first.
    @Inject(method = "installProxySkin", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/viaversion/viafabricplus/util/bedrock/BedrockSkinBridge;installAppearance("
                    + "Lcom/viaversion/viaversion/api/connection/UserConnection;Ljava/util/UUID;"
                    + "Lcom/viaversion/viafabricplus/util/bedrock/BedrockSkinAppearance;)V"))
    private static void room$proxy(UserConnection c, UUID id, BedrockSkinAppearance skin, CallbackInfo ci) {
        Room.observeProxy(id, skin);
    }

    @ModifyExpressionValue(method = "installAppearance", at = @At(value = "INVOKE",
            target = "Lcom/viaversion/viafabricplus/util/bedrock/BedrockSkinBridge;"
                    + "shouldPreferPreparedClientSkin(Ljava/util/UUID;Ljava/util/UUID;)Z"))
    private static boolean room$prefer(boolean original, UserConnection c, UUID id, BedrockSkinAppearance skin) {
        return original && !Room.selected(c, id);
    }
    @Inject(method = "installClientSkin(Lcom/viaversion/viaversion/api/connection/UserConnection;Lcom/viaversion/"
                     + "viafabricplus/util/bedrock/BedrockSkinBridge$ClientSkin;Ljava/util/UUID;)V",
            at = @At("HEAD"), cancellable = true)
    private static void
    room$late(UserConnection c, @Coerce Object prepared, UUID id, CallbackInfo ci) {
        if (Room.selected(c, id))
            ci.cancel();
    }
}
