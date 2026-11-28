package com.nureal.ide.conexao;

import com.nureal.ide.dialeto.DatabaseDialect;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import com.nureal.ide.compartilhado.log.AppLogger;

/**
 * Abre e mantem a(s) conexao(oes) atuais via um pool HikariCP: uma conexao
 * "principal" (ver {@link #getConnection()}) reutilizada pelos consumidores
 * de longa duracao que ja existiam antes do pool (grade de resultados,
 * caches de metadados, inspetor de FK etc. — nunca fecham a conexao que
 * pegam, entao continuam vendo o mesmo objeto sempre), e conexoes avulsas
 * emprestadas do pool (ver {@link #borrowConnection()}) para quem executa
 * uma instrucao e fecha a conexao ao terminar — e o que permite dois
 * terminais da MESMA aba de conexao rodarem SQL ao mesmo tempo sem esperar
 * um pelo outro, coisa impossivel com uma unica {@link Connection}
 * compartilhada (JDBC nao e seguro para uso concorrente na mesma conexao).
 */
public class ConnectionManager implements ConexaoAtivaPort {

    private static final int MAX_POOL_SIZE = 10;
    private static final long CONNECTION_TIMEOUT_MS = 10_000;
    private static final long VALIDATION_TIMEOUT_MS = 3_000;
    private static final long KEEPALIVE_MS = 60_000;
    private static final long IDLE_TIMEOUT_MS = 5 * 60_000;
    private static final long MAX_LIFETIME_MS = 25 * 60_000;
    /** Conexao parada ha mais que isto e testada (isValid) antes de ser usada — ver {@link ConnectionRetry#needsValidation}. */
    public static final long REVALIDATE_AFTER_IDLE_MS = ConnectionRetry.VALIDATION_IDLE_THRESHOLD_MS;
    /** Tempo maximo de um teste isValid; uma conexao derrubada em silencio pelo firewall responde so por timeout. */
    public static final int VALIDATION_TIMEOUT_SECONDS = ConnectionRetry.VALIDATION_TIMEOUT_SECONDS;

    private final DatabaseDialect dialect;
    private HikariDataSource dataSource;
    private Connection primaryConnection;
    /** Ultima vez que {@link #primaryConnection} foi usada ou testada — ver {@link #getConnection()}. */
    private long primaryLastCheck;
    /** Esquema escolhido na interface (ver {@link #setDefaultSchema}) e o ja aplicado na conexao principal. */
    private String defaultSchema;
    private String primaryAppliedSchema;
    private ConnectionProfile profile;

    public ConnectionManager(DatabaseDialect dialect) {
        this.dialect = dialect;
    }

    /** Abre um pool novo, fechando o anterior se existir. */
    @Override
    public synchronized void open(ConnectionProfile profile) throws SQLException {
        close();
        this.profile = profile;
        String url = dialect.buildJdbcUrl(profile);
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(profile.user());
        config.setPassword(profile.password());
        config.setDriverClassName(dialect.driverClassName());
        config.setMaximumPoolSize(MAX_POOL_SIZE);
        config.setMinimumIdle(1);
        config.setPoolName("nureal-" + profile.name());
        // Redes corporativas (firewall/proxy/VPN) derrubam conexoes ociosas em
        // poucos minutos, sem avisar nenhum dos lados. O pool testa as
        // conexoes paradas a cada KEEPALIVE_MS (mantendo a sessao viva no
        // firewall) e as recicla antes de MAX_LIFETIME_MS; quem pede uma
        // conexao espera no maximo CONNECTION_TIMEOUT_MS em vez dos 30 s
        // padrao. A validacao ao emprestar continua ligada (padrao do Hikari).
        config.setConnectionTimeout(CONNECTION_TIMEOUT_MS);
        config.setValidationTimeout(VALIDATION_TIMEOUT_MS);
        config.setKeepaliveTime(KEEPALIVE_MS);
        config.setIdleTimeout(IDLE_TIMEOUT_MS);
        config.setMaxLifetime(MAX_LIFETIME_MS);
        // Configuracao de sessao (ver SessionInitializer) aplicada pelo proprio
        // pool uma unica vez por conexao fisica, em vez de a cada emprestimo.
        List<String> init = dialect.sessionInitStatements();
        if (!init.isEmpty()) {
            config.setConnectionInitSql(String.join("; ", init));
        }
        try {
            this.dataSource = new HikariDataSource(config);
            this.primaryConnection = dataSource.getConnection();
            this.primaryLastCheck = System.currentTimeMillis();
        } catch (RuntimeException | SQLException ex) {
            close();
            throw (ex instanceof SQLException se) ? se : new SQLException(ex.getMessage(), ex);
        }
    }

