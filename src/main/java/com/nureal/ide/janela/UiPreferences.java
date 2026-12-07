package com.nureal.ide.janela;

import com.nureal.ide.compartilhado.persistencia.ArquivoSeguro;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Persiste as preferencias de layout/aparencia da janela em
 *   ~/.nureal-ide/ui.conf
 *
 * Guarda: lado do painel lateral (esquerda/direita), orientacao do split de
 * resultados (horizontal/vertical), nivel de zoom da interface, modo
 * compacto (densidade), se o keep-alive de conexao esta ligado e o intervalo
 * (em segundos) usado por ele e o estado do painel lateral (modo
 * fixado/flutuante/janela, secao aberta, se esta aberto, largura, posicao e
 * tamanho da janela separada e tamanho do popup flutuante) e se o contorno
 * colorido do ambiente em volta da area de cada conexao esta ligado. Formato simples chave=valor, igual ao das
 * outras stores do projeto (ConnectionStore, SessionStore).
 */
public class UiPreferences {

    private static final String DIR_NAME = ".nureal-ide";
    private static final String FILE_NAME = "ui.conf";

    /** Indice padrao em {@code MainWindow.ZOOM_LEVELS} (100%). */
    public static final int DEFAULT_ZOOM_INDEX = 2;

    /**
     * Indice padrao em {@code MainWindow.ROW_SPACING_LEVELS} ("Padrao", 22px
     * de altura de linha) — o MESMO valor que a grade de resultados sempre
     * usou antes deste controle existir, para quem atualiza a IDE nao ver
     * nenhuma mudanca visual ate escolher um espacamento diferente.
     */
    public static final int DEFAULT_ROW_SPACING_INDEX = 1;

    private final Path file;

    public UiPreferences() {
        this(Paths.get(System.getProperty("user.home"), DIR_NAME, FILE_NAME));
    }

    public UiPreferences(Path file) {
        this.file = file;
    }

    /** Intervalo padrao do keep-alive, em segundos, quando nunca configurado. */
    public static final int DEFAULT_KEEP_ALIVE_SECONDS = 60;

    /** Estado imutavel das preferencias de UI. */
    public record State(boolean sidebarOnRight, boolean resultsVertical,
                         int zoomIndex, boolean compactMode, boolean keepAliveEnabled,
                         int keepAliveIntervalSeconds, int rowSpacingIndex,
                         String sidePanelMode, String sidePanelSection, boolean sidePanelOpen,
                         int sidePanelWidth, Rectangle sidePanelWindowBounds,
                         Dimension sidePanelFloatingSize, boolean environmentFrame) {

        public static State defaults() {
            return new State(false, false, DEFAULT_ZOOM_INDEX, false, true, DEFAULT_KEEP_ALIVE_SECONDS,
                    DEFAULT_ROW_SPACING_INDEX, DEFAULT_SIDE_PANEL_MODE, DEFAULT_SIDE_PANEL_SECTION, true,
                    DEFAULT_SIDE_PANEL_WIDTH, null, null, false);
        }
    }

    /** Painel lateral acoplado ao lado do editor por padrao (ver {@code SidePanelHost}). */
    public static final String DEFAULT_SIDE_PANEL_MODE = "DOCKED";
    public static final String DEFAULT_SIDE_PANEL_SECTION = "objetos";
    public static final int DEFAULT_SIDE_PANEL_WIDTH = 300;

