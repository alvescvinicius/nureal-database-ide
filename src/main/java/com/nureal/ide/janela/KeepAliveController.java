package com.nureal.ide.janela;

import java.awt.Component;
import java.sql.Statement;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.JOptionPane;
import javax.swing.Timer;

import com.nureal.ide.compartilhado.concorrencia.AppExecutors;
import com.nureal.ide.compartilhado.log.AppLogger;
import com.nureal.ide.compartilhado.ui.Avisos;
import com.nureal.ide.conexao.ConexaoAtivaPort;
import com.nureal.ide.conexao.ConnectionManager;
import com.nureal.ide.conexao.TerminalSessions;

/**
 * Keep-alive das conexoes: a cada intervalo, se ligado, roda o
 * {@code keepAliveQuery} do dialeto (ex.: "SELECT 1") em toda conexao aberta
 * e ociosa ha pelo menos esse intervalo — mantem a sessao viva no banco e em
 * firewalls/proxies que derrubam conexoes paradas. Intervalo configuravel
 * porque o padrao antigo fixo de 4 minutos podia ser maior que o corte real
 * de alguns ambientes.
 *
 * <p>Saiu de {@code MainWindow} sem mudar o comportamento. Preferencias
 * (ligado/intervalo) continuam gravadas junto com as demais da janela, via
 * {@code onChanged}.
 */
final class KeepAliveController {

    /**
     * Granularidade FIXA do relogio: o {@code Timer} roda sempre a cada 5 s, e
     * {@link #ping} decide, a cada tick, quais conexoes ja estao ociosas o
     * bastante — permite trocar o intervalo em tempo real sem recriar o Timer.
     */
    private static final int TICK_MS = 5_000;

    /** Menor intervalo aceito (evita zerar sem querer e martelar o banco). */
    static final int MIN_SECONDS = 5;

    private final Component owner;
    private final Supplier<Collection<Conexao>> workspaces;
    private final TerminalSessions terminalSessions;
    /** Grava as preferencias da janela (ligado/intervalo fazem parte delas). */
    private final Runnable onChanged;
    /** Mensagem na barra de status / aviso flutuante. */
    private final Consumer<String> status;

    private boolean enabled;
    private int intervalMs;
    private Timer timer;

    KeepAliveController(Component owner, Supplier<Collection<Conexao>> workspaces, TerminalSessions terminalSessions,
            Runnable onChanged, Consumer<String> status) {
        this.owner = owner;
        this.workspaces = workspaces;
        this.terminalSessions = terminalSessions;
        this.onChanged = onChanged;
        this.status = status;
        this.intervalMs = UiPreferences.DEFAULT_KEEP_ALIVE_SECONDS * 1000;
    }

    /** Estado lido das preferencias salvas (antes de {@link #start}). */
    void load(boolean enabled, int intervalSeconds) {
        this.enabled = enabled;
        this.intervalMs = Math.max(MIN_SECONDS, intervalSeconds) * 1000;
    }

    boolean isEnabled() {
        return enabled;
    }

    int intervalSeconds() {
        return intervalMs / 1000;
    }

    /** Timer unico, sempre rodando enquanto a janela existe; so age quando ligado. */
    void start() {
        timer = new Timer(TICK_MS, e -> {
            if (enabled) {
                ping();
            }
        });
        timer.start();
    }

    void stop() {
        if (timer != null) {
            timer.stop();
        }
    }

    /**
     * Ping em TODA conexao aberta (de qualquer aba, nao so a ativa) ociosa ha
     * pelo menos o intervalo — ver {@code Conexao#lastActivityMillis},
     * atualizado a cada execucao real. Sempre fora da EDT; falhas so vao para
     * o log (a proxima execucao real revela o problema, se persistir).
     */
    private void ping() {
        long now = System.currentTimeMillis();
        for (Conexao w : workspaces.get()) {
            if (w.profile() == null || !w.mgr().isConnected()) {
                continue;
            }
            if (now - w.lastActivityMillis() < intervalMs) {
                continue; // teve atividade de verdade recente, nao precisa de ping
            }
            w.setLastActivityMillis(now); // evita reenviar no proximo tick se a rede estiver lenta
            ConexaoAtivaPort mgr = w.mgr();
            AppExecutors.QUERIES.execute(() -> {
                try {
                    if (mgr.isConnected()) {
                        // getConnection() ja testa e, se o firewall derrubou a
                        // conexao de metadados, troca por uma nova.
                        try (Statement st = mgr.getConnection().createStatement()) {
                            st.setQueryTimeout(ConnectionManager.VALIDATION_TIMEOUT_SECONDS);
                            st.execute(mgr.dialect().keepAliveQuery());
                        }
                    }
                } catch (Exception ex) {
                    AppLogger.fine("Keep-alive falhou para " + w.name() + ": " + ex.getMessage(), ex);
                }
            });
        }
        // Conexoes dedicadas dos terminais: ficam emprestadas o tempo todo,
        // entao o keep-alive do pool nao as alcanca.
        int ms = intervalMs;
        AppExecutors.QUERIES.execute(() -> terminalSessions.keepAlive(ms));
    }

    /** Intervalo atual por extenso: segundos abaixo de 1 min, senao minutos. */
    String intervalLabel() {
        int seconds = intervalMs / 1000;
        if (seconds < 60) {
            return seconds + "s";
        }
        if (seconds % 60 == 0) {
            return (seconds / 60) + " min";
        }
        return String.format(java.util.Locale.ROOT, "%.1f min", seconds / 60.0);
    }

    /** Liga/desliga (checkbox no menu de configuracoes). */
    void toggle() {
        enabled = !enabled;
        onChanged.run();
        status.accept(enabled
                ? " Keep-alive de conexao ativado (SELECT de teste a cada " + intervalLabel() + " de ociosidade)."
                : " Keep-alive de conexão desativado.");
    }

    /** Pede o novo intervalo, em segundos (vale ja no proximo tick). */
    void configureInterval() {
        String input = Avisos.perguntar(owner, "Intervalo do keep-alive, em segundos (ex.: 60 = 1 minuto):",
                intervalMs / 1000);
        if (input == null) {
            return; // cancelado
        }
        int seconds;
        try {
            seconds = Integer.parseInt(input.trim());
        } catch (NumberFormatException ex) {
            Avisos.mensagem(owner, "Digite um número inteiro de segundos.", "Intervalo inválido",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (seconds < MIN_SECONDS) {
            Avisos.mensagem(owner, "O intervalo mínimo e " + MIN_SECONDS + " segundos.", "Intervalo inválido",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        intervalMs = seconds * 1000;
        onChanged.run();
        status.accept(" Intervalo do keep-alive definido para " + intervalLabel() + ".");
    }
}
