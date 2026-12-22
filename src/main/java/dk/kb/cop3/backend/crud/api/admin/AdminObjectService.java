package dk.kb.cop3.backend.crud.api.admin;

import dk.kb.cop3.backend.crud.database.HibernateObjectStore;
import dk.kb.cop3.backend.crud.database.ObjectStore;
import dk.kb.cop3.backend.crud.database.HibernateUtil;
import dk.kb.cop3.backend.crud.database.hibernate.AuditTrail;
import dk.kb.cop3.backend.solr.CopSolrClient;
import org.hibernate.Session;
import org.locationtech.jts.geom.Geometry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.ws.rs.DELETE;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Deletes single objects from the database and Solr, for the loader.
 * Has no authentication yet.
 */
@Path("/admin/objects")
public class AdminObjectService {
    private static final Logger logger = LoggerFactory.getLogger(AdminObjectService.class);

    /**
     * Deletes the object with the id {@code /medium/collection/year/month/edition/id}.
     * An unknown id is not an error: its Solr document is still removed, so a call can always be repeated.
     *
     * @param medium     first part of the object id
     * @param collection second part of the object id
     * @param year       third part of the object id, kept as text
     * @param month      fourth part of the object id
     * @param edition    fifth part of the object id
     * @param id         last part of the object id, {@code object} followed by digits; anything else gets 404
     * @return 204 when the object is deleted or unknown, 409 when it has comments or tags,
     * 502 when Solr does not confirm the delete, or 500 when the database fails; errors have a fixed plain-text body
     */
    // Object ids only: unknown ids are deleted in Solr too, where categories (subject<N>) share the core.
    @DELETE
    @Path("/{medium}/{collection}/{year}/{month}/{edition}/{id: object[0-9]+}")
    public Response deleteObject(@PathParam("medium") String medium,
                                 @PathParam("collection") String collection,
                                 @PathParam("year") String year,
                                 @PathParam("month") String month,
                                 @PathParam("edition") String edition,
                                 @PathParam("id") String id) {
        String objectId = "/" + medium + "/" + collection + "/" + year + "/" + month + "/" + edition + "/" + id;
        Session session = null;
        try {
            session = HibernateUtil.getSessionFactory().openSession();
            session.beginTransaction();
            CopSolrClient solr = new CopSolrClient(session);
            return delete(objectId, new HibernateObjectStore(session), solr::deleteCobjectFromSolr);
        } catch (RuntimeException e) {
            logger.error("Could not delete {}", logSafe(objectId), e);
            return plainText(Response.Status.INTERNAL_SERVER_ERROR, "delete failed");
        } finally {
            if (session != null) {
                session.close();
            }
        }
    }

    /**
     * Runs the delete in the open transaction of the store and ends that transaction.
     * Solr is called before the commit, so after a failure the row is still there and the call can be repeated.
     *
     * @param id         the object id
     * @param db         the store, with an open transaction
     * @param solrDelete removes the Solr document with an id, and throws when Solr does not confirm it
     * @return the answer described at {@link #deleteObject}
     */
    static Response delete(String id, ObjectStore db, Consumer<String> solrDelete) {
        try {
            java.lang.Object[] lastState = db.lastState(id);
            if (lastState != null) {
                if (db.countComments(id) > 0) {
                    return refuse(id, db, "comments");
                }
                if (db.countTags(id) > 0) {
                    return refuse(id, db, "tags");
                }
                db.saveAudit(toAuditRow(lastState, System.currentTimeMillis()));
                db.deleteAndFlush(id);
            }
            try {
                solrDelete.accept(id);
            } catch (RuntimeException e) {
                logger.error("Could not delete {} from Solr", logSafe(id), e);
                rollbackQuietly(db, id);
                return plainText(Response.Status.BAD_GATEWAY, "search index unavailable");
            }
            db.commit();
            logger.info("Delete of {}: {}", logSafe(id), lastState == null ? "not found" : "deleted");
            return Response.noContent().build();
        } catch (RuntimeException e) {
            logger.error("Could not delete {}", logSafe(id), e);
            rollbackQuietly(db, id);
            return plainText(Response.Status.INTERNAL_SERVER_ERROR, "delete failed");
        }
    }

    /**
     * Builds the audit row that keeps the last state of a deleted object.
     *
     * @param lastState a row from {@link ObjectStore#lastState}
     * @param deletedAt the time of the delete in epoch milliseconds
     * @return the audit row, marked deleted
     */
    static AuditTrail toAuditRow(java.lang.Object[] lastState, long deletedAt) {
        String oid = (String) lastState[0];
        BigDecimal objVersion = (BigDecimal) lastState[3];
        // Not <oid>-<objVersion> as updates use: a republished object starts its versions over.
        return new AuditTrail(oid + "-deleted-" + deletedAt,
                oid,
                (String) lastState[1],
                (String) lastState[2],
                Long.toString(deletedAt),
                'Y',
                "admin-delete",
                objVersion == null ? BigDecimal.ZERO : objVersion,
                (Geometry) lastState[4]);
    }

    /**
     * Keeps an id from forging or garbling a log line; the path segments are free text.
     *
     * @param id the object id
     * @return the id with every control character (U+0000 to U+001F, U+007F to U+009F), U+2028 and U+2029 replaced by {@code _}
     */
    static String logSafe(String id) {
        return id.replaceAll("[\\p{Cc}\\u2028\\u2029]", "_");
    }

    private static Response refuse(String id, ObjectStore db, String userContent) {
        rollbackQuietly(db, id);
        logger.info("Delete of {}: has {}", logSafe(id), userContent);
        return plainText(Response.Status.CONFLICT, "object has " + userContent);
    }

    private static void rollbackQuietly(ObjectStore db, String id) {
        try {
            db.rollback();
        } catch (RuntimeException e) {
            logger.warn("Rollback of the delete of {} failed", logSafe(id), e);
        }
    }

    // Fixed text: no stack trace, SQL or connection details to the caller.
    private static Response plainText(Response.Status status, String body) {
        return Response.status(status).type(MediaType.TEXT_PLAIN + "; charset=UTF-8").entity(body).build();
    }
}
