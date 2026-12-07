package com.nureal.ide.compartilhado.designsystem;

import com.nureal.ide.compartilhado.persistencia.ArquivoSeguro;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.nureal.ide.compartilhado.log.AppLogger;

/**
 * Instala e lembra o tema da IDE ({@link AppTheme}). Ponto unico que:
 * <ul>
 * <li>configura o FlatLaf (escuro/claro) com as cores do tema como
 * "extra defaults" — sobrepoem o {@code FlatLaf.properties} so nos temas com
 * paleta propria; os temas originais ficam exatamente como antes;</li>
 * <li>troca a paleta da grade ({@link GridTheme}) e sobrepoe as cores de
 * superficie, selecao, texto e sintaxe do tema;</li>
 * <li>responde as cores do editor SQL (fundo, gutter, selecao, sintaxe), que
 * nao fazem parte do Look and Feel;</li>
 * <li>grava a escolha em {@code ~/.nureal-ide/theme.conf} — antes o app
 * sempre abria no escuro, mesmo depois de trocar para o claro.</li>
 * </ul>
 * Quem troca o tema com a janela aberta ainda precisa chamar
 * {@code FlatLaf.updateUI()} e reaplicar as partes pintadas a mao (ver
 * {@code MainWindow#applyTheme}).
 */
public final class ThemeManager {

    private static final Path FILE = Paths.get(System.getProperty("user.home"), ".nureal-ide", "theme.conf");

    private static AppTheme current = AppTheme.DARK;
    /** Ultimo tema escuro e ultimo claro usados — o atalho "alternar claro/escuro" volta para eles. */
    private static AppTheme lastDark = AppTheme.DARK;
    private static AppTheme lastLight = AppTheme.LIGHT;

    private ThemeManager() {
    }

    public static AppTheme current() {
        return current;
    }

    /** Instala o tema salvo (ou o padrao) — chamado uma vez, antes de qualquer janela existir. */
    public static void installSaved() {
        install(load(FILE));
    }

    /** Instala o tema (Look and Feel + paletas) sem gravar a escolha. */
    public static void install(AppTheme theme) {
        AppTheme t = (theme != null) ? theme : AppTheme.DARK;
        current = t;
        if (t.dark()) {
            lastDark = t;
        } else {
            lastLight = t;
        }
        FlatLaf.setGlobalExtraDefaults(extraDefaults(t));
        if (t.dark()) {
            FlatDarkLaf.setup();
        } else {
            FlatLightLaf.setup();
        }
        GridTheme.applyPalette(t.dark());
        applyGridOverrides(t.palette());
    }

    /** Grava o tema escolhido (falha de disco so e registrada no log). */
    public static void save(AppTheme theme) {
        save(FILE, theme);
    }

    /** Tema para o atalho "alternar claro/escuro": o ultimo do grupo oposto. */
    public static AppTheme toggleTarget() {
        return current.dark() ? lastLight : lastDark;
    }

    // ---------- Persistencia (visivel no pacote para teste) ----------

    static AppTheme load(Path file) {
        try {
            if (Files.exists(file)) {
                for (String raw : ArquivoSeguro.readLines(file)) {
                    String line = raw.trim();
                    if (line.startsWith("theme=")) {
                        return AppTheme.parse(line.substring("theme=".length()));
                    }
                }
            }
        } catch (IOException ex) {
            AppLogger.fine("Não foi possível ler o tema salvo: " + file, ex);
        }
        return AppTheme.DARK;
    }

