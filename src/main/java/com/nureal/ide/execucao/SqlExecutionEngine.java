package com.nureal.ide.execucao;

import com.nureal.ide.resultados.grade.ResultTableModel;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;
import java.util.function.Consumer;
import java.util.function.Supplier;


import com.nureal.ide.compartilhado.log.AppLogger;
import com.nureal.ide.conexao.ConnectionRetry;
import com.nureal.ide.dialeto.DatabaseDialect;
import com.nureal.ide.dialeto.ConnectionCapability.StreamingScope;

/**
 * Motor de execucao de um lote de instrucoes SQL contra uma conexao JDBC:
 * roda cada instrucao em sequencia, para na primeira que der erro, e monta o
 * {@link QueryResult} de cada uma (grade paginada ou contagem de linhas
 * afetadas). Tambem concentra o mapeamento JDBC -&gt; {@link ResultTableModel}
 * (cabecalhos, tipos, metadados de coluna) e a paginacao sob demanda via
 * {@link ResultCursor}.
 *
 * <p>Extraido de {@code MainWindow}: era o unico
 * trecho da janela principal que falava JDBC cru diretamente. Nenhuma
 * mudanca de comportamento em relacao ao codigo original — apenas
 * isolamento numa classe propria, sem estado de instancia, para poder ser
 * testado e reaproveitado sem depender de {@code MainWindow}.
 */
public final class SqlExecutionEngine {

	public static final int PAGE_SIZE = 200;

	private SqlExecutionEngine() {
	}

	/**
	 * Roda cada instrucao em sequencia (chamado a partir da thread de fundo de
	 * um {@code SwingWorker}) — para na primeira que der erro. {@code
	 * onStatementChange} e chamado com o {@link Statement} recem-criado antes
	 * de executa-lo (permite cancelamento — ver
	 * {@code ResultsAreaController#cancelExecution}) e de novo com
	 * {@code null} assim que a instrucao termina ou falha.
	 * <p>
	 * Cada instrucao que devolve um {@link java.sql.ResultSet} (SELECT e
	 * afins) ganha sua PROPRIA aba de resultado, como sempre. Ja instrucoes
	 * SEM resultado tabular (DDL/DML — CREATE/INSERT/UPDATE/DELETE/etc.) sao
	 * acumuladas e viram UMA UNICA aba combinada no final, em vez de uma aba
	 * por instrucao — pedido explicito do usuario ("ddls ao serem executadas
	 * nao abrem um terminal por instrucao... apenas os selects que abrem um
	 * resultado por instrucao"). O criterio e o que o driver JDBC devolveu de
	 * verdade ({@code Statement#execute} -&gt; tem ResultSet ou nao), nao um
	 * palpite sobre o texto da instrucao (ver {@link SqlStatementLabel}, que
	 * so serve pro TITULO/icone) — mais confiavel pra casos como
	 * {@code CALL} de uma procedure que devolve linhas.
	 */
	public static List<QueryResult> executeStatements(Connection conn, List<String> statements,
			Supplier<Boolean> isCancelled, Consumer<Statement> onStatementChange) {
		return executeStatements(conn, null, statements, isCancelled, onStatementChange, null);
	}

	/**
	 * Troca a conexao de um terminal que caiu NO MEIO de uma instrucao por
	 * uma nova (ja no esquema da aba) — ver {@code TerminalSessions#reconnect}.
	 */
	@FunctionalInterface
	public interface ConnectionRecovery {
		Connection reconnect() throws SQLException;
	}

	/** Codigo do MySQL para "este comando nao e suportado no protocolo de prepared statement" (cursor no servidor). */
	private static final int MYSQL_ER_UNSUPPORTED_PS = 1295;