    /** Le as preferencias salvas; retorna os padroes se o arquivo nao existir. */
    public State load() throws IOException {
        if (!Files.exists(file)) {
            return State.defaults();
        }
        boolean sidebarOnRight = false;
        boolean resultsVertical = false;
        int zoomIndex = DEFAULT_ZOOM_INDEX;
        boolean compactMode = false;
        // Ligado por padrao: redes corporativas derrubam conexoes ociosas em poucos minutos.
        boolean keepAliveEnabled = true;
        int keepAliveIntervalSeconds = DEFAULT_KEEP_ALIVE_SECONDS;
        int rowSpacingIndex = DEFAULT_ROW_SPACING_INDEX;
        String sidePanelMode = DEFAULT_SIDE_PANEL_MODE;
        String sidePanelSection = DEFAULT_SIDE_PANEL_SECTION;
        boolean sidePanelOpen = true;
        int sidePanelWidth = DEFAULT_SIDE_PANEL_WIDTH;
        Rectangle sidePanelWindowBounds = null;
        Dimension sidePanelFloatingSize = null;
        // Desligado por padrao (pedido do usuario): o contorno colorido do
        // ambiente em volta de cada conexao so aparece se for ligado.
        boolean environmentFrame = false;

        List<String> lines = ArquivoSeguro.readLines(file);
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            String value = line.substring(eq + 1).trim();
            switch (key) {
                case "sidebarOnRight" -> sidebarOnRight = Boolean.parseBoolean(value);
                case "resultsVertical" -> resultsVertical = Boolean.parseBoolean(value);
                case "zoomIndex" -> zoomIndex = parseIndex(value);
                case "compactMode" -> compactMode = Boolean.parseBoolean(value);
                case "keepAliveEnabled" -> keepAliveEnabled = Boolean.parseBoolean(value);
                case "keepAliveIntervalSeconds" -> keepAliveIntervalSeconds = parseSeconds(value);
                case "rowSpacingIndex" -> rowSpacingIndex = parseRowSpacingIndex(value);
                case "sidePanelMode" -> sidePanelMode = value;
                case "sidePanelSection" -> sidePanelSection = value;
                case "sidePanelOpen" -> sidePanelOpen = Boolean.parseBoolean(value);
                case "sidePanelWidth" -> sidePanelWidth = parseWidth(value);
                case "sidePanelWindowBounds" -> sidePanelWindowBounds = parseBounds(value);
                case "sidePanelFloatingSize" -> sidePanelFloatingSize = parseSize(value);
                case "environmentFrame" -> environmentFrame = Boolean.parseBoolean(value);
                default -> {
                    // ignora chaves desconhecidas (versoes futuras)
                }
            }
        }
        return new State(sidebarOnRight, resultsVertical, zoomIndex, compactMode, keepAliveEnabled,
                keepAliveIntervalSeconds, rowSpacingIndex, sidePanelMode, sidePanelSection, sidePanelOpen,
                sidePanelWidth, sidePanelWindowBounds, sidePanelFloatingSize, environmentFrame);
    }

    /** Grava as preferencias, criando a pasta se necessario. */
    public void save(State state) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("# Nureal Database IDE - preferências de layout/aparencia\n\n");
        sb.append("sidebarOnRight=").append(state.sidebarOnRight()).append('\n');
        sb.append("resultsVertical=").append(state.resultsVertical()).append('\n');
        sb.append("zoomIndex=").append(state.zoomIndex()).append('\n');
        sb.append("compactMode=").append(state.compactMode()).append('\n');
        sb.append("keepAliveEnabled=").append(state.keepAliveEnabled()).append('\n');
        sb.append("keepAliveIntervalSeconds=").append(state.keepAliveIntervalSeconds()).append('\n');
        sb.append("rowSpacingIndex=").append(state.rowSpacingIndex()).append('\n');
        sb.append("sidePanelMode=").append(state.sidePanelMode()).append('\n');
        sb.append("sidePanelSection=").append(state.sidePanelSection()).append('\n');
        sb.append("sidePanelOpen=").append(state.sidePanelOpen()).append('\n');
        sb.append("sidePanelWidth=").append(state.sidePanelWidth()).append('\n');
        sb.append("environmentFrame=").append(state.environmentFrame()).append('\n');
        Rectangle b = state.sidePanelWindowBounds();
        if (b != null) {
            sb.append("sidePanelWindowBounds=").append(b.x).append(',').append(b.y).append(',')
                    .append(b.width).append(',').append(b.height).append('\n');
        }
        Dimension f = state.sidePanelFloatingSize();
        if (f != null) {
            sb.append("sidePanelFloatingSize=").append(f.width).append(',').append(f.height).append('\n');
        }
        ArquivoSeguro.write(file, sb.toString());
    }

    private static int parseIndex(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return DEFAULT_ZOOM_INDEX;
        }
    }

    /**
     * Assim como {@link #parseIndex}, nao valida contra o tamanho real de
     * {@code MainWindow.ROW_SPACING_LEVELS} — este pacote ({@code core}) nao
     * conhece a UI de proposito (mesma razao documentada em
     * {@code SqlCompletionProviderRSyntax}). {@code MainWindow} e quem faz o
     * "clamp" final contra o array de verdade, do mesmo jeito que ja faz
     * hoje para {@code zoomIndex} (ver {@code clampZoomIndex}).
     */
    private static int parseRowSpacingIndex(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return DEFAULT_ROW_SPACING_INDEX;
        }
    }

    /** "x,y,largura,altura"; {@code null} se ausente/malformado. */
    private static Rectangle parseBounds(String s) {
        int[] v = parseInts(s, 4);
        return (v == null || v[2] <= 0 || v[3] <= 0) ? null : new Rectangle(v[0], v[1], v[2], v[3]);
    }

    /** "largura,altura"; {@code null} se ausente/malformado. */
    private static Dimension parseSize(String s) {
        int[] v = parseInts(s, 2);
        return (v == null || v[0] <= 0 || v[1] <= 0) ? null : new Dimension(v[0], v[1]);
    }

    private static int[] parseInts(String s, int count) {
        String[] parts = s.split(",");
        if (parts.length != count) {
            return null;
        }
        int[] v = new int[count];
        try {
            for (int i = 0; i < count; i++) {
                v[i] = Integer.parseInt(parts[i].trim());
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return v;
    }

    private static int parseWidth(String s) {
        try {
            int v = Integer.parseInt(s);
            return (v > 0) ? v : DEFAULT_SIDE_PANEL_WIDTH;
        } catch (NumberFormatException e) {
            return DEFAULT_SIDE_PANEL_WIDTH;
        }
    }

    private static int parseSeconds(String s) {
        try {
            int v = Integer.parseInt(s);
            return (v > 0) ? v : DEFAULT_KEEP_ALIVE_SECONDS;
        } catch (NumberFormatException e) {
            return DEFAULT_KEEP_ALIVE_SECONDS;
        }
    }
}
