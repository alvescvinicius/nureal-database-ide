package com.nureal.ide.objetos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.nureal.ide.conexao.ConexaoAtivaPort;
import com.nureal.ide.dialeto.DatabaseDialect;
import com.nureal.ide.objetos.metadados.TableDetails;

/**
 * "Ativar edicao" que as vezes nao aparecia: um segundo pedido da MESMA
 * tabela enquanto ela ainda carregava (arvore de objetos, grade remontada,
 * outra aba de resultado) nunca era avisado. Todos os pedidos tem que ser.
 */
class TableMetadataCacheTest {

    private final AtomicInteger loads = new AtomicInteger();
    private final AtomicBoolean fail = new AtomicBoolean();

    private ConexaoAtivaPort port() {
        DatabaseDialect dialect = (DatabaseDialect) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { DatabaseDialect.class }, (p, m, a) -> {
                    if ("loadTableDetails".equals(m.getName())) {
                        loads.incrementAndGet();
                        Thread.sleep(150);
                        if (fail.get()) {
                            throw new SQLException("rede caiu");
                        }
                        return new TableDetails(List.of(), List.of(), List.of());
                    }
                    return m.isDefault() ? InvocationHandler.invokeDefault(p, m, a) : null;
                });
        return (ConexaoAtivaPort) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ConexaoAtivaPort.class }, (p, m, a) -> switch (m.getName()) {
                case "isConnected" -> true;
                case "dialect" -> dialect;
                case "hashCode" -> System.identityHashCode(p);
                case "equals" -> p == a[0];
                default -> null;
                });
    }

    @Test
    void todosOsPedidosDaMesmaTabelaDuranteACargaSaoAvisados() throws Exception {
        TableMetadataCache cache = new TableMetadataCache();
        ConexaoAtivaPort port = port();
        CountDownLatch notified = new CountDownLatch(3);
        SwingUtilities.invokeAndWait(() -> {
            assertNull(cache.get(port, "db", "clientes", notified::countDown)); // arvore de objetos
            assertNull(cache.get(port, "db", "clientes", notified::countDown)); // grade da aba 1
            assertNull(cache.get(port, "db", "CLIENTES", notified::countDown)); // grade remontada
        });

        assertTrue(notified.await(3, TimeUnit.SECONDS), "algum pedido nunca foi avisado");
        assertEquals(1, loads.get(), "a tabela continua sendo lida uma vez so");
        assertNotNull(cache.get(port, "db", "clientes", null));
    }

    @Test
    void falhaMomentaneaNaoFicaGravadaParaASessaoInteira() throws Exception {
        TableMetadataCache cache = new TableMetadataCache();
        ConexaoAtivaPort port = port();
        fail.set(true);
        CountDownLatch done = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> cache.get(port, "db", "pedidos", done::countDown));
        assertTrue(done.await(3, TimeUnit.SECONDS));

        // logo depois da falha: devolve vazio (sem loop de novas tentativas)
        assertNotNull(cache.get(port, "db", "pedidos", null));
        assertEquals(1, loads.get());
        // depois do intervalo, tenta de novo (simulado limpando o cache)
        fail.set(false);
        cache.clear();
        CountDownLatch retried = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> assertNull(cache.get(port, "db", "pedidos", retried::countDown)));
        assertTrue(retried.await(3, TimeUnit.SECONDS));
        assertEquals(2, loads.get());
    }
}