	/**
	 * Igual a {@link #executeStatements(Connection, List, Supplier, Consumer)},
	 * com leitura em lotes de verdade (via {@code dialect}) e recuperacao de
	 * queda de conexao (via {@code recovery}, opcional).
	 * <p>
	 * Se a conexao cair durante a instrucao N: as instrucoes 1..N-1 ja
	 * rodaram e NUNCA sao repetidas; a conexao e trocada por uma nova; a
	 * instrucao N e reenviada sozinha apenas se for uma leitura (ver
	 * {@link ConnectionRetry#isSafeToRetry}) — uma escrita pode ter sido aplicada antes da
	 * queda, entao o usuario recebe o aviso para conferir, e a execucao para
	 * ali. A queda de uma conexao OCIOSA (o caso comum em rede corporativa)
	 * nem chega aqui: e tratada antes de enviar, em
	 * {@code TerminalSessions#acquire}.
	 */
	public static List<QueryResult> executeStatements(Connection initialConn, DatabaseDialect dialect, List<String> statements,
			Supplier<Boolean> isCancelled, Consumer<Statement> onStatementChange, ConnectionRecovery recovery) {
		Connection conn = initialConn;
		List<QueryResult> results = new ArrayList<>();
		List<String> combinedLines = new ArrayList<>();
		StringBuilder combinedSql = new StringBuilder();
		long combinedExecMs = 0L;
		boolean combinedError = false;
		outer:
		for (int i = 0; i < statements.size(); i++) {
			if (isCancelled.get()) {
				break;
			}
			String sql = statements.get(i);
			int n = i + 1;
			// Kind calculado ANTES de rodar (so olha o texto): usado no
			// titulo de sucesso/erro e para decidir se a instrucao e uma
			// leitura que vale a pena ler em lotes.
			SqlStatementLabel.Kind kind = SqlStatementLabel.kindOf(sql);
			boolean useCursor = kind == SqlStatementLabel.Kind.SELECT;
			boolean retriedAfterReconnect = false;
			while (true) {
				long t0 = System.nanoTime();
				Statement st = null;
				StreamingScope scope = StreamingScope.NONE;
				try {
					if (useCursor && dialect != null) {
						scope = dialect.beginStreaming(conn);
					}
					st = conn.createStatement();
					if (useCursor) {
						// Cursor/lotes no servidor: so para leituras — DDL e
						// comandos administrativos nao passam pelo protocolo de
						// cursor do MySQL.
						st.setFetchSize(PAGE_SIZE);
					}
					onStatementChange.accept(st);
					boolean hasResultSet = st.execute(sql);
					long execMs = (System.nanoTime() - t0) / 1_000_000L;
					if (hasResultSet) {
						results.add(buildGridResult(st, sql, n, kind, execMs, scope));
					} else {
						int updated = st.getUpdateCount();
						st.close();
						scope.finish(true);
						combinedExecMs += execMs;
						appendCombinedLine(combinedSql, combinedLines, n, sql, kind,
								updated + " linha(s) afetada(s)");
					}
					break;
				} catch (SQLException ex) {
					closeQuietly(st);
					scope.finish(false);
					long execMs = (System.nanoTime() - t0) / 1_000_000L;
					if (useCursor && ex.getErrorCode() == MYSQL_ER_UNSUPPORTED_PS) {
						// Leitura que o MySQL nao aceita via cursor no servidor:
						// roda de novo do jeito tradicional (nada foi executado).
						useCursor = false;
						continue;
					}
					String message = "Erro: " + ex.getMessage();
					if (recovery != null && !isCancelled.get() && ConnectionRetry.isConnectionLost(conn)) {
						try {
							conn = recovery.reconnect();
						} catch (SQLException reconnectEx) {
							message += "\nA conexao caiu e nao foi possivel reconectar: " + reconnectEx.getMessage();
							recordError(results, combinedLines, combinedSql, sql, n, kind, message, execMs);
							combinedError |= kind != SqlStatementLabel.Kind.SELECT;
							combinedExecMs += (kind != SqlStatementLabel.Kind.SELECT) ? execMs : 0;
							break outer;
						}
						if (!retriedAfterReconnect && ConnectionRetry.isSafeToRetry(sql)) {
							retriedAfterReconnect = true;
							continue;
						}
						message = "A conexao caiu durante esta instrucao e ja foi restabelecida.\n"
								+ "Ela pode ou nao ter sido aplicada no banco — confira antes de executar de novo.\n"
								+ "(" + ex.getMessage() + ")";
					}
					recordError(results, combinedLines, combinedSql, sql, n, kind, message, execMs);
					if (kind != SqlStatementLabel.Kind.SELECT) {
						combinedExecMs += execMs;
						combinedError = true;
					}
					break outer;
				} finally {
					onStatementChange.accept(null);
				}
			}
		}
		if (!combinedLines.isEmpty()) {
			String title = combinedError ? "Comandos (com erro)" : "Comandos (" + combinedLines.size() + ")";
			String message = String.join("\n", combinedLines);
			results.add(QueryResult.message(title, combinedSql.toString(), message, combinedError, combinedExecMs));
		}
		return results;
	}

