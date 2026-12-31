package com.example.bank;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bank.support.IntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Los contextos tampoco se mezclan en la base de datos. */
@IntegrationTest
class SchemaBoundariesIT {

    private static final String BASE_PACKAGE = "com.example.bank.";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManagerFactory entities;

    @Test
    void noForeignKeyCrossesContexts() {
        assertThat(jdbc.queryForList("""
                select conname from pg_constraint
                join pg_class origin on origin.oid = conrelid
                join pg_class target on target.oid = confrelid
                where contype = 'f' and origin.relnamespace <> target.relnamespace
                """, String.class)).isEmpty();
    }

    @Test
    void eachContextOnlyMapsItsOwnTables() {
        assertThat(entities.getMetamodel().getEntities()).isNotEmpty().allSatisfy(entity -> {
            Class<?> type = entity.getJavaType();
            String context = type.getPackageName().substring(BASE_PACKAGE.length()).split("\\.")[0];
            assertThat(type.getAnnotation(Table.class).schema()).isEqualTo(context);
        });
    }
}
