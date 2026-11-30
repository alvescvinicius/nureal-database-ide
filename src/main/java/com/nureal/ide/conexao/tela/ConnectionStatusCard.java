package com.nureal.ide.conexao.tela;
import com.nureal.ide.compartilhado.designsystem.IconType;
import com.nureal.ide.compartilhado.designsystem.Icons;
import com.nureal.ide.compartilhado.designsystem.Buttons;
import com.nureal.ide.compartilhado.ui.HtmlText;
import com.nureal.ide.conexao.Environment;
import com.nureal.ide.compartilhado.designsystem.Typography;
import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.designsystem.Spacing;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;

import com.nureal.ide.compartilhado.designsystem.NAccent;
import com.nureal.ide.compartilhado.designsystem.NBadge;
import com.nureal.ide.compartilhado.designsystem.NTheme;

/**
 * Indicador "Conexao Ativa" — pilula arredondada no formato {@code [ ambiente
 * nome | trocar (se 2+) conectar editar nova ] } (pedido explicito do usuario, com
 * referencia visual: "os nomes das conexoes costumam ser grandes, mas ela e
 * a principal informacao... nomeConexao é principal precisa sempre estar
 * visivel mesmo que a tela seja reduzida"). Ambiente + nome ficam alinhados
 * a ESQUERDA na pilula (ver {@link #clickArea}); o painel do nome tem
 * minimo = preferido, entao o nome nunca trunca. As acoes (trocar, conectar
 * em outra, editar, nova) ficam no {@code EAST}. O esquema saiu daqui para
 * caber em cima do painel lateral: e o seletor ao lado de "Executar".
 * <p>
 * Ja foi um CARD vertical na sidebar (SPEC-0007 "Sidebar Workspace"), depois
 * um card mais rico com selos, depois uma barra esticada pela largura
 * inteira da janela, depois um pill centralizado numa linha propria, depois
 * embutida na barra de acoes do editor, depois topo fixo da sidebar, depois
 * o centro da barra — hoje fica na PONTA ESQUERDA da barra, em cima do
 * painel lateral, com o grupo de execucao alinhado ao editor (ver
 * {@code ToolbarLayout}).
 * Continua sem inventar dado nenhum (ex.: uma referencia visual sugeriu em
 * algum momento um selo de charset, que o app nao consulta em lugar nenhum
 * hoje — ficou de fora, ver {@link #render}).
 */
public final class ConnectionStatusCard extends JPanel {

	private static final long serialVersionUID = 1L;

	/**
	 * Largura MINIMA da pilula inteira — pedido explicito do usuario: como
	 * ela vive no CENTRO da barra de acoes (ver javadoc da classe), a
	 * largura dela variar conforme o nome da conexao (curto = pilula
	 * pequena, longo = pilula grande) deslocava visivelmente tudo ao redor
	 * toda vez que o usuario trocava de conexao ativa — "fica variando
	 * conforme o nome da conexao, ai fica estranho". Um piso comum absorve
	 * nomes curtos/medios sem a pilula encolher; nomes bem mais longos que
	 * isto ainda esticam ela alem do minimo (aceito: o NOME nunca pode
	 * truncar, ver o resto do javadoc da classe) — este e so um PISO, nunca
	 * um teto.
	 */
	public static final int MIN_WIDTH_PX = 260;

	private enum State {
		DISCONNECTED, CONNECTING, CONNECTED
	}

	/** Uma conexao ativa (conectada agora), pronta pra exibir no dropdown de troca rapida — ver {@link #setActiveConnections}. */
	public record ActiveConnection(String name, String label) {
	}

	private final JLabel dotIcon = new JLabel();
	private final JLabel nameLabel = new JLabel();
	/** Selo do ambiente (DEV/HML/PROD) na cor do ambiente — ver {@link Environment}. */
	private final NBadge envBadge = new NBadge("", Environment.DEVELOPMENT.color());
	/** Painel clicavel (ambiente + nome) que abre "Conexoes salvas" — fundo destacado no hover, ver construtor. */
	private final JPanel clickArea;

