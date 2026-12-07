package com.nureal.ide.objetos;

import com.nureal.ide.compartilhado.ui.Avisos;

import com.nureal.ide.compartilhado.concorrencia.Tarefas;

import com.nureal.ide.ferramentas.backup.BackupRestoreDialog;
import com.nureal.ide.ferramentas.importacaocsv.CsvImportDialog;
import com.nureal.ide.ferramentas.populador.TablePopulatorDialog;
import com.nureal.ide.janela.Conexao;
import com.nureal.ide.janela.MainWindow;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;

import com.nureal.ide.ferramentas.backup.BackupPort;
import com.nureal.ide.ferramentas.backup.MySqlDumpRunner;
import com.nureal.ide.dialeto.DatabaseDialect;
import com.nureal.ide.dialeto.ProviderType;
import com.nureal.ide.resultados.exportacao.CsvUtil;
import com.nureal.ide.objetos.metadados.ColumnInfo;
import com.nureal.ide.objetos.metadados.TableDetails;
import com.nureal.ide.ferramentas.populador.ForeignKeySampler;

/**
 * Backup/restauracao (mysqldump) e importacao de CSV — extraido do
 * {@code Session} interno de {@link ObjectExplorerController} (SPEC-0008
 * Etapa 3: arquivo tinha passado dos 1200 linhas que a propria spec exige
 * dividir). As duas operacoes tem em comum mover dados em MASSA para
 * dentro/fora do banco — cada uma tem exatamente UM ponto de chamada em
 * {@link ObjectExplorerController} (menu de contexto), sem nenhum outro
 * acoplamento alem da referencia de volta pro {@code owner} (mesmo padrao
 * ja usado por {@code ObjectExplorerController} pra {@link MainWindow}).
 */
final class ObjectDataTransfer {

    private final MainWindow owner;
    private final BackupPort backupPort = new MySqlDumpRunner();

    ObjectDataTransfer(MainWindow owner) {
        this.owner = owner;
    }