	/**
	 * Registra a falha da instrucao {@code n}: um SELECT que falhou ganha aba
	 * PROPRIA (e o que o usuario esperava ver como resultado desta
	 * instrucao); DDL/DML entra no resumo combinado de comandos.
	 */
	private static void recordError(List<QueryResult> results, List<String> combinedLines, StringBuilder combinedSql,
			String sql, int n, SqlStatementLabel.Kind kind, String message, long execMs) {
		if (kind == SqlStatementLabel.Kind.SELECT) {
			String title = SqlStatementLabel.title(sql, kind, "Erro " + n);
			results.add(QueryResult.message(title, sql, message, true, execMs));
		} else {
			appendCombinedLine(combinedSql, combinedLines, n, sql, kind, message);
		}
	}

	private static void closeQuietly(Statement st) {
		if (st != null) {
			try {
				st.close();
			} catch (SQLException ignore) {
				// ignora
			}
		}
	}

	/** Acumula UMA linha do resumo combinado de DDL/DML — ver {@link #executeStatements}. */
	private static void appendCombinedLine(StringBuilder combinedSql, List<String> combinedLines, int n, String sql,
			SqlStatementLabel.Kind kind, String outcome) {
		if (combinedSql.length() > 0) {
			combinedSql.append(";\n");
		}
		combinedSql.append(sql);
		String label = SqlStatementLabel.title(sql, kind, kind.name());
		combinedLines.add(n + ". " + label + " — " + outcome);
	}

	/** Monta o {@link QueryResult} de grade de UMA instrucao que devolveu {@link java.sql.ResultSet} (ver {@link #executeStatements}). */
	private static QueryResult buildGridResult(Statement st, String sql, int n, SqlStatementLabel.Kind kind, long execMs,
			StreamingScope scope) throws SQLException {
		ResultSet rs = st.getResultSet();
		// try/catch explicito (nao so confiar no fechamento em cascata
		// de rs quando o CHAMADOR fecha st no catch dele, ver
		// #executeStatements): se createModel/appendPage lancar no meio
		// da leitura, rs nunca era fechado por ESTE metodo — funcionava
		// na pratica com drivers JDBC que fecham ResultSets abertos ao
		// fechar o Statement pai (MySQL Connector/J faz isso), mas nao e
		// garantido pela API, e nenhum ResultCursor seria criado pra
		// rastrear esse rs em openCursors — achado numa auditoria
		// pedida pelo usuario.
		try {
			ResultTableModel model = createModel(rs);
			long t1 = System.nanoTime();
			int read = appendPage(model, rs, PAGE_SIZE);
			long fetchMs = (System.nanoTime() - t1) / 1_000_000L;
			boolean hasMore = read == PAGE_SIZE;
			ResultCursor cursor = null;
			if (hasMore) {
				cursor = new ResultCursor(st, rs, scope);
			} else {
				rs.close();
				st.close();
				scope.finish(true);
			}
			String title = SqlStatementLabel.title(sql, kind, "Resultado " + n);
			return QueryResult.grid(title, sql, model, execMs, fetchMs, cursor);
		} catch (SQLException | RuntimeException ex) {
			try {
				rs.close();
			} catch (SQLException ignore) {
				// ignora
			}
			throw ex;
		}
	}