	/**
	 * Botao SO-DE-ICONE "trocar conexao ativa" + selo com a contagem de
	 * conexoes conectadas AGORA (nao a lista completa de conexoes salvas) —
	 * pedido explicito do usuario: focar outra conexao ja conectada, SEM
	 * desconectar as demais. So aparece com 2+ conexoes conectadas
	 * simultaneamente (com 0 ou 1, nao ha nada pra trocar).
	 */
	private final JButton switchButton;
	/** Acoes fixas da pilula: nova conexao, editar a atual e conectar em outra. */
	private final JButton newButton;
	private final JButton editButton;
	private final JButton connectButton;
	private final JPanel switchRow = new JPanel();
	/** Mouse sobre a area clicavel: destaque arredondado pintado pela propria area. */
	private boolean hover;

	private State state = State.DISCONNECTED;
	private String lastName = "Sem conexão";
	private String lastUserAtHost;
	private Environment lastEnvironment;
	/**
	 * Cor de identidade da conexao exibida (a mesma da bolinha da aba de
	 * conexao e das abas de script — ver {@code MainWindow#colorForWorkspace}).
	 * {@code null}: usa o verde generico de "conectado".
	 */
	private Color identityColor;

	private List<ActiveConnection> activeConnections = List.of();
	private String activeConnectionName;
	private Consumer<String> onSwitchRequested = name -> { };
	private Runnable onManageConnections = () -> { };
	private Runnable onNewConnection = () -> { };
	private Consumer<String> onEditConnection = name -> { };

	/**
	 * Fundo elevado ({@link NTheme#surfaceBackground()}) da pilula, recalculado
	 * em {@link #updateUI()} pra nao "queimar" a cor do tema em que o app foi
	 * ABERTO.
	 */
	private Color fill = NTheme.surfaceBackground();

	@Override
	public void updateUI() {
		super.updateUI();
		fill = NTheme.surfaceBackground();
	}

	/** Piso de largura (ver {@link #MIN_WIDTH_PX}) — nunca menor que isso, mesmo com "Sem conexao"/nomes curtos. */
	@Override
	public Dimension getPreferredSize() {
		Dimension pref = super.getPreferredSize();
		return new Dimension(Math.max(pref.width, MIN_WIDTH_PX), pref.height);
	}

