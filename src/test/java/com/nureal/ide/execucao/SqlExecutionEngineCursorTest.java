package com.nureal.ide.execucao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

import org.junit.jupiter.api.Test;

import com.nureal.ide.dialeto.ConnectionCapability.StreamingScope;
import com.nureal.ide.dialeto.DatabaseDialect;

/**
 * Paginacao sem contar o total antes ({@link SqlExecutionEngine.ResultCursor}):
 * leitura serializada, fechamento que espera a pagina em leitura, estado
 * "parcial", e a transacao de leitura do PostgreSQL (compartilhada pelos
 * SELECTs do lote e encerrada antes de qualquer escrita). Fakes JDBC via
 * {@link Proxy}, mesmo estilo de {@code SqlExecutionEngineTest}.
 */
class SqlExecutionEngineCursorTest {

	private final List<String> log = Collections.synchronizedList(new ArrayList<>());
	private final boolean[] autoCommit = { true };

	@Test
	void escritaDepoisDeSelectPaginadoRodaForaDaTransacaoDeLeitura() {
		List<QueryResult> results = SqlExecutionEngine.executeStatements(connection(), pgLikeDialect(),
				List.of("SELECT * FROM a", "UPDATE a SET x = 1"), () -> false, st -> { }, null, new ReentrantLock());

		int commit = log.indexOf("scope-commit");
		int update = indexOfPrefix("exec UPDATE");
		assertTrue(commit >= 0 && update > commit, "COMMIT da leitura antes do UPDATE: " + log);
		assertTrue(autoCommit[0], "UPDATE tem que rodar com autocommit");
		SqlExecutionEngine.ResultCursor cursor = results.get(0).cursor();
		assertTrue(cursor.exhausted);
		assertFalse(cursor.isComplete());
		assertTrue(cursor.incompleteReason().contains("instrução 2"), cursor.incompleteReason());
	}

	@Test
	void selectsDoMesmoLoteCompartilhamATransacaoAteOUltimoFechar() throws Exception {
		List<QueryResult> results = SqlExecutionEngine.executeStatements(connection(), pgLikeDialect(),
				List.of("SELECT * FROM a", "SELECT * FROM b"), () -> false, st -> { }, null, new ReentrantLock());

		results.get(0).cursor().close();
		assertFalse(log.contains("scope-commit"), "fechar o 1o cursor nao pode encerrar a transacao do 2o");
		assertEquals(10, results.get(1).cursor().fetch(10, null).size());

		results.get(1).cursor().close();
		assertTrue(log.contains("scope-commit"));
		assertTrue(autoCommit[0]);
	}

	@Test
	void erroNumSelectDoLoteEncerraATransacaoDeLeituraNaHora() {
		List<QueryResult> results = SqlExecutionEngine.executeStatements(connection(), pgLikeDialect(),
				List.of("SELECT * FROM a", "SELECT FAIL"), () -> false, st -> { }, null, new ReentrantLock());

		assertTrue(log.contains("scope-rollback"), log.toString());
		assertTrue(autoCommit[0]);
		assertNotNull(results.get(0).cursor().incompleteReason());
	}

	@Test
	void selectComTravaDeLinhaOuEscritaEmbutidaNaoEPaginadoEmTransacao() {
		assertTrue(SqlExecutionEngine.isStreamableRead("SELECT * FROM t", SqlStatementLabel.Kind.SELECT));
		assertFalse(SqlExecutionEngine.isStreamableRead("SELECT * FROM t FOR UPDATE", SqlStatementLabel.Kind.SELECT));
		assertFalse(SqlExecutionEngine.isStreamableRead("WITH d AS (DELETE FROM t RETURNING *) SELECT * FROM d",
				SqlStatementLabel.Kind.SELECT));
		assertFalse(SqlExecutionEngine.isStreamableRead("INSERT INTO t VALUES (1)", SqlStatementLabel.Kind.INSERT));
	}

