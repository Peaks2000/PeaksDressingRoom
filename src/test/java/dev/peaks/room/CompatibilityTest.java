// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import static org.junit.Assert.*;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import org.junit.Test;

public class CompatibilityTest {
    @Test
    public void fabricAcceptsBothPeaksDistributions() throws Exception {
        // Read our processed metadata even if a dependency also provides fabric.mod.json.
        var loader = CompatibilityTest.class.getClassLoader();
        var manifests = loader.getResources("fabric.mod.json");
        while (manifests.hasMoreElements()) {
            try (var reader = new InputStreamReader(manifests.nextElement().openStream(), StandardCharsets.UTF_8)) {
                var metadata = JsonParser.parseReader(reader).getAsJsonObject();
                if (!metadata.get("id").getAsString().equals("peaks_dressing_room")) continue;
                var depends = metadata.getAsJsonObject("depends");
                assertTrue("Peaks fork marker is required", depends.has("viafabricpluspeaks"));
                var range = VersionPredicate.parse(depends.get("viafabricplus").getAsString());
                for (String version : new String[]{"6.10.4", "6.10.4-modrinth.1", "6.10.5-beta.1",
                        "6.10.5-beta.1-modrinth.1", "6.10.5-beta.2", "6.10.5-beta.2-modrinth.1"})
                    assertTrue(version, range.test(Version.parse(version)));
                for (String version : new String[]{"6.10.3", "6.10.3-modrinth.1", "6.10.4-beta.1", "6.11.0"})
                    assertFalse(version, range.test(Version.parse(version)));
                return;
            }
        }
        fail("Missing Dressing Room metadata");
    }
}