	/**
	 * Cria o modelo (cabecalhos + tipos + origem real + tipo SQL de cada coluna)
	 * para uma consulta. Visibilidade de pacote: reaproveitado por
	 * {@link FkInspectorWindow} para montar a grade do Inspetor Flutuante de FK
	 * com o MESMO caminho usado pelas abas de resultado normais.
	 */
	public static ResultTableModel createModel(ResultSet rs) throws SQLException {
		ResultSetMetaData md = rs.getMetaData();
		int cols = md.getColumnCount();
		Vector<String> names = new Vector<>();
		Class<?>[] types = new Class<?>[cols];
		String[] sourceTables = new String[cols];
		String[] sourceSchemas = new String[cols];
		String[] realColumnNames = new String[cols];
		String[] sqlTypeNames = new String[cols];
		ResultTableModel.ColumnJdbcMeta[] jdbcMeta = new ResultTableModel.ColumnJdbcMeta[cols];
		for (int i = 1; i <= cols; i++) {
			names.add(md.getColumnLabel(i));
			types[i - 1] = resolveColumnClass(md, i);
			// Tabela/coluna "reais" de origem (quando o driver informa) — usadas
			// so para casar a coluna do resultado com FKs do schema (indicador
			// no cabecalho). Podem vir vazias para expressoes/funcoes/JOINs
			// complexos; nesse caso simplesmente nao mostramos o indicador.
			try {
				sourceTables[i - 1] = md.getTableName(i);
				realColumnNames[i - 1] = md.getColumnName(i);
			} catch (SQLException ignore) {
				sourceTables[i - 1] = null;
				realColumnNames[i - 1] = null;
			}
			sourceSchemas[i - 1] = sourceSchemaOf(md, i);
			// Nome do tipo SQL real (ex.: "VARCHAR", "BIGINT", "JSON", "TIMESTAMP")
			// — usado pelo RendererFactory para colorir/alinhar por tipo.
			try {
				sqlTypeNames[i - 1] = md.getColumnTypeName(i);
			} catch (SQLException ignore) {
				sqlTypeNames[i - 1] = null;
			}
			jdbcMeta[i - 1] = readJdbcMeta(md, i);
		}
		ResultTableModel model = new ResultTableModel(names, types, sourceTables, realColumnNames, sqlTypeNames, jdbcMeta);
		model.setSourceSchemas(sourceSchemas);
		try {
			model.setOriginSchema(currentSchemaOf(rs.getStatement() != null ? rs.getStatement().getConnection() : null));
		} catch (SQLException ignore) {
			// sem esquema de origem: quem usa cai no esquema ativo
		}
		return model;
	}

	/** Esquema (Postgres) ou banco (MySQL) da tabela de origem da coluna, se o driver informar. */
	private static String sourceSchemaOf(java.sql.ResultSetMetaData md, int column) {
		try {
			String schema = md.getSchemaName(column);
			if (schema != null && !schema.isBlank()) {
				return schema;
			}
			String catalog = md.getCatalogName(column);
			return (catalog != null && !catalog.isBlank()) ? catalog : null;
		} catch (SQLException | RuntimeException ex) {
			return null;
		}
	}

	/** Esquema corrente da sessao: {@code getSchema} (Postgres) ou {@code getCatalog} (MySQL, ex.: depois de USE). */
	static String currentSchemaOf(Connection conn) {
		if (conn == null) {
			return null;
		}
		try {
			String schema = conn.getSchema();
			if (schema != null && !schema.isBlank()) {
				return schema;
			}
		} catch (SQLException | RuntimeException | AbstractMethodError ignore) {
			// driver antigo sem getSchema
		}
		try {
			String catalog = conn.getCatalog();
			return (catalog != null && !catalog.isBlank()) ? catalog : null;
		} catch (SQLException | RuntimeException ignore) {
			return null;
		}
	}

