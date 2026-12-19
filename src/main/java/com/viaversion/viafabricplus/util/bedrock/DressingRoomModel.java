// SPDX-License-Identifier: GPL-3.0-or-later
package com.viaversion.viafabricplus.util.bedrock;

import java.awt.image.BufferedImage;
import java.util.List;

/** Package access to the same model selection and animation slots used by the Peaks renderer. */
public record DressingRoomModel(boolean classic, BedrockPersonaGeometry.Geometry base, List<Strip> strips) {
    public record Strip(BedrockPersonaGeometry.Geometry geometry, BufferedImage image, int frames,
                        boolean body, boolean blinking) {
        public int frame(int ticks) {
            return BedrockSkinAnimation.frame(ticks, 0, frames, blinking);
        }
    }

    public static DressingRoomModel select(BedrockSkinAppearance appearance) {
        boolean custom = BedrockPersonaGeometry.usesCustomGeometry(appearance);
        var base = BedrockPersonaGeometry.forRendering(appearance, custom, false);
        var strips = BedrockSkinAnimation.layers(appearance).stream()
                .map(layer -> new Strip(layer.geometry(), layer.strip(), layer.frames(), layer.body(), layer.blinking()))
                .toList();
        return new DressingRoomModel(!custom && base == null, base, strips);
    }

    public boolean mesh() {
        return base != null && base.bones().values().stream().anyMatch(b -> !b.polygons().isEmpty());
    }
}
