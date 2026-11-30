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
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;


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
		return executeStatements(initialConn, dialect, statements, isCancelled, onStatementChange, recovery, null);
	}

	/**
	 * Igual ao overload sem {@code connectionLock}, mas os cursores de
	 * paginacao criados aqui passam a usar a trava EXCLUSIVA da conexao do
	 * terminal (ver {@code TerminalSessions#acquire}) para ler/contar/fechar:
	 * assim uma pagina sendo lida, o keep-alive e a proxima execucao do
	 * mesmo terminal nunca usam a mesma {@link Connection} ao mesmo tempo
	 * (JDBC nao e seguro para uso concorrente). {@code null} = cada cursor
	 * usa uma trava propria (testes / chamadores sem terminal).
	 */
	public static List<QueryResult> executeStatements(Connection initialConn, DatabaseDialect dialect, List<String> statements,
			Supplier<Boolean> isCancelled, Consumer<Statement> onStatementChange, ConnectionRecovery recovery,
			ReentrantLock connectionLock) {
		Connection conn = initialConn;
		List<QueryResult> results = new ArrayList<>();
		List<String> combinedLines = new ArrayList<>();
		StringBuilder combinedSql = new StringBuilder();
		long combinedExecMs = 0L;
		boolean combinedError = false;
		// Transacao de leitura em lotes (PostgreSQL: autocommit desligado
		// enquanto o cursor estiver aberto) aberta por um SELECT deste lote e
		// compartilhada pelos SELECTs seguintes — ver SharedReadScope. Os
		// cursores presos a ela ficam em scopedCursors.
		SharedReadScope readScope = null;
		List<ResultCursor> scopedCursors = new ArrayList<>();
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
			boolean useCursor = isStreamableRead(sql, kind);
			if (readScope != null && !useCursor) {
				// Escrita/DDL/CALL depois de um SELECT paginado deste mesmo
				// lote: rodaria DENTRO da transacao de leitura aberta por ele
				// e ficaria sem COMMIT (segurando locks) ate o cursor fechar —
				// ou seria desfeita se o app fechasse antes. Encerra a
				// transacao de leitura antes (os cursores dela ficam com as
				// linhas ja carregadas, marcados como parciais).
				releaseReadScope(scopedCursors,
						"cursor encerrado para executar a instrução " + n + " fora da transação de leitura");
				readScope = null;
			}
			boolean retriedAfterReconnect = false;
			while (true) {
				long t0 = System.nanoTime();
				Statement st = null;
				StreamingScope scope = StreamingScope.NONE;
				boolean scopeShared = false;
				try {
					if (useCursor && dialect != null) {
						if (readScope != null) {
							scope = readScope.retain();
							scopeShared = true;
						} else {
							StreamingScope begun = dialect.beginStreaming(conn);
							if (begun != null && begun != StreamingScope.NONE) {
								readScope = new SharedReadScope(begun);
								scope = readScope.retain();
								scopeShared = true;
							}
						}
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
						QueryResult grid = buildGridResult(st, sql, n, kind, execMs, scope, connectionLock);
						results.add(grid);
						if (scopeShared && grid.cursor() != null) {
							scopedCursors.add(grid.cursor());
						}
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
					if (scopeShared && readScope != null) {
						// No PostgreSQL um erro dentro da transacao de leitura a
						// aborta: os outros cursores dela nao conseguem mais ler.
						// Encerra ja (ROLLBACK), em vez de deixar a conexao do
						// terminal presa numa transacao abortada.
						releaseReadScope(scopedCursors, "leitura interrompida pelo erro da instrução " + n);
						readScope = null;
					}
					long execMs = (System.nanoTime() - t0) / 1_000_000L;
					if (useCursor && ex.getErrorCode() == MYSQL_ER_UNSUPPORTED_PS) {
						// Leitura que o MySQL nao aceita via cursor no servidor:
						// roda de novo do jeito tradicional (nada foi executado).
						useCursor = false;
						continue;
					}
					String message = "Erro: " + ex.getMessage();
					if (recovery != null && !isCancelled.get() && ConnectionRetry.isConnectionLost(conn)) {
						if (readScope != null) {
							// Conexao morta: os cursores abertos nela tambem morreram.
							releaseReadScope(scopedCursors, "a conexão caiu");
							readScope = null;
						}
						try {
							conn = recovery.reconnect();
						} catch (SQLException reconnectEx) {
							message += "\nA conexão caiu e não foi possível reconectar: " + reconnectEx.getMessage();
							recordError(results, combinedLines, combinedSql, sql, n, kind, message, execMs);
							combinedError |= kind != SqlStatementLabel.Kind.SELECT;
							combinedExecMs += (kind != SqlStatementLabel.Kind.SELECT) ? execMs : 0;
							break outer;
						}
						if (!retriedAfterReconnect && ConnectionRetry.isSafeToRetry(sql)) {
							retriedAfterReconnect = true;
							continue;
						}
						message = "A conexão caiu durante esta instrução e já foi restabelecida.\n"
								+ "Ela pode ou não ter sido aplicada no banco — confira antes de executar de novo.\n"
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

	/**
	 * Leitura que pode ser paginada no servidor (cursor/transacao de leitura):
	 * SELECT/WITH sem nenhuma escrita embutida (SELECT ... INTO, CTE com
	 * DELETE/UPDATE, nextval...) e sem trava de linha ({@code FOR UPDATE/
	 * SHARE}) — essas, se lidas em lotes dentro de uma transacao, segurariam
	 * a escrita/lock sem COMMIT enquanto o usuario navega no resultado.
	 */
	static boolean isStreamableRead(String sql, SqlStatementLabel.Kind kind) {
		return kind == SqlStatementLabel.Kind.SELECT && SqlRetrySafety.isSafeToRetry(sql)
				&& !ROW_LOCK_CLAUSE.matcher(sql).find();
	}

	private static final Pattern ROW_LOCK_CLAUSE = Pattern.compile(
			"\\bFOR\\s+(UPDATE|SHARE|NO\\s+KEY\\s+UPDATE|KEY\\s+SHARE)\\b|\\bLOCK\\s+IN\\s+SHARE\\s+MODE\\b",
			Pattern.CASE_INSENSITIVE);

	/** Fecha (como parciais) os cursores presos a transacao de leitura do lote — encerra a transacao. */
	private static void releaseReadScope(List<ResultCursor> scopedCursors, String reason) {
		for (ResultCursor c : scopedCursors) {
			c.abandon(reason);
		}
		scopedCursors.clear();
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
			StreamingScope scope, ReentrantLock connectionLock) throws SQLException {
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
				cursor = new ResultCursor(st, rs, scope, model.getColumnCount(), connectionLock);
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
			AppLogger.fine("Não foi possível resolver a classe da coluna via metadata; usando Object", ex);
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
			rows.add(readRow(rs, cols));
		}
		// addRows (nao addRow em loop): UM evento de mudanca pra pagina
		// inteira — ver javadoc de ResultTableModel#addRows.
		model.addRows(rows);
		return rows.size();
	}

	/**
	 * Le a linha atual inteira do ResultSet, com cada valor ja "materializado"
	 * (ver {@link #materialize}) — usado pela primeira pagina, pela paginacao
	 * sob demanda e pelo "Carregar tudo".
	 */
	static Vector<Object> readRow(ResultSet rs, int cols) throws SQLException {
		Vector<Object> row = new Vector<>(cols);
		for (int i = 1; i <= cols; i++) {
			row.add(materialize(rs.getObject(i)));
		}
		return row;
	}

	/** Maior LOB carregado na grade; acima disto a celula mostra so um aviso com o tamanho. */
	static final long MAX_LOB_BYTES = 32L * 1024 * 1024;

	/**
	 * CLOB/BLOB/XML viram valores proprios ({@code String}/{@code byte[]}).
	 * Um {@link java.sql.Clob}/{@link java.sql.Blob} e so um "ponteiro" para o
	 * servidor: guardado no modelo, cada repintura da celula ia ao banco NA
	 * THREAD DA INTERFACE (ver {@code BinaryCellRenderer}), e depois que o
	 * cursor fechava a leitura passava a falhar. LOB gigante (acima de
	 * {@link #MAX_LOB_BYTES}) vira um aviso explicito, nunca um corte
	 * silencioso.
	 */
	static Object materialize(Object value) throws SQLException {
		if (value instanceof java.sql.Clob clob) {
			try {
				long len = clob.length();
				if (len > MAX_LOB_BYTES) {
					return "[texto de " + humanSize(len) + " — grande demais para carregar na grade]";
				}
				return len == 0 ? "" : clob.getSubString(1, (int) len);
			} finally {
				freeQuietly(clob::free);
			}
		}
		if (value instanceof java.sql.Blob blob) {
			try {
				long len = blob.length();
				if (len > MAX_LOB_BYTES) {
					return "[binário de " + humanSize(len) + " — grande demais para carregar na grade]";
				}
				return len == 0 ? new byte[0] : blob.getBytes(1, (int) len);
			} finally {
				freeQuietly(blob::free);
			}
		}
		if (value instanceof java.sql.SQLXML xml) {
			try {
				return xml.getString();
			} finally {
				freeQuietly(xml::free);
			}
		}
		return value;
	}

	private interface SqlAction {
		void run() throws SQLException;
	}

	private static void freeQuietly(SqlAction free) {
		try {
			free.run();
		} catch (SQLException | RuntimeException | AbstractMethodError ignore) {
			// driver sem free(): o GC cuida
		}
	}

	private static String humanSize(long bytes) {
		if (bytes >= 1024L * 1024 * 1024) {
			return String.format(java.util.Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024 * 1024));
		}
		return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
	}

	/** Operacao JDBC que devolve um valor — ver {@link ResultCursor#withConnection}. */
	@FunctionalInterface
	public interface SqlFunction<A, R> {
		R apply(A arg) throws SQLException;
	}

	/**
	 * {@code SELECT COUNT(*)} da consulta original do cursor ("Ver total
	 * exato"), na MESMA conexao e sob a MESMA trava do cursor — nunca ao mesmo
	 * tempo que uma pagina sendo lida, o keep-alive ou a proxima execucao do
	 * terminal. Dentro de uma transacao de leitura (PostgreSQL), roda num
	 * SAVEPOINT: se a contagem falhar (consulta que nao aceita ser
	 * subconsulta), a transacao NAO fica abortada e o cursor continua
	 * paginando. {@code null} se o cursor ja estiver fechado.
	 */
	public static Long countRows(ResultCursor cursor, String originalSql) throws SQLException {
		String sql = originalSql.strip();
		while (sql.endsWith(";")) {
			sql = sql.substring(0, sql.length() - 1).strip();
		}
		// Quebras de linha em volta: um comentario de linha no fim da consulta
		// ("... -- obs") engolia o ") AS contagem_ide".
		String countSql = "SELECT COUNT(*) FROM (\n" + sql + "\n) AS contagem_ide";
		return cursor.withConnection(conn -> {
			java.sql.Savepoint savepoint = null;
			if (!conn.getAutoCommit()) {
				savepoint = conn.setSavepoint();
			}
			try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(countSql)) {
				Long total = rs.next() ? rs.getLong(1) : null;
				if (savepoint != null) {
					releaseQuietly(conn, savepoint);
				}
				return total;
			} catch (SQLException ex) {
				if (savepoint != null) {
					try {
						conn.rollback(savepoint);
					} catch (SQLException ignore) {
						// sem como desfazer: o proximo fetch revela o problema
					}
				}
				throw ex;
			}
		});
	}

	private static void releaseQuietly(Connection conn, java.sql.Savepoint savepoint) {
		try {
			conn.releaseSavepoint(savepoint);
		} catch (SQLException | RuntimeException ignore) {
			// alguns drivers nao suportam: o savepoint morre com a transacao
		}
	}

	/**
	 * Transacao de leitura (ver {@code DatabaseDialect#beginStreaming})
	 * compartilhada por todos os SELECTs paginados de UM lote: no PostgreSQL
	 * um COMMIT fecha todos os cursores ("portals") abertos na transacao, entao
	 * o primeiro cursor a fechar nao pode encerra-la enquanto outro ainda
	 * pagina. Contagem de referencias: so o ULTIMO a sair encerra de fato
	 * (COMMIT, ou ROLLBACK se alguem saiu com falha).
	 */
	static final class SharedReadScope {
		private final StreamingScope delegate;
		private int holders;
		private boolean failed;
		private boolean finished;

		SharedReadScope(StreamingScope delegate) {
			this.delegate = delegate;
		}

		synchronized StreamingScope retain() {
			holders++;
			boolean[] released = { false };
			return success -> release(released, success);
		}

		private void release(boolean[] released, boolean success) {
			boolean finishNow;
			boolean ok;
			synchronized (this) {
				if (released[0]) {
					return;
				}
				released[0] = true;
				failed |= !success;
				holders--;
				finishNow = holders <= 0 && !finished;
				if (finishNow) {
					finished = true;
				}
				ok = !failed;
			}
			if (finishNow) {
				delegate.finish(ok);
			}
		}
	}

	/**
	 * Cursor aberto (Statement + ResultSet) para paginacao sob demanda —
	 * SEM contar o total antes: cada pagina e lida so quando pedida.
	 * <p>
	 * Toda leitura/contagem/fechamento passa pela {@link #lock} (a trava da
	 * conexao do terminal, quando houver): fechar enquanto uma pagina esta
	 * sendo lida ESPERA essa pagina terminar, em vez de fechar o ResultSet
	 * por baixo da outra thread. Nenhum metodo daqui deve ser chamado na
	 * thread da interface (podem ir ao servidor).
	 */
	public static final class ResultCursor {
		public final Statement st;
		public final ResultSet rs;
		/** Transacao de leitura aberta para ler em lotes (Postgres) — encerrada no fechamento. */
		private final StreamingScope scope;
		private final int columnCount;
		private final ReentrantLock lock;
		/**
		 * {@code true} = nao ha mais nada a ler por este cursor (chegou ao fim
		 * OU foi fechado antes). Lido na EDT para mostrar/esconder a paginacao.
		 */
		public volatile boolean exhausted;
		private volatile boolean closed;
		private volatile boolean reachedEnd;
		private volatile String incompleteReason;
		private volatile long lastAccessMillis = System.currentTimeMillis();

		ResultCursor(Statement st, ResultSet rs, StreamingScope scope, int columnCount, ReentrantLock lock) {
			this.st = st;
			this.rs = rs;
			this.scope = (scope != null) ? scope : StreamingScope.NONE;
			this.columnCount = columnCount;
			this.lock = (lock != null) ? lock : new ReentrantLock();
		}

		/**
		 * Le ate {@code max} linhas, parando antes se {@code stop} disser
		 * (cancelamento). Ao chegar ao fim do resultado, fecha o cursor (e a
		 * transacao de leitura). Cursor ja fechado: lista vazia. Erro de
		 * leitura: fecha como parcial e relanca.
		 */
		public List<Vector<Object>> fetch(int max, BooleanSupplier stop) throws SQLException {
			return fetch(max, stop, null);
		}

		/**
		 * Igual a {@link #fetch(int, BooleanSupplier)}, entregando as linhas a
		 * {@code sink} AINDA SOB A TRAVA (e antes de fechar, se for o fim):
		 * quem aplica na grade por ali tem a garantia de que paginas lidas por
		 * threads diferentes (rolagem x "Carregar tudo") entram na ordem em
		 * que sairam do banco.
		 */
		public List<Vector<Object>> fetch(int max, BooleanSupplier stop, Consumer<List<Vector<Object>>> sink)
				throws SQLException {
			lock.lock();
			try {
				if (closed) {
					return new ArrayList<>();
				}
				lastAccessMillis = System.currentTimeMillis();
				List<Vector<Object>> rows = new ArrayList<>(Math.min(Math.max(max, 0), 1024));
				boolean end = false;
				try {
					while (rows.size() < max) {
						if (stop != null && stop.getAsBoolean()) {
							break;
						}
						if (!rs.next()) {
							end = true;
							break;
						}
						rows.add(readRow(rs, columnCount));
					}
				} catch (SQLException | RuntimeException ex) {
					closeLocked("erro ao ler mais linhas: " + ex.getMessage(), false);
					throw ex;
				}
				lastAccessMillis = System.currentTimeMillis();
				if (sink != null && !rows.isEmpty()) {
					sink.accept(rows);
				}
				if (end) {
					reachedEnd = true;
					closeLocked(null, true);
				}
				return rows;
			} finally {
				lock.unlock();
			}
		}

		/** Roda {@code op} na conexao do cursor, sob a trava; {@code null} se o cursor ja fechou. */
		public <T> T withConnection(SqlFunction<Connection, T> op) throws SQLException {
			lock.lock();
			try {
				if (closed) {
					return null;
				}
				lastAccessMillis = System.currentTimeMillis();
				return op.apply(st.getConnection());
			} finally {
				lock.unlock();
			}
		}

		/** Fecha antes do fim, registrando o motivo (mostrado na barra do resultado). Idempotente. */
		public void abandon(String reason) {
			lock.lock();
			try {
				closeLocked(reason, true);
			} finally {
				lock.unlock();
			}
		}

		/**
		 * Fecha ResultSet, Statement e a transacao de leitura. Pode ir ao
		 * servidor (fechar cursor, COMMIT): chamar fora da EDT. Idempotente.
		 */
		public void close() {
			abandon(null);
		}

		private void closeLocked(String reason, boolean success) {
			if (closed) {
				return;
			}
			closed = true;
			exhausted = true;
			if (!reachedEnd) {
				incompleteReason = (reason != null) ? reason : "leitura encerrada antes do fim do resultado";
			}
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
			scope.finish(success);
		}

		/** {@code true} se o resultado foi lido ate a ultima linha (o que esta na grade e o total). */
		public boolean isComplete() {
			return reachedEnd;
		}

		/** Motivo de ter fechado antes do fim; {@code null} se ainda aberto ou lido ate o fim. */
		public String incompleteReason() {
			return reachedEnd ? null : incompleteReason;
		}

		/** Milissegundos desde a ultima leitura/contagem neste cursor. */
		public long idleMillis() {
			return System.currentTimeMillis() - lastAccessMillis;
		}
	}
}