    /**
     * Conexao "principal", de vida longa, usada para metadados (arvore de
     * objetos, autocomplete, DDL, inspetor de FK). Se ficou parada mais que
     * {@link #REVALIDATE_AFTER_IDLE_MS}, e testada antes de ser devolvida e,
     * se tiver caido (firewall/VPN derrubou em silencio), e trocada por uma
     * nova do pool — o chamador nunca recebe uma conexao morta. Pode fazer
     * uma ida ao servidor: chamar so fora da EDT. Na EDT, use
     * {@link #peekConnection()}.
     */
    @Override
    public synchronized Connection getConnection() {
        if (primaryConnection == null || dataSource == null) {
            return primaryConnection;
        }
        long now = System.currentTimeMillis();
        if (now - primaryLastCheck >= REVALIDATE_AFTER_IDLE_MS && !isAlive(primaryConnection)) {
            discardConnection(primaryConnection);
            try {
                primaryConnection = dataSource.getConnection();
                primaryAppliedSchema = null; // conexao nova: reaplica o esquema abaixo
            } catch (SQLException ex) {
                // Sem rede agora: devolve a conexao antiga; o erro aparece na
                // operacao de quem chamou, como antes.
                AppLogger.fine("Nao foi possivel renovar a conexao principal: " + ex.getMessage(), ex);
            }
        }
        primaryLastCheck = now;
        applyDefaultSchemaToPrimary();
        return primaryConnection;
    }

    /**
     * Guarda o esquema em uso; e aplicado na conexao principal na proxima
     * {@link #getConnection()} (sempre fora da EDT — trocar o esquema e uma
     * ida ao servidor).
     */
    @Override
    public synchronized void updatePassword(String newPassword) {
        if (profile != null) {
            profile = profile.withPassword(newPassword);
        }
        if (dataSource != null) {
            try {
                dataSource.setPassword(newPassword);
            } catch (RuntimeException ex) {
                AppLogger.warning("Nao foi possivel atualizar a senha do pool; reconecte para usar a nova", ex);
            }
        }
    }

    @Override
    public synchronized void setDefaultSchema(String schema) {
        this.defaultSchema = (schema == null || schema.isBlank()) ? null : schema;
    }

    private void applyDefaultSchemaToPrimary() {
        if (defaultSchema == null || primaryConnection == null || defaultSchema.equals(primaryAppliedSchema)) {
            return;
        }
        try {
            dialect.applyDefaultSchema(primaryConnection, defaultSchema);
            primaryAppliedSchema = defaultSchema;
        } catch (SQLException | RuntimeException ex) {
            // Esquema sumiu/sem permissao: segue sem padrao; o erro real
            // aparece na consulta de quem chamou, como antes.
            AppLogger.fine("Nao foi possivel aplicar o esquema " + defaultSchema + " na conexao principal", ex);
        }
    }

    /** {@code true} se a conexao responde dentro de {@link #VALIDATION_TIMEOUT_SECONDS}. */
    public static boolean isAlive(Connection connection) {
        return !ConnectionRetry.isConnectionLost(connection);
    }

