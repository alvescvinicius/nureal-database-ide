package com.nureal.ide.conexao.tela;

import com.nureal.ide.compartilhado.ui.Avisos;

import com.nureal.ide.compartilhado.concorrencia.Tarefas;

import com.nureal.ide.compartilhado.ui.DialogUtil;
import com.nureal.ide.compartilhado.designsystem.Buttons;
import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.designsystem.Spacing;
import com.nureal.ide.compartilhado.designsystem.Typography;
import com.nureal.ide.compartilhado.designsystem.dialog.DialogShell;

import com.nureal.ide.conexao.ConnectionManager;
import com.nureal.ide.conexao.ConnectionProfile;
import com.nureal.ide.conexao.Environment;
import com.nureal.ide.dialeto.ProviderType;
import com.nureal.ide.dialeto.DriverRegistry;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.function.Predicate;

/**
 * Formulario para criar ou editar uma conexao. Retorna {@code null} se
 * cancelar.
 * <p>
 * Reescrito como {@link JDialog} de verdade via {@link DialogShell} (nao
 * mais um {@code JOptionPane} generico) — mesmo motivo documentado em
 * {@code MainWindow#showConnectionsPopup}: um {@code JOptionPane} some
 * sozinho quando o {@code JPopupMenu} que o hospedava perde o foco pra ele
 * mesmo, e nao redimensiona direito quando o texto do "Testar conexao"
 * cresce. Ganha de graca, so por usar {@link DialogShell}: Esc fecha o
 * dialogo (ver {@code DialogShell#create}).
 */
public final class ConnectionEditDialog {

    private ConnectionEditDialog() {
    }

    /**
     * existing == null cria nova; caso contrario, edita.
     *
     * @param nameTaken avaliado com o nome (ja resolvido/trim) que o usuario
     *                  esta prestes a salvar; se retornar {@code true}
     *                  (ja existe OUTRA conexao com esse nome), o formulario
     *                  mostra um aviso e permanece aberto para o usuario
     *                  corrigir, em vez de fechar e deixar duas conexoes com
     *                  o mesmo nome — o que alem de confundir na lista,
     *                  quebra o indicador de "conectado" (ConnectionsPanel
     *                  guarda conexoes ativas num Set&lt;String&gt; DE NOMES:
     *                  duas conexoes com o mesmo nome aparecem ambas como
     *                  conectadas quando so uma esta).
     */
    public static ConnectionProfile show(Component parent, DriverRegistry driverRegistry, ConnectionProfile existing,
            Predicate<String> nameTaken) {
        return show(parent, driverRegistry, existing, nameTaken, null);
    }

