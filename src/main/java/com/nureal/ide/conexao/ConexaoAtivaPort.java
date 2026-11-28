package com.nureal.ide.conexao;

import java.sql.Connection;
import java.sql.SQLException;

import com.nureal.ide.dialeto.DatabaseDialect;

/**
 * O que o resto do aplicativo enxerga de uma conexao aberta: abrir, obter o
 * {@link Connection} JDBC ativo, saber se esta conectado, consultar o
 * dialeto/perfil em uso, e fechar. Extraido de {@link ConnectionManager}
 * para que outros
 * modulos (execucao de consulta, edicao de grade, assistente de DDL,
 * historico) dependam deste contrato, nao da implementacao
 * concreta.
 */
public interface ConexaoAtivaPort extends AutoCloseable {

    /** Abre uma conexao nova, fechando a anterior se existir. */
    void open(ConnectionProfile profile) throws SQLException;

    /** Conexao JDBC atualmente aberta, ou {@code null} se nao conectado. */
    Connection getConnection();

    /**
     * Conexao JDBC DEDICADA (fisicamente distinta da de {@link #getConnection()}),
     * para quem executa uma instrucao e fecha a conexao ao terminar — permite
     * varias execucoes concorrentes na mesma conexao logica sem se
     * bloquearem. Implementacao padrao devolve a mesma de
     * {@link #getConnection()} (sem pool de verdade); {@code ConnectionManager}
     * sobrescreve com uma conexao de fato emprestada de um pool HikariCP.
     */
    default Connection borrowConnection() throws SQLException {
        return getConnection();
    }

    /**
     * Descarta uma conexao obtida por {@link #borrowConnection()} que esta
     * QUEBRADA (servidor derrubou por ociosidade, queda de rede): fecha e,
     * havendo pool, tira ela dele em vez de devolve-la — senao o pool
     * poderia entrega-la de novo logo em seguida. Usado pela reconexao
     * transparente dos terminais SQL. Implementacao padrao so fecha.
     */
    default void discardConnection(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException ignored) {
            // conexao ja morta — nada a fazer
        }
    }

    boolean isConnected();

    DatabaseDialect dialect();

    /**
     * Esquema em uso na interface (arvore de objetos, inspetor de FK, edicao
     * na grade). A conexao principal passa a usa-lo como padrao, para que SQL
     * nao qualificado ({@code SELECT * FROM users}) funcione mesmo quando a
     * conexao foi aberta sem esquema — antes dava "No database selected".
     */
    default void setDefaultSchema(String schema) {
        // implementacoes sem conexao principal nao precisam fazer nada
    }

    /**
     * A senha do usuario foi trocada com a conexao aberta: as PROXIMAS
     * conexoes do pool passam a usar a senha nova (as ja abertas continuam
     * validas). Sem isto, o pool tentaria reconectar com a senha antiga.
     */
    default void updatePassword(String newPassword) {
        // implementacoes sem pool nao precisam fazer nada
    }

    /** Perfil usado na ultima chamada a {@link #open}, ou {@code null} se nunca conectado. */
    ConnectionProfile profile();

    @Override
    void close();
}
