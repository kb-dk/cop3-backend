package dk.kb.cop3.backend.crud.api.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dk.kb.cop3.backend.crud.database.hibernate.Edition;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class AdminEditionServiceTest {

    private static final Set<String> KEYS =
            Set.of("id", "name", "cumulusCatalog", "cumulusTopCategory", "normalisationRule");

    private static Edition edition(String id, String name, String catalog, String topCategory, String rule) {
        Edition edition = new Edition();
        edition.setId(id);
        edition.setName(name);
        edition.setCumulusCatalog(catalog);
        edition.setCumulusTopCatagory(topCategory);
        edition.setNormalisationrule(rule);
        return edition;
    }

    private static JsonArray parse(String json) {
        return JsonParser.parseString(json).getAsJsonArray();
    }

    @Test
    public void toJson_entry_has_exactly_the_five_keys_with_the_stored_values() {
        String json = AdminEditionService.toJson(Collections.singletonList(
                edition("/images/test/2020/jan/demo", "Demo", "TestCatalog", "42", "demoRule")));

        JsonObject entry = parse(json).get(0).getAsJsonObject();
        assertEquals(KEYS, entry.keySet());
        assertEquals("/images/test/2020/jan/demo", entry.get("id").getAsString());
        assertEquals("Demo", entry.get("name").getAsString());
        assertEquals("TestCatalog", entry.get("cumulusCatalog").getAsString());
        assertEquals("42", entry.get("cumulusTopCategory").getAsString());
        assertEquals("demoRule", entry.get("normalisationRule").getAsString());
    }

    @Test
    public void toJson_empty_column_is_null_and_the_key_is_kept() {
        JsonObject entry = parse(AdminEditionService.toJson(Collections.singletonList(
                edition("/images/test/2020/jan/demo", "Demo", null, null, null)))).get(0).getAsJsonObject();

        assertEquals(KEYS, entry.keySet());
        assertTrue(entry.get("cumulusCatalog").isJsonNull());
        assertTrue(entry.get("cumulusTopCategory").isJsonNull());
        assertTrue(entry.get("normalisationRule").isJsonNull());
    }

    @Test
    public void toJson_keeps_the_order_of_the_list() {
        JsonArray array = parse(AdminEditionService.toJson(Arrays.asList(
                edition("/books/b", "B", null, null, null),
                edition("/images/a", "A", null, null, null))));

        assertEquals("/books/b", array.get(0).getAsJsonObject().get("id").getAsString());
        assertEquals("/images/a", array.get(1).getAsJsonObject().get("id").getAsString());
    }

    @Test
    public void toJson_keeps_non_ascii_characters() {
        String json = AdminEditionService.toJson(Collections.singletonList(
                edition("/images/test/2020/jan/demo", "Æblehaven på Ærø", null, null, null)));

        assertTrue(json.contains("Æblehaven på Ærø"), json);
        assertEquals("Æblehaven på Ærø", parse(json).get(0).getAsJsonObject().get("name").getAsString());
    }

    @Test
    public void toJson_empty_list_gives_an_empty_array() {
        assertEquals("[]", AdminEditionService.toJson(Collections.emptyList()));
    }

    @Test
    public void toEdition_copies_the_five_columns_in_order() {
        Edition edition = AdminEditionService.toEdition(
                new Object[]{"/images/a", "A", "TestCatalog", "42", "demoRule"});

        assertEquals("/images/a", edition.getId());
        assertEquals("A", edition.getName());
        assertEquals("TestCatalog", edition.getCumulusCatalog());
        assertEquals("42", edition.getCumulusTopCatagory());
        assertEquals("demoRule", edition.getNormalisationrule());
    }

    @Test
    public void toEdition_keeps_null_columns_as_null() {
        Edition edition = AdminEditionService.toEdition(new Object[]{"/images/a", null, null, null, null});

        assertEquals("/images/a", edition.getId());
        assertNull(edition.getName());
        assertNull(edition.getCumulusCatalog());
        assertNull(edition.getCumulusTopCatagory());
        assertNull(edition.getNormalisationrule());
    }
}
