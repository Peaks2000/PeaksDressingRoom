// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room.mixin;

import dev.peaks.room.Room;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void room$addDressingRoom(CallbackInfo ci) {
        this.addRenderableWidget(Button.builder(Room.TITLE, button -> Room.open(this))
                .bounds(5, 5, 104, Button.DEFAULT_HEIGHT).build());
    }
}
