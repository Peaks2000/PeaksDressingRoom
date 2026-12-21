// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.settings.impl.BedrockSettings;
import dev.peaks.room.SignInScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BedrockSettings.class, remap = false)
abstract class BedrockLoginMixin {
    @ModifyArg(method = "lambda$openBedrockAccountLogin$0", at = @At(value = "INVOKE",
            target = "Lcom/viaversion/viafabricplus/screen/VFPScreen;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
    private Screen room$trackPrompt(Screen prompt, @Local(argsOnly = true) Screen previous) {
        if (previous instanceof SignInScreen signIn) signIn.signInPrompt(prompt);
        return prompt;
    }

    // The stock flow only opens its error screen when login starts in ViaFabricPlus settings.
    @Inject(method = "openBedrockAccountLogin", at = @At(value = "INVOKE",
            target = "Ljava/lang/Thread;interrupt()V", shift = At.Shift.AFTER))
    private void room$showFailure(CallbackInfo ci, @Local Screen previous) {
        if (previous instanceof SignInScreen signIn) signIn.signInFailed();
    }
}
