package com.nureal.ide.conexao;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

/**
 * Uso exclusivo da conexao de cada terminal (ver javadoc de
 * {@link TerminalSessions}): uma execucao cancelada ainda terminando, uma
 * pagina sendo lida ou o keep-alive nunca usam a conexao junto com a proxima
 * execucao do mesmo terminal.
 */
class TerminalSessionsTest {

    private final Connection connection = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[] { Connection.class }, (p, m, a) -> switch (m.getName()) {
            case "isClosed" -> false;
            case "isValid" -> true;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> null;
            });

    private final ConexaoAtivaPort port = (ConexaoAtivaPort) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[] { ConexaoAtivaPort.class }, (p, m, a) -> {
                switch (m.getName()) {
                case "borrowConnection":
                    return connection;
                case "hashCode":
                    return System.identityHashCode(p);
                case "equals":
                    return p == a[0];
                default:
                    return m.isDefault() ? InvocationHandler.invokeDefault(p, m, a) : null;
                }
            });

    @Test
    void segundaExecucaoDoMesmoTerminalEsperaAPrimeiraLiberar() throws Exception {
        TerminalSessions sessions = new TerminalSessions();
        Object terminal = new Object();
        TerminalSessions.Lease first = sessions.acquire(terminal, port, null, () -> false, n -> { });
        AtomicBoolean secondGotIt = new AtomicBoolean();
        CountDownLatch done = new CountDownLatch(1);
        Thread second = new Thread(() -> {
            try {
                TerminalSessions.Lease lease = sessions.acquire(terminal, port, null, () -> false, n -> { });
                secondGotIt.set(true);
                sessions.release(terminal, lease.lock());
            } catch (SQLException ex) {
                // falha aparece no assert abaixo
            }
            done.countDown();
        });
        second.start();
        Thread.sleep(400);
        assertFalse(secondGotIt.get(), "nao pode usar a conexao enquanto a primeira execucao roda");

        sessions.release(terminal, first.lock());
        assertTrue(done.await(3, TimeUnit.SECONDS));
        assertTrue(secondGotIt.get());
    }

    @Test
    void esperaPelaVezDesisteQuandoAExecucaoECancelada() throws Exception {
        TerminalSessions sessions = new TerminalSessions();
        Object terminal = new Object();
        TerminalSessions.Lease busy = sessions.acquire(terminal, port, null, () -> false, n -> { });
        AtomicBoolean cancelled = new AtomicBoolean();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread waiting = new Thread(() -> {
            try {
                sessions.acquire(terminal, port, null, cancelled::get, n -> { });
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        waiting.start();
        Thread.sleep(300);
        cancelled.set(true);
        waiting.join(2000);

        assertFalse(waiting.isAlive());
        assertTrue(failure.get() instanceof SQLException);
        sessions.release(terminal, busy.lock());
    }

    @Test
    void releaseDepoisDeFecharAAbaLiberaATravaDaEntrada() throws Exception {
        TerminalSessions sessions = new TerminalSessions();
        Object terminal = new Object();
        TerminalSessions.Lease lease = sessions.acquire(terminal, port, null, () -> false, n -> { });

        sessions.close(terminal); // aba fechada no meio da execucao
        sessions.release(terminal, lease.lock());

        assertFalse(lease.lock().isLocked());
    }
}
