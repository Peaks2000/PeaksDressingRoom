// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import static org.junit.Assert.*;

import com.viaversion.viafabricplus.util.bedrock.BedrockSkinAppearance;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class PeaksSkinTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private static final String MESH = """
            {"format_version":"1.12.0","minecraft:geometry":[{
             "description":{"identifier":"geometry.humanoid.customSlim","texture_width":64,"texture_height":64},
             "bones":[{"name":"body","pivot":[0,24,0],"poly_mesh":{
              "normalized_uvs":true,"positions":[[-6,5,0],[6,5,0],[0,22,0]],"normals":[[0,0,-1]],
              "uvs":[[0,0],[1,0],[0.5,1]],"polys":[[[0,0,0],[1,0,1],[2,0,2]]]}}]}]}
            """;

    private static BedrockSkinAppearance appearance(String patch, int width) {
        return new BedrockSkinAppearance(new BufferedImage(width, 64, BufferedImage.TYPE_INT_ARGB),
                null, patch, MESH, "wide", false, false, List.of());
    }

    @Test
    public void standardIdMeshKeepsGeometryAndResizedAtlasAfterEditing() throws Exception {
        var look = Look.fromProxy(appearance(Look.patch(true), 128));
        assertTrue(look.model().mesh());
        assertFalse(look.model().classic());
        var w = new Wardrobe(tmp.newFolder().toPath());
        look.skin().skinData().setRGB(111, 22, 0xffccaabb);
        w.store(0, look);
        var read = w.read(0);
        assertEquals(0xffccaabb, read.appearance().skinData().getRGB(111, 22));
        var claims = read.claims();
        assertEquals(128, claims.get("SkinImageWidth"));
        assertEquals(64, claims.get("SkinImageHeight"));
        assertEquals(Look.encode(MESH), claims.get("SkinGeometryData"));
        assertEquals(Look.encode(Look.patch(true)), claims.get("SkinResourcePatch"));
        assertEquals(false, claims.get("PersonaSkin"));
        assertEquals(false, claims.get("PremiumSkin"));
        assertEquals(false, claims.get("TrustedSkin"));
    }

    @Test
    public void unselectedMeshCannotOverrideClassicOrActivateOnArmChange() {
        var look = Look.fromProxy(appearance(Look.patch(false), 64));
        assertTrue(look.model().classic());
        var slim = new Look("Narrow", look.skin(), true, false);
        assertEquals(Look.patch(true), slim.appearance().skinResourcePatch());
        assertTrue(slim.appearance().geometryData().isEmpty());
        assertFalse(slim.claims().containsKey("SkinGeometryData"));
    }

    @Test
    public void missingCustomModelDoesNotCreateAnUnusableSlot() {
        assertThrows(IllegalArgumentException.class, () -> Look.fromProxy(
                appearance("{\"geometry\":{\"default\":\"geometry.missing\"}}", 64)));
    }

    @Test
    public void proxyAppearanceHasNoInventedPiecesOrAccountIds() {
        var original = RoomTest.creator();
        var imported = Look.fromProxy(original.appearance());
        assertEquals("", imported.skin().skinId());
        assertTrue(imported.skin().personaPieces().isEmpty());
        assertTrue(imported.skin().tintColors().isEmpty());
        assertEquals(original.skin().geometryData(), imported.skin().geometryData());
        assertEquals(64, imported.claims().get("CapeImageWidth"));
        var copy = imported.copy();
        assertEquals(imported.fingerprint(), copy.fingerprint());
        copy.skin().animations().getFirst().image().setRGB(4, 36, 0xffabcdef);
        assertNotEquals(imported.fingerprint(), copy.fingerprint());
        assertNotEquals(imported.claims().get("SkinId"), copy.claims().get("SkinId"));
        assertFalse(Account.ownId(null, java.util.UUID.randomUUID()));
    }

    @Test
    public void animationUsesPeaksBlinkTimingAndKeepsOriginalStrip() {
        var look = RoomTest.creator();
        var layer = look.model().strips().getFirst();
        assertTrue(layer.blinking());
        assertFalse(layer.body());
        assertEquals(2, layer.frames());
        assertSame(look.skin().animations().getFirst().image(), layer.image());
        assertEquals(0, layer.frame(0));
        assertEquals(1, layer.frame(1));
        assertEquals(0, layer.frame(3));
        assertEquals(1, layer.frame(80));
    }
}
