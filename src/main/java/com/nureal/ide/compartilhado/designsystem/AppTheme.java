package com.nureal.ide.compartilhado.designsystem;

/**
 * Catalogo de temas da IDE, na ordem do menu: escuros e depois claros, cada
 * grupo do mais CONFORTAVEL (baixo contraste, sem preto/branco puros) ao mais
 * CLASSICO. Cada tema define uma paleta unica usada pela janela (FlatLaf),
 * pela grade de resultados ({@link GridTheme}) e pelo editor SQL (fundo,
 * gutter, selecao e destaque de sintaxe) — ver {@link ThemeManager}.
 * <p>
 * Todas as cores de codigo tem contraste de pelo menos 4.5:1 (WCAG AA) com o
 * fundo do editor; comentarios ficam acima de 3:1 de proposito (mais
 * apagados, para nao competir com o codigo). Os classicos (Nord, Solarized,
 * One Dark) mantem os tons originais, so com a luminosidade ajustada onde o
 * original ficava abaixo disso.
 * <p>
 * {@link #DARK}/{@link #LIGHT} nao tem paleta propria: sao os temas
 * originais do app, desenhados pelo {@code FlatLaf.properties} e pelos
 * valores padrao de {@link GridTheme}/{@code SqlEditorPane}.
 */
public enum AppTheme {

    GRAPHITE_SOFT("Grafite suave", true,
            "Escuro de baixo contraste, sem preto puro nem branco puro: o mais descansado para sessoes longas.",
            new Palette(0x25272A, 0x2B2D31, 0x26282B, 0xC8CCD1, 0x8F969F, 0x3A3E44, 0x3A4048, 0xE2E5E9, 0x33363B, 0x2F3135, 0x222427, 0x737A83, 0x34465A, 0x7FA7DA, 0xD7C98C, 0x9DBF8A, 0xD2AA74, 0xBE9AD0, 0x7A828D, 0x8FB8D8)),
    NORD("Nord", true,
            "Escuro azulado e frio, cores pasteis; muito confortavel a noite.",
            new Palette(0x2E3440, 0x323946, 0x2E3440, 0xD8DEE9, 0x8D97AB, 0x434C5E, 0x434C5E, 0xECEFF4, 0x3B4252, 0x353C4A, 0x2B303B, 0x6C7890, 0x434C5E, 0x81A1C1, 0x88C0D0, 0xA3BE8C, 0xC29CBB, 0xD99478, 0x7B88A1, 0x8FBCBB)),
    GRUVBOX("Gruvbox", true,
            "Escuro quente (marrom/creme), reduz a sensacao de luz azul.",
            new Palette(0x282828, 0x32302F, 0x282828, 0xEBDBB2, 0xA89984, 0x504945, 0x504945, 0xFBF1C7, 0x3C3836, 0x37342F, 0x282828, 0x7C6F64, 0x504945, 0xFB6550, 0x8EC07C, 0xB8BB26, 0xD3869B, 0xD3869B, 0x928374, 0x83A598)),
    DARK("Escuro padrão", true,
            "O tema escuro original do Nureal.",
            null),
    ONE_DARK("One Dark", true,
            "Classico do Atom/VS Code, contraste equilibrado.",
            new Palette(0x21252B, 0x282C34, 0x282C34, 0xABB2BF, 0x7F848E, 0x3A3F4B, 0x3E4451, 0xD7DAE0, 0x2C313A, 0x2C3039, 0x282C34, 0x6B7280, 0x3E4451, 0xC678DD, 0x61AFEF, 0x98C379, 0xD19A66, 0xD19A66, 0x7F848E, 0xE5808A)),
    SOLARIZED_DARK("Solarized escuro", true,
            "Classico de Ethan Schoonover, tons calibrados (ajustado para legibilidade).",
            new Palette(0x073642, 0x002B36, 0x002B36, 0x93A1A1, 0x839496, 0x0E4B59, 0x174652, 0xEEE8D5, 0x0A3A46, 0x03313C, 0x073642, 0x71878E, 0x174652, 0x8FA300, 0x4A9FE0, 0x2AA198, 0xE5609F, 0xE26B35, 0x6C8389, 0xB58900)),
    MIST("Nevoa", false,
            "Claro suave em cinza-azulado: sem branco puro, menos ofuscamento.",
            new Palette(0xE4E7EA, 0xEDF0F2, 0xEDF0F2, 0x2F3A45, 0x5F6B77, 0xD2D8DE, 0xD0D9E2, 0x1E2A35, 0xE3E8EC, 0xE8EBEE, 0xE4E7EA, 0x7A8593, 0xC6D5E6, 0x3A62A0, 0x7A5A00, 0x2C7545, 0x0F6E8C, 0x8340A8, 0x7B858F, 0x00658A)),
    PAPER("Papel (sepia)", false,
            "Claro quente, como papel; confortavel em ambientes iluminados.",
            new Palette(0xEAE3D2, 0xF1EADC, 0xF1EADC, 0x433A2E, 0x6F6555, 0xDACFB8, 0xE0D3B8, 0x2E271E, 0xE8E0CC, 0xECE5D5, 0xEAE3D2, 0x8C806A, 0xE3D5B3, 0x2F5D8A, 0x8A5A12, 0x44702A, 0xA0522D, 0x8E3B7A, 0x8F846F, 0x1F6E78)),
    LIGHT("Claro padrão", false,
            "O tema claro original do Nureal, suavizado: cinza claro e grafite, sem branco nem preto puros.",
            null),
    SOLARIZED_LIGHT("Solarized claro", false,
            "Classico de Ethan Schoonover (ajustado para legibilidade).",
            new Palette(0xEAE4D0, 0xF6EFDC, 0xF6EFDC, 0x4A5F66, 0x5A6C72, 0xDDD6C0, 0xE3DCC4, 0x073642, 0xEEE7D2, 0xF1EAD6, 0xEAE4D0, 0x7E8E8E, 0xE0D8BE, 0x5E6C00, 0x1C6CA6, 0x167469, 0xAD2466, 0xA93A0E, 0x788787, 0x7F6000));

    /**
     * Cores de um tema (RGB). {@code background}: janela, paineis e
     * cabecalhos; {@code surface}: listas, arvores, campos e linhas pares da
     * grade; {@code editor}: fundo do editor SQL.
     */
    public record Palette(int background, int surface, int editor, int foreground, int muted, int border,
            int selection, int selectionForeground, int hover, int zebraOdd, int gutterBackground,
            int gutterForeground, int editorSelection, int keyword, int function, int string, int number,
            int bool, int comment, int variable) {
    }

    private final String label;
    private final boolean dark;
    private final String description;
    private final Palette palette;

    AppTheme(String label, boolean dark, String description, Palette palette) {
        this.label = label;
        this.dark = dark;
        this.description = description;
        this.palette = palette;
    }

    public String label() {
        return label;
    }

    public boolean dark() {
        return dark;
    }

    public String description() {
        return description;
    }

    /** {@code null} nos temas originais ({@link #DARK}/{@link #LIGHT}). */
    public Palette palette() {
        return palette;
    }

    /** Tema pelo nome salvo; desconhecido/vazio = {@link #DARK} (padrao do app). */
    public static AppTheme parse(String name) {
        if (name != null) {
            for (AppTheme t : values()) {
                if (t.name().equalsIgnoreCase(name.trim())) {
                    return t;
                }
            }
        }
        return DARK;
    }
}
