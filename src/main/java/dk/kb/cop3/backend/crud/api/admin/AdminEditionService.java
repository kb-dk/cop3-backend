package dk.kb.cop3.backend.crud.api.admin;

import dk.kb.cop3.backend.crud.database.HibernateObjectIdStore;
import dk.kb.cop3.backend.crud.database.ObjectIdStore;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dk.kb.cop3.backend.crud.database.HibernateUtil;
import dk.kb.cop3.backend.crud.database.hibernate.Edition;
import org.hibernate.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only lists of the editions with their Cumulus configuration and of an edition's object ids, for the loader.
 * Has no authentication yet.
 */
@Path("/admin/editions")
public class AdminEditionService {
    private static final Logger logger = LoggerFactory.getLogger(AdminEditionService.class);

    // Select order must match toEdition; AdminEditionQueryTest checks it against the mappings.
    static final String EDITIONS_QUERY =
            "select e.id, e.name, e.cumulusCatalog, e.cumulusTopCatagory, e.normalisationrule"
                    + " from Edition e order by e.id";

    private static final String PLAIN_TEXT = MediaType.TEXT_PLAIN + "; charset=UTF-8";

    // Null columns must stay in the output as null: the loader tells "not configured" from "missing key".
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    /**
     * Lists all editions sorted by id, hidden ones included.
     *
     * @return 200 with a JSON array, or 500 with the plain text {@code editions unavailable} when the editions cannot be loaded
     */
    @GET
    @Produces("application/json; charset=UTF-8")
    public Response getEditions() {
        Session session = null;
        try {
            session = HibernateUtil.getSessionFactory().openSession();
            session.setDefaultReadOnly(true);
            session.beginTransaction();
            // Five columns only: a NULL visiblePublic would fail a full entity load, and opml and log are large.
            List<Object[]> rows = session.createQuery(EDITIONS_QUERY, Object[].class).list();
            List<Edition> editions = new ArrayList<>(rows.size());
            for (Object[] row : rows) {
                editions.add(toEdition(row));
            }
            session.getTransaction().commit();
            return Response.ok(toJson(editions)).build();
        } catch (RuntimeException e) {
            logger.error("Could not load the editions", e);
            rollbackQuietly(session);
            // Fixed text: no stack trace, SQL or connection details to the caller.
            return Response.serverError().type(MediaType.TEXT_PLAIN + "; charset=UTF-8").entity("editions unavailable").build();
        } finally {
            if (session != null) {
                session.close();
            }
        }
    }

    /**
     * Lists the ids of the objects in the edition {@code /medium/collection/year/month/edition}.
     *
     * @param medium     first part of the edition id
     * @param collection second part of the edition id
     * @param year       third part of the edition id, kept as text
     * @param month      fourth part of the edition id
     * @param edition    last part of the edition id
     * @param category   the number N of a category, to list only objects in it or below it; null for all objects
     * @return 200 with one id per line, 400 when the category is not a whole number, 404 when there is no such edition,
     * or 500 when the database fails; errors have a fixed plain-text body
     */
    @GET
    @Path("{medium}/{collection}/{year}/{month}/{edition}/object-ids")
    @Produces(PLAIN_TEXT)
    public Response getObjectIds(@PathParam("medium") String medium,
                                 @PathParam("collection") String collection,
                                 @PathParam("year") String year,
                                 @PathParam("month") String month,
                                 @PathParam("edition") String edition,
                                 @QueryParam("category") String category) {
        String editionId = "/" + medium + "/" + collection + "/" + year + "/" + month + "/" + edition;
        Session session = null;
        try {
            session = HibernateUtil.getSessionFactory().openSession();
            session.setDefaultReadOnly(true);
            session.beginTransaction();
            return listObjectIds(editionId, category, new HibernateObjectIdStore(session));
        } catch (RuntimeException e) {
            return objectIdsUnavailable(editionId, e);
        } finally {
            if (session != null) {
                session.close();
            }
        }
    }