    void openBackupRestore() {
        if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected() || owner.currentSchema() == null
                || owner.activeWorkspace().profile == null) {
            owner.statusBar().setText(" Abra um esquema antes de fazer backup/restauracao.");
            return;
        }
        var profile = owner.activeWorkspace().profile;
        if (profile.provider() != null && profile.provider() != ProviderType.MYSQL) {
            Avisos.mensagem(owner,
                    "Backup/restauracao usa mysqldump/mysql e, por enquanto, só esta disponível para conexões MySQL.",
                    "Backup / Restauração", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String schemaName = owner.currentSchema().name();
        MySqlDumpRunner.ConnectionTarget target = new MySqlDumpRunner.ConnectionTarget(
                profile.host(), profile.port(), profile.user(), profile.password());
        List<String> tableNames = new ArrayList<>();
        for (var t : owner.currentSchema().tables()) {
            tableNames.add(t.name());
        }
        BackupRestoreDialog.open(owner, schemaName, target, tableNames,
                (options, outputFile, onLogLine, onDone, onError) ->
                        runBackup(options, outputFile, onLogLine, onDone, onError),
                (options, inputFile, onLogLine, onDone, onError) ->
                        runRestore(options, inputFile, onLogLine, onDone, onError));
    }

    private void runBackup(MySqlDumpRunner.BackupOptions options, java.nio.file.Path outputFile,
            java.util.function.Consumer<String> onLogLine, java.util.function.Consumer<MySqlDumpRunner.RunResult> onDone,
            java.util.function.Consumer<Exception> onError) {
        Tarefas.emSegundoPlano(new SwingWorker<MySqlDumpRunner.RunResult, String>() {
            @Override
            protected MySqlDumpRunner.RunResult doInBackground() throws Exception {
                return backupPort.backup(options, outputFile, this::publish);
            }

            @Override
            protected void process(List<String> chunks) {
                for (String line : chunks) {
                    onLogLine.accept(line);
                }
            }

            @Override
            protected void done() {
                try {
                    onDone.accept(get());
                } catch (java.util.concurrent.ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    onError.accept(cause instanceof Exception e2 ? e2 : ex);
                } catch (Exception ex) {
                    onError.accept(ex);
                }
            }
        });
    }

    private void runRestore(MySqlDumpRunner.RestoreOptions options, java.nio.file.Path inputFile,
            java.util.function.Consumer<String> onLogLine, java.util.function.Consumer<MySqlDumpRunner.RunResult> onDone,
            java.util.function.Consumer<Exception> onError) {
        Tarefas.emSegundoPlano(new SwingWorker<MySqlDumpRunner.RunResult, String>() {
            @Override
            protected MySqlDumpRunner.RunResult doInBackground() throws Exception {
                return backupPort.restore(options, inputFile, this::publish);
            }

            @Override
            protected void process(List<String> chunks) {
                for (String line : chunks) {
                    onLogLine.accept(line);
                }
            }

            @Override
            protected void done() {
                try {
                    onDone.accept(get());
                } catch (java.util.concurrent.ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    onError.accept(cause instanceof Exception e2 ? e2 : ex);
                } catch (Exception ex) {
                    onError.accept(ex);
                }
            }
        });
    }

    void importCsv(ObjectExplorerController.ObjNode obj) {
        if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected() || owner.currentSchema() == null) {
            owner.statusBar().setText(" Abra um esquema antes de importar CSV.");
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Importar CSV para \"" + obj.name() + "\"");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Arquivo CSV (*.csv)", "csv"));
        if (fc.showOpenDialog(owner) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = fc.getSelectedFile();
        Conexao ws = owner.activeWorkspace();
        String schemaName = owner.currentSchema().name();
        List<ColumnInfo> tableColumns = obj.table() != null ? obj.table().columns() : List.of();
        owner.statusBar().setText(" Lendo " + file.getName() + "...");
        Tarefas.emSegundoPlano(new SwingWorker<Object[], Void>() {
            @Override
            protected Object[] doInBackground() throws Exception {
                List<String> headers = null;
                List<String[]> rows = new ArrayList<>();
                try (java.io.BufferedReader reader = java.nio.file.Files.newBufferedReader(file.toPath(),
                        java.nio.charset.StandardCharsets.UTF_8)) {
                    for (List<String> fields : CsvUtil.readAll(reader)) {
                        if (headers == null) {
                            headers = fields;
                        } else {
                            rows.add(fields.toArray(new String[0]));
                        }
                    }
                }
                return new Object[] { headers == null ? List.of() : headers, rows };
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                try {
                    Object[] result = get();
                    List<String> headers = (List<String>) result[0];
                    List<String[]> rows = (List<String[]>) result[1];
                    owner.statusBar().setText(" Pronto.");
                    if (rows.isEmpty()) {
                        Avisos.mensagem(owner,
                                "O arquivo não tem linhas de dados (só cabecalho, ou esta vazio).",
                                "Importar CSV", JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                    CsvImportDialog.open(owner, schemaName, obj.name(), tableColumns, headers, rows,
                            (schema, tableName, targetColumns, csvRows, onProgress, onOk, onErr) -> runCsvImport(ws,
                                    schema, tableName, targetColumns, csvRows, onProgress, onOk, onErr));
                } catch (Exception ex) {
                    owner.statusBar().setText(" Falha ao ler o arquivo CSV.");
                    Avisos.mensagem(owner, "Falha ao ler o arquivo:\n" + ex.getMessage(),
                            "Importar CSV", JOptionPane.ERROR_MESSAGE);
                }
            }
        });
    }

    private void runCsvImport(Conexao ws, String schema, String table, List<String> columns, List<String[]> rows,
            java.util.function.IntConsumer onProgress, Runnable onSuccess,
            java.util.function.Consumer<Exception> onErr) {
        Tarefas.emSegundoPlano(new SwingWorker<Void, Integer>() {
            private static final int BATCH_SIZE = 500;

            @Override
            protected Void doInBackground() throws Exception {
                Connection conn = ws.mgr.getConnection();
                boolean prevAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);
                DatabaseDialect dialect = ws.mgr.dialect();
                StringBuilder sql = new StringBuilder("INSERT INTO ")
                        .append(dialect.quoteIdentifier(schema)).append('.').append(dialect.quoteIdentifier(table))
                        .append(" (");
                for (int i = 0; i < columns.size(); i++) {
                    sql.append(i > 0 ? ", " : "").append(dialect.quoteIdentifier(columns.get(i)));
                }
                sql.append(") VALUES (");
                for (int i = 0; i < columns.size(); i++) {
                    sql.append(i > 0 ? ", ?" : "?");
                }
                sql.append(')');
                try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                    int inBatch = 0;
                    for (int r = 0; r < rows.size(); r++) {
                        String[] row = rows.get(r);
                        for (int c = 0; c < columns.size(); c++) {
                            String value = c < row.length ? row[c] : null;
                            if (value == null || value.isEmpty()) {
                                ps.setNull(c + 1, java.sql.Types.VARCHAR);
                            } else {
                                ps.setString(c + 1, value);
                            }
                        }
                        ps.addBatch();
                        inBatch++;
                        if (inBatch >= BATCH_SIZE) {
                            ps.executeBatch();
                            inBatch = 0;
                        }
                        publish(r + 1);
                    }
                    if (inBatch > 0) {
                        ps.executeBatch();
                    }
                    conn.commit();
                } catch (Exception ex) {
                    conn.rollback();
                    throw ex;
                } finally {
                    conn.setAutoCommit(prevAutoCommit);
                }
                return null;
            }

            @Override
            protected void process(List<Integer> chunks) {
                if (!chunks.isEmpty()) {
                    onProgress.accept(chunks.get(chunks.size() - 1));
                }
            }

            @Override
            protected void done() {
                try {
                    get();
                    onSuccess.run();
                } catch (java.util.concurrent.ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    onErr.accept(cause instanceof Exception e2 ? e2 : ex);
                } catch (Exception ex) {
                    onErr.accept(ex);
                }
            }
        });
    }

    /**
     * "Popular tabela...": carrega estrutura+amostra de FK ANTES de abrir o
     * dialogo — mesmo padrao de {@code ObjectDdlActions#alterTable} (o
     * SwingWorker busca o que precisa, o dialogo so aparece com os dados
     * prontos, sem precisar carregar nada em segundo plano DEPOIS de
     * aberto).
     */
    void populateTable(ObjectExplorerController.ObjNode obj) {
        if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected()
                || owner.currentSchema() == null) {
            owner.statusBar().setText(" Abra um esquema antes de popular uma tabela.");
            return;
        }
        Conexao ws = owner.activeWorkspace();
        String schemaName = owner.currentSchema().name();
        String tableName = obj.name();
        owner.statusBar().setText(" Carregando estrutura de \"" + tableName + "\"...");
        Tarefas.emSegundoPlano(new SwingWorker<Object[], Void>() {
            @Override
            protected Object[] doInBackground() throws Exception {
                Connection conn = ws.mgr.getConnection();
                TableDetails details = owner.metadataService().loadTableDetails(conn, schemaName, tableName);
                Map<String, List<Object>> amostrasFk = ForeignKeySampler.amostrar(conn, owner.dialect(),
                        details.foreignKeys());
                return new Object[] { details, amostrasFk };
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                try {
                    Object[] result = get();
                    TableDetails details = (TableDetails) result[0];
                    Map<String, List<Object>> amostrasFk = (Map<String, List<Object>>) result[1];
                    owner.statusBar().setText(" Pronto.");
                    TablePopulatorDialog.open(owner, ws, schemaName, tableName, details, amostrasFk);
                } catch (Exception ex) {
                    owner.showError("Falha ao carregar estrutura da tabela", ex);
                    owner.statusBar().setText(" Falha ao carregar estrutura da tabela.");
                }
            }
        });
    }
}
