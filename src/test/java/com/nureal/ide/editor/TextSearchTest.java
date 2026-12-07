package com.nureal.ide.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.junit.jupiter.api.Test;

class TextSearchTest {

    private static TextSearch.Options normal(String find) {
        return new TextSearch.Options(find, false, false, TextSearch.Mode.NORMAL, false);
    }

    private static TextSearch.Options regex(String find) {
        return new TextSearch.Options(find, false, false, TextSearch.Mode.REGEX, false);
    }

    @Test
    void normalELiteralEIgnoraCaixa() {
        Pattern p = TextSearch.compile(normal("a.b"));
        assertEquals(2, TextSearch.findAll(p, "A.B axb a.b", 0, 11).size());
    }

    @Test
    void palavraInteiraNaoPegaPedacoDePalavra() {
        TextSearch.Options o = new TextSearch.Options("id", false, true, TextSearch.Mode.NORMAL, false);
        List<TextSearch.Match> all = TextSearch.findAll(TextSearch.compile(o), "id, cliente_id, m.id", 0, 20);
        assertEquals(List.of(new TextSearch.Match(0, 2), new TextSearch.Match(18, 20)), all);
    }

    @Test
    void estendidoAceitaQuebraDeLinhaETab() {
        TextSearch.Options o = new TextSearch.Options(";\\n", false, false, TextSearch.Mode.EXTENDED, false);
        String text = "a;\nb;\n";
        TextSearch.ReplaceAllResult r = TextSearch.replaceAll(TextSearch.compile(o), text, 0, text.length(), ";\\n\\t", o);
        assertEquals("a;\n\tb;\n\t", r.text());
        assertEquals(2, r.count());
    }

    @Test
    void regexComGruposNoEstiloNotepadEJava() {
        TextSearch.Options o = regex("(\\w+)\\s*=\\s*(\\w+)");
        Pattern p = TextSearch.compile(o);
        String text = "a = 1 and b=2";
        assertEquals("1 = a and 2 = b",
                TextSearch.replaceAll(p, text, 0, text.length(), "$2 = \\1", o).text());
    }

    @Test
    void regexCircunflexoValePorLinha() {
        TextSearch.Options o = regex("^and ");
        String text = "where x\nand y\nand z";
        assertEquals(2, TextSearch.findAll(TextSearch.compile(o), text, 0, text.length()).size());
    }

    @Test
    void pontoCasaQuebraDeLinhaSoComAOpcao() {
        String text = "/* a\nb */";
        TextSearch.Options sem = regex("/\\*.*\\*/");
        TextSearch.Options com = new TextSearch.Options("/\\*.*\\*/", false, false, TextSearch.Mode.REGEX, true);
        assertEquals(0, TextSearch.findAll(TextSearch.compile(sem), text, 0, text.length()).size());
        assertEquals(1, TextSearch.findAll(TextSearch.compile(com), text, 0, text.length()).size());
    }

    @Test
    void regexInvalidaLancaErro() {
        assertThrows(PatternSyntaxException.class, () -> TextSearch.compile(regex("(abc")));
    }

    @Test
    void proximoEAnteriorDaoAVoltaQuandoCircular() {
        Pattern p = TextSearch.compile(normal("x"));
        String text = "x..x..";
        assertEquals(new TextSearch.Match(0, 1), TextSearch.findNext(p, text, 4, true));
        assertNull(TextSearch.findNext(p, text, 4, false));
        assertEquals(new TextSearch.Match(3, 4), TextSearch.findPrevious(p, text, 0, true));
        assertNull(TextSearch.findPrevious(p, text, 0, false));
        assertEquals(new TextSearch.Match(0, 1), TextSearch.findPrevious(p, text, 3, false));
    }

    @Test
    void substituirTudoSoNaSelecao() {
        TextSearch.Options o = normal("a");
        String text = "a a a a";
        TextSearch.ReplaceAllResult r = TextSearch.replaceAll(TextSearch.compile(o), text, 2, 5, "b", o);
        assertEquals("b b", r.text());
        assertEquals(2, r.count());
    }

    @Test
    void substituirUmSoQuandoASelecaoEAOcorrencia() {
        TextSearch.Options o = regex("m\\.(\\w+)");
        Pattern p = TextSearch.compile(o);
        String text = "m.ticker = 1";
        assertEquals("ticker", TextSearch.replacementAt(p, text, 0, 8, "$1", o));
        assertNull(TextSearch.replacementAt(p, text, 0, 5, "$1", o));
    }

    @Test
    void ocorrenciaVaziaNaoTravaOLaco() {
        TextSearch.Options o = regex("^");
        String text = "a\nb\nc";
        assertEquals(3, TextSearch.findAll(TextSearch.compile(o), text, 0, text.length()).size());
    }

    @Test
    void linhaDaOcorrencia() {
        String text = "select *\nfrom t\nwhere x";
        assertEquals(3, TextSearch.lineOf(text, text.indexOf("where")));
        assertEquals("from t", TextSearch.lineTextAt(text, text.indexOf("t\n")));
    }
}
