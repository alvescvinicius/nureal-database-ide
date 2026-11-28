package com.nureal.ide.resultados.edicao;

import com.nureal.ide.resultados.grade.ResultTableModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Vector;

import org.junit.jupiter.api.Test;

import com.nureal.ide.dialeto.DatabaseDialect;
import com.nureal.ide.dialeto.mysql.MySqlDialect;

/**
 * Testes de caracterizacao do motor de persistencia de edicoes de grade,
 * escritos ANTES de qualquer nova extracao — {@link SqlGridPersistenceEngine} foi
 * extraida de {@link GridEditController} sem mudanca de comportamento, e
 * estes testes fixam esse comportamento usando fakes de {@link Connection}/
 * {@link PreparedStatement}/{@link ResultSet} via {@link Proxy}, sem
 * depender de um MySQL real.
 */
class SqlGridPersistenceEngineTest {

	private final DatabaseDialect dialect = new MySqlDialect();

	@Test
	void insereLinhaNovaEDevolveChaveGeradaQuandoPkNaoFoiPreenchidaPeloUsuario() throws Exception {
		ResultTableModel model = model("id", "nome");
		model.addRow(new Object[] { null, "Ana" });
		EditableTarget target = new EditableTarget("clientes", List.of(0), List.of(0, 1));

		List<String> executedSql = new ArrayList<>();
		Connection conn = fakeConnection(executedSql, new LinkedHashMap<>(), 42, false);

		SqlGridPersistenceEngine.Resultado r = SqlGridPersistenceEngine.apply(conn, dialect, target, model,
				Set.of(), Set.of(0), Map.of(), new HashMap<>());

		assertEquals(1, r.inserted());
		assertEquals(0, r.updated());
		assertEquals(0, r.deleted());
		assertEquals(Map.of(0, 42), r.generatedKeys());
		assertEquals(1, executedSql.size());
		assertTrue(executedSql.get(0).startsWith("INSERT INTO `clientes` (`nome`)"),
				"a PK vazia nao deveria entrar na lista de colunas do INSERT: " + executedSql.get(0));
	}

	@Test
	void naoBuscaChaveGeradaQuandoUsuarioJaPreencheuAPk() throws Exception {
		ResultTableModel model = model("id", "nome");
		model.addRow(new Object[] { 99, "Bia" });
		EditableTarget target = new EditableTarget("clientes", List.of(0), List.of(0, 1));

		Connection conn = fakeConnection(new ArrayList<>(), new LinkedHashMap<>(), 999, false);

		SqlGridPersistenceEngine.Resultado r = SqlGridPersistenceEngine.apply(conn, dialect, target, model,
				Set.of(), Set.of(0), Map.of(), new HashMap<>());

		assertEquals(1, r.inserted());
		assertTrue(r.generatedKeys().isEmpty(),
				"PK ja preenchida pelo usuario nao deveria gerar entrada em generatedKeys()");
	}

	@Test
	void gravacaoQualificaPeloEsquemaDeOrigemDosDados() throws Exception {
		// Os dados vieram de app_prod: mesmo que o esquema ativo agora seja
		// outro, o DELETE tem de ir para app_prod.clientes.
		ResultTableModel model = model("id", "nome");
		model.addRow(new Object[] { 7, "Bia" });
		EditableTarget target = new EditableTarget("app_prod", "clientes", List.of(0), List.of(0, 1));
		Map<Integer, Object[]> originalRow = new HashMap<>();
		originalRow.put(0, new Object[] { 7, "Bia" });
		List<String> executedSql = new ArrayList<>();
		Connection conn = fakeConnection(executedSql, new LinkedHashMap<>(), null, false);

		SqlGridPersistenceEngine.apply(conn, dialect, target, model, Set.of(0), Set.of(), Map.of(), originalRow);

		assertEquals("DELETE FROM `app_prod`.`clientes` WHERE `id` = ?", executedSql.get(0));
	}

