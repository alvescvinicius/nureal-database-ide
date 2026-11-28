package com.nureal.ide.resultados;

import com.nureal.ide.compartilhado.designsystem.ThemeManager;
import com.nureal.ide.editor.SqlEditorPane;
import com.nureal.ide.execucao.QueryResult;
import com.nureal.ide.execucao.SqlExecutionEngine;
import com.nureal.ide.execucao.SqlStatementLabel;
import com.nureal.ide.janela.MainWindow;
import com.nureal.ide.resultados.edicao.EditableTarget;
import com.nureal.ide.resultados.edicao.GridEditController;
import com.nureal.ide.resultados.exportacao.GridExporter;
import com.nureal.ide.resultados.grade.ResultGrid;
import com.nureal.ide.resultados.grade.ResultTableModel;
import com.nureal.ide.compartilhado.designsystem.IconType;
import com.nureal.ide.compartilhado.designsystem.Icons;
import com.nureal.ide.compartilhado.designsystem.Buttons;
import com.nureal.ide.compartilhado.designsystem.NEmptyState;
import com.nureal.ide.compartilhado.designsystem.Typography;
import com.nureal.ide.compartilhado.designsystem.GridTheme;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.GridBagLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Vector;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import com.nureal.ide.compartilhado.concorrencia.AppExecutors;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatLaf;
import com.nureal.ide.resultados.exportacao.ExcelExporter;
import com.nureal.ide.ferramentas.backup.TabelaExportavel;
import com.nureal.ide.objetos.metadados.ColumnDetail;
import com.nureal.ide.objetos.metadados.TableDetails;

/**
 * Area de resultados: casca visual (abas, overlay de "executando",
 * estado vazio), a grade de cada resultado (edicao direta, paginacao sob
 * demanda via cursor) e exportacao (Excel/CSV). Extraida do
 * {@link MainWindow} (SPEC-0008 Etapa 3 — arquivo tinha passado do limite
 * de 2000 linhas que a propria spec proibe) — mesmo padrao ja usado no
 * {@link ObjectExplorerController} (colaborador com referencia de volta
 * pro MainWindow via "owner").
 * <p>
 * {@code resultsByTab}/{@code lastResults}/{@code openCursors} moraram
 * pra ca junto com a logica que os le/escreve — MainWindow ainda toca
 * alguns deles de fora (fechar aba, trocar de workspace, rodar SQL), mas
 * sempre atraves dos metodos de pacote abaixo, nunca direto no campo.
 */
public final class ResultsAreaController {

	/** Pixels de folga da barra de rolagem vertical pra considerar "perto do fim" — ver {@link #installAutoLoadOnScroll}. */
	private static final int SCROLL_LOAD_THRESHOLD_PX = 120;

	private final MainWindow owner;

	private JTabbedPane resultTabs;
	private JPanel resultsCards;
	private JButton resultsOrientationButton;
	private JComponent resultsOverlay;
	private JPanel executingCard;
	private List<QueryResult> lastResults = new ArrayList<>();
	private final Map<SqlEditorPane, List<QueryResult>> resultsByTab = new HashMap<>();
	private final List<SqlExecutionEngine.ResultCursor> openCursors = new ArrayList<>();
	/**
	 * Callback que atualiza o contador "N linhas carregadas" da
	 * {@link ResultStatusBar} de CADA resultado — guardado aqui (nao so
	 * local a {@link #buildGridPanel}) pra {@link #exportAfterEnsuringLoaded}/
	 * {@link #loadAllSequentially} conseguirem repassar pro {@link #loadAll}
	 * mesmo sendo chamados de fora do escopo onde a grade foi montada (menu
	 * de contexto da aba, "Exportar todos"). Sem isto, o "carregar tudo"
	 * disparado por um export rodava do mesmo jeito, so que com um
	 * {@code Runnable} vazio no lugar — o contador da barra de status
	 * ficava PARADO durante a carga inteira (bug relatado pelo usuario:
	 * "não mostrou que estava carregando, os números não mudavam no
	 * contador"), apesar da grade em si ir preenchendo normalmente por
	 * baixo (o {@code TableModel} atualiza sozinho, independente deste
	 * callback). Identidade (nao {@code equals()}) de proposito: mesma
	 * instancia de {@link QueryResult} associada sempre ao MESMO callback,
	 * mesmo que o valor dos campos coincida por acaso com outro resultado.
	 */
	private final Map<QueryResult, Runnable> statusRefreshByResult = new IdentityHashMap<>();
	/**
	 * Cursores com um {@link #loadAll} JA EM ANDAMENTO agora — impede um
	 * segundo {@link #loadAll} concorrente do MESMO cursor (ex.: usuario
	 * clica "Carregar tudo" na barra de status e, quase ao mesmo tempo,
	 * confirma "carregar tudo antes de exportar" no dialogo de
	 * {@link #exportAfterEnsuringLoaded}) — duas leituras do MESMO
	 * {@code ResultSet}/{@code Statement} em threads diferentes ao mesmo
	 * tempo corromperiam as duas (mesma restricao ja documentada em
	 * {@code ConnectionManager}/{@link #loadAllSequentially}).
	 */
	private final Set<SqlExecutionEngine.ResultCursor> loadingCursors = new HashSet<>();

	public ResultsAreaController(MainWindow owner) {
		this.owner = owner;
	}

	// ---------- Casca visual ----------

