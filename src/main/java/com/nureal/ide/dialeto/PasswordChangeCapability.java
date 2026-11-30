package com.nureal.ide.dialeto;

import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;

import com.nureal.ide.conexao.ConnectionProfile;

/**
 * Troca da senha do PROPRIO usuario da conexao, inclusive quando ela ja
 * expirou (ver {@link #isPasswordExpired}). Cada banco implementa do seu
 * jeito; o padrao e "nao suportado" (ex.: SQLite, que nao tem usuario).
 */
public interface PasswordChangeCapability {

    /** {@code true} se o banco permite o proprio usuario trocar a senha pela IDE. */
    default boolean supportsOwnPasswordChange() {
        return false;
    }

    /**
     * {@code true} se o erro (de conexao ou de uma instrucao) significa
     * "senha expirada, troque para continuar". Procura em toda a cadeia de
     * causas — o pool de conexoes embrulha o erro original do driver.
     */
    default boolean isPasswordExpired(Throwable error) {
        return false;
    }

    /**
     * Texto curto explicando o que fazer quando a senha deste banco expira e
     * a IDE NAO consegue troca-la sozinha (ex.: PostgreSQL recusa o login sem
     * dizer o motivo). {@code null} = nada a acrescentar.
     */
    default String expiredPasswordHint() {
        return null;
    }

    /**
     * Troca a senha do proprio usuario de {@code profile} (que traz a senha
     * ATUAL) para {@code newPassword}, abrindo uma conexao dedicada so para
     * isso — funciona com a senha ja expirada nos bancos que permitem.
     * Lanca {@link SQLException} com a causa se nao conseguir.
     */
    default void changeOwnPassword(ConnectionProfile profile, String newPassword) throws SQLException {
        throw new SQLFeatureNotSupportedException("Este banco não permite trocar a senha pela IDE.");
    }

    /** {@code true} se o erro e de usuario/senha recusados (SQLState 28xxx ou mensagem tipica). */
    static boolean looksLikeAuthFailure(Throwable error) {
        return anyInChain(error, t -> {
            if (t instanceof SQLException sql && sql.getSQLState() != null && sql.getSQLState().startsWith("28")) {
                return true;
            }
            String m = (t.getMessage() == null) ? "" : t.getMessage().toLowerCase(java.util.Locale.ROOT);
            return m.contains("authentication failed") || m.contains("access denied");
        });
    }

    /** Percorre causa e "next exception" procurando um {@link SQLException} que satisfaca o teste. */
    static boolean anyInChain(Throwable error, java.util.function.Predicate<Throwable> test) {
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        java.util.ArrayDeque<Throwable> todo = new java.util.ArrayDeque<>();
        if (error != null) {
            todo.add(error);
        }
        while (!todo.isEmpty()) {
            Throwable t = todo.poll();
            if (!seen.add(t)) {
                continue;
            }
            if (test.test(t)) {
                return true;
            }
            if (t.getCause() != null) {
                todo.add(t.getCause());
            }
            if (t instanceof SQLException sql && sql.getNextException() != null) {
                todo.add(sql.getNextException());
            }
        }
        return false;
    }
}
