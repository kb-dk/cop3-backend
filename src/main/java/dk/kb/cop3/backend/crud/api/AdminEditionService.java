package dk.kb.cop3.backend.crud.api;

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
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only list of the editions with their Cumulus configuration, for the loader.
 * Has no authentication yet.
 */
@Path("/admin/editions")
public class AdminEditionService {
    private static final Logger logger = LoggerFactory.getLogger(AdminEditionService.class);

    // Select order must match toEdition; AdminEditionQueryTest checks it against the mappings.
    static final String EDITIONS_QUERY =
            "select e.id, e.name, e.cumulusCatalog, e.cumulusTopCatagory, e.normalisationrule"
                    + " from Edition e order by e.id";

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