    /**
     * Igual a {@link #show(Component, DriverRegistry, ConnectionProfile, Predicate)},
     * so com o titulo do dialogo customizavel — usado por
     * {@code ConnectionsPanel#onDuplicate}, onde {@code existing} nao e
     * {@code null} (os campos vem preenchidos com a copia) mas o dialogo
     * NAO esta editando a conexao original, entao "Editar conexao" seria
     * enganoso. {@code titleOverride} nulo cai no titulo padrao de sempre
     * ("Nova conexao"/"Editar conexao" conforme {@code existing}).
     *
     * @param driverRegistry usado so pelo botao "Testar conexao" (ver
     *                       {@link #buildTestRow}) — resolve o
     *                       {@code DatabaseDialect} certo em vez de
     *                       instanciar {@code MySqlDialect} direto (achado
     *                       numa auditoria de arquitetura: era o UNICO
     *                       outro lugar do app, alem do composition root,
     *                       que fazia isso). Hoje so MySQL esta registrado,
     *                       entao o comportamento e identico ao anterior —
     *                       mas quando este formulario ganhar um seletor de
     *                       banco, o teste ja vai resolver pelo driver
     *                       escolhido, nao mais um hardcoded.
     */
    public static ConnectionProfile show(Component parent, DriverRegistry driverRegistry, ConnectionProfile existing,
            Predicate<String> nameTaken, String titleOverride) {
        ConnectionProfile base = (existing != null) ? existing : ConnectionProfile.mysqlDefault();
        Window owner = (DialogUtil.owner(parent) instanceof Window w) ? w : null;
        String title = (titleOverride != null) ? titleOverride
                : (existing == null) ? "Nova conexão" : "Editar conexão";

        DialogShell shell = DialogShell.create(owner, title, JDialog.ModalityType.APPLICATION_MODAL);
        JDialog dialog = shell.dialog();

        ProviderType[] supported = Arrays.stream(ProviderType.values())
                .filter(driverRegistry::isSupported)
                .toArray(ProviderType[]::new);
        JComboBox<ProviderType> providerCombo = new JComboBox<>(supported);
        providerCombo.setSelectedItem(base.provider());
        providerCombo.setRenderer((list, value, index, isSelected, cellHasFocus) -> {
            JLabel label = new JLabel(providerLabel(value));
            if (isSelected) {
                label.setOpaque(true);
                label.setBackground(list.getSelectionBackground());
                label.setForeground(list.getSelectionForeground());
            }
            return label;
        });

        JTextField name = new JTextField(base.name(), 22);
        JTextField host = new JTextField(base.host(), 22);
        JTextField port = new JTextField(String.valueOf(base.port()), 22);
        JTextField schema = new JTextField(base.schema(), 22);
        JTextField user = new JTextField(base.user(), 22);
        JPasswordField password = new JPasswordField(base.password(), 22);

        // Ao trocar de banco, sugere a porta padrao do novo banco — so
        // quando a porta ainda esta em um dos defaults conhecidos (nunca
        // sobrescreve uma porta que o usuario ja customizou de proposito).
        // SQLite nao tem porta (arquivo local, sem servidor): limpa o campo
        // em vez de escrever um numero sem sentido — em branco, o proprio
        // "Salvar" trata como 3306 (ver parsePortStrict), inofensivo porque
        // SqliteDialect.buildJdbcUrl nem olha pra porta.
        providerCombo.addActionListener(e -> {
            ProviderType selected = (ProviderType) providerCombo.getSelectedItem();
            String current = port.getText().trim();
            boolean atKnownDefault = current.isEmpty()
                    || current.equals(String.valueOf(defaultPort(ProviderType.MYSQL)))
                    || current.equals(String.valueOf(defaultPort(ProviderType.POSTGRESQL)));
            if (atKnownDefault) {
                port.setText(selected == ProviderType.SQLITE ? "" : String.valueOf(defaultPort(selected)));
            }
        });
        // Texto corrigido: a senha (junto com o resto do arquivo de conexoes)
        // e cifrada de verdade com AES-256/GCM pelo LocalVault antes de ir
        // para o disco (ver ConnectionStore) — a rotulagem antiga
        // ("ofuscada, nao criptografada") datava de um prototipo anterior a
        // isso e ficou desatualizada, subestimando a seguranca real.
        JCheckBox savePassword = new JCheckBox("Salvar senha (criptografada com AES-256)",
                base.savePassword());

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(Spacing.MD, Spacing.MD, Spacing.SM, Spacing.MD));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        // SQLite: "Host" vira o caminho do arquivo .db — dois botoes
        // deixam escolher um arquivo EXISTENTE (JFileChooser em modo abrir)
        // ou apontar pra um NOVO (modo salvar, aceita digitar um nome que
        // ainda nao existe; o arquivo so e criado de fato quando a conexao
        // abre pela primeira vez, o SQLite cria sozinho). So aparecem
        // quando o banco selecionado e SQLite (ver providerCombo listener
        // logo abaixo) — nos outros bancos "Host" continua um campo de
        // texto livre, sem sentido escolher por um seletor de arquivo.
        JButton browseExisting = new JButton("Selecionar...");
        JButton browseNew = new JButton("Criar novo...");
        browseExisting.addActionListener(e -> {
            java.io.File chosen = chooseSqliteFile(dialog, host.getText().trim(), false);
            if (chosen != null) {
                host.setText(chosen.getAbsolutePath());
            }
        });
        browseNew.addActionListener(e -> {
            java.io.File chosen = chooseSqliteFile(dialog, host.getText().trim(), true);
            if (chosen != null) {
                host.setText(chosen.getAbsolutePath());
            }
        });
        JPanel hostRow = new JPanel(new java.awt.BorderLayout(Spacing.SM, 0));
        hostRow.setOpaque(false);
        hostRow.add(host, java.awt.BorderLayout.CENTER);
        JPanel sqliteButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        sqliteButtons.setOpaque(false);
        sqliteButtons.add(browseExisting);
        sqliteButtons.add(browseNew);
        hostRow.add(sqliteButtons, java.awt.BorderLayout.EAST);