	/**
	 * Le os metadados de coluna que o driver ja entrega junto com o
	 * ResultSetMetaData (sem nenhuma consulta extra ao banco): nulabilidade,
	 * precisao, escala, tamanho de exibicao e auto-increment. Cada chamada e
	 * protegida individualmente porque alguns drivers/tipos lancam SQLException
	 * para campos que nao fazem sentido (ex.: escala de uma coluna texto) em vez de
	 * simplesmente devolver 0.
	 */
	private static ResultTableModel.ColumnJdbcMeta readJdbcMeta(ResultSetMetaData md, int col) {
		boolean nullable = true;
		int precision = 0;
		int scale = 0;
		int displaySize = 0;
		boolean autoIncrement = false;
		try {
			nullable = md.isNullable(col) != ResultSetMetaData.columnNoNulls;
		} catch (SQLException ignore) {
			// mantem o padrao (nullable)
		}
		try {
			precision = md.getPrecision(col);
		} catch (SQLException ignore) {
			// mantem 0
		}
		try {
			scale = md.getScale(col);
		} catch (SQLException ignore) {
			// mantem 0
		}
		try {
			displaySize = md.getColumnDisplaySize(col);
		} catch (SQLException ignore) {
			// mantem 0
		}
		try {
			autoIncrement = md.isAutoIncrement(col);
		} catch (SQLException ignore) {
			// mantem false
		}
		return new ResultTableModel.ColumnJdbcMeta(nullable, precision, scale, displaySize, autoIncrement);
	}

	private static Class<?> resolveColumnClass(ResultSetMetaData md, int col) {
		try {
			return Class.forName(md.getColumnClassName(col));
		} catch (Exception ex) {
			AppLogger.fine("Nao foi possivel resolver a classe da coluna via metadata; usando Object", ex);
			return Object.class;
		}
	}

	/**
	 * Anexa ate {@code max} linhas do ResultSet ao modelo; retorna quantas leu.
	 * Visibilidade de pacote: tambem usado por {@link FkInspectorWindow}.
	 */
	public static int appendPage(ResultTableModel model, ResultSet rs, int max) throws SQLException {
		int cols = model.getColumnCount();
		List<Vector<Object>> rows = new ArrayList<>();
		while (rows.size() < max && rs.next()) {
			Vector<Object> row = new Vector<>(cols);
			for (int i = 1; i <= cols; i++) {
				row.add(rs.getObject(i));
			}
			rows.add(row);
		}
		// addRows (nao addRow em loop): UM evento de mudanca pra pagina
		// inteira — ver javadoc de ResultTableModel#addRows.
		model.addRows(rows);
		return rows.size();
	}

	/** Cursor aberto (Statement + ResultSet) para paginacao sob demanda. */
	public static final class ResultCursor {
		public final Statement st;
		public final ResultSet rs;
		/** Transacao de leitura aberta para ler em lotes (Postgres) — encerrada no {@link #close()}. */
		private final StreamingScope scope;
		/** Lido/escrito na EDT e nas threads de leitura deste cursor. */
		public volatile boolean exhausted;
		private boolean closed;

		ResultCursor(Statement st, ResultSet rs) {
			this(st, rs, StreamingScope.NONE);
		}

		ResultCursor(Statement st, ResultSet rs, StreamingScope scope) {
			this.st = st;
			this.rs = rs;
			this.scope = (scope != null) ? scope : StreamingScope.NONE;
		}

		/**
		 * Fecha ResultSet, Statement e a transacao de leitura. Pode ir ao
		 * servidor (fechar cursor, COMMIT): chamar fora da EDT. Idempotente.
		 */
		public synchronized void close() {
			if (closed) {
				return;
			}
			closed = true;
			exhausted = true;
			try {
				rs.close();
			} catch (SQLException ignore) {
				// ignora
			}
			try {
				st.close();
			} catch (SQLException ignore) {
				// ignora
			}
			scope.finish(true);
		}
	}
}
