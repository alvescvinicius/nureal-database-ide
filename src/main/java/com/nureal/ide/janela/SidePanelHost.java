package com.nureal.ide.janela;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import com.nureal.ide.compartilhado.designsystem.Buttons;
import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.designsystem.IconType;
import com.nureal.ide.compartilhado.designsystem.Icons;
import com.nureal.ide.compartilhado.designsystem.Spacing;
import com.nureal.ide.compartilhado.designsystem.Typography;

/**
 * Painel lateral das secoes de navegacao do rail (Objetos, SQLs, Favoritos,
 * Historico), no modelo "activity bar + side bar" do VS Code/DataGrip.
 * <p>
 * Um UNICO componente ({@link #view}: cabecalho + {@link CardLayout} com uma
 * carta por secao) e movido entre tres hospedeiros, conforme o {@link Mode}:
 * <ul>
 *   <li>{@link Mode#DOCKED} — acoplado entre o rail e o editor, numa
 *       {@link JSplitPane} com divisoria arrastavel; o editor encolhe para
 *       abrir espaco. Largura lembrada entre sessoes.</li>
 *   <li>{@link Mode#FLOATING} — flutuante por cima do editor, fecha sozinho ao
 *       perder o foco (comportamento antigo dos popups do rail).</li>
 *   <li>{@link Mode#WINDOW} — janela separada do sistema, arrastavel para
 *       qualquer monitor; so fecha pelo X ou pelo rail.</li>
 * </ul>
 * Clicar no item ATIVO do rail recolhe o painel; clicar em outro troca a
 * secao no mesmo lugar.
 */
final class SidePanelHost {

    enum Mode {
        DOCKED, FLOATING, WINDOW;

        static Mode parse(String value) {
            if (value != null) {
                for (Mode m : values()) {
                    if (m.name().equalsIgnoreCase(value.trim())) {
                        return m;
                    }
                }
            }
            return DOCKED;
        }
    }

    /** Ponte para o popup ancorado ao rail (ver {@code MainWindow.AnchoredPopup}). */
    interface FloatingPresenter {
        /** Abre o popup; {@code force=false} respeita a protecao contra reabrir logo apos um fechamento. */
        void open(JComponent view, boolean force);

        void close();

        boolean isOpen();
    }

    private static final int MIN_WIDTH = 200;
    private static final int DIVIDER_SIZE = 4;
    private static final int HEADER_ICON = 13;

    private final Window owner;
    private final FloatingPresenter floating;
    private final Runnable onStateChanged;

    private final Map<String, String> titles = new LinkedHashMap<>();
    private final CardLayout cards = new CardLayout();
    private final JPanel body = new JPanel(cards);
    private final JPanel view = new JPanel(new BorderLayout());
    private final JLabel titleLabel = Typography.sectionHeader("");
    private final JPanel dockSlot = new JPanel(new BorderLayout());
    private final JButton dockButton;
    private final JButton floatButton;
    private final JButton windowButton;
    /** "Recolher" (X) do cabecalho — escondido no modo janela, que ja tem o X da propria janela. */
    private final JButton collapseButton;

    private JSplitPane split;
    private JComponent center;
    private boolean onRight;
    private Mode mode;
    private String current;
    private boolean dockedOpen;
    private int dockWidth;
    private boolean adjustingDivider;
    /** Restauracao da largura pendente ate a divisoria ter tamanho de verdade (abertura da janela). */
    private boolean pendingRestore;
    /** So depois da primeira restauracao a largura exibida passa a ser lembrada (evita gravar o tamanho "natural" do Swing). */
    private boolean restored;
    private JDialog window;
    /** Posicao/tamanho da janela separada — lembrado entre sessoes (ver {@link #windowBounds()}). */
    private Rectangle windowBounds;

