package dk.kb.cop3.backend.crud.api;

import org.hibernate.cfg.Configuration;
import org.hibernate.engine.query.spi.HQLQueryPlan;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Compiles the admin HQL against the real mappings, with no database, to pin column order and filters. */
public class AdminEditionQueryTest {

    private static final String MAPPING_DIR = "dk/kb/cop3/backend/crud/database/hibernate/";
    private static final String[] MAPPINGS = {"AreasInDk", "AuditTrail", "Category", "Comment", "Edition", "Object",
            "Tag", "TagJoin", "Type", "User", "UserPermissions", "UserRole", "XLink"};
    private static final Pattern SELECTED_COLUMN = Pattern.compile("\\w+\\.(\\w+) as col_");

    private static SessionFactoryImplementor sessionFactory;

    @BeforeAll
    static void buildOfflineFactory() {
        Configuration configuration = new Configuration()
                .setProperty("hibernate.dialect", "org.hibernate.spatial.dialect.postgis.PostgisPG95Dialect")
                .setProperty("hibernate.temp.use_jdbc_metadata_defaults", "false");
        for (String mapping : MAPPINGS) {
            configuration.addResource(MAPPING_DIR + mapping + ".hbm.xml");
        }
        sessionFactory = (SessionFactoryImplementor) configuration.buildSessionFactory();
    }

    @AfterAll
    static void closeFactory() {
        sessionFactory.close();
    }

    // The generated SQL is the only place the order shows: unaliased HQL columns carry no property names.
    private static String sqlOf(String hql) {
        HQLQueryPlan plan = sessionFactory.getQueryPlanCache().getHQLQueryPlan(hql, false, Collections.emptyMap());
        assertEquals(1, plan.getSqlStrings().length);
        return plan.getSqlStrings()[0];
    }

    @Test
    public void editions_query_selects_the_columns_in_the_order_toEdition_reads_them() {
        String sql = sqlOf(AdminEditionService.EDITIONS_QUERY);

        Matcher matcher = SELECTED_COLUMN.matcher(sql);
        StringBuilder selected = new StringBuilder();
        while (matcher.find()) {
            selected.append(matcher.group(1)).append(',');
        }
        assertEquals("ID,NAME,CUMULUS_CATALOG,CUMULUS_TOP_CATAGORY,NORMALISATIONRULE,", selected.toString(), sql);
    }

    @Test
    public void editions_query_does_not_need_visible_to_public_but_a_full_load_does() {
        assertFalse(sqlOf(AdminEditionService.EDITIONS_QUERY).toUpperCase().contains("VISIBLE_TO_PUBLIC"));
        assertTrue(sqlOf("from Edition e").toUpperCase().contains("VISIBLE_TO_PUBLIC"));
    }

    @Test
    public void last_state_query_selects_the_columns_in_the_order_toAuditRow_reads_them() {
        String sql = sqlOf(HibernateObjectStore.LAST_STATE_QUERY);

        Matcher matcher = SELECTED_COLUMN.matcher(sql);
        StringBuilder selected = new StringBuilder();
        while (matcher.find()) {
            selected.append(matcher.group(1)).append(',');
        }
        assertEquals("ID,EID,MODS,OBJ_VERSION,POINT,", selected.toString(), sql);
    }

    @Test
    public void comment_count_and_delete_filter_on_the_object_id() {
        String comments = sqlOf(HibernateObjectStore.COMMENT_COUNT_QUERY);
        String delete = sqlOf(HibernateObjectStore.DELETE_QUERY);

        assertTrue(comments.contains("XLINK_TO=?"), comments);
        assertTrue(delete.matches("delete from OBJECT where ID=\\?"), delete);
    }

    @Test
    public void tag_count_filters_on_oid_without_joining_the_object_table() {
        String sql = sqlOf(HibernateObjectStore.TAG_COUNT_QUERY);

        assertTrue(sql.matches("(?i).* where \\w+\\.oid=\\?"), sql);
        assertFalse(sql.contains("OBJECT"), sql);
        assertFalse(sql.contains(" join "), sql);
    }
}
