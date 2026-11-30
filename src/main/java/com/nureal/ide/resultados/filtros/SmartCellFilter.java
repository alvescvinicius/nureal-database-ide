package com.nureal.ide.resultados.filtros;

import javax.swing.RowFilter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Filtro de texto "inteligente" usado pela barra de filtro da grade de
 * resultados: entende operadores de comparacao, intervalos, prefixo/sufixo e
 * NULL/NOT NULL, comparando como DATA ou NUMERO quando possivel (mesmo em
 * colunas de texto), com "contem" (sem diferenciar caixa) como padrao.
 *
 * Extraido de {@code MainWindow} para isolar a regra de negocio do filtro da
 * montagem da interface — reutilizado tanto pela barra de filtro quanto pelo
 * item "Filtrar por este valor" do menu de contexto.
 */
public final class SmartCellFilter {

    private SmartCellFilter() {
    }

    /** Monta um {@link RowFilter} para a coluna (indice de MODELO, -1 = todas) com o texto informado. */
    public static RowFilter<Object, Object> build(String text, int modelColumn) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) {
            return null;
        }
        Predicate<String> predicate = buildPredicate(t);
        return new RowFilter<>() {
            @Override
            public boolean include(Entry<?, ?> entry) {
                if (modelColumn < 0) {
                    for (int c = 0; c < entry.getValueCount(); c++) {
                        if (predicate.test(entry.getStringValue(c))) {
                            return true;
                        }
                    }
                    return false;
                }
                if (modelColumn >= entry.getValueCount()) {
                    return false;
                }
                return predicate.test(entry.getStringValue(modelColumn));
            }
        };
    }

    /** Constroi o predicado de cada celula a partir do texto digitado no filtro. */
    public static Predicate<String> buildPredicate(String raw) {
        String text = raw.trim();

        if (text.equalsIgnoreCase("NULL")) {
            return cell -> cell == null || cell.isEmpty();
        }
        if (text.equalsIgnoreCase("NOT NULL")) {
            return cell -> cell != null && !cell.isEmpty();
        }
        int range = text.indexOf("..");
        if (range > 0 && range < text.length() - 2) {
            Target a = new Target(text.substring(0, range).trim());
            Target b = new Target(text.substring(range + 2).trim());
            return cell -> a.compareCell(cell) >= 0 && b.compareCell(cell) <= 0;
        }
        for (String op : new String[] {">=", "<=", "<>", "!=", ">", "<", "="}) {
            if (text.startsWith(op)) {
                Target val = new Target(text.substring(op.length()).trim());
                return cell -> applyOperator(op, val.compareCell(cell));
            }
        }
        if (text.startsWith("^")) {
            String prefix = text.substring(1).toLowerCase(Locale.ROOT);
            return cell -> cell.regionMatches(true, 0, prefix, 0, prefix.length());
        }
        if (text.endsWith("$") && text.length() > 1) {
            String suffix = text.substring(0, text.length() - 1).toLowerCase(Locale.ROOT);
            return cell -> cell.length() >= suffix.length()
                    && cell.regionMatches(true, cell.length() - suffix.length(), suffix, 0, suffix.length());
        }
        String lower = text.toLowerCase(Locale.ROOT);
        return cell -> containsIgnoreCase(cell, lower);
    }

    /**
     * {@code cell.toLowerCase().contains(lowerNeedle)} sem criar uma String
     * nova por celula: o filtro roda em TODAS as celulas de TODAS as linhas
     * (ou de uma coluna inteira) a cada aplicacao — em grades grandes, a
     * copia em minusculas de cada celula era boa parte do tempo e do lixo
     * gerado enquanto o usuario digitava.
     */
    static boolean containsIgnoreCase(String cell, String lowerNeedle) {
        int n = lowerNeedle.length();
        if (n == 0) {
            return true;
        }
        int last = cell.length() - n;
        char first = lowerNeedle.charAt(0);
        char firstUpper = Character.toUpperCase(first);
        for (int i = 0; i <= last; i++) {
            char c = cell.charAt(i);
            if ((c == first || c == firstUpper || Character.toLowerCase(c) == first)
                    && cell.regionMatches(true, i, lowerNeedle, 0, n)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Valor digitado num filtro de comparacao ({@code >= 2026-06-01},
     * {@code a..b}), interpretado UMA vez (data? numero?) — antes era
     * reinterpretado em cada celula, e cada tentativa de data que nao batia
     * lancava excecao: um ">= 2026-06-01" lancava 3 excecoes POR CELULA.
     * Regra da comparacao: data com data, numero com numero, senao texto sem
     * diferenciar caixa.
     */
    private static final class Target {
        private final String raw;
        private final LocalDateTime date;
        private final Double number;

        Target(String raw) {
            this.raw = raw;
            this.date = parseDate(raw);
            this.number = parseNumber(raw);
        }

        int compareCell(String cell) {
            if (date != null) {
                LocalDateTime dc = parseDate(cell);
                if (dc != null) {
                    return dc.compareTo(date);
                }
            }
            if (number != null) {
                Double nc = parseNumber(cell);
                if (nc != null) {
                    return Double.compare(nc, number);
                }
            }
            return cell.compareToIgnoreCase(raw);
        }
    }

    private static boolean applyOperator(String op, int cmp) {
        return switch (op) {
            case ">=" -> cmp >= 0;
            case "<=" -> cmp <= 0;
            case ">" -> cmp > 0;
            case "<" -> cmp < 0;
            case "=" -> cmp == 0;
            case "<>", "!=" -> cmp != 0;
            default -> true;
        };
    }

    private static final DateTimeFormatter[] DATETIME_FMTS = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
    };
    private static final DateTimeFormatter[] DATE_FMTS = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy")
    };

    private static final Pattern TRAILING_FRACTION = Pattern.compile("\\.\\d+$");

    /** Interpreta data/hora ou data; retorna null se nao for data. */
    private static LocalDateTime parseDate(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        // Todo formato aceito comeca com digito (ano ou dia) — descarta texto
        // comum (nomes, etc) ANTES de tentar qualquer parse, pra nao pagar o
        // custo de LocalDate/LocalDateTime#parse (lanca excecao pra cada
        // formato que nao bate) em toda celula de uma coluna de texto. Isto
        // era o principal gargalo do filtro em grades com muitas linhas (ver
        // ResultGrid#onFilterIconClicked) — pedido explicito do usuario pra
        // otimizar o filtro em tabelas grandes.
        if (trimmed.isEmpty() || !Character.isDigit(trimmed.charAt(0))) {
            return null;
        }
        String s = TRAILING_FRACTION.matcher(trimmed).replaceAll(""); // remove fracao de segundos
        // Todos os formatos aceitos tem largura fixa: escolhe o formato pelo
        // FORMATO do texto (tamanho e separadores) e tenta so ele. Antes
        // tentava os 5 em sequencia e cada um que nao batia lancava excecao —
        // uma coluna de datas sem hora lancava 3 excecoes por celula a cada
        // aplicacao do filtro.
        DateTimeFormatter f;
        boolean withTime;
        if (s.length() == 19 && s.charAt(4) == '-' && s.charAt(10) == ' ') {
            f = DATETIME_FMTS[0];
            withTime = true;
        } else if (s.length() == 19 && s.charAt(4) == '-' && s.charAt(10) == 'T') {
            f = DATETIME_FMTS[1];
            withTime = true;
        } else if (s.length() == 19 && s.charAt(2) == '/') {
            f = DATETIME_FMTS[2];
            withTime = true;
        } else if (s.length() == 10 && s.charAt(4) == '-') {
            f = DATE_FMTS[0];
            withTime = false;
        } else if (s.length() == 10 && s.charAt(2) == '/') {
            f = DATE_FMTS[1];
            withTime = false;
        } else {
            return null;
        }
        try {
            return withTime ? LocalDateTime.parse(s, f) : LocalDate.parse(s, f).atStartOfDay();
        } catch (RuntimeException ignore) {
            return null;
        }
    }

    /**
     * Interpreta numero (aceita 1234.56 e 1.234,56); null se nao for numero.
     * Visibilidade de pacote (nao {@code private}): tambem usado por
     * {@link ColumnValueFilter#sortValues} pra ordenar a lista do popup de
     * autofiltro — o javadoc de {@code sortValues} ja dizia "mesma logica
     * de comparacao do SmartCellFilter", mas antes desta correcao ele
     * reimplementava um {@code Double.parseDouble} cru em vez de chamar
     * este metodo, entao um valor em formato BR ("1.234,56") ordenava como
     * TEXTO no popup mesmo sendo reconhecido como numero na barra de
     * filtro — divergencia encontrada numa auditoria pedida pelo usuario.
     */
    static Double parseNumber(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        // Mesmo raciocinio de #parseDate: descarta texto que obviamente nao e
        // numero ANTES de tentar Double#valueOf, que lanca excecao (cara,
        // preenche stack trace) pra cada celula de texto — critico aqui pois
        // este metodo e chamado em cascata para ORDENAR a lista de valores
        // distintos do autofiltro (ate um por linha da grade).
        if (s.isEmpty() || !looksNumeric(s)) {
            return null;
        }
        try {
            return Double.valueOf(s);
        } catch (NumberFormatException ignore) {
            // tenta formato BR
        }
        try {
            return Double.valueOf(s.replace(".", "").replace(",", "."));
        } catch (NumberFormatException ignore) {
            return null;
        }
    }

    /** Todo numero aceito (decimal simples ou formato BR) so usa estes caracteres. */
    private static boolean looksNumeric(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = Character.isDigit(c) || c == '.' || c == ',' || c == '-' || c == '+';
            if (!ok) {
                return false;
            }
        }
        return Character.isDigit(s.charAt(0)) || s.charAt(0) == '-' || s.charAt(0) == '+';
    }
}
