package dk.kb.cop3.backend.crud.database;

import dk.kb.cop3.backend.crud.database.hibernate.AuditTrail;
import org.hibernate.LockMode;
import org.hibernate.LockOptions;
import org.hibernate.Session;

/** The {@link ObjectStore} on one Hibernate session with an open transaction. */
public class HibernateObjectStore implements ObjectStore {

    // A projection, not the entity: a NULL DELETED fails a full load.
    /** Reads one object's id, edition id, mods, version and point, in the order {@code toAuditRow} expects. */
    static final String LAST_STATE_QUERY =
            "select o.id, o.edition.id, o.mods, o.objVersion, o.point from Object o where o.id = :id";
    /** Reads the number of comments on one object. */
    static final String COMMENT_COUNT_QUERY = "select count(c) from Comment c where c.xlink_to = :id";
    /** Reads the number of tags on one object. */
    static final String TAG_COUNT_QUERY = "select count(t) from TagJoin t where t.object.id = :id";
    /** Deletes one object; as a bulk delete it also removes its CATEGORY_JOIN and TAG_JOIN rows. */
    static final String DELETE_QUERY = "delete from Object o where o.id = :id";

    private final Session session;

    /**
     * Uses a session that the caller opens and closes.
     *
     * @param session a session with an open transaction
     */
    public HibernateObjectStore(Session session) {
        this.session = session;
    }

    /** {@inheritDoc} */
    @Override
    public java.lang.Object[] lastState(String id) {
        // Locks the row so tag and comment inserts wait. Not setLockMode("o", ..): a projection ignores alias locks.
        return session.createQuery(LAST_STATE_QUERY, java.lang.Object[].class)
                .setParameter("id", id)
                .setLockOptions(new LockOptions(LockMode.PESSIMISTIC_WRITE))
                .uniqueResult();
    }

    /** {@inheritDoc} */
    @Override
    public long countComments(String id) {
        return count(COMMENT_COUNT_QUERY, id);
    }

    /** {@inheritDoc} */
    @Override
    public long countTags(String id) {
        return count(TAG_COUNT_QUERY, id);
    }

    /** {@inheritDoc} */
    @Override
    public void saveAudit(AuditTrail audit) {
        session.save(audit);
    }

    /** {@inheritDoc} */
    @Override
    public void deleteAndFlush(String id) {
        session.createQuery(DELETE_QUERY).setParameter("id", id).executeUpdate();
        session.flush();
    }

    /** {@inheritDoc} */
    @Override
    public void commit() {
        session.getTransaction().commit();
    }

    /** {@inheritDoc} */
    @Override
    public void rollback() {
        if (session.getTransaction().isActive()) {
            session.getTransaction().rollback();
        }
    }

    private long count(String query, String id) {
        return session.createQuery(query, Long.class).setParameter("id", id).uniqueResult();
    }
}