    /**
     * Empresta uma conexao DEDICADA do pool desta aba de conexao — o
     * chamador e responsavel por fecha-la (idealmente via
     * try-with-resources) assim que terminar, para devolve-la ao pool.
     * A configuracao de sessao do dialeto ja vem aplicada pelo pool.
     */
    @Override
    public Connection borrowConnection() throws SQLException {
        HikariDataSource ds;
        synchronized (this) {
            ds = dataSource;
        }
        if (ds == null) {
            throw new SQLException("Nenhuma conexao aberta para emprestar.");
        }
        // Fora do synchronized: esperar o pool (ate CONNECTION_TIMEOUT_MS) nao
        // pode travar quem so quer ler isConnected()/peekConnection() na EDT.
        // A configuracao de sessao ja vem aplicada pelo pool (connectionInitSql).
        return ds.getConnection();
    }

    /**
     * Tira a conexao quebrada do pool (o HikariCP so a descartaria sozinho se
     * o erro tivesse passado pelo proxy dele com SQLState de conexao — nao e
     * o caso quando a queda e detectada por {@code isValid}); senao o pool
     * poderia entrega-la de novo logo em seguida.
     */
    @Override
    public void discardConnection(Connection connection) {
        if (connection == null) {
            return;
        }
        HikariDataSource ds;
        synchronized (this) {
            ds = dataSource;
        }
        if (ds != null && !ds.isClosed()) {
            try {
                ds.evictConnection(connection);
                return;
            } catch (RuntimeException ignored) {
                // cai para o fechamento simples abaixo
            }
        }
        ConexaoAtivaPort.super.discardConnection(connection);
    }

    @Override
    public synchronized boolean isConnected() {
        try {
            return primaryConnection != null && !primaryConnection.isClosed();
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public DatabaseDialect dialect() {
        return dialect;
    }

    @Override
    public ConnectionProfile profile() {
        return profile;
    }

    @Override
    public synchronized void close() {
        if (primaryConnection != null) {
            try {
                primaryConnection.close();
            } catch (SQLException ignored) {
                // nada a fazer ao fechar
            }
            primaryConnection = null;
        }
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
        }
    }

    /**
     * Testa se e possivel abrir uma conexao com o perfil informado, sem
     * afetar a conexao atual desta instancia (nem de nenhuma outra): abre
     * uma conexao propria, so para validar, e fecha em seguida. Usado pelo
     * botao "Testar conexao" do formulario de Nova/Editar conexao (ver
     * com.nureal.ide.conexao.tela.ConnectionEditDialog), para o usuario conferir
     * host/porta/usuario/senha ANTES de salvar, sem precisar fechar o
     * formulario e conectar de verdade primeiro.
     * <p>
     * Timeout curto (5s) para nao travar a UI esperando um host
     * inalcancavel por muito tempo. Lanca {@link SQLException} com a causa
     * original em caso de falha (host errado, credencial invalida, porta
     * fechada, etc.) — o chamador decide como mostrar a mensagem.
     */
    public static void testConnection(DatabaseDialect dialect, ConnectionProfile profile) throws SQLException {
        String url = dialect.buildJdbcUrl(profile);
        // Timeout so desta tentativa (DriverManager.setLoginTimeout e global
        // da JVM e afetava toda conexao aberta depois). As URLs dos dialetos
        // ja trazem connectTimeout; o Properties cobre drivers que leem dali.
        java.util.Properties props = new java.util.Properties();
        if (profile.user() != null) {
            props.setProperty("user", profile.user());
        }
        if (profile.password() != null) {
            props.setProperty("password", profile.password());
        }
        props.setProperty("connectTimeout", url.startsWith("jdbc:mysql") ? "5000" : "5");
        props.setProperty("loginTimeout", "5");
        try (Connection test = DriverManager.getConnection(url, props)) {
            // Conexao aberta com sucesso: nada mais a verificar.
        }
    }
}
