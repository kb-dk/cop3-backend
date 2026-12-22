package dk.kb.cop3.backend.crud.api.admin;

import dk.kb.cop3.backend.crud.database.OfflineHibernate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Compiles the editions HQL against the real mappings, with no database, to pin column order and filters. */
public class AdminEditionQueryTest {

    private static final Pattern SELECTED_COLUMN = Pattern.compile("\\w+\\.(\\w+) as col_");

    private static OfflineHibernate hibernate;

    @BeforeAll
    static void buildOfflineFactory() {
        hibernate = new OfflineHibernate();
    }

    @AfterAll
    static void closeFactory() {
        hibernate.close();
    }

    private static String sqlOf(String hql) {
        return hibernate.sqlOf(hql);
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
}
