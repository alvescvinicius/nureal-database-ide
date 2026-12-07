package com.nureal.ide.compartilhado.ui;

import java.awt.Component;
import java.awt.HeadlessException;

import javax.swing.Icon;
import javax.swing.JOptionPane;

import com.nureal.ide.compartilhado.log.AppLogger;

/**
 * Ponto UNICO de mensagens, confirmacoes e perguntas ao usuario. Hoje so
 * repassa para {@link JOptionPane} (mesmas assinaturas, mesmo visual, mesmo
 * comportamento) e registra no log toda mensagem de ERRO exibida — antes
 * cada tela chamava o {@code JOptionPane} direto, em ~140 lugares, e um erro
 * mostrado ao usuario nem sempre ficava no log para investigar depois.
 *
 * <p>Por ser o unico caminho, e aqui que um dialogo de aviso mais bonito
 * (ou um texto padrao para erros) entra no futuro, de uma vez para o app
 * inteiro, sem tocar em nenhuma tela.
 */
public final class Avisos {

    private Avisos() {
    }

    // ---------- Mensagens ----------

    public static void mensagem(Component parent, Object message) throws HeadlessException {
        JOptionPane.showMessageDialog(parent, message);
    }

    public static void mensagem(Component parent, Object message, String title, int messageType)
            throws HeadlessException {
        registrarSeErro(title, message, messageType);
        JOptionPane.showMessageDialog(parent, message, title, messageType);
    }

    public static void mensagem(Component parent, Object message, String title, int messageType, Icon icon)
            throws HeadlessException {
        registrarSeErro(title, message, messageType);
        JOptionPane.showMessageDialog(parent, message, title, messageType, icon);
    }

    // ---------- Confirmacoes ----------

    public static int confirmar(Component parent, Object message) throws HeadlessException {
        return JOptionPane.showConfirmDialog(parent, message);
    }

    public static int confirmar(Component parent, Object message, String title, int optionType)
            throws HeadlessException {
        return JOptionPane.showConfirmDialog(parent, message, title, optionType);
    }

    public static int confirmar(Component parent, Object message, String title, int optionType, int messageType)
            throws HeadlessException {
        return JOptionPane.showConfirmDialog(parent, message, title, optionType, messageType);
    }

    public static int confirmar(Component parent, Object message, String title, int optionType, int messageType,
            Icon icon) throws HeadlessException {
        return JOptionPane.showConfirmDialog(parent, message, title, optionType, messageType, icon);
    }

    // ---------- Perguntas (entrada de texto / escolha) ----------

    public static String perguntar(Object message) throws HeadlessException {
        return JOptionPane.showInputDialog(message);
    }

    public static String perguntar(Object message, Object initialSelectionValue) {
        return JOptionPane.showInputDialog(message, initialSelectionValue);
    }

    public static String perguntar(Component parent, Object message) throws HeadlessException {
        return JOptionPane.showInputDialog(parent, message);
    }

    public static String perguntar(Component parent, Object message, Object initialSelectionValue) {
        return JOptionPane.showInputDialog(parent, message, initialSelectionValue);
    }

    public static String perguntar(Component parent, Object message, String title, int messageType)
            throws HeadlessException {
        return JOptionPane.showInputDialog(parent, message, title, messageType);
    }

    public static Object perguntar(Component parent, Object message, String title, int messageType, Icon icon,
            Object[] selectionValues, Object initialSelectionValue) throws HeadlessException {
        return JOptionPane.showInputDialog(parent, message, title, messageType, icon, selectionValues,
                initialSelectionValue);
    }

    public static int opcoes(Component parent, Object message, String title, int optionType, int messageType,
            Icon icon, Object[] options, Object initialValue) throws HeadlessException {
        return JOptionPane.showOptionDialog(parent, message, title, optionType, messageType, icon, options,
                initialValue);
    }

    // ---------- Texto ----------

    /**
     * Mensagem da causa RAIZ de {@code ex} — a de mais alto nivel costuma ser
     * so um "java.io.IOException" generico, sem dizer o que de fato falhou.
     */
    public static String causaRaiz(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        String msg = t.getMessage();
        return (msg == null || msg.isBlank()) ? t.getClass().getSimpleName() : msg;
    }

    // ---------- Log ----------

    private static void registrarSeErro(String title, Object message, int messageType) {
        if (messageType == JOptionPane.ERROR_MESSAGE) {
            AppLogger.warning("Erro exibido ao usuário — " + title + ": " + message, null);
        }
    }
}
