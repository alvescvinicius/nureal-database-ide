package com.nureal.ide.execucao;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** So leituras podem ser reenviadas sozinhas depois de uma queda de conexao no meio da instrucao. */
class SqlRetrySafetyTest {

    @Test
    void leiturasPodemSerReenviadas() {
        for (String sql : new String[] {"select 1", "  -- c\nSELECT * FROM t", "with x as (select 1) select * from x",
                "show tables", "explain select 1", "set @a = 1", "select * from t where nome = 'insert'"}) {
            assertTrue(SqlRetrySafety.isSafeToRetry(sql), sql);
        }
    }

    @Test
    void escritasNuncaSaoReenviadas() {
        for (String sql : new String[] {"insert into t values(1)", "update t set a=1", "delete from t",
                "select * into novo from t", "with x as (delete from t returning *) select * from x",
                "explain analyze select 1", "call p()", "select nextval('s')", "create table x(a int)"}) {
            assertFalse(SqlRetrySafety.isSafeToRetry(sql), sql);
        }
    }
}