	public JComponent buildResultsArea() {
		resultTabs = new JTabbedPane();
		// Mesmo motivo do editorTabs (ver MainWindow#buildEditorArea): uma
		// unica linha de abas, com rolagem, em vez do padrao do Swing de
		// empilhar em varias linhas — pedido explicito do usuario.
		resultTabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
		// Sem override de tabType aqui: herda "underlined" do FlatLaf.properties
		// (redesenho "novo e leve", Fase 6) — mesma linguagem visual das abas
		// de conexao/terminal, nao mais um estilo "card" (pilula preenchida)
		// so nesta tira.
		resultTabs.putClientProperty("JTabbedPane.minimumTabWidth", 96);
		resultTabs.addMouseListener(new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				maybeShowTabMenu(e);
			}

			@Override
			public void mouseReleased(MouseEvent e) {
				maybeShowTabMenu(e);
			}
		});

		JPanel tabsPanel = new JPanel(new BorderLayout());
		tabsPanel.add(resultTabs, BorderLayout.CENTER);

		resultsCards = new JPanel(new java.awt.CardLayout());
		resultsCards.add(buildEmptyState(), "empty");
		resultsCards.add(tabsPanel, "tabs");

		JButton orientationToggle = new JButton();
		orientationToggle.addActionListener(e -> owner.toggleResultsOrientation());
		updateOrientationToggleIcon(orientationToggle);
		orientationToggle.addPropertyChangeListener("UI", e -> updateOrientationToggleIcon(orientationToggle));
		this.resultsOrientationButton = orientationToggle;

		JButton expandResultsButton = new JButton();
		Buttons.bindThemedIcon(expandResultsButton, IconType.EXPAND, 14, () -> GridTheme.MUTED_TEXT);
		expandResultsButton.setToolTipText("Expandir/recolher resultados (oculta paineis laterais)");
		expandResultsButton.addActionListener(e -> owner.toggleResultsFocusMode());

		for (JButton btn : new JButton[] { orientationToggle, expandResultsButton }) {
			Buttons.styleIconButton(btn);
		}

		// Sem o icone "Exportar todos" que ficava aqui: era um duplicado
		// exato do item "Exportar todos (uma aba por resultado)..." que ja
		// existe dentro do menu "Exportar" de CADA resultado (ver
		// ResultStatusBar) — revisao de UX pediu um unico lugar descobrivel
		// pra exportar, nao dois botoes pra mesma acao em cantos diferentes
		// da tela.
		JPanel headerIcons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
		headerIcons.setOpaque(false);
		headerIcons.add(orientationToggle);
		headerIcons.add(expandResultsButton);

		// SEM barra "RESULTADOS" separada (redesenho pedido pelo usuario:
		// "cada pixel precisa justificar sua existencia" — um titulo que so
		// repete o que a propria posicao na tela ja comunica nao ajuda em
		// nada e custava uma linha inteira de altura, tirada do editor/grade,
		// que sao os 2 componentes mais usados da sessao). As acoes da grade
		// (orientacao/expandir) vao na MESMA linha das abas via
		// "JTabbedPane.trailingComponent" (propriedade nativa do FlatLaf pra
		// isso), nao mais numa barra decorativa acima delas. So aparecem
		// junto com as proprias abas (nenhum resultado ainda -> nenhuma
		// linha de acoes tambem, ver #showEmptyState).
		resultTabs.putClientProperty("JTabbedPane.trailingComponent", headerIcons);

		JPanel panel = new JPanel(new BorderLayout());
		panel.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 8));
		panel.add(overlayStack(resultsCards), BorderLayout.CENTER);
		return panel;
	}

	/** Reaplica icone/tooltip do botao de orientacao — chamado por {@code MainWindow#toggleResultsOrientation}. */
	public void refreshOrientationIcon() {
		if (resultsOrientationButton != null) {
			updateOrientationToggleIcon(resultsOrientationButton);
		}
	}

	private void updateOrientationToggleIcon(JButton button) {
		button.setIcon(owner.resultsVertical ? Icons.get(IconType.PANEL_LEFT, 14, GridTheme.MUTED_TEXT)
				: Icons.get(IconType.PANEL_BOTTOM, 14, GridTheme.MUTED_TEXT));
		button.setToolTipText(owner.resultsVertical ? "Mudar para resultados embaixo do editor (horizontal)"
				: "Mudar para resultados ao lado do editor (vertical)");
	}

	/** Empilha o conteudo dos resultados e um overlay de "carregando" por cima. */
	/** Margem MINIMA (px) do card flutuante "Executando..." ate a borda da area de resultados — ver {@link #overlayStack}. */
	private static final int EXECUTING_CARD_MARGIN_PX = 16;

	/**
	 * Empilha o conteudo dos resultados com o indicador "Executando..." POR
	 * CIMA, mas so do TAMANHO PROPRIO dele — CENTRALIZADO na area de
	 * resultados (pedido explicito do usuario: "deveria ficar centralizado
	 * no resultados, nao no canto"; antes ficava fixo no canto inferior
	 * direito), nao mais cobrindo a area de resultados inteira — antes
	 * DISTO (revisao anterior), rodar uma instrucao bloqueava clique em
	 * QUALQUER coisa na area de resultados (outras abas de resultado ja
	 * prontas, botoes do rodape da grade, etc.), nao so na consulta que
	 * estava rodando de fato (bug relatado pelo usuario: "cobre a area
	 * toda, nao so a consulta atual"). Como o card so ocupa o proprio
	 * tamanho preferido (nao a tela inteira), cliques fora dele chegam
	 * direto no conteudo por tras — sem precisar de nenhum "bloqueio" de
	 * mouse explicito (ver {@link #buildResultsOverlay}, que tinha um
	 * {@code MouseAdapter} vazio so pra isso, removido).
	 */
	private JComponent overlayStack(JComponent content) {
		resultsOverlay = buildResultsOverlay();
		JPanel stack = new JPanel(null) {
			private static final long serialVersionUID = 1L;

			@Override
			public void doLayout() {
				content.setBounds(0, 0, getWidth(), getHeight());
				Dimension pref = resultsOverlay.getPreferredSize();
				int x = Math.max(EXECUTING_CARD_MARGIN_PX, (getWidth() - pref.width) / 2);
				int y = Math.max(EXECUTING_CARD_MARGIN_PX, (getHeight() - pref.height) / 2);
				resultsOverlay.setBounds(x, y, pref.width, pref.height);
			}
		};
		stack.add(resultsOverlay);
		stack.add(content);
		stack.setComponentZOrder(resultsOverlay, 0); // overlay no topo
		return stack;
	}

	/** Card flutuante com spinner e botao Cancelar, escondido por padrao — ver {@link #overlayStack}. */
	private JComponent buildResultsOverlay() {
		JLabel label = new JLabel("Executando consulta...");
		label.setAlignmentX(Component.CENTER_ALIGNMENT);
		label.setFont(label.getFont().deriveFont(13f));
		Typography.primary(label);

		JProgressBar spinner = new JProgressBar();
		spinner.setIndeterminate(true);
		spinner.setPreferredSize(new Dimension(200, 6));
		spinner.setMaximumSize(new Dimension(200, 6));
		spinner.setAlignmentX(Component.CENTER_ALIGNMENT);

		JButton cancel = new JButton("Cancelar");
		cancel.setAlignmentX(Component.CENTER_ALIGNMENT);
		cancel.addActionListener(e -> cancelExecution());
		Buttons.styleSecondary(cancel);

		JPanel card = new JPanel();
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0xEBEDEF)),
				BorderFactory.createEmptyBorder(18, 28, 18, 28)));
		card.add(label);
		card.add(Box.createVerticalStrut(12));
		card.add(spinner);
		card.add(Box.createVerticalStrut(14));
		card.add(cancel);
		executingCard = card;

		JPanel overlay = new JPanel(new GridBagLayout()) {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics g) {
				g.setColor(FlatLaf.isLafDark() ? new Color(10, 11, 13, 190) : new Color(244, 245, 247, 205));
				g.fillRect(0, 0, getWidth(), getHeight());
				super.paintComponent(g);
			}
		};
		overlay.setOpaque(false);
		overlay.add(card);
		overlay.setVisible(false);
		styleExecutingOverlay();
		return overlay;
	}

	/**
	 * Cores do card "Executando consulta..." — reaplicadas sempre que o
	 * overlay for exibido (ver {@link #showExecuting}) e tambem por
	 * {@code MainWindow#toggleTheme}, pegando o tema ATUAL.
	 */
	public void styleExecutingOverlay() {
		if (executingCard == null) {
			return;
		}
		executingCard.setBackground(ThemeManager.cardBackground());
		executingCard.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createLineBorder(ThemeManager.cardBorder()),
				BorderFactory.createEmptyBorder(18, 28, 18, 28)));
	}

	public void showExecuting(boolean executing) {
		if (resultsOverlay != null) {
			if (executing) {
				styleExecutingOverlay();
			}
			resultsOverlay.setVisible(executing);
			resultsOverlay.repaint();
		}
	}

	/** Cancela de fato a instrucao em execucao (Statement.cancel) e o worker DO TERMINAL ATUAL — ver {@code MainWindow#cancelExecution}. */
	private void cancelExecution() {
		owner.statusBar().setText(" Cancelando execucao...");
		owner.cancelExecution(owner.currentEditor());
	}

	/**
	 * NEmptyState (design system): ponto UNICO da receita "icone + titulo +
	 * subtitulo" — antes esta era uma de 4 copias praticamente identicas
	 * (achado numa auditoria pedida pelo usuario), ja divergida das outras
	 * 3 (icone 46px em vez de 40, espacamento 12/4 em vez de 10/2, fonte do
	 * titulo 14f em vez de 13f, e faltava {@code setOpaque(false)} no
	 * painel central — um retangulo de fundo fora do tema podia aparecer
	 * atras do icone/texto, ja que {@code JPanel} e opaco por padrao).
	 */
	private JComponent buildEmptyState() {
		return NEmptyState.of(IconType.TABLE, "Execute uma consulta para ver os resultados",
				"Os resultados da consulta aparecerao aqui");
	}

	private void showEmptyState() {
		((java.awt.CardLayout) resultsCards.getLayout()).show(resultsCards, "empty");
	}

	private void showResultsCard() {
		((java.awt.CardLayout) resultsCards.getLayout()).show(resultsCards, "tabs");
	}

	// ---------- Exibicao dos resultados ----------

	public void showResultsForActiveEditor() {
		SqlEditorPane editor = owner.currentEditor();
		List<QueryResult> results = (editor == null) ? null : resultsByTab.get(editor);
		if (results == null) {
			lastResults = new ArrayList<>();
			resultTabs.removeAll();
			showEmptyState();
			return;
		}
		showResults(results);
	}

	/** Reconstroi a aba de resultados atual (mesmos dados) — chamado apos zoom/densidade mudar. */
	public void reshowIfVisible() {
		if (resultTabs != null && resultTabs.getTabCount() > 0) {
			showResults(lastResults);
		}
	}

	public void showResults(List<QueryResult> results) {
		this.lastResults = results;
		resultTabs.removeAll();
		boolean error = false;
		int grids = 0;
		for (QueryResult r : results) {
			JComponent content;
			if (r.model() != null) {
				if (r.cursor() != null && !r.cursor().exhausted && !openCursors.contains(r.cursor())) {
					openCursors.add(r.cursor());
				}
				content = buildGridPanel(r);
				grids++;
			} else {
				JTextArea area = new JTextArea(r.message() + "\n\n(executado em " + r.execMs() + " ms)");
				area.setEditable(false);
				content = new JScrollPane(area);
			}
			resultTabs.addTab(r.title(), content);
			int idx = resultTabs.getTabCount() - 1;
			resultTabs.setToolTipTextAt(idx, MainWindow.sqlTooltip(r.sql()));
			// Icone/cor de apoio por tipo de instrucao (SELECT/UPDATE/INSERT/
			// DELETE/CREATE TABLE) — identifica o tipo de operacao sem
			// precisar ler o nome da aba inteiro. Erro sobrescreve pro icone
			// de erro (vermelho), independente do tipo: uma instrucao que
			// falhou e mais importante de notar do que o que ela TENTAVA
			// fazer.
			SqlStatementLabel.Kind kind = SqlStatementLabel.kindOf(r.sql());
			IconType tabIcon = r.error() ? IconType.ERROR : SqlStatementLabel.iconFor(kind);
			Color tabColor = r.error() ? GridTheme.ACCENT_ERROR : SqlStatementLabel.colorFor(kind);
			resultTabs.setIconAt(idx, Icons.get(tabIcon, 13, tabColor));
			error = error || r.error();
		}
		if (resultTabs.getTabCount() > 0) {
			resultTabs.setSelectedIndex(0);
			showResultsCard();
		} else {
			showEmptyState();
		}
		owner.statusBar().setText(" " + results.size() + " instrucao(oes) executada(s), " + grids + " com resultado"
				+ (error ? " - parou em erro" : ""));
	}

	/**
	 * Guarda/esquece os resultados de UMA aba de SQL — ver
	 * {@code Conexao#tabResults}/{@code MainWindow#closeQueryTab}.
	 * <p>
	 * Esquecer TAMBEM fecha e destrava (ver {@link #openCursors}) qualquer
	 * cursor de paginacao ainda aberto entre os resultados desta aba — vazamento
	 * de memoria encontrado numa auditoria pedida pelo usuario: fechar uma
	 * aba que tinha um resultado grande NAO totalmente carregado (cursor
	 * ainda aberto, ver {@code SqlExecutionEngine.ResultCursor}) nunca
	 * fechava esse {@code Statement}/{@code ResultSet} nem tirava o cursor
	 * de {@link #openCursors} — a UNICA rotina que fechava cursores
	 * (#closeOpenCursors) so roda ao trocar de esquema/rodar de novo/fechar
	 * a janela, nunca ao fechar UMA aba especifica. Em uma sessao longa
	 * abrindo/fechando muitas abas com resultados grandes nao totalmente
	 * carregados, {@link #openCursors} so crescia, prendendo cada
	 * {@code ResultTableModel}/{@code Statement} pra sempre, mesmo com a aba
	 * ja fechada havia muito tempo.
	 */
	public void forgetTab(SqlEditorPane tab) {
		List<QueryResult> results = resultsByTab.remove(tab);
		if (results == null) {
			return;
		}
		List<SqlExecutionEngine.ResultCursor> toClose = new ArrayList<>();
		for (QueryResult r : results) {
			statusRefreshByResult.remove(r);
			SqlExecutionEngine.ResultCursor cursor = r.cursor();
			if (cursor != null && openCursors.remove(cursor)) {
				cursor.exhausted = true;
				toClose.add(cursor);
			}
		}
		closeInBackground(toClose);
	}

	/**
	 * Tira desta aba os cursores ainda abertos e devolve-os para quem vai
	 * executar de novo nela fecha-los NA MESMA thread da execucao, antes da
	 * nova instrucao (mesma conexao: fechar em paralelo com a execucao
	 * nova nao e seguro). Cursores de OUTRAS abas continuam intactos — antes,
	 * executar num terminal fechava a paginacao de todos os outros.
	 */
	public List<SqlExecutionEngine.ResultCursor> detachCursors(SqlEditorPane tab) {
		List<SqlExecutionEngine.ResultCursor> detached = new ArrayList<>();
		List<QueryResult> results = resultsByTab.get(tab);
		if (results == null) {
			return detached;
		}
		for (QueryResult r : results) {
			SqlExecutionEngine.ResultCursor cursor = r.cursor();
			if (cursor != null && openCursors.remove(cursor)) {
				cursor.exhausted = true;
				detached.add(cursor);
			}
		}
		return detached;
	}

	/** Fecha cursores fora da EDT (fechar pode ir ao servidor: cursor do MySQL, COMMIT da leitura no Postgres). */
	static void closeInBackground(List<SqlExecutionEngine.ResultCursor> cursors) {
		if (cursors.isEmpty()) {
			return;
		}
		AppExecutors.QUERIES.execute(() -> cursors.forEach(SqlExecutionEngine.ResultCursor::close));
	}

	public void rememberTab(SqlEditorPane tab, List<QueryResult> results) {
		resultsByTab.put(tab, results);
	}

	public List<QueryResult> resultsFor(SqlEditorPane tab) {
		return resultsByTab.get(tab);
	}

	/**
	 * Painel de grade de uma aba de resultado: monta {@link ResultGrid} +
	 * {@link ResultStatusBar} atraves de {@link ResultView}. So decide OS
	 * CALLBACKS que dependem do ciclo de vida do cursor JDBC (paginacao/
	 * leitura, responsabilidade sua, nao da grade nem da barra) — nenhuma
	 * logica de layout do resultado mora aqui.
	 */
	private JComponent buildGridPanel(QueryResult r) {
		ResultTableModel model = (ResultTableModel) r.model();
		// Esquema de ONDE os dados vieram (nao o ativo agora): a grade e
		// redesenhada ao trocar de aba/tema, e editar/inspecionar com o
		// esquema ativo podia gravar na tabela de mesmo nome de OUTRO esquema.
		String schemaName = resultSchema(model);
		ResultGrid grid = new ResultGrid(model, owner.connectionManager(), schemaName, owner.tableMetadataCache(),
				() -> exportResult(r), owner::scaledPx, owner.resultRowHeightBasePx());

		ResultStatusBar resultStatusBar = new ResultStatusBar();
		grid.keepSelectionOnFocusTo(resultStatusBar.asComponent());
		Runnable refresh = () -> resultStatusBar.refresh(r.model().getRowCount(), r.execMs(), r.fetchMs(),
				r.cursor() != null && !r.cursor().exhausted);
		// Guardado pra #exportAfterEnsuringLoaded/#loadAllSequentially
		// conseguirem repassar pro #loadAll mesmo chamando de fora deste
		// metodo — ver javadoc de #statusRefreshByResult.
		statusRefreshByResult.put(r, refresh);
		// Um UNICO "ocupado" compartilhado entre paginacao (auto-scroll/
		// "carregar tudo") e a contagem exata (ver #showExactTotal) — as duas
		// leem do MESMO Statement/Connection deste resultado (ver
		// SqlExecutionEngine.ResultCursor#st), entao nunca podem rodar ao
		// mesmo tempo uma da outra.
		boolean[] busy = { false };
		// Worker do "Carregar tudo" EM ANDAMENTO, se houver — guardado pra
		// poder cancelar (ver abaixo: o MESMO botao vira "Cancelar" enquanto
		// ocupado, pedido explicito do usuario, "preciso de um botao
		// cancelar quando estiver carregando tudo"). null quando nao ha
		// nenhum carregamento rodando agora para ESTE resultado.
		SwingWorker<?, ?>[] loadAllWorker = { null };
		resultStatusBar.onLoadAll(() -> {
			if (busy[0]) {
				// Ja esta carregando: este clique e o botao "Cancelar" (ver
				// ResultStatusBar#setLoadAllBusy, que troca o texto/mantem o
				// botao clicavel enquanto ocupado).
				if (loadAllWorker[0] != null) {
					loadAllWorker[0].cancel(true);
				}
				return;
			}
			// So avisa quando ja da pra saber, por evidencia (nao suposicao),
			// que o resultado e grande: o total real e desconhecido ate
			// carregar tudo (ou pedir "Ver total exato", que pode ser lento
			// — ver seu javadoc), mas ja ter mais que
			// LOAD_ALL_WARN_THRESHOLD_ROWS linhas CARREGADAS (varias paginas
			// automaticas via rolagem, ou um "Carregar tudo" anterior nesta
			// mesma grade) e sinal suficiente de que o resto pode ser grande
			// tambem — pedido explicito do usuario ("aviso de confirmacao
			// para resultados muito grandes").
			if (r.model().getRowCount() >= LOAD_ALL_WARN_THRESHOLD_ROWS && !confirmLoadAll()) {
				return;
			}
			busy[0] = true;
			resultStatusBar.setLoadAllBusy(true);
			loadAllWorker[0] = loadAll(r, () -> {
				refresh.run();
				// loadAll so termina de verdade quando o cursor esgota OU o
				// carregamento e cancelado (ver #loadAll); ate la cada
				// "chunk" publicado chama refresh tambem, entao so libera o
				// "ocupado" quando o cursor JA estiver esgotado/fechado (nao
				// no meio do caminho).
				if (r.cursor() == null || r.cursor().exhausted) {
					busy[0] = false;
					resultStatusBar.setLoadAllBusy(false);
					loadAllWorker[0] = null;
				}
			});
		});
		installAutoLoadOnScroll(grid, r, refresh, busy);
		resultStatusBar.onShowExactTotal(() -> showExactTotal(r, resultStatusBar, busy));
		resultStatusBar.onExportThis(() -> exportResult(r));
		resultStatusBar.onExportAll(this::exportAll);
		resultStatusBar.onExportCsv(() -> exportAfterEnsuringLoaded(r, () -> exportResultCsv(grid.table(), r.title())));
		resultStatusBar.onExportJson(
				() -> exportAfterEnsuringLoaded(r, () -> exportResultJson(grid.table(), r.title())));
		grid.onSelectionSummary(resultStatusBar::updateSelectionSummary);
		refresh.run();

		wireGridEditing(grid, resultStatusBar, model, schemaName);

		return new ResultView(grid, resultStatusBar).asComponent();
	}

	/**
	 * Rolagem perto do fim da grade busca a proxima pagina sozinha — pedido
	 * explicito do usuario na revisao de UX ("queria eliminar esses botoes
	 * no final da tela para dar impressao de continuidade"): antes disso a
	 * UNICA forma de ver mais linhas era clicar em "Carregar mais N", um
	 * botao permanente no rodape. {@code busy[0]} (compartilhado com
	 * "Carregar tudo" e "Ver total exato", ver {@link #buildGridPanel})
	 * evita disparar duas leituras ao mesmo tempo no MESMO cursor/conexao —
	 * o evento de rolagem dispara varias vezes enquanto o usuario arrasta a
	 * barra, e uma pagina/contagem so pode estar em andamento por vez.
	 */
	private void installAutoLoadOnScroll(ResultGrid grid, QueryResult r, Runnable refresh, boolean[] busy) {
		JScrollPane scroll = grid.scrollPane();
		if (scroll == null) {
			return;
		}
		scroll.getVerticalScrollBar().addAdjustmentListener(e -> {
			if (busy[0]) {
				return;
			}
			SqlExecutionEngine.ResultCursor cursor = r.cursor();
			if (cursor == null || cursor.exhausted) {
				return;
			}
			java.awt.Adjustable bar = e.getAdjustable();
			boolean nearBottom = bar.getValue() + bar.getVisibleAmount() >= bar.getMaximum() - SCROLL_LOAD_THRESHOLD_PX;
			if (!nearBottom) {
				return;
			}
			busy[0] = true;
			loadPage(r, SqlExecutionEngine.PAGE_SIZE, () -> {
				busy[0] = false;
				refresh.run();
			});
		});
	}

	/**
	 * "Ver total exato" (ver {@code ResultStatusBar#onShowExactTotal}): roda
	 * {@code SELECT COUNT(*) FROM (<sql original>) AS contagem} — respeita
	 * filtros/joins/agrupamentos da consulta original, ao contrario de so
	 * contar linhas visiveis na grade — numa NOVA {@link Statement}, na
	 * MESMA {@link Connection} do cursor original (ver
	 * {@code SqlExecutionEngine.ResultCursor#st}). Deliberadamente opt-in
	 * (nunca automatico): pode ser lenta em tabela grande, por isso um
	 * botao, nao um calculo em toda pagina carregada.
	 * <p>
	 * {@code busy[0]} garante que isto nunca roda ao mesmo tempo que uma
	 * pagina sendo carregada do MESMO cursor (ver {@link #installAutoLoadOnScroll}/
	 * {@link #loadAll}) — duas leituras simultaneas na mesma {@link Connection}
	 * JDBC nao sao seguras em geral.
	 */
	private void showExactTotal(QueryResult r, ResultStatusBar resultStatusBar, boolean[] busy) {
		SqlExecutionEngine.ResultCursor cursor = r.cursor();
		if (cursor == null || busy[0]) {
			return;
		}
		String sql = r.sql().strip();
		if (sql.endsWith(";")) {
			sql = sql.substring(0, sql.length() - 1);
		}
		// Quebras de linha em volta: um comentario de linha no fim da consulta
		// ("... -- obs") engolia o ") AS contagem_ide" e a contagem dava erro
		// de sintaxe.
		String countSql = "SELECT COUNT(*) FROM (\n" + sql + "\n) AS contagem_ide";
		busy[0] = true;
		resultStatusBar.setExactTotalBusy(true);
		AppExecutors.QUERIES.execute(new SwingWorker<Long, Void>() {
			@Override
			protected Long doInBackground() throws SQLException {
				try (Statement st = cursor.st.getConnection().createStatement();
						ResultSet rs = st.executeQuery(countSql)) {
					return rs.next() ? rs.getLong(1) : null;
				}
			}

			@Override
			protected void done() {
				busy[0] = false;
				resultStatusBar.setExactTotalBusy(false);
				try {
					Long total = get();
					if (total != null) {
						resultStatusBar.showExactTotal(total);
					}
				} catch (Exception ex) {
					com.nureal.ide.compartilhado.log.AppLogger.warning("Falha ao contar o total exato do resultado", ex);
					owner.statusBar().setText(" Nao foi possivel contar o total exato: "
							+ ((ex.getCause() != null) ? ex.getCause().getMessage() : ex.getMessage()));
				}
			}
		});
	}

	// ---------- Edicao direta na grade (update/insert/delete) ----------

	/**
	 * Liga os botoes de edicao da barra de resultado a {@link GridEditController}
	 * da grade, e tenta habilitar a edicao em si (ver {@link #tryEnableEditing}).
	 */
	private void wireGridEditing(ResultGrid grid, ResultStatusBar resultStatusBar, ResultTableModel model,
			String schemaName) {
		GridEditController editController = grid.editController();

		Runnable refreshEditUi = () -> {
			resultStatusBar.updatePendingState(editController.pendingCount(), grid.selectedModelRows().length > 0);
			// "Ver como registro" precisa alternar entre campo so-leitura e
			// campo editavel no mesmo instante em que o modo de edicao
			// liga/desliga, mesmo se essa visao ja estiver aberta (nao so na
			// proxima vez que o usuario marcar o checkbox).
			grid.refreshRecordView();
		};
		editController.setOnChange(refreshEditUi);
		grid.table().getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				refreshEditUi.run();
			}
		});

		resultStatusBar.onToggleEditMode(() -> {
			if (editController.isEditModeOn()) {
				if (editController.hasPendingChanges()) {
					JOptionPane.showMessageDialog(owner,
							"Salve ou descarte as alteracoes pendentes antes de desativar o modo de edicao.",
							"Modo de edicao", JOptionPane.WARNING_MESSAGE);
					return;
				}
				editController.setEditModeOn(false);
			} else {
				editController.setEditModeOn(true);
			}
			resultStatusBar.setEditModeOn(editController.isEditModeOn());
			refreshEditUi.run();
		});

		resultStatusBar.onAddRow(grid::addNewRowAndReveal);
		resultStatusBar.onDeleteRows(() -> {
			int[] rows = grid.selectedModelRows();
			if (rows.length > 0) {
				editController.markForDelete(rows);
				grid.table().repaint();
			}
		});
		resultStatusBar.onDiscardChanges(() -> {
			editController.discardAll();
			grid.table().repaint();
		});
		resultStatusBar.onSaveChanges(() -> applyPendingChanges(editController, grid, resultStatusBar, refreshEditUi));
		resultStatusBar.onGenerateSql(() -> showPendingSql(editController, grid));

		tryEnableEditing(schemaName, model, () -> {
			resultStatusBar.showEditControls(true);
			resultStatusBar.setEditModeOn(false);
			refreshEditUi.run();
		});
	}

	/**
	 * So habilita a edicao quando TODAS as colunas com tabela de origem
	 * conhecida apontam para a MESMA tabela (SELECT simples, sem JOIN — ver
	 * {@link #uniqueSourceTable}) e essa tabela tem ao menos uma coluna de PK
	 * PRESENTE no resultado.
	 */
	private void tryEnableEditing(String schemaName, ResultTableModel model, Runnable onEnabled) {
		if (schemaName == null) {
			return; // workspace "sem conexao" (SCRATCH) nunca tem metadados de tabela
		}
		String table = uniqueSourceTable(model);
		if (table == null) {
			return;
		}
		TableDetails details = owner.tableMetadataCache().get(owner.connectionManager(), schemaName, table,
				() -> tryEnableEditing(schemaName, model, onEnabled));
		if (details == null) {
			return; // ainda carregando; o callback acima tenta de novo quando terminar
		}
		EditableTarget target = buildEditableTarget(model, schemaName, table, details);
		if (target == null) {
			return; // sem PK conhecida presente no resultado
		}
		model.editController().enable(target);
		onEnabled.run();
	}

	/**
	 * Esquema de origem do resultado: o que o driver informa para as colunas
	 * (se for um so), senao o esquema em que a consulta rodou, senao o ativo.
	 */
	private String resultSchema(ResultTableModel model) {
		String fromColumns = null;
		boolean mixed = false;
		for (int c = 0; c < model.getColumnCount(); c++) {
			String s = model.sourceSchema(c);
			if (s == null || model.sourceTable(c) == null || model.sourceTable(c).isBlank()) {
				continue;
			}
			if (fromColumns == null) {
				fromColumns = s;
			} else if (!fromColumns.equalsIgnoreCase(s)) {
				mixed = true;
			}
		}
		if (fromColumns != null && !mixed) {
			return fromColumns;
		}
		if (model.originSchema() != null) {
			return model.originSchema();
		}
		return (owner.currentSchema() != null) ? owner.currentSchema().name() : null;
	}

	/**
	 * A UNICA tabela fisica de origem entre as colunas do resultado, ou
	 * {@code null} se houver mais de uma (JOIN — inclusive duas tabelas de
	 * MESMO nome em esquemas diferentes) ou nenhuma.
	 */
	private static String uniqueSourceTable(ResultTableModel model) {
		String table = null;
		String schema = null;
		for (int c = 0; c < model.getColumnCount(); c++) {
			String t = model.sourceTable(c);
			if (t == null || t.isBlank()) {
				continue;
			}
			String s = model.sourceSchema(c);
			if (table == null) {
				table = t;
				schema = s;
			} else if (!table.equalsIgnoreCase(t)
					|| (schema != null && s != null && !schema.equalsIgnoreCase(s))) {
				return null;
			}
		}
		return table;
	}

	private static EditableTarget buildEditableTarget(ResultTableModel model, String schema, String table,
			TableDetails details) {
		Set<String> pkNames = new HashSet<>();
		for (ColumnDetail col : details.columns()) {
			if ("PRI".equalsIgnoreCase(col.key())) {
				pkNames.add(col.name().toLowerCase(Locale.ROOT));
			}
		}
		if (pkNames.isEmpty()) {
			return null;
		}
		List<Integer> pkModelColumns = new ArrayList<>();
		List<Integer> editableColumns = new ArrayList<>();
		Set<String> pkNamesPresent = new HashSet<>();
		for (int c = 0; c < model.getColumnCount(); c++) {
			String realCol = model.realColumnName(c);
			String sourceTable = model.sourceTable(c);
			if (realCol == null || sourceTable == null || !sourceTable.equalsIgnoreCase(table)) {
				continue;
			}
			editableColumns.add(c);
			String key = realCol.toLowerCase(Locale.ROOT);
			if (pkNames.contains(key) && pkNamesPresent.add(key)) {
				pkModelColumns.add(c);
			}
		}
		if (pkNamesPresent.size() != pkNames.size()) {
			// A PK (ou parte de uma PK composta) nao esta no resultado. Com
			// uma PK composta parcial, o WHERE do UPDATE/DELETE identificaria
			// VARIAS linhas de uma vez — melhor nao habilitar a edicao.
			return null;
		}
		return new EditableTarget(schema, table, pkModelColumns, editableColumns);
	}

	/**
	 * "Gerar SQL" da grade: mostra o UPDATE/INSERT/DELETE das alteracoes
	 * pendentes com os valores, sem gravar nada (as alteracoes continuam
	 * pendentes). Da para copiar ou abrir numa aba nova do editor.
	 */
	private void showPendingSql(GridEditController editController, ResultGrid grid) {
		if (grid.table().isEditing()) {
			grid.table().getCellEditor().stopCellEditing(); // inclui a celula ainda em edicao
		}
		List<String> statements = editController.pendingScript(owner.connectionManager().dialect());
		if (statements.isEmpty()) {
			owner.statusBar().setText(" Nenhuma alteracao pendente para gerar SQL.");
			return;
		}
		EditableTarget target = editController.target();
		String where = (target.schema() != null ? target.schema() + "." : "") + target.table();
		String sql = "-- Alteracoes pendentes em " + where + " (NAO salvas no banco)\n"
				+ String.join("\n", statements) + "\n";

		org.fife.ui.rsyntaxtextarea.RSyntaxTextArea area = new org.fife.ui.rsyntaxtextarea.RSyntaxTextArea(sql);
		com.nureal.ide.editor.SqlEditorPane.styleAsReadOnlySql(area);
		area.setText(sql);
		area.setCaretPosition(0);
		JScrollPane scroll = new JScrollPane(area);
		scroll.setPreferredSize(new java.awt.Dimension(owner.scaledPx(760), owner.scaledPx(300)));

		javax.swing.JDialog dialog = new javax.swing.JDialog(owner,
				"SQL das alteracoes (" + statements.size() + " instrucao(oes))", true);
		JButton copy = new JButton("Copiar");
		copy.addActionListener(e -> {
			java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
					.setContents(new java.awt.datatransfer.StringSelection(sql), null);
			owner.statusBar().setText(" SQL das alteracoes copiado.");
			dialog.dispose();
		});
		JButton openTab = new JButton("Abrir em nova aba");
		openTab.addActionListener(e -> {
			String title = "Alteracoes " + target.table();
			int n = 1;
			while (owner.titleExists(title)) {
				title = "Alteracoes " + target.table() + " " + (++n);
			}
			if (owner.addQueryTab(title, sql)) {
				owner.statusBar().setText(" SQL das alteracoes aberto numa aba nova (nada foi salvo no banco).");
			}
			dialog.dispose();
		});
		JButton close = new JButton("Fechar");
		close.addActionListener(e -> dialog.dispose());
		Buttons.stylePrimary(copy);
		JPanel buttons = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));
		buttons.add(close);
		buttons.add(openTab);
		buttons.add(copy);
		JLabel note = new JLabel("As alteracoes continuam pendentes na grade; use \"Salvar alteracoes\" para gravar.");
		note.setForeground(GridTheme.MUTED_TEXT);
		JPanel south = new JPanel(new BorderLayout(0, 8));
		south.add(note, BorderLayout.NORTH);
		south.add(buttons, BorderLayout.SOUTH);
		JPanel content = new JPanel(new BorderLayout(0, 10));
		content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
		content.add(scroll, BorderLayout.CENTER);
		content.add(south, BorderLayout.SOUTH);
		dialog.setContentPane(content);
		dialog.getRootPane().setDefaultButton(copy);
		dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
				javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
				javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
		dialog.setVisible(true);
	}

	/** Pede confirmacao e aplica tudo que esta pendente numa unica transacao (ver {@link GridEditController#apply}). */
	private void applyPendingChanges(GridEditController editController, ResultGrid grid,
			ResultStatusBar resultStatusBar, Runnable refreshEditUi) {
		if (!editController.hasPendingChanges()) {
			return;
		}
		if (!owner.connectionManager().isConnected()) {
			owner.statusBar().setText(" Conecte-se a uma base antes de salvar alteracoes.");
			return;
		}
		int pending = editController.pendingCount();
		int ok = JOptionPane.showConfirmDialog(owner,
				"Salvar " + pending + " alteracao(oes) pendente(s) na tabela \"" + editController.target().table()
						+ "\"?\nIsto grava direto no banco (uma unica transacao; tudo ou nada).",
				"Salvar alteracoes", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
		if (ok != JOptionPane.YES_OPTION) {
			return;
		}
		com.nureal.ide.conexao.ConexaoAtivaPort mgr = owner.connectionManager();
		com.nureal.ide.dialeto.DatabaseDialect dialect = mgr.dialect();
		resultStatusBar.setEditBusy(true);
		editController.setApplyInProgress(true);
		SwingWorker<GridEditController.ApplyResult, Void> worker = new SwingWorker<>() {
			@Override
			protected GridEditController.ApplyResult doInBackground() throws SQLException {
				// getConnection() fora da EDT: testa e renova a conexao se ela
				// tiver caido por ociosidade, antes de gravar.
				return editController.apply(mgr.getConnection(), dialect);
			}

			@Override
			protected void done() {
				resultStatusBar.setEditBusy(false);
				editController.setApplyInProgress(false);
				try {
					GridEditController.ApplyResult result = get();
					owner.statusBar().setText(" Alteracoes salvas: " + result.inserted() + " inserida(s), "
							+ result.updated() + " atualizada(s), " + result.deleted() + " excluida(s).");
					grid.table().repaint();
				} catch (Exception ex) {
					owner.showError("Falha ao salvar as alteracoes da grade", ex);
				} finally {
					refreshEditUi.run();
				}
			}
		};
		worker.execute();
	}

	// ---------- Paginacao sob demanda ----------

	/** Le ate {@code max} linhas do cursor em segundo plano e entao chama {@code refresh}. */
	private void loadPage(QueryResult r, int max, Runnable refresh) {
		SqlExecutionEngine.ResultCursor c = r.cursor();
		if (c == null || c.exhausted) {
			return;
		}
		AppExecutors.QUERIES.execute(new SwingWorker<List<Vector<Object>>, Void>() {
			@Override
			protected List<Vector<Object>> doInBackground() throws SQLException {
				int cols = r.model().getColumnCount();
				List<Vector<Object>> rows = new ArrayList<>();
				try {
					while (rows.size() < max && c.rs.next()) {
						Vector<Object> row = new Vector<>(cols);
						for (int i = 1; i <= cols; i++) {
							row.add(c.rs.getObject(i));
						}
						rows.add(row);
					}
				} catch (SQLException ex) {
					c.close();
					throw ex;
				}
				if (rows.size() < max) {
					// Fim do resultado: fecha aqui, fora da EDT (pode ir ao servidor).
					c.close();
				}
				return rows;
			}

			@Override
			protected void done() {
				// A aba pode ter sido fechada (ver MainWindow#closeOpenCursors)
				// enquanto esta consulta em segundo plano ainda rodava — nesse
				// caso o cursor ja foi removido de openCursors, e aplicar o
				// resultado mutaria um ResultTableModel que ninguem mais exibe.
				if (!openCursors.contains(c)) {
					return;
				}
				try {
					List<Vector<Object>> rows = get();
					int before = r.model().getRowCount();
					// addRows (nao addRow em loop): UM evento de mudanca pra
					// pagina inteira, nao um por linha.
					r.model().addRows(rows);
					r.model().editController().onRowsAppended(before);
					if (rows.size() < max) {
						c.exhausted = true;
						openCursors.remove(c);
					}
				} catch (Exception ex) {
					Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
					com.nureal.ide.compartilhado.log.AppLogger.warning("Falha ao carregar mais linhas", ex);
					c.exhausted = true;
					openCursors.remove(c);
					owner.statusBar().setText(" Erro ao carregar mais linhas: " + cause.getMessage());
				}
				refresh.run();
			}
		});
	}

	/**
	 * Tamanho do BLOCO lido de cada vez por {@link #loadAll} — le e publica
	 * em lotes deste tamanho (nao linha a linha), pra dar um ritmo previsivel
	 * de atualizacao da grade em resultados muito grandes: cada lote vira
	 * UMA insercao em massa no modelo (ver {@link ResultTableModel#addRows})
	 * e UM refresh da barra de status, em vez de depender so do agrupamento
	 * implicito (e imprevisivel, varia conforme a velocidade relativa do
	 * banco vs. da EDT) que o proprio {@code SwingWorker#publish} ja faz
	 * quando chamado linha a linha.
	 */
	private static final int LOAD_ALL_BULK_SIZE = 500;

	/** A partir de quantas linhas JA CARREGADAS "Carregar tudo" passa a pedir confirmacao — ver {@link #confirmLoadAll}. */
	private static final int LOAD_ALL_WARN_THRESHOLD_ROWS = 5_000;

	/** Confirmacao antes de carregar o restante de um resultado ja grande — ver uso em {@link #buildGridPanel}. */
	private boolean confirmLoadAll() {
		int ok = JOptionPane.showConfirmDialog(owner,
				"Este resultado ja tem varias linhas carregadas. Carregar TODAS as linhas restantes pode ser lento "
						+ "e usar bastante memoria, dependendo do tamanho da consulta.\n\nContinuar?",
				"Carregar todas as linhas", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
		return ok == JOptionPane.YES_OPTION;
	}

	/**
	 * Le todas as linhas restantes do cursor em segundo plano, em blocos de
	 * {@link #LOAD_ALL_BULK_SIZE} — cancelavel (ver {@code isCancelled()} no
	 * loop abaixo, checado a cada linha: a leitura de um {@code ResultSet}
	 * JDBC nao reage sozinha a {@code SwingWorker#cancel}, precisa ser
	 * checada explicitamente). Devolve o {@link SwingWorker} pra quem chamou
	 * poder cancela-lo depois (ver o botao "Cancelar" ligado a ele em
	 * {@link #buildGridPanel}) — pedido explicito do usuario ("preciso de um
	 * botao cancelar quando estiver carregando tudo").
	 * <p>
	 * Cada bloco e aplicado no modelo com {@code SwingUtilities#invokeAndWait}
	 * (nao mais {@code publish}/{@code process}) — driver MySQL Connector/J
	 * ja traz o {@code ResultSet} INTEIRO pro cliente antes de devolver
	 * (nao e streaming por padrao), entao o loop abaixo consegue ler MILHOES
	 * de linhas em segundos, publicando blocos muito mais rapido do que a
	 * EDT consegue absorver — {@code publish}/{@code process} so AGRUPAM
	 * chamadas rapidas demais numa so, mas nao FREIAM quem publica; pra um
	 * resultado grande o suficiente, isso podia significar dezenas de milhares
	 * de linhas chegando de uma vez num UNICO {@code process()}, travando a
	 * EDT (e a janela inteira, incluindo o proprio botao "Cancelar") pelo
	 * tempo que essa insercao gigante levasse — bug relatado pelo usuario
	 * ("quando clico pra carregar tudo trava e nao consigo mexer em nada").
	 * {@code invokeAndWait} forca a thread de fundo a ESPERAR cada bloco ser
	 * aplicado antes de ler o proximo — a EDT sempre tem a chance de
	 * processar outros eventos (incluindo um clique em "Cancelar") entre um
	 * bloco e outro, e o trabalho de cada despacho na EDT fica limitado ao
	 * tamanho de UM bloco.
	 */
	private SwingWorker<Void, Void> loadAll(QueryResult r, Runnable refresh) {
		return loadAll(r, refresh, null);
	}

	/**
	 * Mesma coisa que {@link #loadAll(QueryResult, Runnable)}, mas com um
	 * callback extra {@code onFinished} — rodado no fim de {@code done()}
	 * (cancelado, com erro ou concluido, sempre), DEPOIS de {@code refresh}.
	 * Usado por {@link #exportAfterEnsuringLoaded} pra so exportar DEPOIS
	 * que o carregamento completo (pedido pelo usuario antes de exportar)
	 * de fato terminar — {@code null} quando ninguem precisa saber (uso
	 * normal do botao "Carregar tudo", ver o outro overload).
	 */
	private SwingWorker<Void, Void> loadAll(QueryResult r, Runnable refresh, Runnable onFinished) {
		SqlExecutionEngine.ResultCursor c = r.cursor();
		if (c == null || c.exhausted || !loadingCursors.add(c)) {
			// !loadingCursors.add(c): ja tinha um "carregar tudo" deste MESMO
			// cursor em andamento (ver javadoc de #loadingCursors) — nao
			// inicia uma segunda leitura concorrente. onFinished ainda roda
			// (ex.: o export nao pode ficar esperando pra sempre), mas o
			// resultado exportado pode nao estar 100% completo neste caso
			// raro de dois gatilhos quase simultaneos — aceito em troca de
			// nunca corromper o Statement/ResultSet compartilhado.
			if (onFinished != null) {
				onFinished.run();
			}
			return null;
		}
		owner.statusBar().setText(" Carregando todas as linhas...");
		SwingWorker<Void, Void> worker = new SwingWorker<>() {
			private void applyBatch(List<Vector<Object>> batch) throws Exception {
				SwingUtilities.invokeAndWait(() -> {
					// Mesmo guard de #loadPage: a aba pode ter sido fechada
					// enquanto este "carregar tudo" ainda rodava em segundo
					// plano — sem isto, cada leva de linhas continuaria sendo
					// aplicada a um modelo que ninguem mais exibe.
					if (!openCursors.contains(c)) {
						return;
					}
					int before = r.model().getRowCount();
					r.model().addRows(batch);
					r.model().editController().onRowsAppended(before);
					refresh.run();
				});
			}

			@Override
			protected Void doInBackground() throws Exception {
				int cols = r.model().getColumnCount();
				List<Vector<Object>> batch = new ArrayList<>(LOAD_ALL_BULK_SIZE);
				while (!isCancelled() && c.rs.next()) {
					Vector<Object> row = new Vector<>(cols);
					for (int i = 1; i <= cols; i++) {
						row.add(c.rs.getObject(i));
					}
					batch.add(row);
					if (batch.size() >= LOAD_ALL_BULK_SIZE) {
						applyBatch(batch);
						batch = new ArrayList<>(LOAD_ALL_BULK_SIZE);
					}
				}
				// Mesmo cancelado, aplica o que ja tinha lido no bloco atual
				// — o usuario ve as linhas que ja tinham sido buscadas do
				// banco antes do cancelamento, nao as perde por estarem
				// "no meio" de um bloco incompleto.
				if (!batch.isEmpty()) {
					applyBatch(batch);
				}
				return null;
			}

			@Override
			protected void done() {
				boolean stillOpen = openCursors.contains(c);
				boolean cancelled = isCancelled();
				// Cancelado ou nao, a leitura para AQUI: nao ha como retomar
				// de forma segura um ResultSet/Statement que ja fechamos no
				// meio da leitura — trata como esgotado nos dois casos.
				c.exhausted = true;
				closeInBackground(List.of(c));
				openCursors.remove(c);
				loadingCursors.remove(c);
				if (!stillOpen) {
					// Aba fechada durante o carregamento: mesmo assim avisa
					// quem estava esperando (ver #exportAfterEnsuringLoaded) —
					// sem isto, um "sim, carregar tudo antes de exportar"
					// nunca terminaria se a aba fosse fechada no meio.
					if (onFinished != null) {
						onFinished.run();
					}
					return;
				}
				if (cancelled) {
					owner.statusBar()
							.setText(" Carregamento cancelado (" + r.model().getRowCount() + " linhas carregadas).");
				} else {
					try {
						get();
						owner.statusBar().setText(" Todas as linhas carregadas (" + r.model().getRowCount() + ").");
					} catch (Exception ex) {
						com.nureal.ide.compartilhado.log.AppLogger.warning("Falha ao carregar linhas", ex);
						owner.statusBar().setText(" Erro ao carregar linhas: " + ex.getMessage());
					}
				}
				refresh.run();
				if (onFinished != null) {
					onFinished.run();
				}
			}
		};
		AppExecutors.QUERIES.execute(worker);
		return worker;
	}

	public void closeOpenCursors() {
		List<SqlExecutionEngine.ResultCursor> all = new ArrayList<>(openCursors);
		openCursors.clear();
		all.forEach(c -> c.exhausted = true);
		closeInBackground(all);
	}

	// ---------- Exportacao ----------

	private void maybeShowTabMenu(MouseEvent e) {
		if (!e.isPopupTrigger()) {
			return;
		}
		int idx = resultTabs.indexAtLocation(e.getX(), e.getY());
		if (idx < 0) {
			return;
		}
		resultTabs.setSelectedIndex(idx);

		JPopupMenu menu = new JPopupMenu();
		JMenuItem one = new JMenuItem("Exportar este resultado para Excel...");
		one.addActionListener(a -> exportSingle(idx));
		JMenuItem all = new JMenuItem("Exportar todos (uma aba por resultado)...");
		all.addActionListener(a -> exportAll());
		menu.add(one);
		menu.add(all);
		menu.show(resultTabs, e.getX(), e.getY());
	}

	/** Exporta um resultado especifico (este) para um arquivo Excel. */
	private void exportResult(QueryResult r) {
		if (r.model() == null) {
			JOptionPane.showMessageDialog(owner, "Este resultado nao possui dados tabulares para exportar.",
					"Exportar para Excel", JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		exportAfterEnsuringLoaded(r, () -> {
			File file = owner.chooseSaveFile(r.title());
			if (file != null) {
				List<ExcelExporter.TableSheet> sheets = new ArrayList<>();
				sheets.add(new ExcelExporter.TableSheet(r.title(), r.model()));
				sheets.add(instructionsSheet(List.of(r)));
				owner.doExport(sheets, file);
			}
		});
	}

	/**
	 * Se {@code r} ainda tiver linhas nao carregadas (cursor de paginacao
	 * aberto — ver {@link SqlExecutionEngine.ResultCursor}), pergunta ANTES
	 * de exportar se o usuario quer o resultado COMPLETO — pedido explicito
	 * do usuario: "quando eu for exportar um resultado que não tiver sido
	 * carregado totalmente no grid perguntar se quero exportar o resultado
	 * completo... se sim exportar todos os resultados carregados". Sem
	 * isto, exportar um resultado grande (paginado) so levava as primeiras
	 * paginas ja carregadas na tela, sem nenhum aviso de que faltava
	 * linha.
	 * <p>
	 * "Sim" reusa {@link #loadAll} (mesmo caminho do botao "Carregar tudo"
	 * da barra de status do resultado) e so chama {@code doExport} quando
	 * TERMINAR (concluido, cancelado ou com erro — ver o {@code onFinished}
	 * de {@link #loadAll(QueryResult, Runnable, Runnable)}, exporta o que
	 * tiver conseguido carregar ate ali). "Nao" exporta so o que ja estava
	 * carregado, sem perguntar de novo. Ja totalmente carregado (cursor
	 * nulo/esgotado): exporta direto, sem perguntar nada.
	 */
	private void exportAfterEnsuringLoaded(QueryResult r, Runnable doExport) {
		SqlExecutionEngine.ResultCursor cursor = r.cursor();
		if (cursor == null || cursor.exhausted) {
			doExport.run();
			return;
		}
		int choice = JOptionPane.showConfirmDialog(owner,
				"Este resultado ainda nao foi totalmente carregado (" + r.model().getRowCount()
						+ " linha(s) ate agora).\n\nExportar o resultado COMPLETO? Isso carrega todas as linhas "
						+ "restantes antes de exportar (pode demorar em resultados grandes).",
				"Exportar resultado", JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
		if (choice == JOptionPane.CANCEL_OPTION || choice == JOptionPane.CLOSED_OPTION) {
			return;
		}
		if (choice == JOptionPane.NO_OPTION) {
			doExport.run(); // so o que ja estava carregado, sem carregar o resto
			return;
		}
		loadAll(r, refreshFor(r), doExport);
	}

	/** {@code refresh} de verdade da {@link ResultStatusBar} de {@code r}, se a grade ainda existir — ver {@link #statusRefreshByResult}. */
	private Runnable refreshFor(QueryResult r) {
		Runnable refresh = statusRefreshByResult.get(r);
		return refresh != null ? refresh : () -> { };
	}

	/**
	 * Exporta este resultado para CSV (todas as linhas/colunas VISIVEIS na
	 * grade — respeita filtro/ordenacao atuais, ver {@link GridExporter}).
	 */
	private void exportResultCsv(JTable table, String title) {
		JFileChooser fc = new JFileChooser();
		fc.setDialogTitle("Exportar CSV");
		fc.setSelectedFile(new File(title + ".csv"));
		fc.setFileFilter(new FileNameExtensionFilter("CSV (*.csv)", "csv"));
		if (fc.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File file = fc.getSelectedFile();
		if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".csv")) {
			file = new File(file.getParentFile(), file.getName() + ".csv");
		}
		try {
			GridExporter.exportCsv(table, file.toPath());
		} catch (IOException ex) {
			owner.showError("Falha ao exportar CSV", ex);
		}
	}

	/**
	 * Exporta este resultado para JSON (mesmas linhas/colunas visiveis da
	 * grade — respeita filtro/ordenacao atuais, ver {@link GridExporter}).
	 * Ja existia so no menu de clique-direito da grade ({@code ResultContextMenu});
	 * revisao de UX pediu consolidar exportacao num unico lugar descobrivel
	 * (o botao "Exportar" desta barra), entao ganhou tambem este atalho.
	 */
	private void exportResultJson(JTable table, String title) {
		JFileChooser fc = new JFileChooser();
		fc.setDialogTitle("Exportar JSON");
		fc.setSelectedFile(new File(title + ".json"));
		fc.setFileFilter(new FileNameExtensionFilter("JSON (*.json)", "json"));
		if (fc.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File file = fc.getSelectedFile();
		if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".json")) {
			file = new File(file.getParentFile(), file.getName() + ".json");
		}
		try {
			GridExporter.exportJson(table, file.toPath());
		} catch (IOException ex) {
			owner.showError("Falha ao exportar JSON", ex);
		}
	}

	private void exportSingle(int idx) {
		if (idx < 0 || idx >= lastResults.size()) {
			return;
		}
		QueryResult r = lastResults.get(idx);
		if (r.model() == null) {
			JOptionPane.showMessageDialog(owner, "Esta aba nao possui dados tabulares para exportar.",
					"Exportar para Excel", JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		exportAfterEnsuringLoaded(r, () -> {
			File file = owner.chooseSaveFile(r.title());
			if (file != null) {
				List<ExcelExporter.TableSheet> sheets = new ArrayList<>();
				sheets.add(new ExcelExporter.TableSheet(r.title(), r.model()));
				sheets.add(instructionsSheet(List.of(r)));
				owner.doExport(sheets, file);
			}
		});
	}

	private void exportAll() {
		List<QueryResult> pending = new ArrayList<>();
		for (QueryResult r : lastResults) {
			if (r.model() != null && r.cursor() != null && !r.cursor().exhausted) {
				pending.add(r);
			}
		}
		if (pending.isEmpty()) {
			doExportAll();
			return;
		}
		int choice = JOptionPane.showConfirmDialog(owner,
				pending.size() + " resultado(s) desta lista ainda nao foram totalmente carregados.\n\n"
						+ "Exportar TODOS completos? Isso carrega as linhas restantes de cada um antes de "
						+ "exportar (pode demorar em resultados grandes).",
				"Exportar todos", JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
		if (choice == JOptionPane.CANCEL_OPTION || choice == JOptionPane.CLOSED_OPTION) {
			return;
		}
		if (choice == JOptionPane.NO_OPTION) {
			doExportAll(); // so o que ja estava carregado em cada aba, sem carregar o resto
			return;
		}
		loadAllSequentially(pending, 0, this::doExportAll);
	}

	/**
	 * Carrega, UM DE CADA VEZ (nao em paralelo), o restante de cada
	 * resultado pendente de {@code #exportAll} — varios cursores desta
	 * lista costumam compartilhar a MESMA {@link Connection} do terminal
	 * (todas as instrucoes de uma execucao rodam na conexao do terminal —
	 * ver {@code MainWindow#terminalConnection}), e JDBC nao e seguro para
	 * uso concorrente na mesma conexao (mesma restricao ja documentada em
	 * {@code ConnectionManager}) — ler dois cursores dela ao MESMO tempo em
	 * threads diferentes corromperia os dois. Ao esgotar a lista, roda
	 * {@code onAllDone} (exporta de fato).
	 */
	private void loadAllSequentially(List<QueryResult> pending, int index, Runnable onAllDone) {
		if (index >= pending.size()) {
			onAllDone.run();
			return;
		}
		QueryResult r = pending.get(index);
		loadAll(r, refreshFor(r), () -> loadAllSequentially(pending, index + 1, onAllDone));
	}

	/** Monta e salva de fato o Excel com todas as abas — ver {@link #exportAll}. */
	private void doExportAll() {
		List<ExcelExporter.TableSheet> sheets = new ArrayList<>();
		for (QueryResult r : lastResults) {
			if (r.model() != null) {
				sheets.add(new ExcelExporter.TableSheet(r.title(), r.model()));
			}
		}
		if (sheets.isEmpty()) {
			JOptionPane.showMessageDialog(owner, "Nenhum resultado tabular para exportar.", "Exportar para Excel",
					JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		sheets.add(instructionsSheet(lastResults));
		File file = owner.chooseSaveFile("resultados");
		if (file != null) {
			owner.doExport(sheets, file);
		}
	}

	/** Monta a aba "Instrucoes SQL" (Resultado x SQL executado), estilo PL/SQL Developer. */
	private ExcelExporter.TableSheet instructionsSheet(List<QueryResult> results) {
		DefaultTableModel m = new DefaultTableModel(new Object[] { "Resultado", "Instrucao SQL" }, 0) {
			@Override
			public boolean isCellEditable(int r, int c) {
				return false;
			}
		};
		for (QueryResult r : results) {
			m.addRow(new Object[] { r.title(), r.sql() });
		}
		// Adaptador minimo: este modelo e um DefaultTableModel puro (nao um
		// ResultTableModel), entao nao implementa TabelaExportavel sozinho.
		TabelaExportavel exportable = new TabelaExportavel() {
			@Override
			public int linhas() {
				return m.getRowCount();
			}

			@Override
			public int colunas() {
				return m.getColumnCount();
			}

			@Override
			public String nomeColuna(int coluna) {
				return m.getColumnName(coluna);
			}

			@Override
			public Object valor(int linha, int coluna) {
				return m.getValueAt(linha, coluna);
			}
		};
		return new ExcelExporter.TableSheet("Instrucoes SQL", exportable);
	}
}