	@Test
	void excluiLinhaExistenteUsandoValorOriginalDaPkComoAncoraDoWhere() throws Exception {
		ResultTableModel model = model("id", "nome");
		model.addRow(new Object[] { 7, "Bia" });
		EditableTarget target = new EditableTarget("clientes", List.of(0), List.of(0, 1));
		Map<Integer, Object[]> originalRow = new HashMap<>();
		originalRow.put(0, new Object[] { 7, "Bia" });

		List<String> executedSql = new ArrayList<>();
		Map<Integer, Object> boundParams = new LinkedHashMap<>();
		Connection conn = fakeConnection(executedSql, boundParams, null, false);

		SqlGridPersistenceEngine.Resultado r = SqlGridPersistenceEngine.apply(conn, dialect, target, model,
				Set.of(0), Set.of(), Map.of(), originalRow);

		assertEquals(0, r.inserted());
		assertEquals(0, r.updated());
		assertEquals(1, r.deleted());
		assertEquals("DELETE FROM `clientes` WHERE `id` = ?", executedSql.get(0));
		assertEquals(7, boundParams.get(1));
	}

	@Test
	void erroDuranteAExecucaoDesfazATransacaoInteiraERelancaAExcecao() {
		ResultTableModel model = model("id", "nome");
		model.addRow(new Object[] { 1, "Carla" });
		EditableTarget target = new EditableTarget("clientes", List.of(0), List.of(0, 1));
		Map<Integer, Object[]> originalRow = new HashMap<>();
		originalRow.put(0, new Object[] { 1, "Carla" });
		Map<Integer, Set<Integer>> dirty = Map.of(0, Set.of(1));

		List<Boolean> rolledBack = new ArrayList<>();
		Connection conn = fakeConnection(new ArrayList<>(), new LinkedHashMap<>(), null, true, rolledBack);

		assertThrows(SQLException.class, () -> SqlGridPersistenceEngine.apply(conn, dialect, target, model,
				Set.of(), Set.of(), dirty, originalRow));

		assertEquals(List.of(true), rolledBack);
	}

	// ---------- fixtures ----------

	@Test
	void scriptGeraUpdateComValoresEditadosEWherePelaPkOriginal() {
		ResultTableModel model = model("id", "nome", "obs", "criado");
		model.addRow(new Object[] { 7, "Ana d'Arc", null, java.sql.Timestamp.valueOf("2026-11-28 15:04:05") });
		model.addRow(new Object[] { 8, "Bia", "x", null });
		model.addRow(new Object[] { null, "Caio", "c:\\temp", null });
		EditableTarget target = new EditableTarget("app_prod", "clientes", List.of(0), List.of(0, 1, 2, 3));
		Map<Integer, Object[]> originalRow = new HashMap<>();
		// a PK da linha 0 foi editada de 6 para 7: o WHERE usa a ORIGINAL (6)
		originalRow.put(0, new Object[] { 6, "Ana", "y", null });
		Map<Integer, Set<Integer>> dirty = new HashMap<>();
		dirty.put(0, new java.util.LinkedHashSet<>(List.of(3, 1, 0, 2)));

		List<String> script = SqlGridPersistenceEngine.script(dialect, target, model, Set.of(1), Set.of(2), dirty,
				originalRow);

		assertEquals(List.of(
				"DELETE FROM `app_prod`.`clientes` WHERE `id` = 8;",
				"UPDATE `app_prod`.`clientes` SET `id` = 7, `nome` = 'Ana d''Arc', `obs` = NULL, "
						+ "`criado` = '2026-11-28 15:04:05' WHERE `id` = 6;",
				"INSERT INTO `app_prod`.`clientes` (`nome`, `obs`) VALUES ('Caio', 'c:\\\\temp');"), script);
		assertTrue(originalRow.size() == 1, "gerar o script nao pode alterar o estado da edicao");
	}

