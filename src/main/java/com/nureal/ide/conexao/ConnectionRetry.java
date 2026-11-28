package com.nureal.ide.conexao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import com.nureal.ide.execucao.SqlRetrySafety;

/**
 * Regras de reconexao transparente dos terminais SQL, testaveis sem subir a
 * janela nem um banco real (ver {@code ConnectionRetryTest}). Usadas por
 * {@link TerminalSessions} (conexao de cada terminal) e por
 * {@link ConnectionManager} (conexao de metadados).
 *
 * <p>Pedido explicito do usuario: "ao permanecer com o banco um tempinho
 * ocioso ele perde a conexao, ai quando clico executar primeiro ele manda
 * mensagem de erro ai tenho que clicar de novo... deveria tentar reconectar e
 * rodar a instrucao sem que o usuario perceba e caso tente algumas vezes e
 * nao consiga ai mostrar o erro". Tres pecas:
 * <ol>
 * <li>{@link #needsValidation}/{@link #isConnectionLost}: antes de executar,
 * uma conexao de terminal parada ha algum tempo e conferida de verdade
 * ({@code isValid} pinga o servidor) — e o que cobre o caso classico de
 * ociosidade (wait_timeout do MySQL, firewall/NAT derrubando o socket) SEM
 * rodar nada duas vezes, ja que a troca acontece antes de qualquer
 * instrucao.</li>
 * <li>{@link #obtainWithRetry}: obter a conexao nova tenta algumas vezes,
 * com espera crescente, antes de desistir e mostrar o erro.</li>
 * <li>{@link #isSafeToRetry}: se mesmo assim uma instrucao falhar por queda
 * de conexao, so ela e repetida (nunca as anteriores do lote), e so se for de
 * leitura — um INSERT/UPDATE/DDL pode ter chegado a ser aplicado no servidor
 * antes do socket cair, e repetir poderia duplicar o efeito.</li>
 * </ol>
 */
public final class ConnectionRetry {

	/** Quantas vezes tenta obter uma conexao nova antes de desistir e mostrar o erro. */
	public static final int MAX_ATTEMPTS = 3;

	/** Espera antes da 2a, 3a... tentativa (ms) — curta o bastante pra passar despercebida quando a rede so piscou. */
	public static final long[] BACKOFF_MS = { 0L, 1_000L, 2_000L };

	/**
	 * Conexao usada ha menos que isto nao e re-validada antes de executar —
	 * evita um round-trip extra (ping) em execucoes seguidas; mesma ideia do
	 * "alive bypass window" do HikariCP.
	 */
	public static final long VALIDATION_IDLE_THRESHOLD_MS = 5_000L;

	/** Timeout (s) do {@code Connection#isValid} — curto, roda em background antes de cada execucao apos ociosidade. */
	public static final int VALIDATION_TIMEOUT_SECONDS = 3;

	private ConnectionRetry() {
	}

	/** Obtem uma conexao (pode lancar) — ver {@link #obtainWithRetry}. */
	@FunctionalInterface
	public interface ConnectionSource {
		Connection get() throws SQLException;
	}

	/** Pausa entre tentativas — injetavel para os testes nao dormirem de verdade. */
	@FunctionalInterface
	public interface Sleeper {
		void sleep(long millis) throws InterruptedException;
	}

	/** Se a conexao parada ha {@code idleMillis} deve ser conferida com o servidor antes de executar. */
	public static boolean needsValidation(long idleMillis) {
		return idleMillis >= VALIDATION_IDLE_THRESHOLD_MS;
	}

	/**
	 * Confere se {@code conn} morreu DE VERDADE. {@code isClosed()} sozinho
	 * so reflete um {@code close()} local (ou o driver ter marcado a conexao
	 * como morta depois de um erro); {@code isValid} pinga o servidor e pega
	 * tambem o socket derrubado por idle timeout que ainda nao foi usado.
	 */
	public static boolean isConnectionLost(Connection conn) {
		if (conn == null) {
			return true;
		}
		try {
			return conn.isClosed() || !conn.isValid(VALIDATION_TIMEOUT_SECONDS);
		} catch (SQLException | RuntimeException ex) {
			return true;
		}
	}

	/**
	 * Instrucao de LEITURA, que pode ser repetida sem risco se falhar por
	 * queda de conexao (ver javadoc da classe, item 3). Conservador: na
	 * duvida, conta como escrita — ver {@link SqlRetrySafety}.
	 */
	public static boolean isSafeToRetry(String sql) {
		// Regra unica em core.sql (tambem usada pelo motor de execucao): leituras
		// sim; escritas, SELECT ... INTO, CTEs que modificam dados, nao.
		return SqlRetrySafety.isSafeToRetry(sql);
	}

	/**
	 * Obtem uma conexao NOVA (e valida) de {@code source}, tentando ate
	 * {@link #MAX_ATTEMPTS} vezes com espera crescente ({@link #BACKOFF_MS})
	 * entre as tentativas. {@code onAttempt} recebe o numero da tentativa
	 * (1, 2, 3...) antes de cada uma — usado pra mostrar "Reconectando
	 * (tentativa 2 de 3)..." na barra de status. Para no meio se
	 * {@code isCancelled} virar verdadeiro. Se todas falharem, lanca um
	 * {@link SQLException} com mensagem amigavel e a ultima falha como causa.
	 */
	public static Connection obtainWithRetry(ConnectionSource source, Supplier<Boolean> isCancelled, IntConsumer onAttempt,
			Sleeper sleeper) throws SQLException {
		SQLException last = null;
		for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
			if (isCancelled.get()) {
				break;
			}
			long wait = BACKOFF_MS[Math.min(attempt - 1, BACKOFF_MS.length - 1)];
			if (wait > 0) {
				try {
					sleeper.sleep(wait);
				} catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					break;
				}
			}
			onAttempt.accept(attempt);
			Connection conn = null;
			try {
				conn = source.get();
				if (!isConnectionLost(conn)) {
					return conn;
				}
				last = new SQLException("A conexao obtida do pool nao respondeu.", "08S01");
			} catch (SQLException ex) {
				last = ex;
			}
			closeQuietly(conn);
		}
		String cause = last != null && last.getMessage() != null ? "\n\nUltimo erro: " + last.getMessage() : "";
		throw new SQLException("A conexao com o banco caiu e nao foi possivel reconectar apos " + MAX_ATTEMPTS
				+ " tentativas. Verifique a rede/servidor e tente de novo." + cause, "08001", last);
	}

	public static void closeQuietly(Connection conn) {
		if (conn == null) {
			return;
		}
		try {
			conn.close();
		} catch (SQLException | RuntimeException ignore) {
			// conexao ja morta — nada a fazer
		}
	}
}
