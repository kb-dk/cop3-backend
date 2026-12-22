package dk.kb.cop3.backend.crud.database;

import org.hibernate.cfg.Configuration;
import org.hibernate.engine.query.spi.HQLQueryPlan;
import org.hibernate.engine.spi.SessionFactoryImplementor;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Hibernate built from the real mappings with no database, so tests can compile HQL and read the generated SQL. */
public final class OfflineHibernate implements AutoCloseable {

    private static final String MAPPING_DIR = "dk/kb/cop3/backend/crud/database/hibernate/";
    private static final String[] MAPPINGS = {"AreasInDk", "AuditTrail", "Category", "Comment", "Edition", "Object",
            "Tag", "TagJoin", "Type", "User", "UserPermissions", "UserRole", "XLink"};

    private final SessionFactoryImplementor sessionFactory;

    /** Builds the session factory; it never opens a connection unless a test hands it one. */
    public OfflineHibernate() {
        Configuration configuration = new Configuration()
                .setProperty("hibernate.dialect", "org.hibernate.spatial.dialect.postgis.PostgisPG95Dialect")
                .setProperty("hibernate.temp.use_jdbc_metadata_defaults", "false");
        for (String mapping : MAPPINGS) {
            configuration.addResource(MAPPING_DIR + mapping + ".hbm.xml");
        }
        sessionFactory = (SessionFactoryImplementor) configuration.buildSessionFactory();
    }

    /** Returns the offline session factory, for tests that open a session on a stand-in connection. */
    public SessionFactoryImplementor sessionFactory() {
        return sessionFactory;
    }

    /**
     * Returns the SQL Hibernate generates for a query. It is the only place the column order shows: unaliased HQL
     * columns carry no property names.
     *
     * @param hql the query
     * @return the single SQL statement
     */
    public String sqlOf(String hql) {
        HQLQueryPlan plan = sessionFactory.getQueryPlanCache().getHQLQueryPlan(hql, false, Collections.emptyMap());
        assertEquals(1, plan.getSqlStrings().length);
        return plan.getSqlStrings()[0];
    }

    @Override
    public void close() {
        sessionFactory.close();
    }
}
