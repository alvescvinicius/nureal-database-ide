package com.nureal.ide.compartilhado.memoria;

/**
 * Freio de memoria para leituras grandes ("Carregar tudo", paginacao por
 * rolagem): antes de buscar mais linhas, pergunta se a memoria da JVM ainda
 * comporta. Sem isto, carregar um resultado de milhoes de linhas terminava
 * em {@link OutOfMemoryError} — numa aplicacao Swing isso deixa a janela
 * inteira num estado imprevisivel (threads mortas, telas que nao repintam).
 * <p>
 * A medida crua ({@code total - free}) inclui lixo ainda nao coletado, entao
 * so quando ela passa do limite e que se pede uma coleta e mede de novo —
 * no maximo uma vez a cada {@link #GC_INTERVAL_MS}, para nunca virar um
 * {@code System.gc()} por lote.
 */
public final class MemoryGuard {

    /** Fracao do heap maximo a partir da qual a leitura para. */
    static final double LIMIT = 0.80;

    private static final long GC_INTERVAL_MS = 10_000;

    /** Mensagem padrao mostrada quando a leitura para por falta de memoria. */
    public static final String LOW_MEMORY_MESSAGE = "memoria da aplicacao quase cheia";

    private static volatile long lastGcMillis;

    private MemoryGuard() {
    }

    /** {@code true} se a memoria em uso (depois de descontar o lixo) passou de {@link #LIMIT} do maximo. */
    public static boolean isLow() {
        Runtime rt = Runtime.getRuntime();
        long max = rt.maxMemory();
        if (max == Long.MAX_VALUE || max <= 0) {
            return false; // sem limite conhecido
        }
        if (usedFraction(rt, max) < LIMIT) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - lastGcMillis >= GC_INTERVAL_MS) {
            lastGcMillis = now;
            System.gc();
        }
        return usedFraction(rt, max) >= LIMIT;
    }

    private static double usedFraction(Runtime rt, long max) {
        return (double) (rt.totalMemory() - rt.freeMemory()) / max;
    }

    /** Texto curto com o uso atual (ex.: "1,2 de 2,0 GB"), para mensagens ao usuario. */
    public static String usageLabel() {
        Runtime rt = Runtime.getRuntime();
        double gb = 1024.0 * 1024 * 1024;
        return String.format(new java.util.Locale("pt", "BR"), "%.1f de %.1f GB",
                (rt.totalMemory() - rt.freeMemory()) / gb, rt.maxMemory() / gb);
    }
}
