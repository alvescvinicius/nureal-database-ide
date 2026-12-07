package com.nureal.ide.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Motor de busca/substituicao do editor SQL (sem Swing, testavel isolado) —
 * usado pela janela {@link FindReplaceDialog}. Mesmos modos do Notepad++:
 * <ul>
 * <li><b>Normal</b>: texto literal;</li>
 * <li><b>Estendido</b>: literal, mas aceitando {@code \n \r \t \0 \\ \xHH \\uHHHH}
 * tanto no "Localizar" quanto no "Substituir";</li>
 * <li><b>Expressao regular</b>: {@link Pattern} do Java, com {@code ^}/{@code $}
 * por linha e, opcionalmente, {@code .} casando quebra de linha; no
 * "Substituir", grupos como {@code $1} ou {@code \1} (estilo Notepad++) e
 * {@code \n}/{@code \t}.</li>
 * </ul>
 * "Palavra inteira" vale em qualquer modo: a ocorrencia nao pode ter letra,
 * digito ou {@code _} colado antes nem depois.
 */
public final class TextSearch {

    /** Modo de busca — ver javadoc da classe. */
    public enum Mode {
        NORMAL, EXTENDED, REGEX
    }

    /** Opcoes de uma busca. {@code dotAll} so faz diferenca no modo {@link Mode#REGEX}. */
    public record Options(String find, boolean matchCase, boolean wholeWord, Mode mode, boolean dotAll) {
    }

    /** Uma ocorrencia: {@code [start, end)} no texto. */
    public record Match(int start, int end) {
        public boolean empty() {
            return start == end;
        }
    }

    /** Resultado de "Substituir tudo" num trecho: o texto novo do trecho e quantas trocas foram feitas. */
    public record ReplaceAllResult(String text, int count) {
    }

    private static final String WORD_CHAR = "[\\p{L}\\p{N}_]";

    private TextSearch() {
    }

    /**
     * Compila as opcoes num {@link Pattern}.
     *
     * @throws PatternSyntaxException expressao regular invalida (modo regex)
     * @throws IllegalArgumentException texto de busca vazio
     */
    public static Pattern compile(Options o) {
        if (o.find() == null || o.find().isEmpty()) {
            throw new IllegalArgumentException("Texto de busca vazio");
        }
        int flags = Pattern.MULTILINE;
        if (!o.matchCase()) {
            flags |= Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        }
        String body;
        switch (o.mode()) {
            case REGEX -> {
                body = o.find();
                if (o.dotAll()) {
                    flags |= Pattern.DOTALL;
                }
            }
            case EXTENDED -> body = Pattern.quote(unescapeExtended(o.find()));
            default -> body = Pattern.quote(o.find());
        }
        if (o.wholeWord()) {
            body = "(?<!" + WORD_CHAR + ")(?:" + body + ")(?!" + WORD_CHAR + ")";
        }
        return Pattern.compile(body, flags);
    }

    /** Todas as ocorrencias dentro de {@code [from, to)}. Ocorrencias vazias (ex.: {@code ^}) avancam 1 caractere. */
    public static List<Match> findAll(Pattern p, CharSequence text, int from, int to) {
        List<Match> out = new ArrayList<>();
        Matcher m = p.matcher(text);
        m.region(clamp(from, text), clamp(to, text));
        m.useTransparentBounds(true);
        m.useAnchoringBounds(false);
        while (m.find()) {
            out.add(new Match(m.start(), m.end()));
            if (m.end() == m.start()) {
                if (m.end() >= m.regionEnd()) {
                    break;
                }
                m.region(m.end() + 1, m.regionEnd());
            }
        }
        return out;
    }

    /**
     * Proxima ocorrencia a partir de {@code from}; com {@code wrap}, volta ao
     * inicio do texto se nao houver mais nenhuma depois. {@code null} = nada.
     */
    public static Match findNext(Pattern p, CharSequence text, int from, boolean wrap) {
        Matcher m = p.matcher(text);
        int start = clamp(from, text);
        if (m.find(start)) {
            return new Match(m.start(), m.end());
        }
        if (wrap && start > 0 && m.find(0)) {
            return new Match(m.start(), m.end());
        }
        return null;
    }

    /**
     * Ultima ocorrencia que COMECA antes de {@code before}; com {@code wrap},
     * volta ao fim do texto. {@code null} = nada.
     */
    public static Match findPrevious(Pattern p, CharSequence text, int before, boolean wrap) {
        List<Match> all = findAll(p, text, 0, text.length());
        Match last = null;
        for (Match m : all) {
            if (m.start() < before) {
                last = m;
            } else {
                break;
            }
        }
        if (last == null && wrap && !all.isEmpty()) {
            Match tail = all.get(all.size() - 1);
            return tail.start() >= before ? tail : null;
        }
        return last;
    }

    /**
     * Se o trecho {@code [start, end)} e EXATAMENTE uma ocorrencia, devolve o
     * texto que a substitui; senao {@code null} — usado pelo botao
     * "Substituir" (troca a ocorrencia selecionada e vai para a proxima).
     */
    public static String replacementAt(Pattern p, CharSequence text, int start, int end, String replace, Options o) {
        Matcher m = p.matcher(text);
        m.region(clamp(start, text), text.length());
        m.useTransparentBounds(true);
        m.useAnchoringBounds(false);
        if (m.lookingAt() && m.end() == end) {
            return replacement(m, replace, o);
        }
        return null;
    }

