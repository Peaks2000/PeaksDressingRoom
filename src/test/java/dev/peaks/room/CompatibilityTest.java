// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import static org.junit.Assert.*;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
                var ranges = new ArrayList<VersionPredicate>();
                for (var range : depends.getAsJsonArray("viafabricplus")) {
                    ranges.add(VersionPredicate.parse(range.getAsString()));
                }
                for (String version : List.of("6.10.4", "6.10.4-modrinth.1", "6.10.5-beta.2",
                        "6.10.5-beta.2-modrinth.1", "6.11.3", "6.11.3-modrinth.1", "6.12.1", "6.12.1-modrinth.1")) {
                    var parsed = Version.parse(version);
                    assertTrue(version, ranges.stream().anyMatch(range -> range.test(parsed)));
                }
                for (String version : List.of("6.10.3", "6.10.4-beta.1", "6.11.0", "6.11.2", "6.12.0", "6.12.1-beta.1", "6.13.0")) {
                    var parsed = Version.parse(version);
                    assertFalse(version, ranges.stream().anyMatch(range -> range.test(parsed)));
                }
                return;
            }
        }
        fail("Missing Dressing Room metadata");
    }
}
