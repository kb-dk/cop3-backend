package dk.kb.cop3.backend.crud.database;

import org.hibernate.Session;

import java.util.List;

/** The {@link ObjectIdStore} on one Hibernate session with an open transaction. */
public class HibernateObjectIdStore implements ObjectIdStore {

    /** Reads 1 when the edition exists and 0 when not. */
    static final String EDITION_COUNT_QUERY = "select count(e) from Edition e where e.id = :e";
    // Ids only: a NULL DELETED fails a full load.
    /** Reads the ids of one edition's objects. */
    static final String OBJECT_IDS_QUERY = "select o.id from Object o where o.edition.id = :e order by o.id";
    // Distinct: CATEGORY_JOIN is mapped without a key, so it may hold a link twice.
    /** Reads the ids of one edition's objects that are linked to one category. */
    static final String CATEGORY_OBJECT_IDS_QUERY =
            "select distinct o.id from Object o join o.categories c"
                    + " where o.edition.id = :e and c.id = :c order by o.id";

    private final Session session;

    /**
     * Uses a session that the caller opens and closes.
     *
     * @param session a session with an open transaction
     */
    public HibernateObjectIdStore(Session session) {
        this.session = session;
    }

    /** {@inheritDoc} */
    @Override
    public boolean editionExists(String editionId) {
        return session.createQuery(EDITION_COUNT_QUERY, Long.class)
                .setParameter("e", editionId)
                .uniqueResult() > 0;
    }

    /** {@inheritDoc} */
    @Override
    public List<String> objectIds(String editionId) {
        return session.createQuery(OBJECT_IDS_QUERY, String.class)
                .setParameter("e", editionId)
                .list();
    }

    /** {@inheritDoc} */
    @Override
    public List<String> objectIdsInCategory(String editionId, String categoryId) {
        return session.createQuery(CATEGORY_OBJECT_IDS_QUERY, String.class)
                .setParameter("e", editionId)
                .setParameter("c", categoryId)
                .list();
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
}
