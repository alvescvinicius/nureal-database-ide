package com.nureal.ide.compartilhado.designsystem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThemeManagerTest {

    @TempDir
    Path dir;

    @Test
    void salvaERecarregaOTema() {
        Path file = dir.resolve("theme.conf");
        ThemeManager.save(file, AppTheme.NORD);
        assertEquals(AppTheme.NORD, ThemeManager.load(file));
    }

    @Test
    void semArquivoOuValorInvalidoUsaOEscuroPadrao() {
        assertEquals(AppTheme.DARK, ThemeManager.load(dir.resolve("nao-existe.conf")));
        assertEquals(AppTheme.DARK, AppTheme.parse("TEMA_QUE_NAO_EXISTE"));
        assertEquals(AppTheme.PAPER, AppTheme.parse(" paper "));
    }

    @Test
    void temasOriginaisNaoSobrepoemNadaDoFlatLaf() {
        assertTrue(ThemeManager.extraDefaults(AppTheme.DARK).isEmpty());
        assertTrue(ThemeManager.extraDefaults(AppTheme.LIGHT).isEmpty());
    }

    @Test
    void temaComPaletaDefineFundoTextoESelecao() {
        Map<String, String> m = ThemeManager.extraDefaults(AppTheme.GRUVBOX);
        assertEquals("#282828", m.get("@background"));
        assertEquals("#EBDBB2", m.get("@foreground"));
        assertEquals("#504945", m.get("Tree.selectionBackground"));
        assertEquals("#32302F", m.get("Table.background"));
    }

    @Test
    void cadaGrupoVaiDoConfortavelAoClassicoEEscurosVemAntes() {
        AppTheme[] all = AppTheme.values();
        int firstLight = -1;
        for (int i = 0; i < all.length; i++) {
            if (!all[i].dark() && firstLight < 0) {
                firstLight = i;
            }
            if (firstLight >= 0) {
                assertTrue(!all[i].dark(), "tema escuro depois dos claros: " + all[i]);
            }
        }
        assertEquals(AppTheme.GRAPHITE_SOFT, all[0]);
        assertEquals(AppTheme.MIST, all[firstLight]);
    }

    @Test
    void coresDeCodigoTemContrasteMinimoAA() {
        for (AppTheme t : AppTheme.values()) {
            AppTheme.Palette p = t.palette();
            if (p == null) {
                continue;
            }
            int bg = p.editor();
            for (int fg : new int[] { p.foreground(), p.keyword(), p.function(), p.string(), p.number(), p.bool(),
                    p.variable() }) {
                assertTrue(contrast(fg, bg) >= 4.5, t + String.format(" cor #%06X sobre #%06X", fg, bg));
            }
            assertTrue(contrast(p.comment(), bg) >= 3.0, t + " comentario");
            assertTrue(contrast(p.selectionForeground(), p.selection()) >= 4.5, t + " selecao");
            assertTrue(contrast(p.muted(), p.background()) >= 4.0, t + " texto secundario");
        }
    }

    @Test
    void alternarVoltaAoUltimoTemaDoGrupoOposto() {
        ThemeManager.install(AppTheme.NORD);
        ThemeManager.install(AppTheme.PAPER);
        assertEquals(AppTheme.NORD, ThemeManager.toggleTarget());
        ThemeManager.install(AppTheme.NORD);
        assertEquals(AppTheme.PAPER, ThemeManager.toggleTarget());
        assertEquals(new java.awt.Color(0x3B4252), GridTheme.HOVER_BACKGROUND);
        ThemeManager.install(AppTheme.DARK);
    }

    private static double luminance(int rgb) {
        double[] c = { (rgb >> 16 & 255) / 255.0, (rgb >> 8 & 255) / 255.0, (rgb & 255) / 255.0 };
        for (int i = 0; i < 3; i++) {
            c[i] = c[i] <= 0.03928 ? c[i] / 12.92 : Math.pow((c[i] + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    private static double contrast(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }
}
