// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import com.viaversion.viafabricplus.ViaFabricPlusImpl;
import com.viaversion.viafabricplus.settings.impl.BedrockSettings;
import com.viaversion.viafabricplus.settings.type.ButtonSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class SignInScreen extends Screen {
    private static final String SIGN_IN_KEY = "bedrock_settings.viafabricplus.click_to_set_bedrock_account";
    private final Screen parent;
    private volatile Screen prompt;
    private String status = "";

    SignInScreen(Screen parent) {
        super(Room.TITLE);
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (prompt != null) {
            prompt = null;
            status = "";
        }
        int mid = height / 2;
        addRenderableWidget(Button.builder(Component.literal("Link Bedrock Account"), button -> signIn())
                .bounds(width / 2 - 95, mid + 10, 190, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Bedrock Settings"), button -> openSettings())
                .bounds(width / 2 - 95, mid + 34, 118, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), button -> onClose())
                .bounds(width / 2 + 27, mid + 34, 68, 20).build());
    }

    private void signIn() {
        for (var setting : BedrockSettings.INSTANCE.settings()) {
            if (setting instanceof ButtonSetting button && button.name().getContents() instanceof TranslatableContents name
                    && name.getKey().equals(SIGN_IN_KEY)) {
                status = "Follow the Microsoft sign-in prompt.";
                button.getValue().run();
                return;
            }
        }
        openSettings();
    }

    private void openSettings() {
        ViaFabricPlusImpl.impl().screens().openSettingsScreen(this);
    }

    public void signInPrompt(Screen screen) {
        prompt = screen;
    }

    public void signInFailed() {
        minecraft.execute(() -> {
            var current = minecraft.gui.screen();
            if (current != this && (prompt == null || current != prompt)) return;
            status = "Sign-in failed. Retry or open Bedrock Settings.";
            prompt = null;
            minecraft.gui.setScreen(this);
        });
    }

    @Override
    public void tick() {
        if (Account.linked() != null) Room.open(parent);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int mid = height / 2;
        graphics.centeredText(font, "Dressing Room", width / 2, mid - 42, 0xffffffff);
        graphics.centeredText(font, "Sign in with the account you use in Bedrock Edition.", width / 2, mid - 19, 0xffe2e7ee);
        graphics.centeredText(font, status, width / 2, mid + 64, 0xffd4d9e2);
    }
}
