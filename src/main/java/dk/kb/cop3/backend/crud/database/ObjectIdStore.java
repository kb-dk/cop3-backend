package dk.kb.cop3.backend.crud.database;

import java.util.List;

/**
 * The database reads behind one object id list, all inside one transaction that is already open.
 * A seam so the answer can be tested without a database.
 */
public interface ObjectIdStore {

    /**
     * Tells whether an edition exists.
     *
     * @param editionId the edition id
     * @return true when there is such an edition
     */
    boolean editionExists(String editionId);

    /**
     * Reads the ids of an edition's objects.
     *
     * @param editionId the edition id
     * @return each id once, in the database's order
     */
    List<String> objectIds(String editionId);

    /**
     * Reads the ids of an edition's objects that are linked to a category.
     *
     * @param editionId  the edition id
     * @param categoryId the category id
     * @return each id once, in the database's order
     */
    List<String> objectIdsInCategory(String editionId, String categoryId);

    /** Commits the transaction. */
    void commit();

    /** Rolls the transaction back if it is still active. */
    void rollback();
}