    /**
     * Answers the object id list in the open transaction of the store and ends that transaction.
     *
     * @param editionId the edition id
     * @param category  the category query parameter, or null
     * @param db        the store, with an open transaction
     * @return the answer described at {@link #getObjectIds}
     */
    static Response listObjectIds(String editionId, String category, ObjectIdStore db) {
        try {
            Response response = objectIdsResponse(editionId, category, db);
            db.commit();
            return response;
        } catch (RuntimeException e) {
            rollbackQuietly(db);
            return objectIdsUnavailable(editionId, e);
        }
    }

    private static Response objectIdsResponse(String editionId, String category, ObjectIdStore db) {
        String categoryId = null;
        if (category != null) {
            try {
                categoryId = editionId + "/subject" + Integer.parseInt(category) + "/da/";
            } catch (NumberFormatException e) {
                return plainText(Response.Status.BAD_REQUEST, "category must be a whole number");
            }
        }
        // An empty list for a missing edition would read as "nothing to delete".
        if (!db.editionExists(editionId)) {
            return plainText(Response.Status.NOT_FOUND, "edition not found");
        }
        List<String> ids = categoryId == null
                ? db.objectIds(editionId)
                : db.objectIdsInCategory(editionId, categoryId);
        StringBuilder body = new StringBuilder();
        for (String id : ids) {
            body.append(id).append('\n');
        }
        return Response.ok(body.toString(), PLAIN_TEXT).build();
    }

    private static Response objectIdsUnavailable(String editionId, RuntimeException e) {
        logger.error("Could not list the object ids of {}", AdminObjectService.logSafe(editionId), e);
        return plainText(Response.Status.INTERNAL_SERVER_ERROR, "object ids unavailable");
    }

    // Fixed text: no stack trace, SQL or connection details to the caller.
    private static Response plainText(Response.Status status, String body) {
        return Response.status(status).type(PLAIN_TEXT).entity(body).build();
    }

    private static void rollbackQuietly(ObjectIdStore db) {
        try {
            db.rollback();
        } catch (RuntimeException e) {
            logger.warn("Rollback after a failed object id list also failed", e);
        }
    }

    private static void rollbackQuietly(Session session) {
        try {
            if (session != null && session.getTransaction().isActive()) {
                session.getTransaction().rollback();
            }
        } catch (RuntimeException e) {
            logger.warn("Rollback after a failed edition load also failed", e);
        }
    }

    /**
     * Builds a transient edition from one projection row.
     *
     * @param row id, name, cumulusCatalog, cumulusTopCatagory and normalisationrule, in that order; values may be null
     * @return an edition with only those five properties set
     */
    static Edition toEdition(Object[] row) {
        Edition edition = new Edition();
        edition.setId((String) row[0]);
        edition.setName((String) row[1]);
        edition.setCumulusCatalog((String) row[2]);
        edition.setCumulusTopCatagory((String) row[3]);
        edition.setNormalisationrule((String) row[4]);
        return edition;
    }

    /**
     * Maps editions to a JSON array in the given order.
     * Each element has exactly the keys id, name, cumulusCatalog, cumulusTopCategory and normalisationRule.
     * A null value is written as JSON null.
     *
     * @param editions the editions to map
     * @return the JSON array text
     */
    static String toJson(List<Edition> editions) {
        JsonArray array = new JsonArray();
        for (Edition edition : editions) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", edition.getId());
            entry.addProperty("name", edition.getName());
            entry.addProperty("cumulusCatalog", edition.getCumulusCatalog());
            // The entity and the column spell it "Catagory"; the API uses the correct spelling.
            entry.addProperty("cumulusTopCategory", edition.getCumulusTopCatagory());
            entry.addProperty("normalisationRule", edition.getNormalisationrule());
            array.add(entry);
        }
        return GSON.toJson(array);
    }
}
