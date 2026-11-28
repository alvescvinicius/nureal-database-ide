package com.nureal.ide.dialeto;

import com.nureal.ide.conexao.ConnectionProfile;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import com.nureal.ide.execucao.SqlScriptRules;

/**
 * O minimo que TODO driver precisa pra abrir e manter uma conexao — parte
 * OBRIGATORIA de {@link DatabaseDialect} (nao opcional como
 * {@link SecurityCapability}/{@link AdminCapability}/{@link ReplicationCapability}):
 * sem isto nao ha conexao nenhuma pra fazer qualquer outra coisa.
 */
public interface ConnectionCapability {

    /** Identificador curto, ex: "mysql". */
    String id();

    /** Classe do driver JDBC. */
    String driverClassName();

    /** Monta a URL JDBC a partir do perfil de conexao. */
    String buildJdbcUrl(ConnectionProfile profile);

    /**
     * Instrucoes SQL executadas uma vez, logo apos a conexao ser aberta, para
     * configurar a sessao (ex.: charset, fuso horario, modo estrito) — aplicadas pelo pool de conexoes
     * ({@code ConnectionManager}, via connectionInitSql). Lista vazia
     * quando o dialeto nao precisa de nenhuma configuracao de sessao.
     */
    List<String> sessionInitStatements();

    /**
     * Consulta minima e barata para "keep-alive" da conexao (um SELECT de
     * teste, sem tocar em nenhuma tabela real) — usada para manter a sessao
     * viva enquanto a IDE esta aberta e a conexao fica ociosa por um tempo
     * (ver "Manter conexao viva" no menu de layout, em MainWindow). Default
     * {@code "SELECT 1"}, valido na maioria dos bancos; dialetos que exigem
     * uma clausula FROM (ex.: Oracle, {@code "SELECT 1 FROM DUAL"}) devem
     * sobrescrever.
     */
    default String keepAliveQuery() {
        return "SELECT 1";
    }

    /**
     * Define o esquema padrao da sessao — onde caem os nomes de tabela nao
     * qualificados. Padrao: {@code Connection#setCatalog} (MySQL: equivale a
     * {@code USE}). PostgreSQL sobrescreve com {@code setSchema}, porque la o
     * "esquema" da arvore e um schema dentro do database, e {@code setCatalog}
     * e ignorado pelo driver.
     */
    default void applyDefaultSchema(Connection connection, String schema) throws SQLException {
        if (schema != null && !schema.isBlank()) {
            connection.setCatalog(schema);
        }
    }

    /** Regras lexicas usadas para dividir scripts deste banco (ver {@link SqlScriptRules}). */
    default SqlScriptRules scriptRules() {
        return SqlScriptRules.DEFAULT;
    }

    /**
     * Prepara a leitura de um resultado em lotes, sem trazer tudo para a
     * memoria. Chamado antes de executar uma instrucao de leitura; o
     * {@link StreamingScope} devolvido e encerrado quando o cursor fecha.
     * Padrao: nada a fazer (o driver ja respeita {@code setFetchSize}).
     */
    default StreamingScope beginStreaming(Connection connection) throws SQLException {
        return StreamingScope.NONE;
    }

    /**
     * Encerra o que {@link #beginStreaming} abriu — ex.: devolver o
     * autocommit no PostgreSQL. {@code success=false} desfaz em vez de
     * confirmar.
     */
    interface StreamingScope {
        StreamingScope NONE = success -> { };

        void finish(boolean success);
    }
}
