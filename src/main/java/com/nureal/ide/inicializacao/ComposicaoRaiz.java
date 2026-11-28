package com.nureal.ide.inicializacao;

import com.nureal.ide.editor.formatacao.FormatPreferences;
import com.nureal.ide.atualizacao.RepositorioDeReleasesPort;
import com.nureal.ide.atualizacao.UpdateChecker;
import com.nureal.ide.conexao.ConexaoAtivaPort;
import com.nureal.ide.conexao.ConnectionRepository;
import com.nureal.ide.conexao.ConnectionManager;
import com.nureal.ide.conexao.ConnectionStore;
import com.nureal.ide.dialeto.DatabaseDialect;
import com.nureal.ide.dialeto.ProviderType;
import com.nureal.ide.dialeto.DriverRegistry;
import com.nureal.ide.historico.ExecutionHistoryStore;
import com.nureal.ide.historico.SavedQueryStore;
import com.nureal.ide.historico.SessionStore;
import com.nureal.ide.objetos.metadados.MetadataCache;
import com.nureal.ide.editor.autocompletar.SqlCompletionProviderRSyntax;
import com.nureal.ide.objetos.TableMetadataCache;

/**
 * Composition root da aplicacao: unico lugar autorizado a
 * instanciar as implementacoes concretas de infraestrutura dos modulos —
 * {@code dialeto}, {@code conexoes}, {@code metadados},
 * {@code historico}, {@code atualizacao}. Construido uma unica vez em
 * {@link com.nureal.ide.App#main}, antes de {@code MainWindow} existir, e
 * passado a ela via construtor.
 *
 * <p>Nao inclui os {@code ConnectionManager} de cada conexao
 * individual do usuario (um por {@code Conexao}/workspace, criados sob
 * demanda ao conectar) — apenas o {@code bootstrapConnectionManager}, usado
 * unicamente antes da primeira conexao real existir (ver javadoc do campo
 * em {@code MainWindow}).
 */
public final class ComposicaoRaiz {

	// Registry: unico ponto que sabe montar um DatabaseDialect por
	// ProviderType (MySQL, PostgreSQL e SQLite) — ver javadoc de
	// DriverRegistry. O dialeto abaixo (MySQL) e so o padrao usado antes da
	// primeira conexao real; cada conexao resolve o seu pelo provider.
	private final DriverRegistry driverRegistry = new DriverRegistry();
	private final DatabaseDialect dialect = driverRegistry.driverFor(ProviderType.MYSQL);
	private final ConexaoAtivaPort bootstrapConnectionManager = new ConnectionManager(dialect);
	private final MetadataCache metadataCache = new MetadataCache();
	// Sem MetadataRepository fixo: cada chamada resolve o DatabaseDialect da
	// CONEXAO ativa no momento (ver MainWindow#metadataService), nao um
	// dialeto global preso a MYSQL — do contrario, toda leitura de metadados
	// (inclusive ao ABRIR uma conexao SQLite/Postgres) rodaria a consulta do
	// MySQL contra o banco errado (bug real: "no such table:
	// information_schema.COLUMNS" ao conectar num arquivo SQLite, porque
	// este campo ainda usava sempre o MySqlDialect fixo aqui).
	private final TableMetadataCache tableMetadataCache = new TableMetadataCache();
	private final SqlCompletionProviderRSyntax completionProvider = new SqlCompletionProviderRSyntax(dialect.keywords());
	private final ConnectionRepository connectionStore = new ConnectionStore();
	private final SessionStore sessionStore = new SessionStore();
	private final SavedQueryStore savedQueryStore = new SavedQueryStore();
	private final ExecutionHistoryStore historyStore = new ExecutionHistoryStore();
	private final RepositorioDeReleasesPort releasesRepository = new UpdateChecker();
	private final FormatPreferences formatPrefsStore = new FormatPreferences();

	public DatabaseDialect dialect() {
		return dialect;
	}

	public DriverRegistry driverRegistry() {
		return driverRegistry;
	}

	public ConexaoAtivaPort bootstrapConnectionManager() {
		return bootstrapConnectionManager;
	}

	public MetadataCache metadataCache() {
		return metadataCache;
	}

	public TableMetadataCache tableMetadataCache() {
		return tableMetadataCache;
	}

	public SqlCompletionProviderRSyntax completionProvider() {
		return completionProvider;
	}

	public ConnectionRepository connectionStore() {
		return connectionStore;
	}

	public SessionStore sessionStore() {
		return sessionStore;
	}

	public SavedQueryStore savedQueryStore() {
		return savedQueryStore;
	}

	public ExecutionHistoryStore historyStore() {
		return historyStore;
	}

	public RepositorioDeReleasesPort releasesRepository() {
		return releasesRepository;
	}

	public FormatPreferences formatPrefsStore() {
		return formatPrefsStore;
	}
}
