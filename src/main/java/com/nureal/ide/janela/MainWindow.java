package com.nureal.ide.janela;

import com.nureal.ide.atualizacao.ReleaseNotesDialog;
import com.nureal.ide.atualizacao.UpdateBanner;
import com.nureal.ide.conexao.tela.EnvironmentColorsDialog;
import com.nureal.ide.conexao.tela.ChangePasswordDialog;
import com.nureal.ide.conexao.tela.ConnectionDialog;
import com.nureal.ide.conexao.tela.ConnectionStatusCard;
import com.nureal.ide.conexao.tela.ConnectionsPanel;
import com.nureal.ide.editor.SqlEditorPane;
import com.nureal.ide.editor.StatementIndex;
import com.nureal.ide.execucao.ExplainDialog;
import com.nureal.ide.execucao.QueryResult;
import com.nureal.ide.execucao.SqlExecutionEngine;
import com.nureal.ide.historico.HistoryPanel;
import com.nureal.ide.historico.SavedQueriesPanel;
import com.nureal.ide.objetos.ObjectExplorerController;
import com.nureal.ide.objetos.TableMetadataCache;
import com.nureal.ide.objetos.TreeHoverTracker;
import com.nureal.ide.resultados.ResultsAreaController;
import com.nureal.ide.compartilhado.log.GlobalErrorHandler;
import com.nureal.ide.compartilhado.designsystem.ChipIcon;
import com.nureal.ide.compartilhado.designsystem.ChevronIcon;
import com.nureal.ide.compartilhado.ui.HtmlText;
import com.nureal.ide.compartilhado.designsystem.ThemeManager;
import com.nureal.ide.compartilhado.designsystem.AppTheme;
import com.nureal.ide.compartilhado.designsystem.IconType;
import com.nureal.ide.compartilhado.designsystem.Icons;
import com.nureal.ide.compartilhado.designsystem.Buttons;
import com.nureal.ide.compartilhado.designsystem.Typography;
import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.designsystem.Spacing;

import com.nureal.ide.inicializacao.ComposicaoRaiz;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.function.BiConsumer;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.AbstractAction;
import java.awt.event.ActionEvent;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.formdev.flatlaf.FlatLaf;
import com.nureal.ide.editor.autocompletar.SqlCompletionProviderRSyntax;
import com.nureal.ide.conexao.ConexaoAtivaPort;
import com.nureal.ide.conexao.ConnectionRepository;
import com.nureal.ide.conexao.ConnectionManager;
import com.nureal.ide.conexao.ConnectionProfile;
import com.nureal.ide.dialeto.DatabaseDialect;
import com.nureal.ide.dialeto.ProviderType;
import com.nureal.ide.conexao.Environment;
import com.nureal.ide.compartilhado.designsystem.SplitButton;
import com.nureal.ide.objetos.metadados.TableInfo;
import com.nureal.ide.dialeto.DriverRegistry;
import com.nureal.ide.resultados.exportacao.ExcelExporter;
import com.nureal.ide.editor.formatacao.FormatPreferences;
import com.nureal.ide.editor.formatacao.SqlFormatter;
import com.nureal.ide.compartilhado.log.AppLogger;
import com.nureal.ide.objetos.metadados.MetadataCache;
import com.nureal.ide.objetos.metadados.MetadataRepository;
import com.nureal.ide.objetos.metadados.MetadataService;
import com.nureal.ide.objetos.metadados.SchemaInfo;
import com.nureal.ide.historico.SavedQueryStore;
import com.nureal.ide.historico.ExecutionHistoryStore;
import com.nureal.ide.execucao.SqlRiskAnalyzer;
import com.nureal.ide.historico.SessionStore;
import com.nureal.ide.execucao.SqlStatementSplitter;
import com.nureal.ide.execucao.SqlScriptRules;
import com.nureal.ide.compartilhado.concorrencia.AppExecutors;
import com.nureal.ide.compartilhado.designsystem.Density;
import com.nureal.ide.conexao.TerminalSessions;
import com.nureal.ide.conexao.ConnectionRetry;
import com.nureal.ide.execucao.UnquotedDateGuard;
import com.nureal.ide.atualizacao.AppVersion;
import com.nureal.ide.atualizacao.GithubRelease;
import com.nureal.ide.atualizacao.RepositorioDeReleasesPort;
import com.nureal.ide.atualizacao.UpdateChecker;
import com.nureal.ide.atualizacao.UpdatePreferences;
import com.nureal.ide.compartilhado.designsystem.NButton;
import com.nureal.ide.compartilhado.designsystem.NIconRail;
import com.nureal.ide.compartilhado.designsystem.NToast;

/**
 * Janela principal no estilo de uma IDE moderna (FlatLaf): top bar com acao de
 * executar e tema, conexoes e objetos a esquerda, editor SQL em abas no centro
 * e resultados em abas abaixo (uma aba por statement), com exportacao para
 * Excel.
 */
public class MainWindow extends JFrame {

	private static final long serialVersionUID = 1L;
	// Publica (nao so pacote-visivel): reaproveitada por ResultStatusBar para o
	// icone do botao "Exportar" e por com.nureal.ide.compartilhado.designsystem.NButton
	// (Nureal Design System) — evita duplicar o mesmo valor de cor em outra
	// classe/pacote.
	// Verde institucional da marca Nureal (ver logo) — era 0x059669 (um verde-
	// esmeralda generico, sem relacao com a marca); atualizado apos revisao de
	// identidade visual. Unico ponto de
	// verdade: qualquer lugar que precisar do verde da marca reusa ACCENT, nunca
	// um literal proprio (ja auditado — ver Buttons/ConnectionsPanel/
	// ObjectTreeCellRenderer/ResultStatusBar). Delega a GridTheme.BRAND_GREEN
	// (movida para compartilhado.designsystem na migracao NDS): um componente
	// de design system nunca pode depender de MainWindow, entao a constante em
	// si teve que migrar pra la; ACCENT continua aqui, com o MESMO valor, para
	// nao quebrar os consumidores existentes.
	public static final Color ACCENT = GridTheme.BRAND_GREEN;

	private static final int MAX_TABS = 15;

	private static final String SCRATCH = "(sem conexão)";

	/** Ver {@code ComposicaoRaiz#driverRegistry} — repassado pra {@link ConnectionsPanel}/{@link ConnectionEditDialog} resolverem o driver certo ao testar uma conexao, em vez de assumir MySQL direto; tambem usado ao abrir cada {@code Conexao} (ver {@link #connect}), pra resolver o {@link DatabaseDialect} do {@code ProviderType} dela, nao mais um dialeto global fixo. */
	private final DriverRegistry driverRegistry;
	/**
	 * Usado SO para criar a conexao SCRATCH em {@code initWorkspaces()}, antes
	 * de {@code activeWorkspace} existir — depois disso, {@code activeWorkspace}
	 * nunca mais fica null pelo resto da vida da janela, entao {@link #connectionManager()}
	 * sempre devolve {@code activeWorkspace.mgr} a partir dai. Nao usar
	 * diretamente fora de {@code initWorkspaces()}.
	 */
	private final ConexaoAtivaPort bootstrapConnectionManager;
	private final Map<String, Conexao> workspaces = new LinkedHashMap<>();
	private Conexao activeWorkspace;
	private Map<String, SessionStore.Session> savedSessions = new LinkedHashMap<>();
	private final MetadataCache metadataCache;
	// Cache de metadados de tabela (colunas/PK/indices/FKs) para a grade de
	// resultados — indicador de FK no cabecalho e popup/menu de metadados de
	// coluna; compartilhado por TODAS as grades da sessao (ver ResultGrid),
	// evita repetir loadTableDetails() para a mesma tabela a cada resultado.
	private final TableMetadataCache tableMetadataCache;
	private final SqlCompletionProviderRSyntax completionProvider;
	private final ConnectionRepository connectionStore;
	private final SessionStore sessionStore;
	private final SavedQueryStore savedQueryStore;
	private final ExecutionHistoryStore historyStore;
	private final RepositorioDeReleasesPort releasesRepository;
	private Timer autosaveTimer;

	/**
	 * "Ponteiro" para os terminais SQL da conexao ATIVA no momento — nao mais
	 * uma unica instancia fixa pra IDE inteira: cada {@code Conexao} tem seu
	 * proprio {@code JTabbedPane} vivo ({@code Conexao#ownEditorTabs}), e
	 * este campo (e {@link #plusTab}) e repontado pra ele sempre que o
	 * workspace ativo muda (ver {@link #activateWorkspace}) — assim o resto
	 * do arquivo (~100 usos) continua falando com "a aba de terminais atual"
	 * sem saber que existe mais de uma conexao por tras.
	 */
	private JTabbedPane editorTabs;
	private Component plusTab;
	/** Tira de abas de CONEXAO (uma por conexao aberta, mais "Sem conexao") — ver {@link #buildEditorArea}. */
	private JTabbedPane connectionTabs;
	/** Aba "+" (pequena, nao fechavel) ao final de {@link #connectionTabs} — abre {@link #promptConnectionSelection}, mesmo padrao da aba "+" do editor (ver {@link #plusTab}). */
	private Component connectionPlusTab;
	/** Evita reentrancia entre o ChangeListener de {@link #connectionTabs} e {@link #ensureConnectionTab} selecionando a aba programaticamente. */
	private boolean switchingConnectionTab;
	private boolean addingTab;
	/**
	 * Rail (esquerda/direita, ver {@link #sidebarOnRight}) + editor/resultados
	 * — {@link BorderLayout} simples, NAO MAIS um {@link JSplitPane}: o rail
	 * (ver {@link #buildLeftSide}) e so 64px de icones, largura FIXA — pedido
	 * explicito do usuario ("deveria ter um tamanho apenas para comportar os
	 * icones e nao esse espaco todo podendo redimensionar"). Regiao
	 * WEST/EAST do BorderLayout usa SEMPRE a largura preferida do filho
	 * (nunca encolhe/estica, nem oferece divisoria pra arrastar) — mesma
	 * garantia estrutural ja usada nesta classe pro botao "Executar" nunca
	 * sumir (ver {@code buildToolbar}), agora resolvendo de quebra o bug do
	 * vao cinza vazio que a versao anterior (JSplitPane com
	 * setDividerLocation manual, sujeito a timing do Swing) tinha.
	 */
	private JPanel mainLayout;
	private JSplitPane centerSplit;
	private JComponent leftSide;
	private JComponent resultsArea;
	private JComponent editorAreaPanel;
	private JComponent toolbarBar;
	private int resultsLoc = -1;

	// ---------- Modo foco (botoes "Expandir" do editor/resultados) ----------
	// Ver toggleEditorFocusMode/toggleResultsFocusMode: guardam SO o que ELES
	// proprios esconderam/moveram, pra restaurar exatamente aquilo (nunca o
	// estado de visibilidade que o usuario ja tinha escolhido por conta
	// propria antes de entrar no modo foco).
	private boolean editorFocusMode;
	private boolean editorFocusHadSidebar;
	private boolean editorFocusHadResults;
	private boolean resultsFocusMode;
	private boolean resultsFocusHadSidebar;
	private int resultsFocusPrevDividerLoc = -1;
	private final ObjectExplorerController objectExplorer = new ObjectExplorerController(this);
	private final ResultsAreaController resultsController = new ResultsAreaController(this);
	private ConnectionsPanel connectionsPanel;
	/**
	 * Modelo "navegacao em popup ancorado" (pedido do usuario com
	 * referencia visual: barra superior dividida em zonas, sem sidebar
	 * permanente pra cada secao, cada uma um botao que abre um painel
	 * flutuante logo abaixo dele, sem empurrar editor/resultados). Conexoes
	 * foi o primeiro (bug de edicao de conexao forcou a solucao — ver
	 * {@link AnchoredPopup}), "Historico" foi o piloto do padrao pra
	 * NAVEGACAO em si, validado e seguido por "SQLs" e "Salvas". "Objetos"
	 * continua fixo na sidebar de proposito (consulta CONSTANTE enquanto
	 * se escreve SQL — nome de coluna/tabela —, ao contrario das outras 3,
	 * que sao navegacao ocasional; fechar a arvore toda vez que o foco
	 * volta pro editor atrapalharia esse uso — decisao explicita do
	 * usuario ao aprovar o piloto). Os 4 popups sao {@link AnchoredPopup},
	 * um so lugar decidindo undecorated/foco/debounce/Esc pros 4 — antes
	 * de existir esta classe, cada popup tinha sua PROPRIA copia de ~40
	 * linhas quase identicas (so o conteudo/tamanho mudavam).
	 */
	private final AnchoredPopup connectionsPopup = new AnchoredPopup();
	/** Popup flutuante do painel lateral quando ele esta no modo {@link SidePanelHost.Mode#FLOATING}. */
	private final AnchoredPopup navPopup = new AnchoredPopup();
	/** Painel lateral (Objetos/SQLs/Favoritos/Historico) — acoplado, flutuante ou em janela separada. */
	private SidePanelHost sidePanel;
	/** Preferencias lidas em {@link #loadUiPrefs()} — usadas para restaurar o painel lateral em {@link #buildLeftSide}. */
	private UiPreferences.State loadedUiState;
	/** Salva as preferencias com atraso: arrastar a divisoria do painel lateral gera dezenas de eventos. */
	private final javax.swing.Timer uiSaveDebounce = new javax.swing.Timer(400, e -> saveUiState());
	/** Arvore de Objetos — construida UMA VEZ (ver {@link #buildLeftSide}), secao "objetos" do {@link #sidePanel}. */
	private JComponent objectsBrowserPanel;
	/** Rail vertical de icones: secoes de navegacao no topo, "Ferramentas" no rodape — ver {@link #buildLeftSide}. */
	private NIconRail iconRail;
	private SavedQueriesPanel savedQueriesPanel;
	private HistoryPanel historyPanel;
	/** Rotulo "SQL Editors (N)" — mantido em dia por {@link #updateWorkspaceContextBar} (mesmo hook que ja roda a cada aba aberta/fechada). */
	private JLabel sqlEditorsCountLabel;
	/**
	 * Lista clicavel das abas de SQL abertas (aba "SQL" da sidebar) — guarda o
	 * COMPONENTE de cada aba (nao o indice, que desloca ao fechar uma aba no
	 * meio); titulo/dot de status sao resolvidos ao vivo em {@link #editorTabs}
	 * (ver {@link SqlEditorsListRenderer}), nunca duplicados aqui. Mantida em
	 * dia por {@link #refreshSqlEditorsCount} (mesmo hook de toda troca de aba).
	 */
	private final DefaultListModel<Component> sqlEditorsListModel = new DefaultListModel<>();
	private JList<Component> sqlEditorsList;
	/** Secao "SQLs" do painel lateral — atalho "+ nova aba" + lista das abas de SQL abertas. */
	private JPanel sqlEditorsPanel;
	/** Esquema selecionado na conexao ativa — so escrever via {@link #setCurrentSchema}. */
	private SchemaInfo currentSchema;
	/**
	 * Modelo de mensagens transitorias — nunca fica visivel em layout nenhum
	 * (SPEC-0007: barra inferior eliminada). {@link com.nureal.ide.compartilhado.designsystem.NToast}
	 * escuta este JLabel (evento "text", ja disparado sozinho por
	 * {@code JLabel#setText}) e mostra a mensagem numa bolha flutuante que
	 * some sozinha — nenhum dos ~80 lugares que chamam
	 * {@code statusBar.setText(" mensagem")} precisou mudar.
	 */
	private final JLabel statusBar = new JLabel(" Pronto");
	/** Card fixo "Conexao Ativa" da sidebar (SPEC-0007) — unico lugar mostrando nome/host/engine/status. */
	private ConnectionStatusCard connectionCard;
	private JButton runButton;
	private JButton saveQueryButton;
	/** Registro central das acoes (botoes, menus, atalhos, paleta) — ver {@link #registerActions}. */
	private final AppActions actions = new AppActions();
	/** "Executar ▾" — o botao principal vira "Parar" durante a execucao (ver {@link #refreshRunButtonState}). */
	private SplitButton runSplit;
	/**
	 * Seletor do esquema em que o script roda, ao lado de "Executar" (antes
	 * ficava dentro da pilula de conexao, que precisou caber em cima do
	 * painel lateral — ver {@link ToolbarLayout}).
	 */
	private JButton schemaButton;
	/** Vermelho do botao "Parar" (mesmo tom do ambiente de producao). */
	/** Vermelho do botao "Parar" — fixo, independente da cor escolhida para PROD (ver EnvironmentColors). */
	private static final Color STOP_COLOR = new Color(0xD93A3A);
	/** Nome da conexao em processo de conectar agora (ver {@link #setConnectingState}), ou null. */
	private String connectingWorkspaceName;
	/**
	 * Conexoes com uma tentativa de conexao EM ANDAMENTO — um segundo clique
	 * em "conectar" na mesma conexao, antes da primeira terminar, abria um
	 * segundo pool e o primeiro ficava aberto e esquecido.
	 */
	private final Set<String> connectingNames = new HashSet<>();
	/**
	 * Execucao em andamento de UM terminal: o {@link SwingWorker} e o
	 * {@link Statement} JDBC atualmente rodando (para {@code Statement#cancel}
	 * — ver {@link #cancelExecution}). Nao sao mais campos UNICOS
	 * ({@code runWorker}/{@code runningStatement} da IDE inteira): cada
	 * terminal executa/cancela de forma independente (ver
	 * {@link #terminalExecutions}), senao executar numa aba desabilitaria
	 * "Executar" e a barra de progresso de TODAS as outras, mesmo de
	 * conexoes diferentes — o oposto do que foi pedido ("um terminal nao
	 * impede o outro").
	 */
	private static final class TerminalExecution {
		final SwingWorker<List<QueryResult>, Void> worker;
		volatile Statement statement;
		/** Marcado quando esta execucao precisou trocar a conexao do terminal (caida) — ver {@link #runStatements}. */
		volatile boolean reconnected;

		TerminalExecution(SwingWorker<List<QueryResult>, Void> worker) {
			this.worker = worker;
		}
	}

	/**
	 * Execucoes em andamento, uma entrada por terminal que esta rodando algo
	 * agora — ver {@link TerminalExecution}. Concorrente: lido pela thread de
	 * execucao (registrar o Statement para cancelamento) e escrito na EDT.
	 */
	private final Map<SqlEditorPane, TerminalExecution> terminalExecutions = new java.util.concurrent.ConcurrentHashMap<>();

	/**
	 * Conexao dedicada de cada terminal, com reconexao invisivel quando a
	 * rede corporativa derruba a sessao ociosa — ver {@link TerminalSessions}.
	 */
	private final TerminalSessions terminalSessions = new TerminalSessions();

	// ---------- Layout flexivel / zoom / modo compacto ----------

	private static final double[] ZOOM_LEVELS = { 0.75, 0.90, 1.00, 1.10, 1.25, 1.50 };

	/**
	 * Altura de linha (em px, ANTES do zoom/modo compacto — ver
	 * {@link #resultRowHeightBasePx()}) de TODOS os componentes de linha
	 * unica (icone + texto) da sessao: grade de resultados, arvore de
	 * Objetos e lista de Conexoes — pedido explicito do usuario: "as vezes
	 * fica muito apertado... uma opcao permitindo alguns tamanhos", estendido
	 * depois para os 3 componentes (antes so a grade de resultados usava
	 * este controle; arvore/conexoes ficavam presas a uma altura fixa,
	 * inconsistente com a mesma preferencia). Independente do zoom da
	 * interface (que escala tudo) e do modo compacto (que reduz tudo): este
	 * controle mexe SO no espaco entre linhas. {@code 22} (indice 1,
	 * "Padrao") e o valor que a grade sempre usou antes deste controle
	 * existir. Historico/Consultas Salvas NAO usam esta escala — sao cards de
	 * duas linhas (48/52px), estrutura diferente o bastante pra quebrar o
	 * layout se forem espremidos nos mesmos 18-34px.
	 */
	private static final int[] ROW_SPACING_LEVELS = { 18, 22, 28, 34 };
	private static final String[] ROW_SPACING_LABELS = { "Compacta", "Padrão", "Confortavel", "Espacosa" };

	private final UiPreferences uiPrefsStore = new UiPreferences();
	private Font baseDefaultFont;
	private boolean sidebarOnRight = false;
	public boolean resultsVertical = false;
	private boolean compactMode = false;
	private int zoomIndex = UiPreferences.DEFAULT_ZOOM_INDEX;
	private int rowSpacingIndex = UiPreferences.DEFAULT_ROW_SPACING_INDEX;

	// ---------- Keep-alive de conexao ----------

	/**
	 * A cada {@link #keepAliveIntervalMs}, se ligado, roda um "SELECT 1"
	 * (via {@link DatabaseDialect#keepAliveQuery()}) em TODAS as conexoes
	 * abertas E ociosas ha pelo menos esse mesmo intervalo — so pra manter o
	 * socket/sessao vivos enquanto a IDE esta aberta (evita o banco ou um
	 * firewall/load balancer no meio derrubar a conexao por inatividade).
	 * Intervalo configuravel (menu Layout -> "Intervalo do keep-alive...")
	 * porque o padrao antigo fixo de 4 minutos podia ser MAIOR que o timeout
	 * real de rede/firewall/proxy de alguns ambientes, fazendo a conexao cair
	 * antes do primeiro ping — ver {@link #startKeepAliveTimer()} e
	 * {@link #pingKeepAlive()}.
	 */
	private boolean keepAliveEnabled = false;
	private int keepAliveIntervalMs = UiPreferences.DEFAULT_KEEP_ALIVE_SECONDS * 1000;
	private javax.swing.Timer keepAliveTimer;

	// ---------- Atualizacao automatica (ver com.nureal.ide.atualizacao) ----------

	/**
	 * Faixa discreta no topo da janela (ver {@link UpdateBanner}) — construida
	 * sempre (mesmo sem nenhuma atualizacao pendente), mas comeca invisivel;
	 * so aparece quando {@link #checkForUpdates} encontra uma versao mais nova.
	 */
	private UpdateBanner updateBanner;
	private final UpdatePreferences updatePreferencesStore = new UpdatePreferences();
	/** Ultimo release encontrado por {@link #checkForUpdates} — usado pelos botoes da faixa (baixar/ver notas/ignorar). */
	private GithubRelease latestReleaseFound;

	// ---------- Formatacao de SQL (presets) e fonte do editor ----------

	private final FormatPreferences formatPrefsStore;
	private FormatPreferences.State formatState = FormatPreferences.State.defaults();

