package com.nureal.ide.compartilhado.concorrencia;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Executores do app, no lugar do executor padrao do {@code SwingWorker}
 * (um pool UNICO de 10 threads para o app inteiro): com algumas consultas
 * longas abertas em terminais diferentes, esse pool enchia e qualquer outro
 * trabalho de fundo (proxima pagina, abrir esquema, contar total) ficava na
 * fila — a interface parecia travada sem estar.
 *
 * <ul>
 *   <li>{@link #QUERIES}: execucao de SQL e leitura de resultados. Sem
 *       limite fixo — cada terminal tem sua propria conexao e nunca deve
 *       esperar outro terminal terminar.</li>
 *   <li>{@link #LOCAL_IO}: arquivos locais (historico, sessao). Uma thread,
 *       em ordem, para gravacoes nunca se atropelarem.</li>
 *   <li>{@link #BACKGROUND}: o resto do trabalho de fundo da interface
 *       (ver {@link Tarefas}).</li>
 * </ul>
 * Um {@code SwingWorker} e um {@code Runnable}: {@code QUERIES.execute(worker)}
 * roda o {@code doInBackground} aqui e o {@code done()} continua na EDT.
 */
public final class AppExecutors {

    public static final ExecutorService QUERIES = Executors.newCachedThreadPool(named("nureal-query"));

    public static final ExecutorService LOCAL_IO = Executors.newSingleThreadExecutor(named("nureal-io"));

    /**
     * Demais tarefas de fundo da interface (metadados, arvore de objetos,
     * esquemas, DDL, verificacao de atualizacao) — ver {@link Tarefas}. Antes
     * rodavam no pool UNICO de 10 threads do {@code SwingWorker}, disputado
     * por todas elas: com varias abas abertas, uma carga de metadados lenta
     * deixava as outras na fila e a interface parecia travada.
     */
    public static final ExecutorService BACKGROUND = Executors.newCachedThreadPool(named("nureal-bg"));

    private AppExecutors() {
    }

    private static ThreadFactory named(String prefix) {
        AtomicInteger seq = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, prefix + "-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }
}
