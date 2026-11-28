package com.nureal.ide.conexao;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import com.nureal.ide.compartilhado.log.AppLogger;
import com.nureal.ide.compartilhado.persistencia.ArquivoSeguro;

/**
 * Cores escolhidas pelo usuario para cada ambiente (DEV/HML/PROD), gravadas
 * em {@code ~/.nureal-ide/env-colors.conf}. Ambiente sem escolha usa a cor
 * padrao ({@link Environment#defaultColor()}). {@link Environment#color()}
 * le daqui, entao selo, aba e pilula acompanham a escolha.
 */
public final class EnvironmentColors {

    private static final Path FILE = Paths.get(System.getProperty("user.home"), ".nureal-ide", "env-colors.conf");
    private static final Map<Environment, Color> OVERRIDES = new EnumMap<>(Environment.class);

    private EnvironmentColors() {
    }

    /** Cor em uso (escolhida ou padrao). */
    public static synchronized Color colorOf(Environment env) {
        Color c = OVERRIDES.get(env);
        return (c != null) ? c : env.defaultColor();
    }

    /** {@code true} se o usuario escolheu uma cor propria para {@code env}. */
    public static synchronized boolean isCustom(Environment env) {
        return OVERRIDES.containsKey(env);
    }

    /** Define as cores (null ou igual ao padrao = volta ao padrao) e grava. */
    public static void apply(Map<Environment, Color> colors) {
        synchronized (EnvironmentColors.class) {
            OVERRIDES.clear();
            for (Map.Entry<Environment, Color> e : colors.entrySet()) {
                if (e.getValue() != null && !e.getValue().equals(e.getKey().defaultColor())) {
                    OVERRIDES.put(e.getKey(), e.getValue());
                }
            }
        }
        save(FILE);
    }

    /** Carrega as cores salvas (chamado uma vez na abertura). Arquivo ausente/invalido = padroes. */
    public static void load() {
        load(FILE);
    }

    static synchronized void load(Path file) {
        OVERRIDES.clear();
        try {
            for (String raw : ArquivoSeguro.readLines(file)) {
                String line = raw.trim();
                int eq = line.indexOf('=');
                if (line.isEmpty() || line.startsWith("#") || eq < 0) {
                    continue;
                }
                Environment env = Environment.parse(line.substring(0, eq));
                Color color = parseColor(line.substring(eq + 1));
                if (env != null && color != null) {
                    OVERRIDES.put(env, color);
                }
            }
        } catch (IOException ex) {
            AppLogger.fine("Nao foi possivel ler as cores dos ambientes", ex);
        }
    }

    static synchronized void save(Path file) {
        StringBuilder sb = new StringBuilder("# Nureal Database IDE - cores dos ambientes (DEV/HML/PROD)\n");
        for (Map.Entry<Environment, Color> e : OVERRIDES.entrySet()) {
            sb.append(e.getKey().name()).append('=').append(toHex(e.getValue())).append('\n');
        }
        try {
            ArquivoSeguro.write(file, sb.toString());
        } catch (IOException ex) {
            AppLogger.warning("Nao foi possivel gravar as cores dos ambientes", ex);
        }
    }

    /** "#RRGGBB". */
    public static String toHex(Color c) {
        return String.format("#%06X", c.getRGB() & 0xFFFFFF);
    }

    static Color parseColor(String value) {
        String v = value.trim().toUpperCase(Locale.ROOT);
        if (v.startsWith("#")) {
            v = v.substring(1);
        }
        if (!v.matches("[0-9A-F]{6}")) {
            return null;
        }
        return new Color(Integer.parseInt(v, 16));
    }
}