	@Test
	void fetchAteOFimFechaOCursorComoCompleto() throws Exception {
		SqlExecutionEngine.ResultCursor cursor = cursor(resultSet(30, 0), null);
		AtomicInteger delivered = new AtomicInteger();

		cursor.fetch(1000, null, rows -> delivered.addAndGet(rows.size()));

		assertEquals(30, delivered.get());
		assertTrue(cursor.isComplete());
		assertTrue(cursor.exhausted);
		assertNull(cursor.incompleteReason());
		assertTrue(cursor.fetch(10, null).isEmpty(), "cursor fechado devolve vazio, sem erro");
	}

	@Test
	void pararPorCancelamentoNaoFechaOCursor() throws Exception {
		SqlExecutionEngine.ResultCursor cursor = cursor(resultSet(100, 0), null);
		AtomicInteger checks = new AtomicInteger();

		assertEquals(7, cursor.fetch(100, () -> checks.incrementAndGet() > 7).size());
		assertFalse(cursor.exhausted);
		assertEquals(93, cursor.fetch(1000, null).size());
		assertTrue(cursor.isComplete());
	}

	@Test
	void fecharDuranteUmaLeituraEsperaAPaginaTerminar() throws Exception {
		SqlExecutionEngine.ResultCursor cursor = cursor(resultSet(100, 5), new ReentrantLock(true));
		AtomicReference<Throwable> failure = new AtomicReference<>();
		Thread reader = new Thread(() -> {
			try {
				cursor.fetch(50, null);
			} catch (Throwable t) {
				failure.set(t);
			}
		});
		reader.start();
		Thread.sleep(30);

		cursor.abandon("aba fechada");
		reader.join();

		assertNull(failure.get(), "o ResultSet nao pode ser fechado por baixo da leitura");
		assertEquals("aba fechada", cursor.incompleteReason());
	}

	@Test
	void contagemDentroDeTransacaoUsaSavepointENaoAbortaALeitura() throws Exception {
		autoCommit[0] = false;
		assertEquals(Long.valueOf(1234L), SqlExecutionEngine.countRows(cursor(resultSet(5, 0), null), "SELECT * FROM a -- obs\n;"));
		assertTrue(log.contains("savepoint") && log.contains("release-savepoint"), log.toString());

		log.clear();
		SqlExecutionEngine.ResultCursor failing = cursor(resultSet(5, 0), null);
		assertThrows(SQLException.class, () -> SqlExecutionEngine.countRows(failing, "SELECT FAIL"));
		assertTrue(log.contains("rollback-savepoint"), log.toString());

		failing.close();
		assertNull(SqlExecutionEngine.countRows(failing, "SELECT 1"));
	}

	@Test
	void transacaoCompartilhadaSoTerminaQuandoOUltimoSaiEFalhaViraRollback() {
		List<String> finished = new ArrayList<>();
		SqlExecutionEngine.SharedReadScope scope = new SqlExecutionEngine.SharedReadScope(ok -> finished.add("" + ok));
		StreamingScope first = scope.retain();
		StreamingScope second = scope.retain();

		first.finish(true);
		first.finish(true); // repetido: nao conta duas vezes
		assertTrue(finished.isEmpty());
		second.finish(false);
		assertEquals(List.of("false"), finished);
	}

