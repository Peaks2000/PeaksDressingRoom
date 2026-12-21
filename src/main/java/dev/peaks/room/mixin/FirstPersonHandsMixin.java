// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.util.bedrock.BedrockSkinBridge;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandsMixin {
    // The skin bridge owns the baked models. Disconnected and replaced skins can release their hands.
    @Unique
    private final Map<Model<AvatarRenderState>, Map<HumanoidArm, Optional<ModelPart>>> peaksRoom$hands = new WeakHashMap<>();

    @Inject(method = "submitPlayerHand", at = @At("HEAD"), cancellable = true)
    private void peaksRoom$submitCreatorHand(PoseStack poses, SubmitNodeCollector collector, int light,
                                              HumanoidArm arm, PlayerRenderState state, CallbackInfo ci) {
        var avatar = state.avatarRenderState;
        if (avatar == null) return;
        var creator = BedrockSkinBridge.creatorRender(avatar.skin);
        if (creator == null) return;

        boolean right = arm == HumanoidArm.RIGHT;
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(avatar);
        var playerModel = renderer.getModel();
        var vanilla = (right ? playerModel.rightArm : playerModel.leftArm).getInitialPose();

        boolean submitted = false;
        if (creator.staticLayer() && creator.model() != null) {
            var model = creator.model();
            var part = peaksRoom$hand(model, arm, vanilla);
            if (part != null) {
                collector.submitModelPart(part, poses, model.renderType(avatar.skin.body().texturePath()),
                        light, OverlayTexture.NO_OVERLAY, null);
                submitted = true;
            }
        }
        for (var layer : creator.layers()) {
            var part = peaksRoom$hand(layer.model(), arm, vanilla);
            if (part != null) {
                collector.order(1).submitModelPart(part, poses, layer.model().renderType(layer.texture()),
                        light, OverlayTexture.NO_OVERLAY, layer.uv(avatar));
                submitted = true;
            }
        }

        if (creator.model() == null && creator.staticLayer()) {
            // A classic skin with animated overlays still needs its normal Java base arm.
            return;
        }
        if (!submitted) {
            // Some 4D meshes have no independently posed arm. Their atlas cannot texture a Java arm.
            var texture = DefaultPlayerSkin.getDefaultTexture();
            if (right) renderer.submitRightHand(poses, collector, light, texture, avatar.showRightSleeve);
            else renderer.submitLeftHand(poses, collector, light, texture, avatar.showLeftSleeve);
        }
        ci.cancel();
    }

    @Unique
    private ModelPart peaksRoom$hand(Model<AvatarRenderState> model, HumanoidArm arm, PartPose vanilla) {
        // Cache a detached subtree. Sharing live parts would let body animation move them.
        var hands = peaksRoom$hands.computeIfAbsent(model, key -> new EnumMap<>(HumanoidArm.class));
        return hands.computeIfAbsent(arm, key -> peaksRoom$bakeHand(model.root(), key, vanilla)).orElse(null);
    }

    @Unique
    private static Optional<ModelPart> peaksRoom$bakeHand(ModelPart root, HumanoidArm arm, PartPose vanilla) {
        boolean right = arm == HumanoidArm.RIGHT;
        String side = right ? "right" : "left";
        var source = peaksRoom$findBone(root, side + "arm");
        boolean wrist = source == null;
        if (wrist) source = peaksRoom$findBone(root, side + "hand");
        if (source == null) return Optional.empty();

        var hand = peaksRoom$copy(source);
        var pose = source.getInitialPose();
        // A wrist-only model needs to start near the end of the forearm.
        hand.loadPose(new PartPose(vanilla.x(), vanilla.y() + (wrist ? 9 : 0), vanilla.z(),
                pose.xRot(), pose.yRot(), pose.zRot() + (right ? 0.1f : -0.1f),
                pose.xScale(), pose.yScale(), pose.zScale()));
        return Optional.of(hand);
    }

    @Unique
    private static ModelPart peaksRoom$findBone(ModelPart root, String name) {
        var children = ((ModelPartAccessor) (Object) root).peaksRoom$children();
        for (var entry : children.entrySet()) {
            if (entry.getKey().replace("_", "").toLowerCase(Locale.ROOT).equals(name)
                    && entry.getValue().getAllParts().stream().anyMatch(part -> !part.isEmpty())) {
                return entry.getValue();
            }
        }
        for (var child : children.values()) {
            var found = peaksRoom$findBone(child, name);
            if (found != null) return found;
        }
        return null;
    }

    @Unique
    private static ModelPart peaksRoom$copy(ModelPart source) {
        var access = (ModelPartAccessor) (Object) source;
        var children = new LinkedHashMap<String, ModelPart>();
        access.peaksRoom$children().forEach((name, part) -> children.put(name, peaksRoom$copy(part)));
        var copy = new ModelPart(access.peaksRoom$cubes(), children);
        copy.setInitialPose(source.getInitialPose());
        copy.resetPose();
        return copy;
    }
}
