package com.nureal.ide.compartilhado.persistencia;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

import com.nureal.ide.compartilhado.log.AppLogger;

/**
 * Leitura e gravacao robustas dos arquivos da IDE em {@code ~/.nureal-ide}
 * (conexoes, chave local, preferencias, historico, consultas salvas).
 * <ul>
 * <li>{@link #write}: gravacao ATOMICA — escreve num arquivo temporario na
 * mesma pasta, forca para o disco e troca de uma vez. Se o app cair, faltar
 * energia ou o disco encher no meio, o arquivo antigo continua inteiro (antes
 * podia sobrar um arquivo pela metade, e as conexoes salvas se perdiam);</li>
 * <li>{@link #readLines}: leitura TOLERANTE — bytes que nao sao UTF-8 valido
 * (arquivo editado a mao num editor em outra codificacao) viram um caractere
 * de substituicao em vez de impedir a leitura do arquivo inteiro;</li>
 * <li>{@link #preserve}: guarda uma copia de um arquivo que nao pode ser lido
 * ANTES de ele ser substituido — nada do usuario e descartado em silencio.</li>
 * </ul>
 */
public final class ArquivoSeguro {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private ArquivoSeguro() {
    }

    /** Grava o texto (UTF-8) de forma atomica — ver javadoc da classe. */
    public static void write(Path file, String content) throws IOException {
        write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    /** Grava os bytes de forma atomica — ver javadoc da classe. */
    public static void write(Path file, byte[] content) throws IOException {
        Path target = file.toAbsolutePath();
        Path dir = target.getParent();
        if (dir != null) {
            Files.createDirectories(dir);
        }
        Path tmp = Files.createTempFile(dir, "." + target.getFileName() + ".", ".tmp");
        try {
            try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buf = ByteBuffer.wrap(content);
                while (buf.hasRemaining()) {
                    ch.write(buf);
                }
                ch.force(true);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                // Sistema de arquivos sem troca atomica (raro): troca simples,
                // ainda com o conteudo novo ja completo em disco.
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Linhas do arquivo em UTF-8, tolerando bytes invalidos; lista vazia se o arquivo nao existir. */
    public static List<String> readLines(Path file) throws IOException {
        if (!Files.exists(file)) {
            return List.of();
        }
        String text = decodeLenient(Files.readAllBytes(file));
        if (text.startsWith("﻿")) {
            text = text.substring(1); // BOM de editores do Windows
        }
        if (text.isEmpty()) {
            return List.of();
        }
        List<String> lines = Arrays.asList(text.split("\r?\n", -1));
        // split com -1 deixa uma linha vazia final quando o arquivo termina em \n
        if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines = lines.subList(0, lines.size() - 1);
        }
        return lines;
    }

    /** Texto inteiro do arquivo em UTF-8 tolerante (ver {@link #readLines}). */
    public static String readString(Path file) throws IOException {
        return String.join("\n", readLines(file));
    }

    private static String decodeLenient(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(CodingErrorAction.REPLACE)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (java.nio.charset.CharacterCodingException ex) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /**
     * Guarda uma copia de {@code file} ao lado dele, com o motivo e a data no
     * nome (ex.: {@code connections.conf.ilegivel-20261128-151200}), sem
     * sobrescrever copias anteriores. Melhor esforco: devolve o caminho da
     * copia ou {@code null} se nao havia arquivo / nao deu para copiar.
     */
    public static Path preserve(Path file, String reason) {
        if (file == null || !Files.exists(file)) {
            return null;
        }
        String base = file.getFileName() + "." + reason + "-" + LocalDateTime.now().format(STAMP);
        Path copy = file.resolveSibling(base);
        for (int i = 2; Files.exists(copy) && i < 100; i++) {
            copy = file.resolveSibling(base + "-" + i);
        }
        try {
            Files.copy(file, copy, StandardCopyOption.COPY_ATTRIBUTES);
            AppLogger.warning("Copia de seguranca preservada: " + copy, null);
            return copy;
        } catch (IOException ex) {
            AppLogger.warning("Não foi possível preservar uma copia de " + file, ex);
            return null;
        }
    }

    /**
     * Copia de seguranca "rotativa" ({@code arquivo.bak}) do ultimo estado
     * BOM conhecido, sobrescrita a cada gravacao — permite recuperar o
     * arquivo anterior se o atual nao puder ser lido. Melhor esforco.
     */
    public static void keepBackup(Path file) {
        if (file == null || !Files.exists(file)) {
            return;
        }
        try {
            Path bak = backupOf(file);
            Path tmp = Files.createTempFile(file.toAbsolutePath().getParent(), "." + bak.getFileName() + ".", ".tmp");
            try {
                Files.copy(file, tmp, StandardCopyOption.REPLACE_EXISTING);
                Files.move(tmp, bak, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException ex) {
            AppLogger.fine("Não foi possível atualizar o backup de " + file, ex);
        }
    }

    /** Caminho da copia rotativa de {@code file} (ver {@link #keepBackup}). */
    public static Path backupOf(Path file) {
        return file.resolveSibling(file.getFileName() + ".bak");
    }
}