    /** Substitui todas as ocorrencias dentro de {@code [from, to)}; devolve so o texto novo DESSE trecho. */
    public static ReplaceAllResult replaceAll(Pattern p, CharSequence text, int from, int to, String replace,
            Options o) {
        int a = clamp(from, text);
        int b = clamp(to, text);
        StringBuilder sb = new StringBuilder();
        Matcher m = p.matcher(text);
        int last = a;
        int count = 0;
        for (Match match : findAll(p, text, a, b)) {
            m.region(match.start(), text.length());
            m.useTransparentBounds(true);
            m.useAnchoringBounds(false);
            if (!m.lookingAt()) {
                continue;
            }
            sb.append(text, last, match.start());
            sb.append(replacement(m, replace, o));
            last = match.end();
            count++;
        }
        sb.append(text, last, b);
        return new ReplaceAllResult(sb.toString(), count);
    }

    /** Texto que substitui a ocorrencia atual de {@code m}, conforme o modo. */
    static String replacement(Matcher m, String replace, Options o) {
        String r = (replace == null) ? "" : replace;
        return switch (o.mode()) {
            case NORMAL -> r;
            case EXTENDED -> unescapeExtended(r);
            case REGEX -> expandRegexReplacement(m, r);
        };
    }

    /**
     * Grupos {@code $0..$99}, {@code ${nome}} e {@code \0..\9} (estilo
     * Notepad++); {@code \n \r \t} viram os caracteres; {@code \X} qualquer
     * outro vira o proprio X ({@code \$}, {@code \\}).
     */
    static String expandRegexReplacement(Matcher m, String r) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < r.length(); i++) {
            char c = r.charAt(i);
            if (c == '\\' && i + 1 < r.length()) {
                char n = r.charAt(++i);
                if (Character.isDigit(n)) {
                    out.append(group(m, n - '0'));
                } else {
                    out.append(switch (n) {
                        case 'n' -> "\n";
                        case 'r' -> "\r";
                        case 't' -> "\t";
                        default -> String.valueOf(n);
                    });
                }
            } else if (c == '$' && i + 1 < r.length() && r.charAt(i + 1) == '{') {
                int close = r.indexOf('}', i + 2);
                if (close < 0) {
                    out.append(c);
                    continue;
                }
                String name = r.substring(i + 2, close);
                String value;
                try {
                    value = m.group(name);
                } catch (IllegalArgumentException ex) {
                    value = null;
                }
                out.append(value == null ? "" : value);
                i = close;
            } else if (c == '$' && i + 1 < r.length() && Character.isDigit(r.charAt(i + 1))) {
                int j = i + 1;
                int group = r.charAt(j) - '0';
                // Dois digitos so se o grupo existir ($12 com 12 grupos); senao $1 seguido de "2".
                if (j + 1 < r.length() && Character.isDigit(r.charAt(j + 1))) {
                    int two = group * 10 + (r.charAt(j + 1) - '0');
                    if (two <= m.groupCount()) {
                        group = two;
                        j++;
                    }
                }
                out.append(group(m, group));
                i = j;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String group(Matcher m, int n) {
        if (n > m.groupCount()) {
            return "";
        }
        String g = m.group(n);
        return g == null ? "" : g;
    }

    /** {@code \n \r \t \0 \\ \xHH \\uHHHH} -&gt; caracteres; qualquer outra barra fica como esta. */
    public static String unescapeExtended(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                out.append(c);
                continue;
            }
            char n = s.charAt(i + 1);
            switch (n) {
                case 'n' -> {
                    out.append('\n');
                    i++;
                }
                case 'r' -> {
                    out.append('\r');
                    i++;
                }
                case 't' -> {
                    out.append('\t');
                    i++;
                }
                case '0' -> {
                    out.append('\0');
                    i++;
                }
                case '\\' -> {
                    out.append('\\');
                    i++;
                }
                case 'x', 'u' -> {
                    int len = (n == 'x') ? 2 : 4;
                    if (i + 2 + len <= s.length() && isHex(s, i + 2, len)) {
                        out.append((char) Integer.parseInt(s.substring(i + 2, i + 2 + len), 16));
                        i += 1 + len;
                    } else {
                        out.append(c);
                    }
                }
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean isHex(String s, int from, int len) {
        for (int i = from; i < from + len; i++) {
            if (Character.digit(s.charAt(i), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    /** Numero da linha (1..n) do offset — para "Localizar todos". */
    public static int lineOf(CharSequence text, int offset) {
        int line = 1;
        int end = Math.min(offset, text.length());
        for (int i = 0; i < end; i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    /** Texto da linha que contem o offset (sem a quebra de linha). */
    public static String lineTextAt(CharSequence text, int offset) {
        String s = text.toString();
        int o = Math.min(Math.max(0, offset), s.length());
        int start = s.lastIndexOf('\n', o - 1) + 1;
        int end = s.indexOf('\n', o);
        return s.substring(start, end < 0 ? s.length() : end);
    }

    private static int clamp(int v, CharSequence text) {
        return Math.max(0, Math.min(v, text.length()));
    }
}
