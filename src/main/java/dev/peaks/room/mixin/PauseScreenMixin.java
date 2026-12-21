// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.peaks.room.Room;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
abstract class PauseScreenMixin extends Screen {
    protected PauseScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "createPauseMenu", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/layouts/GridLayout;arrangeElements()V"))
    private void room$addDressingRoom(CallbackInfo ci, @Local GridLayout.RowHelper menu) {
        if (Room.isPlayingBedrock()) {
            menu.addChild(Button.builder(Room.TITLE, button -> Room.open(this)).width(204).build(), 2);
        }
    }
}
