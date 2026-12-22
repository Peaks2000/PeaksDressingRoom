// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import static org.junit.Assert.*;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import net.raphimc.viabedrock.protocol.model.SkinData;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class RoomTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    Look base() throws Exception {
        var image = new BufferedImage(64, 64, 2);
        image.setRGB(1, 3, 0xffabcdef);
        image.setRGB(2, 4, 0xffabcdef);
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return Look.png("Ocean", new ByteArrayInputStream(out.toByteArray()), true);
    }
    static Look creator() {
        var atlas = new BufferedImage(128, 128, 2);
        atlas.setRGB(10, 2, 0xff12ab34);
        var cape = new BufferedImage(64, 32, 2);
        var geo = """
        {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.outfit","texture_width":128,"texture_height":128},
        "bones":[{"name":"head","pivot":[0,24,0],"cubes":[{"origin":[-4,24,-4],"size":[8,8,8],"uv":[0,0]}]}]}]}
        """;
        return Look.fromBedrock(new SkinData("test",
                "{\"geometry\":{\"default\":\"geometry.outfit\",\"animated_face\":\"geometry.outfit\"}}", atlas,
                List.of(new SkinData.AnimationData(new BufferedImage(32, 64, 2), 1, 2, 1)), cape, geo, "1.12.0",
                "", false, true, false, true, "test", "test", "Wide", "#0",
                List.of(new SkinData.PersonaPieceData("abc", "Hair", "pack", true, "")),
                List.of(new SkinData.PersonaPieceTintData(
                        "persona_hair", List.of("#ff12ab34", "#0", "#0", "#0"))),
                true));
    }

    @Test
    public void everySlotPersistsAndRestoresJava() throws Exception {
        var dir = tmp.newFolder().toPath();
        var wardrobe = new Wardrobe(dir);
        assertEquals(-1, wardrobe.active());
        for (int i = 0; i < Wardrobe.SLOTS; i++) {
            wardrobe.store(i, base());
            wardrobe.select(i);
            var reopened = new Wardrobe(dir);
            assertEquals(i, reopened.active());
            assertEquals(0xffabcdef, reopened.read(i).skin().skinData().getRGB(1, 3));
        }
        wardrobe.select(-1);
        assertEquals(-1, new Wardrobe(dir).active());
        assertThrows(IllegalArgumentException.class, () -> wardrobe.store(Wardrobe.SLOTS, base()));
    }
    @Test
    public void importCreatorPreservesGeometryAnimationsCapeAndTint() throws Exception {
        var original = creator();
        var w = new Wardrobe(tmp.newFolder().toPath());
        w.store(3, original);
        var restored = w.read(3);
        assertEquals(original.skin().geometryData(), restored.skin().geometryData());
        assertEquals(original.skin().tintColors(), restored.skin().tintColors());
        assertEquals(original.skin().personaPieces(), restored.skin().personaPieces());
        assertEquals(0xff12ab34, restored.appearance().skinData().getRGB(10, 2));
        assertTrue(restored.appearance().persona());
        assertEquals(2, restored.appearance().animations().getFirst().frames(), 0);
        var claims = restored.claims();
        assertEquals(false, claims.get("TrustedSkin"));
        assertEquals(false, claims.get("PremiumSkin"));
        assertEquals(true, claims.get("PersonaSkin"));
        assertEquals(128, claims.get("SkinImageWidth"));
        assertEquals(64, claims.get("CapeImageWidth"));
        assertEquals(0, new Look("No cape", restored.skin(), false, false).claims().get("CapeImageWidth"));
    }
    @Test
    public void editsAreLocalAndUndoable() throws Exception {
        var saved = base();
        var look = saved.copy();
        var p = new Preview.Pixel(look.skin().skinData(), 1, 3);
        var paint = new Paint();
        paint.begin();
        paint.swap(p, 0xffaa3355);
        assertEquals(0xffaa3355, look.skin().skinData().getRGB(2, 4));
        assertEquals(0xffabcdef, saved.skin().skinData().getRGB(1, 3));
        paint.begin();
        paint.mark(p, 0xff222222);
        paint.undo();
        assertEquals(0xffaa3355, p.color());
        paint.undo();
        assertEquals(0xffabcdef, p.color());
    }
    @Test
    public void outgoingRgbaKeepsLoginIdentityAndNonce() throws Exception {
        var map = new HashMap<String, Object>(
                Map.of("Nonce", "original", "GameVersion", "original", "PlayFabId", "original"));
        map.putAll(base().claims());
        for (String k : List.of("Nonce", "GameVersion", "PlayFabId")) assertEquals("original", map.get(k));
        assertEquals(false, map.get("TrustedSkin"));
        assertEquals("slim", map.get("ArmSize"));
        var bytes = Base64.getDecoder().decode((String) map.get("SkinData"));
        int off = (3 * 64 + 1) * 4;
        assertArrayEquals(
                new byte[] {(byte) 0xab, (byte) 0xcd, (byte) 0xef, -1}, Arrays.copyOfRange(bytes, off, off + 4));
    }
    @Test
    public void corruptSlotDoesNotDamageOtherSaves() throws Exception {
        var dir = tmp.newFolder().toPath();
        var w = new Wardrobe(dir);
        w.store(0, base());
        w.select(0);
        Files.writeString(dir.resolve("look-2.json"), "{");
        assertThrows(IOException.class, () -> w.select(1));
        assertEquals(0, w.active());
        assertEquals("Ocean", w.read(0).name());
    }
    @Test
    public void cloudRequiresCorrectAccountAndMatchingPieces() throws Exception {
        String profile = """
          {"result":{"testing":{"slotname":"a","personaCollection":{"universalApp":[{"arm":"wide"},{"id":"abc/d"}]},"version":1}}}
          """;
        var pieces = Account.parse(profile, "TESTING");
        assertTrue(Account.matches(pieces, creator()));
        var mixed = Account.parse("""
                {"result":{"testing":{"personaCollection":{"universalApp":[{"id":"abc/base"},{"id":"dance/e"}]}}}}
                """, "testing");
        assertTrue(Account.matches(mixed, creator()));
        assertFalse(Account.matches(pieces, base()));
        assertThrows(Account.Missing.class, () -> Account.parse(profile, "else"));
        assertThrows(Account.Missing.class,
                ()
                        -> Account.parse(
                                "{\"result\":{\"testing\":{\"personaCollection\":{\"universalApp\":[]}}}}",
                                "testing"));
    }
}
