// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import static org.junit.Assert.*;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.*;
import javax.imageio.ImageIO;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class SkinFilesTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private byte[] png() throws IOException {
        var image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(3, 4, 0xff335599);
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private void entry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    @Test
    public void directPackNeedsNoAccountAndLoadsOnlySelectedTexture() throws IOException {
        Path pack = folder.newFile("Two.MCPACK").toPath();
        String skins = """
                {"skins":[
                 {"localization_name":"Missing","texture":"missing.png","geometry":"geometry.humanoid.custom"},
                 {"localization_name":"Indigo","texture":"indigo.png","geometry":"geometry.humanoid.customSlim"}
                ]}
                """;
        try (var zip = new ZipOutputStream(Files.newOutputStream(pack))) {
            entry(zip, "pack/skins.json", skins.getBytes(StandardCharsets.UTF_8));
            entry(zip, "pack/indigo.png", png());
        }
        var choices = SkinFiles.choices(pack);
        assertEquals(2, choices.size());
        assertThrows(IOException.class, choices.getFirst().load()::read);
        var selected = choices.getLast().load().read();
        assertEquals("Indigo", selected.name());
        assertTrue(selected.slim());
        assertEquals(0xff335599, selected.skin().skinData().getRGB(3, 4));
        assertEquals(false, selected.claims().get("TrustedSkin"));
    }

    @Test
    public void zipSelectsCustomGeometryAndPreservesItAcrossSave() throws IOException {
        Path pack = folder.newFile("model.zip").toPath();
        String geometry = RoomTest.creator().skin().geometryData();
        String skins = """
                {"skins":[{"texture":"model.png","geometry":"geometry.outfit","localization_name":"Model"}]}
                """;
        try (var zip = new ZipOutputStream(Files.newOutputStream(pack))) {
            entry(zip, "skins.json", skins.getBytes(StandardCharsets.UTF_8));
            entry(zip, "model.png", png());
            entry(zip, "geometry.json", geometry.getBytes(StandardCharsets.UTF_8));
        }
        var imported = SkinFiles.choices(pack).getFirst().load().read();
        assertFalse(imported.model().classic());
        var wardrobe = new Wardrobe(folder.getRoot().toPath());
        wardrobe.store(0, imported);
        var restored = SkinFiles.choices(wardrobe.folder().resolve("look-1.json")).getFirst().load().read();
        assertEquals(Look.encode(geometry), restored.claims().get("SkinGeometryData"));
    }

    @Test
    public void pngAndBrokenArchivesAreHandledSeparately() throws IOException {
        Path image = Files.write(folder.newFile("Test.PNG").toPath(), png());
        assertEquals("Test", SkinFiles.choices(image).getFirst().load().read().name());
        Path invalid = folder.newFile("Broken.mcpack").toPath();
        assertThrows(IOException.class, () -> SkinFiles.choices(invalid));
        try (var zip = new ZipOutputStream(Files.newOutputStream(invalid))) {
            entry(zip, "harmless.png", png());
        }
        assertThrows(IOException.class, () -> SkinFiles.choices(invalid));
        assertFalse(Files.exists(invalid.resolveSibling("harmless.png")));
    }
}
