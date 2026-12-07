package com.nureal.ide.janela;

import com.nureal.ide.compartilhado.persistencia.ArquivoSeguro;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.KeyStroke;

/**
 * Persiste os atalhos de teclado trocados pelo usuario em
 *   ~/.nureal-ide/shortcuts.conf
 *
 * Guarda SO o que difere do padrao (ver {@link AppActions#overrides()}): uma
 * linha {@code idDaAcao=tecla} por acao, no formato de
 * {@link KeyStroke#getKeyStroke(String)} (ex.: {@code ctrl shift pressed 1});
 * valor vazio = atalho removido pelo usuario. Assim, quando um atalho padrao
 * muda numa versao nova, quem nunca mexeu nele recebe o novo.
 */
public class ShortcutPreferences {

    private static final String DIR_NAME = ".nureal-ide";
    private static final String FILE_NAME = "shortcuts.conf";

    private final Path file;

    public ShortcutPreferences() {
        this(Paths.get(System.getProperty("user.home"), DIR_NAME, FILE_NAME));
    }

    public ShortcutPreferences(Path file) {
        this.file = file;
    }

    /**
     * Le os atalhos salvos (id da acao -&gt; tecla, {@code null} = sem atalho).
     * Arquivo inexistente = nenhum atalho trocado; linhas com tecla invalida
     * sao ignoradas.
     */
    public Map<String, KeyStroke> load() throws IOException {
        Map<String, KeyStroke> out = new LinkedHashMap<>();
        if (!Files.exists(file)) {
            return out;
        }
        for (String raw : ArquivoSeguro.readLines(file)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String id = line.substring(0, eq).trim();
            String value = line.substring(eq + 1).trim();
            if (value.isEmpty()) {
                out.put(id, null);
                continue;
            }
            KeyStroke ks = KeyStroke.getKeyStroke(value);
            if (ks != null) {
                out.put(id, ks);
            }
        }
        return out;
    }

    /** Grava os atalhos trocados (substitui o arquivo inteiro), criando a pasta se necessario. */
    public void save(Map<String, KeyStroke> overrides) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("# Nureal Database IDE - atalhos de teclado trocados pelo usuário\n");
        sb.append("# (só o que difere do padrão; valor vazio = sem atalho)\n\n");
        for (Map.Entry<String, KeyStroke> e : overrides.entrySet()) {
            sb.append(e.getKey()).append('=');
            if (e.getValue() != null) {
                sb.append(e.getValue().toString());
            }
            sb.append('\n');
        }
        ArquivoSeguro.write(file, sb.toString());
    }
}
