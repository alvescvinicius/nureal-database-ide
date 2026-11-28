package com.nureal.ide.execucao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

/**
 * Queda de conexao no meio de um lote (ver
 * {@link SqlExecutionEngine#executeStatements(Connection, com.nureal.ide.dialeto.DatabaseDialect, List, java.util.function.Supplier, java.util.function.Consumer, SqlExecutionEngine.ConnectionRecovery)}):
 * a conexao e trocada; so uma LEITURA e reenviada; uma escrita vira aviso
 * para o usuario conferir; erro comum com a conexao viva nunca reconecta.
 * Fakes JDBC via {@link Proxy}, mesmo estilo de {@code SqlExecutionEngineTest}.
 */
class SqlExecutionEngineReconnectTest {

	@Test
	void selectQueFalhaPorQuedaDeConexaoEReenviadoNaConexaoNova() {
		AtomicInteger reconnects = new AtomicInteger();
		List<QueryResult> results = SqlExecutionEngine.executeStatements(connectionFailingOnExecute(false), null,
				List.of("SELECT * FROM clientes"), () -> false, st -> { }, () -> {
					reconnects.incrementAndGet();
					return workingConnection();
				});

		assertEquals(1, reconnects.get());
		assertEquals(1, results.size());
		assertFalse(results.get(0).error(), results.get(0).message());
	}

	@Test
	void semRecuperacaoQuedaDeConexaoContinuaVirandoAbaDeErro() {
		List<QueryResult> results = SqlExecutionEngine.executeStatements(connectionFailingOnExecute(false),
				List.of("SELECT * FROM clientes"), () -> false, st -> { });

		assertEquals(1, results.size());
		assertTrue(results.get(0).error());
	}

	@Test
	void escritaQueFalhaPorQuedaDeConexaoNaoEReenviadaEAvisaOUsuario() {
		AtomicInteger executedOnFresh = new AtomicInteger();
		List<QueryResult> results = SqlExecutionEngine.executeStatements(connectionFailingOnExecute(false), null,
				List.of("UPDATE clientes SET ativo = 1"), () -> false, st -> { },
				() -> countingConnection(executedOnFresh));

		assertEquals(0, executedOnFresh.get(), "a escrita nao pode ser reenviada");
		assertEquals(1, results.size());
		assertTrue(results.get(0).message().contains("pode ou nao ter sido aplicada"), results.get(0).message());
	}

	@Test
	void erroDeSintaxeComConexaoVivaNaoReconecta() {
		AtomicInteger reconnects = new AtomicInteger();
		List<QueryResult> results = SqlExecutionEngine.executeStatements(connectionFailingOnExecute(true), null,
				List.of("SELEC * FROM clientes"), () -> false, st -> { }, () -> {
					reconnects.incrementAndGet();
					return workingConnection();
				});

		assertEquals(0, reconnects.get());
		assertEquals(1, results.size());
		assertTrue(results.get(0).error());
	}

	// ---------- fakes ----------

	/** Conexao em que toda instrucao falha; {@code alive} decide se ela continua respondendo ao ping. */
	private static Connection connectionFailingOnExecute(boolean alive) {
		Statement st = (Statement) Proxy.newProxyInstance(SqlExecutionEngineReconnectTest.class.getClassLoader(),
				new Class<?>[] { Statement.class }, (proxy, method, args) -> switch (method.getName()) {
				case "execute" -> throw alive ? new SQLException("You have an error in your SQL syntax", "42000")
						: new SQLException("Communications link failure", "08S01");
				case "hashCode" -> System.identityHashCode(proxy);
				case "equals" -> proxy == args[0];
				default -> null;
				});
		return connectionWith(st, alive);
	}

	/** Conexao saudavel: toda instrucao "roda" sem devolver linhas. */
	private static Connection workingConnection() {
		return countingConnection(new AtomicInteger());
	}

	private static Connection countingConnection(AtomicInteger executed) {
		Statement st = (Statement) Proxy.newProxyInstance(SqlExecutionEngineReconnectTest.class.getClassLoader(),
				new Class<?>[] { Statement.class }, (proxy, method, args) -> switch (method.getName()) {
				case "execute" -> {
					executed.incrementAndGet();
					yield false;
				}
				case "getUpdateCount" -> 0;
				case "hashCode" -> System.identityHashCode(proxy);
				case "equals" -> proxy == args[0];
				default -> null;
				});
		return connectionWith(st, true);
	}

	private static Connection connectionWith(Statement st, boolean alive) {
		return (Connection) Proxy.newProxyInstance(SqlExecutionEngineReconnectTest.class.getClassLoader(),
				new Class<?>[] { Connection.class }, (proxy, method, args) -> switch (method.getName()) {
				case "createStatement" -> st;
				case "isValid" -> alive;
				case "isClosed" -> !alive;
				case "hashCode" -> System.identityHashCode(proxy);
				case "equals" -> proxy == args[0];
				default -> null;
				});
	}
}
