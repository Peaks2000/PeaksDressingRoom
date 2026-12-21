// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import static org.junit.Assert.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class BedrockLibraryTest {
    private static final String SKIN_ID = "47c5cbde-c3de-423b-990f-b2c13a635783";
    private static final String WORLD_ID = "ac94fdc7-3fde-4db3-8e3c-a13594a2cc37";
    private static final String PRODUCT_ID = "ad1040a9-6cf0-44b5-82ff-9fc234f6694b";

    private static JsonObject object(String source) {
        return JsonParser.parseString(source).getAsJsonObject();
    }

    @Test
    public void inventoryUsesOnlyOwnedIdsAndDistinguishesEmptyFromInvalid() throws Exception {
        assertEquals(List.of(SKIN_ID), BedrockLibrary.entitlementIds(object("""
                {"result":{"inventory":{"entitlements":[{"id":"%s"},{"id":"%s"},{"id":"bad id"},null]}}}
                """.formatted(SKIN_ID, SKIN_ID))));
        assertTrue(BedrockLibrary.entitlementIds(object("{\"result\":{\"inventory\":{\"entitlements\":[]}}}")).isEmpty());
        assertThrows(Account.Missing.class, () -> BedrockLibrary.entitlementIds(object("{\"result\":{}}")));
    }

    @Test
    public void showsCosmeticTitlesFromTheParentProductAndKeepsExactAliases() {
        var skin = object("""
                {"Id":"%s","ContentType":"skinpack","Title":{"neutral":"MC Pack Item 2"},
                 "AlternateIds":[{"Type":"FriendlyId","Value":"sample_skin"}],"Tags":["%s"]}
                """.formatted(SKIN_ID, PRODUCT_ID));
        var world = object("""
                {"Id":"%s","ContentType":"WorldTemplate","Title":{"en-US":"Example world"}}
                """.formatted(WORLD_ID));
        var title = object("""
                {"Id":"%s","Title":{"de-DE":"Beispiel","en-US":"Example outfits"},"ItemReferences":[{"Id":"%s"}]}
                """.formatted(PRODUCT_ID, SKIN_ID));
        var result = BedrockLibrary.resolve(List.of(skin, world), List.of(title), "en_us");
        assertEquals(1, result.size());
        assertEquals("Example outfits", result.getFirst().title());
        assertEquals("Skin pack", result.getFirst().kind());
        assertEquals(Set.of(SKIN_ID, PRODUCT_ID, "sample_skin"), result.getFirst().ids());
    }

    @Test
    public void unrelatedProductDoesNotRenameAnOwnedCosmetic() {
        var skin = object("""
                {"Id":"%s","ContentType":"PersonaPiece","Title":{"neutral":"Jacket"},"Tags":["%s"]}
                """.formatted(SKIN_ID, PRODUCT_ID));
        var product = object("""
                {"Id":"%s","Title":{"neutral":"Unrelated bundle"},"ItemReferences":[{"Id":"%s"}]}
                """.formatted(PRODUCT_ID, WORLD_ID));
        var item = BedrockLibrary.resolve(List.of(skin), List.of(product), "en_us").getFirst();
        assertEquals("Jacket", item.title());
        assertEquals("Character item", item.kind());
        assertFalse(item.ids().contains(PRODUCT_ID));
    }

    @Test
    public void editorIdentifiesVisibleBodyRegionsWithoutGuessingCustomBones() {
        assertEquals("Right arm", Preview.region("/body/right_arm/cube_0", "Skin texture"));
        assertEquals("Head", Preview.region("/head/hat", "Skin texture"));
        assertEquals("Cape", Preview.region("", "Cape texture"));
        assertEquals("Custom geometry", Preview.region("/fan/cube_0", "Animated body"));
    }

    @Test
    public void storeEntriesGiveOwnedPartsTheirNameCategoryAndPreview() {
        var owned = object("""
                {"Id":"%s","ContentType":"PersonaDurable"}
                """.formatted(SKIN_ID));
        var store = object("""
                {"Id":"%s","ContentType":"PersonaDurable","Title":{"neutral":"Founder's Cape"},
                 "DisplayProperties":{"pieceType":"persona_capes","packIdentity":[{"uuid":"%s"}]},
                 "Images":[{"Type":"Thumbnail","Url":"https://xforgeassets002.xboxlive.com/a.png"}],
                 "ItemReferences":[{"Id":"%s"}]}
                """.formatted(PRODUCT_ID, WORLD_ID, SKIN_ID));
        assertTrue(BedrockLibrary.needsStoreSearch(List.of(owned), List.of()));
        assertFalse(BedrockLibrary.needsStoreSearch(List.of(owned), List.of(store)));
        var item = BedrockLibrary.resolve(List.of(owned), List.of(store), "en_us").getFirst();
        assertEquals("Founder's Cape", item.title());
        assertEquals(BedrockLibrary.Category.CAPES, item.category());
        assertEquals("https://xforgeassets002.xboxlive.com/a.png", item.preview());
        assertTrue(item.ids().contains(WORLD_ID));
    }
}