	/** Mesmo piso no MINIMO (nao so no preferido) — layouts que respeitam getMinimumSize tambem nao encolhem a pilula alem disto. */
	@Override
	public Dimension getMinimumSize() {
		Dimension min = super.getMinimumSize();
		return new Dimension(Math.max(min.width, MIN_WIDTH_PX), min.height);
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setColor(fill);
		g2.fillRoundRect(0, 0, getWidth(), getHeight(), NTheme.CARD_ARC, NTheme.CARD_ARC);
		g2.setColor(GridTheme.HEADER_BORDER);
		g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, NTheme.CARD_ARC, NTheme.CARD_ARC);
		g2.dispose();
		super.paintComponent(g);
	}

	public ConnectionStatusCard() {
		super(new BorderLayout());
		setOpaque(false);
		// Sem respiro vertical: a altura e fixa (= barra de ferramentas) e o
		// conteudo ja vem centralizado; padding aqui so roubava altura do selo.
		setBorder(BorderFactory.createEmptyBorder(0, Spacing.SM, 0, Spacing.SM));

		nameLabel.setFont(nameLabel.getFont().deriveFont(java.awt.Font.BOLD, 12f));
		// BoxLayout com espacos explicitos (o FlowLayout somava 6px de margem
		// nas duas pontas, largura que faz falta com a pilula em cima do
		// painel lateral).
		JPanel namePanel = new JPanel() {
			private static final long serialVersionUID = 1L;

			/** O nome NUNCA encolhe (ver javadoc da classe): minimo = preferido, recalculado a cada layout. */
			@Override
			public Dimension getMinimumSize() {
				return getPreferredSize();
			}

			/** Nem estica: a sobra fica com as "colas" laterais, que centralizam o grupo. */
			@Override
			public Dimension getMaximumSize() {
				return getPreferredSize();
			}
		};
		namePanel.setLayout(new javax.swing.BoxLayout(namePanel, javax.swing.BoxLayout.X_AXIS));
		namePanel.setOpaque(false);
		namePanel.add(dotIcon);
		namePanel.add(javax.swing.Box.createHorizontalStrut(6));
		namePanel.add(envBadge);
		namePanel.add(javax.swing.Box.createHorizontalStrut(6));
		namePanel.add(nameLabel);
		for (Component c : namePanel.getComponents()) {
			if (c instanceof JComponent jc) {
				jc.setAlignmentY(CENTER_ALIGNMENT);
			}
		}

		// BoxLayout alinhado a ESQUERDA (a pilula fica na ponta esquerda da
		// barra, em cima do painel lateral — ver ToolbarLayout): ambiente e
		// nome comecam junto da borda; a sobra vai para a "cola" no fim. O
		// nome nunca encolhe.
		// NAO usar GridBagLayout aqui: quando o conteudo nao cabe na ALTURA
		// fixa da pilula (selo + fonte maiores em algumas telas/zoom), ele
		// passa a usar o tamanho MINIMO de tudo (bug ja relatado com print).
		clickArea = new JPanel() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics g) {
				if (hover) {
					Graphics2D g2 = (Graphics2D) g.create();
					g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					g2.setColor(GridTheme.HOVER_BACKGROUND);
					g2.fillRoundRect(0, 3, getWidth(), getHeight() - 6, 6, 6);
					g2.dispose();
				}
				super.paintComponent(g);
			}
		};
		clickArea.setLayout(new javax.swing.BoxLayout(clickArea, javax.swing.BoxLayout.X_AXIS));
		clickArea.setOpaque(false);
		clickArea.setBorder(BorderFactory.createEmptyBorder(0, Spacing.XS, 0, Spacing.SM));
		namePanel.setAlignmentY(CENTER_ALIGNMENT);
		clickArea.add(namePanel);
		clickArea.add(javax.swing.Box.createHorizontalGlue());

		// SO-DE-ICONE (nao mais "Trocar" com texto) — pedido explicito do
		// usuario: {@code [ ambiente nome | trocar (se 2+) ... ] }.
		switchButton = Buttons.iconButton(IconType.SWAP, 15, () -> GridTheme.MUTED_TEXT);
		switchButton.setToolTipText("Trocar entre as conexões abertas");
		switchButton.addActionListener(e -> showSwitchMenu());

		connectButton = Buttons.iconButton(IconType.CONNECTION, 15, () -> GridTheme.MUTED_TEXT);
		connectButton.setToolTipText("Conectar em outra conexão salva...");
		connectButton.addActionListener(e -> onManageConnections.run());
		editButton = Buttons.iconButton(IconType.EDIT, 15, () -> GridTheme.MUTED_TEXT);
		editButton.setToolTipText("Editar esta conexão...");
		editButton.addActionListener(e -> onEditConnection.accept(lastName));
		newButton = Buttons.iconButton(IconType.NEW, 15, () -> GridTheme.BRAND_GREEN);
		newButton.setToolTipText("Nova conexão...");
		newButton.addActionListener(e -> onNewConnection.run());
		for (JButton b : new JButton[] { switchButton, connectButton, editButton, newButton }) {
			Dimension d = new Dimension(24, 24);
			b.setPreferredSize(d);
			b.setMinimumSize(d);
			b.setMaximumSize(d);
		}

		switchRow.setLayout(new javax.swing.BoxLayout(switchRow, javax.swing.BoxLayout.X_AXIS));
		switchRow.setOpaque(false);
		// Populado por #updateSwitchRow (chamado no fim do construtor), nao
		// aqui — evita adicionar switchButton so pra
		// serem removidos/reordenados na primeira chamada.

		// clickArea no CENTER (nao mais WEST): CENTER e a UNICA regiao que o
		// BorderLayout deixa encolher — mas dentro dele o proprio nome (ver
		// acima) continua protegido. switchRow
		// continua EAST, largura fixa, protegida (mesma garantia do nome).
		add(clickArea, BorderLayout.CENTER);
		add(switchRow, BorderLayout.EAST);


		// O clickArea (dot+ambiente+nome) abre "Conexoes salvas" —
		// mesmo cuidado ja aplicado quando isto era um card na sidebar: o
		// listener vai em CADA componente visivel dele (nao so no painel),
		// porque eventos de mouse em Swing nao "borbulham" sozinhos do
		// filho pro pai.
		MouseAdapter openConnections = new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				onManageConnections.run();
			}
		};
		for (Component c : new Component[] { clickArea, namePanel, dotIcon, envBadge, nameLabel }) {
			c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			c.addMouseListener(openConnections);
		}
		// Fundo destacado (GridTheme.HOVER_BACKGROUND) so no clickArea
		// (nao na barra inteira) enquanto o mouse esta em cima — mesmo
		// pedido explicito de quando isto era um card ("faltou uma sombra
		// de selecao"). getMousePosition() (nao e.getOppositeComponent()):
		// retorna nao-nulo quando o mouse esta sobre um FILHO do clickArea
		// tambem, entao o mouseExited (disparado ao mover pra cima de um
		// filho, que "rouba" o evento) so desliga o hover quando o mouse de
		// fato SAIU da area inteira — sem isto, o fundo "piscaria" toda vez
		// que o mouse cruzasse a borda de um rotulo interno.
		// Destaque ARREDONDADO pintado pela propria area (ver clickArea acima):
		// antes ficava opaco com fundo retangular, que no tema escuro deixava
		// "blocos" da cor da pilula sobrando nas pontas.
		clickArea.setOpaque(false);
		clickArea.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseEntered(MouseEvent e) {
				hover = true;
				clickArea.repaint();
			}

			@Override
			public void mouseExited(MouseEvent e) {
				if (clickArea.getMousePosition() == null) {
					hover = false;
					clickArea.repaint();
				}
			}
		});

		updateSwitchRow();
		render();
	}

	/**
	 * Conexoes conectadas AGORA (chamado sempre que alguma conecta/desconecta
	 * — ver {@code MainWindow#refreshConnectionIndicators}) e qual delas esta
	 * em foco. {@code connections} ja vem com o rotulo pronto (nome/host) —
	 * este card nunca le {@code ConnectionProfile}/{@code ConnectionManager}
	 * diretamente, so exibe o que {@code MainWindow} ja resolveu.
	 */
	public void setActiveConnections(List<ActiveConnection> connections, String activeName) {
		this.activeConnections = connections;
		this.activeConnectionName = activeName;
		updateSwitchRow();
	}

	/** Chamado quando o usuario escolhe uma conexao diferente no dropdown — recebe o NOME da conexao escolhida. */
	public void setOnSwitchRequested(Consumer<String> callback) {
		this.onSwitchRequested = (callback != null) ? callback : name -> { };
	}

	/** Chamado quando o usuario clica no {@link #clickArea} (icones/nome/seta) — abre "Conexoes salvas". */
	public void setOnManageConnections(Runnable callback) {
		this.onManageConnections = (callback != null) ? callback : () -> { };
	}

	/** Botao "+" da pilula: cadastrar uma conexao nova. */
	public void setOnNewConnection(Runnable callback) {
		this.onNewConnection = (callback != null) ? callback : () -> { };
	}

	/** Botao de editar da pilula: recebe o NOME da conexao exibida. */
	public void setOnEditConnection(Consumer<String> callback) {
		this.onEditConnection = (callback != null) ? callback : name -> { };
	}


	/** Componente contra o qual o dropdown "Conexoes salvas" deve se ancorar (posicao/largura) — {@code this} mesmo, ja que a pilula E este painel. */
	public JComponent popupAnchor() {
		return this;
	}

	/**
	 * Marcador da conexao ATIVA via {@link JCheckBoxMenuItem} nativo (FlatLaf),
	 * nao mais um caractere Unicode "✓ " colado no texto — mesmo motivo ja
	 * documentado em {@code MainWindow#presetItem}: o caractere nao existe em
	 * algumas fontes e aparecia como um quadrado vazio ("tofu") no lugar do
	 * check, relatado pelo usuario em varios menus (este, Zoom e Espacamento
	 * de linhas — ver os mesmos ajustes em {@code MainWindow#buildLayoutMenu}).
	 */
	private void showSwitchMenu() {
		JPopupMenu menu = new JPopupMenu();
		for (ActiveConnection c : activeConnections) {
			boolean isActive = c.name().equals(activeConnectionName);
			JCheckBoxMenuItem item = new JCheckBoxMenuItem(c.label(), isActive);
			if (isActive) {
				item.setEnabled(false);
			} else {
				item.addActionListener(e -> onSwitchRequested.accept(c.name()));
			}
			menu.add(item);
		}
		menu.show(switchButton, 0, switchButton.getHeight());
	}

	/**
	 * Reconstroi o botao+selo: o selo ({@link NBadge}) fixa a cor de fundo/
	 * texto na CONSTRUCAO (sem setter proprio pra atualizar depois), entao
	 * precisa ser recriado aqui (nao so ter o texto trocado) sempre que a
	 * contagem OU o tema mudar — mesma familia de cuidado do resto desta
	 * classe (ver {@link #refreshTheme()}).
	 */
	private void updateSwitchRow() {
		// removeAll (nao so remove(switchButton)): sem isto, um selo
		// (NBadge) novo se somava a cada chamada em vez de substituir o
		// anterior — a MESMA contagem de conexoes conectadas acumulava
		// varios selos identicos se #updateSwitchRow rodasse de novo com o
		// numero ja em 2+ (ex.: troca de tema com 2+ conexoes conectadas).
		switchRow.removeAll();
		// Divisoria fina separando as acoes do nome.
		JComponent divider = new JComponent() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics g) {
				g.setColor(GridTheme.HEADER_BORDER);
				int h = Math.round(getHeight() * 0.55f);
				g.fillRect(Spacing.XS, (getHeight() - h) / 2, 1, h);
			}
		};
		divider.setPreferredSize(new Dimension(Spacing.XS * 2 + 1, 1));
		divider.setMaximumSize(new Dimension(Spacing.XS * 2 + 1, Integer.MAX_VALUE));
		switchRow.add(divider);
		if (activeConnections.size() > 1) {
			switchRow.add(switchButton);
			switchRow.add(new NBadge(String.valueOf(activeConnections.size()), NAccent.NEUTRAL));
			switchRow.add(javax.swing.Box.createHorizontalStrut(2));
		}
		switchRow.add(connectButton);
		switchRow.add(editButton);
		switchRow.add(newButton);
		for (Component c : switchRow.getComponents()) {
			if (c instanceof JComponent jc) {
				jc.setAlignmentY(CENTER_ALIGNMENT);
			}
		}
		switchRow.revalidate();
		switchRow.repaint();
	}

	public void showDisconnected() {
		state = State.DISCONNECTED;
		lastName = "Sem conexão";
		lastUserAtHost = null;
		lastEnvironment = null;
		render();
	}

	public void showConnecting(String name, Environment environment) {
		state = State.CONNECTING;
		lastName = name;
		lastUserAtHost = null;
		lastEnvironment = environment;
		render();
	}

	/**
	 * Ambiente + nome (protegido, nunca trunca); {@code userAtHost} vai na
	 * dica. O esquema nao fica mais aqui: e o seletor ao lado de "Executar"
	 * (ver {@code MainWindow#buildCoreActionsGroup}).
	 */
	/** Conectado, com a bolinha na cor de identidade da conexao (igual as abas dela). */
	public void showConnected(String name, String userAtHost, Environment environment, Color identity) {
		this.identityColor = identity;
		showConnected(name, userAtHost, environment);
	}

	public void showConnected(String name, String userAtHost, Environment environment) {
		state = State.CONNECTED;
		lastName = name;
		lastUserAtHost = userAtHost;
		lastEnvironment = environment;
		render();
	}

	/**
	 * Reaplica as cores derivadas do tema (dot + status): {@link GridTheme}
	 * so tem os valores NOVOS depois que {@code MainWindow#toggleTheme}
	 * troca a paleta — mesmo padrao ja usado por
	 * {@code SqlEditorPane#refreshTheme}.
	 */
	public void refreshTheme() {
		render();
		updateSwitchRow();
	}

	/**
	 * Cor do selo de ambiente: no tema escuro, clareada para manter contraste
	 * sobre o fundo escuro (o verde/vermelho "puros" ficavam apagados).
	 */
	public static Color badgeColor(Environment env) {
		Color c = env.color();
		if (!NTheme.isDark()) {
			return c;
		}
		float t = 0.35f;
		return new Color(Math.round(c.getRed() + (255 - c.getRed()) * t),
				Math.round(c.getGreen() + (255 - c.getGreen()) * t),
				Math.round(c.getBlue() + (255 - c.getBlue()) * t));
	}

	private void render() {
		// Typography.primary reaplicado AQUI (nao mais so uma vez no
		// construtor): nameLabel ficava com a cor do tema em que a barra
		// foi CONSTRUIDA (sempre o escuro, ver App#main) gravada pra sempre
		// — mesma familia de bug ja corrigida varias vezes nesta base.
		// render() roda a cada troca de estado E a partir de
		// refreshTheme() (chamado por MainWindow#toggleTheme), entao
		// reaplicar aqui cobre os dois casos de uma vez.
		Typography.primary(nameLabel);
		Color color = switch (state) {
		case DISCONNECTED -> GridTheme.COLOR_LOGIC_FALSE;
		case CONNECTING -> GridTheme.HEADER_HIGHLIGHT_BORDER;
		// Conectado: a cor da PROPRIA conexao, a mesma das abas dela — antes
		// era um verde generico, e a mesma conexao aparecia com bolinhas de
		// cores diferentes na pilula e nas abas.
		case CONNECTED -> identityColor != null ? identityColor : GridTheme.COLOR_LOGIC_TRUE;
		};
		dotIcon.setIcon(Icons.get(IconType.STATUS_DOT, 8, color));

		// Nome: o painel do nome tem minimo = preferido (ver construtor) —
		// NUNCA trunca, e sempre desenhado no tamanho
		// preferido inteiro, garantia estrutural pedida explicitamente
		// pelo usuario ("nomeConexao é principal precisa sempre estar
		// visível mesmo que a tela seja reduzida"). O nome tambem vira
		// tooltip, pra conferir sem precisar abrir o dropdown.
		String name = switch (state) {
		case DISCONNECTED -> "Nenhuma conexão";
		case CONNECTING, CONNECTED -> lastName;
		};
		nameLabel.setText(name);

		editButton.setVisible(state != State.DISCONNECTED);
		connectButton.setToolTipText(state == State.DISCONNECTED ? "Conectar..." : "Conectar em outra conexão salva...");

		boolean hasEnv = state != State.DISCONNECTED && lastEnvironment != null;
		envBadge.setVisible(hasEnv);
		if (hasEnv) {
			envBadge.setBadge(lastEnvironment.badge(), badgeColor(lastEnvironment));
		}

		String tip;
		if (state == State.DISCONNECTED) {
			tip = "Conexões salvas";
		} else {
			StringBuilder sb = new StringBuilder("<html><b>").append(HtmlText.escape(lastName)).append("</b>");
			if (hasEnv) {
				sb.append("<br>Ambiente: ").append(lastEnvironment.label());
			}
			if (lastUserAtHost != null && !lastUserAtHost.isBlank()) {
				sb.append("<br>").append(HtmlText.escape(lastUserAtHost));
			}
			tip = sb.append("<br><i>Clique para ver as conexões salvas</i></html>").toString();
		}
		for (JComponent c : new JComponent[] { nameLabel, envBadge, dotIcon }) {
			c.setToolTipText(tip);
		}
	}
}
