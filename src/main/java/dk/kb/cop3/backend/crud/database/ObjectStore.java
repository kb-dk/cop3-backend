package dk.kb.cop3.backend.crud.database;

import dk.kb.cop3.backend.crud.database.hibernate.AuditTrail;

/**
 * The database operations of one object delete, all inside one transaction that is already open.
 * A seam so the delete flow can be tested without a database.
 */
public interface ObjectStore {

    /**
     * Reads what the audit row keeps of an object, and locks its row until the transaction ends.
     *
     * @param id the object id
     * @return id, edition id, mods, objVersion and point, in that order, or null when there is no such object
     */
    java.lang.Object[] lastState(String id);

    /**
     * Counts the comments on an object.
     *
     * @param id the object id
     * @return the number of comments
     */
    long countComments(String id);

    /**
     * Counts the tags on an object.
     *
     * @param id the object id
     * @return the number of tags
     */
    long countTags(String id);

    /**
     * Adds an audit trail row.
     *
     * @param audit the row to add
     */
    void saveAudit(AuditTrail audit);

    /**
     * Deletes the object with its category and tag links and sends all pending changes to the database.
     *
     * @param id the object id
     */
    void deleteAndFlush(String id);

    /** Commits the transaction. */
    void commit();

    /** Rolls the transaction back if it is still active. */
    void rollback();
}
