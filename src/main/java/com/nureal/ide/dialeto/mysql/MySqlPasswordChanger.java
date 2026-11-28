package com.nureal.ide.dialeto.mysql;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import com.nureal.ide.conexao.ConnectionProfile;
import com.nureal.ide.dialeto.PasswordChangeCapability;

/**
 * Troca da senha do proprio usuario no MySQL e no MariaDB, em QUALQUER
 * versao, inclusive com a senha ja expirada.
 * <p>
 * Senha expirada: o servidor so aceita a conexao em "modo restrito"
 * (sandbox) se o cliente avisar que sabe lidar com isso — no Connector/J,
 * {@code disconnectOnExpiredPasswords=false}. Nesse modo so os comandos de
 * troca de senha funcionam (erro 1820 para o resto). Sem o aviso, o login
 * falha com o erro 1862.
 * <p>
 * Comandos tentados em ordem, ate um funcionar (cada versao aceita um):
 * <ol>
 * <li>{@code ALTER USER USER() IDENTIFIED BY '...'} — MySQL 5.7.6+, 8.x, 9.x;</li>
 * <li>{@code SET PASSWORD = '...'} — MySQL 5.7.6+ (texto puro);</li>
 * <li>{@code SET PASSWORD = PASSWORD('...')} — MySQL 5.6/5.7 antigos e MariaDB
 * (que no modo restrito so aceita SET).</li>
 * </ol>
 * Barra invertida: o significado de {@code \} dentro de '...' depende do
 * sql_mode. Quando o servidor permite {@code SET} na sessao, liga
 * NO_BACKSLASH_ESCAPES so nesta conexao descartavel e a senha vai literal;
 * senao, assume o modo padrao (barra escapada). Quem chama confirma depois
 * entrando com a senha nova.
 */
final class MySqlPasswordChanger {

    private MySqlPasswordChanger() {
    }

    static boolean isPasswordExpired(Throwable error) {
        return PasswordChangeCapability.anyInChain(error, t -> {
            if (t instanceof SQLException sql && (sql.getErrorCode() == 1820 || sql.getErrorCode() == 1862)) {
                return true;
            }
            String m = (t.getMessage() == null) ? "" : t.getMessage().toLowerCase(Locale.ROOT);
            return m.contains("password has expired") || m.contains("must reset your password")
                    || m.contains("must set password") || m.contains("expired password");
        });
    }

    static void change(MySqlDialect dialect, ConnectionProfile profile, String newPassword) throws SQLException {
        // Sem banco na URL: no modo restrito nem o "USE" do banco e permitido.
        ConnectionProfile noSchema = new ConnectionProfile(profile.name(), profile.host(), profile.port(), "",
                profile.user(), profile.password(), profile.savePassword(), profile.provider(),
                profile.environment());
        String url = dialect.buildJdbcUrl(noSchema);
        Properties props = new Properties();
        if (profile.user() != null) {
            props.setProperty("user", profile.user());
        }
        props.setProperty("password", profile.password() == null ? "" : profile.password());
        props.setProperty("disconnectOnExpiredPasswords", "false");
        props.setProperty("connectTimeout", "10000");

        try (Connection conn = DriverManager.getConnection(url, props); Statement st = conn.createStatement()) {
            boolean literalBackslash = tryExecute(st, "SET SESSION sql_mode = 'NO_BACKSLASH_ESCAPES'") == null;
            String literal = literal(newPassword, literalBackslash);
            List<String> attempts = List.of(
                    "ALTER USER USER() IDENTIFIED BY " + literal,
                    "SET PASSWORD = " + literal,
                    "SET PASSWORD = PASSWORD(" + literal + ")");
            List<SQLException> failures = new ArrayList<>();
            for (String sql : attempts) {
                SQLException failure = tryExecute(st, sql);
                if (failure == null) {
                    return;
                }
                failures.add(failure);
            }
            SQLException first = failures.get(0);
            SQLException last = failures.get(failures.size() - 1);
            SQLException error = new SQLException("O servidor recusou a troca de senha: " + last.getMessage(),
                    last.getSQLState(), last.getErrorCode(), last);
            for (SQLException f : failures) {
                if (f != last) {
                    error.addSuppressed(f);
                }
            }
            if (first != last) {
                error.setNextException(first);
            }
            throw error;
        }
    }

    /** Executa; devolve o erro em vez de lancar (para tentar o proximo comando). */
    private static SQLException tryExecute(Statement st, String sql) {
        try {
            st.execute(sql);
            return null;
        } catch (SQLException ex) {
            return ex;
        }
    }

    /** Literal de string MySQL para a senha (ver javadoc da classe sobre a barra invertida). */
    static String literal(String value, boolean backslashIsLiteral) {
        String v = value.replace("'", "''");
        if (!backslashIsLiteral) {
            v = v.replace("\\", "\\\\");
        }
        return "'" + v + "'";
    }
}
