package com.nureal.ide.conexao;

import com.nureal.ide.dialeto.ProviderType;

/**
 * Dados de uma conexao com o banco. Imutavel.
 *
 * savePassword indica se a senha deve ser PERSISTIDA no arquivo de conexoes.
 * Ele nao afeta a sessao atual: se houver senha em memoria, ela e usada.
 *
 * provider identifica o SGBD desta conexao (ver {@code DriverRegistry}) —
 * cada {@code Conexao}/workspace resolve seu proprio {@code DatabaseDialect}
 * a partir deste campo, em vez de todas compartilharem um dialeto global
 * fixo. Conexoes salvas antes deste campo existir (ver
 * {@code ConnectionStore}) resolvem para MYSQL.
 *
 * environment (desenvolvimento/homologacao/producao) colore a conexao na
 * interface e, em producao, exige confirmacao extra antes de escritas.
 */
public record ConnectionProfile(
        String name,
        String host,
        int port,
        String schema,
        String user,
        String password,
        boolean savePassword,
        ProviderType provider,
        Environment environment) {

    public ConnectionProfile {
        if (environment == null) {
            environment = Environment.inferFromName(name);
        }
    }

    /** Sem ambiente explicito: deduzido do nome (ver {@link Environment#inferFromName}). */
    public ConnectionProfile(String name, String host, int port, String schema, String user, String password,
            boolean savePassword, ProviderType provider) {
        this(name, host, port, schema, user, password, savePassword, provider, null);
    }

    public static ConnectionProfile mysqlDefault() {
        return new ConnectionProfile("Local MySQL", "localhost", 3306, "test", "root", "", false, ProviderType.MYSQL);
    }

    /** Copia trocando apenas a senha (usado ao informar a senha em tempo de conexao). */
    public ConnectionProfile withPassword(String newPassword) {
        return new ConnectionProfile(name, host, port, schema, user, newPassword, savePassword, provider, environment);
    }

    /** Precisa pedir a senha antes de conectar quando nao ha senha em memoria. */
    public boolean needsPasswordPrompt() {
        return password == null || password.isEmpty();
    }

    /** Rotulo curto para listas. */
    public String label() {
        return name + "  (" + user + "@" + host + ":" + port + "/" + schema + ")";
    }
}