    SidePanelHost(Window owner, Mode mode, String initialSection, boolean dockedOpen, int dockWidth,
            Rectangle windowBounds, FloatingPresenter floating, Runnable onStateChanged) {
        this.windowBounds = windowBounds;
        this.owner = owner;
        this.mode = mode;
        this.current = initialSection;
        this.dockedOpen = dockedOpen;
        this.dockWidth = Math.max(MIN_WIDTH, dockWidth);
        this.floating = floating;
        this.onStateChanged = onStateChanged;

        dockButton = modeButton(IconType.DOCK, Mode.DOCKED, "Fixar ao lado do editor");
        floatButton = modeButton(IconType.FLOAT, Mode.FLOATING, "Flutuante (fecha ao clicar fora)");
        windowButton = modeButton(IconType.OPEN_WINDOW, Mode.WINDOW, "Abrir em janela separada");
        collapseButton = Buttons.iconButton(IconType.CLOSE, HEADER_ICON, () -> GridTheme.MUTED_TEXT);
        collapseButton.setToolTipText("Recolher painel (Ctrl+B)");
        collapseButton.addActionListener(e -> hide());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
        buttons.setOpaque(false);
        buttons.add(dockButton);
        buttons.add(floatButton);
        buttons.add(windowButton);
        buttons.add(collapseButton);

        JPanel header = new JPanel(new BorderLayout(Spacing.SM, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(Spacing.XS, Spacing.SM, Spacing.XS, Spacing.XS));
        header.add(titleLabel, BorderLayout.CENTER);
        header.add(buttons, BorderLayout.EAST);

        body.setOpaque(false);
        view.add(header, BorderLayout.NORTH);
        view.add(body, BorderLayout.CENTER);
        view.setMinimumSize(new Dimension(MIN_WIDTH, 0));

        dockSlot.setMinimumSize(new Dimension(MIN_WIDTH, 0));
        refreshModeButtons();
    }

    void addSection(String id, String title, JComponent content) {
        titles.put(id, title);
        body.add(content, id);
        if (current == null || !titles.containsKey(current)) {
            current = id;
        }
        showCard(current);
    }

    /**
     * Monta a area central da janela: painel acoplado + {@code center}
     * (editor/resultados) numa divisoria horizontal.
     */
    JComponent buildLayout(JComponent center, boolean onRight) {
        this.center = center;
        this.onRight = onRight;
        split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setContinuousLayout(true);
        placeInSplit();
        split.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (pendingRestore && split.getWidth() > 0) {
                    pendingRestore = false;
                    restoreDivider();
                }
            }
        });
        // Largura lembrada pelo tamanho EXIBIDO do painel (arrastar a divisoria
        // ou redimensionar a janela), nunca por um valor intermediario do layout.
        dockSlot.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                rememberWidth();
            }
        });
        if (mode == Mode.DOCKED) {
            dockSlot.add(view, BorderLayout.CENTER);
        }
        applyDockVisibility();
        return split;
    }

    /** Troca o lado do painel acoplado (acompanha o rail, ver {@code MainWindow#toggleSidebarSide}). */
    void setOnRight(boolean onRight) {
        if (this.onRight == onRight || split == null) {
            return;
        }
        this.onRight = onRight;
        placeInSplit();
        applyDockVisibility();
    }

    // ---------- Interacao (rail/atalhos) ----------

    /** Clique no rail: o item ativo recolhe; outro item troca a secao no mesmo lugar. */
    void activate(String id) {
        boolean same = id.equals(current);
        switch (mode) {
            case DOCKED -> {
                if (same && dockedOpen) {
                    hide();
                    return;
                }
                showCard(id);
                dockedOpen = true;
                applyDockVisibility();
            }
            case FLOATING -> {
                if (floating.isOpen()) {
                    if (same) {
                        floating.close();
                    } else {
                        showCard(id);
                    }
                } else {
                    showCard(id);
                    floating.open(view, !same);
                }
            }
            case WINDOW -> {
                if (same && window != null && window.isShowing()) {
                    window.setVisible(false);
                } else {
                    showCard(id);
                    showWindow();
                }
            }
        }
        onStateChanged.run();
    }

    /** Garante a secao {@code id} visivel (sem alternar) — atalhos Ctrl+1..4 e Ctrl+K. */
    void show(String id) {
        if (isOpen()) {
            if (!id.equals(current)) {
                activate(id); // aberto em outra secao: so troca a carta
            } else if (mode == Mode.WINDOW) {
                window.toFront();
            }
            return;
        }
        showCard(id);
        switch (mode) {
            case DOCKED -> {
                dockedOpen = true;
                applyDockVisibility();
            }
            case FLOATING -> floating.open(view, true);
            case WINDOW -> showWindow();
        }
        onStateChanged.run();
    }

    /** Ctrl+B: mostra/recolhe a secao atual. */
    void toggle() {
        if (isOpen()) {
            hide();
        } else {
            show(current);
        }
    }

    /** Atualiza a dica do botao "Recolher painel" com o atalho atual ({@code ""} = sem atalho). */
    void setCollapseHint(String shortcutLabel) {
        collapseButton.setToolTipText(shortcutLabel == null || shortcutLabel.isEmpty() ? "Recolher painel"
                : "Recolher painel (" + shortcutLabel + ")");
    }

    void hide() {
        switch (mode) {
            case DOCKED -> {
                dockedOpen = false;
                applyDockVisibility();
            }
            case FLOATING -> floating.close();
            case WINDOW -> {
                if (window != null) {
                    window.setVisible(false);
                }
            }
        }
        onStateChanged.run();
    }

    boolean isOpen() {
        return switch (mode) {
            case DOCKED -> dockedOpen;
            case FLOATING -> floating.isOpen();
            case WINDOW -> window != null && window.isShowing();
        };
    }

    /**
     * Esconde/mostra o painel acoplado SEM mudar a preferencia do usuario —
     * usado pelos modos foco do editor/resultados, que precisam devolver o
     * layout exatamente como estava.
     */
    void setSuppressed(boolean suppressed) {
        if (mode != Mode.DOCKED) {
            return;
        }
        setDockShown(dockedOpen && !suppressed);
    }

    void setMode(Mode newMode) {
        if (newMode == mode) {
            return;
        }
        boolean wasOpen = isOpen();
        // Tira a view do hospedeiro atual.
        switch (mode) {
            case DOCKED -> {
                dockSlot.remove(view);
                dockedOpen = false;
                applyDockVisibility();
            }
            case FLOATING -> floating.close();
            case WINDOW -> {
                if (window != null) {
                    window.setVisible(false);
                    window.getContentPane().remove(view);
                }
            }
        }
        mode = newMode;
        refreshModeButtons();
        // Coloca no novo hospedeiro, mantendo aberto se estava aberto.
        switch (mode) {
            case DOCKED -> {
                resetFloatingLook();
                dockSlot.add(view, BorderLayout.CENTER);
                dockedOpen = true;
                applyDockVisibility();
            }
            case FLOATING -> {
                if (wasOpen) {
                    SwingUtilities.invokeLater(() -> floating.open(view, true));
                }
            }
            case WINDOW -> showWindow();
        }
        onStateChanged.run();
    }

    /** Reaplica o tema em todo o painel (mesmo fora de qualquer janela, quando flutuante e fechado). */
    void refreshTheme() {
        SwingUtilities.updateComponentTreeUI(view);
        refreshModeButtons();
    }

    Mode mode() {
        return mode;
    }

    String current() {
        return current;
    }

    boolean dockedOpen() {
        return dockedOpen;
    }

    int dockWidth() {
        return dockWidth;
    }

    /** Ultima posicao/tamanho da janela separada, ou {@code null} se nunca aberta. */
    Rectangle windowBounds() {
        return windowBounds == null ? null : new Rectangle(windowBounds);
    }

    // ---------- Internos ----------

    private void showCard(String id) {
        if (!titles.containsKey(id)) {
            return;
        }
        current = id;
        cards.show(body, id);
        titleLabel.setText(titles.get(id).toUpperCase(Locale.ROOT));
        if (window != null) {
            window.setTitle(titles.get(id));
        }
    }

    private void placeInSplit() {
        split.setLeftComponent(null);
        split.setRightComponent(null);
        if (onRight) {
            split.setLeftComponent(center);
            split.setRightComponent(dockSlot);
            split.setResizeWeight(1.0);
        } else {
            split.setLeftComponent(dockSlot);
            split.setRightComponent(center);
            split.setResizeWeight(0.0);
        }
    }

    private void applyDockVisibility() {
        if (split == null) {
            return;
        }
        setDockShown(mode == Mode.DOCKED && dockedOpen);
    }

    /**
     * Mostra/esconde o espaco acoplado. Escondido: divisoria com tamanho 0 e
     * posicionada no extremo, mesmo padrao usado para esconder os resultados
     * (ver {@code MainWindow#setResultsVisible}).
     */
    private void setDockShown(boolean visible) {
        dockSlot.setVisible(visible);
        dockSlot.setMinimumSize(new Dimension(visible ? MIN_WIDTH : 0, 0));
        split.setDividerSize(visible ? DIVIDER_SIZE : 0);
        if (visible) {
            restoreDivider();
        } else {
            adjustingDivider = true;
            try {
                split.setDividerLocation(onRight ? Math.max(0, split.getWidth()) : 0);
            } finally {
                adjustingDivider = false;
            }
        }
        split.revalidate();
        split.repaint();
    }

    private void restoreDivider() {
        if (split.getWidth() <= 0) {
            // Ainda sem layout (abertura da janela): o listener de
            // componentResized da divisoria termina o trabalho.
            pendingRestore = true;
            return;
        }
        if (!dockSlot.isVisible()) {
            return;
        }
        int width = Math.min(dockWidth, Math.max(MIN_WIDTH, split.getWidth() / 2));
        adjustingDivider = true;
        try {
            split.setDividerLocation(onRight ? split.getWidth() - DIVIDER_SIZE - width : width);
        } finally {
            adjustingDivider = false;
        }
        restored = true;
    }

    private void rememberWidth() {
        if (!restored || adjustingDivider || pendingRestore || !dockSlot.isVisible()) {
            return;
        }
        int width = dockSlot.getWidth();
        if (width >= MIN_WIDTH && width != dockWidth) {
            dockWidth = width;
            onStateChanged.run();
        }
    }

    private void showWindow() {
        if (window == null) {
            window = new JDialog(owner, titles.getOrDefault(current, ""), Dialog.ModalityType.MODELESS);
            window.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
            if (windowBounds != null && isOnScreen(windowBounds)) {
                window.setBounds(windowBounds);
            } else {
                window.setSize(Math.max(dockWidth, 360), 560);
                window.setLocationRelativeTo(owner);
            }
            // HIDE_ON_CLOSE nao dispara windowClosed: o X so esconde a janela.
            window.addComponentListener(new ComponentAdapter() {
                @Override
                public void componentHidden(ComponentEvent e) {
                    onStateChanged.run();
                }

                @Override
                public void componentMoved(ComponentEvent e) {
                    rememberWindowBounds();
                }

                @Override
                public void componentResized(ComponentEvent e) {
                    rememberWindowBounds();
                }
            });
        }
        if (view.getParent() != window.getContentPane()) {
            resetFloatingLook();
            window.getContentPane().add(view, BorderLayout.CENTER);
        }
        window.setVisible(true);
        window.toFront();
    }

    private void rememberWindowBounds() {
        if (window != null && window.isShowing() && !window.getBounds().equals(windowBounds)) {
            windowBounds = window.getBounds();
            onStateChanged.run();
        }
    }

    /**
     * {@code true} se uma faixa util do topo da janela (barra de titulo) cair
     * em algum monitor conectado agora — evita reabrir fora da tela quando o
     * monitor onde ela estava foi desconectado.
     */
    static boolean isOnScreen(Rectangle bounds) {
        Rectangle titleBar = new Rectangle(bounds.x, bounds.y, bounds.width, Math.min(bounds.height, 40));
        for (GraphicsDevice device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            Rectangle visible = device.getDefaultConfiguration().getBounds().intersection(titleBar);
            if (!visible.isEmpty() && visible.width >= 80 && visible.height >= 20) {
                return true;
            }
        }
        return false;
    }

    /** Desfaz tamanho fixo e borda aplicados pelo popup flutuante (ver {@code FloatingPresenter#open}). */
    private void resetFloatingLook() {
        view.setPreferredSize(null);
        view.setBorder(null);
    }

    private JButton modeButton(IconType icon, Mode target, String tooltip) {
        JButton b = Buttons.iconButton(icon, HEADER_ICON, () -> modeColor(target));
        b.setToolTipText(tooltip);
        b.addActionListener(e -> setMode(target));
        return b;
    }

    private Color modeColor(Mode target) {
        return target == mode ? GridTheme.BRAND_GREEN : GridTheme.MUTED_TEXT;
    }

    private void refreshModeButtons() {
        dockButton.setIcon(Icons.get(IconType.DOCK, HEADER_ICON, modeColor(Mode.DOCKED)));
        floatButton.setIcon(Icons.get(IconType.FLOAT, HEADER_ICON, modeColor(Mode.FLOATING)));
        windowButton.setIcon(Icons.get(IconType.OPEN_WINDOW, HEADER_ICON, modeColor(Mode.WINDOW)));
        // Em janela separada o X da barra de titulo ja fecha o painel: um
        // segundo X logo abaixo era redundante (pedido do usuario).
        collapseButton.setVisible(mode != Mode.WINDOW);
    }
}
