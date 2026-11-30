package com.nureal.ide.janela;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;

/**
 * Registro central das acoes da janela principal: cada acao e definida UMA
 * vez (nome, categoria, atalho, quando fica habilitada, o que faz) e os
 * botoes da barra, os itens de menu, os atalhos de teclado e a paleta de
 * comandos usam essa mesma definicao. Antes cada um era ligado a mao em
 * lugares diferentes, e as dicas com o atalho ficavam desatualizadas quando
 * um atalho mudava.
 */
final class AppActions {

    /** Uma acao registrada — e um {@link Action} do Swing, usavel direto em botoes e menus. */
    static final class AppAction extends AbstractAction {

        private static final long serialVersionUID = 1L;

        private final String id;
        private final String category;
        private final KeyStroke accelerator;
        private final boolean global;
        private final transient BooleanSupplier enabledWhen;
        private final transient Runnable run;

        private AppAction(String id, String name, String category, String keyStroke, boolean global,
                BooleanSupplier enabledWhen, Runnable run) {
            super(name);
            this.id = id;
            this.category = category;
            this.accelerator = (keyStroke == null) ? null : KeyStroke.getKeyStroke(keyStroke);
            if (keyStroke != null && accelerator == null) {
                throw new IllegalArgumentException("Atalho inválido: " + keyStroke);
            }
            this.global = global;
            this.enabledWhen = (enabledWhen != null) ? enabledWhen : () -> true;
            this.run = run;
            putValue(SHORT_DESCRIPTION, tooltip());
            if (accelerator != null) {
                putValue(ACCELERATOR_KEY, accelerator);
            }
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            if (enabledWhen.getAsBoolean()) {
                run.run();
            }
        }

        /** Consulta a condicao AGORA (nao o estado em cache de {@link #isEnabled()}). */
        boolean isAvailable() {
            return enabledWhen.getAsBoolean();
        }

        String id() {
            return id;
        }

        String name() {
            return (String) getValue(NAME);
        }

        String category() {
            return category;
        }

        KeyStroke accelerator() {
            return accelerator;
        }

        /** Atalho legivel ("Ctrl+Shift+P"), ou string vazia. */
        String shortcutLabel() {
            return describe(accelerator);
        }

        /** "Nome (Ctrl+X)" — a dica de qualquer botao ligado a esta acao. */
        String tooltip() {
            String s = shortcutLabel();
            return s.isEmpty() ? name() : name() + " (" + s + ")";
        }
    }

    private final Map<String, AppAction> actions = new LinkedHashMap<>();

    /**
     * Registra uma acao. {@code global=true}: o atalho vale na janela inteira
     * (ver {@link #bindShortcuts}); {@code false}: o atalho e tratado por um
     * componente especifico (ex.: o editor SQL) e aqui so aparece na dica e na
     * paleta.
     */
    AppAction register(String id, String name, String category, String keyStroke, boolean global,
            BooleanSupplier enabledWhen, Runnable run) {
        if (actions.containsKey(id)) {
            throw new IllegalArgumentException("Ação duplicada: " + id);
        }
        AppAction a = new AppAction(id, name, category, keyStroke, global, enabledWhen, run);
        for (AppAction other : actions.values()) {
            if (a.accelerator != null && a.accelerator.equals(other.accelerator)) {
                throw new IllegalArgumentException("Atalho " + a.shortcutLabel() + " usado por '" + other.id
                        + "' e '" + id + "'");
            }
        }
        actions.put(id, a);
        return a;
    }

    AppAction get(String id) {
        AppAction a = actions.get(id);
        if (a == null) {
            throw new IllegalArgumentException("Ação desconhecida: " + id);
        }
        return a;
    }

    Collection<AppAction> all() {
        return Collections.unmodifiableCollection(actions.values());
    }

    /** Liga os atalhos das acoes {@code global} na janela inteira. */
    void bindShortcuts(JComponent root) {
        for (AppAction a : actions.values()) {
            if (a.global && a.accelerator != null) {
                root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(a.accelerator, "app:" + a.id);
                root.getActionMap().put("app:" + a.id, a);
            }
        }
    }

    /** Reavalia a habilitacao de todas as acoes (botoes e menus ligados a elas acompanham sozinhos). */
    void refreshEnabled() {
        for (AppAction a : actions.values()) {
            a.setEnabled(a.isAvailable());
        }
    }

    /** Item de menu ligado a acao (texto, atalho e habilitacao vem dela). */
    JMenuItem menuItem(String id) {
        AppAction a = get(id);
        a.setEnabled(a.isAvailable());
        return new JMenuItem(a);
    }

    /** Liga um botao existente (normalmente so de icone) a acao, sem trocar o icone dele. */
    void bind(JButton button, String id) {
        AppAction a = get(id);
        javax.swing.Icon icon = button.getIcon();
        String text = button.getText();
        button.setAction(a);
        button.setIcon(icon);
        button.setText(text);
        button.setToolTipText(a.tooltip());
    }

    /** "Ctrl+Shift+Enter", "F5", "Esc"... */
    static String describe(KeyStroke ks) {
        if (ks == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int m = ks.getModifiers();
        if ((m & InputEvent.CTRL_DOWN_MASK) != 0) {
            sb.append("Ctrl+");
        }
        if ((m & InputEvent.ALT_DOWN_MASK) != 0) {
            sb.append("Alt+");
        }
        if ((m & InputEvent.SHIFT_DOWN_MASK) != 0) {
            sb.append("Shift+");
        }
        String key = switch (ks.getKeyCode()) {
            case KeyEvent.VK_ENTER -> "Enter";
            case KeyEvent.VK_ESCAPE -> "Esc";
            case KeyEvent.VK_EQUALS, KeyEvent.VK_PLUS, KeyEvent.VK_ADD -> "+";
            case KeyEvent.VK_MINUS, KeyEvent.VK_SUBTRACT -> "-";
            default -> KeyEvent.getKeyText(ks.getKeyCode());
        };
        return sb.append(key).toString();
    }
}
