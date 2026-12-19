// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room.mixin;

import com.viaversion.viafabricplus.protocoltranslator.impl.provider.viabedrock.ViaFabricPlusSkinProvider;
import com.viaversion.viaversion.api.connection.UserConnection;
import dev.peaks.room.Room;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.model.SkinData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ViaFabricPlusSkinProvider.class, remap = false)
abstract class ProviderMixin {
    @Inject(method = "setSkin", at = @At("HEAD"))
    private void room$observe(UserConnection user, UUID id, SkinData data, CallbackInfo ci) {
        Room.observe(user, id, data);
    }
}