        int row = 0;
        addRow(form, c, row++, "Banco:", providerCombo);
        addRow(form, c, row++, "Nome:", name);
        // Ambiente: colore a conexao na interface e, em Producao, pede
        // confirmacao extra antes de qualquer escrita.
        JComboBox<Environment> environmentCombo = new JComboBox<>(Environment.values());
        environmentCombo.setSelectedItem(base.environment());
        environmentCombo.setRenderer((list, value, index, isSelected, cellHasFocus) -> {
            JLabel label = new JLabel(value == null ? "" : value.label());
            label.setOpaque(true);
            label.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
            label.setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
            label.setForeground(isSelected ? list.getSelectionForeground() : list.getForeground());
            if (value != null) {
                label.setIcon(ConnectionsPanel.statusDot(value.color()));
            }
            return label;
        });
        environmentCombo.setToolTipText("Producao pede confirmacao antes de INSERT/UPDATE/DELETE/DDL");
        addRow(form, c, row++, "Ambiente:", environmentCombo);
        JLabel hostLabel = addRow(form, c, row++, hostLabelFor((ProviderType) providerCombo.getSelectedItem()),
                hostRow);
        addRow(form, c, row++, "Porta:", port);
        addRow(form, c, row++, "Schema (vazio = listar todos):", schema);
        addRow(form, c, row++, "Usuario:", user);
        addRow(form, c, row++, "Senha:", password);

        // SQLite: "Host" vira o caminho do arquivo .db (ver PostgresDialect
        // e SqliteDialect — cada driver reinterpreta os mesmos campos do
        // formulario do seu jeito); rotulo muda e os botoes de
        // selecionar/criar arquivo so aparecem nesse caso.
        Runnable applyProviderVisibility = () -> {
            ProviderType selected = (ProviderType) providerCombo.getSelectedItem();
            hostLabel.setText(hostLabelFor(selected));
            sqliteButtons.setVisible(selected == ProviderType.SQLITE);
        };
        applyProviderVisibility.run();
        providerCombo.addActionListener(e -> applyProviderVisibility.run());

        c.gridx = 1;
        c.gridy = row++;
        c.weightx = 1;
        form.add(savePassword, c);

        JPanel testRow = buildTestRow(host, port, schema, user, password, dialog, driverRegistry, providerCombo);
        c.gridx = 0;
        c.gridy = row++;
        c.gridwidth = 2;
        form.add(testRow, c);
        c.gridwidth = 1;

        // Guarda o resultado FORA do listener (a acao do botao roda depois
        // que setVisible(true) ja bloqueou aqui embaixo, ver o modal
        // ApplicationModal do DialogShell.create) — so preenchido quando a
        // validacao passa E o usuario confirma; cancelar/fechar deixa nulo.
        ConnectionProfile[] result = new ConnectionProfile[1];
        JButton save = new JButton("Salvar");
        save.addActionListener(e -> {
            ConnectionProfile resolved = validateAndBuild(
                    dialog, name, host, port, schema, user, password, savePassword, nameTaken,
                    (ProviderType) providerCombo.getSelectedItem(), (Environment) environmentCombo.getSelectedItem());
            if (resolved != null) {
                result[0] = resolved;
                dialog.dispose();
            }
        });

