package dk.kb.cop3.backend.crud.api;

import dk.kb.cop3.backend.crud.database.hibernate.AuditTrail;
import org.junit.jupiter.api.Test;

import javax.ws.rs.core.Response;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The delete flow of {@link AdminObjectService}, against a fake store and a fake Solr. */
public class AdminObjectServiceTest {

    private static final String ID = "/images/test/2000/jan/editions/object1";

    private final FakeObjectStore db = new FakeObjectStore();
    private final List<String> solrDeleted = new ArrayList<>();
    private RuntimeException solrFailure;

    private Response delete() {
        return AdminObjectService.delete(ID, db, id -> {
            db.calls.add("solr");
            if (solrFailure != null) {
                throw solrFailure;
            }
            solrDeleted.add(id);
        });
    }

    private static java.lang.Object[] row(BigDecimal objVersion) {
        return new java.lang.Object[]{ID, "/editions/test", "<mods/>", objVersion, null};
    }

    private static void assertError(int status, String body, Response response) {
        assertEquals(status, response.getStatus());
        assertEquals(body, response.getEntity());
        assertEquals("text/plain;charset=UTF-8", response.getMediaType().toString());
    }

    @Test
    public void an_object_is_audited_deleted_removed_from_solr_and_then_committed() {
        db.lastState = row(BigDecimal.ONE);

        Response response = delete();

        assertEquals(204, response.getStatus());
        assertNull(response.getEntity());
        assertEquals(List.of("lastState", "countComments", "countTags", "saveAudit", "deleteAndFlush", "solr",
                "commit"), db.calls);
        assertEquals(List.of(ID), solrDeleted);
    }

    @Test
    public void the_audit_row_holds_the_last_state_marked_deleted() {
        db.lastState = row(new BigDecimal("7"));
        long before = System.currentTimeMillis();

        delete();

        AuditTrail audit = db.audit;
        long deletedAt = Long.parseLong(audit.getLastModified());
        assertTrue(deletedAt >= before && deletedAt <= System.currentTimeMillis());
        assertEquals(ID + "-deleted-" + deletedAt, audit.getId());
        assertEquals(ID, audit.getOid());
        assertEquals("/editions/test", audit.getEid());
        assertEquals("<mods/>", audit.getMods());
        assertEquals('Y', audit.getDeleted());
        assertEquals("admin-delete", audit.getLastModifiedBy());
        assertEquals(new BigDecimal("7"), audit.getObjVersion());
        assertNull(audit.getPoint());
    }

    @Test
    public void a_missing_version_is_audited_as_zero() {
        assertEquals(BigDecimal.ZERO, AdminObjectService.toAuditRow(row(null), 1L).getObjVersion());
    }

    @Test
    public void an_unknown_id_is_still_removed_from_solr_and_not_audited() {
        Response response = delete();

        assertEquals(204, response.getStatus());
        assertEquals(List.of("lastState", "solr", "commit"), db.calls);
        assertEquals(List.of(ID), solrDeleted);
    }

    @Test
    public void an_object_with_comments_is_kept() {
        db.lastState = row(BigDecimal.ONE);
        db.comments = 1;

        assertError(409, "object has comments", delete());

        assertEquals(List.of("lastState", "countComments", "rollback"), db.calls);
    }

    @Test
    public void an_object_with_tags_is_kept() {
        db.lastState = row(BigDecimal.ONE);
        db.tags = 2;

        assertError(409, "object has tags", delete());

        assertEquals(List.of("lastState", "countComments", "countTags", "rollback"), db.calls);
    }

    @Test
    public void a_solr_failure_rolls_the_delete_back() {
        db.lastState = row(BigDecimal.ONE);
        solrFailure = new RuntimeException("no connection");

        assertError(502, "search index unavailable", delete());

        assertEquals(List.of("lastState", "countComments", "countTags", "saveAudit", "deleteAndFlush", "solr",
                "rollback"), db.calls);
    }

    @Test
    public void a_failed_read_leaves_solr_alone() {
        db.readFailure = new RuntimeException("connection lost");

        assertError(500, "delete failed", delete());

        assertEquals(List.of("lastState", "rollback"), db.calls);
    }

    @Test
    public void a_failed_delete_leaves_solr_alone() {
        db.lastState = row(BigDecimal.ONE);
        db.deleteFailure = new RuntimeException("constraint");

        assertError(500, "delete failed", delete());

        assertEquals(List.of("lastState", "countComments", "countTags", "saveAudit", "deleteAndFlush", "rollback"),
                db.calls);
    }

    @Test
    public void a_failed_commit_answers_500() {
        db.lastState = row(BigDecimal.ONE);
        db.commitFailure = new RuntimeException("commit");

        assertError(500, "delete failed", delete());

        assertEquals(List.of("lastState", "countComments", "countTags", "saveAudit", "deleteAndFlush", "solr",
                "commit", "rollback"), db.calls);
    }
}
