package com.nureal.ide.janela;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

import org.junit.jupiter.api.Test;

class AppActionsTest {

    private static AppActions sample() {
        AppActions actions = new AppActions();
        actions.register("run", "Executar", "Execução", "control ENTER", false, () -> true, () -> { });
        actions.register("editorFocus", "Expandir editor", "Exibição", "control shift 1", true, () -> true, () -> { });
        actions.register("resultsFocus", "Expandir resultados", "Exibição", "control shift 2", true, () -> true,
                () -> { });
        actions.register("theme", "Alternar tema", "Exibição", null, false, () -> true, () -> { });
        actions.reserve("control Z", "Editor SQL: desfazer");
        return actions;
    }

    @Test
    void soAcoesGlobaisOuSemAtalhoSaoPersonalizaveis() {
        AppActions actions = sample();
        assertEquals(false, actions.get("run").customizable());
        assertEquals(true, actions.get("editorFocus").customizable());
        assertEquals(true, actions.get("theme").customizable());
    }

    @Test
    void overridesGuardaSoODiferenteDoPadrao() {
        AppActions actions = sample();
        actions.get("theme").setAccelerator(KeyStroke.getKeyStroke("control shift 7"));
        actions.get("resultsFocus").setAccelerator(null);

        Map<String, KeyStroke> overrides = actions.overrides();

        assertEquals(2, overrides.size());
        assertEquals(KeyStroke.getKeyStroke("control shift 7"), overrides.get("theme"));
        assertTrue(overrides.containsKey("resultsFocus"));
        assertNull(overrides.get("resultsFocus"));
        assertEquals("Alternar tema (Ctrl+Shift+7)", actions.get("theme").tooltip());
    }

    @Test
    void aplicarOverridesIgnoraTeclaFixaEResolveConflito() {
        AppActions actions = sample();
        Map<String, KeyStroke> saved = new LinkedHashMap<>();
        saved.put("theme", KeyStroke.getKeyStroke("control ENTER")); // fixo do editor
        saved.put("resultsFocus", KeyStroke.getKeyStroke("control shift 1")); // mesmo do editorFocus padrao
        saved.put("acaoQueNaoExisteMais", KeyStroke.getKeyStroke("control shift 8"));

        actions.applyOverrides(saved);

        assertNull(actions.get("theme").accelerator());
        assertEquals(KeyStroke.getKeyStroke("control shift 1"), actions.get("editorFocus").accelerator());
        assertNull(actions.get("resultsFocus").accelerator());
        assertEquals("Editor SQL: desfazer", actions.fixedOwner(KeyStroke.getKeyStroke("control Z")));
        assertEquals("Executar", actions.fixedOwner(KeyStroke.getKeyStroke("control ENTER")));
    }

    @Test
    void religarAtalhosDesligaATeclaAntiga() {
        AppActions actions = sample();
        JPanel root = new JPanel();
        actions.bindShortcuts(root);
        KeyStroke old = KeyStroke.getKeyStroke("control shift 1");
        assertEquals("app:editorFocus", root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(old));

        actions.get("editorFocus").setAccelerator(KeyStroke.getKeyStroke("control shift 9"));
        actions.bindShortcuts(root);

        assertNull(root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(old));
        assertEquals("app:editorFocus", root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .get(KeyStroke.getKeyStroke("control shift 9")));
    }
}