	public MainWindow(ComposicaoRaiz raiz) {
		super("Nureal Database IDE");
		this.driverRegistry = raiz.driverRegistry();
		this.bootstrapConnectionManager = raiz.bootstrapConnectionManager();
		this.metadataCache = raiz.metadataCache();
		this.tableMetadataCache = raiz.tableMetadataCache();
		this.completionProvider = raiz.completionProvider();
		// Editor divide/destaca instrucoes com as regras do banco ativo (DELIMITER, $$, #).
		StatementIndex.setRulesSource(this::activeScriptRules);
		this.connectionStore = raiz.connectionStore();
		this.sessionStore = raiz.sessionStore();
		this.savedQueryStore = raiz.savedQueryStore();
		this.historyStore = raiz.historyStore();
		this.releasesRepository = raiz.releasesRepository();
		this.formatPrefsStore = raiz.formatPrefsStore();
		setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		setIconImages(Icons.brandImages());
		setSize(1280, 800);
		setLocationRelativeTo(null);
		// Maximizada por padrao (pedido explicito do usuario) — setSize acima
		// continua servindo de "tamanho de restauracao" pra quando o usuario
		// desmaximizar na mao, so nao e mais o tamanho INICIAL visivel.
		setExtendedState(JFrame.MAXIMIZED_BOTH);
		loadUiPrefs();
		loadFormatPrefs();
		// Liga o autocomplete ao cache de FKs (ver ObjectExplorerController#lookupForeignKeysForCompletion)
		// — "auxiliar de montagem de queries": ao completar o alvo de um JOIN,
		// o provider passa a sugerir primeiro as tabelas relacionadas por FK.
		completionProvider.setForeignKeyLookup(objectExplorer::lookupForeignKeysForCompletion);
		buildUi();
		// Nenhuma conexao aberta ainda logo apos o arranque (so a estrutura
		// interna "Sem conexao" existe, sem aba visivel — ver #initWorkspaces)
		// — pedido explicito do usuario: mostra o seletor de conexoes ja de
		// cara, em vez de deixar o usuario descobrir sozinho que precisa
		// clicar em algum lugar pra conectar. invokeLater: espera a janela
		// terminar de montar/aparecer antes de abrir um dialogo modal por
		// cima dela.
		SwingUtilities.invokeLater(this::promptConnectionSelection);
		registerWindowShortcuts();
		startKeepAliveTimer();
		scheduleStartupUpdateCheck();
		// Salva a sessao e fecha as conexoes JDBC ao fechar (alem do autosave
		// continuo durante a digitacao) — sem isso, as conexoes de todos os
		// workspaces ficavam abertas ate o processo encerrar de vez.
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				if (keepAliveTimer != null) {
					keepAliveTimer.stop();
				}
				if (autosaveTimer != null) {
					autosaveTimer.stop();
				}
				saveSession(true);
				// Salvamento das preferencias e atrasado (ver uiSaveDebounce):
				// grava agora o que estiver pendente do painel lateral.
				if (uiSaveDebounce.isRunning()) {
					uiSaveDebounce.stop();
					saveUiState();
				}
				closeAllConnections();
			}
		});
	}

	/**
	 * Granularidade FIXA do relogio interno do keep-alive — o {@code Timer}
	 * em si sempre roda a cada 5s, independente do intervalo configurado pelo
	 * usuario ({@link #keepAliveIntervalMs}); {@link #pingKeepAlive} e quem
	 * decide, a cada tick, se cada conexao ja esta ociosa o suficiente pra
	 * merecer um ping. Isso permite trocar o intervalo em tempo real (menu
	 * "Intervalo do keep-alive...") sem precisar recriar o Timer, e deixa
	 * intervalos curtos (ex.: 15s) responsivos de verdade.
	 */
	private static final int KEEP_ALIVE_TICK_MS = 5_000;

	/** Menor intervalo aceito na configuracao (evita o usuario zerar sem querer e martelar o banco). */
	private static final int MIN_KEEP_ALIVE_SECONDS = 5;

	/**
	 * Timer unico (fica sempre rodando enquanto a janela existe, granularidade
	 * fixa — ver {@link #KEEP_ALIVE_TICK_MS}) que so FAZ alguma coisa quando
	 * {@link #keepAliveEnabled} esta ligado ({@link #toggleKeepAlive}) — mais
	 * simples que criar/parar um Timer novo toda vez que o usuario liga ou
	 * desliga a opcao no menu (ou muda o intervalo).
	 */
	private void startKeepAliveTimer() {
		keepAliveTimer = new javax.swing.Timer(KEEP_ALIVE_TICK_MS, e -> {
			if (keepAliveEnabled) {
				pingKeepAlive();
			}
		});
		keepAliveTimer.start();
	}

	/**
	 * Roda o {@link DatabaseDialect#keepAliveQuery()} (ex.: "SELECT 1") em
	 * TODA conexao aberta (de qualquer workspace, nao so o ativo) que esteja
	 * ociosa ha pelo menos {@link #keepAliveIntervalMs} — ver
	 * {@code Conexao#lastActivityMillis}, atualizado sempre que
	 * {@link #onRun} executa alguma instrucao de verdade. Cada ping roda em
	 * background (nunca na EDT, evita travar a interface se a rede estiver
	 * lenta) e falhas sao so logadas: um keep-alive que falha nao deve
	 * incomodar o usuario com um dialogo de erro, a proxima execucao real vai
	 * revelar o problema de conexao normalmente se ele persistir.
	 */
	private void pingKeepAlive() {
		long now = System.currentTimeMillis();
		for (Conexao w : workspaces.values()) {
			if (w.profile() == null || !w.mgr().isConnected()) {
				continue;
			}
			if (now - w.lastActivityMillis() < keepAliveIntervalMs) {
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
		AppExecutors.QUERIES.execute(() -> terminalSessions.keepAlive(keepAliveIntervalMs));
	}

	/** Texto amigavel do intervalo atual: segundos se &lt; 1 min, senao minutos (com casas decimais so se necessario). */
	private String keepAliveIntervalLabel() {
		int seconds = keepAliveIntervalMs / 1000;
		if (seconds < 60) {
			return seconds + "s";
		}
		if (seconds % 60 == 0) {
			return (seconds / 60) + " min";
		}
		return String.format(java.util.Locale.ROOT, "%.1f min", seconds / 60.0);
	}

	/** Liga/desliga o keep-alive de conexao — ver checkbox no menu de layout. */
	private void toggleKeepAlive() {
		keepAliveEnabled = !keepAliveEnabled;
		saveUiState();
		if (statusBar != null) {
			statusBar.setText(keepAliveEnabled
					? " Keep-alive de conexao ativado (SELECT de teste a cada "
							+ keepAliveIntervalLabel() + " de ociosidade)."
					: " Keep-alive de conexão desativado.");
		}
	}

	// ---------- Atualizacao automatica ----------

	/**
	 * Dispara a checagem AUTOMATICA de atualizacao pouco depois do startup —
	 * atraso de proposito (a janela ja aparece e pinta primeiro; checar
	 * atualizacao nunca deve atrasar a abertura do app) via um {@link Timer}
	 * de disparo unico. Pulada inteiramente quando:
	 * <ul>
	 *   <li>{@link AppVersion#isDevBuild()} — rodando fora de um jar
	 *       empacotado (ex.: {@code mvn exec:java}), nao ha versao real para
	 *       comparar (ver javadoc de {@code AppVersion}).</li>
	 *   <li>{@code autoCheckEnabled=false} nas preferencias — usuario
	 *       desligou a checagem automatica.</li>
	 * </ul>
	 * A checagem MANUAL (menu "Verificar atualizacoes...") ignora as duas
	 * condicoes acima, sempre roda.
	 */
	private void scheduleStartupUpdateCheck() {
		if (AppVersion.isDevBuild()) {
			return;
		}
		Timer delay = new Timer(2000, e -> {
			try {
				UpdatePreferences.State prefs = updatePreferencesStore.load();
				if (prefs.autoCheckEnabled()) {
					checkForUpdates(false);
				}
			} catch (IOException ex) {
				AppLogger.fine("Não foi possível ler preferências de atualização: " + ex.getMessage(), ex);
			}
		});
		delay.setRepeats(false);
		delay.start();
	}

	/**
	 * Consulta o GitHub em segundo plano (ver {@link UpdateChecker}, chamada
	 * de rede sincrona — por isso SEMPRE numa {@link SwingWorker}, nunca
	 * direto na EDT) e mostra a {@link UpdateBanner} se houver versao mais
	 * nova.
	 *
	 * @param manual {@code true} quando disparada pelo menu "Verificar
	 *               atualizacoes..." — nesse caso SEMPRE mostra algum
	 *               feedback ao usuario (banner OU um dialogo "voce ja esta
	 *               atualizado"/erro), e ignora tanto {@code autoCheckEnabled}
	 *               quanto uma versao previamente "ignorada"
	 *               ({@code skippedVersion}). A checagem automatica do
	 *               startup ({@code manual=false}) e silenciosa em qualquer
	 *               falha (rede indisponivel e o caso mais comum — nao deve
	 *               incomodar ninguem com um erro no startup) e respeita
	 *               {@code skippedVersion}.
	 */
	private void checkForUpdates(boolean manual) {
		new SwingWorker<GithubRelease, Void>() {
			@Override
			protected GithubRelease doInBackground() throws Exception {
				return releasesRepository.fetchLatestRelease();
			}

			@Override
			protected void done() {
				GithubRelease release;
				try {
					release = get();
				} catch (Exception ex) {
					AppLogger.fine("Checagem de atualização falhou: " + ex.getMessage(), ex);
					if (manual) {
						JOptionPane.showMessageDialog(MainWindow.this,
								"Não foi possível checar atualizações: " + rootMessage(ex),
								"Verificar atualizações", JOptionPane.WARNING_MESSAGE);
					}
					return;
				}
				if (!UpdateChecker.isUpdateAvailable(release)) {
					if (manual) {
						JOptionPane.showMessageDialog(MainWindow.this,
								"Você já esta na versão mais recente (" + AppVersion.current() + ").",
								"Verificar atualizações", JOptionPane.INFORMATION_MESSAGE);
					}
					return;
				}
				if (!manual && isSkipped(release)) {
					return;
				}
				latestReleaseFound = release;
				updateBanner.showUpdate(release);
			}
		}.execute();
	}

	/** {@code true} quando o usuario ja mandou "ignorar esta versao" para exatamente este release. */
	private boolean isSkipped(GithubRelease release) {
		try {
			String skipped = updatePreferencesStore.load().skippedVersion();
			return !skipped.isBlank() && skipped.equals(release.tagName());
		} catch (IOException ex) {
			return false;
		}
	}

	/** Mensagem da causa raiz de {@code ex} (a de mais alto nivel costuma ser so "java.io.IOException" generico). */
	private static String rootMessage(Throwable ex) {
		Throwable t = ex;
		while (t.getCause() != null) {
			t = t.getCause();
		}
		String msg = t.getMessage();
		return (msg == null || msg.isBlank()) ? t.getClass().getSimpleName() : msg;
	}

	/**
	 * Botao "Baixar" da faixa — abre a pagina do Release no navegador padrao
	 * (a mesma URL do botao "Abrir no GitHub" de {@link ReleaseNotesDialog}).
	 * A atualizacao e sempre MANUAL: o usuario baixa e roda o instalador da
	 * sua plataforma sozinho, a partir da pagina — a IDE nao baixa nem
	 * executa mais nenhum instalador por conta propria (era so no Windows
	 * antes; agora o comportamento e o MESMO nos 3 sistemas operacionais).
	 */
	private void onInstallUpdate() {
		if (latestReleaseFound == null) {
			return;
		}
		String url = latestReleaseFound.htmlUrl();
		try {
			if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
				Desktop.getDesktop().browse(java.net.URI.create(url));
				return;
			}
		} catch (Exception ex) {
			AppLogger.fine("Não foi possível abrir o navegador para a página do release: " + ex.getMessage(), ex);
		}
		JOptionPane.showMessageDialog(this,
				"Não foi possível abrir o navegador automaticamente. Link: " + url,
				"Baixar atualização", JOptionPane.INFORMATION_MESSAGE);
	}

	/** Botao "Ver notas" da faixa — ver {@link ReleaseNotesDialog}. */
	private void onViewUpdateNotes() {
		if (latestReleaseFound != null) {
			ReleaseNotesDialog.open(this, latestReleaseFound);
		}
	}

	/** Botao "Ignorar esta versao" — grava a tag em {@code skippedVersion} e some com a faixa (nao volta ate um release NOVO sair). */
	private void onSkipUpdate() {
		if (latestReleaseFound != null) {
			try {
				updatePreferencesStore.save(updatePreferencesStore.load().withSkippedVersion(latestReleaseFound.tagName()));
			} catch (IOException ex) {
				AppLogger.fine("Não foi possível salvar a versão ignorada: " + ex.getMessage(), ex);
			}
		}
		updateBanner.hideBanner();
	}

	/** Botao "X" da faixa — so fecha PARA ESTA SESSAO, sem persistir nada (ver javadoc de {@link UpdateBanner}). */
	private void onDismissUpdateBanner() {
		updateBanner.hideBanner();
	}

	/**
	 * Pede ao usuario o novo intervalo do keep-alive, EM SEGUNDOS (menu Layout
	 * -> "Intervalo do keep-alive...") — o padrao fixo de 4 minutos podia ser
	 * maior que o timeout real de alguns ambientes (firewall/proxy/load
	 * balancer cortando por inatividade bem antes disso), entao a conexao
	 * caia mesmo com o keep-alive ligado. Aceita qualquer valor inteiro >=
	 * {@link #MIN_KEEP_ALIVE_SECONDS}; o Timer em si roda numa granularidade
	 * fixa (ver {@link #KEEP_ALIVE_TICK_MS}), entao o novo valor passa a valer
	 * ja no proximo tick, sem precisar reiniciar nada.
	 */
	private void configureKeepAliveInterval() {
		String input = JOptionPane.showInputDialog(this,
				"Intervalo do keep-alive, em segundos (ex.: 60 = 1 minuto):",
				keepAliveIntervalMs / 1000);
		if (input == null) {
			return; // cancelado
		}
		int seconds;
		try {
			seconds = Integer.parseInt(input.trim());
		} catch (NumberFormatException ex) {
			JOptionPane.showMessageDialog(this, "Digite um número inteiro de segundos.",
					"Intervalo inválido", JOptionPane.ERROR_MESSAGE);
			return;
		}
		if (seconds < MIN_KEEP_ALIVE_SECONDS) {
			JOptionPane.showMessageDialog(this,
					"O intervalo mínimo e " + MIN_KEEP_ALIVE_SECONDS + " segundos.",
					"Intervalo inválido", JOptionPane.ERROR_MESSAGE);
			return;
		}
		keepAliveIntervalMs = seconds * 1000;
		saveUiState();
		if (statusBar != null) {
			statusBar.setText(" Intervalo do keep-alive definido para " + keepAliveIntervalLabel() + ".");
		}
	}

	/**
	 * Carrega as preferencias de layout/zoom salvas e ja aplica a fonte do zoom.
	 */
	private void loadUiPrefs() {
		captureBaseFont();
		UiPreferences.State state;
		try {
			state = uiPrefsStore.load();
		} catch (Exception ex) {
			AppLogger.warning("Falha ao carregar preferências de UI; usando padrão", ex);
			state = UiPreferences.State.defaults();
		}
		loadedUiState = state;
		sidebarOnRight = state.sidebarOnRight();
		resultsVertical = state.resultsVertical();
		compactMode = state.compactMode();
		Density.setCompact(compactMode);
		applyTabDensityDefaults(); // antes de montar a janela: as abas ja nascem na altura certa
		keepAliveEnabled = state.keepAliveEnabled();
		keepAliveIntervalMs = Math.max(MIN_KEEP_ALIVE_SECONDS, state.keepAliveIntervalSeconds()) * 1000;
		zoomIndex = clampZoomIndex(state.zoomIndex());
		if (zoomIndex != UiPreferences.DEFAULT_ZOOM_INDEX) {
			applyZoomFont(zoomIndex); // so a fonte; ainda nao ha janela/componentes
		}
		rowSpacingIndex = clampRowSpacingIndex(state.rowSpacingIndex());
	}

	/** Carrega o preset de formatacao de SQL e a fonte do editor salvos. */
	private void loadFormatPrefs() {
		try {
			formatState = formatPrefsStore.load();
		} catch (Exception ex) {
			AppLogger.warning("Falha ao carregar preferências de formatação; usando padrão", ex);
			formatState = FormatPreferences.State.defaults();
		}
	}

	private void saveFormatState() {
		try {
			formatPrefsStore.save(formatState);
		} catch (Exception ex) {
			AppLogger.warning("Falha ao salvar preferências de formatação", ex);
			if (statusBar != null) {
				statusBar.setText(" Aviso: não foi possível salvar as preferências de formatação: " + ex.getMessage());
			}
		}
	}

	/** Formatador atual (preset + caixa + indentacao JSON), sob demanda. */
	private SqlFormatter currentSqlFormatter() {
		return formatState.buildFormatter();
	}

	/** Aplica a fonte escolhida a todas as abas de SQL atualmente abertas. */
	private void applyEditorFontToOpenTabs() {
		for (SqlEditorPane sep : allOpenEditors()) {
			sep.setFontFamily(formatState.editorFontFamily());
		}
	}

	/**
	 * Terminais SQL abertos de TODAS as conexoes (nao so da ativa): os de
	 * outras conexoes continuam vivos ao trocar de aba de conexao (ver
	 * {@link #activateWorkspace}), entao ajustes globais (fonte, tema) tem que
	 * chegar neles tambem — senao voltavam com a fonte/paleta antiga.
	 */
	private List<SqlEditorPane> allOpenEditors() {
		java.util.Set<JTabbedPane> panes = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		if (editorTabs != null) {
			panes.add(editorTabs);
		}
		for (Conexao w : workspaces.values()) {
			if (w.ownEditorTabs != null) {
				panes.add(w.ownEditorTabs);
			}
		}
		List<SqlEditorPane> editors = new ArrayList<>();
		for (JTabbedPane pane : panes) {
			for (int i = 0; i < pane.getTabCount(); i++) {
				if (pane.getComponentAt(i) instanceof SqlEditorPane sep) {
					editors.add(sep);
				}
			}
		}
		return editors;
	}

	private void buildUi() {
		setLayout(new BorderLayout());

		// Faixa de atualizacao disponivel (ver "Atualizacao automatica" acima) —
		// no NORTH da janela inteira (nao so da area do editor), pra ficar
		// visivel independente de qual painel/aba esta em foco. Comeca
		// invisivel (ver construtor de UpdateBanner) — nao ocupa espaco ate
		// checkForUpdates() encontrar uma versao mais nova.
		updateBanner = new UpdateBanner(
				this::onInstallUpdate, this::onViewUpdateNotes, this::onSkipUpdate, this::onDismissUpdateBanner);

		// buildLeftSide() PRIMEIRO (constroi connectionsPanel) — a barra de
		// conexao (buildConnectionBar, chamada de dentro de buildToolbar()
		// mais abaixo) depende dele existir (botao "+ Nova conexao").
		leftSide = buildLeftSide();
		registerActions();

		resultsArea = resultsController.buildResultsArea();
		// editorAreaPanel ANTES de buildToolbar(): buildToolbar() precisa
		// de editorTabs ja existente (updateSaveButtonState no final dele
		// consulta a aba atual) — editorTabs e construido dentro de
		// buildEditorArea() (initWorkspaces), nao mais dentro de
		// buildToolbar() em si.
		editorAreaPanel = buildEditorArea();

		// updateBanner + barra de acoes EMPILHADOS no NORTH da JANELA
		// INTEIRA (nao mais so da area do editor) — pedido explicito do
		// usuario ("o toolbar ocupar toda a linha?"): em janelas estreitas,
		// a barra de acoes espremida so na largura da coluna do editor
		// (sidebar de fora) ficava sem espaco pra tantos itens e varios
		// simplesmente SUMIAM (GridBagLayout zerando colunas quando nao
		// cabe tudo). Com a largura da JANELA INTEIRA (sidebar + editor),
		// sobra bem mais espaco pros mesmos itens.
		JPanel topArea = new JPanel();
		topArea.setLayout(new BoxLayout(topArea, BoxLayout.Y_AXIS));
		topArea.add(updateBanner);
		topArea.add(buildToolbar());
		add(topArea, BorderLayout.NORTH);

		centerSplit = new JSplitPane(resultsVertical ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT,
				editorAreaPanel, resultsArea);
		centerSplit.setResizeWeight(0.62);
		// Faltava aqui (so existia nos 3 outros lugares que reajustam esta
		// divisoria depois — #toggleResultsOrientation, saida do modo foco,
		// #setRowSpacingIndex): sem um setDividerLocation inicial,
		// setResizeWeight sozinho so decide como a divisoria se move numa
		// REDIMENSIONADA futura da janela, nunca a posicao INICIAL — o
		// JSplitPane cai no proprio calculo padrao (perto de 50/50) na
		// primeira exibicao, ignorando os 62% pretendidos. Bug relatado pelo
		// usuario: "o grid aparece a primeira vez dividindo metade da tela
		// com o editor SQL".
		centerSplit.setDividerLocation(0.62);
		centerSplit.setBorder(BorderFactory.createEmptyBorder());

		mainLayout = new JPanel(new BorderLayout());
		mainLayout.setBorder(BorderFactory.createEmptyBorder());
		mainLayout.add(sidePanel.buildLayout(centerSplit, sidebarOnRight), BorderLayout.CENTER);
		mainLayout.add(leftSide, sidebarOnRight ? BorderLayout.EAST : BorderLayout.WEST);

		add(mainLayout, BorderLayout.CENTER);

		// SPEC-0007 "Sidebar Workspace": barra inferior eliminada — todo
		// espaco que ela ocupava volta pro editor/grid. Status (statusBar)
		// virou notificacao flutuante (ver NToast); conexao/host/engine
		// (antigo connStatusLabel do rodape) mudou pro ConnectionStatusCard
		// fixo da sidebar (ver buildLeftSide), sem duplicar em lugar nenhum.
		setDisconnectedState();
		// Centralizado na area de resultados (nao no rodape da janela
		// inteira) — pedido explicito do usuario: o toast bloqueava os
		// links "Carregar todas as linhas restantes"/"Ver total exato" da
		// grade, ancorado bem em cima deles logo apos rodar uma consulta.
		NToast.attach(this, statusBar, resultsArea);
		// Erros nao tratados viram aviso discreto no mesmo toast (ver GlobalErrorHandler).
		GlobalErrorHandler.setNotifier(statusBar::setText);

		applyDensityToPanels();
	}

	// ---------- Barras ----------

	/**
	 * Largura MAXIMA (antes do zoom, ver {@link #scaledPx}) da pilula de
	 * conexao — ela ocupa o espaco em cima do painel lateral (ver
	 * {@link ToolbarLayout}), mas um painel muito largo nao a estica alem
	 * disto. O piso e {@link ConnectionStatusCard#MIN_WIDTH_PX}.
	 */
	private static final int CONNECTION_PILL_MAX_WIDTH = 760;

	/** Altura UNICA de todo controle da barra superior (botoes, separadores e cartao de conexao), antes do zoom. */
	private static final int TOOLBAR_CONTROL_HEIGHT = 30;
	/** Mesma altura no modo compacto: menor, mas ainda um alvo confortavel para o touchpad. */
	private static final int TOOLBAR_CONTROL_HEIGHT_COMPACT = 26;

	/**
	 * Reaplicam a altura da barra em cada controle dela — rodados de novo ao
	 * trocar zoom/densidade (ver {@link #refreshDynamicSizing}). Antes a
	 * altura era gravada uma unica vez na montagem: alternar o modo compacto
	 * so encolhia o cartao de conexao, os botoes ficavam do tamanho antigo.
	 */
	private final List<Runnable> toolbarSizers = new ArrayList<>();

	/** Altura (ja com zoom) de todo controle da barra superior. */
	private int toolbarControlHeight() {
		return scaledPx(Density.pick(TOOLBAR_CONTROL_HEIGHT, TOOLBAR_CONTROL_HEIGHT_COMPACT));
	}
	/** Espaco entre controles do MESMO grupo / em volta de um separador de grupos. */
	private static final int TOOLBAR_GAP = 4;
	private static final int TOOLBAR_GROUP_GAP = 12;

	/**
	 * {@code | Conexao | Executar..Salvar ...... Busca/Resultados/Ajustes |}
	 * — pedido do usuario: a conexao (e seus botoes) na ponta ESQUERDA, em
	 * cima do painel lateral (que mostra os objetos DESSA conexao), e o
	 * grupo de execucao alinhado com o editor SQL, perto do script que ele
	 * executa. Posicionamento em {@link ToolbarLayout}; a barra se refaz
	 * sempre que o editor muda de lugar (painel lateral redimensionado,
	 * aberto/fechado, trocado de lado).
	 */
	private JComponent buildToolbar() {
		JComponent leftGroup = buildCoreActionsGroup();
		JComponent connectionBar = buildConnectionBar();
		JComponent rightGroup = buildTrailingGroup();

		JPanel mainBar = new JPanel();
		mainBar.setLayout(new ToolbarLayout(connectionBar, leftGroup, rightGroup,
				() -> editorLeftEdge(mainBar), this::toolbarControlHeight,
				() -> scaledPx(CONNECTION_PILL_MAX_WIDTH), Spacing.MD));
		mainBar.setOpaque(false);
		mainBar.setBorder(BorderFactory.createEmptyBorder(Spacing.SM, Spacing.MD, Spacing.SM, Spacing.MD));
		mainBar.add(connectionBar);
		mainBar.add(leftGroup);
		mainBar.add(rightGroup);

		// Editor mudou de posicao (painel lateral arrastado/aberto/fechado):
		// realinha o grupo de execucao. HierarchyBounds pega o movimento de
		// QUALQUER ancestral (a divisoria do painel lateral move o split
		// inteiro, nao o editor dentro dele).
		if (editorAreaPanel != null) {
			Runnable relayout = () -> {
				mainBar.revalidate();
				mainBar.repaint();
			};
			editorAreaPanel.addComponentListener(new ComponentAdapter() {
				@Override
				public void componentResized(ComponentEvent e) {
					relayout.run();
				}

				@Override
				public void componentMoved(ComponentEvent e) {
					relayout.run();
				}
			});
			editorAreaPanel.addHierarchyBoundsListener(new java.awt.event.HierarchyBoundsAdapter() {
				@Override
				public void ancestorMoved(java.awt.event.HierarchyEvent e) {
					relayout.run();
				}

				@Override
				public void ancestorResized(java.awt.event.HierarchyEvent e) {
					relayout.run();
				}
			});
		}

		toolbarBar = mainBar;
		// initWorkspaces() ja rodou (ver buildEditorArea) quando chegamos aqui,
		// entao editorTabs ja tem a aba inicial — reflete o estado real dela no
		// botao Salvar desde o primeiro desenho, em vez de nascer sempre habilitado.
		updateSaveButtonState();
		return mainBar;
	}

	/**
	 * X (nas coordenadas da barra) onde o conteudo do editor SQL comeca —
	 * borda das abas, descontado o respiro interno; -1 antes do primeiro
	 * layout.
	 */
	private int editorLeftEdge(JComponent bar) {
		if (editorAreaPanel == null || !editorAreaPanel.isShowing() || !bar.isShowing()) {
			return -1;
		}
		int inset = editorAreaPanel.getInsets().left;
		return SwingUtilities.convertPoint(editorAreaPanel, inset, 0, bar).x;
	}

	/**
	 * Grupo da esquerda: [Executar ▾] | [Formatar ▾] [Plano] | [Salvar ▾].
	 * Cada seta de menu fica COLADA ao seu botao (ver {@link SplitButton}) —
	 * antes eram setas {@code >} soltas que pareciam navegacao. Separadores
	 * finos dividem execucao, edicao e arquivo. Os botoes sao ligados ao
	 * {@link #actions registro de acoes}: nome, atalho na dica e habilitacao
	 * vem de la.
	 */
	private JComponent buildCoreActionsGroup() {
		runButton = new NButton("Executar", NButton.Kind.PRIMARY);
		runButton.setIcon(Icons.get(IconType.RUN, 14, Color.WHITE));
		runButton.setIconTextGap(7);
		runButton.setMargin(new Insets(0, 14, 0, 12));
		runButton.setFont(runButton.getFont().deriveFont(Font.BOLD));
		runButton.addActionListener(e -> {
			if (isCurrentRunning()) {
				cancelExecution(currentEditor());
			} else {
				onRun();
			}
		});
		runSplit = new SplitButton(runButton, "Opções de execução", this::buildRunMenu);
		// Largura fixa (a de "Executar", o texto mais longo): virar "Parar"
		// durante a execucao nao pode empurrar o resto da barra.
		bindControlHeight(runSplit);

		schemaButton = new JButton() {
			private static final long serialVersionUID = 1L;

			/** Altura da barra; largura do texto, com teto (nome longo trunca, completo na dica). */
			@Override
			public Dimension getPreferredSize() {
				Dimension d = super.getPreferredSize();
				return new Dimension(Math.min(d.width, scaledPx(220)), toolbarControlHeight());
			}

			@Override
			public Dimension getMaximumSize() {
				return getPreferredSize();
			}

			@Override
			public Dimension getMinimumSize() {
				return getPreferredSize();
			}
		};
		Buttons.styleIconButton(schemaButton);
		schemaButton.setIcon(new ChevronIcon(() -> GridTheme.MUTED_TEXT));
		schemaButton.setHorizontalTextPosition(javax.swing.SwingConstants.LEFT);
		schemaButton.setIconTextGap(6);
		schemaButton.setMargin(new Insets(0, 8, 0, 8));
		schemaButton.addActionListener(e -> objectExplorer.showSchemaQuickSwitch(schemaButton));
		updateSchemaButton();

		JButton formatButton = Buttons.iconButton(IconType.FORMAT, 16, () -> GridTheme.MUTED_TEXT);
		actions.bind(formatButton, "format");
		squareToolbarButton(formatButton);
		SplitButton formatSplit = new SplitButton(formatButton, "Presets e opções de formatação", this::buildFormatMenu);
		bindControlHeight(formatSplit);

		// "Plano" com texto (antes so um icone de "informacao", que ninguem
		// associava ao EXPLAIN sem passar o mouse).
		JButton planButton = new JButton("Plano");
		Buttons.styleIconButton(planButton);
		Buttons.bindThemedIcon(planButton, IconType.PLAN, 16, () -> GridTheme.MUTED_TEXT);
		actions.bind(planButton, "explain");
		planButton.setIconTextGap(6);
		planButton.setMargin(new Insets(0, 8, 0, 10));
		planButton.setForeground(GridTheme.MUTED_TEXT);
		fixHeight(planButton);

		saveQueryButton = Buttons.iconButton(IconType.SAVE, 16, () -> GridTheme.MUTED_TEXT);
		actions.bind(saveQueryButton, "save");
		squareToolbarButton(saveQueryButton);
		SplitButton saveSplit = new SplitButton(saveQueryButton, "Opções de salvamento", this::buildSaveMenu);
		bindControlHeight(saveSplit);

		JPanel group = toolbarRow();
		group.add(runSplit);
		group.add(javax.swing.Box.createHorizontalStrut(scaledPx(TOOLBAR_GAP)));
		group.add(schemaButton);
		addToolbarSeparator(group);
		group.add(formatSplit);
		group.add(javax.swing.Box.createHorizontalStrut(scaledPx(TOOLBAR_GAP)));
		group.add(planButton);
		addToolbarSeparator(group);
		group.add(saveSplit);
		refreshRunButtonState();
		return group;
	}

	/**
	 * Texto/estado do seletor de esquema: esquema atual, "Selecionar esquema"
	 * conectado sem esquema, ou desabilitado sem conexao.
	 */
	private void updateSchemaButton() {
		if (schemaButton == null) {
			return;
		}
		boolean connected = activeWorkspace != null && activeWorkspace.mgr.isConnected();
		ConnectionProfile p = (activeWorkspace != null) ? activeWorkspace.profile : null;
		String schema = (currentSchema != null) ? currentSchema.name() : (p != null ? p.schema() : null);
		boolean hasSchema = schema != null && !schema.isBlank();
		schemaButton.setText(!connected ? "Sem esquema" : (hasSchema ? schema : "Selecionar esquema"));
		schemaButton.setEnabled(connected);
		schemaButton.setForeground(hasSchema && connected ? UIManager.getColor("Label.foreground") : GridTheme.MUTED_TEXT);
		schemaButton.setToolTipText(connected
				? "<html>Esquema em que o script roda" + (hasSchema ? ": <b>" + HtmlText.escape(schema) + "</b>" : "")
						+ "<br><i>Clique para trocar</i></html>"
				: "Conecte para escolher o esquema");
		schemaButton.revalidate();
		if (toolbarBar != null) {
			toolbarBar.revalidate();
			toolbarBar.repaint();
		}
	}

	/** Linha horizontal de controles da barra, todos centralizados na mesma altura. */
	private static JPanel toolbarRow() {
		JPanel row = new JPanel();
		row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
		row.setOpaque(false);
		return row;
	}

	/** Registra e aplica um ajuste de altura da barra (ver {@link #toolbarSizers}). */
	private void bindToolbarSize(Runnable sizer) {
		toolbarSizers.add(sizer);
		sizer.run();
	}

	/** Botao so de icone quadrado, na altura da barra. */
	private void squareToolbarButton(JButton b) {
		b.setMargin(new Insets(0, 0, 0, 0));
		bindToolbarSize(() -> {
			int size = toolbarControlHeight();
			b.setPreferredSize(new Dimension(size, size));
			b.setMinimumSize(b.getPreferredSize());
			b.setMaximumSize(b.getPreferredSize());
		});
	}

	/** Mantem a largura natural e fixa a altura da barra. */
	private void fixHeight(JButton b) {
		bindToolbarSize(() -> {
			b.setPreferredSize(null); // largura natural de novo (texto/fonte podem ter mudado)
			Dimension d = b.getPreferredSize();
			b.setPreferredSize(new Dimension(d.width, toolbarControlHeight()));
			b.setMinimumSize(b.getPreferredSize());
			b.setMaximumSize(b.getPreferredSize());
		});
	}

	/** Botao com seta de menu colada (ver {@link SplitButton}) na altura da barra. */
	private void bindControlHeight(SplitButton split) {
		bindToolbarSize(() -> split.setControlHeight(toolbarControlHeight()));
	}

	/** Separador de grupos com o mesmo respiro dos dois lados. */
	private void addToolbarSeparator(JPanel row) {
		int gap = scaledPx(TOOLBAR_GROUP_GAP);
		row.add(javax.swing.Box.createHorizontalStrut(gap));
		JComponent sep = toolbarSeparator();
		bindToolbarSize(() -> {
			Dimension d = new Dimension(1, toolbarControlHeight());
			sep.setPreferredSize(d);
			sep.setMinimumSize(d);
			sep.setMaximumSize(d);
		});
		row.add(sep);
		row.add(javax.swing.Box.createHorizontalStrut(gap));
	}

	/** Linha vertical fina entre grupos de botoes da barra (60% da altura, centralizada). */
	private static JComponent toolbarSeparator() {
		JComponent sep = new JComponent() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics g) {
				int inset = getHeight() / 5;
				g.setColor(GridTheme.HEADER_BORDER);
				g.fillRect(0, inset, 1, getHeight() - 2 * inset);
			}
		};
		return sep;
	}

	/**
	 * Grupo da direita: paleta de comandos, mostrar/ocultar resultados e
	 * configuracoes. O tema (uso raro) saiu daqui e foi para o menu de
	 * configuracoes; o localizar do editor continua no Ctrl+F e na paleta.
	 */
	private JPanel buildTrailingGroup() {
		JPanel trailing = toolbarRow();

		JButton palette = Buttons.iconButton(IconType.SEARCH, 16, () -> GridTheme.MUTED_TEXT);
		actions.bind(palette, "palette");
		squareToolbarButton(palette);

		JButton toggleResults = Buttons.iconButton(IconType.PANEL_BOTTOM, 16, () -> GridTheme.MUTED_TEXT);
		actions.bind(toggleResults, "results");
		squareToolbarButton(toggleResults);

		JButton settingsButton = Buttons.iconButton(IconType.SETTINGS, 16, () -> GridTheme.MUTED_TEXT);
		settingsButton.setToolTipText("Configurações: layout, tema, zoom e conexão");
		settingsButton.addActionListener(e -> buildLayoutMenu().show(settingsButton, 0, settingsButton.getHeight() + 2));
		squareToolbarButton(settingsButton);

		trailing.add(palette);
		trailing.add(javax.swing.Box.createHorizontalStrut(scaledPx(TOOLBAR_GAP)));
		trailing.add(toggleResults);
		trailing.add(javax.swing.Box.createHorizontalStrut(scaledPx(TOOLBAR_GAP)));
		trailing.add(settingsButton);
		return trailing;
	}

	/** Menu do "Executar ▾": variantes da execucao (o clique direto roda a selecao, ou a aba inteira). */
	private JPopupMenu buildRunMenu() {
		JPopupMenu menu = new JPopupMenu();
		menu.add(actions.menuItem("runStatement"));
		menu.add(actions.menuItem("runScript"));
		return menu;
	}

	/** Menu do "Salvar ▾" — "Salvar como nova query" sempre cria uma copia, mesmo se a aba ja estiver ligada a uma. */
	private JPopupMenu buildSaveMenu() {
		JPopupMenu menu = new JPopupMenu();
		menu.add(actions.menuItem("saveAsNew"));
		return menu;
	}

	/** {@code true} se o terminal SQL visivel agora esta executando algo. */
	private boolean isCurrentRunning() {
		SqlEditorPane cur = currentEditor();
		return cur != null && terminalExecutions.containsKey(cur);
	}

	/** Ha texto na aba atual (salvar faz sentido). */
	private boolean currentEditorHasContent() {
		SqlEditorPane editor = currentEditor();
		return editor != null && editor.fullText() != null && !editor.fullText().isBlank();
	}

	/**
	 * Registro central das acoes da janela (ver {@link AppActions}): botoes
	 * da barra, menus, atalhos globais e a paleta de comandos usam estas
	 * definicoes. Atalhos marcados {@code global=false} sao tratados pelo
	 * proprio editor SQL (ver {@code SqlEditorPane}); aqui so aparecem na
	 * dica e na paleta.
	 */
	private void registerActions() {
		String exec = "Execução";
		String edit = "Edição";
		String file = "Arquivo";
		String nav = "Navegação";
		String view = "Exibicao";
		String conn = "Conexão";
		String tools = "Ferramentas";
		java.util.function.BooleanSupplier hasEditor = () -> currentEditor() != null;
		java.util.function.BooleanSupplier canRun = () -> currentEditor() != null && !isCurrentRunning();
		java.util.function.BooleanSupplier connected = () -> activeWorkspace != null && activeWorkspace.mgr.isConnected();

		actions.register("run", "Executar", exec, "control ENTER", false, canRun, this::onRun);
		actions.register("runStatement", "Executar instrução sob o cursor", exec, "control shift ENTER", true, canRun,
				() -> currentEditor().runStatementUnderCaret());
		actions.register("runScript", "Executar script inteiro (ignora a seleção)", exec, null, false, canRun,
				() -> currentEditor().runWholeScript());
		actions.register("stop", "Parar execução", exec, "ESCAPE", true, this::isCurrentRunning,
				() -> cancelExecution(currentEditor()));
		actions.register("explain", "Plano de execução (EXPLAIN)", exec, "control shift E", true, hasEditor,
				this::onExplain);

		actions.register("format", "Formatar SQL", edit, "control shift F", false, hasEditor,
				() -> currentEditor().formatText());
		actions.register("find", "Localizar e substituir no editor", edit, "control F", false, hasEditor,
				() -> currentEditor().openFindReplace());

		actions.register("newTab", "Nova aba SQL", file, "control T", true, () -> true, () -> {
			if (!addQueryTab()) {
				selectLastRealTab();
			}
		});
		actions.register("closeTab", "Fechar aba SQL", file, "control W", true, () -> realTabCount() > 1,
				() -> closeQueryTab(editorTabs.getSelectedIndex()));
		actions.register("reopenTab", "Reabrir aba fechada", file, "control shift T", true,
				() -> activeWorkspace != null && !activeWorkspace.closedTabs.isEmpty(), this::reopenClosedTab);
		// Ctrl+PgUp/PgDn ja trocam de aba nativamente no JTabbedPane — aqui so
		// aparecem na paleta; o atalho em si e tratado em #newTerminalTabsPane
		// (para pular a aba "+", que abriria uma query nova).
		actions.register("nextScript", "Próximo script", nav, "control PAGE_DOWN", false, () -> realTabCount() > 1,
				() -> selectScript(1));
		actions.register("prevScript", "Script anterior", nav, "control PAGE_UP", false, () -> realTabCount() > 1,
				() -> selectScript(-1));
		actions.register("nextConnection", "Próxima conexão aberta", nav, "control alt PAGE_DOWN", true,
				() -> openConnectionTabCount() > 1, () -> selectConnectionTab(1));
		actions.register("prevConnection", "Conexão aberta anterior", nav, "control alt PAGE_UP", true,
				() -> openConnectionTabCount() > 1, () -> selectConnectionTab(-1));
		actions.register("save", "Salvar query", file, "control S", true, this::currentEditorHasContent,
				this::onSaveQuery);
		actions.register("saveAsNew", "Salvar como nova query...", file, "control shift S", true,
				this::currentEditorHasContent, () -> onSaveQuery(true));

		actions.register("sidePanel", "Mostrar/recolher painel lateral", nav, "control B", true, () -> true,
				() -> sidePanel.toggle());
		actions.register("objetos", "Abrir Objetos", nav, "control 1", true, () -> true, () -> sidePanel.show("objetos"));
		actions.register("sqls", "Abrir SQLs abertos", nav, "control 2", true, () -> true, () -> sidePanel.show("sqls"));
		actions.register("favoritos", "Abrir Favoritos", nav, "control 3", true, () -> true,
				() -> sidePanel.show("favoritos"));
		actions.register("historico", "Abrir Histórico", nav, "control 4", true, () -> true,
				() -> sidePanel.show("historico"));
		actions.register("objectSearch", "Buscar objeto na arvore", nav, "control K", true, () -> true,
				this::focusObjectSearch);
		actions.register("refreshObjects", "Atualizar objetos", nav, "control R", true, connected,
				() -> objectExplorer.refreshObjectTree(true));
		actions.register("sidebar", "Mostrar/ocultar barra lateral inteira", nav, "control shift B", true,
				() -> true, this::toggleSidebar);

		actions.register("results", "Mostrar/ocultar resultados", view, "control J", true, () -> true,
				this::toggleResults);
		actions.register("resultsOrientation", "Alternar resultados ao lado/embaixo do editor", view, null, false,
				() -> true, this::toggleResultsOrientation);
		actions.register("sidebarSide", "Mover painel lateral para o outro lado", view, null, false, () -> true,
				this::toggleSidebarSide);
		actions.register("compact", "Alternar modo compacto", view, null, false, () -> true, this::toggleCompactMode);
		actions.register("theme", "Alternar tema claro/escuro", view, null, false, () -> true, this::toggleTheme);
		actions.register("envColors", "Cores dos ambientes (DEV/HML/PROD)...", view, null, false, () -> true,
				this::chooseEnvironmentColors);
		// Um comando por tema na paleta de comandos ("Tema: Nord"...).
		for (AppTheme t : AppTheme.values()) {
			actions.register("theme." + t.name(), "Tema: " + t.label(), view, null, false, () -> true,
					() -> applyTheme(t));
		}
		actions.register("zoomIn", "Aumentar zoom da interface", view, "control EQUALS", true, () -> true,
				this::zoomIn);
		actions.register("zoomOut", "Diminuir zoom da interface", view, "control MINUS", true, () -> true,
				this::zoomOut);
		actions.register("zoomReset", "Zoom padrão", view, "control 0", true, () -> true, this::resetZoom);
		actions.register("palette", "Paleta de comandos", view, "control shift P", true, () -> true,
				this::showCommandPalette);

		actions.register("manageConnections", "Conexões salvas", conn, null, false, () -> true,
				() -> showConnectionsPopup(connectionCard.popupAnchor()));
		actions.register("newConnection", "Nova conexão...", conn, null, false, () -> true,
				connectionsPanel::createNewConnection);
		actions.register("changePassword", "Alterar senha da conexão ativa...", conn, null, false,
				() -> activeWorkspace != null && activeWorkspace.profile != null,
				() -> changeConnectionPassword(activeWorkspace != null ? activeWorkspace.profile : null));
		actions.register("switchSchema", "Trocar esquema", conn, null, false, connected,
				() -> objectExplorer.showSchemaQuickSwitch(schemaButton != null ? schemaButton : connectionCard.popupAnchor()));

		actions.register("backup", "Backup e restauração...", tools, null, false, this::backupAvailable,
				objectExplorer::openBackupRestore);
		actions.register("users", "Usuários e privilégios...", tools, null, false,
				() -> activeDialect() != null && activeDialect().security().isPresent(),
				objectExplorer::openUserManagement);
		actions.register("monitor", "Monitor de conexão (sessoes ativas)...", tools, null, false,
				() -> activeDialect() != null && activeDialect().admin().isPresent(), objectExplorer::openProcessList);
		actions.register("serverStatus", "Variáveis e status do servidor...", tools, null, false,
				() -> activeDialect() != null && activeDialect().admin().isPresent(), objectExplorer::openServerStatus);
		actions.register("events", "Eventos e replicação...", tools, null, false,
				() -> activeDialect() != null && activeDialect().replication().isPresent() && currentSchema != null,
				objectExplorer::openEventsReplication);
	}

	/** Dialeto da conexao ativa SE conectada, senao {@code null}. */
	private DatabaseDialect activeDialect() {
		return (activeWorkspace != null && activeWorkspace.mgr.isConnected()) ? activeWorkspace.mgr.dialect() : null;
	}

	/** Backup usa mysqldump/mysql: so para conexoes MySQL conectadas. */
	private boolean backupAvailable() {
		if (activeDialect() == null) {
			return false;
		}
		ProviderType provider = (activeWorkspace.profile != null) ? activeWorkspace.profile.provider() : null;
		return provider == null || provider == ProviderType.MYSQL;
	}

	/**
	 * Paleta de comandos (Ctrl+Shift+P): todas as acoes registradas mais os
	 * objetos do esquema atual (abre as propriedades do objeto escolhido).
	 */
	private void showCommandPalette() {
		List<CommandPalette.Item> items = new ArrayList<>();
		for (AppActions.AppAction a : actions.all()) {
			if (!"palette".equals(a.id())) {
				items.add(new CommandPalette.Item(a.name(), a.category(), a.shortcutLabel(), a.isAvailable(),
						() -> a.actionPerformed(null)));
			}
		}
		SchemaInfo s = currentSchema;
		if (s != null) {
			for (TableInfo t : s.tables()) {
				items.add(new CommandPalette.Item(t.name(), "Tabela · " + s.name(), "", true,
						() -> objectExplorer.openEditorObject("TABLE", t.name(), t)));
			}
			for (TableInfo v : s.views()) {
				items.add(new CommandPalette.Item(v.name(), "View · " + s.name(), "", true,
						() -> objectExplorer.openEditorObject("VIEW", v.name(), v)));
			}
			addPaletteObjects(items, s.procedures(), "PROCEDURE", "Procedure", s.name());
			addPaletteObjects(items, s.functions(), "FUNCTION", "Function", s.name());
			addPaletteObjects(items, s.triggers(), "TRIGGER", "Trigger", s.name());
		}
		new CommandPalette(this, items).show(this);
	}

	private void addPaletteObjects(List<CommandPalette.Item> items, List<String> names, String kind, String label,
			String schemaName) {
		for (String n : names) {
			items.add(new CommandPalette.Item(n, label + " · " + schemaName, "", true,
					() -> objectExplorer.openEditorObject(kind, n, null)));
		}
	}

	/**
	 * Menu de layout: mover painel lateral, alternar orientacao dos resultados,
	 * modo compacto e niveis de zoom (Opcao B da spec: menu, em vez de
	 * drag-and-drop dos paineis).
	 */

	/**
	 * Agrupado por CONTEXTO real de cada opcao (pedido explicito do usuario,
	 * apos revisao visual: "o que for de configuracao de grid deve estar nas
	 * configuracoes de grid, o que for de sql editor nas configuracoes de sql
	 * editor..."), nao mais uma lista unica sem hierarquia — mesma receita de
	 * cabecalho de secao ({@link #formatMenuHeader}) que {@link #buildFormatMenu}
	 * ja usa para "Presets"/"Configuracoes". "Layout" fica com o que afeta a
	 * JANELA inteira; "Conexao" com o que e comportamento de conexao (nao tem
	 * nada de layout); "Grade e arvore" com o que e especifico dos
	 * componentes em linha (grade/arvore/conexoes, ver {@link #resultRowHeightBasePx});
	 * "Aplicativo" com o que nao e nem um nem outro.
	 */
	private JPopupMenu buildLayoutMenu() {
		JPopupMenu menu = new JPopupMenu();

		menu.add(formatMenuHeader("Aparência"));
		menu.add(buildThemeMenu());
		JMenuItem envColors = new JMenuItem("Cores dos ambientes (DEV/HML/PROD)...");
		envColors.addActionListener(a -> chooseEnvironmentColors());
		menu.add(envColors);

		menu.add(formatMenuHeader("Layout"));
		JMenuItem moveSidebar = new JMenuItem(
				sidebarOnRight ? "Mover painel lateral para a esquerda" : "Mover painel lateral para a direita");
		moveSidebar.addActionListener(a -> toggleSidebarSide());
		menu.add(moveSidebar);

		JMenuItem toggleOrientation = new JMenuItem(resultsVertical ? "Resultados embaixo do editor (horizontal)"
				: "Resultados ao lado do editor (vertical)");
		toggleOrientation.addActionListener(a -> toggleResultsOrientation());
		menu.add(toggleOrientation);

		JCheckBoxMenuItem compact = new JCheckBoxMenuItem("Modo compacto", compactMode);
		compact.addActionListener(a -> toggleCompactMode());
		menu.add(compact);

		JMenu zoomMenu = new JMenu("Zoom");
		for (int i = 0; i < ZOOM_LEVELS.length; i++) {
			int idx = i;
			int pct = (int) Math.round(ZOOM_LEVELS[i] * 100);
			// JCheckBoxMenuItem nativo (marcador do FlatLaf), nao mais um
			// caractere Unicode "✓ " colado no texto — ver o mesmo ajuste (e o
			// motivo) em #presetItem: o caractere nao existe em algumas fontes
			// e aparecia como um quadrado vazio ("tofu") no lugar do check,
			// relatado pelo usuario neste menu e no de Espacamento de linhas.
			JCheckBoxMenuItem item = new JCheckBoxMenuItem(pct + "%", i == zoomIndex);
			item.addActionListener(a -> setZoomIndex(idx));
			zoomMenu.add(item);
		}
		zoomMenu.addSeparator();
		JMenuItem reset = new JMenuItem("Redefinir (Ctrl+0)");
		reset.addActionListener(a -> resetZoom());
		zoomMenu.add(reset);
		menu.add(zoomMenu);

		menu.addSeparator();
		menu.add(formatMenuHeader("Grade e arvore"));
		// Espacamento de linhas — pedido explicito do usuario, independente do
		// Zoom acima (que escala a interface inteira): so a altura de linha
		// dos componentes em formato de linha unica (icone + texto) — grade
		// de resultados, arvore de Objetos e lista de abas de SQL (ver
		// #sqlEditorsList). Historico/Consultas Salvas/Conexoes ficam de
		// fora: sao cards de DUAS linhas, estrutura diferente o bastante pra
		// essa mesma escala (18-34px) quebrar o layout deles — a lista de
		// Conexoes passou a ser card de 2 linhas numa revisao visual
		// (ConnectionRenderer), entao connectionsPanel.setRowHeight(...)
		// abaixo virou no-op de proposito (ver seu javadoc).
		JMenu rowSpacingMenu = new JMenu("Espacamento de linhas");
		for (int i = 0; i < ROW_SPACING_LEVELS.length; i++) {
			int idx = i;
			JCheckBoxMenuItem item = new JCheckBoxMenuItem(
					ROW_SPACING_LABELS[i] + " (" + ROW_SPACING_LEVELS[i] + "px)", i == rowSpacingIndex);
			item.addActionListener(a -> setRowSpacingIndex(idx));
			rowSpacingMenu.add(item);
		}
		menu.add(rowSpacingMenu);

		menu.addSeparator();
		menu.add(formatMenuHeader("Conexão"));
		JCheckBoxMenuItem keepAlive = new JCheckBoxMenuItem("Manter conexão viva (keep-alive)", keepAliveEnabled);
		keepAlive.setToolTipText("Roda um SELECT de teste a cada " + keepAliveIntervalLabel() + " de ociosidade, "
				+ "só nas conexões que já estão abertas, pra evitar que caiam por inatividade.");
		keepAlive.addActionListener(a -> toggleKeepAlive());
		menu.add(keepAlive);

		JMenuItem keepAliveInterval = new JMenuItem("Intervalo do keep-alive... (" + keepAliveIntervalLabel() + ")");
		keepAliveInterval.addActionListener(a -> configureKeepAliveInterval());
		menu.add(keepAliveInterval);

		menu.addSeparator();
		menu.add(formatMenuHeader("Aplicativo"));
		JMenuItem checkUpdates = new JMenuItem("Verificar atualizações...");
		checkUpdates.addActionListener(a -> checkForUpdates(true));
		menu.add(checkUpdates);

		return menu;
	}

	/** Consulta curta usada para mostrar, no tooltip de cada preset, como ele fica. */
	private static final String FORMAT_PREVIEW_SQL = "select c.id, c.nome, count(p.id) as total from clientes c "
			+ "inner join pedidos p on p.cliente_id = c.id where c.ativo = 1 and p.valor > 100 "
			+ "group by c.id, c.nome order by total desc";

	/**
	 * Menu de formatacao: estilo (do mais compacto ao mais classico), caixa
	 * das palavras-chave, recuo, JSON e fonte do editor. Cada estilo mostra
	 * um exemplo formatado no tooltip, com as opcoes atuais.
	 */
	private JPopupMenu buildFormatMenu() {
		JPopupMenu menu = new JPopupMenu();

		menu.add(formatMenuHeader("Estilo"));
		ButtonGroup presets = new ButtonGroup();
		menu.add(presetItem(presets, SqlFormatter.Style.COMPACT, "Compacto (uma linha por instrução)"));
		menu.add(presetItem(presets, SqlFormatter.Style.CLAUSES, "Uma clausula por linha"));
		menu.add(presetItem(presets, SqlFormatter.Style.STANDARD, "Padrão (recomendado)"));
		menu.add(presetItem(presets, SqlFormatter.Style.COMMA_FIRST, "Virgula no início da linha"));
		menu.add(presetItem(presets, SqlFormatter.Style.ALIGNED, "Tabulado (palavras-chave a esquerda)"));
		menu.add(presetItem(presets, SqlFormatter.Style.RIVER, "Rio (palavras-chave a direita, classico)"));

		menu.addSeparator();
		menu.add(formatMenuHeader("Palavras-chave"));
		ButtonGroup cases = new ButtonGroup();
		menu.add(keywordCaseItem(cases, SqlFormatter.KeywordCase.UPPER, "MAIUSCULAS (SELECT, FROM)"));
		menu.add(keywordCaseItem(cases, SqlFormatter.KeywordCase.LOWER, "minusculas (select, from)"));
		menu.add(keywordCaseItem(cases, SqlFormatter.KeywordCase.PRESERVE, "Manter como digitado"));

		menu.addSeparator();
		menu.add(formatMenuHeader("Recuo"));
		ButtonGroup indents = new ButtonGroup();
		menu.add(indentItem(indents, 2));
		menu.add(indentItem(indents, 4));

		menu.addSeparator();
		menu.add(formatMenuHeader("Opções"));
		JCheckBoxMenuItem json = new JCheckBoxMenuItem("Indentar funções JSON (JSON_OBJECT/JSON_ARRAY)",
				formatState.indentJson());
		json.addActionListener(a -> {
			formatState = formatState.withIndentJson(!formatState.indentJson());
			saveFormatState();
		});
		menu.add(json);

		JMenuItem chooseFont = new JMenuItem("Escolher fonte do editor...");
		chooseFont.addActionListener(a -> chooseEditorFont());
		menu.add(chooseFont);

		return menu;
	}

	/** Cabecalho de secao do menu de formatacao — mesmo estilo de "OBJETOS"/"CONEXOES" do resto da IDE. */
	private JComponent formatMenuHeader(String text) {
		JLabel label = sectionHeader(text);
		label.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
		return label;
	}

	/**
	 * Item de preset de formatacao (radio: os estilos sao mutuamente
	 * exclusivos). O tooltip mostra a consulta de exemplo ja formatada no
	 * estilo, para o usuario comparar antes de escolher.
	 */
	private JRadioButtonMenuItem presetItem(ButtonGroup group, SqlFormatter.Style style, String label) {
		JRadioButtonMenuItem item = new JRadioButtonMenuItem(label, formatState.style() == style);
		group.add(item);
		item.setToolTipText(formatPreviewTooltip(formatState.withStyle(style)));
		item.addActionListener(a -> {
			formatState = formatState.withStyle(style);
			saveFormatState();
			if (statusBar != null) {
				statusBar.setText(" Estilo de formatação: " + label);
			}
		});
		return item;
	}

	private JRadioButtonMenuItem keywordCaseItem(ButtonGroup group, SqlFormatter.KeywordCase kc, String label) {
		JRadioButtonMenuItem item = new JRadioButtonMenuItem(label, formatState.keywordCase() == kc);
		group.add(item);
		item.addActionListener(a -> {
			formatState = formatState.withKeywordCase(kc);
			saveFormatState();
		});
		return item;
	}

	private JRadioButtonMenuItem indentItem(ButtonGroup group, int width) {
		JRadioButtonMenuItem item = new JRadioButtonMenuItem(width + " espacos", formatState.indentWidth() == width);
		group.add(item);
		item.addActionListener(a -> {
			formatState = formatState.withIndentWidth(width);
			saveFormatState();
		});
		return item;
	}

	/** Tooltip HTML com a consulta de exemplo formatada no estado informado (fonte monoespacada). */
	private static String formatPreviewTooltip(FormatPreferences.State state) {
		String formatted = state.buildFormatter().format(FORMAT_PREVIEW_SQL);
		if (formatted.length() > 110 && formatted.indexOf('\n') < 0) {
			// COMPACT: quebra visual so no tooltip, para nao gerar uma janela gigante
			formatted = formatted.substring(0, 107) + "...";
		}
		return "<html><pre style='font-family:monospace;margin:4px'>" + HtmlText.escape(formatted)
				+ "</pre></html>";
	}

	/**
	 * Abre o seletor de fonte do editor e aplica a escolha a todas as abas abertas.
	 */
	private void chooseEditorFont() {
		List<String> fonts = SqlEditorPane.availableEditorFonts();
		List<String> options = new ArrayList<>();
		options.add("Automático (recomendado pelo sistema)");
		options.addAll(fonts);

		String current = formatState.editorFontFamily();
		int currentIdx = (current == null || current.isBlank()) ? 0 : options.indexOf(current);
		if (currentIdx < 0) {
			currentIdx = 0;
		}

		JComboBox<String> combo = new JComboBox<>(options.toArray(new String[0]));
		combo.setSelectedIndex(currentIdx);
		combo.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
					boolean cellHasFocus) {
				JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
				if (value instanceof String fam && index >= 1) {
					l.setFont(new Font(fam, Font.PLAIN, 13));
					l.setText(fam + "   —   SELECT * FROM tabela;");
				}
				return l;
			}
		});

		JPanel panel = new JPanel(new BorderLayout(0, 8));
		panel.add(new JLabel("Fonte do editor SQL:"), BorderLayout.NORTH);
		panel.add(combo, BorderLayout.CENTER);
		panel.setPreferredSize(new Dimension(420, 70));

		int opt = JOptionPane.showConfirmDialog(this, panel, "Escolher fonte do editor", JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE);
		if (opt != JOptionPane.OK_OPTION) {
			return;
		}
		int sel = combo.getSelectedIndex();
		String chosen = (sel <= 0) ? "" : options.get(sel);
		formatState = formatState.withEditorFontFamily(chosen);
		saveFormatState();
		applyEditorFontToOpenTabs();
		if (statusBar != null) {
			statusBar.setText(" Fonte do editor: " + (chosen.isEmpty() ? "automatica" : chosen));
		}
	}

	private void styleRunButton() {
		refreshRunButtonState();
	}

	/**
	 * Recolhe/expande o painel lateral, focando o editor (ciente do lado atual).
	 */
	private void toggleSidebar() {
		// Sem divisoria pra mexer (mainLayout e BorderLayout, nao mais
		// JSplitPane, ver o javadoc do campo): esconder/mostrar o rail e so
		// alternar visibilidade — a regiao WEST/EAST do BorderLayout
		// automaticamente colapsa pra zero quando o filho fica invisivel, e
		// volta pra largura preferida (64px) quando fica visivel de novo.
		leftSide.setVisible(!leftSide.isVisible());
		sidePanel.setSuppressed(!leftSide.isVisible());
		mainLayout.revalidate();
		mainLayout.repaint();
		focusEditor();
	}

	/**
	 * Recolhe/expande a area de resultados (ciente da orientacao atual), focando o
	 * editor.
	 */
	private void toggleResults() {
		setResultsVisible(!resultsArea.isVisible());
		focusEditor();
	}

	/** Mecanica pura de mostrar/esconder Resultados (ver {@link #toggleResults}), SEM mover o foco. */
	private void setResultsVisible(boolean visible) {
		if (resultsArea.isVisible() == visible) {
			return;
		}
		boolean horizontalSplit = centerSplit.getOrientation() == JSplitPane.VERTICAL_SPLIT;
		if (!visible) {
			resultsLoc = centerSplit.getDividerLocation();
			resultsArea.setVisible(false);
			centerSplit.setDividerSize(0);
			centerSplit.setDividerLocation(horizontalSplit ? centerSplit.getHeight() : centerSplit.getWidth());
		} else {
			resultsArea.setVisible(true);
			centerSplit.setDividerSize(4);
			if (resultsLoc > 0) {
				centerSplit.setDividerLocation(resultsLoc);
			} else {
				centerSplit.setResizeWeight(0.62);
				centerSplit.setDividerLocation(0.62);
			}
		}
		centerSplit.revalidate();
	}

	/**
	 * Alterna "modo foco" do EDITOR: esconde o painel lateral E os resultados
	 * (reaproveitando {@link #toggleSidebar()}/{@link #toggleResults()}, as
	 * mesmas acoes ja usadas por Ctrl+Shift+B/Ctrl+J) para a aba de SQL ocupar a
	 * janela inteira — chamado pelo botao "Expandir" da barra de acoes
	 * rapidas do editor (ver {@code SqlEditorPane#buildBreadcrumbBar}).
	 * Alternar de novo (em QUALQUER aba, o estado e da janela, nao da aba)
	 * desfaz, restaurando so o que este modo escondeu — se o usuario ja
	 * tinha os resultados fechados por conta propria ANTES de expandir, eles
	 * continuam fechados depois de recolher.
	 */
	private void toggleEditorFocusMode() {
		if (!editorFocusMode) {
			editorFocusHadSidebar = leftSide.isVisible();
			editorFocusHadResults = resultsArea != null && resultsArea.isVisible();
			if (editorFocusHadSidebar) {
				toggleSidebar();
			}
			if (editorFocusHadResults) {
				toggleResults();
			}
			editorFocusMode = true;
		} else {
			if (editorFocusHadSidebar && !leftSide.isVisible()) {
				toggleSidebar();
			}
			if (editorFocusHadResults && resultsArea != null && !resultsArea.isVisible()) {
				toggleResults();
			}
			editorFocusMode = false;
		}
	}

	/**
	 * Alterna "modo foco" dos RESULTADOS: esconde o painel lateral e empurra
	 * o divisor central quase todo para o lado dos resultados (sem esconder
	 * o editor de vez — so sobra uma faixa minima dele) — chamado pelo
	 * botao "Expandir" do cabecalho de RESULTADOS (ver
	 * {@code #buildResultsArea}). Mesma logica de restaurar SO o que este
	 * modo mexeu, ver {@link #toggleEditorFocusMode}.
	 */
	public void toggleResultsFocusMode() {
		if (!resultsFocusMode) {
			resultsFocusHadSidebar = leftSide.isVisible();
			resultsFocusPrevDividerLoc = centerSplit.getDividerLocation();
			if (resultsFocusHadSidebar) {
				toggleSidebar();
			}
			if (resultsArea != null && !resultsArea.isVisible()) {
				toggleResults();
			}
			centerSplit.setDividerLocation(40);
			resultsFocusMode = true;
		} else {
			if (resultsFocusHadSidebar && !leftSide.isVisible()) {
				toggleSidebar();
			}
			if (resultsFocusPrevDividerLoc > 0) {
				centerSplit.setDividerLocation(resultsFocusPrevDividerLoc);
			} else {
				centerSplit.setResizeWeight(0.62);
				centerSplit.setDividerLocation(0.62);
			}
			resultsFocusMode = false;
		}
		centerSplit.revalidate();
		focusEditor();
	}

	private void focusEditor() {
		SqlEditorPane editor = currentEditor();
		if (editor != null) {
			editor.textArea().requestFocusInWindow();
		}
	}

	/**
	 * Atalhos globais: Ctrl+B (painel lateral), Ctrl+Shift+B (rail + painel),
	 * Ctrl+1..4 (secoes do painel lateral), Ctrl+J (resultados), Ctrl +/-/0
	 * (zoom da UI), Ctrl+K (busca de objetos).
	 */
	private void registerWindowShortcuts() {
		JComponent rp = getRootPane();
		actions.bindShortcuts(rp);
		// Alt+1..9: vai direto ao N-esimo script da conexao ativa (fora da
		// paleta de proposito — 9 entradas iguais so poluiriam a lista).
		for (int n = 1; n <= 9; n++) {
			int index = n - 1;
			String key = "nureal:script" + n;
			rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("alt " + n), key);
			rp.getActionMap().put(key, new AbstractAction() {
				private static final long serialVersionUID = 1L;

				@Override
				public void actionPerformed(ActionEvent e) {
					selectScriptAt(index);
				}
			});
		}
		// Apelidos das teclas de zoom (teclado numerico / "+" com Shift).
		bindAlias(rp, "control PLUS", "zoomIn");
		bindAlias(rp, "control ADD", "zoomIn");
		bindAlias(rp, "control SUBTRACT", "zoomOut");
	}

	private static void bindAlias(JComponent rp, String keyStroke, String actionId) {
		rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(keyStroke), "app:" + actionId);
	}

	// ---------- Inversao do painel lateral ----------

	/**
	 * Move o rail de icones (ver {@link #buildLeftSide}) pro outro lado —
	 * so troca a regiao do {@link #mainLayout} (WEST/EAST); sem divisoria
	 * pra recalcular, ao contrario da versao antiga com {@code JSplitPane}.
	 */
	private void toggleSidebarSide() {
		sidebarOnRight = !sidebarOnRight;
		mainLayout.remove(leftSide);
		mainLayout.add(leftSide, sidebarOnRight ? BorderLayout.EAST : BorderLayout.WEST);
		sidePanel.setOnRight(sidebarOnRight);
		iconRail.setIndicatorOnRight(sidebarOnRight);
		mainLayout.revalidate();
		mainLayout.repaint();
		focusEditor();
		saveUiState();
		if (statusBar != null) {
			statusBar.setText(" Painel lateral movido para a " + (sidebarOnRight ? "direita" : "esquerda") + ".");
		}
	}

	// ---------- Orientacao do painel de Resultados ----------

	/**
	 * Alterna entre Resultados embaixo do editor (horizontal) e ao lado (vertical).
	 */
	public void toggleResultsOrientation() {
		resultsVertical = !resultsVertical;
		centerSplit.setOrientation(resultsVertical ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT);
		centerSplit.setResizeWeight(0.62);
		resultsLoc = -1;
		centerSplit.setDividerLocation(0.62);
		centerSplit.revalidate();
		centerSplit.repaint();
		resultsController.refreshOrientationIcon();
		focusEditor();
		saveUiState();
		if (statusBar != null) {
			statusBar.setText(" Resultados: layout "
					+ (resultsVertical ? "vertical (lado a lado)" : "horizontal (embaixo)") + ".");
		}
	}

	// ---------- Zoom global da interface ----------

	private void captureBaseFont() {
		if (baseDefaultFont == null) {
			Font f = UIManager.getFont("defaultFont");
			baseDefaultFont = (f != null) ? f : new Font(Font.SANS_SERIF, Font.PLAIN, 12);
		}
	}

	private static int clampZoomIndex(int index) {
		return Math.max(0, Math.min(ZOOM_LEVELS.length - 1, index));
	}

	private double currentScale() {
		return ZOOM_LEVELS[zoomIndex];
	}

	/**
	 * Tamanho em px escalado pelo zoom atual. O modo compacto NAO entra aqui
	 * (antes multiplicava tudo por 0,6, inclusive linhas, cabecalho da grade e
	 * popups — ilegivel): cada faixa decide o proprio tamanho compacto via
	 * {@link Density}, e so entao aplica o zoom com este metodo.
	 */
	public int scaledPx(int basePx) {
		double v = basePx * currentScale();
		return Math.max(1, (int) Math.round(v));
	}

	// ---------- Espacamento de linhas da grade de resultados ----------

	private static int clampRowSpacingIndex(int index) {
		return Math.max(0, Math.min(ROW_SPACING_LEVELS.length - 1, index));
	}

	/**
	 * Altura de linha BASE (antes de {@link #scaledPx}, que continua
	 * aplicando zoom/modo compacto por cima) usada por {@link ResultGrid}, a
	 * arvore de Objetos, a lista de Conexoes e a lista de abas de SQL
	 * ({@link #sqlEditorsList}) — trocar o indice reconstroi/reaplica nos 4
	 * (ver {@link #setRowSpacingIndex}/{@link #refreshDynamicSizing}) do mesmo
	 * jeito que mudar o zoom ja fazia.
	 */
	public int resultRowHeightBasePx() {
		return Density.row(ROW_SPACING_LEVELS[rowSpacingIndex]);
	}

	/** Define o espacamento de linha (0..ROW_SPACING_LEVELS.length-1) e reaplica em grade/arvore/conexoes. */
	private void setRowSpacingIndex(int index) {
		rowSpacingIndex = clampRowSpacingIndex(index);
		refreshDynamicSizing();
		saveUiState();
		if (statusBar != null) {
			statusBar.setText(" Espacamento de linhas: " + ROW_SPACING_LABELS[rowSpacingIndex] + ".");
		}
	}

	/**
	 * Aplica somente a fonte padrao (UIManager + FlatLaf.updateUI), sem reconstruir
	 * layout.
	 */
	private void applyZoomFont(int index) {
		zoomIndex = clampZoomIndex(index);
		captureBaseFont();
		float newSize = Math.round(baseDefaultFont.getSize2D() * (float) currentScale());
		UIManager.put("defaultFont", baseDefaultFont.deriveFont(newSize));
		FlatLaf.updateUI();
	}

	/**
	 * Define o nivel de zoom (0..ZOOM_LEVELS.length-1) e atualiza tudo que depende
	 * dele.
	 */
	private void setZoomIndex(int index) {
		applyZoomFont(index);
		refreshDynamicSizing();
		saveUiState();
		if (statusBar != null) {
			statusBar.setText(" Zoom da interface: " + Math.round(currentScale() * 100) + "%.");
		}
	}

	private void zoomIn() {
		setZoomIndex(zoomIndex + 1);
	}

	private void zoomOut() {
		setZoomIndex(zoomIndex - 1);
	}

	private void resetZoom() {
		setZoomIndex(UiPreferences.DEFAULT_ZOOM_INDEX);
	}

	// ---------- Modo compacto ----------

	private void toggleCompactMode() {
		compactMode = !compactMode;
		Density.setCompact(compactMode);
		applyTabDensityDefaults();
		FlatLaf.updateUI(); // abas (de conexao, script e resultado) pegam a altura nova
		for (SqlEditorPane sep : allOpenEditors()) {
			sep.applyDensity();
		}
		resultsController.applyDensity();
		if (iconRail != null) {
			iconRail.setCompact(compactMode);
		}
		applyDensityToPanels();
		refreshDynamicSizing();
		saveUiState();
		if (statusBar != null) {
			statusBar.setText(compactMode ? " Modo compacto ativado." : " Modo compacto desativado.");
		}
	}

	/**
	 * Altura das abas (conexao, script, resultado e as demais da janela) pela
	 * densidade: no modo compacto, 26 px e respiro lateral menor — as 3
	 * fileiras de abas empilhadas sao a maior perda de altura num notebook.
	 * {@code null} devolve o valor do tema (ver FlatLaf.properties). Vale a
	 * partir do proximo {@code FlatLaf.updateUI()}.
	 */
	private void applyTabDensityDefaults() {
		if (compactMode) {
			UIManager.put("TabbedPane.tabHeight", 26);
			UIManager.put("TabbedPane.tabInsets", new javax.swing.plaf.InsetsUIResource(2, 10, 2, 10));
		} else {
			UIManager.put("TabbedPane.tabHeight", null);
			UIManager.put("TabbedPane.tabInsets", null);
		}
	}

	/** Reaplica os paddings dos paineis principais conforme zoom/modo compacto. */
	private void applyDensityToPanels() {
		// Compacto: respiros minimos entre as areas — a separacao fica por
		// conta do contraste moldura x conteudo e das linhas finas, nao de
		// espaco vazio.
		int outer = compactMode ? 3 : 8;
		objectExplorer.applyDensityBorder(compactMode ? 4 : 8);
		if (editorAreaPanel != null) {
			editorAreaPanel.setBorder(BorderFactory.createEmptyBorder(0, outer, compactMode ? 1 : 4, outer));
		}
		if (resultsArea != null) {
			resultsArea.setBorder(BorderFactory.createEmptyBorder(compactMode ? 1 : 4, outer, outer, outer));
		}
		if (toolbarBar != null) {
			int v = compactMode ? 3 : 8;
			int h = compactMode ? 8 : 12;
			toolbarBar.setBorder(BorderFactory.createEmptyBorder(v, h, v, h));
		}
		revalidate();
		repaint();
	}

	/**
	 * Reaplica os tamanhos derivados do zoom/modo compacto a componentes ja
	 * construidos (linhas da arvore, cartoes de conexao, grade de resultados).
	 */
	private void refreshDynamicSizing() {
		objectExplorer.setRowHeight(scaledPx(resultRowHeightBasePx()));
		if (connectionsPanel != null) {
			connectionsPanel.setRowHeight(scaledPx(resultRowHeightBasePx()));
		}
		if (sqlEditorsList != null) {
			sqlEditorsList.setFixedCellHeight(scaledPx(resultRowHeightBasePx()));
		}
		for (Runnable sizer : toolbarSizers) {
			sizer.run();
		}
		if (toolbarBar != null) {
			toolbarBar.revalidate();
			toolbarBar.repaint();
		}
		// leftSide (rail de icones, ver #buildLeftSide) nao precisa mais de
		// minimumSize nenhum aqui: sua largura vem do proprio NIconRail
		// (fixa, ITEM_WIDTH) e o BorderLayout de #mainLayout ja respeita
		// isso sempre — nao ha mais divisoria de JSplitPane pra travar.
		// Reconstroi as abas de resultado (tabela, gutter e cabecalho usam
		// tamanhos fixos definidos na hora da criacao do JTable).
		resultsController.reshowIfVisible();
		if (mainLayout != null) {
			mainLayout.revalidate();
			mainLayout.repaint();
		}
	}

	private void saveUiState() {
		try {
			UiPreferences.State d = UiPreferences.State.defaults();
			uiPrefsStore.save(new UiPreferences.State(sidebarOnRight, resultsVertical, zoomIndex, compactMode,
					keepAliveEnabled, keepAliveIntervalMs / 1000, rowSpacingIndex,
					sidePanel != null ? sidePanel.mode().name() : d.sidePanelMode(),
					sidePanel != null ? sidePanel.current() : d.sidePanelSection(),
					sidePanel != null ? sidePanel.dockedOpen() : d.sidePanelOpen(),
					sidePanel != null ? sidePanel.dockWidth() : d.sidePanelWidth(),
					sidePanel != null ? sidePanel.windowBounds() : d.sidePanelWindowBounds(),
					navPopup.userResizedSize));
		} catch (Exception ex) {
			AppLogger.warning("Falha ao salvar preferências de UI", ex);
			if (statusBar != null) {
				statusBar.setText(" Aviso: não foi possível salvar as preferências de UI: " + ex.getMessage());
			}
		}
	}

	// ---------- Estado da conexao (ConnectionStatusCard fixo da sidebar, SPEC-0007) ----------

	private void setDisconnectedState() {
		connectionCard.showDisconnected();
		updateSchemaButton();
		connectingWorkspaceName = null;
		updateWorkspaceContextBar();
	}

	private void setConnectingState(String name, Environment environment) {
		connectionCard.showConnecting(name, environment);
		updateSchemaButton();
		connectingWorkspaceName = name;
		updateWorkspaceContextBar();
	}

	private void setConnectedState(String label) {
		ConnectionProfile p = (activeWorkspace != null) ? activeWorkspace.profile : null;
		connectionCard.showConnected(label, (p != null) ? describeUserAtHost(p) : null,
				(p != null) ? p.environment() : null,
				(activeWorkspace != null && p != null) ? colorForWorkspace(activeWorkspace.name()) : null);
		updateSchemaButton();
		connectingWorkspaceName = null;
		updateWorkspaceContextBar();
	}

	// ---------- Barra de contexto do workspace (conexao/banco/esquema ativos) ----------

	/**
	 * Delega para {@link ConnectionsPanel#colorForWorkspace} — a paleta e a
	 * logica de atribuicao de cor por conexao moraram para la porque so ali
	 * existe a ORDEM ESTAVEL de cadastro das conexoes, necessaria pra garantir
	 * uma cor DIFERENTE para cada conexao (indice na lista, nao mais hash do
	 * nome — hash podia repetir cor entre duas conexoes abertas ao mesmo
	 * tempo).
	 */
	private Color colorForWorkspace(String name) {
		return connectionsPanel.colorForWorkspace(name);
	}

	/**
	 * Atualiza o pequeno DOT colorido no icone de cada aba do editor (todas
	 * pertencem sempre ao mesmo workspace ATIVO — trocar de conexao
	 * reconstroi o conjunto inteiro de abas, ver {@code rebuildEditorTabs}) —
	 * chamado sempre que o estado de conexao muda (conectar, trocar de
	 * workspace, trocar de esquema, desconectar; ver {@code setConnectedState}/
	 * {@code setConnectingState}/{@code setDisconnectedState}) e tambem ao
	 * criar/restaurar abas (ver {@code addQueryTab}/{@code rebuildEditorTabs}).
	 * <p>
	 * Antes havia uma faixa de texto fixa acima das abas ("Executando em:
	 * conexao · schema: X · host:porta") — removida a pedido do usuario, por
	 * nao combinar com o resto da aplicacao. A mesma informacao continua
	 * disponivel (tooltip do dot/aba), so nao ocupa mais uma linha inteira
	 * permanentemente; a cor de identidade da conexao (ver
	 * {@link #colorForWorkspace}) fica so no dot, no mesmo lugar onde antes
	 * havia so um marcador neutro.
	 */
	public void updateWorkspaceContextBar() {
		if (editorTabs == null) {
			return; // ainda nao construida (chamada durante a montagem inicial)
		}
		String tooltip;
		// Numa conexao com varios esquemas, cada aba pode estar "ligada" a um
		// esquema diferente do que a conexao tem aberto agora (ver
		// SqlEditorPane#getSchema e onRun) — nesse caso o tooltip generico
		// abaixo (mesmo pra todas as abas) e substituido por um por-aba mais
		// abaixo, no loop.
		boolean perTabSchema = false;
		// Mesma regra da bolinha da aba de conexao (ver #refreshConnectionTabDots).
		Icon connectionDot;
		if (connectingWorkspaceName != null) {
			connectionDot = ConnectionsPanel.statusDot(GridTheme.HEADER_HIGHLIGHT_BORDER);
		} else if (activeWorkspace != null && activeWorkspace.profile() != null && activeWorkspace.mgr().isConnected()) {
			connectionDot = ConnectionsPanel.statusDot(colorForWorkspace(activeWorkspace.name()));
		} else {
			connectionDot = ConnectionsPanel.statusDot(new Color(0xC4C9D1));
		}
		if (connectingWorkspaceName != null) {
			tooltip = "Conectando a " + connectingWorkspaceName + "...";
		} else {
			Conexao w = activeWorkspace;
			if (w == null || w.profile() == null) {
				tooltip = "Rascunho — sem conexão (as instruções aqui não serão executadas em nenhum banco)";
			} else {
				boolean connected = w.mgr().isConnected();
				String schemaPart;
				if (currentSchema != null && connected) {
					schemaPart = currentSchema.name();
				} else if (w.schemaList() != null && connected) {
					schemaPart = "selecione um esquema";
				} else {
					schemaPart = "-";
				}
				if (connected) {
					tooltip = "Executando em: " + w.name() + "   ·   schema: " + schemaPart
							+ "   ·   " + w.profile().host() + ":" + w.profile().port();
					perTabSchema = w.schemaList() != null;
				} else {
					tooltip = "Desconectado: " + w.name() + "   ·   último schema: "
							+ (w.schema() != null ? w.schema().name() : "-");
				}
			}
		}
		for (int i = 0; i < editorTabs.getTabCount(); i++) {
			Component c = editorTabs.getComponentAt(i);
			if (c == plusTab) {
				continue;
			}
			String tabTooltip = tooltip;
			if (perTabSchema && c instanceof SqlEditorPane sep) {
				String tabSchema = (sep.getSchema() != null) ? sep.getSchema() : "selecione um esquema";
				tabTooltip = "Executando em: " + activeWorkspace.name() + "   ·   schema desta aba: " + tabSchema
						+ "   ·   " + activeWorkspace.profile().host() + ":" + activeWorkspace.profile().port();
			}
			// Bolinha = a CONEXAO (mesma cor na pilula, na aba de conexao e
			// aqui); o ESTADO do script e um icone no lugar dela — executando
			// (play ambar) ou ultima execucao com erro (alerta vermelho). Antes
			// a bolinha mudava de cor pelo estado e a mesma conexao aparecia
			// com bolinhas de cores diferentes.
			ScriptState state = (c instanceof SqlEditorPane sep) ? scriptState(sep) : ScriptState.IDLE;
			editorTabs.setIconAt(i, state == ScriptState.IDLE ? connectionDot : state.icon());
			editorTabs.setToolTipTextAt(i, state.label() == null ? tabTooltip : state.label() + "   ·   " + tabTooltip);
		}
		refreshSqlEditorsCount();
		refreshConnectionTabDots();
	}

	/** Estado de um script, mostrado na bolinha da aba dele — ver {@link #updateWorkspaceContextBar}. */
	private enum ScriptState {
		IDLE(null), RUNNING("Executando..."), FAILED("A última execução terminou com erro");

		private final String label;

		ScriptState(String label) {
			this.label = label;
		}

		String label() {
			return label;
		}

		/** Icone do estado (so RUNNING/FAILED; parado mostra a bolinha da conexao). */
		Icon icon() {
			return switch (this) {
			case RUNNING -> Icons.get(IconType.RUN, 11, GridTheme.HEADER_HIGHLIGHT_BORDER);
			case FAILED -> Icons.get(IconType.ERROR, 11, GridTheme.COLOR_LOGIC_FALSE);
			case IDLE -> null;
			};
		}
	}

	/**
	 * Scripts cuja ULTIMA execucao terminou com erro — chaves fracas: um
	 * script fechado sai daqui sozinho, sem precisar limpar em cada um dos
	 * caminhos de fechamento.
	 */
	private final Map<SqlEditorPane, Boolean> lastRunFailed = new java.util.WeakHashMap<>();

	private ScriptState scriptState(SqlEditorPane sep) {
		if (terminalExecutions.containsKey(sep)) {
			return ScriptState.RUNNING;
		}
		return Boolean.TRUE.equals(lastRunFailed.get(sep)) ? ScriptState.FAILED : ScriptState.IDLE;
	}

	/** Quantos scripts da conexao {@code w} estao executando agora (todas as abas dela, nao so a visivel). */
	private int runningCount(Conexao w) {
		if (w.ownEditorTabs == null) {
			return 0;
		}
		int n = 0;
		for (SqlEditorPane sep : terminalExecutions.keySet()) {
			if (w.ownEditorTabs.indexOfComponent(sep) >= 0) {
				n++;
			}
		}
		return n;
	}

	/**
	 * Mesma cor de identidade por conexao ({@link #colorForWorkspace}) que
	 * ja colore o dot de cada aba de SCRIPT (ver o loop logo acima) —
	 * pedido explicito do usuario: "as bolinhas das abas ficaram [coloridas
	 * pela identidade da conexao] mas a da conexao nao acompanhou". Ao
	 * contrario do loop de {@code editorTabs} (que so mostra o workspace
	 * ATIVO, um dot so repetido em todas as abas dele), aqui cada aba da
	 * tira de CONEXAO e um workspace DIFERENTE — o dot de cada uma reflete
	 * o proprio estado dela (conectando/conectada/desconectada), nao o do
	 * workspace ativo.
	 */
	/** Cor do ambiente (a mesma do selo, ja clareada no tema escuro — ver ConnectionStatusCard#badgeColor). */
	private static Color environmentColor(Environment env) {
		return ConnectionStatusCard.badgeColor(env);
	}

	/**
	 * Cor do ambiente SUAVIZADA: {@code strength} (0..1) da cor misturada com o
	 * fundo do tema — linhas finas que indicam o ambiente sem competir com o
	 * conteudo (pedido do usuario: moldura e sublinhados "mais suaves e mais
	 * finos"). O selo PROD/HML continua na cor cheia.
	 */
	private static Color softEnvironmentColor(Environment env, float strength) {
		Color c = environmentColor(env);
		Color bg = UIManager.getColor("Panel.background");
		if (bg == null) {
			return c;
		}
		return new Color(Math.round(bg.getRed() + (c.getRed() - bg.getRed()) * strength),
				Math.round(bg.getGreen() + (c.getGreen() - bg.getGreen()) * strength),
				Math.round(bg.getBlue() + (c.getBlue() - bg.getBlue()) * strength));
	}

	/** Moldura em volta da area da conexao: bem discreta. */
	private static final float FRAME_STRENGTH = 0.35f;
	/** Sublinhado da aba ativa (conexao e script): um pouco mais visivel que a moldura, para achar a aba. */
	private static final float UNDERLINE_STRENGTH = 0.7f;

	/** Estilo FlatLaf das fileiras de abas: sublinhado de 1 px na cor suave do ambiente. */
	private static String underlineStyle(Environment env) {
		return "underlineColor: " + hex(softEnvironmentColor(env, UNDERLINE_STRENGTH)) + "; tabSelectionHeight: 1";
	}

	private static String hex(Color c) {
		return String.format("#%06X", c.getRGB() & 0xFFFFFF);
	}

	/**
	 * A cor do ambiente "desce" da aba de conexao ate os scripts dela: moldura
	 * de 1 px em volta da area da conexao (abas de script + editor) e o
	 * sublinhado do script ativo na mesma cor — trabalhando em PROD, o editor
	 * inteiro fica contornado (em tom suave) de vermelho, nao so a aba la em
	 * cima. Sem borda no topo: ali a moldura encosta na fileira de abas de
	 * conexao. Editor e resultados continuam neutros.
	 */
	private void applyEnvironmentFrame(Conexao w, Environment env) {
		if (w.ownPanel != null) {
			w.ownPanel.setBorder(BorderFactory.createMatteBorder(0, 1, 1, 1, softEnvironmentColor(env, FRAME_STRENGTH)));
		}
		if (w.ownEditorTabs != null) {
			w.ownEditorTabs.putClientProperty("FlatLaf.style", underlineStyle(env));
		}
	}

	private void refreshConnectionTabDots() {
		if (activeWorkspace != null && activeWorkspace.profile() != null) {
			connectionTabs.putClientProperty("FlatLaf.style", underlineStyle(activeWorkspace.profile().environment()));
		} else {
			connectionTabs.putClientProperty("FlatLaf.style", null);
		}
		for (int i = 0; i < connectionTabs.getTabCount(); i++) {
			Component c = connectionTabs.getComponentAt(i);
			if (c == connectionPlusTab) {
				continue;
			}
			Conexao w = workspaceForPanel(c);
			if (w == null || w.profile() == null) {
				connectionTabs.setIconAt(i, ConnectionsPanel.statusDot(new Color(0xC4C9D1)));
				continue;
			}
			Environment env = w.profile().environment();
			// Titulo na cor normal do tema (pedido do usuario: texto colorido
			// ficava ruim); o ambiente aparece num selo ao lado da bolinha.
			connectionTabs.setForegroundAt(i, null);
			int running = runningCount(w);
			connectionTabs.setTitleAt(i, connectionTabLabel(w) + (running > 0 ? "  ·  " + running + " rodando" : ""));
			connectionTabs.setToolTipTextAt(i, w.name() + " \u2014 " + env.label()
					+ (running > 0 ? " \u2014 " + running + " script(s) executando" : ""));
			applyEnvironmentFrame(w, env);
			Icon dot;
			if (w.name().equals(connectingWorkspaceName)) {
				dot = ConnectionsPanel.statusDot(GridTheme.HEADER_HIGHLIGHT_BORDER);
			} else if (w.mgr().isConnected()) {
				dot = ConnectionsPanel.statusDot(colorForWorkspace(w.name()));
			} else {
				dot = ConnectionsPanel.statusDot(new Color(0xC4C9D1));
			}
			connectionTabs.setIconAt(i, env == Environment.DEVELOPMENT ? dot
					: new ChipIcon(dot, env.badge(), ConnectionStatusCard.badgeColor(env)));
		}
	}

	/**
	 * Indicador "Conexao Ativa" — ja foi uma barra inteira acima de Executar/
	 * Formatar/... (span da largura toda da janela), depois embutida DENTRO
	 * da barra de acoes ao lado do "Salvar", depois topo fixo da coluna da
	 * sidebar (acima de "Objetos", alinhada com "Executar" acima das abas
	 * do editor — "dois cabecalhos independentes") — e agora de volta pra
	 * DENTRO da barra de acoes, no CENTRO dela (pedido explicito do
	 * usuario: "conexoes precisa ir para o centro da toolbar"), e desde a
	 * revisao de layout com wireframe ("icones nas pontas, seletor largo no
	 * centro") a pilula EXPANDE pra ocupar todo o espaco sobrando entre os
	 * dois grupos de icones fixos — ver {@link #buildToolbar} pra como a
	 * coluna do meio recebe {@code weightx=1.0}/{@code fill=HORIZONTAL}.
	 * Chamada de dentro de {@link #buildToolbar()}, DEPOIS de
	 * {@link #buildLeftSide()} ja ter
	 * rodado (precisa de {@link #connectionsPanel} existente pro botao "+
	 * Nova conexao" e pra seta abrir "Conexoes salvas" — ver
	 * {@link #showConnectionsPopup}).
	 */
	private JComponent buildConnectionBar() {
		connectionCard = new ConnectionStatusCard();
		connectionCard.setOnSwitchRequested(name -> {
			Conexao w = workspaces.get(name);
			if (w != null) {
				activateWorkspace(w);
				statusBar.setText(" Workspace: " + name);
			}
		});
		connectionCard.setOnManageConnections(() -> showConnectionsPopup(connectionCard.popupAnchor()));
		// MESMA acao do botao "+" dentro do dropdown de conexoes
		// (ConnectionsPanel#createNewConnection ja e so um encaminhamento
		// pro onNew() de la, nenhuma logica duplicada aqui) — atalho pra
		// nao precisar abrir o dropdown primeiro so pra cadastrar uma
		// conexao nova. Editar idem (ConnectionsPanel#editConnection).
		connectionCard.setOnNewConnection(connectionsPanel::createNewConnection);
		connectionCard.setOnEditConnection(this::editConnectionByName);
		return connectionCard;
	}

	/**
	 * Botao de editar da pilula: a pilula mostra o ROTULO da conexao, entao
	 * o nome salvo vem do workspace ativo (o perfil dele), com o rotulo como
	 * reserva.
	 */
	private void editConnectionByName(String label) {
		// Conectando: a pilula ja mostra a conexao NOVA, mas o workspace ativo
		// ainda e o anterior — editar o ativo abriria a conexao errada.
		if (connectingWorkspaceName != null) {
			connectionsPanel.editConnection(connectingWorkspaceName);
			return;
		}
		ConnectionProfile p = (activeWorkspace != null) ? activeWorkspace.profile : null;
		connectionsPanel.editConnection(p != null ? p.name() : label);
	}

	/**
	 * "Alterar senha..." (menu da conexao ou paleta de comandos). Com a
	 * conexao aberta, usa a senha da sessao como "senha atual" e atualiza o
	 * pool para as proximas conexoes.
	 */
	private void changeConnectionPassword(ConnectionProfile saved) {
		if (saved == null) {
			return;
		}
		Conexao w = workspaces.get(saved.name());
		ConnectionProfile base = (w != null && w.profile != null) ? w.profile : saved;
		String fresh = askNewPassword(base, null);
		if (fresh == null) {
			return;
		}
		if (w != null && w.profile != null) {
			w.updateProfile(w.profile.withPassword(fresh));
			w.mgr.updatePassword(fresh);
		}
		statusBar.setText(" Senha de \"" + saved.name() + "\" alterada.");
	}

	/**
	 * Abre a troca de senha do proprio usuario (ver {@link ChangePasswordDialog}
	 * e {@link com.nureal.ide.dialeto.PasswordChangeCapability}). Depois de
	 * trocar, confere entrando com a senha nova e grava a senha nova na
	 * conexao salva (se ela guarda senha). Devolve a senha nova ou
	 * {@code null} se cancelado / nao suportado.
	 */
	private String askNewPassword(ConnectionProfile profile, String reason) {
		DatabaseDialect dialect = driverRegistry.driverFor(profile.provider());
		if (!dialect.supportsOwnPasswordChange()) {
			JOptionPane.showMessageDialog(this, "Este tipo de banco não tem senha de usuário para alterar.",
					"Alterar senha", JOptionPane.INFORMATION_MESSAGE);
			return null;
		}
		String[] verifyProblem = new String[1];
		String fresh = ChangePasswordDialog.show(this, profile, reason, (current, next) -> {
			dialect.changeOwnPassword(profile.withPassword(current), next);
			try {
				ConnectionManager.testConnection(dialect, profile.withPassword(next));
			} catch (SQLException verify) {
				verifyProblem[0] = verify.getMessage();
			}
		});
		if (fresh == null) {
			return null;
		}
		connectionsPanel.updateSavedPassword(profile.name(), fresh);
		if (verifyProblem[0] != null) {
			AppLogger.warning("Senha trocada, mas o teste de login com a nova senha falhou: " + verifyProblem[0], null);
			JOptionPane.showMessageDialog(this,
					"A senha foi alterada no servidor, mas o teste de login com a nova senha falhou:\n"
							+ verifyProblem[0] + "\n\nGuarde a nova senha; se o problema continuar, confira com o"
							+ " administrador do banco.",
					"Alterar senha", JOptionPane.WARNING_MESSAGE);
		}
		return fresh;
	}

	/**
	 * Conexao editada e gravada (ver {@link ConnectionsPanel#setOnProfileEdited}).
	 * Se ela estiver ABERTA, o workspace passa a usar o perfil novo na hora:
	 * ambiente (confirmacao de escrita em PROD, cor da aba, selo), nome (aba,
	 * pilula, sessao salva). Renomear tambem leva junto as consultas salvas e
	 * o historico. Endereco/usuario/senha valem na proxima conexao.
	 */
	private void onConnectionEdited(ConnectionProfile before, ConnectionProfile after) {
		if (before == null || after == null) {
			return;
		}
		String oldName = before.name();
		String newName = after.name();
		boolean renamed = !oldName.equals(newName);
		if (renamed) {
			SessionStore.Session saved = savedSessions.remove(oldName);
			if (saved != null) {
				savedSessions.put(newName, saved);
			}
			AppExecutors.QUERIES.execute(() -> {
				try {
					savedQueryStore.renameConnection(oldName, newName);
					historyStore.renameConnection(oldName, newName);
				} catch (java.io.IOException ex) {
					AppLogger.warning("Falha ao atualizar consultas/historico da conexão renomeada", ex);
				}
				SwingUtilities.invokeLater(() -> {
					savedQueriesPanel.reload();
					historyPanel.reload();
				});
			});
		}
		Conexao w = workspaces.get(oldName);
		if (w != null) {
			ConnectionProfile current = w.profile;
			// Senha digitada ao conectar (nao salva no perfil) continua valendo.
			ConnectionProfile applied = (!after.savePassword() && current != null && current.password() != null)
					? after.withPassword(current.password())
					: after;
			boolean addressChanged = current != null && w.mgr.isConnected()
					&& (!Objects.equals(current.host(), after.host()) || current.port() != after.port()
							|| !Objects.equals(current.user(), after.user()) || current.provider() != after.provider());
			if (renamed) {
				workspaces.remove(oldName);
				workspaces.put(newName, w);
			}
			w.updateProfile(applied);
			if (w.ownPanel != null) {
				int idx = connectionTabs.indexOfComponent(w.ownPanel);
				if (idx >= 0) {
					connectionTabs.setTitleAt(idx, connectionTabLabel(w));
				}
			}
			refreshConnectionIndicators();
			refreshConnectionTabDots();
			if (addressChanged) {
				statusBar.setText(" Endereco/usuario de \"" + newName
						+ "\" alterado: desconecte e conecte de novo para usar os dados novos.");
			} else {
				statusBar.setText(" Conexão \"" + newName + "\" atualizada.");
			}
		}
		scheduleSave();
	}

	// ---------- Lado esquerdo ----------

	/**
	 * Sidebar: hoje SO a arvore de Objetos (ver javadoc da classe/dos campos
	 * {@code AnchoredPopup} pro historico completo) — Conexoes/SQL/Salvas/
	 * Historico sairam daqui ao longo de varias revisoes de UX e viraram
	 * botao+popup na barra de acoes do editor (ver {@link #buildToolbar}),
	 * "Objetos" continua fixo de proposito (consulta CONSTANTE enquanto se
	 * escreve SQL, ao contrario dos outros, que sao navegacao ocasional).
	 * {@link ConnectionStatusCard} em particular passou por varias posicoes
	 * (barra inteira no topo da janela, embutida na barra de acoes, topo
	 * fixo desta coluna) antes de virar o CENTRO da barra de acoes (ver
	 * {@link #buildConnectionBar}), pedido explicito do usuario.
	 * <p>
	 * FERRAMENTAS (Backup/Usuarios/Monitor) continua um grupo fixo no
	 * rodape desta coluna — 3 linhas simples que delegam pros dialogos ja
	 * existentes (hoje so acessiveis pelo menu de contexto da raiz do
	 * esquema).
	 */
	private JComponent buildLeftSide() {
		// ConnectionsPanel PRIMEIRO (buildConnectionBar, chamada de dentro
		// de #buildToolbar, precisa dele ja existente pra achar seu dono de
		// dialogos, ver ConnectionsPanel#setOwnerWindow, e pro botao "+
		// Nova conexao").
		// Fecha o popup "Conexoes salvas" logo apos pedir a conexao (nao
		// espera terminar) — pedido explicito do usuario: duplo-clique numa
		// conexao deveria fechar a janela em seguida, em vez de ficar
		// aberta por cima enquanto conecta (o status da conexao ja aparece
		// em outro lugar — dot da conexao, toast — sem precisar do popup
		// continuar visivel). Se #connectTo precisar pedir senha antes
		// (dialogo modal sincrono), o popup so fecha DEPOIS desse dialogo
		// ser respondido, nunca antes.
		connectionsPanel = new ConnectionsPanel(connectionStore, driverRegistry, p -> {
			connectTo(p);
			connectionsPopup.close();
		}, this::disconnectFrom);
		connectionsPanel.setOwnerWindow(this);
		connectionsPanel.setOnProfileEdited(this::onConnectionEdited);
		connectionsPanel.setOnChangePassword(this::changeConnectionPassword);
		connectionsPanel.setRowHeight(scaledPx(resultRowHeightBasePx()));
		// Tamanho do popup recalculado a cada abertura (ver #showConnectionsPopup),
		// nao fixado aqui: precisa acompanhar zoom/modo compacto como o resto
		// da UI, e o zoom pode mudar entre uma abertura e outra.
		savedQueriesPanel = new SavedQueriesPanel(savedQueryStore, this::openSavedQuery);
		historyPanel = new HistoryPanel(historyStore, this::openHistoryEntry);

		// selfStyling: a sidebar so e construida uma vez (nunca reconstruida
		// no toggle de tema) — sem isto o rotulo ficava com a cor do tema
		// em que o app abriu gravada pra sempre.
		sqlEditorsCountLabel = Typography.selfStyling("SQL Editors", Typography::secondary);
		JComponent sqlEditorsRow = sidebarRow(IconType.EDIT, sqlEditorsCountLabel, true, null, () -> {
			if (!addQueryTab()) {
				selectLastRealTab();
			}
			// Fecha o popup "SQLs" (ver #showSqlEditorsPopup) — mesmo padrao
			// dos outros popups de navegacao: a acao ja foi feita.
			closeNavIfFloating();
		});
		// Lista de verdade das abas de SQL abertas, clicaveis pra navegar entre
		// elas — pedido explicito do usuario: a aba "SQL" so tinha o atalho
		// "SQL Editors (N)" pra ABRIR uma aba nova, sem nenhuma forma de ver
		// OU alternar entre as N abas ja abertas (parecia quebrada: um numero
		// que nao levava a lugar nenhum). Guardamos o COMPONENTE de cada aba
		// (nao o indice — indices deslocam ao fechar uma aba no meio; o
		// componente e estavel) e resolvemos titulo/dot ao vivo via
		// editorTabs.indexOfComponent/getTitleAt/getIconAt em vez de duplicar
		// esse estado aqui.
		sqlEditorsList = new JList<>(sqlEditorsListModel) {
			private static final long serialVersionUID = 1L;

			// Mesmo bug ja corrigido em ConnectionsPanel/HistoryPanel/
			// SavedQueriesPanel: setSelectionBackground/Foreground "queima" a
			// cor na hora da chamada — sem reaplicar aqui, a troca de tema
			// (FlatLaf.updateUI(), ver #toggleTheme) reseta pro cinza padrao
			// do L&F em vez de acompanhar GridTheme.
			@Override
			public void updateUI() {
				super.updateUI();
				setSelectionBackground(GridTheme.SELECTION_BACKGROUND);
				setSelectionForeground(GridTheme.SELECTION_FOREGROUND);
			}
		};
		sqlEditorsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		sqlEditorsList.setVisibleRowCount(6);
		sqlEditorsList.setFixedCellHeight(scaledPx(resultRowHeightBasePx()));
		sqlEditorsList.setSelectionBackground(GridTheme.SELECTION_BACKGROUND);
		sqlEditorsList.setSelectionForeground(GridTheme.SELECTION_FOREGROUND);
		sqlEditorsList.setCellRenderer(new SqlEditorsListRenderer());
		TreeHoverTracker.installOnList(sqlEditorsList);
		sqlEditorsList.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				int idx = sqlEditorsList.locationToIndex(e.getPoint());
				if (idx < 0) {
					return;
				}
				sqlEditorsList.setSelectedIndex(idx);
				Component tabComponent = sqlEditorsListModel.get(idx);
				editorTabs.setSelectedComponent(tabComponent);
				focusEditor();
				// Fecha o popup "SQLs" — mesma acao de #sqlEditorsRow acima.
				closeNavIfFloating();
			}
		});
		refreshSqlEditorsCount();
		JScrollPane sqlEditorsListScroll = new JScrollPane(sqlEditorsList);
		sqlEditorsListScroll.setBorder(BorderFactory.createEmptyBorder());
		sqlEditorsPanel = new JPanel(new BorderLayout(0, 4));
		sqlEditorsPanel.setOpaque(false);
		sqlEditorsPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		sqlEditorsPanel.add(sqlEditorsRow, BorderLayout.NORTH);
		sqlEditorsPanel.add(sqlEditorsListScroll, BorderLayout.CENTER);

		// "Objetos" guardado como CAMPO: e uma das secoes do painel lateral
		// (ver SidePanelHost), construida uma unica vez aqui.
		objectsBrowserPanel = objectExplorer.buildObjectBrowser();

		// Rail vertical de icones substitui a coluna inteira (arvore de
		// Objetos + rodape FERRAMENTAS) que ficava sempre visivel e larga —
		// pedido explicito do usuario: "quero que objetos, e os itens de
		// ferramentas virem icones de uma barra lateral, assim consigo
		// mesmo minimizando ter acesso facil pra abrir novamente". Cada
		// item abre seu painel como popup ancorado a DIREITA do proprio
		// icone (ver AnchoredPopup#toggle com Placement.RIGHT) em vez de
		// ocupar espaco fixo na tela — e como o rail em si NUNCA precisa
		// ser escondido (e so 64px, sempre visivel), o botao de
		// mostrar/ocultar painel lateral que ficava na barra de acoes
		// (topo direito) deixou de fazer sentido e foi removido (ver
		// #buildTrailingGroup) — isso elimina a necessidade de "abrir a
		// sidebar de novo" que existia antes.
		UiPreferences.State ui = (loadedUiState != null) ? loadedUiState : UiPreferences.State.defaults();
		uiSaveDebounce.setRepeats(false);
		navPopup.onClosed = this::onSidePanelStateChanged;
		// Tamanho do popup flutuante arrastado pelo usuario numa sessao anterior.
		navPopup.userResizedSize = ui.sidePanelFloatingSize();
		sidePanel = new SidePanelHost(this, SidePanelHost.Mode.parse(ui.sidePanelMode()), ui.sidePanelSection(),
				ui.sidePanelOpen(), ui.sidePanelWidth(), ui.sidePanelWindowBounds(), new SidePanelHost.FloatingPresenter() {
					@Override
					public void open(JComponent view, boolean force) {
						view.setPreferredSize(defaultNavPopupSize());
						view.setBorder(BorderFactory.createLineBorder(GridTheme.HEADER_BORDER, 1, true));
						navPopup.show(iconRail.anchorFor("objetos"), view, Placement.RIGHT, force);
					}

					@Override
					public void close() {
						navPopup.close();
					}

					@Override
					public boolean isOpen() {
						return navPopup.isOpen();
					}
				}, this::onSidePanelStateChanged);
		sidePanel.addSection("objetos", "Objetos", objectsBrowserPanel);
		sidePanel.addSection("sqls", "SQLs abertos", sqlEditorsPanel);
		sidePanel.addSection("favoritos", "Favoritos", savedQueriesPanel);
		sidePanel.addSection("historico", "Histórico", historyPanel);

		// Navegacao no topo (cada item abre sua secao no painel lateral);
		// ferramentas administrativas, de uso eventual, num unico item no
		// rodape — ver #showToolsMenu.
		iconRail = new NIconRail();
		iconRail.addItem("objetos", IconType.DATABASE, "Objetos")
				.addItem("sqls", IconType.EDIT, "SQLs")
				.addItem("favoritos", IconType.FAVORITE, "Favoritos")
				.addItem("historico", IconType.HISTORY, "Histórico")
				.addActionItem("ferramentas", IconType.TOOLS, "Ferramentas");
		iconRail.select(sidePanel.current());
		iconRail.setIndicatorOnRight(sidebarOnRight);
		iconRail.setPanelOpen(sidePanel.isOpen());
		iconRail.setCompact(compactMode);
		iconRail.onSelect(this::onRailItemSelected);
		iconRail.anchorFor("objetos").setToolTipText("Objetos (Ctrl+1)");
		iconRail.anchorFor("sqls").setToolTipText("SQLs abertos (Ctrl+2)");
		iconRail.anchorFor("favoritos").setToolTipText("Favoritos (Ctrl+3)");
		iconRail.anchorFor("historico").setToolTipText("Histórico (Ctrl+4)");
		iconRail.anchorFor("ferramentas").setToolTipText("Ferramentas administrativas do servidor");
		return iconRail;
	}

	/**
	 * Clique no {@link #iconRail}: as secoes de navegacao vao para o
	 * {@link #sidePanel} (o item ativo recolhe o painel, outro troca a
	 * secao); "Ferramentas" abre o menu de ferramentas administrativas.
	 */
	private void onRailItemSelected(String id) {
		switch (id) {
			case "objetos", "sqls", "favoritos", "historico" -> sidePanel.activate(id);
			case "ferramentas" -> showToolsMenu(iconRail.anchorFor(id));
			default -> { }
		}
	}

	/**
	 * Menu "Ferramentas" do rail. Cada item so fica habilitado se a conexao
	 * ativa suportar o recurso; desabilitado, a dica explica o motivo (antes
	 * o item aparecia normal e so avisava depois do clique).
	 */
	private void showToolsMenu(JComponent anchor) {
		boolean connected = activeDialect() != null;
		String offline = "Conecte-se a um servidor primeiro.";
		String unsupported = "Não disponível para este banco de dados.";
		JPopupMenu menu = new JPopupMenu();
		addToolItem(menu, "backup", IconType.BACKUP,
				connected ? "Disponível apenas para MySQL (usa mysqldump/mysql)." : offline);
		addToolItem(menu, "users", IconType.USERS, connected ? unsupported : offline);
		menu.addSeparator();
		addToolItem(menu, "monitor", IconType.CONNECTION, connected ? unsupported : offline);
		addToolItem(menu, "serverStatus", IconType.SETTINGS, connected ? unsupported : offline);
		boolean replication = connected && activeDialect().replication().isPresent();
		addToolItem(menu, "events", IconType.HISTORY,
				!connected ? offline : !replication ? unsupported : "Abra um esquema primeiro.");
		int x = sidebarOnRight ? -menu.getPreferredSize().width : anchor.getWidth();
		menu.show(anchor, x, anchor.getHeight() - menu.getPreferredSize().height);
	}

	/** Item do menu Ferramentas ligado a acao registrada; desabilitado, a dica explica o motivo. */
	private void addToolItem(JPopupMenu menu, String actionId, IconType icon, String disabledReason) {
		JMenuItem item = actions.menuItem(actionId);
		item.setIcon(Icons.get(icon, 16, GridTheme.MUTED_TEXT));
		if (!item.isEnabled()) {
			item.setToolTipText(disabledReason);
		}
		menu.add(item);
	}

	/** Estado do painel lateral mudou (secao, aberto/fechado, modo, largura): atualiza o rail e salva. */
	private void onSidePanelStateChanged() {
		if (iconRail != null && sidePanel != null) {
			iconRail.select(sidePanel.current());
			iconRail.setPanelOpen(sidePanel.isOpen());
		}
		uiSaveDebounce.restart();
	}

	/** Fecha o painel lateral so se ele estiver flutuante (acao ja feita) — acoplado ou em janela, ele fica. */
	private void closeNavIfFloating() {
		if (sidePanel != null && sidePanel.mode() == SidePanelHost.Mode.FLOATING) {
			sidePanel.hide();
		}
	}

	/**
	 * Painel flutuante ancorado logo abaixo de um botao (Conexoes/Historico/
	 * SQLs/Salvas — ver os 4 campos {@code AnchoredPopup} no topo da
	 * classe): {@link JDialog} sem borda (undecorated), NAO-MODAL, que se
	 * fecha sozinho ao perder foco — mesmo efeito visual de "dropdown
	 * acoplado ao botao", mas suportando dialogos/menus filhos de verdade
	 * (eles sao JANELAS PROPRIAS, donas=o popup, e {@link #isChildWindowShowing}
	 * impede o fechamento automatico enquanto uma delas estiver aberta).
	 * <p>
	 * Ponto UNICO pros 4 popups (antes cada um tinha sua PROPRIA copia de
	 * ~40 linhas quase identicas): originado do popup de Conexoes, que
	 * precisou virar JDialog (nao mais {@link JPopupMenu}, ate a v1.1.3)
	 * porque {@link ConnectionsPanel} abre os PROPRIOS dialogos
	 * ({@code JOptionPane} de Nova/Editar conexao) e o PROPRIO menu de
	 * contexto — um {@code JPopupMenu} do Swing nao foi feito pra hospedar
	 * outro popup/dialogo dentro dele (o {@code MenuSelectionManager} so
	 * acompanha UMA cadeia de popup ativa por vez, entao o popup externo se
	 * fechava sozinho assim que o dialogo interno tentava abrir). Bug
	 * relatado pelo usuario na epoca: "no momento nao consigo editar uma
	 * conexao e criar uma nova".
	 */
	/** Lado do {@code anchor} onde o {@link AnchoredPopup} abre — ver {@link AnchoredPopup#toggle(JComponent, JComponent, Placement)}. */
	private enum Placement {
		BELOW, RIGHT
	}

	private final class AnchoredPopup {
		private JDialog window;
		/** Chamado depois que o popup fecha (por qualquer motivo). */
		private Runnable onClosed = () -> { };
		private long closedAt;
		/**
		 * Ultimo tamanho que o USUARIO escolheu arrastando o grip (ver
		 * {@link #buildResizeGrip}). No popup do painel lateral
		 * ({@link #navPopup}) e gravado nas preferencias e restaurado na
		 * proxima sessao; nos demais, lembrado so na sessao —
		 * pedido explicito do usuario apos ver nomes de tabela truncados
		 * sem conseguir alargar o popup ("precisa melhorar a
		 * visualizacao, redimensionamento, responsividade"). {@code null}
		 * ate a primeira vez que o usuario arrasta o grip; ate la o popup
		 * usa so o {@code setPreferredSize} que o chamador ja aplicava
		 * (ver o {@code FloatingPresenter} do painel lateral em {@link #buildLeftSide}).
		 */
		private Dimension userResizedSize;

		boolean isOpen() {
			return window != null && window.isShowing();
		}

		/**
		 * Alterna: fecha se ja aberto (mesmo comportamento de "toggle" que
		 * um {@link JPopupMenu} ja dava de graca), senao mostra
		 * {@code content} ancorado logo ABAIXO de {@code anchor} — variante
		 * usada pelos botoes da barra de acoes (topo). {@code content} deve
		 * vir com {@code setPreferredSize}/{@code setBorder} JA aplicados
		 * pelo chamador (o tamanho e especifico de cada painel).
		 */
		void toggle(JComponent anchor, JComponent content) {
			toggle(anchor, content, Placement.BELOW);
		}

		/**
		 * Mesmo mecanismo, com o popup ancorado a DIREITA de {@code anchor}
		 * em vez de abaixo — usado pelo rail vertical de icones (ver
		 * {@link #buildLeftSide}), onde os itens ficam empilhados numa
		 * coluna estreita e o popup precisa abrir pro lado, nao por cima do
		 * proximo icone.
		 */
		void toggle(JComponent anchor, JComponent content, Placement placement) {
			if (isOpen()) {
				window.dispose();
				return;
			}
			show(anchor, content, placement, false);
		}

		/**
		 * Abre sem alternar. {@code force=true} ignora o cooldown abaixo
		 * (troca de secao do painel lateral, atalho de teclado) — so o
		 * clique que acabou de fechar o popup deve ser engolido.
		 */
		void show(JComponent anchor, JComponent content, Placement placement, boolean force) {
			if (isOpen()) {
				return;
			}
			// Race relatada pelo usuario ("clico de novo deveria fechar, mas
			// abre uma nova"): clicar no PROPRIO anchor pra fechar move o
			// foco da janela ANTES do clique ser entregue ao MouseListener
			// do anchor — o windowLostFocus abaixo ja dispensou o popup (e
			// ja zerou "window", ver windowClosed) quando #toggle e chamado
			// de novo pelo MESMO clique, entao o "if" acima nunca ve o
			// popup como aberto e abriria um novo por cima. Um cooldown bem
			// curto trata "acabou de fechar por perda de foco" como o MESMO
			// gesto de fechar, em vez de reabrir.
			if (!force && System.currentTimeMillis() - closedAt < 250) {
				return;
			}
			JDialog popup = new JDialog(MainWindow.this, false);
			popup.setUndecorated(true);
			// CRITICO: App#main chama JDialog.setDefaultLookAndFeelDecorated(true)
			// (pra janelas DE VERDADE ganharem a titlebar unificada do FlatLaf) —
			// isso faz TODO JDialog, ja na construcao, herdar um windowDecorationStyle
			// que pinta uma titlebar PROPRIA do FlatLaf (icone "N" + botao fechar
			// "X") dentro do rootPane, por CIMA do conteudo. setUndecorated(true)
			// so tira a moldura NATIVA do sistema operacional — nao desliga essa
			// titlebar pintada pelo Swing/FlatLaf, que continuava aparecendo
			// mesmo num popup "undecorated" (bug relatado pelo usuario: "essa
			// lista que abre nao precisa de logo nem dessa barra superior").
			// PLAIN_DIALOG some com ela, deixando so o conteudo de verdade —
			// like uma lista que expande, nao uma janela.
			popup.getRootPane().setWindowDecorationStyle(JRootPane.NONE);
			popup.setLayout(new BorderLayout());
			popup.add(content, BorderLayout.CENTER);
			popup.add(buildResizeGrip(popup), BorderLayout.SOUTH);
			popup.pack();
			// So aplica um tamanho diferente do empacotado (que reflete o
			// setPreferredSize de cada chamador) se o usuario ja tiver arrastado o grip antes
			// nesta sessao — a primeira abertura sempre usa o padrao de
			// cada painel.
			if (userResizedSize != null) {
				popup.setSize(userResizedSize);
			}

			Point anchorLoc = anchor.getLocationOnScreen();
			if (placement == Placement.RIGHT) {
				// "RIGHT" quer dizer "pro lado de FORA do rail", nao
				// literalmente direita — com o rail movido pra direita da
				// janela (ver #sidebarOnRight/#buildLeftSide), abrir pra
				// direita jogaria o popup pra FORA da tela (ou por cima de
				// outro monitor). Pedido explicito do usuario: "quando a
				// barra de navegacao estiver na direita, as janelas devem
				// abrir para esquerda" — mesmo principio de menu de
				// contexto que vira de lado perto da borda da tela, so que
				// decidido pela posicao do RAIL (fixa), nao calculado a
				// cada abertura.
				int x = sidebarOnRight ? (anchorLoc.x - popup.getWidth()) : (anchorLoc.x + anchor.getWidth());
				popup.setLocation(x, anchorLoc.y);
			} else {
				popup.setLocation(anchorLoc.x, anchorLoc.y + anchor.getHeight());
			}

			popup.getRootPane().registerKeyboardAction(e -> popup.dispose(),
					KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
			popup.addWindowFocusListener(new WindowAdapter() {
				@Override
				public void windowLostFocus(WindowEvent e) {
					// So fecha se NENHUMA janela filha (ex.: o dialogo de
					// Nova/Editar conexao, ou o menu de contexto quando
					// "pesado" o bastante pra virar janela propria) estiver
					// aberta — checar isso em vez de e.getOppositeWindow()
					// (que costuma vir null em varios ambientes/gerenciadores
					// de janela, fechando o popup na hora errada mesmo com um
					// dialogo filho ativo).
					if (!isChildWindowShowing(popup)) {
						closedAt = System.currentTimeMillis();
						popup.dispose();
					}
				}
			});
			popup.addWindowListener(new WindowAdapter() {
				@Override
				public void windowClosed(WindowEvent e) {
					if (window == popup) {
						window = null;
					}
					// Lembra o tamanho ATUAL (arrastado ou nao) pra proxima
					// abertura desta sessao — ver javadoc de userResizedSize.
					userResizedSize = popup.getSize();
					// O painel volta a nao ter pai nenhum ate a proxima
					// abertura — remove-lo explicitamente evita mante-lo
					// preso a uma janela ja descartada.
					popup.getContentPane().removeAll();
					onClosed.run();
				}
			});

			window = popup;
			popup.setVisible(true);
		}

		void close() {
			if (window != null) {
				window.dispose();
			}
		}

		/**
		 * Faixa fina no rodape do popup com um "grip" diagonal no canto
		 * inferior direito (cursor de redimensionar, arrastavel) — o
		 * {@code JDialog} e {@code setUndecorated(true)} (ver {@link #toggle}),
		 * entao nao tem nenhuma borda nativa pra o usuario arrastar; sem
		 * este grip o popup ficava PRESO no {@code setPreferredSize} que
		 * cada chamador aplicava, mesmo quando o conteudo (ex.: nome de
		 * tabela comprido na arvore de Objetos) precisava de mais espaco.
		 */
		private JComponent buildResizeGrip(JDialog popup) {
			JComponent grip = new JComponent() {
				private static final long serialVersionUID = 1L;

				@Override
				protected void paintComponent(Graphics g) {
					Graphics2D g2 = (Graphics2D) g.create();
					g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					g2.setColor(GridTheme.MUTED_TEXT);
					for (int i = 1; i <= 3; i++) {
						int off = i * 4;
						g2.drawLine(getWidth() - off, getHeight() - 2, getWidth() - 2, getHeight() - off);
					}
					g2.dispose();
				}
			};
			grip.setPreferredSize(new Dimension(scaledPx(16), scaledPx(16)));
			grip.setOpaque(false);
			grip.setCursor(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR));
			grip.setToolTipText("Arraste para redimensionar");

			Point[] pressAnchor = new Point[1];
			Dimension[] pressSize = new Dimension[1];
			MouseAdapter dragHandler = new MouseAdapter() {
				@Override
				public void mousePressed(MouseEvent e) {
					pressAnchor[0] = e.getLocationOnScreen();
					pressSize[0] = popup.getSize();
				}

				@Override
				public void mouseDragged(MouseEvent e) {
					Point now = e.getLocationOnScreen();
					int largura = Math.max(scaledPx(220), pressSize[0].width + (now.x - pressAnchor[0].x));
					int altura = Math.max(scaledPx(200), pressSize[0].height + (now.y - pressAnchor[0].y));
					popup.setSize(largura, altura);
				}
			};
			grip.addMouseListener(dragHandler);
			grip.addMouseMotionListener(dragHandler);

			JPanel stripe = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
			stripe.setOpaque(false);
			stripe.add(grip);
			return stripe;
		}
	}

	/** {@code true} se {@code window} tiver alguma janela PROPRIA (filha) atualmente visivel — ver {@link AnchoredPopup}. */
	private static boolean isChildWindowShowing(Window window) {
		for (Window owned : window.getOwnedWindows()) {
			if (owned.isShowing()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Janela flutuante com a lista completa de conexoes salvas
	 * ({@link #connectionsPanel}, conectar/desconectar/criar/editar) —
	 * aberta a partir da seta "Conexoes salvas" do {@link ConnectionStatusCard}
	 * (ver {@link #buildLeftSide}). Ver {@link AnchoredPopup} pro mecanismo
	 * (compartilhado com Historico/SQLs/Salvas).
	 */
	private void showConnectionsPopup(JComponent anchor) {
		// Mesma LARGURA do card de conexao (nao mais um valor fixo de
		// 300px): pedido explicito do usuario ("poderia ter um visual
		// melhor... acoplado") — com a mesma largura do card logo acima e
		// zero espaco entre os dois, o popup le como uma EXTENSAO do card
		// (um dropdown), nao como uma janela generica solta na tela.
		// Altura um pouco maior que antes (360->420): a lista de conexoes
		// agora usa cartoes de 2 linhas (ver ConnectionRenderer), mais altos
		// que a linha unica de antes — sem isto, menos linhas cabiam visiveis
		// de cara na mesma altura.
		connectionsPanel.setPreferredSize(new Dimension(Math.max(anchor.getWidth(), scaledPx(260)), scaledPx(420)));
		connectionsPanel.setBorder(BorderFactory.createLineBorder(GridTheme.HEADER_BORDER, 1, true));
		connectionsPopup.toggle(anchor, connectionsPanel);
	}

	/**
	 * Igual a {@link #sidebarRow(IconType, String, boolean, String, Runnable)},
	 * mas recebendo o {@link JLabel} pronto — usado pela linha "SQL Editors"
	 * (ver {@link #buildLeftSide}), cujo texto precisa ser atualizado depois
	 * (contador de abas, ver {@link #refreshSqlEditorsCount}).
	 */
	private JComponent sidebarRow(IconType icon, JLabel textLabel, boolean enabled, String tooltip, Runnable onClick) {
		JLabel iconLabel = new JLabel();
		Buttons.bindThemedIcon(iconLabel, icon, 15, () -> enabled ? GridTheme.HEADER_FOREGROUND : GridTheme.MUTED_TEXT);
		JPanel row = new JPanel(new BorderLayout(Spacing.SM, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(6, Spacing.SM, 6, Spacing.SM));
		row.setAlignmentX(Component.LEFT_ALIGNMENT);
		row.add(iconLabel, BorderLayout.WEST);
		row.add(textLabel, BorderLayout.CENTER);
		row.setCursor(Cursor.getPredefinedCursor(enabled ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
		if (tooltip != null) {
			row.setToolTipText(tooltip);
		}
		if (enabled && onClick != null) {
			row.addMouseListener(new MouseAdapter() {
				@Override
				public void mouseClicked(MouseEvent e) {
					onClick.run();
				}
			});
		}
		return row;
	}

	/**
	 * Reflete {@link #realTabCount()} no rotulo "SQL Editors (N)" — chamado
	 * por {@link #updateWorkspaceContextBar} (mesmo hook de toda troca de
	 * aba) e uma vez direto em {@link #buildLeftSide}, ANTES de
	 * {@link #editorTabs} existir (a lateral e montada antes da area de
	 * abas) — guard contra {@code null} cobre esse caso; o rotulo comeca com
	 * "0" ate a primeira {@link #updateWorkspaceContextBar} de verdade.
	 */
	private void refreshSqlEditorsCount() {
		if (sqlEditorsCountLabel != null && editorTabs != null) {
			sqlEditorsCountLabel.setText("SQL Editors (" + realTabCount() + ")");
		}
		refreshSqlEditorsList();
	}

	/** Repopula {@link #sqlEditorsListModel} a partir de {@link #editorTabs} (exclui a aba "+") e preserva a selecao da aba ativa. */
	private void refreshSqlEditorsList() {
		if (sqlEditorsList == null || editorTabs == null) {
			return;
		}
		Component selected = editorTabs.getSelectedComponent();
		sqlEditorsListModel.clear();
		for (int i = 0; i < editorTabs.getTabCount(); i++) {
			Component c = editorTabs.getComponentAt(i);
			if (c != plusTab) {
				sqlEditorsListModel.addElement(c);
			}
		}
		if (selected != null && selected != plusTab) {
			sqlEditorsList.setSelectedValue(selected, false);
		}
	}

	/**
	 * Renderiza cada linha da lista de abas de SQL: titulo + dot de status
	 * (mesmo icone ja calculado por {@link #editorTabs}.setIconAt em
	 * {@link #updateWorkspaceContextBar}, reaproveitado em vez de recalculado)
	 * — negrito na aba ATUALMENTE selecionada no editor, pro usuario saber
	 * qual delas esta na tela sem precisar clicar em cada uma.
	 */
	private final class SqlEditorsListRenderer extends DefaultListCellRenderer {
		private static final long serialVersionUID = 1L;

		@Override
		public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
				boolean cellHasFocus) {
			super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
			setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
			setIconTextGap(10);
			boolean hovered = !isSelected && index == TreeHoverTracker.hoverRow(list);
			if (hovered) {
				setOpaque(true);
				setBackground(GridTheme.HOVER_BACKGROUND);
			}
			if (value instanceof Component tabComponent) {
				int idx = editorTabs.indexOfComponent(tabComponent);
				if (idx >= 0) {
					setText(editorTabs.getTitleAt(idx));
					setIcon(editorTabs.getIconAt(idx));
				}
				boolean active = tabComponent == editorTabs.getSelectedComponent();
				setFont(getFont().deriveFont(active ? Font.BOLD : Font.PLAIN));
			}
			return this;
		}
	}

	/**
	 * Foca a busca "Buscar objeto..." da arvore de Objetos (Ctrl+K) —
	 * reabre o rail primeiro se estiver escondido (Ctrl+Shift+B). Ctrl+K
	 * apontava pra uma busca UNIFICADA propria da sidebar antes (encaminhava
	 * o texto pro campo de busca de cada painel embutido) — removida
	 * (pedido explicito do usuario: "esse pode remover"), era pura
	 * duplicacao ja que Objetos/Conexoes/Salvas/Historico sempre tiveram
	 * cada um o SEU PROPRIO campo de busca, sempre visivel assim que o
	 * painel/popup em questao abre. Ctrl+K agora vai direto pro campo que
	 * sobrou fixo na tela (Objetos); os outros 3 tem busca visivel assim
	 * que abertos, sem precisar de atalho.
	 */
	private void focusObjectSearch() {
		if (leftSide != null && !leftSide.isVisible()) {
			toggleSidebar();
		}
		// Abre a secao Objetos (sem alternar: se ja estiver aberta, fica) e
		// so depois foca a busca.
		sidePanel.show("objetos");
		SwingUtilities.invokeLater(objectExplorer::focusSearch);
	}

	// ---------- Editor (abas) ----------

	/**
	 * Cria um {@link JTabbedPane} de terminais SQL NOVO, com os mesmos
	 * listeners/estilo de sempre — usado uma vez por CONEXAO (ver
	 * {@code Conexao#ownEditorTabs}), nao mais uma unica vez pra IDE
	 * inteira: cada conexao ganha o seu proprio, construido na primeira
	 * ativacao (ver {@link #activateWorkspace}) e nunca destruido depois,
	 * pra trocar de aba de conexao nao perder o estado dos terminais.
	 */
	private JTabbedPane newTerminalTabsPane() {
		JTabbedPane pane = new JTabbedPane();
		// O JTabbedPane ja troca de aba com Ctrl+PgUp/PgDn, mas passaria pela
		// aba "+" (que abre uma query nova sozinha): estas versoes pulam ela.
		for (String[] binding : new String[][] { { "control PAGE_DOWN", "1" }, { "control PAGE_UP", "-1" } }) {
			int delta = Integer.parseInt(binding[1]);
			String key = "nureal:script" + binding[1];
			pane.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(binding[0]), key);
			pane.getActionMap().put(key, new AbstractAction() {
				private static final long serialVersionUID = 1L;

				@Override
				public void actionPerformed(ActionEvent e) {
					selectScript(delta);
				}
			});
		}
		// Padrao do Swing (WRAP_TAB_LAYOUT) empilha as abas em VARIAS linhas
		// quando nao cabem mais numa so — pedido explicito do usuario para
		// manter SEMPRE uma unica linha, com setinhas de rolagem (estilo
		// navegador/VS Code) quando ha abas demais para caber.
		pane.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
		// Sem isto, o FlatLaf reserva um respiro antes da primeira aba (a area
		// de abas tem um inset esquerdo proprio, independente do painel que a
		// contem) — a primeira aba ficava alguns pixels mais a direita que o
		// botao "Executar" da barra logo acima, mesmo os dois partindo de
		// x=0 no layout. Zerar o inset alinha a aba com a barra de ferramentas.
		pane.putClientProperty("JTabbedPane.tabAreaInsets", new Insets(0, 0, 0, 0));
		// Mesma largura minima das abas de Resultados (ver resultTabs abaixo)
		// — sem isto, abrir varias queries deixava as abas do editor
		// afinarem muito mais que as de Resultados, uma inconsistencia de
		// tamanho entre as duas areas de abas mais usadas do app.
		pane.putClientProperty("JTabbedPane.minimumTabWidth", 96);
		pane.putClientProperty("JTabbedPane.tabClosable", true);
		pane.putClientProperty("JTabbedPane.tabCloseCallback",
				(BiConsumer<JTabbedPane, Integer>) (k, index) -> closeQueryTab(index));
		// Selecionar a aba "+" abre uma nova query; qualquer outra troca salva a
		// sessao E redesenha RESULTADOS com o que essa aba tinha da ultima
		// vez (cada aba de SQL tem seus proprios resultados — ver
		// resultsByTab/showResultsForActiveEditor). Le sempre os CAMPOS
		// editorTabs/plusTab (nao esta variavel local "pane") de proposito:
		// so dispara de verdade quando este pane e o ATIVO no momento (ver
		// invariante em #activateWorkspace — os campos so apontam pra um
		// pane que acabou de ser mutado/selecionado), entao os dois sempre
		// concordam quando isto roda.
		pane.addChangeListener(e -> {
			if (addingTab) {
				return; // evita reentrancia: insertTab desloca a selecao da aba "+"
			}
			if (plusTab != null && editorTabs.getSelectedComponent() == plusTab) {
				if (!addQueryTab()) {
					selectLastRealTab();
				}
			} else {
				scheduleSave();
				resultsController.showResultsForActiveEditor();
				updateSaveButtonState();
				refreshRunButtonState();
				refreshExecutingOverlay();
			}
		});
		// Botao direito no titulo da aba: fechar / fechar as outras.
		pane.addMouseListener(new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				maybeTabMenu(e);
			}

			@Override
			public void mouseReleased(MouseEvent e) {
				maybeTabMenu(e);
			}
		});
		return pane;
	}

	private JComponent buildEditorArea() {
		connectionTabs = new JTabbedPane();
		// Fundo levemente distinto (mesmo tom de "chrome" ja usado em barras
		// estruturais do app, ver SqlEditorPane#buildBreadcrumbBar) — pedido
		// explicito do usuario: as abas de SCRIPT (editorTabs, dentro de
		// cada Conexao#ownPanel) ficavam com o MESMO peso visual da tira de
		// CONEXAO logo acima, parecendo duas tiras de abas irmas/soltas em
		// vez de "script fica dentro/abaixo da conexao". Reaplicado em
		// #toggleTheme (setBackground explicito nao e UIResource, entao
		// FlatLaf.updateUI() nao o atualiza sozinho ao trocar de tema —
		// mesma familia de cuidado ja documentada em ConnectionStatusCard/
		// ObjectTreeCellRenderer).
		refreshConnectionTabsChrome();
		// Mesmo motivo do editorTabs (ver #newTerminalTabsPane): uma unica
		// linha de abas, com rolagem, nunca empilhada em varias linhas.
		connectionTabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
		connectionTabs.putClientProperty("JTabbedPane.tabAreaInsets", new Insets(0, 0, 0, 0));
		// Sublinhado (nao "cartao"): o estilo cartao desenhava um contorno
		// proprio em volta da area, que somado a moldura do ambiente (ver
		// #applyEnvironmentFrame) virava linha dupla e pesada.
		// Nomes de conexao longos nao empurram as outras abas para fora: o
		// nome completo fica na dica.
		connectionTabs.putClientProperty("JTabbedPane.maximumTabWidth", 320);
		// Sem override de tabType aqui: herda "underlined" do FlatLaf.properties
		// (redesenho "novo e leve", Fase 6) — mesma linguagem visual do
		// restante das abas do app.
		// Fechavel (pedido explicito do usuario) — exceto a aba "Sem conexao"
		// em si, que nunca fecha (ver #ensureConnectionTab, que marca o painel
		// dela com tabClosable=false individualmente, mesmo truque ja usado
		// pela aba "+" do editor).
		connectionTabs.putClientProperty("JTabbedPane.tabClosable", true);
		connectionTabs.putClientProperty("JTabbedPane.tabCloseCallback",
				(BiConsumer<JTabbedPane, Integer>) (k, index) -> closeConnectionTab(index));
		// Trocar de aba de CONEXAO reativa o workspace correspondente (mesmo
		// caminho de ativacao usado pela lista lateral de conexoes, ver
		// #activateWorkspace) — reentrancia evitada por switchingConnectionTab,
		// ja que #activateWorkspace TAMBEM seleciona a aba de conexao certa
		// (ver #ensureConnectionTab), o que disparia este mesmo listener de
		// volta sem o guard.
		connectionTabs.addChangeListener(e -> {
			if (switchingConnectionTab) {
				return;
			}
			if (connectionTabs.getSelectedComponent() == connectionPlusTab) {
				// Aba "+": nao e um workspace de verdade — abre o seletor de
				// conexoes (pedido explicito do usuario, mesmo botao "+" que
				// ja existe nas abas de terminal) e devolve a selecao pra aba
				// que estava ativa antes, caso o usuario cancele sem conectar
				// nem criar nada (senao a propria aba "+" ficaria "selecionada"
				// sozinha, sem nenhum workspace de verdade por tras dela).
				Conexao previousActive = activeWorkspace;
				promptConnectionSelection();
				if (connectionTabs.getSelectedComponent() == connectionPlusTab) {
					reselectConnectionTab(previousActive);
				}
				return;
			}
			Conexao w = workspaceForPanel(connectionTabs.getSelectedComponent());
			if (w != null && w != activeWorkspace) {
				activateWorkspace(w);
			}
		});
		// Aba "+" (nao fechavel, sempre por ultimo) — abre o seletor de
		// conexoes salvas, mesmo padrao ja usado pela aba "+" do editor (ver
		// #addPlusTab). Precisa existir ANTES de #initWorkspaces/qualquer
		// #ensureConnectionTab, que passam a inserir as abas de conexao de
		// verdade sempre ANTES dela (ver #ensureConnectionTab).
		JPanel plusDummy = new JPanel();
		plusDummy.putClientProperty("JTabbedPane.tabClosable", false);
		connectionPlusTab = plusDummy;
		// Guardado com switchingConnectionTab: esta e a PRIMEIRA aba (0->1),
		// e o JTabbedPane seleciona (e dispara ChangeEvent) automaticamente
		// ao adicionar a primeira aba — sem o guard, o ChangeListener via
		// "aba + selecionada" e chamava promptConnectionSelection() no MEIO
		// da construcao da janela, bem antes de buildToolbar() existir
		// (connectionCard ainda null) — NullPointerException relatada pelo
		// usuario logo no arranque.
		switchingConnectionTab = true;
		try {
			// Tomada (nao "+"): o "+" verde da pilula ja e "Nova conexao" —
			// aqui e "Conectar" (escolher uma conexao salva).
			connectionTabs.addTab("", Icons.get(IconType.CONNECTION, 14, GridTheme.MUTED_TEXT), plusDummy);
		} finally {
			switchingConnectionTab = false;
		}
		connectionTabs.setToolTipTextAt(connectionTabs.indexOfComponent(plusDummy), "Conectar...");

		// Inicializa o workspace "sem conexao" com as abas salvas (+ aba "+"),
		// como a primeira aba de conexao.
		initWorkspaces();
		// Dot inicial nas abas ja criadas por initWorkspaces() acima — ver
		// updateWorkspaceContextBar() (chamada de novo a cada troca de estado
		// de conexao, alem de ao criar/restaurar abas).
		updateWorkspaceContextBar();

		// A barra de acoes (Executar/Formatar/.../conexao/SQL/icones) deixou
		// de ficar aqui (NORTH deste painel, so acima da area do EDITOR) —
		// pedido explicito do usuario: em janelas estreitas, varios
		// componentes dela sumiam (GridBagLayout ficando sem espaco pra
		// tantos itens espremidos so na largura da coluna do editor,
		// sidebar de fora). Virou o NORTH da JANELA INTEIRA (ver
		// #buildUi), ganhando a largura da sidebar tambem — ver
		// #buildToolbar.
		JPanel panel = new JPanel(new BorderLayout());
		panel.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		panel.add(connectionTabs, BorderLayout.CENTER);
		return panel;
	}

	/** Reaplica o fundo "chrome" da tira de abas de conexao — ver comentario em {@link #buildEditorArea} e chamador em {@link #toggleTheme}. */
	private void refreshConnectionTabsChrome() {
		if (connectionTabs != null) {
			connectionTabs.setBackground(GridTheme.HEADER_BACKGROUND);
			if (connectionPlusTab != null) {
				int idx = connectionTabs.indexOfComponent(connectionPlusTab);
				if (idx >= 0) {
					connectionTabs.setIconAt(idx, Icons.get(IconType.CONNECTION, 14, GridTheme.MUTED_TEXT));
				}
			}
			if (connectionsPanel != null) {
				refreshConnectionTabDots(); // cor do ambiente muda com o tema (clareada no escuro)
			}
		}
	}

	/** A {@link Conexao} dona do painel de nivel superior informado (ver {@code Conexao#ownPanel}), ou {@code null}. */
	private Conexao workspaceForPanel(Component panel) {
		for (Conexao w : workspaces.values()) {
			if (w.ownPanel == panel) {
				return w;
			}
		}
		return null;
	}

	/**
	 * Garante que {@code w} tem uma aba na tira de conexoes (cria na
	 * primeira vez, ver {@code Conexao#ownPanel}) e a deixa selecionada —
	 * chamado sempre no final de {@link #activateWorkspace}, entao a UI de
	 * abas de conexao sempre reflete o workspace ativo, tanto quando o
	 * usuario clica numa aba de conexao diretamente quanto quando a troca
	 * vem de outro lugar (lista lateral, conectar, desconectar).
	 */
	private void ensureConnectionTab(Conexao w) {
		if (w.ownPanel == null) {
			JPanel p = new JPanel(new BorderLayout());
			p.add(w.ownEditorTabs, BorderLayout.CENTER);
			if (SCRATCH.equals(w.name())) {
				// Mesmo truque da aba "+" do editor (ver #addPlusTab): marca o
				// PAINEL desta aba especifica como nao-fechavel, mesmo com
				// "JTabbedPane.tabClosable"=true no nivel da tira inteira.
				p.putClientProperty("JTabbedPane.tabClosable", false);
			}
			w.ownPanel = p;
			// insere ANTES da aba "+" (mesma regra de #addQueryTab pra
			// editorTabs): ela precisa continuar sendo sempre a ULTIMA.
			int at = (connectionPlusTab != null) ? connectionTabs.indexOfComponent(connectionPlusTab)
					: connectionTabs.getTabCount();
			// Guardado com switchingConnectionTab: inserir ANTES da aba "+"
			// (que estava selecionada, ver acima) faz o proprio JTabbedPane
			// reajustar o INDICE selecionado internamente pra continuar
			// apontando pra ela (0 -> 1, por exemplo) — isso dispara um
			// ChangeEvent SINCRONO aqui dentro do insertTab, antes do
			// #ensureConnectionTab reselecionar a aba certa mais abaixo. Sem
			// o guard, o ChangeListener via "+" ainda selecionada e reabria
			// o seletor de conexao LOGO APOS a primeira conexao bem-sucedida
			// (bug relatado pelo usuario).
			switchingConnectionTab = true;
			try {
				connectionTabs.insertTab(connectionTabLabel(w), null, p, null, at);
			} finally {
				switchingConnectionTab = false;
			}
		} else {
			int idx = connectionTabs.indexOfComponent(w.ownPanel);
			if (idx >= 0) {
				connectionTabs.setTitleAt(idx, connectionTabLabel(w));
			}
		}
		int idx = connectionTabs.indexOfComponent(w.ownPanel);
		if (idx >= 0 && connectionTabs.getSelectedIndex() != idx) {
			switchingConnectionTab = true;
			try {
				connectionTabs.setSelectedIndex(idx);
			} finally {
				switchingConnectionTab = false;
			}
		}
	}

	private static String connectionTabLabel(Conexao w) {
		return SCRATCH.equals(w.name()) ? "Sem conexão" : w.name();
	}

	/** Reseleciona a aba de {@code w} (se ainda tiver uma) — ver uso na aba "+" de {@link #buildEditorArea}. */
	private void reselectConnectionTab(Conexao w) {
		if (w == null || w.ownPanel == null) {
			return;
		}
		int idx = connectionTabs.indexOfComponent(w.ownPanel);
		if (idx >= 0) {
			switchingConnectionTab = true;
			try {
				connectionTabs.setSelectedIndex(idx);
			} finally {
				switchingConnectionTab = false;
			}
		}
	}

	/**
	 * Fecha uma aba de CONEXAO (botao "x" na tira de abas, pedido explicito
	 * do usuario) — desconecta (se conectada), fecha a conexao JDBC dedicada
	 * de cada terminal dela, remove o workspace da lista viva e a propria
	 * aba. O SQL de cada terminal continua salvo em disco (ver
	 * {@code SessionStore}) e volta a aparecer se o usuario conectar de novo
	 * a esta mesma conexao — "fechar a aba" nao apaga nada, so tira da tela.
	 * A aba "Sem conexao" nunca chega aqui (ver {@link #ensureConnectionTab},
	 * que a marca como nao-fechavel).
	 */
	private void closeConnectionTab(int index) {
		Component target = connectionTabs.getComponentAt(index);
		Conexao w = workspaceForPanel(target);
		if (w == null || SCRATCH.equals(w.name())) {
			return;
		}
		int ok = JOptionPane.showConfirmDialog(this,
				"Fechar a conexão \"" + w.name() + "\"?\n\nOs terminais desta conexão serão fechados — o SQL de cada "
						+ "aba continua salvo e volta a aparecer da próxima vez que você conectar.",
				"Fechar conexão", JOptionPane.YES_NO_OPTION);
		if (ok != JOptionPane.YES_OPTION) {
			return;
		}
		if (w.ownEditorTabs != null) {
			for (int i = 0; i < w.ownEditorTabs.getTabCount(); i++) {
				if (w.ownEditorTabs.getComponentAt(i) instanceof SqlEditorPane sep) {
					closeTerminalConnection(sep);
					cancelExecution(sep); // aba morrendo: nao deixa a execucao dela rodando sem dono
					resultsController.forgetTab(sep);
				}
			}
		}
		// Guarda as abas desta conexao ANTES de tira-la da lista viva (a
		// confirmacao acima promete que elas voltam ao reconectar).
		if (activeWorkspace == w) {
			saveActiveTabs();
		}
		savedSessions.put(w.name, new SessionStore.Session(new ArrayList<>(w.tabs), w.selectedTab));
		scheduleSave();
		w.mgr.close();
		workspaces.remove(w.name);
		connectionTabs.remove(target);
		if (activeWorkspace == w) {
			activateWorkspace(workspaces.get(SCRATCH));
		}
		refreshConnectionIndicators();
		statusBar.setText(" Conexão \"" + w.name() + "\" fechada.");
		// Fechou a ULTIMA conexao aberta (so sobrou a aba "+"): mesma regra
		// do arranque — pedido explicito do usuario ("nao existe essa aba
		// sem conexao, quando nao houver nenhuma conexao aberta abra uma
		// caixa de selecao").
		if (connectionTabs.getTabCount() <= 1) {
			promptConnectionSelection();
		}
	}

	private boolean addQueryTab() {
		return addQueryTab(nextQueryTitle(), "");
	}

	/**
	 * Menor "SQL Query N" ainda nao usado pelas abas abertas (reaproveita gaps).
	 */
	private String nextQueryTitle() {
		int n = 1;
		while (titleExists("SQL Query " + n)) {
			n++;
		}
		return "SQL Query " + n;
	}

	public boolean titleExists(String title) {
		for (int i = 0; i < editorTabs.getTabCount(); i++) {
			if (editorTabs.getComponentAt(i) != plusTab && title.equals(editorTabs.getTitleAt(i))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Abre uma aba NOVA (id gerado agora) — usado por "+", "abrir query salva"
	 * etc. Herda o esquema ABERTO NO MOMENTO na conexao ativa (se houver),
	 * para que uma aba criada com um esquema ja selecionado "lembre" dele
	 * desde o inicio (ver {@link #onRun}).
	 */
	public boolean addQueryTab(String title, String sql) {
		return addQueryTab(title, sql, UUID.randomUUID().toString(), currentActiveSchemaName());
	}

	/**
	 * Nome do esquema aberto no momento na conexao ativa, ou {@code null} se
	 * nao houver conexao ativa ou nenhum esquema selecionado ainda. Usado
	 * para que abas NOVAS ja nascam "ligadas" ao esquema atual (ver
	 * {@code addQueryTab}).
	 */
	private String currentActiveSchemaName() {
		return (activeWorkspace != null && activeWorkspace.schema() != null) ? activeWorkspace.schema().name() : null;
	}

	/**
	 * Igual a {@link #addQueryTab(String, String, String)}, mas com o
	 * ESQUEMA explicito da aba — usado ao restaurar uma sessao salva (o
	 * esquema vem do que foi persistido para aquela aba especifica, ver
	 * {@code SessionStore.Tab#schema}), em vez de herdar o esquema atual.
	 */
	private boolean addQueryTab(String title, String sql, String tabId, String schema) {
		if (realTabCount() >= MAX_TABS) {
			if (statusBar != null) {
				statusBar.setText(" Limite de " + MAX_TABS + " abas atingido.");
			}
			return false;
		}
		// Referencia circular inevitavel: o callback "Mais opcoes" precisa
		// saber QUAL SqlEditorPane o chamou (pra abrir o menu de contexto da
		// aba certa), mas so existe DEPOIS que o construtor terminar. Um
		// array de 1 posicao guarda a instancia assim que ela fica pronta —
		// o lambda so LE holder[0] quando o usuario de fato clicar no botao
		// (bem depois), nunca durante a propria construcao.
		final SqlEditorPane[] holder = new SqlEditorPane[1];
		SqlEditorPane pane = new SqlEditorPane(tabId, completionProvider, this::onRun, this::currentSqlFormatter,
				formatState.editorFontFamily(), () -> currentSchema, objectExplorer::openEditorObject, objectExplorer::navigateBack,
				this::toggleEditorFocusMode,
				anchor -> showTabOptionsMenu(holder[0], anchor));
		holder[0] = pane;
		pane.setSchema(schema);
		pane.textArea().setText(sql);
		pane.textArea().setCaretPosition(0);
		// Carregar o SQL salvo/restaurado NAO pode entrar no historico de
		// desfazer desta aba nova — sem isto, um Ctrl+Z logo ao abrir a aba
		// apagaria a query inteira (ver SqlEditorPane#discardUndoHistory).
		pane.discardUndoHistory();
		pane.textArea().getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				scheduleSave();
				updateSaveButtonState();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				scheduleSave();
				updateSaveButtonState();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				scheduleSave();
				updateSaveButtonState();
			}
		});
		addingTab = true;
		try {
			// insere ANTES da aba "+", para que ela continue sendo a ultima
			int at = (plusTab != null) ? editorTabs.indexOfComponent(plusTab) : editorTabs.getTabCount();
			editorTabs.insertTab(title, null, pane, null, at);
			editorTabs.setSelectedComponent(pane);
		} finally {
			addingTab = false;
		}
		scheduleSave();
		// addingTab suprime o listener de troca de aba acima (evita reentrancia
		// com a aba "+"), entao o estado do botao Salvar precisa ser atualizado
		// aqui na mao — sem isto, uma aba nova (sempre vazia) mostrava "Salvar"
		// habilitado ate o usuario clicar em outra aba e voltar.
		updateSaveButtonState();
		// Aba nova criada fora de uma troca de estado de conexao (ex.: clique
		// no "+") nao ganharia o dot de identidade ate o proximo evento de
		// conexao — aplica de imediato (ver updateWorkspaceContextBar).
		updateWorkspaceContextBar();
		return true;
	}

	/** Numero de abas de SQL (exclui "+"). */
	private int realTabCount() {
		int count = editorTabs.getTabCount();
		if (plusTab != null) {
			count--;
		}
		return count;
	}

	private void selectLastRealTab() {
		for (int i = editorTabs.getTabCount() - 1; i >= 0; i--) {
			if (editorTabs.getComponentAt(i) != plusTab) {
				editorTabs.setSelectedIndex(i);
				return;
			}
		}
	}

	/** Menu de contexto do titulo da aba (botao direito). */
	private void maybeTabMenu(MouseEvent e) {
		if (!e.isPopupTrigger()) {
			return;
		}
		int idx = editorTabs.indexAtLocation(e.getX(), e.getY());
		if (idx < 0) {
			return;
		}
		final Component target = editorTabs.getComponentAt(idx);
		if (target == plusTab) {
			return;
		}
		buildTabContextMenu(target).show(editorTabs, e.getX(), e.getY());
	}

	/**
	 * Monta o menu de contexto de uma aba (Renomear/Salvar como query/Fechar/
	 * Fechar as outras) — extraido de {@link #maybeTabMenu} para tambem ser
	 * usado pelo botao "Mais opcoes" da barra de acoes rapidas do editor (ver
	 * {@link #showTabOptionsMenu}), sem duplicar a lista de itens em dois
	 * lugares.
	 */
	private JPopupMenu buildTabContextMenu(Component target) {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem rename = new JMenuItem("Renomear...");
		rename.addActionListener(a -> renameTab(target));
		JMenuItem saveQuery = new JMenuItem("Salvar como query...");
		saveQuery.addActionListener(a -> {
			editorTabs.setSelectedComponent(target);
			onSaveQuery();
		});
		JMenuItem close = new JMenuItem("Fechar");
		close.addActionListener(a -> closeTabComponent(target));
		JMenuItem closeOthers = new JMenuItem("Fechar as outras");
		closeOthers.addActionListener(a -> closeOtherTabs(target));
		menu.add(rename);
		menu.add(saveQuery);
		menu.addSeparator();
		menu.add(close);
		menu.add(closeOthers);
		return menu;
	}

	/**
	 * Abre o MESMO menu de contexto da aba (ver {@link #buildTabContextMenu}),
	 * ancorado no botao "Mais opcoes" (icone {@code ...}) da barra de acoes
	 * rapidas do PROPRIO editor — chamado pelo {@code onMoreOptions} passado a
	 * cada {@link SqlEditorPane} (ver {@code addQueryTab}), com {@code pane}
	 * sendo a instancia que disparou o clique e {@code anchor} o botao em si
	 * (usado so para posicionar o popup logo abaixo dele).
	 */
	private void showTabOptionsMenu(SqlEditorPane pane, JComponent anchor) {
		if (pane == null) {
			return;
		}
		buildTabContextMenu(pane).show(anchor, 0, anchor.getHeight());
	}

	private void renameTab(Component target) {
		int i = editorTabs.indexOfComponent(target);
		if (i < 0) {
			return;
		}
		String current = editorTabs.getTitleAt(i);
		String name = JOptionPane.showInputDialog(this, "Novo nome da aba:", current);
		if (name != null && !name.trim().isEmpty()) {
			editorTabs.setTitleAt(i, name.trim());
			scheduleSave();
		}
	}

	private void closeTabComponent(Component c) {
		int i = editorTabs.indexOfComponent(c);
		if (i >= 0) {
			closeQueryTab(i);
		}
	}

	private void closeOtherTabs(Component keep) {
		// Seleciona a aba a manter antes de remover as demais (evita cair na "+").
		int keepIdx = editorTabs.indexOfComponent(keep);
		if (keepIdx >= 0) {
			editorTabs.setSelectedIndex(keepIdx);
		}
		for (int i = editorTabs.getTabCount() - 1; i >= 0; i--) {
			Component c = editorTabs.getComponentAt(i);
			if (c == plusTab || c == keep) {
				continue;
			}
			if (c instanceof SqlEditorPane sep) {
				// Mesma limpeza de closeQueryTab: os resultados de uma aba
				// fechada nao fazem mais sentido sem ela (ver resultsByTab).
				cancelExecution(sep); // aba morrendo: nao deixa a execucao dela rodando sem dono
				resultsController.forgetTab(sep);
				closeTerminalConnection(sep);
			}
			editorTabs.removeTabAt(i);
		}
		// A aba mantida (keep) JA estava selecionada ANTES do loop acima —
		// remover as outras nunca muda o indice selecionado, entao NENHUM
		// ChangeEvent dispara (e e o ChangeListener de editorTabs, ver
		// buildEditorArea, quem normalmente aciona refreshSqlEditorsCount).
		// Sem esta chamada explicita, a lista lateral "SQL" (ver
		// sqlEditorsListModel) ficava com referencias fantasma aos
		// componentes ja removidos: indexOfComponent devolvia -1 pra eles e o
		// renderer caia no toString() padrao do Swing em vez do titulo da
		// aba — bug relatado pelo usuario (linhas tipo
		// "com.nureal.ide.editor.SqlEditorPane[,0,33,...").
		refreshSqlEditorsCount();
		scheduleSave();
	}

	/** Adiciona a aba "+" (conteudo vazio, pequena e nao fechavel) ao final. */
	private void addPlusTab() {
		JPanel dummy = new JPanel();
		dummy.putClientProperty("JTabbedPane.tabClosable", false);
		plusTab = dummy;
		editorTabs.addTab("+", dummy);
		editorTabs.setToolTipTextAt(editorTabs.indexOfComponent(dummy), "Nova query");
	}

	private void closeQueryTab(int index) {
		Component target = editorTabs.getComponentAt(index);
		if (target == plusTab) {
			return;
		}
		if (realTabCount() <= 1) {
			return;
		}
		// Se a aba a fechar e a selecionada, selecione antes uma aba real vizinha,
		// para que a remocao nao caia na aba "+" (o que abriria uma nova query).
		if (editorTabs.getSelectedIndex() == index) {
			int neighbor = findAdjacentRealTab(index);
			if (neighbor >= 0) {
				editorTabs.setSelectedIndex(neighbor);
			}
		}
		if (target instanceof SqlEditorPane closing && activeWorkspace != null) {
			activeWorkspace.closedTabs.push(new SessionStore.Tab(editorTabs.getTitleAt(index),
					closing.textArea().getText(), closing.tabId(), closing.getSchema()));
			while (activeWorkspace.closedTabs.size() > MAX_CLOSED_TABS) {
				activeWorkspace.closedTabs.removeLast();
			}
		}
		editorTabs.removeTabAt(index);
		// Os resultados dessa aba morrem com ela — nao fazem mais sentido
		// sem a aba de SQL que os gerou (ver resultsByTab).
		if (target instanceof SqlEditorPane sep) {
			cancelExecution(sep); // aba morrendo: nao deixa a execucao dela rodando sem dono
			resultsController.forgetTab(sep);
			closeTerminalConnection(sep);
		}
		scheduleSave();
	}

	/** Quantos scripts fechados cada conexao lembra para "Reabrir aba fechada". */
	private static final int MAX_CLOSED_TABS = 20;

	/** Reabre o ultimo script fechado da conexao ativa (titulo, SQL e esquema). */
	private void reopenClosedTab() {
		if (activeWorkspace == null || activeWorkspace.closedTabs.isEmpty()) {
			return;
		}
		SessionStore.Tab tab = activeWorkspace.closedTabs.pop();
		if (addQueryTab(tab.title(), tab.sql()) && tab.schema() != null && currentEditor() != null) {
			currentEditor().setSchema(tab.schema());
		}
	}

	/** Indices das abas de script de verdade (sem a "+"), na ordem da fileira. */
	private List<Integer> realTabIndexes() {
		List<Integer> indexes = new ArrayList<>();
		for (int i = 0; i < editorTabs.getTabCount(); i++) {
			if (editorTabs.getComponentAt(i) != plusTab) {
				indexes.add(i);
			}
		}
		return indexes;
	}

	/** Script seguinte/anterior ({@code delta} = +1/-1), circular, sem nunca cair na aba "+". */
	private void selectScript(int delta) {
		List<Integer> indexes = realTabIndexes();
		if (indexes.size() < 2) {
			return;
		}
		int pos = Math.max(0, indexes.indexOf(editorTabs.getSelectedIndex()));
		int next = Math.floorMod(pos + delta, indexes.size());
		editorTabs.setSelectedIndex(indexes.get(next));
		focusEditor();
	}

	/** Vai ao N-esimo script (0 = primeiro) da conexao ativa, se existir — Alt+1..9. */
	private void selectScriptAt(int position) {
		List<Integer> indexes = realTabIndexes();
		if (position < indexes.size()) {
			editorTabs.setSelectedIndex(indexes.get(position));
			focusEditor();
		}
	}

	/** Abas de conexao de verdade (sem a de "Conectar..."). */
	private int openConnectionTabCount() {
		return connectionTabs.getTabCount() - (connectionPlusTab != null ? 1 : 0);
	}

	/** Conexao aberta seguinte/anterior, circular — a troca em si e a mesma do clique na aba. */
	private void selectConnectionTab(int delta) {
		List<Integer> indexes = new ArrayList<>();
		for (int i = 0; i < connectionTabs.getTabCount(); i++) {
			if (connectionTabs.getComponentAt(i) != connectionPlusTab) {
				indexes.add(i);
			}
		}
		if (indexes.size() < 2) {
			return;
		}
		int pos = Math.max(0, indexes.indexOf(connectionTabs.getSelectedIndex()));
		connectionTabs.setSelectedIndex(indexes.get(Math.floorMod(pos + delta, indexes.size())));
	}

	private int findAdjacentRealTab(int index) {
		for (int i = index - 1; i >= 0; i--) {
			if (editorTabs.getComponentAt(i) != plusTab) {
				return i;
			}
		}
		for (int i = index + 1; i < editorTabs.getTabCount(); i++) {
			if (editorTabs.getComponentAt(i) != plusTab) {
				return i;
			}
		}
		return -1;
	}

	// ---------- Persistencia da sessao (nunca perder trabalho) ----------

	/** Inicializa o workspace "sem conexao" com as abas salvas e monta o editor. */
	private void initWorkspaces() {
		try {
			savedSessions = sessionStore.load();
		} catch (Exception ex) {
			AppLogger.warning("Falha ao carregar sessoes salvas; iniciando vazio", ex);
			savedSessions = new LinkedHashMap<>();
		}
		Conexao scratch = new Conexao(SCRATCH, null, bootstrapConnectionManager);
		SessionStore.Session sc = savedSessions.get(SCRATCH);
		if (sc != null) {
			scratch.tabs = new ArrayList<>(sc.tabs());
			scratch.selectedTab = sc.selectedIndex();
		}
		workspaces.put(SCRATCH, scratch);
		activeWorkspace = scratch;
		if (savedQueriesPanel != null) {
			savedQueriesPanel.setActiveConnection(null);
		}
		if (historyPanel != null) {
			historyPanel.setActiveConnection(null);
		}
		scratch.ownEditorTabs = newTerminalTabsPane();
		editorTabs = scratch.ownEditorTabs;
		plusTab = null;
		rebuildEditorTabs(scratch.tabs, scratch.selectedTab, scratch.tabResults);
		scratch.ownPlusTab = plusTab;
		// Sem ensureConnectionTab(scratch) aqui — a aba "Sem conexao" nao
		// aparece mais na tira de saida (pedido explicito do usuario);
		// #promptConnectionSelection, chamado logo apos a janela terminar de
		// montar (ver construtor), e quem decide se ela precisa aparecer
		// como ultimo recurso (ver #ensureScratchTabFallback).
	}

	/**
	 * Reconstroi as abas do editor a partir do conteudo salvo (titulo + SQL)
	 * e restaura os resultados de cada uma, se houver (ver
	 * {@code Conexao#tabResults}) — usado tanto na inicializacao quanto ao
	 * trocar de workspace/conexao (ver {@code activateWorkspace}): trocar de
	 * conexao e voltar tem que devolver os resultados que cada aba tinha
	 * antes da troca, nao uma tela vazia.
	 */
	private void rebuildEditorTabs(List<SessionStore.Tab> tabs, int selected, Map<String, List<QueryResult>> savedResults) {
		// As abas antigas (de outro workspace/conexao, ou recarregadas do
		// disco) vao ser descartadas e substituidas por instancias NOVAS de
		// SqlEditorPane (mesmo titulo/SQL, objeto diferente) — os resultados
		// guardados para as antigas (ver resultsByTab) nunca mais seriam
		// encontrados por uma instancia nova, entao ficariam so ocupando
		// memoria a toa. Ja foram (ou nao) salvos no workspace de origem por
		// saveActiveTabs ANTES desta chamada — aqui e so limpeza da chave
		// antiga, mesma regra de "resultado morre com a aba" de closeQueryTab.
		for (int i = 0; i < editorTabs.getTabCount(); i++) {
			Component c = editorTabs.getComponentAt(i);
			if (c instanceof SqlEditorPane sep) {
				cancelExecution(sep); // aba morrendo: nao deixa a execucao dela rodando sem dono
				resultsController.forgetTab(sep);
				closeTerminalConnection(sep);
			}
		}
		editorTabs.removeAll();
		plusTab = null;
		if (tabs == null || tabs.isEmpty()) {
			addQueryTab();
		} else {
			for (SessionStore.Tab t : tabs) {
				String title = (t.title() == null || t.title().isBlank()) ? nextQueryTitle() : t.title();
				addQueryTab(title, t.sql(), t.id(), t.schema());
			}
		}
		addPlusTab();
		// Restaura os resultados salvos (indexados pelo ID ESTAVEL da aba, ver
		// Conexao#tabResults) nas instancias NOVAS de SqlEditorPane recem
		// criadas acima — tem que ser DEPOIS de cria-las (para termos as
		// instancias certas como chave) e ANTES do showResultsForActiveEditor
		// no final (para ele ja encontrar o resultado, se houver). Como cada
		// pane foi criado acima com addQueryTab(title, sql, t.id()), seu
		// tabId() e igual ao id salvo — a busca e direta, sem depender de
		// posicao/ordem das abas.
		if (savedResults != null && !savedResults.isEmpty()) {
			for (int i = 0; i < editorTabs.getTabCount(); i++) {
				Component c = editorTabs.getComponentAt(i);
				if (c instanceof SqlEditorPane sep) {
					List<QueryResult> saved = savedResults.get(sep.tabId());
					if (saved != null) {
						resultsController.rememberTab(sep, saved);
					}
				}
			}
		}
		if (selected >= 0 && selected < editorTabs.getTabCount() && editorTabs.getComponentAt(selected) != plusTab) {
			editorTabs.setSelectedIndex(selected);
		}
		// Chamada explicita (nao so via ChangeListener): se o indice
		// selecionado no fim da reconstrucao for igual ao que ja estava
		// selecionado, o JTabbedPane nao dispara ChangeEvent nenhum, e o
		// painel de RESULTADOS ficaria mostrando o estado da aba antiga (de
		// outro workspace/sessao) por engano.
		resultsController.showResultsForActiveEditor();
	}

	/**
	 * Primeira aba ABERTA (no {@code editorTabs} ao vivo, nao no {@code
	 * SessionStore} salvo em disco) marcada com {@code schemaName} (ver
	 * {@link SqlEditorPane#getSchema()}) — usada por {@link #openSchema} para
	 * trocar de aba ao trocar de esquema, em vez de so deixar a aba de OUTRO
	 * esquema selecionada por acaso. {@code null} se nenhuma aba aberta tiver
	 * sido usada ainda com esse esquema nesta sessao.
	 */
	private SqlEditorPane findTabForSchema(String schemaName) {
		if (schemaName == null) {
			return null;
		}
		for (int i = 0; i < editorTabs.getTabCount(); i++) {
			Component c = editorTabs.getComponentAt(i);
			if (c instanceof SqlEditorPane sep && schemaName.equals(sep.getSchema())) {
				return sep;
			}
		}
		return null;
	}

	/** Captura o conteudo atual das abas do editor (titulo + SQL). */
	private List<SessionStore.Tab> collectTabs() {
		List<SessionStore.Tab> list = new ArrayList<>();
		for (int i = 0; i < editorTabs.getTabCount(); i++) {
			Component c = editorTabs.getComponentAt(i);
			if (c instanceof SqlEditorPane sep) {
				list.add(new SessionStore.Tab(editorTabs.getTitleAt(i), sep.textArea().getText(), sep.tabId(),
						sep.getSchema()));
			}
		}
		return list;
	}

	/** Salva as abas atuais do editor (SQL + resultados) no workspace ativo. */
	private void saveActiveTabs() {
		if (activeWorkspace != null && editorTabs != null) {
			activeWorkspace.tabs = collectTabs();
			activeWorkspace.selectedTab = Math.max(editorTabs.getSelectedIndex(), 0);
			activeWorkspace.tabResults = snapshotTabResults();
		}
	}

	/**
	 * Guarda os resultados ATUAIS de cada aba de SQL (ver resultsByTab),
	 * indexados pelo ID ESTAVEL da aba (nao pela instancia de SqlEditorPane
	 * nem pela POSICAO — ver javadoc de {@code Conexao#tabResults}). Chamado
	 * ao SAIR de um workspace (ver {@code saveActiveTabs}), para que
	 * {@code rebuildEditorTabs} consiga devolve-los quando o usuario voltar.
	 */
	private Map<String, List<QueryResult>> snapshotTabResults() {
		Map<String, List<QueryResult>> snapshot = new HashMap<>();
		for (int i = 0; i < editorTabs.getTabCount(); i++) {
			Component c = editorTabs.getComponentAt(i);
			if (c == plusTab) {
				continue;
			}
			if (c instanceof SqlEditorPane sep) {
				List<QueryResult> results = resultsController.resultsFor(sep);
				if (results != null) {
					snapshot.put(sep.tabId(), results);
				}
			}
		}
		return snapshot;
	}

	/**
	 * Ativa um workspace: guarda as abas do ativo (SQL + resultados),
	 * troca a conexao corrente, reconstroi as abas do alvo (restaurando os
	 * resultados que ele tinha da ultima vez que esteve ativo) e atualiza
	 * navegador/autocomplete/indicadores.
	 */
	private void activateWorkspace(Conexao w) {
		saveActiveTabs();
		activeWorkspace = w;
		// Nao precisa mais copiar w.mgr pra um campo separado: connectionManager()
		// ja devolve activeWorkspace.mgr ao vivo (ver o metodo, logo abaixo).
		if (savedQueriesPanel != null) {
			savedQueriesPanel.setActiveConnection(w.profile == null ? null : w.profile.name());
		}
		if (historyPanel != null) {
			historyPanel.setActiveConnection(w.profile == null ? null : w.profile.name());
		}
		if (w.ownEditorTabs == null) {
			// Primeira vez que esta conexao fica ativa nesta sessao: constroi
			// os terminais dela do zero (a partir do salvo/restaurado, ver
			// Conexao#tabs) — so acontece uma vez por conexao.
			w.ownEditorTabs = newTerminalTabsPane();
			editorTabs = w.ownEditorTabs;
			plusTab = null;
			rebuildEditorTabs(w.tabs, w.selectedTab, w.tabResults);
			w.ownPlusTab = plusTab;
		} else {
			// Conexao ja tinha sido ativada antes nesta sessao: os terminais
			// dela continuam vivos (texto, resultados, conexao JDBC dedicada
			// de cada um) — so reponta os campos "atalho" pra eles, SEM
			// destruir/recriar nada (pedido explicito do usuario: trocar de
			// aba de conexao e voltar nao pode perder o que estava rodando
			// ali).
			editorTabs = w.ownEditorTabs;
			plusTab = w.ownPlusTab;
			if (w.selectedTab >= 0 && w.selectedTab < editorTabs.getTabCount()
					&& editorTabs.getComponentAt(w.selectedTab) != plusTab) {
				editorTabs.setSelectedIndex(w.selectedTab);
			}
			resultsController.showResultsForActiveEditor();
		}
		// "Sem conexao" nunca ganha aba propria so por ser ativada (ver
		// #promptConnectionSelection/#ensureScratchTabFallback, os UNICOS
		// lugares que decidem se ela precisa aparecer como ultimo recurso) —
		// sem este guard, qualquer caminho que reative o workspace SCRATCH
		// internamente (ex.: #closeConnectionTab caindo de volta pra ele)
		// a traria de volta pra tira de abas sempre, contrariando o pedido
		// explicito do usuario ("nao existe essa aba sem conexao").
		if (!SCRATCH.equals(w.name())) {
			ensureConnectionTab(w);
		}
		if (w.schema != null) {
			metadataCache.set(w.schema);
			completionProvider.refresh(w.loadedSchemas.values(), w.schema.name());
			objectExplorer.populateTree(w.schema);
		} else if (w.schemaList != null) {
			completionProvider.refresh(w.loadedSchemas.values(), null);
			objectExplorer.buildSchemaPicker(w.schemaList);
		} else {
			setCurrentSchema(null);
			completionProvider.refresh(w.loadedSchemas.values(), null);
			String label = (w.profile == null) ? "Sem conexão"
					: (w.mgr.isConnected() ? "Selecione um esquema" : "Desconectado");
			objectExplorer.showDisconnected(label);
		}
		refreshConnectionIndicators();
		updateSchemaButton();
		refreshRunButtonState();
		refreshExecutingOverlay();
		focusEditor();
	}

	/**
	 * Conexao JDBC da CONEXAO ATIVA (nao mais um campo espelhado e reatribuido
	 * manualmente a cada troca de workspace — ver {@link #activateWorkspace}):
	 * le direto de {@code activeWorkspace}, entao nunca corre o risco de ficar
	 * "desatualizado" em relacao a ele. So cai no {@code bootstrapConnectionManager}
	 * na janela minuscula ANTES de {@code initWorkspaces()} definir
	 * {@code activeWorkspace} pela 1a vez (nao deveria acontecer na pratica,
	 * ja que nada mais roda antes disso, mas evita NPE se algo mudar).
	 */
	public ConexaoAtivaPort connectionManager() {
		return (activeWorkspace != null) ? activeWorkspace.mgr : bootstrapConnectionManager;
	}

	// ---------- Acessores usados pelos paineis da janela ----------
	// Arvore de objetos, resultados e ferramentas leem a conexao/esquema/
	// status ativos por aqui, sem duplicar nenhum deles.
	public Conexao activeWorkspace() {
		return activeWorkspace;
	}

	public SchemaInfo currentSchema() {
		return currentSchema;
	}

	public JLabel statusBar() {
		return statusBar;
	}

	/**
	 * Dialeto da conexao ATIVA (via {@link #connectionManager()}, que resolve
	 * {@code activeWorkspace.mgr} ou o {@code bootstrapConnectionManager} sem
	 * workspace ativo) — nao mais um dialeto global fixo. Cada {@code Conexao}
	 * carrega, desde a conexao, o {@code DatabaseDialect} do PROPRIO
	 * {@code ConnectionProfile#provider()} (ver resolucao em {@link #connect}),
	 * entao duas conexoes abertas a bancos diferentes cada uma usa o driver
	 * certo aqui, sem precisar saber qual workspace esta ativo no momento em
	 * que foi montada.
	 */
	public DatabaseDialect dialect() {
		return connectionManager().dialect();
	}

	/**
	 * {@link MetadataService} novo a cada chamada, envolvendo o dialeto DA
	 * CONEXAO ATIVA ({@link #dialect()}) — nao mais uma instancia fixa presa
	 * ao MySQL. {@code MetadataService} e so um delegador puro (sem estado),
	 * entao criar uma instancia por chamada e barato; sem isto, abrir uma
	 * conexao SQLite ou Postgres rodava sempre a consulta {@code
	 * information_schema.COLUMNS} do MySQL contra o banco errado (bug real:
	 * "no such table: information_schema.COLUMNS" ao conectar num arquivo
	 * SQLite).
	 */
	public MetadataRepository metadataService() {
		return new MetadataService(dialect());
	}

	public MetadataCache metadataCache() {
		return metadataCache;
	}

	public TableMetadataCache tableMetadataCache() {
		return tableMetadataCache;
	}

	public SqlCompletionProviderRSyntax completionProvider() {
		return completionProvider;
	}

	/**
	 * UNICO ponto de ESCRITA do "esquema atual" ({@link #currentSchema}):
	 * mantem ele e {@code activeWorkspace.schema} sempre em sincronia num so
	 * lugar, em vez de cada trecho do codigo ter que lembrar de atualizar os
	 * dois separadamente (o jeito antigo — risco real de esquecer um dos dois
	 * e eles divergirem silenciosamente). {@code schema == null} desmarca
	 * (nenhum esquema selecionado no momento, ex.: workspace sem conexao).
	 */
	public void setCurrentSchema(SchemaInfo schema) {
		currentSchema = schema;
		if (activeWorkspace != null) {
			activeWorkspace.setSchema(schema);
		}
		if (connectionCard != null) {
			updateSchemaButton();
		}
		actions.refreshEnabled();
	}

	/** "usuario@host:porta" (ou o arquivo, no SQLite) para a dica do cartao de conexao. */
	private static String describeUserAtHost(ConnectionProfile p) {
		if (p.provider() == ProviderType.SQLITE) {
			return "Arquivo: " + p.host();
		}
		String user = (p.user() == null || p.user().isBlank()) ? "" : p.user() + "@";
		return user + p.host() + (p.port() > 0 ? ":" + p.port() : "");
	}

	/** Atualiza as bolinhas (conectados), o card de conexao ativa e o indicador de status do rodape. */
	private void refreshConnectionIndicators() {
		Set<String> connected = new HashSet<>();
		List<ConnectionStatusCard.ActiveConnection> activeConnections = new ArrayList<>();
		for (Conexao w : workspaces.values()) {
			if (w.profile != null && w.mgr.isConnected()) {
				connected.add(w.name);
				activeConnections.add(new ConnectionStatusCard.ActiveConnection(w.name, activeConnectionLabel(w)));
			}
		}
		String activeName = (activeWorkspace != null && activeWorkspace.profile != null) ? activeWorkspace.name : null;
		connectionsPanel.setConnectedNames(connected);
		connectionsPanel.setActiveName(activeName);
		connectionCard.setActiveConnections(activeConnections, activeName);
		if (activeWorkspace != null && activeWorkspace.profile != null && activeWorkspace.mgr.isConnected()) {
			setConnectedState(activeWorkspace.profile.name());
		} else {
			setDisconnectedState();
		}
	}

	/** Rotulo "nome — usuario@host" de uma conexao conectada, pro dropdown de troca rapida (ver ConnectionStatusCard). */
	private static String activeConnectionLabel(Conexao w) {
		if (w.profile == null) {
			return w.name;
		}
		return w.name + "  —  " + w.profile.user() + "@" + w.profile.host();
	}

	/** Agenda um salvamento (debounce) ~1s apos a ultima alteracao. */
	private void scheduleSave() {
		if (autosaveTimer == null) {
			autosaveTimer = new Timer(1000, e -> saveSession());
			autosaveTimer.setRepeats(false);
		}
		autosaveTimer.restart();
	}

	/** Salvamento automatico (debounce): monta o retrato na EDT e grava em segundo plano. */
	private void saveSession() {
		saveSession(false);
	}

	/**
	 * Grava as abas de TODAS as conexoes (workspaces) no disco. O retrato das
	 * abas e tirado aqui, na EDT (le o texto dos editores); a gravacao em si
	 * (Base64 de todo o SQL + escrita atomica com fsync, ver
	 * {@code ArquivoSeguro}) vai para {@link AppExecutors#LOCAL_IO} — feita na
	 * EDT, ela rodava 1 s depois de CADA troca de aba e de cada pausa na
	 * digitacao e, com muitas abas ou disco ocupado, era um engasgo visivel.
	 * {@code waitForDisk}: ao fechar a janela, espera a gravacao terminar
	 * (pela MESMA fila, para nunca ser sobrescrita por um salvamento
	 * automatico mais antigo ainda pendente).
	 */
	private void saveSession(boolean waitForDisk) {
		if (editorTabs == null) {
			return;
		}
		saveActiveTabs();
		// Comeca pelas sessoes ja salvas: conexoes NAO abertas nesta execucao
		// (ou fechadas pela aba) mantem suas abas. Antes so as conexoes abertas
		// agora eram gravadas e as abas das outras sumiam do disco no primeiro
		// salvamento automatico.
		Map<String, SessionStore.Session> sessions = new LinkedHashMap<>(savedSessions);
		for (Conexao w : workspaces.values()) {
			SessionStore.Session current = new SessionStore.Session(new ArrayList<>(w.tabs), w.selectedTab);
			sessions.put(w.name, current);
			savedSessions.put(w.name, current);
		}
		java.util.concurrent.Future<?> write = AppExecutors.LOCAL_IO.submit(() -> {
			try {
				sessionStore.save(sessions);
			} catch (Exception ex) {
				AppLogger.warning("Falha ao salvar a sessão", ex);
				if (!waitForDisk) {
					SwingUtilities.invokeLater(() -> {
						if (statusBar != null) {
							statusBar.setText(" Aviso: não foi possível salvar a sessão: " + ex.getMessage());
						}
					});
				}
			}
		});
		if (waitForDisk) {
			try {
				write.get(5, java.util.concurrent.TimeUnit.SECONDS);
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
			} catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ex) {
				AppLogger.warning("Falha ao salvar a sessão ao fechar", ex);
			}
		}
	}

	public SqlEditorPane currentEditor() {
		Component c = editorTabs.getSelectedComponent();
		return (c instanceof SqlEditorPane sep) ? sep : null;
	}

	/** Delega para {@link Typography#sectionHeader} — ponto UNICO desta receita, compartilhado com os paineis laterais. */
	JLabel sectionHeader(String text) {
		return Typography.sectionHeader(text);
	}

	// ---------- Tema ----------

	/**
	 * Submenu "Tema": escuros e claros, cada grupo do mais confortavel ao
	 * mais classico (ordem de {@link AppTheme}). A descricao de cada tema
	 * aparece na dica.
	 */
	private JMenu buildThemeMenu() {
		AppTheme current = ThemeManager.current();
		JMenu menu = new JMenu("Tema: " + current.label());
		ButtonGroup group = new ButtonGroup();
		boolean darkHeader = false;
		boolean lightHeader = false;
		for (AppTheme t : AppTheme.values()) {
			if (t.dark() && !darkHeader) {
				menu.add(formatMenuHeader("Escuros"));
				darkHeader = true;
			} else if (!t.dark() && !lightHeader) {
				menu.addSeparator();
				menu.add(formatMenuHeader("Claros"));
				lightHeader = true;
			}
			JRadioButtonMenuItem item = new JRadioButtonMenuItem(t.label(), t == current);
			item.setToolTipText(t.description());
			item.addActionListener(a -> applyTheme(t));
			group.add(item);
			menu.add(item);
		}
		return menu;
	}

	/** Abre a escolha das cores de DEV/HML/PROD e aplica na hora em selo, aba e pilula. */
	private void chooseEnvironmentColors() {
		if (EnvironmentColorsDialog.show(this)) {
			connectionCard.refreshTheme();
			refreshConnectionTabDots();
			connectionsPanel.repaint();
			statusBar.setText(" Cores dos ambientes atualizadas.");
		}
	}

	/** Atalho "alternar claro/escuro": volta ao ultimo tema usado do grupo oposto. */
	private void toggleTheme() {
		applyTheme(ThemeManager.toggleTarget());
	}

	/**
	 * Troca o tema com a janela aberta e grava a escolha (ver
	 * {@link ThemeManager}). Mesmo roteiro de antes para alcancar o que o
	 * FlatLaf nao repinta sozinho.
	 */
	private void applyTheme(AppTheme theme) {
		if (theme == null || theme == ThemeManager.current()) {
			return;
		}
		ThemeManager.save(theme);
		if (statusBar != null) {
			statusBar.setText(" Tema: " + theme.label());
		}
		// CRITICAL: GridTheme.applyPalette PRECISA rodar ANTES de
		// FlatLaf.updateUI() (nao depois, como era antes). FlatLaf.updateUI()
		// e quem percorre TODAS as janelas abertas (Window.getWindows() +
		// updateComponentTreeUI) e dispara, em cascata, o updateUI() de cada
		// componente — inclusive o override em ResultGrid$JTable (reaplica
		// styleTable) e em qualquer outra janela flutuante com chrome proprio
		// (ex.: FkInspectorWindow). Se a paleta so for trocada DEPOIS desse
		// passo, toda janela SECUNDARIA (inspetor de FK, propriedades de
		// objeto etc. — qualquer uma alem desta MainWindow) redesenha a
		// tempo, mas ainda com as cores ANTIGAS de GridTheme, porque elas so
		// mudam no passo seguinte — o resultado so aparece certo depois de
		// fechar e abrir a janela de novo (bug relatado pelo usuario: "eu
		// preciso fechar e abrir de novo"). A MainWindow escapava do bug
		// porque reconstroi sua PROPRIA grade explicitamente mais abaixo
		// (showResultsForActiveEditor), depois da paleta trocada — mas
		// nenhuma outra janela tinha esse retoque manual.
		// ThemeManager.install troca o L&F E a paleta da grade juntos, antes
		// do updateUI (ver o comentario acima).
		ThemeManager.install(theme);
		FlatLaf.updateUI();
		// ConnectionStatusCard nao e um componente PADRAO do FlatLaf, entao
		// FlatLaf.updateUI() nao o alcanca — sem isto, o dot/status ficavam
		// com a cor GridTheme do tema anterior ate a proxima mudanca de
		// estado de conexao.
		connectionCard.refreshTheme();
		updateSchemaButton();
		refreshConnectionTabsChrome();
		// ConnectionsPanel/HistoryPanel/SavedQueriesPanel/sqlEditorsPanel (os
		// 4 conteudos dos popups de navegacao, ver AnchoredPopup) so ficam
		// dentro de uma janela de verdade ENQUANTO o proprio popup esta
		// aberto — o resto do tempo, seu ULTIMO parent e um JDialog ja
		// descartado, fora de Window.getWindows(). FlatLaf.updateUI() so
		// varre janelas ATIVAS, entao nunca alcancava esses paineis: a
		// proxima vez que o usuario abria QUALQUER um dos 4 popups,
		// continuava 100% no tema ANTERIOR (fundo, selecao, lista inteira)
		// — bug relatado pelo usuario com captura de tela ("conexoes nao
		// mudou junto"), que so tinha sido corrigido pra Conexoes ate agora
		// — Historico/SQLs/Salvas MIGRARAM pro mesmo modelo de popup
		// DEPOIS desse fix (ver o piloto "navegacao em popup ancorado"),
		// entao caiam no MESMO buraco sem ninguem ter notado ainda. Reaplica
		// manualmente aqui, igual FlatLaf faria se os paineis estivessem
		// numa janela visivel.
		javax.swing.SwingUtilities.updateComponentTreeUI(connectionsPanel);
		// Painel lateral inteiro (cabecalho + as 4 secoes): fora de qualquer
		// janela quando esta flutuante e fechado — mesmo problema acima.
		if (sidePanel != null) {
			sidePanel.refreshTheme();
		}
		styleRunButton();
		// Mesmo motivo: UpdateBanner tem setBackground/setBorder proprios
		// (ver seu javadoc), fora do alcance do FlatLaf.updateUI().
		if (updateBanner != null) {
			updateBanner.refreshTheme();
		}
		// FlatLaf.updateUI() so atualiza componentes Swing PADRAO (botoes,
		// paineis, arvore etc.) — a grade de resultados e o editor SQL pintam
		// sozinhos, lendo paletas proprias (ver GridTheme e
		// SqlEditorPane#applyEditorPalette) que NAO faziam parte do L&F.
		// Atualiza os pontos que ainda precisam de retoque manual NESTA janela:
		// Terminais de TODAS as conexoes abertas (ver #allOpenEditors).
		for (SqlEditorPane sep : allOpenEditors()) {
			sep.refreshTheme();
		}
		// Resultados ja exibidos foram construidos com a paleta antiga da
		// grade — descarta as grades guardadas e remonta a da aba ativa (as
		// das outras abas sao remontadas quando forem exibidas de novo) pra
		// refletir a paleta nova imediatamente, sem esperar a proxima consulta.
		resultsController.reshowIfVisible();
		resultsController.styleExecutingOverlay();
	}

	// ---------- Acoes ----------

	private void connectTo(ConnectionProfile profile) {
		connectTo(profile, null);
	}

	/**
	 * Igual a {@link #connectTo(ConnectionProfile)}, mas com um callback
	 * opcional disparado (na EDT) so quando a conexao TERMINA COM SUCESSO —
	 * usado pelo modal de "nao conectado" ao executar (ver {@link #onRun}),
	 * pra rodar a instrucao logo apos conectar, sem o usuario precisar clicar
	 * em "Executar" de novo.
	 */
	private void connectTo(ConnectionProfile profile, Runnable onConnected) {
		ConnectionProfile effective = profile;
		if (profile.needsPasswordPrompt()) {
			String pw = ConnectionDialog.promptPassword(this, profile);
			if (pw == null) {
				return;
			}
			effective = profile.withPassword(pw);
		}
		final ConnectionProfile target = effective;

		// Ja conectado a essa conexao? Apenas ativa o workspace dela.
		Conexao existing = workspaces.get(target.name());
		if (existing != null && existing.mgr.isConnected()) {
			activateWorkspace(existing);
			statusBar.setText(" Workspace: " + target.name());
			if (onConnected != null) {
				onConnected.run();
			}
			return;
		}

		if (!connectingNames.add(target.name())) {
			statusBar.setText(" Já conectando a " + target.name() + "...");
			return;
		}
		setConnectingState(target.name(), target.environment());
		connectionsPanel.setConnecting(target);
		runButton.setEnabled(false);
		statusBar.setText(" Conectando a " + target.host() + "...");

		final boolean pickSchema = target.schema() == null || target.schema().isBlank();
		final Conexao ws = (existing != null) ? existing
				: new Conexao(target.name(), target, new ConnectionManager(driverRegistry.driverFor(target.provider())));

		new SwingWorker<Object, Void>() {
			@Override
			protected Object doInBackground() throws Exception {
				ws.mgr.open(target);
				Connection conn = ws.mgr.getConnection();
				// ws.mgr.dialect() (nao metadataService()/dialect()): esta
				// conexao ainda NAO e a activeWorkspace neste ponto (so vira
				// depois, em done()), entao o dialeto certo e o desta
				// conexao especifica, ja resolvido pelo provider dela.
				if (pickSchema) {
					return ws.mgr.dialect().listSchemas(conn); // List<String>
				}
				return ws.mgr.dialect().loadSchema(conn, target.schema()); // SchemaInfo
			}

			@Override
			protected void done() {
				connectingNames.remove(target.name());
				try {
					Object result = get();
					if (existing == null) {
						SessionStore.Session saved = savedSessions.get(target.name());
						if (saved != null) {
							ws.tabs = new ArrayList<>(saved.tabs());
							ws.selectedTab = saved.selectedIndex();
						}
						workspaces.put(target.name(), ws);
					}
					if (pickSchema) {
						@SuppressWarnings("unchecked")
						List<String> schemas = (List<String>) result;
						ws.schemaList = schemas;
						ws.setSchema(null);
					} else {
						ws.setSchema((SchemaInfo) result);
						ws.schemaList = null;
					}
					activateWorkspace(ws);
					if (pickSchema) {
						statusBar.setText(
								" Conectado  (" + ((List<?>) result).size() + " esquema(s) - duplo-clique para abrir)");
						// Sem schema resolvido ainda, nao da pra RODAR a instrucao
						// sozinho (falta contexto) — mas o callback ainda roda (ver
						// #runNewTabWithSql, unico chamador com onConnected != null
						// hoje), que sabe deixar o SQL numa aba nova em vez de
						// perde-lo, mesmo sem poder executar ainda. Bug corrigido:
						// antes o callback so rodava no ramo "else" (schema ja
						// resolvido) — quando a conexao escolhida exigia
						// duplo-clique pra escolher o esquema, o SQL digitado
						// simplesmente sumia (nenhuma aba nova era criada).
						if (onConnected != null) {
							onConnected.run();
						}
					} else {
						statusBar.setText(" Conectado  (" + ws.schema.tables().size() + " tabelas)");
						if (onConnected != null) {
							onConnected.run();
						}
					}
				} catch (Exception ex) {
					connectionsPanel.setConnecting(null);
					// Conexao nova que abriu mas falhou depois (ex.: esquema
					// inexistente/sem permissao): fecha o pool dela, que nao
					// fica guardado em lugar nenhum e manteria conexoes abertas
					// no banco ate o app fechar.
					if (existing == null) {
						AppExecutors.QUERIES.execute(ws.mgr::close);
					}
					refreshConnectionIndicators();
					refreshRunButtonState();
					DatabaseDialect dialect = ws.mgr.dialect();
					if (dialect.isPasswordExpired(ex)) {
						// Senha expirada: em vez de so mostrar o erro, abre a troca
						// e reconecta sozinho com a senha nova.
						statusBar.setText(" A senha de \"" + target.name() + "\" expirou.");
						SwingUtilities.invokeLater(() -> {
							String fresh = askNewPassword(target, "A senha do usuário \"" + target.user()
									+ "\" em \"" + target.name() + "\" expirou. Defina uma nova senha para continuar"
									+ " — a IDE conecta em seguida.");
							if (fresh != null) {
								connectTo(target.withPassword(fresh), onConnected);
							} else {
								ensureScratchTabFallback();
							}
						});
						return;
					}
					String hint = dialect.expiredPasswordHint();
					if (hint != null && com.nureal.ide.dialeto.PasswordChangeCapability.looksLikeAuthFailure(ex)) {
						showError("Falha ao conectar", new SQLException(rootMessage(ex) + "\n\n" + hint, ex));
					} else {
						showError("Falha ao conectar", ex);
					}
					statusBar.setText(" Falha ao conectar");
					// Se isto veio do seletor de "nenhuma conexao aberta" (ver
					// #promptConnectionSelection) e a conexao falhou, a tira de
					// abas continuaria vazia sem isto — nao deixa a tela sem
					// nenhuma aba pra mostrar o editor.
					ensureScratchTabFallback();
				}
			}
		}.execute();
	}

	/**
	 * Desconecta explicitamente (menu de contexto do ConnectionsPanel). Fecha
	 * a conexao JDBC mas MANTEM o workspace — as abas de SQL abertas continuam
	 * la, so sem conexao ativa (mesma logica do workspace "sem conexao" ja
	 * usada pelo SCRATCH). Para reconectar, e so clicar/dar duplo-clique na
	 * conexao de novo — se ela permitir varios esquemas, volta a perguntar
	 * qual abrir.
	 */
	private void disconnectFrom(ConnectionProfile profile) {
		Conexao w = workspaces.get(profile.name());
		if (w == null || !w.mgr.isConnected()) {
			return;
		}
		int ok = JOptionPane.showConfirmDialog(this,
				"Desconectar de \"" + profile.name() + "\"?",
				"Desconectar", JOptionPane.YES_NO_OPTION);
		if (ok != JOptionPane.YES_OPTION) {
			return;
		}
		if (activeWorkspace == w) {
			resultsController.closeOpenCursors();
		}
		ConexaoAtivaPort closing = w.mgr;
		AppExecutors.QUERIES.execute(() -> terminalSessions.closeAllOf(closing));
		w.mgr.close();
		w.setSchema(null);
		w.schemaList = null;
		if (activeWorkspace == w) {
			setCurrentSchema(null);
			activateWorkspace(w);
		}
		refreshConnectionIndicators();
		statusBar.setText(" Desconectado de " + profile.name() + ".");
	}

	/**
	 * Abre um esquema escolhido na lista: define como banco padrao e carrega
	 * objetos.
	 */
	public void openSchema(String schemaName) {
		openSchema(schemaName, null);
	}

	/**
	 * Igual a {@link #openSchema(String)}, mas roda {@code onOpened} logo
	 * apos o esquema terminar de abrir com sucesso (ex.: encadear a abertura
	 * do Diagrama ER pro esquema que acabou de carregar, quando o clique
	 * direito veio de um item da LISTA de esquemas — ver
	 * {@link #buildSchemaPickContextMenu} — em vez de um esquema ja aberto,
	 * onde {@link #openErDiagram()} sozinho ja basta). {@code null} = nao
	 * encadeia nada (comportamento igual ao de antes).
	 */
	public void openSchema(String schemaName, Runnable onOpened) {
		statusBar.setText(" Abrindo esquema " + schemaName + "...");
		final ConexaoAtivaPort mgr = connectionManager();
		// Esquema ja visitado nesta sessao: reaproveita os metadados em memoria
		// (troca instantanea entre esquemas); "Atualizar" continua recarregando.
		final SchemaInfo cached = (activeWorkspace != null) ? activeWorkspace.loadedSchemas.get(schemaName) : null;
		new SwingWorker<SchemaInfo, Void>() {
			@Override
			protected SchemaInfo doInBackground() throws Exception {
				Connection conn = mgr.getConnection();
				// Esquema padrao da conexao de metadados (MySQL: USE; Postgres:
				// search_path) — acoes como "ver DDL" usam nomes sem esquema.
				mgr.dialect().applyDefaultSchema(conn, schemaName);
				return (cached != null) ? cached : mgr.dialect().loadSchema(conn, schemaName);
			}

			@Override
			protected void done() {
				try {
					SchemaInfo schema = get();
					if (activeWorkspace != null) {
						activeWorkspace.setSchema(schema);
						// mantem schemaList: e o que permite "Trocar esquema..." depois,
						// sem precisar desconectar e reconectar (ver maybeShowObjectContextMenu).
					}
					// Troca de esquema (ver "Trocar esquema..." em switchSchema): se ja
					// existe uma aba marcada com ESTE esquema (de uma troca anterior
					// nesta mesma sessao — ver SqlEditorPane#getSchema/setSchema),
					// troca para ela em vez de deixar selecionada uma aba de OUTRO
					// esquema. Pedido explicito do usuario: "quando mudo de esquema
					// ele nao esta trocando as abas para abas que pertencem aquela
					// esquema, se existirem". Sem aba correspondente (caso comum: 1a
					// vez que este esquema e aberto nesta sessao), cai no
					// comportamento de sempre — a aba selecionada no momento "adota"
					// este esquema: da proxima vez que o usuario clicar em Executar
					// nela (mesmo apos abrir outra aba de outro esquema no meio do
					// caminho), onRun sabe para qual esquema conectar de volta
					// automaticamente, sem precisar vir aqui escolher de novo na
					// arvore.
					SqlEditorPane activeEditor = currentEditor();
					SqlEditorPane matchingTab = findTabForSchema(schemaName);
					if (matchingTab != null && matchingTab != activeEditor) {
						for (int i = 0; i < editorTabs.getTabCount(); i++) {
							if (editorTabs.getComponentAt(i) == matchingTab) {
								editorTabs.setSelectedIndex(i);
								break;
							}
						}
						activeEditor = matchingTab;
					}
					if (activeEditor != null) {
						activeEditor.setSchema(schemaName);
						scheduleSave();
					}
					metadataCache.set(schema);
					List<SchemaInfo> known = (activeWorkspace != null)
							? new ArrayList<>(activeWorkspace.loadedSchemas.values())
							: List.of(schema);
					completionProvider.refresh(known, schemaName);
					objectExplorer.populateTree(schema);
					// refreshConnectionIndicators (nao setConnectedState(schemaName)):
					// o card de conexao deve continuar mostrando o NOME DA CONEXAO
					// ("nureal-teste"), nao o esquema que acabou de ser aberto — bug
					// relatado pelo usuario com captura de tela (o nome "trocava" pro
					// esquema toda vez que ele selecionava um).
					refreshConnectionIndicators();
					updateWorkspaceContextBar();
					statusBar.setText(" Esquema " + schemaName + "  (" + schema.tables().size() + " tabelas)");
					if (onOpened != null) {
						onOpened.run();
					}
				} catch (Exception ex) {
					showError("Falha ao abrir o esquema", ex);
					statusBar.setText(" Erro ao abrir esquema");
				}
			}
		}.execute();
	}

	/**
	 * Se houver instrucoes de risco (DELETE/UPDATE sem WHERE, DDL), pede
	 * confirmacao listando-as. Retorna true para prosseguir; false para cancelar. O
	 * botao padrao e "Cancelar" (mais seguro).
	 */
	private boolean confirmRiskyStatements(List<String> statements) {
		StringBuilder sb = new StringBuilder();
		int count = 0;
		for (String sql : statements) {
			String reason = SqlRiskAnalyzer.riskReason(sql);
			if (reason != null) {
				count++;
				sb.append("• ").append(reason).append('\n').append("      ").append(snippet(sql)).append("\n\n");
			}
		}
		if (count == 0) {
			return true;
		}

		JTextArea area = new JTextArea("Atencao: " + count + " instrução(ões) de risco detectada(s):\n\n" + sb
				+ "Tem certeza de que deseja executar?");
		area.setEditable(false);
		area.setOpaque(false);
		area.setFont(UIManager.getFont("Label.font"));
		JScrollPane scroll = new JScrollPane(area);
		scroll.setPreferredSize(new Dimension(560, 240));
		scroll.setBorder(BorderFactory.createEmptyBorder());

		Object[] options = { "Executar mesmo assim", "Cancelar" };
		int opt = JOptionPane.showOptionDialog(this, scroll, "Confirmar execução de risco", JOptionPane.YES_NO_OPTION,
				JOptionPane.WARNING_MESSAGE, null, options, options[1]);
		return opt == 0;
	}

	/**
	 * Conexao de PRODUCAO: qualquer instrucao que altere dados, estrutura ou
	 * configuracao (ver {@link SqlRiskAnalyzer#isWrite}) pede confirmacao
	 * explicita, com "Cancelar" como padrao. Leituras passam direto.
	 */
	private boolean confirmProductionWrite(List<String> statements) {
		ConnectionProfile p = (activeWorkspace != null) ? activeWorkspace.profile : null;
		if (p == null || p.environment() != Environment.PRODUCTION) {
			return true;
		}
		StringBuilder sb = new StringBuilder();
		int count = 0;
		for (String sql : statements) {
			if (SqlRiskAnalyzer.isWrite(sql)) {
				count++;
				if (count <= 8) {
					sb.append("\u2022 ").append(snippet(sql)).append('\n');
				}
			}
		}
		if (count == 0) {
			return true;
		}
		if (count > 8) {
			sb.append("... e mais ").append(count - 8).append('\n');
		}
		JTextArea area = new JTextArea("Você esta conectado em PRODUÇÃO (" + p.name() + ").\n\n" + count
				+ " instrução(ões) vao alterar dados, estrutura ou configuração:\n\n" + sb
				+ "\nConfirma a execução em produção?");
		area.setEditable(false);
		area.setOpaque(false);
		area.setFont(UIManager.getFont("Label.font"));
		JScrollPane scroll = new JScrollPane(area);
		scroll.setPreferredSize(new Dimension(560, 220));
		scroll.setBorder(BorderFactory.createEmptyBorder());
		Object[] options = { "Executar em produção", "Cancelar" };
		int opt = JOptionPane.showOptionDialog(this, scroll, "Confirmar escrita em PRODUÇÃO",
				JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1]);
		return opt == 0;
	}

	/**
	 * Chamado por {@link #onRun} quando NAO ha conexao ativa: em vez de so
	 * avisar na barra de status (jeito antigo), pergunta se o usuario quer
	 * conectar e ja executar a instrucao — mostrando a BASE e o SCHEMA que
	 * serao usados (os da aba/workspace atual), pra deixar claro onde a
	 * instrucao vai rodar antes de disparar a conexao. Pedido explicito do
	 * usuario. Quando a aba atual NAO pertence a nenhum workspace com perfil
	 * conhecido (aba SCRATCH/"Sem conexao", que nunca teve uma base "certa"
	 * pra oferecer), abre um seletor com as conexoes salvas em vez de so
	 * avisar na barra de status (ver {@link #openConnectionPickerThenRun}) —
	 * pedido explicito do usuario ("ao executar abrir selecao de conexao").
	 */
	private void offerConnectThenRun() {
		Conexao ws = activeWorkspace;
		ConnectionProfile profile = (ws != null) ? ws.profile() : null;
		if (profile == null) {
			openConnectionPickerThenRun();
			return;
		}
		String schemaLabel = (profile.schema() != null && !profile.schema().isBlank())
				? profile.schema()
				: (ws.schema() != null ? ws.schema().name() : "(nenhum selecionado ainda)");
		String message = "Você não esta conectado no momento.\n\n"
				+ "Base:    " + profile.name() + "  (" + profile.host() + ")\n"
				+ "Schema:  " + schemaLabel
				+ "\n\nConectar agora e executar a instrução desta aba?";
		int opt = JOptionPane.showConfirmDialog(this, message, "Não conectado",
				JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
		if (opt == JOptionPane.YES_OPTION) {
			statusBar.setText(" Conectando a " + profile.name() + " para executar...");
			connectTo(profile, this::onRun);
		} else {
			statusBar.setText(" Execução cancelada: não conectado.");
		}
	}

	/**
	 * Seletor de conexoes salvas, aberto quando o usuario tenta executar um
	 * terminal que ainda nao pertence a nenhuma conexao (aba SCRATCH). O
	 * terminal atual continua na aba "Sem conexao" (nao existe hoje como
	 * "mover uma aba de workspace" sem duplicar); em vez disso, o SQL ja
	 * digitado e levado para uma aba NOVA, criada ja dentro da conexao
	 * escolhida, e executado la — o usuario nao perde o que escreveu nem
	 * precisa colar de novo.
	 */
	private void openConnectionPickerThenRun() {
		Conexao sourceWorkspace = activeWorkspace;
		SqlEditorPane sourceEditor = currentEditor();
		String sql = (sourceEditor != null) ? sourceEditor.currentSql() : "";

		ConnectionProfile selected = pickSavedConnection(
				"Esta aba ainda não esta conectada a nenhuma base. Escolha uma conexão:", "Conectar e executar");
		if (selected == null) {
			statusBar.setText(" Execução cancelada: não conectado.");
			return;
		}
		statusBar.setText(" Conectando a " + selected.name() + " para executar...");
		connectTo(selected, () -> {
			runNewTabWithSql(sql);
			// "Move" o terminal de origem pra conexao escolhida (nao so
			// copia): sem isto, o mesmo SQL ficava duplicado — uma copia na
			// aba nova da conexao escolhida, o original intacto ainda na
			// aba de origem. So remove a ORIGEM depois que o destino ja
			// existe e ja rodou.
			removeTerminalFrom(sourceWorkspace, sourceEditor);
		});
	}

	/**
	 * Dialogo de escolha entre as conexoes salvas ("Conectar"/"Nova conexao..."/
	 * "Cancelar") — compartilhado por {@link #openConnectionPickerThenRun}
	 * (executar sem conexao) e {@link #promptConnectionSelection} (nenhuma
	 * conexao aberta na IDE inteira). Devolve o perfil escolhido, ou
	 * {@code null} se cancelado OU se o usuario preferiu criar uma conexao
	 * nova agora (nesse caso {@code connectionsPanel.createNewConnection()}
	 * ja foi chamado — cabe ao chamador decidir o que fazer a seguir, ja que
	 * criar so SALVA o perfil, nao conecta).
	 */
	private ConnectionProfile pickSavedConnection(String message, String confirmLabel) {
		List<ConnectionProfile> profiles;
		try {
			profiles = connectionStore.load();
		} catch (Exception ex) {
			showError("Falha ao carregar conexões salvas", ex);
			return null;
		}
		if (profiles.isEmpty()) {
			int create = JOptionPane.showConfirmDialog(this,
					"Você ainda não tem nenhuma conexão salva.\n\nCriar uma agora?",
					"Nenhuma conexão salva", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (create == JOptionPane.YES_OPTION) {
				connectionsPanel.createNewConnection();
			}
			return null;
		}

		JList<ConnectionProfile> list = new JList<>(profiles.toArray(new ConnectionProfile[0]));
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setSelectedIndex(0);
		list.setCellRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean isSelected,
					boolean cellHasFocus) {
				super.getListCellRendererComponent(l, value, index, isSelected, cellHasFocus);
				if (value instanceof ConnectionProfile p) {
					setText(p.name() + "  —  " + p.user() + "@" + p.host());
				}
				return this;
			}
		});
		JScrollPane scroll = new JScrollPane(list);
		scroll.setPreferredSize(new Dimension(scaledPx(360), scaledPx(220)));

		JPanel panel = new JPanel(new BorderLayout(0, 8));
		panel.add(new JLabel(message), BorderLayout.NORTH);
		panel.add(scroll, BorderLayout.CENTER);

		// JOptionPane montado na mao (nao mais JOptionPane.showOptionDialog):
		// pra duplo-clique na lista poder confirmar sozinho (pedido explicito
		// do usuario — "queria poder dar dois cliques e entrar tambem"),
		// precisa de uma referencia ao proprio optionPane pra chamar
		// setValue(...) de dentro do listener da lista — o metodo estatico de
		// conveniencia nao devolve isso, so o RESULTADO depois do dialogo ja
		// fechado. optionPane.setValue(...) e exatamente o que os botoes
		// internos do JOptionPane chamam sozinhos ao clicar; setar na mao
		// fecha o dialogo do mesmo jeito, sem duplicar logica de abrir/fechar.
		Object[] options = { confirmLabel, "Nova conexão...", "Cancelar" };
		JOptionPane optionPane = new JOptionPane(panel, JOptionPane.QUESTION_MESSAGE, JOptionPane.YES_NO_CANCEL_OPTION,
				null, options, options[0]);
		JDialog dialog = optionPane.createDialog(this, "Selecionar conexão");
		list.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2 && list.getSelectedValue() != null) {
					optionPane.setValue(confirmLabel);
				}
			}
		});
		dialog.setVisible(true); // bloqueia ate o usuario escolher/fechar
		dialog.dispose();

		Object chosen = optionPane.getValue();
		if (confirmLabel.equals(chosen)) {
			return list.getSelectedValue();
		}
		if ("Nova conexão...".equals(chosen)) {
			connectionsPanel.createNewConnection();
		}
		return null;
	}

	/**
	 * Mostra o seletor de conexoes assim que a IDE nao tem NENHUMA conexao
	 * aberta (arranque, ou depois de fechar a ultima aba de conexao) —
	 * pedido explicito do usuario: "nao existe essa aba sem conexao, quando
	 * nao houver nenhuma conexao aberta abra uma caixa de selecao". A aba
	 * "Sem conexao" continua existindo so como estrutura INTERNA (varios
	 * caminhos do app dependem de sempre haver um workspace ativo — ver
	 * {@code Conexao} SCRATCH), mas nunca mais aparece na tira de abas de
	 * conexao a nao ser como ultimo recurso, se o usuario cancelar este
	 * seletor sem escolher nem criar nenhuma conexao (ver
	 * {@link #ensureScratchTabFallback}) — sem isso a tela ficaria vazia,
	 * sem nenhuma aba pra mostrar o editor.
	 */
	private void promptConnectionSelection() {
		ConnectionProfile selected = pickSavedConnection("Nenhuma conexão aberta. Escolha uma conexão para começar:",
				"Conectar");
		if (selected == null) {
			ensureScratchTabFallback();
			return;
		}
		connectTo(selected);
	}

	/** So mostra a aba "Sem conexao" na tira se, mesmo assim, continuar sem NENHUMA conexao de verdade (so a aba "+" sobrando) — ver {@link #promptConnectionSelection}. */
	private void ensureScratchTabFallback() {
		if (connectionTabs.getTabCount() <= 1) {
			Conexao scratch = workspaces.get(SCRATCH);
			if (scratch != null) {
				ensureConnectionTab(scratch);
			}
		}
	}

	/** Abre uma aba nova (na conexao ja ativa no momento) com o SQL informado e ja executa — ver {@link #openConnectionPickerThenRun}. */
	private void runNewTabWithSql(String sql) {
		addQueryTab(nextQueryTitle(), sql == null ? "" : sql);
		onRun();
	}

	/**
	 * Remove {@code target} da aba de terminais de {@code w} DIRETAMENTE, sem
	 * passar pelos campos "atalho" {@code editorTabs}/{@code plusTab} (que a
	 * essa altura ja apontam pra OUTRO workspace — ver
	 * {@link #openConnectionPickerThenRun}, unico chamador: {@code w} aqui e
	 * sempre a origem, "Sem conexao", enquanto o workspace ATIVO ja e o
	 * destino). Nunca remove a ULTIMA aba real do workspace (mesma regra de
	 * {@link #closeQueryTab}) — se {@code w} so tinha esta aba, ela fica
	 * (vazia) em vez de deixar o workspace sem nenhuma aba.
	 */
	private void removeTerminalFrom(Conexao w, SqlEditorPane target) {
		if (w == null || target == null || w.ownEditorTabs == null) {
			return;
		}
		JTabbedPane pane = w.ownEditorTabs;
		int idx = pane.indexOfComponent(target);
		if (idx < 0) {
			return;
		}
		int realCount = 0;
		for (int i = 0; i < pane.getTabCount(); i++) {
			if (pane.getComponentAt(i) != w.ownPlusTab) {
				realCount++;
			}
		}
		if (realCount <= 1) {
			return;
		}
		pane.removeTabAt(idx);
		cancelExecution(target);
		resultsController.forgetTab(target);
		closeTerminalConnection(target);
	}

	private void onRun() {
		if (!connectionManager().isConnected()) {
			offerConnectThenRun();
			return;
		}
		SqlEditorPane editor = currentEditor();
		if (editor == null) {
			return;
		}
		// Conexao com varios esquemas: cada aba PODE ter um esquema preferido
		// (ver SqlEditorPane#getSchema/#setSchema), usado so para resolver
		// nomes de tabela NAO qualificados escritos nela — nunca uma
		// EXIGENCIA para rodar. Pedido explicito do usuario: "nao deveria ter
		// limitacao para eu rodar conectado a um esquema... eu poderia ter
		// acesso a mais de um esquema e combinar tabelas em queries" — quem
		// decide cruzar esquemas e o proprio SQL (schema.tabela), a IDE nunca
		// bloqueia nem reescreve a instrucao esperando uma escolha antes.
		// So troca o catalogo da conexao (USE) quando a aba TEM um esquema
		// preferido diferente do que a conexao esta apontando agora — sem
		// isso, um "SELECT * FROM tabela" sem qualificar nesta aba resolveria
		// no esquema ERRADO; com a aba sem preferencia nenhuma, roda direto
		// no que a conexao ja estiver, sem perguntar nada.
		if (activeWorkspace != null && activeWorkspace.schemaList() != null) {
			String preferred = editor.getSchema();
			if (preferred != null && !preferred.isBlank() && !preferred.equals(currentActiveSchemaName())) {
				switchCatalogThenRun(preferred, editor);
				return;
			}
		}
		runStatements(editor);
	}

	/**
	 * "Explicar" — roda
	 * {@code EXPLAIN FORMAT=JSON} na PRIMEIRA instrucao da selecao/aba atual
	 * (nunca a executa de verdade) e mostra o plano navegavel em
	 * {@link ExplainDialog}. Deliberadamente NAO reproduz toda a logica de
	 * troca de esquema por aba de {@link #onRun} (ver
	 * {@link #switchCatalogThenRun}) — exige que a conexao ja esteja
	 * "apontando" pro esquema certo (normal, ja que se explica uma consulta
	 * que presumivelmente ja foi rodada nesta aba antes); escopo menor
	 * assumido conscientemente para nao duplicar ~60 linhas de reconciliacao
	 * de esquema so para este atalho.
	 */
	private void onExplain() {
		if (!connectionManager().isConnected()) {
			statusBar.setText(" Conecte-se a um servidor antes de explicar uma consulta.");
			return;
		}
		SqlEditorPane editor = currentEditor();
		if (editor == null) {
			return;
		}
		List<String> statements = SqlStatementSplitter.split(editor.currentSql(), activeScriptRules());
		if (statements.isEmpty() || statements.get(0).isBlank()) {
			statusBar.setText(" Escreva (ou selecione) uma consulta antes de explicar.");
			return;
		}
		if (statements.size() > 1) {
			statusBar.setText(" Várias instruções selecionadas — explicando só a primeira.");
		}
		String sql = statements.get(0).trim();
		if (sql.endsWith(";")) {
			sql = sql.substring(0, sql.length() - 1).trim();
		}
		Conexao ws = activeWorkspace != null ? activeWorkspace : null;
		if (ws == null) {
			return;
		}
		String explainSql = "EXPLAIN FORMAT=JSON " + sql;
		String finalSql = sql;
		statusBar.setText(" Gerando plano de execução...");
		objectExplorer.runQuery(ws, explainSql, rows -> {
			statusBar.setText(" Pronto.");
			if (rows.isEmpty() || rows.get(0).length == 0 || rows.get(0)[0] == null) {
				showError("EXPLAIN nao retornou plano", new Exception("Resposta vazia do servidor"));
				return;
			}
			ExplainDialog.open(this, finalSql, String.valueOf(rows.get(0)[0]));
		}, ex -> {
			statusBar.setText(" Falha ao gerar o plano de execução.");
			showError("Falha ao executar EXPLAIN", ex);
		});
	}

	/**
	 * Troca o "banco padrao" (USE) da conexao ativa para {@code schemaName} e
	 * roda a instrucao de {@code editor} em seguida — chamado por
	 * {@link #onRun} quando a aba tem um esquema PREFERIDO diferente do que
	 * a conexao esta apontando agora (ver o comentario em {@link #onRun}
	 * sobre isto ser preferencia, nunca exigencia). Reaproveita
	 * {@link Conexao#loadedSchemas} quando esse esquema ja foi carregado
	 * antes nesta conexao (caso comum: usuario ja abriu/rodou nele antes) —
	 * so troca o catalogo, sem round-trip de metadados; consulta o banco de
	 * verdade so na PRIMEIRA vez que este esquema e usado na sessao.
	 */
	private void switchCatalogThenRun(String schemaName, SqlEditorPane editor) {
		Conexao ws = activeWorkspace;
		SchemaInfo cached = (ws != null) ? ws.loadedSchemas.get(schemaName) : null;
		if (cached != null) {
			// Metadados ja em memoria: so atualiza a UI. O esquema da conexao
			// DESTE terminal e aplicado pela propria execucao (ver
			// TerminalSessions#acquire), na mesma thread, antes de enviar.
			applySwitchedSchemaThenRun(ws, cached, schemaName, editor);
			return;
		}
		statusBar.setText(" Carregando o esquema \"" + schemaName + "\" desta aba...");
		AppExecutors.QUERIES.execute(new SwingWorker<SchemaInfo, Void>() {
			@Override
			protected SchemaInfo doInBackground() throws Exception {
				// Metadados pela conexao principal (getConnection() testa e
				// renova se tiver caido); as consultas de catalogo ja filtram
				// pelo esquema, sem precisar trocar o esquema da sessao.
				return ws.mgr.dialect().loadSchema(ws.mgr.getConnection(), schemaName);
			}

			@Override
			protected void done() {
				try {
					applySwitchedSchemaThenRun(ws, get(), schemaName, editor);
				} catch (Exception ex) {
					showError("Falha ao carregar o esquema \"" + schemaName + "\"", ex);
					statusBar.setText(" Erro ao trocar de esquema");
				}
			}
		});
	}

	/** Aplica o esquema (ja carregado, do cache ou fresco) apos {@link #switchCatalogThenRun} e roda a instrucao — sempre na EDT. */
	private void applySwitchedSchemaThenRun(Conexao ws, SchemaInfo schema, String schemaName, SqlEditorPane editor) {
		if (ws != null) {
			ws.setSchema(schema);
		}
		metadataCache.set(schema);
		completionProvider.refresh(ws != null ? ws.loadedSchemas.values() : List.of(schema), schemaName);
		objectExplorer.populateTree(schema);
		// Ver comentario equivalente em #openSchema: mantem o nome da CONEXAO
		// no card, nao o esquema.
		refreshConnectionIndicators();
		updateWorkspaceContextBar();
		runStatements(editor);
	}

	/**
	 * Devolve ao pool a conexao dedicada de um terminal, se houver (fora da
	 * EDT: fechar pode ir ao servidor) — ver {@link TerminalSessions}.
	 */
	private void closeTerminalConnection(SqlEditorPane editor) {
		AppExecutors.QUERIES.execute(() -> terminalSessions.close(editor));
	}

	/**
	 * Esquema em que as instrucoes desta aba devem rodar: o preferido da aba
	 * ou, na falta dele, o esquema aberto agora. {@code null} = manter o que a
	 * conexao do terminal ja estiver usando.
	 */
	private String schemaForTerminal(SqlEditorPane editor) {
		String schemaName = editor.getSchema();
		if (schemaName == null || schemaName.isBlank()) {
			schemaName = currentActiveSchemaName();
		}
		return schemaName;
	}

	/** Regras de divisao de script do banco ativo (DELIMITER, $$, #...) — ver {@link SqlScriptRules}. */
	private SqlScriptRules activeScriptRules() {
		ConexaoAtivaPort mgr = connectionManager();
		return (mgr != null) ? mgr.dialect().scriptRules() : SqlScriptRules.DEFAULT;
	}

	/**
	 * Modo multi-esquema: se as instrucoes citam {@code outro_esquema.tabela}
	 * de um esquema acessivel que ainda nao foi carregado, carrega os
	 * metadados dele em segundo plano — a partir dai o autocomplete sugere
	 * tabelas e colunas desse esquema tambem, sem o usuario precisar abri-lo.
	 */
	private void preloadReferencedSchemas(List<String> statements) {
		Conexao ws = activeWorkspace;
		if (ws == null || ws.schemaList == null || ws.schemaList.isEmpty()) {
			return;
		}
		java.util.Map<String, String> byLower = new java.util.HashMap<>();
		for (String name : ws.schemaList) {
			byLower.put(name.toLowerCase(Locale.ROOT), name);
		}
		java.util.Set<String> wanted = new java.util.LinkedHashSet<>();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("[`\"]?([A-Za-z_][\\w$]*)[`\"]?\\s*\\.\\s*[`\"]?[A-Za-z_]")
				.matcher(String.join("\n", statements));
		while (m.find()) {
			String schema = byLower.get(m.group(1).toLowerCase(Locale.ROOT));
			if (schema != null && !ws.loadedSchemas.containsKey(schema)) {
				wanted.add(schema);
			}
		}
		if (wanted.isEmpty()) {
			return;
		}
		ConexaoAtivaPort mgr = ws.mgr;
		new SwingWorker<List<SchemaInfo>, Void>() {
			@Override
			protected List<SchemaInfo> doInBackground() throws Exception {
				List<SchemaInfo> loaded = new ArrayList<>();
				for (String name : wanted) {
					loaded.add(mgr.dialect().loadSchema(mgr.getConnection(), name));
				}
				return loaded;
			}

			@Override
			protected void done() {
				try {
					for (SchemaInfo info : get()) {
						ws.loadedSchemas.putIfAbsent(info.name(), info);
					}
					if (ws == activeWorkspace) {
						completionProvider.refresh(ws.loadedSchemas.values(), currentActiveSchemaName());
					}
				} catch (Exception ex) {
					AppLogger.fine("Não foi possível pre-carregar esquemas citados: " + ex.getMessage(), ex);
				}
			}
		}.execute();
	}

	/** Roda de fato as instrucoes SQL da aba {@code editor} — ver {@link #onRun}. */
	private void runStatements(SqlEditorPane editor) {
		final List<String> statements = statementsToRun(editor);
		if (statements == null) {
			return;
		}
		prepareForExecution(editor, statements);
		preloadReferencedSchemas(statements);
		// Tudo que depende da UI e resolvido aqui, na EDT; a thread de
		// execucao so recebe valores prontos.
		final ConexaoAtivaPort mgr = connectionManager();
		final String schema = schemaForTerminal(editor);
		final List<SqlExecutionEngine.ResultCursor> previousCursors = resultsController.detachCursors(editor);

		SwingWorker<List<QueryResult>, Void> worker = new SwingWorker<>() {
			/** Resultado ja produzido — para done() fechar os cursores se o cancelamento chegar no ultimo instante. */
			private volatile List<QueryResult> produced;

			@Override
			protected List<QueryResult> doInBackground() throws SQLException {
				TerminalExecution exec = terminalExecutions.get(editor);
				// acquire testa a conexao se ela ficou ociosa e, se o firewall
				// a derrubou, troca por uma nova e reaplica o esquema ANTES de
				// enviar a instrucao — reconexao invisivel para o usuario.
				java.util.function.IntConsumer onAttempt = attempt -> {
					if (attempt > 1) {
						SwingUtilities.invokeLater(() -> statusBar.setText(" Conexão perdida — reconectando (tentativa "
								+ attempt + " de " + ConnectionRetry.MAX_ATTEMPTS + ")..."));
					}
				};
				// acquire tambem espera a VEZ deste terminal (trava exclusiva):
				// uma execucao cancelada ainda terminando ou uma pagina sendo
				// lida nunca usam a conexao junto com esta.
				TerminalSessions.Lease lease;
				try {
					lease = terminalSessions.acquire(editor, mgr, schema, this::isCancelled, onAttempt);
				} catch (SQLException | RuntimeException ex) {
					// Sem conexao/cancelado: os cursores anteriores desta aba
					// ja foram tirados da tela — fecha mesmo assim.
					previousCursors.forEach(SqlExecutionEngine.ResultCursor::close);
					throw ex;
				}
				try {
					// Cursores da execucao anterior DESTA aba: fechados aqui, ja
					// com a vez do terminal e antes da instrucao nova (mesma
					// conexao; o fechamento espera uma pagina em leitura acabar).
					previousCursors.forEach(SqlExecutionEngine.ResultCursor::close);
					if (lease.reconnected() && exec != null) {
						exec.reconnected = true;
					}
					List<QueryResult> results = SqlExecutionEngine.executeStatements(lease.connection(), mgr.dialect(),
							statements, this::isCancelled, st -> {
								if (exec != null) {
									exec.statement = st;
								}
							}, () -> {
								if (exec != null) {
									exec.reconnected = true;
								}
								return terminalSessions.reconnect(editor, mgr, schema, this::isCancelled, onAttempt)
										.connection();
							}, lease.lock());
					produced = results;
					if (isCancelled()) {
						// Cancelada: done() ja rodou e descartou o resultado —
						// ninguem mais vai exibir/fechar estes cursores. Sem isto
						// cada execucao cancelada deixava Statement/ResultSet (e,
						// no PostgreSQL, uma transacao de leitura) abertos no
						// servidor para sempre.
						for (QueryResult r : results) {
							if (r.cursor() != null) {
								r.cursor().abandon("execução cancelada");
							}
						}
					}
					return results;
				} finally {
					terminalSessions.release(editor, lease.lock());
				}
			}

			@Override
			protected void done() {
				TerminalExecution exec = terminalExecutions.remove(editor);
				refreshRunButtonState();
				refreshExecutingOverlay();
				try {
					List<QueryResult> finished = get();
					lastRunFailed.put(editor, finished.stream().anyMatch(QueryResult::error));
					handleStatementResults(editor, statements, finished);
					if (exec != null && exec.reconnected) {
						// Discreto: a instrucao rodou normalmente; so registra
						// que a conexao tinha caido e foi renovada sozinha.
						statusBar.setText(" Pronto (a conexão havia caido e foi restabelecida automaticamente).");
					}
				} catch (CancellationException ce) {
					lastRunFailed.remove(editor);
					statusBar.setText(" Execução cancelada.");
					List<QueryResult> orphan = produced;
					if (orphan != null) {
						// Cancelado depois do resultado pronto: ninguem vai exibi-lo
						// (fechar e idempotente; fora da EDT, pode ir ao servidor).
						AppExecutors.QUERIES.execute(() -> orphan.stream().filter(r -> r.cursor() != null)
								.forEach(r -> r.cursor().abandon("execução cancelada")));
					}
				} catch (Exception ex) {
					lastRunFailed.put(editor, true);
					showError("Erro ao executar SQL", ex);
					statusBar.setText(" Erro na execução");
				} finally {
					updateWorkspaceContextBar(); // bolinha do script + "N rodando" na aba da conexao
				}
			}
		};
		terminalExecutions.put(editor, new TerminalExecution(worker));
		lastRunFailed.remove(editor);
		updateWorkspaceContextBar();
		refreshRunButtonState();
		refreshExecutingOverlay();
		AppExecutors.QUERIES.execute(worker);
	}

	/**
	 * Botao principal da barra: "Executar" (verde) normalmente; "Parar"
	 * (vermelho, cancela; Esc tambem) enquanto o terminal VISIVEL estiver
	 * rodando. Tambem reavalia a habilitacao de todas as acoes registradas.
	 */
	private void refreshRunButtonState() {
		if (runButton == null) {
			return;
		}
		boolean running = isCurrentRunning();
		boolean connected = activeWorkspace != null && activeWorkspace.mgr().isConnected();
		if (running) {
			runButton.setText("Parar");
			runButton.setIcon(Icons.get(IconType.STOP, 14, Color.WHITE));
			runButton.setBackground(STOP_COLOR);
			runButton.setToolTipText(actions.get("stop").tooltip());
			runButton.setEnabled(true);
		} else {
			runButton.setText("Executar");
			runButton.setIcon(Icons.get(IconType.RUN, 14, Color.WHITE));
			runButton.setBackground(ACCENT);
			runButton.setToolTipText(actions.get("run").tooltip() + " ou F5");
			runButton.setEnabled(connected);
		}
		if (runSplit != null) {
			runSplit.syncStyle();
		}
		actions.refreshEnabled();
	}

	/**
	 * A barra "Executando..." (ver {@code ResultsAreaController#showExecuting})
	 * e da area de RESULTADOS, compartilhada por todos os terminais — so faz
	 * sentido mostra-la quando o terminal ATUALMENTE VISIVEL e o que esta
	 * rodando algo, senao o usuario nao conseguiria nem OLHAR os resultados
	 * de um terminal ocioso so porque outro, em OUTRA aba, esta executando.
	 */
	private void refreshExecutingOverlay() {
		SqlEditorPane cur = currentEditor();
		resultsController.showExecuting(cur != null && terminalExecutions.containsKey(cur));
	}

	/**
	 * Cancela a execucao em andamento do terminal informado (Statement.cancel
	 * + SwingWorker), se houver — chamado pelo botao "Cancelar" da area de
	 * resultados (ver {@code ResultsAreaController#cancelExecution}), sempre
	 * para o terminal ATUALMENTE visivel (o unico cujo "Cancelar" o usuario
	 * consegue ver/clicar).
	 */
	public void cancelExecution(SqlEditorPane editor) {
		TerminalExecution exec = (editor != null) ? terminalExecutions.get(editor) : null;
		if (exec == null) {
			return;
		}
		Statement st = exec.statement;
		if (st != null) {
			// roda em outra thread: nao pode bloquear a EDT esperando o KILL QUERY
			AppExecutors.QUERIES.execute(() -> {
				try {
					st.cancel();
				} catch (SQLException | RuntimeException ignore) {
					// statement ja fechado / driver sem cancel: o worker abaixo ainda e cancelado
				}
			});
		}
		exec.worker.cancel(true);
	}

	/** Split + validacoes pre-execucao (data sem aspas, confirmacao de instrucoes arriscadas). {@code null} = nao deve executar. */
	private List<String> statementsToRun(SqlEditorPane editor) {
		List<String> statements = SqlStatementSplitter.split(editor.currentSql(), activeScriptRules());
		if (statements.isEmpty()) {
			return null;
		}
		String badDate = null;
		for (String stmt : statements) {
			badDate = UnquotedDateGuard.findUnquotedDate(stmt);
			if (badDate != null) {
				break;
			}
		}
		if (badDate != null) {
			JOptionPane.showMessageDialog(this,
					"Encontrei uma data sem aspas: \"" + badDate + "\".\n\n"
							+ "Sem aspas isso NÃO e uma data para o banco — e uma subtracao numérica "
							+ "(ex.: 2026 - 07 - 08 = 2011), que muda o resultado da consulta sem "
							+ "nenhum erro, e se repete do mesmo jeito se a instrução for rodada fora "
							+ "da IDE. Coloque a data entre aspas (ex.: '2026-07-08') e execute de novo.",
					"Data sem aspas", JOptionPane.ERROR_MESSAGE);
			statusBar.setText(" Execução bloqueada: data sem aspas (\"" + badDate + "\").");
			return null;
		}
		if (!confirmRiskyStatements(statements)) {
			statusBar.setText(" Execução cancelada.");
			return null;
		}
		if (!confirmProductionWrite(statements)) {
			statusBar.setText(" Execução cancelada (produção).");
			return null;
		}
		return statements;
	}

	/** Estado da UI ANTES de disparar o SwingWorker: fecha cursores antigos, reabre resultados, desabilita "Executar". */
	private void prepareForExecution(SqlEditorPane editor, List<String> statements) {
		if (activeWorkspace != null) {
			// Atividade de verdade: reseta a contagem de ociosidade do
			// keep-alive (ver pingKeepAlive) — acabou de rodar algo, nao
			// precisa de um SELECT 1 de teste tao cedo.
			activeWorkspace.setLastActivityMillis(System.currentTimeMillis());
		}
		// Cursores anteriores DESTA aba sao fechados pela propria execucao
		// (ver #runStatements); os das outras abas continuam paginando.
		if (resultsArea != null && !resultsArea.isVisible()) {
			toggleResults(); // reabre os resultados para mostrar o carregamento
		}
		// "Executar" desabilitado e a barra "Executando..." aparecem so
		// depois de registrar esta execucao em terminalExecutions (ver
		// #runStatements, chamador) — refreshRunButtonState/refreshExecutingOverlay
		// olham esse mapa, entao so refletem o terminal ATUAL, nunca todos.
		boolean usingSelection = editor.hasSelection();
		statusBar.setText(" Executando " + statements.size() + " instrucao(oes)"
				+ (usingSelection ? "  —  ATENÇÃO: rodando apenas a SELEÇÃO" : "") + "...");
	}

	/** Trata o resultado final (thread da UI, {@code SwingWorker#done}): guarda na aba, redesenha se ainda ativa, atualiza historico/arvore. */
	private void handleStatementResults(SqlEditorPane editor, List<String> statements, List<QueryResult> results) {
		// Resultado pertence a ABA que rodou (editor), nao a "aba
		// selecionada agora" — o usuario pode ter trocado de aba enquanto a
		// query rodava. So redesenha o painel de RESULTADOS se aquela aba
		// ainda for a selecionada; senao, so guarda (ver
		// showResultsForActiveEditor, chamado quando o usuario voltar pra ela).
		resultsController.rememberTab(editor, results);
		if (editor == currentEditor()) {
			resultsController.showResults(results);
		}
		if (ranStructuralDdl(statements)) {
			if (currentSchema() != null) {
				objectExplorer.refreshObjectTree(false);
			} else if (activeWorkspace != null && activeWorkspace.mgr.isConnected()) {
				// DDL rodou sem nenhum esquema aberto (ex.: CREATE DATABASE numa
				// conexao que ainda nao tinha nenhum) — recarrega a lista de
				// esquemas pra ele aparecer na arvore sem precisar reconectar.
				refreshSchemaList();
			}
		}
		logExecutionHistory(editor, results);
	}

	/**
	 * Recarrega a lista de esquemas da conexao ativa e reconstroi o seletor na
	 * arvore de objetos — usado depois de DDL estrutural (ex.: CREATE DATABASE)
	 * rodado sem nenhum esquema aberto ainda (ver {@link #handleStatementResults}).
	 */
	private void refreshSchemaList() {
		Conexao ws = activeWorkspace;
		if (ws == null || !ws.mgr.isConnected()) {
			return;
		}
		new SwingWorker<List<String>, Void>() {
			@Override
			protected List<String> doInBackground() throws Exception {
				return ws.mgr.dialect().listSchemas(ws.mgr.getConnection());
			}

			@Override
			protected void done() {
				try {
					List<String> schemas = get();
					ws.schemaList = schemas;
					if (ws == activeWorkspace && ws.schema == null) {
						objectExplorer.buildSchemaPicker(schemas);
					}
				} catch (Exception ex) {
					// silencioso: so a lista de esquemas na sidebar fica desatualizada
					// ate o proximo refresh manual ou reconexao — nao interrompe o
					// fluxo do usuario por causa disso.
				}
			}
		}.execute();
	}

	// ---------- Queries salvas (biblioteca gerenciada pelo app — ver SavedQueryStore) ----------

	/**
	 * Mantem o botao "Salvar" (e por extensao o Ctrl+S, que chama {@link #onSaveQuery()}
	 * de qualquer forma) desabilitado quando a aba atual nao tem SQL — sem
	 * conteudo nao ha o que salvar. Chamado sempre que a aba selecionada
	 * muda, o texto do editor muda, ou uma aba nova e criada (sempre vazia).
	 * Antes disto o botao ficava sempre clicavel e so avisava na barra de
	 * status ao clicar numa aba vazia, o que parecia (com razao) um "Salvar
	 * que nao funciona".
	 */
	private void updateSaveButtonState() {
		actions.refreshEnabled();
	}

	/**
	 * Salva a aba atual como query: se ela ja esta ligada a uma query salva
	 * (reaberta do painel, ou ja salva antes nesta sessao), SOBRESCREVE sem
	 * perguntar nada — se nao, pede so o titulo. Acionado pelo botao
	 * "Salvar" da barra, por Ctrl+S ou pelo menu de contexto da aba.
	 */
	private void onSaveQuery() {
		onSaveQuery(false);
	}

	/**
	 * Igual a {@link #onSaveQuery()}, com {@code forceNew}: quando {@code
	 * true}, ignora {@code editor.getSavedQueryId()} mesmo que a aba ja
	 * esteja ligada a uma query salva — sempre pede um titulo NOVO e cria
	 * uma copia separada, em vez de sobrescrever a original. Acionado por
	 * "Salvar como nova query..." no dropdown "Salvar ▾" da barra.
	 * A aba passa a apontar pra essa copia nova (ver
	 * {@code editor.setSavedQueryId}) — um proximo "Salvar" comum atualiza a
	 * COPIA, nao mais a query original.
	 */
	private void onSaveQuery(boolean forceNew) {
		SqlEditorPane editor = currentEditor();
		if (editor == null) {
			return;
		}
		String sql = editor.fullText();
		if (sql == null || sql.isBlank()) {
			statusBar.setText(" Nada para salvar: a aba esta vazia.");
			updateSaveButtonState();
			return;
		}
		try {
			String existingId = forceNew ? null : editor.getSavedQueryId();
			if (existingId != null) {
				savedQueryStore.updateSql(existingId, sql);
				statusBar.setText(" Query atualizada.");
			} else {
				int idx = editorTabs.indexOfComponent(editor);
				String suggested = (idx >= 0) ? editorTabs.getTitleAt(idx) : "";
				String title = JOptionPane.showInputDialog(this, "Nome da query:", suggested);
				if (title == null || title.trim().isEmpty()) {
					return;
				}
				SavedQueryStore.Query created = savedQueryStore.create(title.trim(), sql, currentConnectionLabel());
				editor.setSavedQueryId(created.id());
				statusBar.setText(" Query salva: " + title.trim());
			}
			if (savedQueriesPanel != null) {
				savedQueriesPanel.reload();
			}
		} catch (IOException ex) {
			showError("Falha ao salvar a query", ex);
		}
	}

	/**
	 * Abre uma query salva (duplo-clique no painel "Queries salvas") numa
	 * aba NOVA, ja ligada ao id dela — salvar de novo sobrescreve direto.
	 */
	private void openSavedQuery(SavedQueryStore.Query query) {
		if (!addQueryTab(query.title(), query.sql())) {
			return;
		}
		SqlEditorPane editor = currentEditor();
		if (editor != null) {
			editor.setSavedQueryId(query.id());
		}
		statusBar.setText(" Query aberta: " + query.title());
		// Fecha o popup "Salvas" (ver #showSavedQueriesPopup) — mesmo padrao
		// dos outros popups de navegacao: a acao ja foi feita.
		closeNavIfFloating();
	}

	/** Nome da conexao ativa, ou {@code null} no workspace "sem conexao" (SCRATCH). */
	private String currentConnectionLabel() {
		return (activeWorkspace != null && activeWorkspace.profile != null) ? activeWorkspace.profile.name() : null;
	}

	// ---------- Historico de execucoes (log automatico — ver ExecutionHistoryStore) ----------





	/**
	 * Tamanho PADRAO de TODOS os popups de navegacao ancorados no rail
	 * (Objetos/SQLs/Favoritos/Historico) — MESMO calculo pros 4, nao mais
	 * um numero solto por painel (Objetos 320x480, SQLs 280x360, Favoritos/
	 * Historico 340x420, cada um historicamente ajustado sem nenhum
	 * criterio em comum) — pedido explicito do usuario: "padronize o
	 * tamanho de todas as janelas de navegacao como objetos, sqls,
	 * historico etc". Responsivo ao tamanho da JANELA (nao fixo): um
	 * schema/lista grande de qualquer um desses paineis se beneficia do
	 * mesmo espaco generoso, e a MESMA janela redimensionada precisa dar o
	 * mesmo espaco pra qualquer um deles, nao só pro que por acaso ganhou o
	 * numero maior no passado. {@code Conexoes} (ver
	 * {@link #showConnectionsPopup}) fica DE FORA de proposito — o dela
	 * imita a largura do proprio card de conexao (pedido explicito
	 * anterior, documentado la), um caso visual diferente, nao
	 * "esquecido". Continua sendo so o PADRAO: o usuario ainda pode
	 * arrastar o grip (ver {@code AnchoredPopup#buildResizeGrip}) pra
	 * qualquer tamanho, lembrado por popup pelo resto da sessao.
	 */
	private Dimension defaultNavPopupSize() {
		int width = Math.min(scaledPx(440), Math.max(scaledPx(320), getWidth() * 3 / 10));
		int height = Math.min(scaledPx(680), Math.max(scaledPx(480), getHeight() * 7 / 10));
		return new Dimension(width, height);
	}


	/**
	 * Reabre uma execucao do historico (duplo-clique/"Abrir em nova aba" no
	 * painel Historico) numa aba NOVA, ja marcada com o esquema em que rodou
	 * (se algum) — assim, ao clicar Executar de novo, cai direto no mesmo
	 * esquema sem precisar escolher de novo.
	 */
	private void openHistoryEntry(ExecutionHistoryStore.Entry entry) {
		if (!addQueryTab(historyTabTitle(entry.sql()), entry.sql())) {
			return;
		}
		SqlEditorPane editor = currentEditor();
		if (editor != null && entry.schema() != null) {
			editor.setSchema(entry.schema());
			scheduleSave();
		}
		statusBar.setText(" Execução reaberta do histórico.");
		// Escolher um item fecha o painel se ele estiver flutuante — a acao
		// ja foi feita; acoplado ou em janela, ele continua aberto.
		closeNavIfFloating();
	}

	/**
	 * Titulo da aba reaberta do Historico — ANTES sempre o literal
	 * "Historico", entao reabrir 2+ execucoes ao mesmo tempo dava abas
	 * IDENTICAS na barra, sem nenhum jeito de saber qual e qual sem clicar em
	 * cada uma (revisao de UX, a partir de um screenshot mostrando exatamente
	 * isso). Mesma receita ja usada para "SELECT nome_da_tabela" ao abrir uma
	 * tabela pelo Object Browser (ver {@code ObjectExplorerController#generateSelect}):
	 * 1a "linha" do SQL, achatada e truncada, com sufixo numerico (via
	 * {@link #titleExists}) se o mesmo SQL for reaberto mais de uma vez.
	 */
	private String historyTabTitle(String sql) {
		String flat = (sql == null) ? "" : sql.replaceAll("\\s+", " ").trim();
		if (flat.isEmpty()) {
			return "Histórico";
		}
		int maxLen = 28;
		String baseTitle = flat.length() > maxLen ? flat.substring(0, maxLen - 1) + "…" : flat;
		String title = baseTitle;
		int n = 1;
		while (titleExists(title)) {
			title = baseTitle + " " + (++n);
		}
		return title;
	}

	/**
	 * Registra no historico cada instrucao ja executada (sucesso ou erro) —
	 * chamado no fim de {@link #runStatements}, uma entrada por resultado
	 * (a lista de resultados pode ser menor que a de instrucoes se a
	 * execucao parou num erro ou foi cancelada no meio). Falha silenciosa
	 * (so loga um aviso) — nunca deve interromper a execucao de verdade por
	 * causa do log de historico.
	 */
	private void logExecutionHistory(SqlEditorPane editor, List<QueryResult> results) {
		if (results == null || results.isEmpty()) {
			return;
		}
		String connectionName = currentConnectionLabel();
		String schema = editor != null ? editor.getSchema() : null;
		List<ExecutionHistoryStore.NewEntry> entries = new ArrayList<>();
		for (QueryResult r : results) {
			entries.add(new ExecutionHistoryStore.NewEntry(r.sql(), connectionName, schema, r.execMs(), !r.error(),
					r.message()));
		}
		// Disco fora da EDT, uma gravacao por lote; a lista volta pronta para o painel.
		AppExecutors.LOCAL_IO.execute(() -> {
			try {
				List<ExecutionHistoryStore.Entry> all = historyStore.appendAll(entries);
				SwingUtilities.invokeLater(() -> {
					if (historyPanel != null) {
						historyPanel.showEntries(all);
					}
				});
			} catch (IOException ex) {
				AppLogger.warning("Falha ao gravar histórico de execução", ex);
			}
		});
	}

	/**
	 * Verdadeiro se alguma das instrucoes do lote era DDL estrutural — caso
	 * em que o navegador de objetos precisa ser recarregado.
	 * <p>
	 * Varre {@code statements} INTEIRO, nao mais pareado por indice com
	 * {@code results}: {@link SqlExecutionEngine#executeStatements} junta
	 * TODAS as instrucoes sem ResultSet (INSERT/UPDATE/DELETE/DDL) numa
	 * UNICA entrada "Comandos (N)" no FINAL de {@code results} — assim que
	 * o lote tem mais de uma instrucao sem SELECT, {@code results} fica bem
	 * menor que {@code statements} e o INDICE de uma delas para de bater
	 * com o indice do resultado combinado. Um lote como "UPDATE a; UPDATE
	 * b; CREATE TABLE c" (3 instrucoes, 1 resultado combinado) so
	 * verificava {@code statements.get(0)} (o UPDATE, nao DDL) e nunca
	 * chegava a olhar o CREATE TABLE — bug relatado pelo usuario: "ao
	 * executar qualquer instrucao DDL EM QUALQUER MOMENTO [do script], a
	 * lista de objetos deve ser atualizada" (so funcionava por coincidencia
	 * quando a DDL calhava de estar bem no INICIO do lote). Custo aceito:
	 * uma DDL que existia no texto mas falhou ANTES de rodar (erro numa
	 * instrucao anterior interrompe o lote) ainda pode disparar um refresh
	 * — inofensivo (so recarrega metadados iguais aos de antes), bem mais
	 * barato que o oposto (deixar o navegador desatualizado de verdade).
	 */
	private static boolean ranStructuralDdl(List<String> statements) {
		for (String sql : statements) {
			if (SqlRiskAnalyzer.isStructuralChange(sql)) {
				return true;
			}
		}
		return false;
	}

	/** Fecha cursores abertos e as conexoes JDBC de TODOS os workspaces (ao fechar a janela). */
	private void closeAllConnections() {
		resultsController.closeOpenCursors();
		for (Conexao w : workspaces.values()) {
			w.mgr.close();
		}
	}

	public File chooseSaveFile(String defaultName) {
		JFileChooser fc = new JFileChooser();
		fc.setDialogTitle("Salvar como Excel");
		fc.setSelectedFile(new File(defaultName + ".xlsx"));
		fc.setFileFilter(new FileNameExtensionFilter("Planilha Excel (*.xlsx)", "xlsx"));
		if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
			return null;
		}
		File file = fc.getSelectedFile();
		if (!file.getName().toLowerCase().endsWith(".xlsx")) {
			file = new File(file.getParentFile(), file.getName() + ".xlsx");
		}
		return file;
	}

	public void doExport(List<ExcelExporter.TableSheet> sheets, File file) {
		statusBar.setText(" Exportando para " + file.getName() + "...");
		new SwingWorker<Void, Void>() {
			@Override
			protected Void doInBackground() throws Exception {
				ExcelExporter.export(sheets, file);
				return null;
			}

			@Override
			protected void done() {
				try {
					get();
					statusBar.setText(" Exportado: " + file.getAbsolutePath());
					askToOpen(file);
				} catch (Exception ex) {
					showError("Falha ao exportar", ex);
					statusBar.setText(" Erro ao exportar");
				}
			}
		}.execute();
	}

	/** Apos exportar, pergunta se deseja abrir o arquivo no aplicativo padrao. */
	private void askToOpen(File file) {
		int opt = JOptionPane.showConfirmDialog(this,
				"Exportação concluída:\n" + file.getName() + "\n\nDeseja abrir o arquivo agora?", "Exportar para Excel",
				JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
		if (opt != JOptionPane.YES_OPTION) {
			return;
		}
		if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
			statusBar.setText(" Abertura automática não suportada neste sistema.");
			return;
		}
		try {
			Desktop.getDesktop().open(file);
		} catch (Exception ex) {
			showError("Não foi possível abrir o arquivo", ex);
		}
	}

	// ---------- Auxiliares ----------

	private static String snippet(String sql) {
		String oneLine = sql.replaceAll("\\s+", " ").trim();
		return oneLine.length() > 80 ? oneLine.substring(0, 80) + "..." : oneLine;
	}

	/**
	 * Tooltip com o SQL exato executado (para conferir se o WHERE foi incluido).
	 */
	public static String sqlTooltip(String sql) {
		String body = sql.length() > 2000 ? sql.substring(0, 2000) + "..." : sql;
		String esc = body.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
		return "<html><b>SQL executado:</b><br>" + esc + "</html>";
	}

	/**
	 * Mostra o erro num JTextArea (nao editavel, mas SELECIONAVEL/copiavel
	 * com Ctrl+C — ao contrario da String simples que
	 * {@code JOptionPane.showMessageDialog} renderia como um JLabel comum),
	 * mesmo padrao ja usado em {@link #confirmRiskyStatements}: mensagem de
	 * erro e exatamente o tipo de texto que da vontade de copiar (pesquisar,
	 * colar num chamado de suporte etc.).
	 */
	public void showError(String title, Exception ex) {
		AppLogger.warning(title, ex);
		Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
		String message = (cause.getMessage() != null) ? cause.getMessage() : cause.toString();
		JTextArea area = new JTextArea(message);
		area.setEditable(false);
		area.setOpaque(false);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		area.setFont(UIManager.getFont("Label.font"));
		JScrollPane scroll = new JScrollPane(area);
		scroll.setPreferredSize(new Dimension(480, 160));
		scroll.setBorder(BorderFactory.createEmptyBorder());
		JOptionPane.showMessageDialog(this, scroll, title, JOptionPane.ERROR_MESSAGE);
	}

}