        shell.center(form);
        shell.south(Buttons.dialogFooter(dialog, save));

        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
        return result[0];
    }

    /**
     * Valida os campos e monta o {@link ConnectionProfile} final, ou
     * devolve {@code null} (e destaca o campo com problema + mostra o
     * aviso) sem fechar o dialogo, para o usuario corrigir.
     * <p>
     * Antes desta reescrita, host nunca era validado e uma porta invalida
     * (ex.: "abc") virava silenciosamente 3306 sem avisar o usuario — agora
     * os dois bloqueiam o salvamento com uma mensagem clara.
     */
    private static ConnectionProfile validateAndBuild(JDialog dialog, JTextField name, JTextField host,
            JTextField port, JTextField schema, JTextField user, JPasswordField password, JCheckBox savePassword,
            Predicate<String> nameTaken, ProviderType provider, Environment environment) {
        // Limpa destaques de erro de uma tentativa anterior antes de validar
        // de novo — sem isto um campo ficava "vermelho" para sempre mesmo
        // depois do usuario corrigir.
        name.putClientProperty("JComponent.outline", null);
        host.putClientProperty("JComponent.outline", null);
        port.putClientProperty("JComponent.outline", null);

        String hostValue = host.getText().trim();
        if (hostValue.isEmpty()) {
            host.putClientProperty("JComponent.outline", "error");
            host.requestFocusInWindow();
            Avisos.mensagem(dialog, "Informe o host do servidor.",
                    "Campo obrigatório", JOptionPane.WARNING_MESSAGE);
            return null;
        }

        Integer portValue = parsePortStrict(port.getText().trim());
        if (portValue == null) {
            port.putClientProperty("JComponent.outline", "error");
            port.requestFocusInWindow();
            Avisos.mensagem(dialog,
                    "Porta inválida — use um número entre 1 e 65535 (ou deixe em branco para usar 3306).",
                    "Porta inválida", JOptionPane.WARNING_MESSAGE);
            return null;
        }

        String connName = name.getText().trim();
        if (connName.isEmpty()) {
            connName = hostValue + "/" + schema.getText().trim();
        }

        if (nameTaken != null && nameTaken.test(connName)) {
            Avisos.mensagem(dialog,
                    "Já existe uma conexão chamada \"" + connName + "\".\nEscolha outro nome.",
                    "Nome duplicado", JOptionPane.WARNING_MESSAGE);
            // Destaque de erro nativo do FlatLaf (contorno vermelho) no
            // campo especifico que precisa ser corrigido — alem do aviso
            // em popup, fica claro qual campo esta errado.
            name.putClientProperty("JComponent.outline", "error");
            name.requestFocusInWindow();
            return null;
        }

        return new ConnectionProfile(
                connName,
                hostValue,
                portValue,
                schema.getText().trim(),
                user.getText().trim(),
                new String(password.getPassword()),
                savePassword.isSelected(),
                provider,
                environment);
    }

    /**
     * Botao "Testar conexao": abre uma conexao de verdade com os dados JA
     * DIGITADOS no formulario (sem precisar salvar antes) e mostra o
     * resultado ao lado, sem fechar o dialogo — pedido explicito para
     * conferir host/porta/usuario/senha antes de confirmar. Usa o driver do
     * banco selecionado em {@code providerCombo} no momento do clique (nao
     * mais MySQL fixo).
     * <p>
     * Largura do rotulo de status TRAVADA em HTML (ver {@link #htmlStatus}) —
     * sem isto, o texto ("Testando conexao...", ou pior, uma mensagem de erro
     * de dezenas de caracteres tipo "Access denied for user...") cresce
     * DEPOIS do primeiro {@code pack()}, e o GridBagLayout, ao tentar encaixar
     * essa largura nova SEM a janela crescer junto, espreme a coluna inteira
     * (a MESMA dos campos Nome/Host/Porta/...) ate o minimo. Com largura
     * fixa, o texto QUEBRA LINHA (altera altura, nao largura) em vez de
     * forcar a coluna a crescer — {@link #repack} so precisa ajustar a
     * ALTURA, chamado direto no {@code dialog} de verdade (nao mais um
     * {@code SwingUtilities.getWindowAncestor} pra "adivinhar" a janela do
     * JOptionPane, ja que agora {@code dialog} e a propria janela).
     */
    private static JPanel buildTestRow(JTextField host, JTextField port, JTextField schema, JTextField user,
            JPasswordField password, JDialog dialog, DriverRegistry driverRegistry,
            JComboBox<ProviderType> providerCombo) {
        JButton testButton = new JButton("Testar conexão");
        Buttons.styleSecondary(testButton);
        JLabel testStatus = new JLabel(htmlStatus(" "));
        testStatus.setFont(Typography.tamanho(testStatus.getFont(), Font.PLAIN, Typography.LEGENDA));

        JPanel testRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        testRow.setOpaque(false);
        testRow.add(testButton);
        testRow.add(testStatus);

        testButton.addActionListener(e -> {
            testButton.setEnabled(false);
            testStatus.setForeground(GridTheme.MUTED_TEXT);
            testStatus.setText(htmlStatus("Testando conexão..."));
            repack(dialog);

            ProviderType selectedProvider = (ProviderType) providerCombo.getSelectedItem();
            ConnectionProfile candidate = new ConnectionProfile(
                    "test", host.getText().trim(), parsePortLenient(port), schema.getText().trim(),
                    user.getText().trim(), new String(password.getPassword()), false, selectedProvider);

            Tarefas.emSegundoPlano(new SwingWorker<String, Void>() {
                @Override
                protected String doInBackground() {
                    try {
                        ConnectionManager.testConnection(driverRegistry.driverFor(candidate.provider()), candidate);
                        return null;
                    } catch (SQLException ex) {
                        return ex.getMessage();
                    }
                }

                @Override
                protected void done() {
                    String error;
                    try {
                        error = get();
                    } catch (Exception ex) {
                        error = ex.getMessage();
                    }
                    if (error == null) {
                        testStatus.setForeground(GridTheme.COLOR_LOGIC_TRUE);
                        testStatus.setText(htmlStatus("Conexão bem-sucedida"));
                    } else {
                        testStatus.setForeground(GridTheme.COLOR_LOGIC_FALSE);
                        testStatus.setText(htmlStatus("Falha: " + error));
                    }
                    testButton.setEnabled(true);
                    repack(dialog);
                }
            });
        });
        return testRow;
    }

    /** Reempacota a janela do dialogo apos o texto do status mudar de altura — ver o comentario em {@link #buildTestRow}. */
    private static void repack(JDialog dialog) {
        dialog.pack();
    }

    /**
     * Envolve {@code text} em HTML com largura FIXA (280px) — ver o
     * comentario no botao "Testar conexao" sobre por que a largura precisa
     * ser travada. Mensagens mais longas que 280px QUEBRAM LINHA (o
     * dialogo cresce em altura, nunca em largura) em vez de alargar a
     * coluna. Escapa os 3 caracteres especiais de HTML — a mensagem pode vir
     * de uma SQLException do driver JDBC, texto fora do nosso controle.
     */
    private static String htmlStatus(String text) {
        String escaped = text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
        return "<html><div style='width:280px'>" + escaped + "</div></html>";
    }

    /** Porta digitada, com 3306 (padrao MySQL) como fallback se nao for um numero valido — so pro botao "Testar conexao" (nao bloqueia a experimentacao com um texto ainda incompleto). */
    private static int parsePortLenient(JTextField port) {
        Integer strict = parsePortStrict(port.getText().trim());
        return (strict != null) ? strict : 3306;
    }

    /** Porta digitada: vazio vira 3306 (padrao MySQL); texto presente mas invalido (nao numerico ou fora de 1-65535) devolve {@code null} — usado no SALVAR de verdade (ver {@link #validateAndBuild}), que rejeita em vez de aceitar silenciosamente algo que o usuario nao quis dizer. */
    private static Integer parsePortStrict(String text) {
        if (text.isEmpty()) {
            return 3306;
        }
        try {
            int value = Integer.parseInt(text);
            return (value >= 1 && value <= 65535) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Rotulo amigavel do combo "Banco:" — nomes de exibicao, nao os identificadores internos do enum. */
    private static String providerLabel(ProviderType provider) {
        return switch (provider) {
            case MYSQL -> "MySQL";
            case POSTGRESQL -> "PostgreSQL";
            case ORACLE -> "Oracle";
            case SQLITE -> "SQLite";
        };
    }

    /** Porta padrao de cada banco — usada so para sugerir ao trocar o combo "Banco:" (ver construcao do form). SQLite nao usa porta (0 nunca chega a aparecer no campo — ver o listener de troca de banco). */
    private static int defaultPort(ProviderType provider) {
        return switch (provider) {
            case MYSQL -> 3306;
            case POSTGRESQL -> 5432;
            case ORACLE -> 1521;
            case SQLITE -> 0;
        };
    }

    /** Rotulo do campo "Host" — vira "Arquivo do banco (.db):" pro SQLite, onde o campo guarda um caminho de arquivo, nao um host de rede (ver {@code SqliteDialect#buildJdbcUrl}). */
    private static String hostLabelFor(ProviderType provider) {
        return provider == ProviderType.SQLITE ? "Arquivo do banco (.db):" : "Host:";
    }

    /**
     * Seletor de arquivo pro campo "Host" quando o banco e SQLite.
     * {@code forNewFile=false} abre em modo "escolher um arquivo
     * EXISTENTE" ({@link JFileChooser#showOpenDialog}); {@code true} abre
     * em modo "salvar" ({@link JFileChooser#showSaveDialog}), que aceita
     * digitar um nome que AINDA NAO EXISTE — o arquivo em si so e criado de
     * verdade quando a conexao abrir pela primeira vez (o proprio SQLite
     * cria um arquivo novo e vazio ao conectar numa URL cujo caminho nao
     * existe ainda), este dialogo so escolhe o CAMINHO. Comeca na pasta do
     * caminho ja digitado no campo (ou na pasta do usuario, se em branco);
     * completa a extensao {@code .db} quando o usuario digita um nome sem
     * extensao no modo "criar novo".
     */
    private static java.io.File chooseSqliteFile(JDialog dialog, String currentPath, boolean forNewFile) {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle(forNewFile ? "Criar novo banco SQLite" : "Selecionar banco SQLite existente");
        fc.setFileFilter(new FileNameExtensionFilter("Banco de dados SQLite (*.db, *.sqlite, *.sqlite3)",
                "db", "sqlite", "sqlite3", "db3"));
        java.io.File current = (currentPath == null || currentPath.isBlank() || currentPath.equals(":memory:"))
                ? null
                : new java.io.File(currentPath);
        if (current != null && current.getParentFile() != null && current.getParentFile().isDirectory()) {
            fc.setCurrentDirectory(current.getParentFile());
            fc.setSelectedFile(current);
        } else {
            fc.setCurrentDirectory(new java.io.File(System.getProperty("user.home")));
        }
        int result = forNewFile ? fc.showSaveDialog(dialog) : fc.showOpenDialog(dialog);
        if (result != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        java.io.File chosen = fc.getSelectedFile();
        if (forNewFile && !chosen.getName().contains(".")) {
            chosen = new java.io.File(chosen.getParentFile(), chosen.getName() + ".db");
        }
        return chosen;
    }

    private static JLabel addRow(JPanel form, GridBagConstraints c, int row, String label, Component field) {
        JLabel l = new JLabel(label);
        Typography.tertiary(l);
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        form.add(l, c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(field, c);
        return l;
    }
}