	@Test
	void literaisPorTipo() {
		assertEquals("NULL", SqlLiteral.of(null, dialect));
		assertEquals("12.50", SqlLiteral.of(new java.math.BigDecimal("12.50"), dialect));
		assertEquals("0.0000001", SqlLiteral.of(new java.math.BigDecimal("1E-7"), dialect));
		assertEquals("TRUE", SqlLiteral.of(Boolean.TRUE, dialect));
		assertEquals("X'0AFF'", SqlLiteral.of(new byte[] { 0x0A, (byte) 0xFF }, dialect));
		assertEquals("'2026-11-28'", SqlLiteral.of(java.sql.Date.valueOf("2026-11-28"), dialect));
		assertEquals("'2026-11-28 10:00:00.5'",
				SqlLiteral.of(java.sql.Timestamp.valueOf("2026-11-28 10:00:00.5"), dialect));
		// MySQL: barra invertida escapada (modo padrao do servidor)
		assertEquals("'a\\\\b'", SqlLiteral.of("a\\b", dialect));
	}

	private static ResultTableModel model(String... columnNames) {
		Vector<String> names = new Vector<>(Arrays.asList(columnNames));
		Class<?>[] types = new Class<?>[columnNames.length];
		Arrays.fill(types, Object.class);
		String[] sourceTables = new String[columnNames.length];
		String[] realColumnNames = columnNames.clone();
		String[] sqlTypeNames = new String[columnNames.length];
		return new ResultTableModel(names, types, sourceTables, realColumnNames, sqlTypeNames);
	}

	// ---------- fakes minimos via Proxy (sem depender de banco real) ----------

	private Connection fakeConnection(List<String> executedSql, Map<Integer, Object> boundParams,
			Integer generatedKey, boolean failExecuteUpdate) {
		return fakeConnection(executedSql, boundParams, generatedKey, failExecuteUpdate, new ArrayList<>());
	}

	private Connection fakeConnection(List<String> executedSql, Map<Integer, Object> boundParams,
			Integer generatedKey, boolean failExecuteUpdate, List<Boolean> rolledBack) {
		boolean[] autoCommit = { true };
		InvocationHandler handler = (proxy, method, args) -> {
			switch (method.getName()) {
			case "getAutoCommit":
				return autoCommit[0];
			case "setAutoCommit":
				autoCommit[0] = (boolean) args[0];
				return null;
			case "commit":
				return null;
			case "rollback":
				rolledBack.add(true);
				return null;
			case "prepareStatement":
				executedSql.add((String) args[0]);
				return fakePreparedStatement(boundParams, generatedKey, failExecuteUpdate);
			default:
				throw new UnsupportedOperationException(method.getName() + " nao usado por este fake");
			}
		};
		return (Connection) Proxy.newProxyInstance(SqlGridPersistenceEngineTest.class.getClassLoader(),
				new Class<?>[] { Connection.class }, handler);
	}

	private PreparedStatement fakePreparedStatement(Map<Integer, Object> boundParams, Integer generatedKey,
			boolean failExecuteUpdate) {
		InvocationHandler handler = (proxy, method, args) -> {
			switch (method.getName()) {
			case "setObject":
				boundParams.put((Integer) args[0], args[1]);
				return null;
			case "executeUpdate":
				if (failExecuteUpdate) {
					throw new SQLException("falha simulada no executeUpdate");
				}
				return 1;
			case "getGeneratedKeys":
				return fakeGeneratedKeysResultSet(generatedKey);
			case "close":
				return null;
			default:
				throw new UnsupportedOperationException(method.getName() + " nao usado por este fake");
			}
		};
		return (PreparedStatement) Proxy.newProxyInstance(SqlGridPersistenceEngineTest.class.getClassLoader(),
				new Class<?>[] { PreparedStatement.class }, handler);
	}

	private ResultSet fakeGeneratedKeysResultSet(Integer generatedKey) {
		boolean[] consumed = { false };
		InvocationHandler handler = (proxy, method, args) -> {
			switch (method.getName()) {
			case "next":
				if (generatedKey == null || consumed[0]) {
					return false;
				}
				consumed[0] = true;
				return true;
			case "getObject":
				return generatedKey;
			case "close":
				return null;
			default:
				throw new UnsupportedOperationException(method.getName() + " nao usado por este fake");
			}
		};
		return (ResultSet) Proxy.newProxyInstance(SqlGridPersistenceEngineTest.class.getClassLoader(),
				new Class<?>[] { ResultSet.class }, handler);
	}
}
