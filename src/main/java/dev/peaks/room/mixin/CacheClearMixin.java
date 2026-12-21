// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room.mixin;

import com.viaversion.viafabricplus.util.bedrock.BedrockPackCache;
import dev.peaks.room.Room;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// ViaFabricPlus's "Clear server resource pack cache" button also forgets the previews.
@Mixin(value = BedrockPackCache.class, remap = false)
abstract class CacheClearMixin {
    @Inject(method = "clear", at = @At("HEAD"))
    private static void room$previews(CallbackInfoReturnable<?> cir) {
        Room.clearPreviews();
    }
}