    static void save(Path file, AppTheme theme) {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            ArquivoSeguro.write(file, "# Nureal Database IDE - tema\ntheme=" + theme.name() + "\n");
        } catch (IOException ex) {
            AppLogger.fine("Não foi possível gravar o tema: " + file, ex);
        }
    }

    // ---------- FlatLaf ----------

    /**
     * Chaves do FlatLaf sobrepostas pelo tema. Variaveis ({@code @background},
     * {@code @foreground}) recalculam as cores derivadas (botoes, bordas,
     * cabecalhos); as chaves explicitas cobrem o que o {@code FlatLaf.properties}
     * da IDE fixa com valores proprios.
     */
    static Map<String, String> extraDefaults(AppTheme theme) {
        AppTheme.Palette p = theme.palette();
        if (p == null) {
            return Collections.emptyMap();
        }
        Map<String, String> m = new LinkedHashMap<>();
        m.put("@background", hex(p.background()));
        m.put("@foreground", hex(p.foreground()));
        m.put("@disabledForeground", hex(p.muted()));
        for (String k : new String[] { "Panel", "TabbedPane", "ScrollPane", "MenuBar", "ToolBar", "SplitPane",
                "TitlePane", "OptionPane", "RootPane" }) {
            m.put(k + ".background", hex(p.background()));
        }
        m.put("TitlePane.inactiveBackground", hex(p.background()));
        m.put("TabbedPane.contentAreaColor", hex(p.background()));
        for (String k : new String[] { "TextField", "FormattedTextField", "PasswordField", "ComboBox", "Spinner",
                "List", "Tree", "Table", "TextArea", "TextPane", "EditorPane", "Viewport", "PopupMenu",
                "MenuItem", "CheckBoxMenuItem", "RadioButtonMenuItem", "ToolTip" }) {
            m.put(k + ".background", hex(p.surface()));
        }
        for (String k : new String[] { "Component.borderColor", "Component.disabledBorderColor",
                "Separator.foreground", "Table.gridColor", "PopupMenu.borderColor", "TableHeader.separatorColor",
                "TableHeader.bottomSeparatorColor", "ToolTip.borderColor" }) {
            m.put(k, hex(p.border()));
        }
        for (String k : new String[] { "List", "Tree", "Table", "Menu", "MenuItem", "CheckBoxMenuItem",
                "RadioButtonMenuItem", "MenuBar", "ComboBox" }) {
            m.put(k + ".selectionBackground", hex(p.selection()));
            m.put(k + ".selectionForeground", hex(p.selectionForeground()));
        }
        m.put("Tree.selectionInactiveBackground", hex(p.selection()));
        m.put("Table.selectionInactiveBackground", hex(p.selection()));
        m.put("List.selectionInactiveBackground", hex(p.selection()));
        m.put("Label.disabledForeground", hex(p.muted()));
        m.put("TextComponent.selectionBackground", hex(p.editorSelection()));
        m.put("TextComponent.selectionForeground", hex(p.foreground()));
        return m;
    }

    private static String hex(int rgb) {
        return String.format("#%06X", rgb & 0xFFFFFF);
    }

    // ---------- Grade de resultados ----------

    private static void applyGridOverrides(AppTheme.Palette p) {
        if (p == null) {
            return;
        }
        Color fg = c(p.foreground());
        GridTheme.COLOR_DEFAULT_TEXT = fg;
        GridTheme.COLOR_OBJECT_NAME = fg;
        GridTheme.COLOR_COLUMN_NAME = fg;
        GridTheme.COLOR_KEYWORD = c(p.keyword());
        GridTheme.COLOR_TEXTUAL = c(p.string());
        GridTheme.COLOR_INTEGER = c(p.number());
        GridTheme.COLOR_DECIMAL = c(p.number());
        GridTheme.COLOR_BOOLEAN = c(p.bool());
        GridTheme.COLOR_NULL = c(p.comment());

        GridTheme.SELECTION_BACKGROUND = c(p.selection());
        GridTheme.SELECTION_FOREGROUND = c(p.selectionForeground());
        GridTheme.ACTIVE_CELL_BORDER = c(p.muted());
        GridTheme.ZEBRA_EVEN = c(p.surface());
        GridTheme.ZEBRA_ODD = c(p.zebraOdd());
        GridTheme.HOVER_BACKGROUND = c(p.hover());
        GridTheme.GRID_LINE = c(p.border());
        GridTheme.HEADER_BACKGROUND = c(p.background());
        GridTheme.HEADER_FOREGROUND = fg;
        GridTheme.HEADER_BORDER = c(p.border());
        GridTheme.SORT_INDICATOR_INACTIVE = c(p.muted());
        GridTheme.GUTTER_BACKGROUND = c(p.background());
        GridTheme.GUTTER_FOREGROUND = c(p.gutterForeground());
        GridTheme.MUTED_TEXT = c(p.muted());
    }

    // ---------- Editor SQL e superficies pintadas a mao ----------

    /**
     * "Claro padrao": superficie de conteudo e texto SEM branco/preto puros
     * (pedido do usuario: o claro agredia a vista) — mesmos valores do
     * {@code FlatLaf.properties} ([light]) e de {@link GridTheme}.
     */
    private static final Color LIGHT_SURFACE = new Color(0xF3F4F6);
    private static final Color LIGHT_TEXT = new Color(0x2F343A);

    private static AppTheme.Palette palette() {
        return current.palette();
    }

    private static boolean dark() {
        return current.dark();
    }

    public static Color editorBackground() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.editor()) : (dark() ? new Color(0x1E1E1E) : LIGHT_SURFACE);
    }

    public static Color editorForeground() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.foreground()) : (dark() ? new Color(0xD4D4D4) : LIGHT_TEXT);
    }

    /** Faixas de apoio do editor e da grade (gutter, trilha de navegacao, barra de filtro). */
    public static Color chromeBackground() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.gutterBackground()) : (dark() ? new Color(0x1A1B1E) : new Color(0xE8EAED));
    }

    public static Color gutterBorder() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.border()) : (dark() ? new Color(0x33363A) : new Color(0xDADDE1));
    }

    public static Color lineNumberForeground() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.gutterForeground()) : null;
    }

    public static Color editorSelection() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.editorSelection()) : (dark() ? new Color(0x264F78) : new Color(0xC9D9EA));
    }

    public static Color currentLine() {
        return dark() ? new Color(0xFF, 0xFF, 0xFF, 12) : new Color(0x00, 0x00, 0x00, 10);
    }

    public static Color syntaxComment() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.comment()) : (dark() ? new Color(0x7F848E) : new Color(0x7D858E));
    }

    public static Color syntaxFunction() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.function()) : (dark() ? new Color(0xDCDCAA) : new Color(0x6E651A));
    }

    public static Color syntaxIdentifier() {
        return editorForeground();
    }

    public static Color syntaxVariable() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.variable()) : (dark() ? new Color(0x9CDCFE) : new Color(0x2C5F96));
    }

    /** Fundo de cartoes flutuantes (ex.: "Executando..." sobre os resultados). */
    public static Color cardBackground() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.surface()) : (dark() ? new Color(0x2B2D30) : LIGHT_SURFACE);
    }

    public static Color cardBorder() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.border()) : (dark() ? new Color(0x44484D) : new Color(0xDADDE1));
    }

    /** Texto das categorias/caminho na arvore de objetos. */
    public static Color treePathForeground() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.foreground()) : (dark() ? new Color(0xC7CBD1) : new Color(0x4B5563));
    }

    /** Fundo da linha selecionada na arvore de objetos. */
    public static Color treeSelection() {
        AppTheme.Palette p = palette();
        return p != null ? c(p.selection()) : (dark() ? new Color(0x3A3F47) : new Color(0xD3D8DF));
    }

    private static Color c(int rgb) {
        return new Color(rgb);
    }
}
