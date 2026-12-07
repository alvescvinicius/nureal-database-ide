package com.nureal.ide.objetos;

import com.nureal.ide.compartilhado.ui.Avisos;

import com.nureal.ide.compartilhado.concorrencia.Tarefas;

import com.nureal.ide.compartilhado.ui.SelectableLabel;
import com.nureal.ide.editor.SqlEditorPane;
import com.nureal.ide.ferramentas.administracao.EventsReplicationDialog;
import com.nureal.ide.ferramentas.administracao.ProcessListDialog;
import com.nureal.ide.ferramentas.administracao.ServerStatusDialog;
import com.nureal.ide.ferramentas.administracao.UserManagementDialog;
import com.nureal.ide.janela.Conexao;
import com.nureal.ide.janela.MainWindow;
import com.nureal.ide.objetos.diagramaer.ErDiagramWindow;
import com.nureal.ide.resultados.grade.GridClipboard;
import com.nureal.ide.resultados.grade.ResultGrid;
import com.nureal.ide.resultados.grade.ResultTableModel;
import com.nureal.ide.compartilhado.designsystem.IconType;
import com.nureal.ide.compartilhado.designsystem.Buttons;
import com.nureal.ide.compartilhado.designsystem.Typography;
import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.designsystem.Spacing;
import com.nureal.ide.compartilhado.designsystem.Density;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Vector;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

import com.nureal.ide.compartilhado.log.AppLogger;
import com.nureal.ide.dialeto.AdminCapability;
import com.nureal.ide.dialeto.DatabaseDialect;
import com.nureal.ide.dialeto.ReplicationCapability;
import com.nureal.ide.dialeto.SecurityCapability;
import com.nureal.ide.objetos.metadados.ColumnDetail;
import com.nureal.ide.objetos.metadados.ColumnInfo;
import com.nureal.ide.objetos.metadados.DbUserInfo;
import com.nureal.ide.objetos.metadados.ForeignKeyInfo;
import com.nureal.ide.objetos.metadados.IndexInfo;
import com.nureal.ide.objetos.metadados.SchemaForeignKey;
import com.nureal.ide.objetos.metadados.SchemaInfo;
import com.nureal.ide.objetos.metadados.TableDetails;
import com.nureal.ide.objetos.metadados.TableInfo;
import com.nureal.ide.compartilhado.sql.SqlTypeKind;
import com.nureal.ide.compartilhado.sql.TableAliasGenerator;
import com.nureal.ide.compartilhado.designsystem.NSearchField;

/**
 * Explorador de objetos do banco: arvore de tabelas/views/procedures/
 * functions/triggers, filtro, menus de contexto, DDL (criar/alterar/dropar
 * tabela/view/trigger/routine/schema), import CSV, manutencao de tabela,
 * gerar SELECT/JOIN e a tela de propriedades/metadados de um objeto.
 * <p>
 * Extraido do {@link MainWindow} (que tinha crescido para ~6800 linhas) para
 * reduzir o tamanho do arquivo e isolar esta responsabilidade — ver pedido do
 * usuario de dividir arquivos grandes demais. Mantem uma referencia de volta
 * pro {@code owner} (mesmo padrao de {@link Conexao} guardar seu proprio
 * estado) para reusar conexao ativa, schema atual, barra de status etc., sem
 * duplicar nenhum desses campos.
 */
public final class ObjectExplorerController {

	private final MainWindow owner;

	private JTree objectTree;
	private NSearchField objectSearch;
	private JComponent objectBrowserPanel;

	/**
	 * Historico de objetos abertos a partir do editor SQL (CTRL+Clique ou
	 * F12), do mais antigo (fundo da pilha) ao mais recente (topo). ALT+Seta-
	 * esquerda ({@link #navigateBack}) volta um passo nesta pilha, reabrindo
	 * a tela de propriedades do objeto anterior — nao rastreia nada aberto
	 * via duplo-clique na arvore, so o que veio do editor mesmo.
	 */
	private final java.util.Deque<ObjNode> objectNavHistory = new java.util.ArrayDeque<>();

	private final ObjectDataTransfer dataTransfer;
	private final ObjectDdlActions ddlActions;

	public ObjectExplorerController(MainWindow owner) {
		this.owner = owner;
		this.dataTransfer = new ObjectDataTransfer(owner);
		this.ddlActions = new ObjectDdlActions(owner, this);
	}

	// ---------- Construcao do painel ----------