	@Test
	void clobViraStringNaHoraDaLeitura() throws Exception {
		Clob clob = (Clob) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Clob.class },
				(p, m, a) -> switch (m.getName()) {
				case "length" -> 5L;
				case "getSubString" -> "abcde";
				default -> null;
				});
		assertEquals("abcde", SqlExecutionEngine.materialize(clob));
	}

	// ---------- fakes ----------

	private int indexOfPrefix(String prefix) {
		for (int i = 0; i < log.size(); i++) {
			if (log.get(i).startsWith(prefix)) {
				return i;
			}
		}
		return -1;
	}

	private SqlExecutionEngine.ResultCursor cursor(ResultSet rs, ReentrantLock lock) {
		return new SqlExecutionEngine.ResultCursor(statement(connection()), rs, StreamingScope.NONE, 1, lock);
	}

	private <T> T proxy(Class<T> type, InvocationHandler handler) {
		return type.cast(Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { type }, handler));
	}

	private ResultSet resultSet(int rows, long delayPerRowMs) {
		int[] current = { 0 };
		boolean[] closed = { false };
		ResultSetMetaData md = proxy(ResultSetMetaData.class, (p, m, a) -> switch (m.getName()) {
		case "getColumnCount" -> 1;
		case "getColumnLabel", "getColumnName" -> "id";
		case "getColumnClassName" -> "java.lang.Integer";
		case "getTableName" -> "t";
		case "getSchemaName", "getCatalogName" -> "";
		case "getColumnTypeName" -> "INT";
		case "isNullable" -> 1;
		case "getPrecision", "getScale", "getColumnDisplaySize" -> 0;
		case "isAutoIncrement" -> false;
		default -> null;
		});
		return proxy(ResultSet.class, (p, m, a) -> switch (m.getName()) {
		case "next" -> {
			if (closed[0]) {
				throw new SQLException("ResultSet fechado no meio da leitura");
			}
			if (delayPerRowMs > 0) {
				Thread.sleep(delayPerRowMs);
			}
			yield ++current[0] <= rows;
		}
		case "getObject" -> current[0];
		case "getMetaData" -> md;
		case "close" -> {
			closed[0] = true;
			yield null;
		}
		case "hashCode" -> System.identityHashCode(p);
		case "equals" -> p == a[0];
		default -> null;
		});
	}

	/** SELECT devolve 250 linhas (mais que uma pagina: o cursor fica aberto); "FAIL" lanca. */
	private Connection connection() {
		return proxy(Connection.class, (p, m, a) -> switch (m.getName()) {
		case "createStatement" -> statement((Connection) p);
		case "getAutoCommit" -> autoCommit[0];
		case "setAutoCommit" -> {
			autoCommit[0] = (boolean) a[0];
			yield null;
		}
		case "rollback" -> {
			log.add(a == null ? "rollback" : "rollback-savepoint");
			yield null;
		}
		case "setSavepoint" -> {
			log.add("savepoint");
			yield proxy(Savepoint.class, (pp, mm, aa) -> null);
		}
		case "releaseSavepoint" -> {
			log.add("release-savepoint");
			yield null;
		}
		case "isValid" -> true;
		case "isClosed" -> false;
		case "hashCode" -> System.identityHashCode(p);
		case "equals" -> p == a[0];
		default -> null;
		});
	}

	private Statement statement(Connection conn) {
		ResultSet[] current = { null };
		return proxy(Statement.class, (p, m, a) -> switch (m.getName()) {
		case "execute" -> {
			String sql = (String) a[0];
			log.add("exec " + sql);
			if (sql.contains("FAIL")) {
				throw new SQLException("erro");
			}
			if (sql.startsWith("SELECT")) {
				current[0] = resultSet(250, 0);
				yield true;
			}
			yield false;
		}
		case "executeQuery" -> {
			if (((String) a[0]).contains("FAIL")) {
				throw new SQLException("contagem falhou");
			}
			boolean[] read = { false };
			yield proxy(ResultSet.class, (pp, mm, aa) -> switch (mm.getName()) {
			case "next" -> {
				boolean first = !read[0];
				read[0] = true;
				yield first;
			}
			case "getLong" -> 1234L;
			default -> null;
			});
		}
		case "getResultSet" -> current[0];
		case "getUpdateCount" -> 1;
		case "getConnection" -> conn;
		case "hashCode" -> System.identityHashCode(p);
		case "equals" -> p == a[0];
		default -> null;
		});
	}

	/** Dialeto que se comporta como o PostgreSQL em beginStreaming (autocommit off + COMMIT/ROLLBACK no fim). */
	private DatabaseDialect pgLikeDialect() {
		return proxy(DatabaseDialect.class, (p, m, a) -> {
			if ("beginStreaming".equals(m.getName())) {
				Connection c = (Connection) a[0];
				if (!c.getAutoCommit()) {
					return StreamingScope.NONE;
				}
				c.setAutoCommit(false);
				return (StreamingScope) ok -> {
					log.add(ok ? "scope-commit" : "scope-rollback");
					autoCommit[0] = true;
				};
			}
			if (m.isDefault()) {
				return InvocationHandler.invokeDefault(p, m, a);
			}
			return null;
		});
	}
}
