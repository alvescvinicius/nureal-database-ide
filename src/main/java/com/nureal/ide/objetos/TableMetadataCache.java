package com.nureal.ide.objetos;

import com.nureal.ide.compartilhado.concorrencia.Tarefas;

import com.nureal.ide.conexao.ConexaoAtivaPort;
import com.nureal.ide.compartilhado.log.AppLogger;
import com.nureal.ide.objetos.metadados.TableDetails;

import javax.swing.SwingWorker;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cache (por sessao) dos metadados completos de uma tabela — {@link TableDetails}:
 * colunas (com PK/comentario/nullable), indices e chaves estrangeiras —
 * carregados sob demanda em segundo plano.
 *
 * Generaliza o antigo "fkCache" que existia so para o indicador de FK do
 * cabecalho: agora a MESMA chamada a {@code DatabaseDialect#loadTableDetails}
 * tambem alimenta o {@link ColumnMetadataPopup}, sem nenhum round-trip extra
 * ao banco. Cada tabela e carregada no maximo uma vez por sessao (por
 * schema+tabela); chamadas repetidas so leem o cache. Resolve o dialeto a
 * partir do {@link ConexaoAtivaPort} recebido em cada chamada (nao guarda um
 * {@code MetadataRepository} fixo) — assim duas conexoes simultaneas a
 * bancos diferentes cada uma le metadados com o driver certo.
 */
public final class TableMetadataCache {

    private final Map<String, TableDetails> cache = new ConcurrentHashMap<>();
    private final Set<String> loading = ConcurrentHashMap.newKeySet();
    /**
     * Quem pediu cada tabela enquanto ela carregava — TODOS sao avisados no
     * fim. Antes so o PRIMEIRO pedido era lembrado: um segundo pedido da
     * mesma tabela durante a carga (a arvore de objetos olhando a tabela, a
     * grade sendo remontada ao trocar de aba/zoom/tema, duas abas de
     * resultado da mesma tabela) nunca era avisado — e era assim que o
     * "Ativar edicao" as vezes simplesmente nao aparecia.
     */
    private final Map<String, List<Runnable>> waiting = new ConcurrentHashMap<>();
    /**
     * Quando a ultima carga de cada tabela FALHOU. Antes a falha virava
     * "tabela sem colunas/PK" no cache ate reiniciar o app (uma queda de
     * rede momentanea desligava a edicao daquela tabela pela sessao toda);
     * agora vale so por {@link #RETRY_AFTER_FAILURE_MS} — o suficiente para
     * nao ficar tentando em loop.
     */
    private final Map<String, Long> failedAt = new ConcurrentHashMap<>();

    static final long RETRY_AFTER_FAILURE_MS = 30_000;

    private static final TableDetails EMPTY = new TableDetails(List.of(), List.of(), List.of());

    private static String key(String schema, String table) {
        return ((schema == null ? "" : schema) + "." + table).toLowerCase(Locale.ROOT);
    }

    /**
     * Descarta tudo o que ja foi carregado. Chamado apos DDL estrutural (ou
     * refresh manual do navegador de objetos): sem isto, a tela de
     * propriedades de uma tabela alterada (colunas/PK/indices/FKs) continua
     * mostrando os dados de ANTES do ALTER/DROP ate o app ser reiniciado,
     * mesmo que a arvore de objetos em si ja tenha sido atualizada.
     */
    void clear() {
        cache.clear();
        failedAt.clear();
    }

    /**
     * Detalhes ja conhecidos da tabela, ou {@code null} se ainda nao
     * carregados — nesse caso a carga e disparada em segundo plano e
     * {@code onLoaded} e chamado quando ela terminar (para o chamador
     * reconsultar o cache e atualizar a UI).
     */
    public TableDetails get(ConexaoAtivaPort connectionManager, String schema, String table, Runnable onLoaded) {
        String cacheKey = key(schema, table);
        TableDetails cached = cache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        Long failed = failedAt.get(cacheKey);
        if (failed != null && System.currentTimeMillis() - failed < RETRY_AFTER_FAILURE_MS) {
            return EMPTY; // falhou ha pouco: nao insiste agora (e nao entra em loop com o callback)
        }
        loadAsync(connectionManager, schema, table, onLoaded);
        return null;
    }

    private void loadAsync(ConexaoAtivaPort connectionManager, String schema, String table, Runnable onLoaded) {
        String cacheKey = key(schema, table);
        synchronized (this) {
            if (onLoaded != null) {
                waiting.computeIfAbsent(cacheKey, k -> new ArrayList<>()).add(onLoaded);
            }
            if (!loading.add(cacheKey)) {
                return; // ja esta carregando: este pedido sera avisado junto com os outros
            }
        }
        if (schema == null || !connectionManager.isConnected()) {
            synchronized (this) {
                loading.remove(cacheKey);
                waiting.remove(cacheKey);
            }
            return;
        }
        Tarefas.emSegundoPlano(new SwingWorker<TableDetails, Void>() {
            @Override
            protected TableDetails doInBackground() throws Exception {
                Connection conn = connectionManager.getConnection();
                // Dialeto DESTA conexao (nao um MetadataRepository fixo
                // guardado pelo cache): duas conexoes simultaneas a bancos
                // diferentes cada uma le metadados do jeito certo (ver bug
                // corrigido em ComposicaoRaiz/MainWindow#metadataService).
                return connectionManager.dialect().loadTableDetails(conn, schema, table);
            }

            @Override
            protected void done() {
                try {
                    cache.put(cacheKey, get());
                    failedAt.remove(cacheKey);
                } catch (Exception ex) {
                    AppLogger.warning("Falha ao carregar metadados da tabela " + cacheKey, ex);
                    failedAt.put(cacheKey, System.currentTimeMillis());
                }
                List<Runnable> callbacks;
                synchronized (TableMetadataCache.this) {
                    loading.remove(cacheKey);
                    callbacks = waiting.remove(cacheKey);
                }
                if (callbacks != null) {
                    for (Runnable callback : callbacks) {
                        try {
                            callback.run();
                        } catch (RuntimeException ex) {
                            // um aviso com erro nao pode impedir os demais
                            AppLogger.warning("Falha ao aplicar metadados carregados de " + cacheKey, ex);
                        }
                    }
                }
            }
        });
    }
}
