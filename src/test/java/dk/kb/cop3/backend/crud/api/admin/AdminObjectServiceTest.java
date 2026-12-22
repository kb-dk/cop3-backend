package dk.kb.cop3.backend.crud.api.admin;

import dk.kb.cop3.backend.crud.database.hibernate.AuditTrail;
import org.glassfish.jersey.uri.UriTemplate;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;

import javax.ws.rs.Path;
import javax.ws.rs.core.Response;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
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
        assertEquals(List.of("lastState:" + ID, "countComments:" + ID, "countTags:" + ID, "saveAudit",
                "deleteAndFlush:" + ID, "solr", "commit"), db.calls);
        assertEquals(List.of(ID), solrDeleted);
    }

    @Test
    public void the_audit_row_holds_the_last_state_marked_deleted() {
        Point point = new GeometryFactory().createPoint(new Coordinate(12.5, 55.7));
        db.lastState = row(new BigDecimal("7"));
        db.lastState[4] = point;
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
        assertSame(point, audit.getPoint());
    }

    @Test
    public void a_missing_version_is_audited_as_zero() {
        assertEquals(BigDecimal.ZERO, AdminObjectService.toAuditRow(row(null), 1L).getObjVersion());
    }

    @Test
    public void an_unknown_id_is_still_removed_from_solr_and_not_audited() {
        Response response = delete();

        assertEquals(204, response.getStatus());
        assertEquals(List.of("lastState:" + ID, "solr", "commit"), db.calls);
        assertEquals(List.of(ID), solrDeleted);
    }

    @Test
    public void an_object_with_comments_is_kept() {
        db.lastState = row(BigDecimal.ONE);
        db.comments = 1;

        assertError(409, "object has comments", delete());

        assertEquals(List.of("lastState:" + ID, "countComments:" + ID, "rollback"), db.calls);
    }

    @Test
    public void an_object_with_tags_is_kept() {
        db.lastState = row(BigDecimal.ONE);
        db.tags = 1;

        assertError(409, "object has tags", delete());

        assertEquals(List.of("lastState:" + ID, "countComments:" + ID, "countTags:" + ID, "rollback"), db.calls);
    }

    @Test
    public void a_solr_failure_rolls_the_delete_back() {
        db.lastState = row(BigDecimal.ONE);
        solrFailure = new RuntimeException("no connection");

        assertError(502, "search index unavailable", delete());

        assertEquals(List.of("lastState:" + ID, "countComments:" + ID, "countTags:" + ID, "saveAudit",
                "deleteAndFlush:" + ID, "solr", "rollback"), db.calls);
    }

    @Test
    public void a_failed_rollback_after_a_solr_failure_still_answers_502() {
        db.lastState = row(BigDecimal.ONE);
        solrFailure = new RuntimeException("no connection");
        db.rollbackFailure = new RuntimeException("connection lost");

        assertError(502, "search index unavailable", delete());
    }

    @Test
    public void a_failed_rollback_of_a_refused_delete_still_answers_409() {
        db.lastState = row(BigDecimal.ONE);
        db.comments = 1;
        db.rollbackFailure = new RuntimeException("connection lost");

        assertError(409, "object has comments", delete());
    }

    @Test
    public void only_object_ids_match_the_path() throws NoSuchMethodException {
        Path path = AdminObjectService.class.getMethod("deleteObject", String.class, String.class, String.class,
                String.class, String.class, String.class).getAnnotation(Path.class);
        UriTemplate template = new UriTemplate(path.value());

        assertTrue(template.match("/images/test/2000/jan/editions/object1", new HashMap<>()));
        assertFalse(template.match("/images/test/2000/jan/editions/subject203", new HashMap<>()));
        assertFalse(template.match("/images/test/2000/jan/editions/object1a", new HashMap<>()));
        assertFalse(template.match("/images/test/2000/jan/editions/object", new HashMap<>()));
    }

    @Test
    public void control_characters_and_line_separators_in_an_id_do_not_reach_the_log() {
        assertEquals("/a__INFO forged______/object1",
                AdminObjectService.logSafe("/a\r\nINFO forged\u001b\u0085\u009b\u2028\u2029\u007f/object1"));
    }

    @Test
    public void a_failed_read_leaves_solr_alone() {
        db.readFailure = new RuntimeException("connection lost");

        assertError(500, "delete failed", delete());

        assertEquals(List.of("lastState:" + ID, "rollback"), db.calls);
    }

    @Test
    public void a_failed_delete_leaves_solr_alone() {
        db.lastState = row(BigDecimal.ONE);
        db.deleteFailure = new RuntimeException("constraint");

        assertError(500, "delete failed", delete());

        assertEquals(List.of("lastState:" + ID, "countComments:" + ID, "countTags:" + ID, "saveAudit",
                "deleteAndFlush:" + ID, "rollback"), db.calls);
    }

    @Test
    public void a_failed_commit_answers_500() {
        db.lastState = row(BigDecimal.ONE);
        db.commitFailure = new RuntimeException("commit");

        assertError(500, "delete failed", delete());

        assertEquals(List.of("lastState:" + ID, "countComments:" + ID, "countTags:" + ID, "saveAudit",
                "deleteAndFlush:" + ID, "solr", "commit", "rollback"), db.calls);
    }
}
