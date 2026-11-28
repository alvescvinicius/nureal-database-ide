package com.nureal.ide.conexao;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import com.nureal.ide.compartilhado.log.AppLogger;

/**
 * Conexao dedicada de cada terminal (aba de SQL), emprestada do pool da
 * conexao ativa e reaproveitada entre execucoes da mesma aba — e o que deixa
 * dois terminais rodarem ao mesmo tempo sem um esperar o outro.
 *
 * <p><b>Reconexao invisivel.</b> Em redes corporativas o firewall/VPN
 * derruba conexoes ociosas em poucos minutos sem avisar ninguem: o socket
 * continua "aberto" do lado do cliente, e a proxima instrucao ficaria
 * pendurada ate o timeout de TCP (que pode levar muitos minutos) ou falharia.
 * Por isso {@link #acquire} testa a conexao (com timeout curto) sempre que
 * ela ficou parada mais que {@link ConnectionRetry#VALIDATION_IDLE_THRESHOLD_MS};
 * se caiu, troca por uma nova do pool e reaplica o esquema da aba ANTES de
 * enviar qualquer coisa — o usuario so ve a instrucao rodar. Como nada foi
 * enviado pela conexao morta, isso vale para qualquer instrucao, inclusive
 * INSERT/UPDATE/DELETE.
 *
 * <p>Thread-safe: chamado da thread de execucao de cada terminal; a EDT so
 * pede {@link #close} (que pode ser chamado de qualquer thread).
 */
public final class TerminalSessions {

    /** Conexao pronta para uso devolvida por {@link #acquire}/{@link #reconnect}. */
    public record Lease(Connection connection, boolean reconnected) {
    }

    private static final class Session {
        final ConexaoAtivaPort owner;
        final Connection connection;
        volatile String appliedSchema;
        volatile long lastUsed;
        volatile boolean busy;

        Session(ConexaoAtivaPort owner, Connection connection) {
            this.owner = owner;
            this.connection = connection;
            this.lastUsed = System.currentTimeMillis();
        }
    }

    private final Map<Object, Session> sessions = new ConcurrentHashMap<>();

    /**
     * Igual a {@link #acquire(Object, ConexaoAtivaPort, String)}; se precisar
     * de uma conexao nova e o servidor nao responder, tenta
     * {@link ConnectionRetry#MAX_ATTEMPTS} vezes com espera crescente
     * ({@code onAttempt} recebe o numero de cada tentativa, para avisar o
     * usuario a partir da segunda) antes de desistir com uma mensagem clara.
     */
    public Lease acquire(Object key, ConexaoAtivaPort owner, String schema, Supplier<Boolean> isCancelled,
            IntConsumer onAttempt) throws SQLException {
        Session s = sessions.get(key);
        boolean replaced = false;
        if (s != null && s.owner != owner) {
            close(key);
            s = null;
        }
        if (s != null) {
            long idle = System.currentTimeMillis() - s.lastUsed;
            boolean dead;
            try {
                dead = s.connection.isClosed()
                        || (ConnectionRetry.needsValidation(idle) && ConnectionRetry.isConnectionLost(s.connection));
            } catch (SQLException ex) {
                dead = true;
            }
            if (dead) {
                AppLogger.fine("Conexao do terminal caiu (ociosa " + (idle / 1000) + "s) — reconectando antes de executar.", null);
                discard(key, s);
                s = null;
                replaced = true;
            }
        }
        if (s == null) {
            s = new Session(owner, borrow(owner, isCancelled, onAttempt));
            sessions.put(key, s);
        }
        s.busy = true;
        s.lastUsed = System.currentTimeMillis();
        try {
            applySchema(s, schema);
        } catch (SQLException ex) {
            s.busy = false;
            throw ex;
        }
        return new Lease(s.connection, replaced);
    }

