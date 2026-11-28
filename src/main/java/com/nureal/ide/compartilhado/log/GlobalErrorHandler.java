package com.nureal.ide.compartilhado.log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

/**
 * Rede de seguranca para erros que escapam de qualquer tratamento (na
 * interface ou em threads de fundo). Sem isto, um erro inesperado ia so para
 * o console (que o usuario nao ve) e a acao em curso simplesmente "nao
 * acontecia", sem explicacao.
 * <p>
 * Agora todo erro nao tratado:
 * <ul>
 * <li>vai para o log ({@code ~/.nureal-ide/nureal-ide.log}) com a pilha
 * completa;</li>
 * <li>vira um aviso DISCRETO na interface (o toast da janela, via
 * {@link #setNotifier}) — nunca um dialogo que trava a tela; o mesmo erro
 * repetido em sequencia (ex.: a cada repintura) avisa uma vez so;</li>
 * <li>nao derruba a aplicacao: a fila de eventos do Swing continua
 * atendendo cliques normalmente.</li>
 * </ul>
 */
public final class GlobalErrorHandler {

    /** Intervalo minimo entre dois avisos do MESMO erro. */
    static final long REPEAT_WINDOW_MS = 15_000L;

    private static volatile Consumer<String> notifier = message -> { };
    private static final Map<String, Long> lastNotified = new ConcurrentHashMap<>();

    private GlobalErrorHandler() {
    }

    /** Instala o tratador para todas as threads (inclusive a da interface). Chamado no inicio de {@code App.main}. */
    public static void install() {
        Thread.setDefaultUncaughtExceptionHandler(GlobalErrorHandler::handle);
    }

    /** Para onde vao os avisos (chamado na EDT) — a janela principal liga isto ao toast dela. */
    public static void setNotifier(Consumer<String> target) {
        notifier = (target != null) ? target : message -> { };
    }

    static void handle(Thread thread, Throwable error) {
        if (error == null) {
            return;
        }
        String where = (thread != null) ? thread.getName() : "?";
        try {
            AppLogger.severe("Erro nao tratado (thread " + where + ")", error);
        } catch (Throwable ignored) {
            // nem o log pode derrubar o tratador
        }
        String message = userMessage(error);
        if (message == null || !shouldNotify(error)) {
            return;
        }
        Consumer<String> target = notifier;
        try {
            SwingUtilities.invokeLater(() -> {
                try {
                    target.accept(message);
                } catch (Throwable ignored) {
                    // o aviso e opcional
                }
            });
        } catch (Throwable ignored) {
            // durante o encerramento a fila de eventos pode nao existir mais
        }
    }

    /** {@code false} para repeticoes do mesmo erro dentro de {@link #REPEAT_WINDOW_MS}. */
    static boolean shouldNotify(Throwable error) {
        String key = error.getClass().getName() + ":" + error.getMessage();
        long now = System.currentTimeMillis();
        Long previous = lastNotified.put(key, now);
        if (lastNotified.size() > 200) {
            lastNotified.clear();
        }
        return previous == null || now - previous >= REPEAT_WINDOW_MS;
    }

    /** Texto curto para o usuario; {@code null} quando nao vale avisar. */
    static String userMessage(Throwable error) {
        if (error instanceof OutOfMemoryError) {
            return " Memoria insuficiente: feche abas de resultado grandes ou carregue menos linhas por vez.";
        }
        String detail = error.getMessage();
        if (detail == null || detail.isBlank()) {
            detail = error.getClass().getSimpleName();
        } else if (detail.length() > 140) {
            detail = detail.substring(0, 137) + "...";
        }
        return " Um erro inesperado foi contornado (" + detail + "). A acao pode nao ter sido concluida;"
                + " detalhes em ~/.nureal-ide/nureal-ide.log";
    }
}
