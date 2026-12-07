package com.nureal.ide.compartilhado.concorrencia;

import javax.swing.SwingWorker;

/**
 * Ponto UNICO para disparar uma {@link SwingWorker} da interface: roda o
 * {@code doInBackground} em {@link AppExecutors#BACKGROUND} (o {@code done()}
 * continua na EDT, como sempre). Use no lugar de {@code worker.execute()},
 * que manda para o pool padrao do Swing — ver javadoc de {@link AppExecutors}.
 */
public final class Tarefas {

    private Tarefas() {
    }

    /** Inicia {@code worker} em segundo plano e o devolve (para cancelar/consultar depois, se preciso). */
    public static <W extends SwingWorker<?, ?>> W emSegundoPlano(W worker) {
        AppExecutors.BACKGROUND.execute(worker);
        return worker;
    }
}
