package com.nureal.ide.janela;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.InputMap;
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
 *
 * <p>Os atalhos das acoes {@link AppAction#customizable() personalizaveis}
 * podem ser trocados pelo usuario (ver {@link ShortcutsDialog} e
 * {@link ShortcutPreferences}); as demais tem o atalho tratado por um
 * componente especifico (ex.: Ctrl+Enter no editor SQL) e ficam fixas.
 */
final class AppActions {

    /** Uma acao registrada — e um {@link Action} do Swing, usavel direto em botoes e menus. */
    static final class AppAction extends AbstractAction {

        private static final long serialVersionUID = 1L;

        private final String id;
        private final String category;
        private final KeyStroke defaultAccelerator;
        private KeyStroke accelerator;
        private final boolean global;
        private final transient BooleanSupplier enabledWhen;
        private final transient Runnable run;

        private AppAction(String id, String name, String category, String keyStroke, boolean global,
                BooleanSupplier enabledWhen, Runnable run) {
            super(name);
            this.id = id;
            this.category = category;
            this.defaultAccelerator = (keyStroke == null) ? null : KeyStroke.getKeyStroke(keyStroke);
            this.accelerator = defaultAccelerator;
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

        KeyStroke defaultAccelerator() {
            return defaultAccelerator;
        }

        /**
         * {@code true} quando o usuario pode trocar o atalho: acoes globais
         * (atalho ligado na janela inteira) e acoes sem atalho padrao (que
         * passam a valer na janela inteira se ganharem um). As demais tem o
         * atalho tratado por um componente (ex.: Ctrl+Enter no editor).
         */
        boolean customizable() {
            return global || defaultAccelerator == null;
        }

        /** Troca o atalho ({@code null} = sem atalho); botoes e menus ligados a acao atualizam a dica sozinhos. */
        void setAccelerator(KeyStroke ks) {
            if (!customizable()) {
                throw new IllegalStateException("Atalho fixo: " + id);
            }
            this.accelerator = ks;
            putValue(ACCELERATOR_KEY, ks);
            putValue(SHORT_DESCRIPTION, tooltip());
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
    /** Teclas usadas fora deste registro (editor SQL, edicao de texto, Alt+1..9...) -&gt; quem usa. */
    private final Map<KeyStroke, String> reserved = new LinkedHashMap<>();
    /** Teclas ligadas na ultima chamada de {@link #bindShortcuts}, para poder desligar ao religar. */
    private final List<KeyStroke> boundKeys = new ArrayList<>();
    private JComponent boundRoot;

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

    /**
     * Liga os atalhos das acoes personalizaveis na janela inteira. Pode ser
     * chamado de novo depois de trocar atalhos: desliga antes as teclas que a
     * chamada anterior tinha ligado.
     */
    void bindShortcuts(JComponent root) {
        InputMap im = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        if (boundRoot == root) {
            for (KeyStroke ks : boundKeys) {
                im.remove(ks);
            }
        }
        boundKeys.clear();
        boundRoot = root;
        for (AppAction a : actions.values()) {
            if (a.customizable() && a.accelerator != null) {
                im.put(a.accelerator, "app:" + a.id);
                root.getActionMap().put("app:" + a.id, a);
                boundKeys.add(a.accelerator);
            }
        }
    }

    /** Marca uma tecla como usada fora deste registro (nao pode virar atalho de uma acao). */
    void reserve(String keyStroke, String usedBy) {
        KeyStroke ks = KeyStroke.getKeyStroke(keyStroke);
        if (ks == null) {
            throw new IllegalArgumentException("Atalho inválido: " + keyStroke);
        }
        reserved.put(ks, usedBy);
    }

    /**
     * Quem ja usa {@code ks} de forma FIXA (tecla reservada ou atalho de uma
     * acao nao personalizavel), ou {@code null} se esta livre para as acoes
     * personalizaveis.
     */
    String fixedOwner(KeyStroke ks) {
        if (ks == null) {
            return null;
        }
        String r = reserved.get(ks);
        if (r != null) {
            return r;
        }
        for (AppAction a : actions.values()) {
            if (!a.customizable() && ks.equals(a.accelerator)) {
                return a.name();
            }
        }
        return null;
    }

    /** Atalhos que diferem do padrao, por id da acao ({@code null} = atalho removido) — o que vai para o disco. */
    Map<String, KeyStroke> overrides() {
        Map<String, KeyStroke> out = new LinkedHashMap<>();
        for (AppAction a : actions.values()) {
            if (a.customizable() && !Objects.equals(a.accelerator, a.defaultAccelerator)) {
                out.put(a.id, a.accelerator);
            }
        }
        return out;
    }

    /**
     * Aplica atalhos salvos pelo usuario. Ignora ids desconhecidos (acao
     * removida numa versao nova), acoes de atalho fixo e teclas reservadas.
     * Se dois atalhos acabarem iguais (ex.: um padrao novo coincidiu com uma
     * troca antiga do usuario), o que foi trocado pelo usuario fica sem
     * atalho — nunca duas acoes na mesma tecla.
     */
    void applyOverrides(Map<String, KeyStroke> overrides) {
        for (Map.Entry<String, KeyStroke> e : overrides.entrySet()) {
            AppAction a = actions.get(e.getKey());
            if (a == null || !a.customizable() || fixedOwner(e.getValue()) != null) {
                continue;
            }
            a.setAccelerator(e.getValue());
        }
        Map<KeyStroke, AppAction> seen = new LinkedHashMap<>();
        for (AppAction a : actions.values()) {
            if (a.accelerator == null) {
                continue;
            }
            AppAction other = seen.get(a.accelerator);
            if (other == null) {
                seen.put(a.accelerator, a);
                continue;
            }
            boolean aChanged = !Objects.equals(a.accelerator, a.defaultAccelerator);
            AppAction loser = (aChanged && a.customizable()) ? a : other;
            if (!loser.customizable()) {
                loser = a;
            }
            if (loser == other) {
                seen.put(a.accelerator, a);
            }
            loser.setAccelerator(null);
        }
    }

    /** Volta todas as acoes personalizaveis ao atalho padrao. */
    void resetAll() {
        for (AppAction a : actions.values()) {
            if (a.customizable()) {
                a.setAccelerator(a.defaultAccelerator);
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
        if ((m & InputEvent.META_DOWN_MASK) != 0) {
            sb.append("Meta+");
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