    /** {@link #reconnect(Object, ConexaoAtivaPort, String)} com as mesmas tentativas de {@link #acquire(Object, ConexaoAtivaPort, String, Supplier, IntConsumer)}. */
    public Lease reconnect(Object key, ConexaoAtivaPort owner, String schema, Supplier<Boolean> isCancelled,
            IntConsumer onAttempt) throws SQLException {
        Session old = sessions.get(key);
        String keepSchema = (schema != null && !schema.isBlank()) ? schema : (old != null ? old.appliedSchema : null);
        if (old != null) {
            discard(key, old);
        }
        Session s = new Session(owner, borrow(owner, isCancelled, onAttempt));
        sessions.put(key, s);
        s.busy = true;
        applySchema(s, keepSchema);
        return new Lease(s.connection, true);
    }

    /** Fim de uma execucao: a conexao volta a contar tempo ocioso. */
    public void release(Object key) {
        Session s = sessions.get(key);
        if (s != null) {
            s.busy = false;
            s.lastUsed = System.currentTimeMillis();
        }
    }

    /** Fecha (devolve ao pool) a conexao do terminal, se houver. Pode demorar: chamar fora da EDT. */
    public void close(Object key) {
        Session s = sessions.remove(key);
        if (s != null) {
            closeQuietly(s.connection);
        }
    }

    /** Fecha as conexoes de todos os terminais de {@code owner} (ex.: ao desconectar). */
    public void closeAllOf(ConexaoAtivaPort owner) {
        sessions.forEach((key, s) -> {
            if (s.owner == owner && sessions.remove(key, s)) {
                closeQuietly(s.connection);
            }
        });
    }

    /**
     * Mantem vivas no firewall as conexoes de terminal paradas ha mais de
     * {@code idleMs} (o pool ja faz isso pelas conexoes que estao com ele,
     * mas as dos terminais ficam emprestadas o tempo todo). Uma conexao que
     * nao responder e so descartada: a proxima execucao pega outra.
     */
    public void keepAlive(long idleMs) {
        long now = System.currentTimeMillis();
        sessions.forEach((key, s) -> {
            if (s.busy || now - s.lastUsed < idleMs) {
                return;
            }
            s.lastUsed = now;
            try (Statement st = s.connection.createStatement()) {
                st.setQueryTimeout(ConnectionManager.VALIDATION_TIMEOUT_SECONDS);
                st.execute(s.owner.dialect().keepAliveQuery());
            } catch (SQLException | RuntimeException ex) {
                AppLogger.fine("Keep-alive do terminal falhou; a conexao sera trocada na proxima execucao: "
                        + ex.getMessage(), null);
                discard(key, s);
            }
        });
    }

    /** {@code true} se a conexao morreu de verdade (nao so um erro da instrucao). */
    public static boolean isConnectionLost(Connection connection) {
        return ConnectionRetry.isConnectionLost(connection);
    }

    private static void applySchema(Session s, String schema) throws SQLException {
        if (schema == null || schema.isBlank() || Objects.equals(schema, s.appliedSchema)) {
            return;
        }
        s.owner.dialect().applyDefaultSchema(s.connection, schema);
        s.appliedSchema = schema;
    }

    /** Conexao nova do pool, com tentativas — ver {@link ConnectionRetry#obtainWithRetry}. */
    private static Connection borrow(ConexaoAtivaPort owner, Supplier<Boolean> isCancelled, IntConsumer onAttempt)
            throws SQLException {
        return ConnectionRetry.obtainWithRetry(owner::borrowConnection, isCancelled, onAttempt, Thread::sleep);
    }

    /** Conexao quebrada: sai do pool (evict) em vez de voltar para ele — ver {@link ConexaoAtivaPort#discardConnection}. */
    private void discard(Object key, Session s) {
        sessions.remove(key, s);
        try {
            s.owner.discardConnection(s.connection);
        } catch (RuntimeException ex) {
            closeQuietly(s.connection);
        }
    }

    private static void closeQuietly(Connection c) {
        try {
            c.close();
        } catch (SQLException | RuntimeException ignore) {
            // conexao ja morta: o pool descarta sozinho
        }
    }
}
