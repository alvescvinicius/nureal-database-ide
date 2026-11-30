package com.nureal.ide.conexao;

import java.awt.Color;
import java.util.Locale;

/**
 * Ambiente de uma conexao. Colore o selo do cartao de conexao e a aba da
 * conexao; em {@link #PRODUCTION}, qualquer escrita (INSERT/UPDATE/DELETE/DDL)
 * pede uma confirmacao a mais antes de rodar.
 */
public enum Environment {
    DEVELOPMENT("Desenvolvimento", "DEV", new Color(0x1E9147)),
    STAGING("Homologação", "HML", new Color(0xC99A06)),
    PRODUCTION("Produção", "PROD", new Color(0xD93A3A));

    private final String label;
    private final String badge;
    private final Color color;

    Environment(String label, String badge, Color color) {
        this.label = label;
        this.badge = badge;
        this.color = color;
    }

    /** Nome por extenso (combo do cadastro, dicas). */
    public String label() {
        return label;
    }

    /** Sigla curta do selo ("DEV", "HML", "PROD"). */
    public String badge() {
        return badge;
    }

    /** Cor em uso: a escolhida pelo usuario (ver {@link EnvironmentColors}) ou a padrao. */
    public Color color() {
        return EnvironmentColors.colorOf(this);
    }

    /** Cor de fabrica deste ambiente. */
    public Color defaultColor() {
        return color;
    }

    @Override
    public String toString() {
        return label;
    }

    /** Valor salvo no arquivo de conexoes; {@code null} se ausente/desconhecido. */
    public static Environment parse(String value) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Palpite para conexoes salvas antes deste campo existir: o ambiente vinha
     * so como convencao no nome (ex.: "[ prod ] - erp"). "prod"/"prd" vira
     * producao; "homolog"/"hml"/"stag"/"qa" vira homologacao; o resto,
     * desenvolvimento.
     */
    public static Environment inferFromName(String name) {
        String n = (name == null) ? "" : name.toLowerCase(Locale.ROOT);
        if (n.contains("prod") || n.matches(".*\\bprd\\b.*")) {
            return PRODUCTION;
        }
        if (n.contains("homolog") || n.matches(".*\\b(hml|hom|stag|staging|qa)\\b.*")) {
            return STAGING;
        }
        return DEVELOPMENT;
    }
}
