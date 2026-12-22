package dk.kb.cop3.backend.crud.api.admin;

import org.junit.jupiter.api.Test;

import javax.ws.rs.core.Response;
import java.util.List;

import static dk.kb.cop3.backend.crud.api.admin.FakeObjectIdStore.EDITION;
import static org.junit.jupiter.api.Assertions.*;

/** The object id list of {@link AdminEditionService}, against a fake store. */
public class AdminObjectIdsTest {

    private final FakeObjectIdStore db = new FakeObjectIdStore();

    private Response list(String category) {
        return AdminEditionService.listObjectIds(EDITION, category, db);
    }

    private static void assertAnswer(int status, String body, Response response) {
        assertEquals(status, response.getStatus());
        assertEquals(body, response.getEntity());
        assertEquals("text/plain;charset=UTF-8", response.getMediaType().toString());
    }

    @Test
    public void the_ids_are_listed_one_per_line() {
        db.ids = List.of(EDITION + "/object1", EDITION + "/object2");

        assertAnswer(200, EDITION + "/object1\n" + EDITION + "/object2\n", list(null));

        assertEquals(List.of("editionExists", "objectIds", "commit"), db.calls);
    }

    @Test
    public void an_edition_without_objects_gives_an_empty_body() {
        assertAnswer(200, "", list(null));
    }

    @Test
    public void a_category_lists_only_the_objects_linked_to_it() {
        db.ids = List.of(EDITION + "/object1", EDITION + "/object2");
        db.categoryId = EDITION + "/subject203/da/";
        db.categoryIds = List.of(EDITION + "/object2");

        assertAnswer(200, EDITION + "/object2\n", list("203"));

        assertEquals(List.of("editionExists", "objectIdsInCategory", "commit"), db.calls);
    }

    @Test
    public void a_category_without_objects_gives_an_empty_body() {
        db.ids = List.of(EDITION + "/object1");
        db.categoryId = EDITION + "/subject999/da/";

        assertAnswer(200, "", list("999"));
    }

    @Test
    public void an_unknown_edition_is_not_found() {
        db.exists = false;

        assertAnswer(404, "edition not found", list(null));

        assertEquals(List.of("editionExists", "commit"), db.calls);
    }

    @Test
    public void a_category_that_is_not_a_whole_number_is_a_bad_request() {
        for (String category : List.of("abc", "", "1.5", "99999999999")) {
            assertAnswer(400, "category must be a whole number", list(category));
        }

        assertFalse(db.calls.contains("editionExists"), db.calls.toString());
    }

    @Test
    public void a_failed_read_is_rolled_back_and_answers_500() {
        db.readFailure = new RuntimeException("connection to db.example lost");

        assertAnswer(500, "object ids unavailable", list(null));

        assertEquals(List.of("editionExists", "rollback"), db.calls);
    }

    @Test
    public void a_failed_commit_and_rollback_still_answer_500() {
        db.commitFailure = new RuntimeException("commit");
        db.rollbackFailure = new RuntimeException("connection lost");

        assertAnswer(500, "object ids unavailable", list(null));

        assertEquals(List.of("editionExists", "objectIds", "commit", "rollback"), db.calls);
    }
}
