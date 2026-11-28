package com.nureal.ide.dialeto.postgresql;

import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

import com.nureal.ide.conexao.ConnectionProfile;
import com.nureal.ide.compartilhado.log.AppLogger;

/**
 * Troca da senha do proprio usuario no PostgreSQL.
 * <p>
 * Preferencia: {@code PGConnection.alterUserPassword} (driver 42.7+), que
 * calcula o hash SCRAM/MD5 no cliente — a senha nunca trafega nem aparece
 * em log do servidor em texto puro. Driver antigo: {@code ALTER ROLE
 * CURRENT_USER PASSWORD E'...'} (9.5+) e, por ultimo, {@code ALTER ROLE
 * "usuario"} (versoes anteriores). O literal {@code E'...'} escapa aspas e
 * barra invertida igual em qualquer configuracao de
 * {@code standard_conforming_strings}.
 * <p>
 * Limite do proprio PostgreSQL: senha expirada ({@code VALID UNTIL}) faz o
 * servidor recusar o login como "password authentication failed", sem
 * modo restrito — nesse caso so um administrador consegue redefinir.
 */
final class PostgresPasswordChanger {

    private PostgresPasswordChanger() {
    }

    static void change(PostgresDialect dialect, ConnectionProfile profile, String newPassword) throws SQLException {
        Properties props = new Properties();
        if (profile.user() != null) {
            props.setProperty("user", profile.user());
        }
        props.setProperty("password", profile.password() == null ? "" : profile.password());
        props.setProperty("connectTimeout", "10");
        try (Connection conn = DriverManager.getConnection(dialect.buildJdbcUrl(profile), props)) {
            if (changeWithClientSideHash(conn, profile.user(), newPassword)) {
                return;
            }
            String literal = "E'" + newPassword.replace("\\", "\\\\").replace("'", "''") + "'";
            try (Statement st = conn.createStatement()) {
                try {
                    st.execute("ALTER ROLE CURRENT_USER PASSWORD " + literal);
                } catch (SQLException modernSyntaxFailed) {
                    st.execute("ALTER ROLE " + dialect.quoteIdentifier(profile.user()) + " PASSWORD " + literal);
                }
            }
        }
    }

    /** {@code true} se o driver tem {@code alterUserPassword} e a troca foi feita por ele. */
    private static boolean changeWithClientSideHash(Connection conn, String user, String newPassword)
            throws SQLException {
        Object pg;
        Method alter;
        try {
            Class<?> pgConnection = Class.forName("org.postgresql.PGConnection");
            pg = conn.unwrap(pgConnection);
            alter = pgConnection.getMethod("alterUserPassword", String.class, char[].class, String.class);
        } catch (ReflectiveOperationException | SQLException | LinkageError ex) {
            AppLogger.fine("Driver PostgreSQL sem alterUserPassword; usando ALTER ROLE", ex);
            return false;
        }
        char[] chars = newPassword.toCharArray();
        try {
            alter.invoke(pg, user, chars, null);
            return true;
        } catch (java.lang.reflect.InvocationTargetException ex) {
            if (ex.getCause() instanceof SQLException sql) {
                throw sql;
            }
            throw new SQLException("Falha ao trocar a senha: " + ex.getCause(), ex.getCause());
        } catch (IllegalAccessException ex) {
            return false;
        } finally {
            java.util.Arrays.fill(chars, '\0');
        }
    }
}
