// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import static org.junit.Assert.*;

import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class AutoCaptureTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    private static Look look(String name, int color) throws Exception {
        var image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(8, 8, color);
        var png = new ByteArrayOutputStream();
        ImageIO.write(image, "png", png);
        return Look.png(name, new ByteArrayInputStream(png.toByteArray()), false);
    }

    @Test
    public void savesOnceIntoEmptySlotsAndNeverReplaces() throws Exception {
        var wardrobe = new Wardrobe(temp.getRoot().toPath());
        wardrobe.store(0, look("Mine", 0xff000001));
        assertEquals(1, AutoCapture.store(wardrobe, look("Host", 0xff000002)));
        assertEquals(AutoCapture.ALREADY_SAVED, AutoCapture.store(wardrobe, look("Renamed", 0xff000002)));
        var renumbered = Look.JSON.toJsonTree(look("Host", 0xff000002)).getAsJsonObject();
        renumbered.getAsJsonObject("skin").addProperty("skinId", "sent-again");
        assertEquals(AutoCapture.ALREADY_SAVED, AutoCapture.store(wardrobe, Look.JSON.fromJson(renumbered, Look.class)));
        assertEquals("Mine", wardrobe.read(0).name());
        for (int slot = 2; slot < Wardrobe.SLOTS; slot++) wardrobe.store(slot, look("Full", 0xff000001));
        assertEquals(AutoCapture.FULL, AutoCapture.store(wardrobe, look("Extra", 0xff000003)));
        wardrobe.delete(29);
        assertEquals(29, AutoCapture.store(wardrobe, look("Extra", 0xff000003)));
    }

    @Test
    public void deletingTheWornCharacterStopsWearingIt() throws Exception {
        var wardrobe = new Wardrobe(temp.getRoot().toPath());
        wardrobe.store(12, look("Worn", 0xff000001));
        wardrobe.select(12);
        assertEquals(12, wardrobe.active());
        wardrobe.delete(12);
        assertEquals(-1, wardrobe.active());
        assertFalse(wardrobe.exists(12));
    }
}
