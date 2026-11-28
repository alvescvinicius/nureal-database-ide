package com.nureal.ide.conexao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

/**
 * Reconexao transparente dos terminais SQL (ver {@link ConnectionRetry} e
 * {@link TerminalSessions}): conexao que caiu por ociosidade deve ser
 * renovada sem o usuario ver erro, tentando algumas vezes antes de desistir,
 * e sem nunca repetir uma escrita que possa ja ter sido aplicada.
 * Fakes JDBC via {@link Proxy}, mesmo estilo de {@code SqlExecutionEngineTest}.
 */
class ConnectionRetryTest {

	// ---------- obtainWithRetry ----------

	@Test
	void obtainWithRetryDevolveNaPrimeiraTentativaSemEsperar() throws Exception {
		Connection ok = fakeConnection(true, null);
		List<Long> sleeps = new ArrayList<>();
		List<Integer> attempts = new ArrayList<>();

		Connection got = ConnectionRetry.obtainWithRetry(() -> ok, () -> false, attempts::add, sleeps::add);

		assertSame(ok, got);
		assertEquals(List.of(1), attempts);
		assertTrue(sleeps.isEmpty());
	}

	@Test
	void obtainWithRetryTentaDeNovoComEsperaCrescenteAteConseguir() throws Exception {
		Connection ok = fakeConnection(true, null);
		AtomicInteger calls = new AtomicInteger();
		List<Long> sleeps = new ArrayList<>();
		List<Integer> attempts = new ArrayList<>();

		Connection got = ConnectionRetry.obtainWithRetry(() -> {
			if (calls.incrementAndGet() < 3) {
				throw new SQLException("Communications link failure", "08S01");
			}
			return ok;
		}, () -> false, attempts::add, sleeps::add);

		assertSame(ok, got);
		assertEquals(List.of(1, 2, 3), attempts);
		assertEquals(List.of(1_000L, 2_000L), sleeps);
	}

	@Test
	void obtainWithRetryDescartaConexaoQueNaoRespondeETentaOutra() throws Exception {
		AtomicBoolean deadClosed = new AtomicBoolean();
		Connection dead = fakeConnection(false, deadClosed);
		Connection ok = fakeConnection(true, null);
		AtomicInteger calls = new AtomicInteger();

		Connection got = ConnectionRetry.obtainWithRetry(() -> calls.incrementAndGet() == 1 ? dead : ok,
				() -> false, a -> { }, ms -> { });

		assertSame(ok, got);
		assertTrue(deadClosed.get(), "conexao morta deve ser fechada antes de tentar outra");
	}

	@Test
	void obtainWithRetryDesisteAposMaxTentativasComMensagemAmigavel() {
		AtomicInteger calls = new AtomicInteger();
		SQLException last = new SQLException("Connection refused", "08001");

		SQLException ex = assertThrows(SQLException.class, () -> ConnectionRetry.obtainWithRetry(() -> {
			calls.incrementAndGet();
			throw last;
		}, () -> false, a -> { }, ms -> { }));

		assertEquals(ConnectionRetry.MAX_ATTEMPTS, calls.get());
		assertTrue(ex.getMessage().contains(ConnectionRetry.MAX_ATTEMPTS + " tentativas"));
		assertTrue(ex.getMessage().contains("Connection refused"));
		assertSame(last, ex.getCause());
	}

	@Test
	void obtainWithRetryParaSeCancelado() {
		AtomicInteger calls = new AtomicInteger();

		assertThrows(SQLException.class, () -> ConnectionRetry.obtainWithRetry(() -> {
			calls.incrementAndGet();
			return fakeConnection(true, null);
		}, () -> true, a -> { }, ms -> { }));

		assertEquals(0, calls.get());
	}

	// ---------- regras ----------

	@Test
	void soLeiturasSaoRepetidasAutomaticamente() {
		assertTrue(ConnectionRetry.isSafeToRetry("SELECT * FROM t"));
		assertTrue(ConnectionRetry.isSafeToRetry("  select 1"));
		assertTrue(ConnectionRetry.isSafeToRetry("-- comentario\nSELECT 1"));
		assertTrue(ConnectionRetry.isSafeToRetry("/* x */ show tables"));
		assertTrue(ConnectionRetry.isSafeToRetry("EXPLAIN SELECT 1"));
		assertTrue(ConnectionRetry.isSafeToRetry("desc clientes"));

		assertFalse(ConnectionRetry.isSafeToRetry("INSERT INTO t VALUES (1)"));
		assertFalse(ConnectionRetry.isSafeToRetry("UPDATE t SET a = 1"));
		assertFalse(ConnectionRetry.isSafeToRetry("DELETE FROM t"));
		assertFalse(ConnectionRetry.isSafeToRetry("CREATE TABLE t (id int)"));
		assertFalse(ConnectionRetry.isSafeToRetry("WITH x AS (DELETE FROM t RETURNING *) SELECT * FROM x"));
		assertFalse(ConnectionRetry.isSafeToRetry("selection_proc()"));
		assertFalse(ConnectionRetry.isSafeToRetry(null));
	}

	@Test
	void validaSoConexoesParadasHaAlgumTempo() {
		assertFalse(ConnectionRetry.needsValidation(0));
		assertFalse(ConnectionRetry.needsValidation(ConnectionRetry.VALIDATION_IDLE_THRESHOLD_MS - 1));
		assertTrue(ConnectionRetry.needsValidation(ConnectionRetry.VALIDATION_IDLE_THRESHOLD_MS));
		assertTrue(ConnectionRetry.needsValidation(Long.MAX_VALUE));
	}

	@Test
	void isConnectionLostDetectaConexaoQueNaoRespondeAoPing() {
		assertFalse(ConnectionRetry.isConnectionLost(fakeConnection(true, null)));
		assertTrue(ConnectionRetry.isConnectionLost(fakeConnection(false, null)));
		assertTrue(ConnectionRetry.isConnectionLost(null));
	}

	// ---------- fakes ----------

	/** Conexao cujo {@code isValid} devolve {@code valid}; marca {@code closedFlag} ao fechar. */
	private static Connection fakeConnection(boolean valid, AtomicBoolean closedFlag) {
		AtomicBoolean closed = closedFlag != null ? closedFlag : new AtomicBoolean();
		return (Connection) Proxy.newProxyInstance(ConnectionRetryTest.class.getClassLoader(),
				new Class<?>[] { Connection.class }, (proxy, method, args) -> switch (method.getName()) {
				case "isValid" -> valid && !closed.get();
				case "isClosed" -> closed.get();
				case "close" -> {
					closed.set(true);
					yield null;
				}
				case "hashCode" -> System.identityHashCode(proxy);
				case "equals" -> proxy == args[0];
				case "toString" -> "fakeConnection(valid=" + valid + ")";
				default -> null;
				});
	}
}