	public JComponent buildObjectBrowser() {
		objectTree = new JTree(new DefaultTreeModel(new DefaultMutableTreeNode("Sem conexão"))) {
			private static final long serialVersionUID = 1L;

			/**
			 * Nome COMPLETO do no sob o mouse — pedido explicito do usuario
			 * apos ver nomes de tabela truncados com "..." no popup de
			 * Objetos, sem conseguir ler o resto ("precisa melhorar a
			 * visualizacao"). Complementa (nao substitui) o redimensionamento
			 * manual do popup (ver {@code MainWindow.AnchoredPopup#buildResizeGrip}):
			 * mesmo popup largo o bastante na maioria das vezes, um nome
			 * MUITO comprido ainda pode truncar — o tooltip sempre resolve,
			 * sem depender do usuario lembrar de arrastar o grip.
			 */
			@Override
			public String getToolTipText(MouseEvent e) {
				if (e == null) {
					return null;
				}
				TreePath path = getPathForLocation(e.getX(), e.getY());
				if (path == null) {
					return null;
				}
				Object last = path.getLastPathComponent();
				if (last instanceof DefaultMutableTreeNode node && node.getUserObject() instanceof ObjNode obj) {
					return obj.display();
				}
				return String.valueOf(last);
			}
		};
		javax.swing.ToolTipManager.sharedInstance().registerComponent(objectTree);
		objectTree.setRootVisible(true);
		objectTree.setShowsRootHandles(false);
		// Colunas sob demanda: cada tabela nasce com um filho provisorio,
		// trocado pelas colunas (ja em memoria) so quando e expandida.
		objectTree.addTreeWillExpandListener(new javax.swing.event.TreeWillExpandListener() {
			@Override
			public void treeWillExpand(javax.swing.event.TreeExpansionEvent event) {
				materializeColumns((DefaultMutableTreeNode) event.getPath().getLastPathComponent());
			}

			@Override
			public void treeWillCollapse(javax.swing.event.TreeExpansionEvent event) {
				// nada a fazer
			}
		});
		objectTree.putClientProperty("JTree.paintSelection", false);
		// JTree reserva altura para 20 linhas "fantasma" por padrao
		// (Scrollable#getPreferredScrollableViewportSize), MESMO com poucos
		// nos reais — igual ao bug ja corrigido em ConnectionsPanel/
		// SavedQueriesPanel/HistoryPanel (la era JList, aqui e JTree, mesma
		// causa) — achado na revisao de UX: um schema pequeno (poucas
		// tabelas/views/procedures) deixava uma caixa cinza vazia enorme
		// entre a arvore e o proximo grupo (WORKSPACE) da barra lateral.
		objectTree.setVisibleRowCount(12);
		objectTree.setRowHeight(owner.scaledPx(owner.resultRowHeightBasePx()));
		// Altura de linha fixa + largeModel: o JTree passa a usar o
		// FixedHeightLayoutCache, que so mede (chama o renderer) as linhas
		// VISIVEIS. Sem isto, trocar de aba de conexao remontava a arvore e
		// media TODAS as tabelas do esquema expandido na thread da interface
		// — milhares de chamadas ao renderer a cada troca em esquemas grandes.
		objectTree.setLargeModel(true);
		objectTree.setBorder(BorderFactory.createEmptyBorder(Spacing.XS, Spacing.SM, Spacing.XS, Spacing.XS));
		objectTree.setCellRenderer(new ObjectTreeCellRenderer());
		TreeHoverTracker.installOnTree(objectTree);
		objectTree.setToggleClickCount(0);
		objectTree.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2) {
					handleObjectTreeDoubleClick(e);
				}
			}

			@Override
			public void mousePressed(MouseEvent e) {
				maybeShowObjectContextMenu(e);
			}

			@Override
			public void mouseReleased(MouseEvent e) {
				maybeShowObjectContextMenu(e);
			}
		});
		objectTree.getInputMap(JComponent.WHEN_FOCUSED).put(
				KeyStroke.getKeyStroke(KeyEvent.VK_C, InputEvent.CTRL_DOWN_MASK), "copy-object-name");
		objectTree.getActionMap().put("copy-object-name", new AbstractAction() {
			private static final long serialVersionUID = 1L;

			@Override
			public void actionPerformed(ActionEvent e) {
				copySelectedObjectNames();
			}
		});

		JScrollPane sp = new JScrollPane(objectTree);
		sp.setBorder(BorderFactory.createEmptyBorder());

		objectSearch = new NSearchField("Buscar objeto...");
		objectSearch.setEnabled(false);
		// Debounce: reconstruir a arvore a cada tecla travava a digitacao em
		// esquemas grandes; espera uma pausa curta na digitacao.
		javax.swing.Timer filterDebounce = new javax.swing.Timer(150, e -> applyObjectFilter());
		filterDebounce.setRepeats(false);
		objectSearch.onTextChange(filterDebounce::restart);

		// SWAP (setas de troca): a acao e trocar de esquema — a seta "<" de
		// antes parecia "voltar"/"recolher". Unico ponto de troca na tela (alem
		// do menu de contexto): a copia na ponta da linha do schema saiu.
		JButton switchSchemaButton = Buttons.iconButton(IconType.SWAP, 13, () -> GridTheme.MUTED_TEXT);
		switchSchemaButton.setToolTipText("Trocar esquema (lista rápida com busca)");
		switchSchemaButton.addActionListener(e -> showSchemaQuickSwitch(switchSchemaButton));

		JButton refreshObjectsButton = Buttons.iconButton(IconType.REFRESH, 13, () -> GridTheme.MUTED_TEXT);
		refreshObjectsButton.setToolTipText("Atualizar objetos (Ctrl+R)");
		refreshObjectsButton.addActionListener(e -> refreshObjectTree(true));

		JButton createSchemaButton = Buttons.iconButton(IconType.NEW, 13, () -> GridTheme.MUTED_TEXT);
		createSchemaButton.setToolTipText("Criar esquema...");
		createSchemaButton.addActionListener(e -> createSchema());

		JPanel headerIcons = new JPanel(new FlowLayout(FlowLayout.LEFT, Spacing.XS, 0));
		headerIcons.setOpaque(false);
		headerIcons.add(switchSchemaButton);
		headerIcons.add(refreshObjectsButton);
		headerIcons.add(createSchemaButton);

		// Busca + icones NA MESMA LINHA. BorderLayout (nao FlowLayout):
		// objectSearch no CENTER encolhe pra abrir espaco pros icones (EAST,
		// largura fixa) em vez de empurrar a linha mais larga que a coluna.
		JPanel searchRow = new JPanel(new BorderLayout(Spacing.SM, 0));
		searchRow.setOpaque(false);
		searchRow.add(objectSearch, BorderLayout.CENTER);
		searchRow.add(headerIcons, BorderLayout.EAST);
		// Linha fina embaixo separa as ferramentas do conteudo da arvore.
		objectSearchRow = searchRow;
		objectSearchRowLine = new javax.swing.border.AbstractBorder() {
			private static final long serialVersionUID = 1L;

			@Override
			public void paintBorder(java.awt.Component c, java.awt.Graphics g, int x, int y, int w, int h) {
				g.setColor(GridTheme.HEADER_BORDER);
				g.fillRect(x, y + h - 1, w, 1);
			}

			@Override
			public java.awt.Insets getBorderInsets(java.awt.Component c) {
				return new java.awt.Insets(0, 0, 1, 0);
			}
		};
		applySearchRowPadding();

		// Busca e acoes do esquema (trocar, atualizar, criar) ficam DENTRO do
		// quadro do esquema, junto da arvore — pedido do usuario: separa
		// melhor essas acoes das opcoes do painel (acoplar/flutuar/fechar).
		JPanel schemaFrame = new SchemaFrame();
		schemaFrame.add(searchRow, BorderLayout.NORTH);
		schemaFrame.add(sp, BorderLayout.CENTER);
		sp.setOpaque(false);
		sp.getViewport().setOpaque(false);
		objectTree.setOpaque(false);

		JPanel panel = new JPanel(new BorderLayout());
		panel.setBorder(BorderFactory.createEmptyBorder(Spacing.SM, Spacing.SM, Spacing.SM, Spacing.SM));
		panel.add(schemaFrame, BorderLayout.CENTER);
		objectBrowserPanel = panel;
		return panel;
	}

	/**
	 * Quadro arredondado do esquema: fundo da arvore (acompanha o tema) e
	 * borda fina, contendo a linha de busca/acoes e a arvore de objetos.
	 */
	private static final class SchemaFrame extends JPanel {
		private static final long serialVersionUID = 1L;
		private static final int ARC = 8;

		SchemaFrame() {
			super(new BorderLayout());
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(1, 1, 1, 1));
		}

		@Override
		protected void paintComponent(java.awt.Graphics g) {
			java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
			try {
				g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
						java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
				java.awt.Color bg = javax.swing.UIManager.getColor("Tree.background");
				g2.setColor(bg != null ? bg : getBackground());
				g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
				g2.setColor(GridTheme.HEADER_BORDER);
				g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
			} finally {
				g2.dispose();
			}
		}
	}

	/** Mostra a raiz como texto simples (sem conexao/sem schema) e desabilita a busca — ver {@code MainWindow#activateWorkspace}. */
	public void showDisconnected(String label) {
		objectSearch.setEnabled(false);
		objectTree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode(label)));
	}

	/** Reaplica a altura de linha derivada do zoom/modo compacto (ver {@code MainWindow#refreshDynamicSizing}). */
	public void setRowHeight(int px) {
		if (objectTree != null) {
			objectTree.setRowHeight(px);
		}
	}

	/** Reaplica o padding derivado do modo compacto (ver {@code MainWindow#applyDensityToPanels}). */
	public void applyDensityBorder(int outer) {
		if (objectBrowserPanel != null) {
			objectBrowserPanel.setBorder(BorderFactory.createEmptyBorder(outer, outer, outer, outer));
		}
		applySearchRowPadding();
	}

	/** Linha de busca/acoes do esquema: respiro menor no modo compacto (ver {@link Density}). */
	private void applySearchRowPadding() {
		if (objectSearchRow == null) {
			return;
		}
		int pad = Density.pick(Spacing.SM, Spacing.XS);
		objectSearchRow.setBorder(BorderFactory.createCompoundBorder(objectSearchRowLine,
				BorderFactory.createEmptyBorder(pad, pad, pad, pad)));
	}

	private JPanel objectSearchRow;
	private javax.swing.border.Border objectSearchRowLine;

	// ---------- Populacao / filtro da arvore ----------

	public void populateTree(SchemaInfo schema) {
		owner.setCurrentSchema(schema);
		objectSearch.setEnabled(true);
		rebuildTree(objectSearch.getText());
	}

	private void applyObjectFilter() {
		SchemaInfo schema = owner.currentSchema();
		if (schema == null) {
			return;
		}
		String normalized = normalizeFilter(objectSearch.getText());
		if (schema == lastFilteredSchema && normalized.equals(lastAppliedFilter)) {
			return; // so espaco/caixa mudou: a arvore ja mostra exatamente isto
		}
		rebuildTree(objectSearch.getText());
	}

	private static String normalizeFilter(String filter) {
		return filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
	}

	// ---------- Indice de busca ----------
	// Nomes (e colunas) em minusculas calculados UMA vez por esquema, nao a
	// cada tecla: o filtro varria todas as tabelas e todas as colunas de cada
	// uma, criando uma String nova (toLowerCase) por nome a cada letra
	// digitada — em esquemas com milhares de tabelas a digitacao engasgava.

	private SchemaInfo searchIndexSchema;
	private final Map<TableInfo, String> lowerTableNames = new java.util.IdentityHashMap<>();
	/** Nomes das colunas de cada tabela, em minusculas, separados por quebra de linha (nunca aparece no filtro). */
	private final Map<TableInfo, String> lowerColumnNames = new java.util.IdentityHashMap<>();
	private final Map<String, String> lowerRoutineNames = new java.util.HashMap<>();
	/** Esquema/filtro que a arvore mostra agora — ver {@link #applyObjectFilter}. */
	private SchemaInfo lastFilteredSchema;
	private String lastAppliedFilter;

	private void ensureSearchIndex(SchemaInfo schema) {
		if (schema != searchIndexSchema) {
			searchIndexSchema = schema;
			lowerTableNames.clear();
			lowerColumnNames.clear();
			lowerRoutineNames.clear();
		}
	}

	private boolean tableMatches(TableInfo t, String f) {
		String name = lowerTableNames.computeIfAbsent(t, k -> k.name().toLowerCase(Locale.ROOT));
		if (name.contains(f)) {
			return true;
		}
		String columns = lowerColumnNames.computeIfAbsent(t, k -> {
			StringBuilder sb = new StringBuilder();
			for (ColumnInfo c : k.columns()) {
				sb.append(c.name().toLowerCase(Locale.ROOT)).append('\n');
			}
			return sb.toString();
		});
		return columns.contains(f);
	}

	private boolean nameMatches(String name, String f) {
		return lowerRoutineNames.computeIfAbsent(name, k -> k.toLowerCase(Locale.ROOT)).contains(f);
	}

	/** Foca o campo "Buscar objeto..." (ver {@code MainWindow#focusObjectSearch}, atalho Ctrl+K). */
	public void focusSearch() {
		objectSearch.requestFocusInWindow();
		objectSearch.selectAll();
	}

	/**
	 * Recarrega os metadados do esquema atual (tabelas, views, procedures,
	 * functions, triggers) sem mudar a conexao nem a aba selecionada. Chamado
	 * automaticamente apos DDL bem-sucedido e tambem pelo botao de atualizar
	 * (icone) e pelo atalho Ctrl+R.
	 */
	public void refreshObjectTree(boolean manual) {
		if (!owner.connectionManager().isConnected() || owner.currentSchema() == null) {
			if (manual && owner.statusBar() != null) {
				owner.statusBar().setText(" Conecte-se e abra um esquema antes de atualizar os objetos.");
			}
			return;
		}
		String schemaName = owner.currentSchema().name();
		// Capturado ANTES de iniciar a SwingWorker (mesmo padrao ja usado em
		// #createSchema/#deleteSchema): se o usuario trocar de aba/conexao
		// enquanto este refresh (lento, roda em segundo plano) ainda esta em
		// andamento, "ws" continua apontando pro workspace de ONDE o refresh
		// foi pedido — o "done()" abaixo so aplica o resultado se essa ainda
		// for a workspace ATIVA. Sem isto, os metadados/autocomplete/arvore da
		// conexao/schema ERRADOS (o que ficou ativo no meio tempo) eram
		// sobrescritos pelos dados da conexao de origem do refresh.
		Conexao ws = owner.activeWorkspace();
		if (manual && owner.statusBar() != null) {
			owner.statusBar().setText(" Atualizando objetos de " + schemaName + "...");
		}
		Tarefas.emSegundoPlano(new SwingWorker<SchemaInfo, Void>() {
			@Override
			protected SchemaInfo doInBackground() throws Exception {
				Connection conn = owner.connectionManager().getConnection();
				return owner.metadataService().loadSchema(conn, schemaName);
			}

			@Override
			protected void done() {
				try {
					SchemaInfo schema = get();
					if (ws == null || ws != owner.activeWorkspace()) {
						return; // usuario trocou de conexao/aba antes do refresh terminar
					}
					ws.setSchema(schema);
					owner.metadataCache().set(schema);
					owner.completionProvider().refresh(ws.loadedSchemas.values(), schema.name());
					owner.tableMetadataCache().clear();
					populateTree(schema);
					if (owner.statusBar() != null) {
						owner.statusBar().setText(" Objetos atualizados (" + schema.tables().size() + " tabelas).");
					}
				} catch (Exception ex) {
					owner.showError("Falha ao atualizar objetos", ex);
					if (owner.statusBar() != null) {
						owner.statusBar().setText(" Erro ao atualizar objetos.");
					}
				}
			}
		});
	}

	public void buildSchemaPicker(List<String> schemas) {
		owner.setCurrentSchema(null);
		objectSearch.setEnabled(false);
		objectSearch.setText("");
		DefaultMutableTreeNode root = new DefaultMutableTreeNode(
				new ObjNode(NodeType.SCHEMA, "Esquemas", "Esquemas", null, null, null));
		for (String s : schemas) {
			root.add(new DefaultMutableTreeNode(new ObjNode(NodeType.SCHEMA_PICK, s, s, null, null, null)));
		}
		objectTree.setModel(new DefaultTreeModel(root));
		objectTree.expandPath(new TreePath(root.getPath()));
	}

	private void rebuildTree(String filter) {
		java.util.Set<String> expandedObjects = expandedObjectKeys();
		String f = normalizeFilter(filter);
		boolean filtering = !f.isEmpty();
		SchemaInfo schema = owner.currentSchema();
		ensureSearchIndex(schema);
		lastFilteredSchema = schema;
		lastAppliedFilter = f;

		DefaultMutableTreeNode root = new DefaultMutableTreeNode(
				new ObjNode(NodeType.SCHEMA, schema.name(), schema.name(), null, null, null));

		addTableCategory(root, "Tabelas", schema.tables(), NodeType.TABLE, "TABLE", f, filtering);
		addTableCategory(root, "Visualizações", schema.views(), NodeType.VIEW, "VIEW", f, filtering);
		addNameCategory(root, "Procedures", schema.procedures(), NodeType.ROUTINE, "PROCEDURE", f, filtering);
		addNameCategory(root, "Functions", schema.functions(), NodeType.ROUTINE, "FUNCTION", f, filtering);
		addNameCategory(root, "Triggers", schema.triggers(), NodeType.TRIGGER, "TRIGGER", f, filtering);
		addNameCategory(root, "Eventos", schema.events(), NodeType.EVENT, "EVENT", f, filtering);

		if (filtering && root.getChildCount() == 0) {
			root.add(new DefaultMutableTreeNode(new ObjNode(NodeType.EMPTY_MESSAGE,
					"Nenhum objeto encontrado para \"" + filter.trim() + "\"", "", null, null, null)));
		}

		objectTree.setModel(new DefaultTreeModel(root));
		expandCategories(root);
		reexpandObjects(root, expandedObjects);
	}

	/** Tabelas/views expandidas agora ("TABLE:nome"), para reabrir depois de reconstruir a arvore (filtro, atualizar). */
	private java.util.Set<String> expandedObjectKeys() {
		java.util.Set<String> keys = new java.util.HashSet<>();
		Object rootObj = objectTree.getModel().getRoot();
		if (!(rootObj instanceof DefaultMutableTreeNode root)) {
			return keys;
		}
		java.util.Enumeration<TreePath> expanded = objectTree.getExpandedDescendants(new TreePath(root.getPath()));
		if (expanded == null) {
			return keys;
		}
		while (expanded.hasMoreElements()) {
			Object last = ((DefaultMutableTreeNode) expanded.nextElement().getLastPathComponent()).getUserObject();
			if (last instanceof ObjNode obj && (obj.type() == NodeType.TABLE || obj.type() == NodeType.VIEW)) {
				keys.add(obj.type() + ":" + obj.name());
			}
		}
		return keys;
	}

	private void reexpandObjects(DefaultMutableTreeNode root, java.util.Set<String> keys) {
		if (keys.isEmpty()) {
			return;
		}
		for (int i = 0; i < root.getChildCount(); i++) {
			DefaultMutableTreeNode cat = (DefaultMutableTreeNode) root.getChildAt(i);
			for (int j = 0; j < cat.getChildCount(); j++) {
				DefaultMutableTreeNode n = (DefaultMutableTreeNode) cat.getChildAt(j);
				if (n.getUserObject() instanceof ObjNode obj && keys.contains(obj.type() + ":" + obj.name())) {
					objectTree.expandPath(new TreePath(n.getPath()));
				}
			}
		}
	}

	/** Marcador do filho provisorio de uma tabela ainda nao expandida — ver {@link #materializeColumns}. */
	private static final String LAZY_COLUMNS = "\u2026";

	/** Troca o filho provisorio de uma tabela/view pelas colunas dela (ja carregadas em memoria). */
	private void materializeColumns(DefaultMutableTreeNode node) {
		if (node.getChildCount() != 1
				|| !LAZY_COLUMNS.equals(((DefaultMutableTreeNode) node.getChildAt(0)).getUserObject())
				|| !(node.getUserObject() instanceof ObjNode obj) || obj.table() == null) {
			return;
		}
		node.removeAllChildren();
		for (ColumnInfo c : obj.table().columns()) {
			node.add(new DefaultMutableTreeNode(
					new ObjNode(NodeType.COLUMN, c.name() + " : " + c.type(), c.name(), obj.kind(), null, c.type())));
		}
		((DefaultTreeModel) objectTree.getModel()).nodeStructureChanged(node);
	}

	private void addTableCategory(DefaultMutableTreeNode root, String label, List<TableInfo> items, NodeType type,
			String kind, String f, boolean filtering) {
		DefaultMutableTreeNode cat = new DefaultMutableTreeNode();
		int shown = 0;
		for (TableInfo t : items) {
			if (filtering && !tableMatches(t, f)) {
				continue;
			}
			DefaultMutableTreeNode tn = new DefaultMutableTreeNode(new ObjNode(type, t.name(), t.name(), kind, t, null));
			if (!t.columns().isEmpty()) {
				// Colunas so viram nos quando a tabela for expandida (ver
				// materializeColumns): esquemas com milhares de tabelas
				// criavam centenas de milhares de nos a cada filtro.
				tn.add(new DefaultMutableTreeNode(LAZY_COLUMNS));
			}
			cat.add(tn);
			shown++;
		}
		if (!filtering || shown > 0) {
			cat.setUserObject(new ObjNode(NodeType.CATEGORY, label + " (" + items.size() + ")", label, kind, null, null));
			root.add(cat);
		}
	}

	private void addNameCategory(DefaultMutableTreeNode root, String label, List<String> items, NodeType type,
			String kind, String f, boolean filtering) {
		DefaultMutableTreeNode cat = new DefaultMutableTreeNode();
		int shown = 0;
		for (String name : items) {
			if (filtering && !nameMatches(name, f)) {
				continue;
			}
			cat.add(new DefaultMutableTreeNode(new ObjNode(type, name, name, kind, null, null)));
			shown++;
		}
		if (!filtering || shown > 0) {
			cat.setUserObject(new ObjNode(NodeType.CATEGORY, label + " (" + items.size() + ")", label, kind, null, null));
			root.add(cat);
		}
	}

	private void expandCategories(DefaultMutableTreeNode root) {
		objectTree.expandPath(new TreePath(root.getPath()));
		for (int i = 0; i < root.getChildCount(); i++) {
			DefaultMutableTreeNode child = (DefaultMutableTreeNode) root.getChildAt(i);
			objectTree.expandPath(new TreePath(child.getPath()));
		}
	}

	// ---------- Clique / menus de contexto ----------

	private void handleObjectTreeDoubleClick(MouseEvent e) {
		TreePath path = objectTree.getPathForLocation(e.getX(), e.getY());
		if (path == null) {
			return;
		}
		Object node = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
		if (node instanceof ObjNode obj) {
			if (obj.type() == NodeType.SCHEMA_PICK) {
				owner.openSchema(obj.name());
				return;
			}
			if (isOpenableObject(obj.type())) {
				pasteObjectNameIntoEditor(obj.name());
				return;
			}
			if (obj.type() == NodeType.COLUMN) {
				return;
			}
		}
		if (objectTree.isExpanded(path)) {
			objectTree.collapsePath(path);
		} else {
			objectTree.expandPath(path);
		}
	}

	private void pasteObjectNameIntoEditor(String name) {
		SqlEditorPane editor = owner.currentEditor();
		if (editor == null) {
			return;
		}
		editor.textArea().replaceSelection(name);
		editor.textArea().requestFocusInWindow();
	}

	private void maybeShowObjectContextMenu(MouseEvent e) {
		if (!e.isPopupTrigger()) {
			return;
		}
		int row = objectTree.getRowForLocation(e.getX(), e.getY());
		if (row < 0) {
			return;
		}
		objectTree.setSelectionRow(row);
		TreePath path = objectTree.getPathForRow(row);
		Object node = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
		if (!(node instanceof ObjNode obj)) {
			return;
		}
		if (obj.type() == NodeType.SCHEMA) {
			buildSchemaRootContextMenu().show(objectTree, e.getX(), e.getY());
			return;
		}
		if (obj.type() == NodeType.SCHEMA_PICK) {
			buildSchemaPickContextMenu(obj.name()).show(objectTree, e.getX(), e.getY());
			return;
		}
		if (obj.type() == NodeType.CATEGORY && "TABLE".equals(obj.kind())) {
			buildTablesCategoryContextMenu().show(objectTree, e.getX(), e.getY());
			return;
		}
		if (obj.type() == NodeType.CATEGORY && "VIEW".equals(obj.kind())) {
			buildViewsCategoryContextMenu().show(objectTree, e.getX(), e.getY());
			return;
		}
		if (obj.type() == NodeType.CATEGORY && "TRIGGER".equals(obj.kind())) {
			buildTriggersCategoryContextMenu().show(objectTree, e.getX(), e.getY());
			return;
		}
		if (obj.type() == NodeType.CATEGORY && ("PROCEDURE".equals(obj.kind()) || "FUNCTION".equals(obj.kind()))) {
			buildRoutinesCategoryContextMenu(obj.kind()).show(objectTree, e.getX(), e.getY());
			return;
		}
		if (obj.type() == NodeType.CATEGORY && "EVENT".equals(obj.kind())) {
			buildEventsCategoryContextMenu().show(objectTree, e.getX(), e.getY());
			return;
		}
		if (!isOpenableObject(obj.type())) {
			return;
		}
		buildObjectContextMenu(obj).show(objectTree, e.getX(), e.getY());
	}

	private JPopupMenu buildSchemaRootContextMenu() {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem switchSchema = new JMenuItem("Trocar esquema...");
		boolean canSwitch = owner.activeWorkspace() != null
				&& owner.activeWorkspace().schemaList != null
				&& !owner.activeWorkspace().schemaList.isEmpty();
		switchSchema.setEnabled(canSwitch);
		if (!canSwitch) {
			switchSchema.setToolTipText("Esta conexão usa um esquema fixo definido no cadastro.");
		}
		switchSchema.addActionListener(a -> switchSchema());
		menu.add(switchSchema);
		menu.addSeparator();
		JMenuItem createSchema = new JMenuItem("Criar esquema...");
		createSchema.addActionListener(a -> createSchema());
		menu.add(createSchema);
		JMenuItem createTable = new JMenuItem("Nova tabela...");
		createTable.addActionListener(a -> ddlActions.createTable());
		menu.add(createTable);
		JMenuItem createView = new JMenuItem("Nova view...");
		createView.addActionListener(a -> ddlActions.createView());
		menu.add(createView);
		JMenuItem createTrigger = new JMenuItem("Novo trigger...");
		createTrigger.addActionListener(a -> ddlActions.createTrigger());
		menu.add(createTrigger);
		JMenuItem createRoutine = new JMenuItem("Nova procedure/function...");
		createRoutine.addActionListener(a -> ddlActions.createRoutine(null));
		menu.add(createRoutine);
		menu.addSeparator();
		JMenuItem manageUsers = new JMenuItem("Gerenciar usuários e privilégios...");
		manageUsers.addActionListener(a -> openUserManagement());
		menu.add(manageUsers);
		JMenuItem processList = new JMenuItem("Sessoes ativas (PROCESSLIST)...");
		processList.addActionListener(a -> openProcessList());
		menu.add(processList);
		JMenuItem serverStatus = new JMenuItem("Variáveis e status do servidor...");
		serverStatus.addActionListener(a -> openServerStatus());
		menu.add(serverStatus);
		menu.addSeparator();
		JMenuItem erDiagram = new JMenuItem("Diagrama ER...");
		erDiagram.addActionListener(a -> openErDiagram());
		menu.add(erDiagram);
		JMenuItem eventsReplication = new JMenuItem("Eventos e replicação...");
		eventsReplication.addActionListener(a -> openEventsReplication());
		menu.add(eventsReplication);
		JMenuItem backupRestore = new JMenuItem("Backup e restauração...");
		backupRestore.addActionListener(a -> dataTransfer.openBackupRestore());
		menu.add(backupRestore);
		return menu;
	}

	private JPopupMenu buildSchemaPickContextMenu(String schemaName) {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem open = new JMenuItem("Abrir");
		open.addActionListener(a -> owner.openSchema(schemaName));
		menu.add(open);
		JMenuItem erDiagram = new JMenuItem("Diagrama ER...");
		erDiagram.addActionListener(a -> owner.openSchema(schemaName, this::openErDiagram));
		menu.add(erDiagram);
		menu.addSeparator();
		JMenuItem delete = new JMenuItem("Excluir esquema...");
		delete.addActionListener(a -> deleteSchema(schemaName));
		menu.add(delete);
		return menu;
	}

	private JPopupMenu buildTablesCategoryContextMenu() {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem createTable = new JMenuItem("Nova tabela...");
		createTable.addActionListener(a -> ddlActions.createTable());
		menu.add(createTable);
		return menu;
	}

	private JPopupMenu buildViewsCategoryContextMenu() {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem createViewItem = new JMenuItem("Nova view...");
		createViewItem.addActionListener(a -> ddlActions.createView());
		menu.add(createViewItem);
		return menu;
	}

	private JPopupMenu buildTriggersCategoryContextMenu() {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem createTriggerItem = new JMenuItem("Novo trigger...");
		createTriggerItem.addActionListener(a -> ddlActions.createTrigger());
		menu.add(createTriggerItem);
		return menu;
	}

	/** Unico item: abre o dialogo ja existente de eventos/replicacao (ver {@link #openEventsReplication}) — nao ha assistente de criacao de evento hoje. */
	private JPopupMenu buildEventsCategoryContextMenu() {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem openItem = new JMenuItem("Abrir eventos e replicação...");
		openItem.addActionListener(a -> openEventsReplication());
		menu.add(openItem);
		return menu;
	}

	private JPopupMenu buildRoutinesCategoryContextMenu(String kind) {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem createRoutineItem =
				new JMenuItem("PROCEDURE".equals(kind) ? "Nova procedure..." : "Nova function...");
		createRoutineItem.addActionListener(a -> ddlActions.createRoutine(kind));
		menu.add(createRoutineItem);
		return menu;
	}

	/**
	 * Troca rapida de esquema para quem tem acesso a varios: um popup com
	 * busca, sem sair da arvore atual (antes era preciso voltar para a lista
	 * inteira de esquemas e dar duplo clique). O esquema atual vem marcado;
	 * esquemas ja visitados abrem na hora (metadados em memoria). Conexao
	 * com esquema fixo cai no comportamento antigo.
	 */
	public void showSchemaQuickSwitch(java.awt.Component anchor) {
		Conexao ws = owner.activeWorkspace();
		if (ws == null || ws.schemaList == null || ws.schemaList.isEmpty() || !ws.mgr.isConnected()) {
			switchSchema();
			return;
		}
		String current = (ws.schema() != null) ? ws.schema().name() : null;
		javax.swing.JPopupMenu popup = new javax.swing.JPopupMenu();
		NSearchField search = new NSearchField("Buscar esquema...");
		javax.swing.DefaultListModel<String> model = new javax.swing.DefaultListModel<>();
		javax.swing.JList<String> list = new javax.swing.JList<>(model);
		list.setVisibleRowCount(Math.min(14, Math.max(4, ws.schemaList.size())));
		list.setCellRenderer(new javax.swing.DefaultListCellRenderer() {
			@Override
			public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> l, Object value, int index,
					boolean selected, boolean focus) {
				super.getListCellRendererComponent(l, value, index, selected, focus);
				String name = String.valueOf(value);
				boolean loaded = ws.loadedSchemas.containsKey(name);
				setText((name.equals(current) ? "\u2713 " : "   ") + name);
				setFont(getFont().deriveFont(name.equals(current) ? java.awt.Font.BOLD : java.awt.Font.PLAIN));
				setToolTipText(loaded ? "Já carregado nesta sessão: abre na hora" : null);
				return this;
			}
		});
		Runnable refill = () -> {
			String f = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
			List<String> matching = new ArrayList<>();
			for (String name : ws.schemaList) {
				if (f.isEmpty() || name.toLowerCase(Locale.ROOT).contains(f)) {
					matching.add(name);
				}
			}
			// Um evento so para a lista inteira (addElement um a um avisava a
			// JList a cada esquema).
			model.clear();
			model.addAll(matching);
			if (!model.isEmpty()) {
				list.setSelectedIndex(0);
			}
		};
		Runnable choose = () -> {
			String chosen = list.getSelectedValue();
			popup.setVisible(false);
			if (chosen != null && !chosen.equals(current)) {
				owner.openSchema(chosen);
			}
		};
		search.onTextChange(refill);
		search.addKeyListener(new java.awt.event.KeyAdapter() {
			@Override
			public void keyPressed(KeyEvent k) {
				int i = list.getSelectedIndex();
				if (k.getKeyCode() == KeyEvent.VK_DOWN && i < model.size() - 1) {
					list.setSelectedIndex(i + 1);
					list.ensureIndexIsVisible(i + 1);
					k.consume();
				} else if (k.getKeyCode() == KeyEvent.VK_UP && i > 0) {
					list.setSelectedIndex(i - 1);
					list.ensureIndexIsVisible(i - 1);
					k.consume();
				} else if (k.getKeyCode() == KeyEvent.VK_ENTER) {
					choose.run();
					k.consume();
				} else if (k.getKeyCode() == KeyEvent.VK_ESCAPE) {
					popup.setVisible(false);
				}
			}
		});
		list.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent m) {
				choose.run();
			}
		});
		refill.run();
		JPanel content = new JPanel(new java.awt.BorderLayout(0, 4));
		content.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		content.add(search, java.awt.BorderLayout.NORTH);
		content.add(new JScrollPane(list), java.awt.BorderLayout.CENTER);
		javax.swing.JButton all = new javax.swing.JButton("Ver lista completa de esquemas");
		all.addActionListener(a -> {
			popup.setVisible(false);
			switchSchema();
		});
		content.add(all, java.awt.BorderLayout.SOUTH);
		content.setPreferredSize(new java.awt.Dimension(owner.scaledPx(260), content.getPreferredSize().height));
		popup.add(content);
		popup.show(anchor, 0, anchor.getHeight());
		search.requestFocusInWindow();
	}

	private void switchSchema() {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected()) {
			owner.statusBar().setText(" Conecte-se a uma base antes de trocar de esquema.");
			return;
		}
		if (owner.activeWorkspace().schemaList == null || owner.activeWorkspace().schemaList.isEmpty()) {
			owner.statusBar().setText(" Esta conexão usa um esquema fixo definido no cadastro.");
			return;
		}
		owner.setCurrentSchema(null); // ja zera activeWorkspace().schema tambem (ver MainWindow#setCurrentSchema)
		buildSchemaPicker(owner.activeWorkspace().schemaList);
		owner.statusBar().setText(" Selecione um esquema (" + owner.activeWorkspace().schemaList.size() + " disponiveis).");
	}

	private void createSchema() {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected()) {
			owner.statusBar().setText(" Conecte-se a um servidor antes de criar um esquema.");
			return;
		}
		String input = Avisos.perguntar(owner, "Nome do novo esquema:", "");
		if (input == null || input.trim().isEmpty()) {
			return;
		}
		String schemaName = input.trim();
		Conexao ws = owner.activeWorkspace();
		owner.statusBar().setText(" Criando esquema \"" + schemaName + "\"...");
		Tarefas.emSegundoPlano(new SwingWorker<List<String>, Void>() {
			@Override
			protected List<String> doInBackground() throws Exception {
				Connection conn = ws.mgr.getConnection();
				try (Statement st = conn.createStatement()) {
					st.executeUpdate(owner.dialect().createSchemaStatement(schemaName));
				}
				return owner.metadataService().listSchemas(conn);
			}

			@Override
			protected void done() {
				try {
					List<String> schemas = get();
					ws.schemaList = schemas;
					owner.statusBar().setText(" Esquema \"" + schemaName + "\" criado.");
					if (ws == owner.activeWorkspace() && ws.schema == null) {
						buildSchemaPicker(schemas);
					}
					int open = Avisos.confirmar(owner,
							"Esquema \"" + schemaName + "\" criado.\n\nDeseja abri-lo agora?",
							"Criar esquema", JOptionPane.YES_NO_OPTION);
					if (open == JOptionPane.YES_OPTION && ws == owner.activeWorkspace()) {
						owner.openSchema(schemaName);
					}
				} catch (Exception ex) {
					owner.showError("Falha ao criar esquema", ex);
					owner.statusBar().setText(" Falha ao criar esquema.");
				}
			}
		});
	}

	private void deleteSchema(String schemaName) {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected()) {
			owner.statusBar().setText(" Conecte-se a um servidor antes de excluir um esquema.");
			return;
		}
		String typed = Avisos.perguntar(owner,
				"Isto apaga TODAS as tabelas, dados, views, triggers e procedures\n"
						+ "do esquema \"" + schemaName + "\" — SEM VOLTA.\n\n"
						+ "Para confirmar, digite o nome exato do esquema:",
				"Excluir esquema \"" + schemaName + "\"", JOptionPane.WARNING_MESSAGE);
		if (typed == null) {
			return;
		}
		if (!typed.equals(schemaName)) {
			Avisos.mensagem(owner,
					"O nome digitado não confere com \"" + schemaName + "\". Nada foi excluído.",
					"Excluir esquema", JOptionPane.WARNING_MESSAGE);
			return;
		}
		Conexao ws = owner.activeWorkspace();
		boolean wasOpenSchema = owner.currentSchema() != null && schemaName.equals(owner.currentSchema().name());
		owner.statusBar().setText(" Excluindo esquema \"" + schemaName + "\"...");
		Tarefas.emSegundoPlano(new SwingWorker<List<String>, Void>() {
			@Override
			protected List<String> doInBackground() throws Exception {
				Connection conn = ws.mgr.getConnection();
				try (Statement st = conn.createStatement()) {
					st.executeUpdate(owner.dialect().dropSchemaStatement(schemaName));
				}
				return owner.metadataService().listSchemas(conn);
			}

			@Override
			protected void done() {
				try {
					List<String> schemas = get();
					ws.schemaList = schemas;
					owner.statusBar().setText(" Esquema \"" + schemaName + "\" excluído.");
					if (wasOpenSchema && ws == owner.activeWorkspace()) {
						owner.setCurrentSchema(null);
					}
					if (ws == owner.activeWorkspace()) {
						buildSchemaPicker(schemas);
						owner.updateWorkspaceContextBar();
					}
				} catch (Exception ex) {
					owner.showError("Falha ao excluir o esquema", ex);
					owner.statusBar().setText(" Falha ao excluir esquema.");
				}
			}
		});
	}

	public void runQuery(Conexao ws, String sql, java.util.function.Consumer<List<Object[]>> onRows,
			java.util.function.Consumer<Exception> onErr) {
		Tarefas.emSegundoPlano(new SwingWorker<List<Object[]>, Void>() {
			@Override
			protected List<Object[]> doInBackground() throws Exception {
				Connection conn = ws.mgr.getConnection();
				List<Object[]> rows = new ArrayList<>();
				try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
					ResultSetMetaData meta = rs.getMetaData();
					int cols = meta.getColumnCount();
					while (rs.next()) {
						Object[] row = new Object[cols];
						for (int i = 0; i < cols; i++) {
							row[i] = rs.getObject(i + 1);
						}
						rows.add(row);
					}
				}
				return rows;
			}

			@Override
			protected void done() {
				try {
					onRows.accept(get());
				} catch (java.util.concurrent.ExecutionException ex) {
					Throwable cause = ex.getCause();
					onErr.accept(cause instanceof Exception e2 ? e2 : ex);
				} catch (Exception ex) {
					onErr.accept(ex);
				}
			}
		});
	}

	void runQueryWithColumns(Conexao ws, String sql,
			java.util.function.BiConsumer<List<String>, List<Object[]>> onResult,
			java.util.function.Consumer<Exception> onErr) {
		Tarefas.emSegundoPlano(new SwingWorker<Object[], Void>() {
			@Override
			protected Object[] doInBackground() throws Exception {
				Connection conn = ws.mgr.getConnection();
				List<String> columns = new ArrayList<>();
				List<Object[]> rows = new ArrayList<>();
				try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
					ResultSetMetaData meta = rs.getMetaData();
					int cols = meta.getColumnCount();
					for (int i = 1; i <= cols; i++) {
						columns.add(meta.getColumnLabel(i));
					}
					while (rs.next()) {
						Object[] row = new Object[cols];
						for (int i = 0; i < cols; i++) {
							row[i] = rs.getObject(i + 1);
						}
						rows.add(row);
					}
				}
				return new Object[] { columns, rows };
			}

			@SuppressWarnings("unchecked")
			@Override
			protected void done() {
				try {
					Object[] result = get();
					onResult.accept((List<String>) result[0], (List<Object[]>) result[1]);
				} catch (java.util.concurrent.ExecutionException ex) {
					Throwable cause = ex.getCause();
					onErr.accept(cause instanceof Exception e2 ? e2 : ex);
				} catch (Exception ex) {
					onErr.accept(ex);
				}
			}
		});
	}

	/** Visibilidade de pacote (nao mais private): FERRAMENTAS da sidebar unificada tambem chama (ver {@code MainWindow#buildLeftSide}). */
	public void openUserManagement() {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected()) {
			owner.statusBar().setText(" Conecte-se a um servidor antes de gerenciar usuários.");
			return;
		}
		// Administracao de usuarios/privilegios e capacidade OPCIONAL (ver
		// SecurityCapability): bancos sem esse recurso (ex.: SQLite) caem
		// aqui, sem os metodos de SecurityCapability precisarem de uma
		// implementacao "lanca excecao" so pra existir.
		Optional<SecurityCapability> security = owner.dialect().security();
		if (security.isEmpty()) {
			owner.statusBar().setText(" Este banco não suporta gerenciamento de usuarios/privilegios pela IDE.");
			return;
		}
		SecurityCapability dialect = security.get();
		Conexao ws = owner.activeWorkspace();
		String schemaNameNow = owner.currentSchema() != null ? owner.currentSchema().name() : null;
		List<String> currentSchemaTables = owner.currentSchema() != null
				? owner.currentSchema().tables().stream().map(TableInfo::name).toList()
				: List.of();
		owner.statusBar().setText(" Carregando usuários do servidor...");
		runQuery(ws, dialect.listUsersQuery(), userRows -> {
			List<DbUserInfo> users = new ArrayList<>();
			for (Object[] row : userRows) {
				String user = String.valueOf(row[0]);
				String host = String.valueOf(row[1]);
				boolean locked = row.length > 2 && "Y".equalsIgnoreCase(String.valueOf(row[2]));
				boolean expired = row.length > 3 && "Y".equalsIgnoreCase(String.valueOf(row[3]));
				users.add(new DbUserInfo(user, host, locked, expired));
			}
			owner.statusBar().setText(" Carregando lista de esquemas...");
			Tarefas.emSegundoPlano(new SwingWorker<List<String>, Void>() {
				@Override
				protected List<String> doInBackground() throws Exception {
					return owner.metadataService().listSchemas(ws.mgr.getConnection());
				}

				@Override
				protected void done() {
					try {
						List<String> schemaNames = get();
						owner.statusBar().setText(" Pronto.");
						UserManagementDialog.open(owner, dialect, users, schemaNames, schemaNameNow,
								currentSchemaTables,
								(statements, onOk, onErr) -> ddlActions.runDdlStatements(ws, statements, onOk, onErr),
								(sql, onRows, onErr) -> runQuery(ws, sql, onRows, onErr));
					} catch (Exception ex) {
						Throwable cause = ex instanceof java.util.concurrent.ExecutionException ? ex.getCause() : ex;
						owner.statusBar().setText(" Falha ao listar esquemas.");
						Avisos.mensagem(owner, "Falha ao listar esquemas:\n" + cause.getMessage(),
								"Usuários e privilégios", JOptionPane.ERROR_MESSAGE);
					}
				}
			});
		}, ex -> {
			owner.statusBar().setText(" Falha ao listar usuários.");
			Avisos.mensagem(owner,
					"Falha ao listar usuários do servidor (a conexão pode não ter privilégio para ler mysql.user):\n"
							+ ex.getMessage(),
					"Usuários e privilégios", JOptionPane.ERROR_MESSAGE);
		});
	}

	/** Visibilidade de pacote (nao mais private): FERRAMENTAS da sidebar unificada tambem chama ("Monitor de Conexao"). */
	public void openProcessList() {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected()) {
			owner.statusBar().setText(" Conecte-se a um servidor antes de ver as sessoes ativas.");
			return;
		}
		Optional<AdminCapability> admin = owner.dialect().admin();
		if (admin.isEmpty()) {
			owner.statusBar().setText(" Este banco não suporta monitoramento de sessoes pela IDE.");
			return;
		}
		Conexao ws = owner.activeWorkspace();
		ProcessListDialog.open(owner, admin.get(), (sql, onRows, onErr) -> runQuery(ws, sql, onRows, onErr),
				(statements, onOk, onErr) -> ddlActions.runDdlStatements(ws, statements, onOk, onErr));
	}

	/** Ponte pacote-privada pra {@link ObjectDataTransfer#openBackupRestore()} — FERRAMENTAS da sidebar nao tem acesso direto a {@link #dataTransfer}. */
	public void openBackupRestore() {
		dataTransfer.openBackupRestore();
	}

	public void openServerStatus() {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected()) {
			owner.statusBar().setText(" Conecte-se a um servidor antes de ver variaveis/status.");
			return;
		}
		Optional<AdminCapability> admin = owner.dialect().admin();
		if (admin.isEmpty()) {
			owner.statusBar().setText(" Este banco não suporta variaveis/status de servidor pela IDE.");
			return;
		}
		Conexao ws = owner.activeWorkspace();
		ServerStatusDialog.open(owner, admin.get(), (sql, onRows, onErr) -> runQuery(ws, sql, onRows, onErr));
	}

	private void openErDiagram() {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected() || owner.currentSchema() == null) {
			owner.statusBar().setText(" Abra um esquema antes de ver o diagrama ER.");
			return;
		}
		Conexao ws = owner.activeWorkspace();
		String schemaName = owner.currentSchema().name();
		List<TableInfo> tables = owner.currentSchema().tables();
		owner.statusBar().setText(" Carregando relacionamentos de \"" + schemaName + "\"...");
		Tarefas.emSegundoPlano(new SwingWorker<Object[], Void>() {
			@Override
			protected Object[] doInBackground() throws Exception {
				Connection conn = ws.mgr.getConnection();
				List<SchemaForeignKey> fks = owner.metadataService().loadSchemaForeignKeys(conn, schemaName);
				Map<String, Set<String>> pks = owner.metadataService().loadSchemaPrimaryKeys(conn, schemaName);
				return new Object[] { fks, pks };
			}

			@SuppressWarnings("unchecked")
			@Override
			protected void done() {
				try {
					Object[] result = get();
					owner.statusBar().setText(" Pronto.");
					ErDiagramWindow.open(owner, schemaName, tables,
							(List<SchemaForeignKey>) result[0], (Map<String, Set<String>>) result[1]);
				} catch (Exception ex) {
					owner.showError("Falha ao carregar relacionamentos do esquema", ex);
					owner.statusBar().setText(" Falha ao carregar o diagrama ER.");
				}
			}
		});
	}

	public void openEventsReplication() {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected() || owner.currentSchema() == null) {
			owner.statusBar().setText(" Abra um esquema antes de ver eventos/replicacao.");
			return;
		}
		Optional<ReplicationCapability> replication = owner.dialect().replication();
		if (replication.isEmpty()) {
			owner.statusBar().setText(" Este banco não suporta eventos agendados/replicacao pela IDE.");
			return;
		}
		Conexao ws = owner.activeWorkspace();
		String schemaName = owner.currentSchema().name();
		EventsReplicationDialog.open(owner, schemaName, replication.get(),
				(sql, onRows, onErr) -> runQuery(ws, sql, onRows, onErr),
				(sql, onResult, onErr) -> runQueryWithColumns(ws, sql, onResult, onErr));
	}

	private JPopupMenu buildObjectContextMenu(ObjNode obj) {
		JPopupMenu menu = new JPopupMenu();
		JMenuItem properties = new JMenuItem("Propriedades...");
		properties.addActionListener(a -> showObjectProperties(obj));
		menu.add(properties);
		JMenuItem rename = new JMenuItem("Renomear...");
		rename.setEnabled(false);
		rename.setToolTipText("Ainda não implementado — reservado para uma próxima versão");
		menu.add(rename);
		menu.addSeparator();
		JMenuItem copyName = new JMenuItem("Copiar nome (Ctrl+C)");
		copyName.addActionListener(a -> copySelectedObjectNames());
		menu.add(copyName);
		if (obj.type() == NodeType.TABLE || obj.type() == NodeType.VIEW) {
			menu.addSeparator();
			JMenuItem generateSelect = new JMenuItem("Gerar SELECT");
			generateSelect.addActionListener(a -> generateSelect(obj));
			menu.add(generateSelect);
			if (obj.type() == NodeType.TABLE) {
				JMenuItem generateInsert = new JMenuItem("Gerar INSERT");
				generateInsert.addActionListener(a -> generateInsert(obj));
				menu.add(generateInsert);
				JMenuItem generateUpdate = new JMenuItem("Gerar UPDATE");
				generateUpdate.addActionListener(a -> generateUpdate(obj));
				menu.add(generateUpdate);
				JMenuItem generateDelete = new JMenuItem("Gerar DELETE");
				generateDelete.addActionListener(a -> generateDelete(obj));
				menu.add(generateDelete);
				menu.add(buildGenerateJoinItem(obj));
				JMenuItem generateDdl = new JMenuItem("Gerar DDL");
				generateDdl.addActionListener(a -> generateDdl(obj));
				menu.add(generateDdl);
				JMenuItem generateDdlHierarchy = new JMenuItem("Gerar DDL com hierarquia...");
				generateDdlHierarchy.addActionListener(a -> generateDdlHierarchy(obj));
				menu.add(generateDdlHierarchy);
			}
		}
		if (obj.type() == NodeType.TABLE) {
			menu.addSeparator();
			JMenuItem alterTable = new JMenuItem("Alterar tabela... (assistente de DDL)");
			alterTable.addActionListener(a -> ddlActions.alterTable(obj));
			menu.add(alterTable);
			JMenuItem createTable = new JMenuItem("Nova tabela...");
			createTable.addActionListener(a -> ddlActions.createTable());
			menu.add(createTable);
			JMenuItem importCsvItem = new JMenuItem("Importar CSV...");
			importCsvItem.addActionListener(a -> dataTransfer.importCsv(obj));
			menu.add(importCsvItem);
			JMenuItem populateItem = new JMenuItem("Popular tabela...");
			populateItem.addActionListener(a -> dataTransfer.populateTable(obj));
			menu.add(populateItem);
			JMenu maintenanceMenu = buildTableMaintenanceMenu(obj);
			if (maintenanceMenu != null) {
				menu.addSeparator();
				menu.add(maintenanceMenu);
			}
		}
		if (obj.type() == NodeType.VIEW) {
			menu.addSeparator();
			JMenuItem editView = new JMenuItem("Editar view... (assistente)");
			editView.addActionListener(a -> ddlActions.editView(obj));
			menu.add(editView);
			JMenuItem createViewItem = new JMenuItem("Nova view...");
			createViewItem.addActionListener(a -> ddlActions.createView());
			menu.add(createViewItem);
			JMenuItem dropView = new JMenuItem("Excluir view...");
			dropView.addActionListener(a -> ddlActions.dropView(obj));
			menu.add(dropView);
		}
		if (obj.type() == NodeType.TRIGGER) {
			menu.addSeparator();
			JMenuItem editTrigger = new JMenuItem("Editar trigger... (assistente)");
			editTrigger.addActionListener(a -> ddlActions.editTrigger(obj));
			menu.add(editTrigger);
			JMenuItem createTriggerItem = new JMenuItem("Novo trigger...");
			createTriggerItem.addActionListener(a -> ddlActions.createTrigger());
			menu.add(createTriggerItem);
			JMenuItem dropTrigger = new JMenuItem("Excluir trigger...");
			dropTrigger.addActionListener(a -> ddlActions.dropTrigger(obj));
			menu.add(dropTrigger);
		}
		if (obj.type() == NodeType.ROUTINE) {
			menu.addSeparator();
			boolean isProcedure = "PROCEDURE".equals(obj.kind());
			JMenuItem createRoutineItem = new JMenuItem(isProcedure ? "Nova procedure..." : "Nova function...");
			createRoutineItem.addActionListener(a -> ddlActions.createRoutine(obj.kind()));
			menu.add(createRoutineItem);
			JMenuItem dropRoutine = new JMenuItem(isProcedure ? "Excluir procedure..." : "Excluir function...");
			dropRoutine.addActionListener(a -> ddlActions.dropRoutine(obj));
			menu.add(dropRoutine);
		}
		return menu;
	}

	/** {@code null} se o driver ativo nao suportar {@link AdminCapability} (ver {@link #buildObjectContextMenu}, que so anexa o submenu quando isto nao for nulo). */
	private JMenu buildTableMaintenanceMenu(ObjNode obj) {
		Optional<AdminCapability> admin = owner.dialect().admin();
		if (admin.isEmpty()) {
			return null;
		}
		AdminCapability dialect = admin.get();
		JMenu menu = new JMenu("Manutencao");
		menu.add(maintenanceItem("Otimizar (OPTIMIZE TABLE)", obj, dialect::optimizeTableStatement));
		menu.add(maintenanceItem("Recalcular estatisticas (ANALYZE TABLE)", obj, dialect::analyzeTableStatement));
		menu.add(maintenanceItem("Verificar integridade (CHECK TABLE)", obj, dialect::checkTableStatement));
		return menu;
	}

	private JMenuItem maintenanceItem(String label, ObjNode obj,
			java.util.function.BiFunction<String, String, String> statementBuilder) {
		JMenuItem item = new JMenuItem(label);
		item.addActionListener(a -> runTableMaintenance(obj, statementBuilder.apply(owner.currentSchema().name(), obj.name())));
		return item;
	}

	private void runTableMaintenance(ObjNode obj, String sql) {
		if (owner.activeWorkspace() == null || !owner.activeWorkspace().mgr.isConnected() || owner.currentSchema() == null) {
			owner.statusBar().setText(" Abra um esquema antes de rodar manutencao de tabela.");
			return;
		}
		Conexao ws = owner.activeWorkspace();
		owner.statusBar().setText(" Executando manutencao em \"" + obj.name() + "\"...");
		runQuery(ws, sql, rows -> {
			owner.statusBar().setText(" Pronto.");
			StringBuilder sb = new StringBuilder();
			for (Object[] row : rows) {
				String msgType = row.length > 2 ? String.valueOf(row[2]) : "";
				String msgText = row.length > 3 ? String.valueOf(row[3]) : "";
				sb.append(msgType).append(": ").append(msgText).append('\n');
			}
			Avisos.mensagem(owner,
					sb.length() > 0 ? sb.toString() : "Concluído (sem mensagem do servidor).",
					"Manutencao de tabela — " + obj.name(), JOptionPane.INFORMATION_MESSAGE);
		}, ex -> {
			owner.statusBar().setText(" Falha na manutencao de \"" + obj.name() + "\".");
			Avisos.mensagem(owner, "Falha ao executar manutencao:\n" + ex.getMessage(),
					"Manutencao de tabela", JOptionPane.ERROR_MESSAGE);
		});
	}

	/**
	 * {@code SELECT *} por padrao (pedido explicito do usuario) — listar cada
	 * coluna era mais verboso sem ganho real pra este atalho (o autocomplete
	 * ja ajuda a trocar {@code *} por colunas especificas quando o usuario
	 * quiser refinar a consulta na hora).
	 */
	private void generateSelect(ObjNode obj) {
		String sql = "SELECT *\nFROM " + sqlName(obj.name()) + ";\n";
		openGeneratedSqlTab("SELECT " + obj.name(), sql, " SELECT gerado na aba atual do editor.");
	}

	/**
	 * INSERT/UPDATE/DELETE de {@code obj} (so TABLE, ver {@link #buildObjectContextMenu})
	 * respeitando a PK: UPDATE/DELETE usam as colunas PRIMARY KEY no WHERE
	 * (nunca outra coluna) e o INSERT lista todas as colunas com {@code ?}
	 * como placeholder de valor — o usuario preenche antes de executar. Os
	 * detalhes da tabela (para saber QUAIS colunas sao PK, ver
	 * {@link ColumnDetail#key()}) vem do mesmo {@link TableMetadataCache} que
	 * {@link #buildGenerateJoinItem} ja usa — carregados em segundo plano na
	 * primeira vez que o menu de contexto desta tabela e aberto.
	 */
	private void generateInsert(ObjNode obj) {
		TableDetails details = tableDetailsForContextMenu(obj);
		List<ColumnDetail> cols = (details != null) ? details.columns() : List.of();
		if (cols.isEmpty()) {
			owner.statusBar().setText(" Estrutura da tabela ainda carregando — tente de novo em instantes.");
			return;
		}
		StringBuilder sql = new StringBuilder("INSERT INTO ").append(sqlName(obj.name())).append(" (\n");
		for (int i = 0; i < cols.size(); i++) {
			sql.append("    ").append(sqlName(cols.get(i).name())).append(i < cols.size() - 1 ? ",\n" : "\n");
		}
		sql.append(") VALUES (\n");
		for (int i = 0; i < cols.size(); i++) {
			sql.append("    ?").append(i < cols.size() - 1 ? ",\n" : "\n");
		}
		sql.append(");\n");
		openGeneratedSqlTab("INSERT " + obj.name(), sql.toString(), " INSERT gerado na aba atual do editor.");
	}

	private void generateUpdate(ObjNode obj) {
		TableDetails details = tableDetailsForContextMenu(obj);
		List<ColumnDetail> cols = (details != null) ? details.columns() : List.of();
		if (cols.isEmpty()) {
			owner.statusBar().setText(" Estrutura da tabela ainda carregando — tente de novo em instantes.");
			return;
		}
		List<ColumnDetail> pk = primaryKeyColumns(cols);
		List<ColumnDetail> setCols = pk.isEmpty() ? cols : cols.stream().filter(c -> !pk.contains(c)).toList();
		if (setCols.isEmpty()) {
			setCols = cols; // tabela so tem colunas de PK — nada mais pra SET, mas gera assim mesmo
		}
		StringBuilder sql = new StringBuilder("UPDATE ").append(sqlName(obj.name())).append("\nSET\n");
		for (int i = 0; i < setCols.size(); i++) {
			sql.append("    ").append(sqlName(setCols.get(i).name())).append(" = ?").append(i < setCols.size() - 1 ? ",\n" : "\n");
		}
		appendWhereByPrimaryKey(sql, pk, cols);
		openGeneratedSqlTab("UPDATE " + obj.name(), sql.toString(), " UPDATE gerado na aba atual do editor.");
	}

	private void generateDelete(ObjNode obj) {
		TableDetails details = tableDetailsForContextMenu(obj);
		List<ColumnDetail> cols = (details != null) ? details.columns() : List.of();
		if (cols.isEmpty()) {
			owner.statusBar().setText(" Estrutura da tabela ainda carregando — tente de novo em instantes.");
			return;
		}
		List<ColumnDetail> pk = primaryKeyColumns(cols);
		StringBuilder sql = new StringBuilder("DELETE FROM ").append(sqlName(obj.name())).append('\n');
		appendWhereByPrimaryKey(sql, pk, cols);
		openGeneratedSqlTab("DELETE " + obj.name(), sql.toString(), " DELETE gerado na aba atual do editor.");
	}

	private static List<ColumnDetail> primaryKeyColumns(List<ColumnDetail> cols) {
		return cols.stream().filter(c -> "PRI".equalsIgnoreCase(c.key())).toList();
	}

	/**
	 * WHERE pelas colunas de PK — se a tabela nao tiver PK conhecida, cai para
	 * TODAS as colunas (unica forma de tentar identificar uma linha especifica
	 * sem chave) e avisa com um comentario no SQL gerado, pra nao passar a
	 * falsa impressao de que aquilo e seguro/preciso sem revisao.
	 */
	/** Nome "simples" (letras, digitos, _ e $, sem comecar por digito): sai sem aspas no SQL gerado. */
	private static final java.util.regex.Pattern SIMPLE_NAME = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*");

	/** Palavras reservadas comuns usadas como nome de tabela/coluna — essas precisam de aspas/crases. */
	private static final Set<String> RESERVED_NAMES = Set.of("select", "from", "where", "order", "group", "by",
			"having", "limit", "offset", "table", "index", "key", "primary", "foreign", "user", "desc", "asc",
			"default", "check", "column", "values", "value", "insert", "update", "delete", "join", "left", "right",
			"inner", "outer", "on", "in", "is", "not", "null", "and", "or", "as", "case", "when", "then", "else",
			"end", "union", "all", "distinct", "to", "with", "range", "rows", "row", "interval", "references",
			"constraint", "create", "drop", "alter", "grant", "rename", "replace", "match", "condition", "current_user",
			"current_date", "current_time", "current_timestamp", "database", "schema", "trigger", "window");

	/**
	 * Nome de tabela/coluna para o SQL gerado pelo menu da arvore: sem aspas
	 * quando e simples (mais legivel); entre crases/aspas do banco quando tem
	 * espaco, hifen, acento ou e palavra reservada — antes saia sem protecao
	 * e o SQL gerado ficava invalido (ex.: tabela "order" ou coluna "data-entrada").
	 */
	private String sqlName(String name) {
		if (name == null) {
			return "";
		}
		if (SIMPLE_NAME.matcher(name).matches() && !RESERVED_NAMES.contains(name.toLowerCase(Locale.ROOT))) {
			return name;
		}
		return owner.dialect() != null ? owner.dialect().quoteIdentifier(name) : name;
	}

	private void appendWhereByPrimaryKey(StringBuilder sql, List<ColumnDetail> pk, List<ColumnDetail> allCols) {
		List<ColumnDetail> whereCols = pk.isEmpty() ? allCols : pk;
		if (pk.isEmpty()) {
			sql.append("-- Tabela sem chave primaria conhecida: revise o WHERE antes de executar.\n");
		}
		sql.append("WHERE\n");
		for (int i = 0; i < whereCols.size(); i++) {
			sql.append("    ").append(sqlName(whereCols.get(i).name())).append(" = ?").append(i < whereCols.size() - 1 ? "\n    AND " : "\n");
		}
		sql.append(";\n");
	}

	/** Mesmo cache/padrao de {@link #buildGenerateJoinItem}: {@code null} = ainda carregando em segundo plano. */
	private TableDetails tableDetailsForContextMenu(ObjNode obj) {
		String schemaName = (owner.currentSchema() != null) ? owner.currentSchema().name() : null;
		return owner.tableMetadataCache().get(owner.connectionManager(), schemaName, obj.name(), () -> { });
	}

	/**
	 * Insere o SQL gerado na aba ATUAL do editor (mesmo padrao ja usado por
	 * {@link #insertJoinStatement}), em vez de abrir uma aba nova por
	 * instrucao gerada — pedido explicito do usuario ("eu queria que fosse
	 * gerada na mesma aba que estou utilizando mesmo que eu gere instrucoes
	 * de varias tabelas"). Se nao houver nenhuma aba de editor aberta, cai
	 * para o comportamento antigo (abre uma aba nova), unico jeito de ter
	 * algum lugar pra colocar o SQL gerado.
	 */
	private void openGeneratedSqlTab(String baseTitle, String sql, String statusOnSuccess) {
		SqlEditorPane editor = owner.currentEditor();
		if (editor != null) {
			insertOnNewLineBelowCursor(editor.textArea(), sql.stripTrailing());
			editor.textArea().requestFocusInWindow();
			owner.statusBar().setText(statusOnSuccess);
			return;
		}
		String title = baseTitle;
		int n = 1;
		while (owner.titleExists(title)) {
			title = baseTitle + " " + (++n);
		}
		if (owner.addQueryTab(title, sql)) {
			owner.statusBar().setText(statusOnSuccess);
		} else {
			owner.statusBar().setText(" Não foi possível abrir uma aba nova (limite de abas atingido).");
		}
	}

	private JMenuItem buildGenerateJoinItem(ObjNode obj) {
		String schemaName = (owner.currentSchema() != null) ? owner.currentSchema().name() : null;
		TableDetails details = owner.tableMetadataCache().get(owner.connectionManager(), schemaName, obj.name(), () -> { });
		if (details == null) {
			JMenuItem loading = new JMenuItem("Gerar JOIN (carregando estrutura...)");
			loading.setEnabled(false);
			return loading;
		}
		List<ForeignKeyInfo> fks = details.foreignKeys();
		if (fks.isEmpty()) {
			JMenuItem none = new JMenuItem("Gerar JOIN");
			none.setEnabled(false);
			none.setToolTipText("Esta tabela não tem chaves estrangeiras conhecidas.");
			return none;
		}
		if (fks.size() == 1) {
			ForeignKeyInfo fk = fks.get(0);
			return buildJoinTypeMenu(obj.name(), fk, "Gerar JOIN (" + fk.referencedTable() + ")");
		}
		JMenu submenu = new JMenu("Gerar JOIN");
		for (ForeignKeyInfo fk : fks) {
			String label = fk.referencedTable() + " (" + String.join(", ", fk.columns()) + ")";
			submenu.add(buildJoinTypeMenu(obj.name(), fk, label));
		}
		return submenu;
	}

	public List<ForeignKeyInfo> lookupForeignKeysForCompletion(String tableName) {
		if (owner.currentSchema() == null) {
			return List.of();
		}
		TableDetails details = owner.tableMetadataCache().get(owner.connectionManager(), owner.currentSchema().name(), tableName, () -> { });
		return (details != null) ? details.foreignKeys() : List.of();
	}

	private JMenu buildJoinTypeMenu(String tableName, ForeignKeyInfo fk, String label) {
		JMenu menu = new JMenu(label);
		menu.add(joinTypeItem("INNER JOIN", tableName, fk));
		menu.add(joinTypeItem("LEFT JOIN", tableName, fk));
		menu.add(joinTypeItem("RIGHT JOIN", tableName, fk));
		return menu;
	}

	private JMenuItem joinTypeItem(String joinKeyword, String tableName, ForeignKeyInfo fk) {
		JMenuItem item = new JMenuItem(joinKeyword);
		item.addActionListener(a -> insertJoinStatement(tableName, fk, joinKeyword));
		return item;
	}

	private void insertJoinStatement(String tableName, ForeignKeyInfo fk, String joinKeyword) {
		SqlEditorPane editor = owner.currentEditor();
		if (editor == null) {
			owner.statusBar().setText(" Abra uma aba de editor antes de gerar o JOIN.");
			return;
		}
		String refTable = fk.referencedTable();
		String alias = TableAliasGenerator.deriveAlias(tableName);
		String refAlias = TableAliasGenerator.deriveDistinctAlias(refTable, tableName, alias);
		List<String> cols = fk.columns();
		List<String> refCols = fk.referencedColumns();
		StringBuilder sql = new StringBuilder("SELECT * FROM ")
				.append(tableName).append(' ').append(alias).append('\n')
				.append(joinKeyword).append(' ').append(refTable).append(' ').append(refAlias)
				.append(" ON ");
		for (int i = 0; i < cols.size(); i++) {
			if (i > 0) {
				sql.append(" AND ");
			}
			sql.append(alias).append('.').append(cols.get(i))
					.append(" = ")
					.append(refAlias).append('.').append(refCols.get(i));
		}
		sql.append(';');
		insertOnNewLineBelowCursor(editor.textArea(), sql.toString());
		editor.textArea().requestFocusInWindow();
	}

	private static void insertOnNewLineBelowCursor(org.fife.ui.rsyntaxtextarea.RSyntaxTextArea textArea, String text) {
		try {
			int caret = textArea.getCaretPosition();
			int line = textArea.getLineOfOffset(caret);
			int lineEnd = textArea.getLineEndOffset(line);
			boolean lastLine = (line == textArea.getLineCount() - 1);
			String insertText = lastLine ? ("\n" + text + "\n") : (text + "\n");
			textArea.insert(insertText, lineEnd);
			textArea.setCaretPosition(Math.min(lineEnd + insertText.length(), textArea.getDocument().getLength()));
		} catch (javax.swing.text.BadLocationException ex) {
			AppLogger.warning("Falha ao inserir SQL gerado no editor", ex);
		}
	}

	private void copySelectedObjectNames() {
		TreePath[] paths = objectTree.getSelectionPaths();
		if (paths == null || paths.length == 0) {
			return;
		}
		StringBuilder sb = new StringBuilder();
		for (TreePath path : paths) {
			Object node = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
			String text = (node instanceof ObjNode obj) ? obj.name() : String.valueOf(node);
			if (sb.length() > 0) {
				sb.append('\n');
			}
			sb.append(text);
		}
		GridClipboard.setClipboard(sb.toString());
	}

	private static boolean isOpenableObject(NodeType type) {
		return type == NodeType.TABLE || type == NodeType.VIEW
				|| type == NodeType.ROUTINE || type == NodeType.TRIGGER || type == NodeType.EVENT;
	}

	public void openEditorObject(String kind, String name, TableInfo table) {
		NodeType type = switch (kind) {
			case "TABLE" -> NodeType.TABLE;
			case "VIEW" -> NodeType.VIEW;
			case "TRIGGER" -> NodeType.TRIGGER;
			case "EVENT" -> NodeType.EVENT;
			default -> NodeType.ROUTINE;
		};
		ObjNode node = new ObjNode(type, name, name, kind, table, null);
		objectNavHistory.push(node);
		showObjectProperties(node);
	}

	public void navigateBack() {
		if (!objectNavHistory.isEmpty()) {
			objectNavHistory.pop();
		}
		ObjNode previous = objectNavHistory.peek();
		if (previous != null) {
			showObjectProperties(previous);
		} else if (owner.statusBar() != null) {
			owner.statusBar().setText(" Sem objeto anterior no histórico de navegação.");
		}
	}

	private void showObjectProperties(ObjNode obj) {
		JComponent title = SelectableLabel.of(obj.name());
		title.setFont(Typography.tamanho(title.getFont(), Typography.TITULO));
		Typography.primary(title);
		JComponent sub = SelectableLabel.of(prettyKind(obj.kind()) + "  ·  " + owner.currentSchema().name());
		Runnable applySubColor = () -> Typography.tertiary(sub);
		applySubColor.run();

		JDialog dialog = new JDialog(owner, prettyKind(obj.kind()) + " - " + obj.name(), false) {
			private static final long serialVersionUID = 1L;

			@Override
			protected JRootPane createRootPane() {
				return new JRootPane() {
					private static final long serialVersionUID = 1L;

					@Override
					public void updateUI() {
						super.updateUI();
						applySubColor.run();
					}
				};
			}
		};
		dialog.setSize(560, 460);
		dialog.setLocationRelativeTo(owner);
		dialog.setLayout(new BorderLayout());

		JPanel head = new JPanel(new BorderLayout());
		head.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));
		head.add(title, BorderLayout.NORTH);
		head.add(sub, BorderLayout.SOUTH);

		JTabbedPane tabs = new JTabbedPane();
		boolean isTableLike = obj.table() != null;
		ResultTableModel colModel = null;
		ResultTableModel idxModel = null;
		ResultTableModel fkModel = null;
		if (isTableLike) {
			colModel = metadataModel("Colunas", "Coluna", "Tipo", "Nulo", "Chave", "Default", "Extra",
					"Comentário");
			tabs.addTab("Colunas", metadataGrid("Colunas", colModel, 1));
			if ("TABLE".equals(obj.kind())) {
				idxModel = metadataModel("Índices", "Índice", "Único", "Tipo", "Colunas");
				tabs.addTab("Índices", metadataGrid("Índices", idxModel));
				fkModel = metadataModel("Chaves estrangeiras", "Constraint", "Coluna(s)", "Referência",
						"Coluna(s) ref.", "On Update", "On Delete");
				tabs.addTab("Chaves estrangeiras", metadataGrid("Chaves estrangeiras", fkModel));
			}
		}

		org.fife.ui.rsyntaxtextarea.RSyntaxTextArea ddlArea =
				new org.fife.ui.rsyntaxtextarea.RSyntaxTextArea("Carregando definição...");
		SqlEditorPane.styleAsReadOnlySql(ddlArea);
		tabs.addTab("DDL", new JScrollPane(ddlArea));

		dialog.add(head, BorderLayout.NORTH);
		dialog.add(tabs, BorderLayout.CENTER);
		dialog.setVisible(true);

		if (isTableLike) {
			loadTableDetailsInto(obj, colModel, idxModel, fkModel);
		}
		loadDefinition(obj, ddlArea);
	}

	private ResultTableModel metadataModel(String title, String... columns) {
		Vector<String> names = new Vector<>(Arrays.asList(columns));
		Class<?>[] types = new Class<?>[columns.length];
		Arrays.fill(types, String.class);
		String[] nulls = new String[columns.length];
		return new ResultTableModel(names, types, nulls, nulls, nulls);
	}

	private JComponent metadataGrid(String title, ResultTableModel model) {
		String schemaName = (owner.currentSchema() != null) ? owner.currentSchema().name() : null;
		ResultGrid grid = new ResultGrid(model, owner.connectionManager(), schemaName, owner.tableMetadataCache(),
				() -> exportMetadataTable(title, model), owner::scaledPx, owner.resultRowHeightBasePx());
		return grid;
	}

	private JComponent metadataGrid(String title, ResultTableModel model, int typeColumnIndex) {
		ResultGrid grid = (ResultGrid) metadataGrid(title, model);
		TableColumn column = grid.table().getColumnModel().getColumn(typeColumnIndex);
		column.setCellRenderer(new DefaultTableCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
					boolean hasFocus, int row, int col) {
				Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, col);
				if (!isSelected && value != null) {
					c.setForeground(GridTheme.colorFor(SqlTypeKind.classify(value.toString())));
				}
				return c;
			}
		});
		return grid;
	}

	private void exportMetadataTable(String title, ResultTableModel model) {
		File file = owner.chooseSaveFile(title);
		if (file != null) {
			owner.doExport(List.of(new com.nureal.ide.resultados.exportacao.ExcelExporter.TableSheet(title, model)), file);
		}
	}

	private void loadTableDetailsInto(ObjNode obj, ResultTableModel colModel, ResultTableModel idxModel,
			ResultTableModel fkModel) {
		Tarefas.emSegundoPlano(new SwingWorker<TableDetails, Void>() {
			@Override
			protected TableDetails doInBackground() throws Exception {
				Connection conn = owner.connectionManager().getConnection();
				return owner.metadataService().loadTableDetails(conn, owner.currentSchema().name(), obj.name());
			}

			@Override
			protected void done() {
				try {
					TableDetails d = get();
					for (ColumnDetail c : d.columns()) {
						colModel.addRow(new Object[] { c.name(), c.type(), c.nullable() ? "Sim" : "Não",
								prettyKey(c.key()), c.defaultValue() == null ? "" : c.defaultValue(),
								c.extra() == null ? "" : c.extra(), c.comment() == null ? "" : c.comment() });
					}
					if (idxModel != null) {
						for (IndexInfo ix : d.indexes()) {
							idxModel.addRow(new Object[] { ix.name(), ix.unique() ? "Sim" : "Não", ix.type(),
									String.join(", ", ix.columns()) });
						}
					}
					if (fkModel != null) {
						for (ForeignKeyInfo fk : d.foreignKeys()) {
							fkModel.addRow(
									new Object[] { fk.name(), String.join(", ", fk.columns()), fk.referencedTable(),
											String.join(", ", fk.referencedColumns()), fk.onUpdate(), fk.onDelete() });
						}
					}
				} catch (Exception ex) {
					Throwable c = (ex.getCause() != null) ? ex.getCause() : ex;
					AppLogger.warning("Falha ao carregar detalhes do objeto", ex);
					owner.statusBar().setText(" Erro ao carregar detalhes: " + c.getMessage());
				}
			}
		});
	}

	private static String prettyKey(String key) {
		if (key == null) {
			return "";
		}
		return switch (key) {
		case "PRI" -> "PK";
		case "UNI" -> "Única";
		case "MUL" -> "Índice";
		default -> key;
		};
	}

	private void loadDefinition(ObjNode obj, JTextArea target) {
		Tarefas.emSegundoPlano(new SwingWorker<String, Void>() {
			@Override
			protected String doInBackground() throws Exception {
				if (!owner.connectionManager().isConnected()) {
					return "Sem conexão ativa.";
				}
				Connection conn = owner.connectionManager().getConnection();
				String sql = owner.dialect().definitionQuery(obj.kind(), obj.name());
				try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
					if (rs.next()) {
						int idx = pickDefinitionColumn(rs.getMetaData());
						String def = rs.getString(idx);
						return (def != null) ? def : "(sem definição)";
					}
					return "(sem definição)";
				}
			}

			@Override
			protected void done() {
				try {
					target.setText(get());
				} catch (Exception ex) {
					Throwable c = (ex.getCause() != null) ? ex.getCause() : ex;
					AppLogger.warning("Falha ao carregar a definição do objeto", ex);
					target.setText("Erro ao carregar a definição: " + c.getMessage());
				}
				target.setCaretPosition(0);
			}
		});
	}

	static int pickDefinitionColumn(ResultSetMetaData md) throws SQLException {
		int cols = md.getColumnCount();
		for (int i = 1; i <= cols; i++) {
			String label = md.getColumnLabel(i).toLowerCase(Locale.ROOT);
			if (label.contains("create") || label.contains("statement")) {
				return i;
			}
		}
		return cols;
	}

	/** {@code SHOW CREATE TABLE} de uma tabela — reaproveitado por {@link #generateDdl}/{@link #generateDdlHierarchy} e por {@link TableDdlHierarchyDialog}. */
	static String fetchTableDdl(Connection conn, DatabaseDialect dialect, String table) throws SQLException {
		String sql = dialect.definitionQuery("TABLE", table);
		try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
			if (rs.next()) {
				int idx = pickDefinitionColumn(rs.getMetaData());
				String def = rs.getString(idx);
				return (def != null) ? def : "-- (sem definição)";
			}
			return "-- (sem definição)";
		}
	}

	/** "Gerar DDL": {@code SHOW CREATE TABLE} SO desta tabela, direto na aba do editor — mesmo padrao sincrono de {@link #generateSelect}/etc., so que a definicao vem do banco (async por baixo). */
	private void generateDdl(ObjNode obj) {
		if (!owner.connectionManager().isConnected()) {
			owner.statusBar().setText(" Conecte-se antes de gerar o DDL.");
			return;
		}
		owner.statusBar().setText(" Carregando DDL de \"" + obj.name() + "\"...");
		Tarefas.emSegundoPlano(new SwingWorker<String, Void>() {
			@Override
			protected String doInBackground() throws Exception {
				Connection conn = owner.connectionManager().getConnection();
				return fetchTableDdl(conn, owner.dialect(), obj.name());
			}

			@Override
			protected void done() {
				try {
					String ddl = get();
					openGeneratedSqlTab("DDL " + obj.name(), ddl.stripTrailing() + ";\n",
							" DDL gerado na aba atual do editor.");
				} catch (Exception ex) {
					owner.showError("Falha ao gerar DDL", ex);
					owner.statusBar().setText(" Falha ao gerar DDL.");
				}
			}
		});
	}

	/**
	 * "Gerar DDL com hierarquia...": abre {@link TableDdlHierarchyDialog}
	 * (grafo de FK + ordenacao topologica, mesmo padrao do "Exportar com
	 * dependencias" da grade de resultados — pedido explicito do usuario:
	 * "assim como nos exports de inserts"). {@code onSendToEditor} repassa
	 * pro MESMO caminho sincrono de {@link #openGeneratedSqlTab} usado pelos
	 * outros "Gerar..." — o dialogo em si nao sabe nada de abas/editor.
	 */
	private void generateDdlHierarchy(ObjNode obj) {
		if (!owner.connectionManager().isConnected() || owner.currentSchema() == null) {
			owner.statusBar().setText(" Abra um esquema antes de gerar DDL com hierarquia.");
			return;
		}
		TableDdlHierarchyDialog.open(owner, owner.connectionManager(), owner.currentSchema().name(),
				obj.name(),
				sql -> openGeneratedSqlTab("DDL " + obj.name(), sql, " DDL com hierarquia gerado na aba atual do editor."));
	}

	private static String prettyKind(String kind) {
		return switch (kind) {
		case "TABLE" -> "Tabela";
		case "VIEW" -> "Visualização";
		case "PROCEDURE" -> "Procedure";
		case "FUNCTION" -> "Function";
		case "TRIGGER" -> "Trigger";
		default -> kind;
		};
	}

	/**
	 * Tipos de no na arvore de objetos. Visibilidade de pacote: usado por outras
	 * classes de UI da arvore, no mesmo pacote (ver {@code ui}).
	 */
	enum NodeType {
		SCHEMA, SCHEMA_PICK, CATEGORY, TABLE, VIEW, ROUTINE, TRIGGER, EVENT, COLUMN,
		EMPTY_MESSAGE
	}

	/**
	 * No da arvore: tipo, texto exibido, nome cru do objeto, o tipo para o DDL
	 * (kind, null para schema/categoria/coluna), a tabela associada quando
	 * houver e o tipo SQL da coluna (columnType, so preenchido para
	 * NodeType.COLUMN).
	 */
	record ObjNode(NodeType type, String display, String name, String kind, TableInfo table, String columnType) {
		@Override
		public String toString() {
			return display;
		}
	}
}
