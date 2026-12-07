package com.nureal.ide.conexao.tela;

import com.nureal.ide.compartilhado.designsystem.Spacing;

import com.nureal.ide.compartilhado.designsystem.Buttons;

import com.nureal.ide.compartilhado.concorrencia.Tarefas;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.Arrays;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;

import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.ui.DialogUtil;
import com.nureal.ide.compartilhado.ui.HtmlText;
import com.nureal.ide.conexao.ConnectionProfile;

/**
 * Troca da senha do proprio usuario de uma conexao — aberta sozinha quando
 * o banco avisa que a senha EXPIROU (ao conectar) ou pelo menu da conexao
 * ("Alterar senha..."). Todos os campos tem o botao de olho para ver o que
 * foi digitado. A troca roda em segundo plano; um erro aparece dentro da
 * propria janela, sem apagar o que foi digitado.
 */
public final class ChangePasswordDialog {

    /** Faz a troca de verdade (fora da EDT); lanca a causa se nao conseguir. */
    @FunctionalInterface
    public interface Changer {
        void change(String currentPassword, String newPassword) throws Exception;
    }

    private ChangePasswordDialog() {
    }

    /**
     * Mostra a janela e devolve a senha NOVA ja aplicada no banco, ou
     * {@code null} se o usuario cancelar.
     *
     * @param reason texto do topo (ex.: "A senha expirou..."); {@code null} = troca voluntaria
     */
    public static String show(Component parent, ConnectionProfile profile, String reason, Changer changer) {
        Window owner = DialogUtil.owner(parent) instanceof Window w ? w
                : javax.swing.SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, "Alterar senha - " + profile.name(), java.awt.Dialog.ModalityType.APPLICATION_MODAL);

        JPasswordField current = passwordField(profile.password());
        JPasswordField fresh = passwordField(null);
        JPasswordField confirm = passwordField(null);
        JLabel status = new JLabel(" ");
        status.setForeground(GridTheme.ACCENT_ERROR);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 0, 4, 8);
        gc.anchor = GridBagConstraints.WEST;
        int row = 0;
        if (reason != null && !reason.isBlank()) {
            JLabel header = new JLabel("<html><div style='width:340px'>" + HtmlText.escape(reason) + "</div></html>");
            header.setBorder(BorderFactory.createEmptyBorder(0, 0, Spacing.SM, 0));
            gc.gridx = 0;
            gc.gridy = row++;
            gc.gridwidth = 2;
            form.add(header, gc);
            gc.gridwidth = 1;
        }
        String who = (profile.user() == null ? "" : profile.user()) + "@" + profile.host();
        row = addRow(form, gc, row, "Usuario:", new JLabel(who));
        row = addRow(form, gc, row, "Senha atual:", current);
        row = addRow(form, gc, row, "Nova senha:", fresh);
        row = addRow(form, gc, row, "Confirmar nova senha:", confirm);
        gc.gridx = 0;
        gc.gridy = row;
        gc.gridwidth = 2;
        form.add(status, gc);

        JButton ok = new JButton("Alterar senha");
        Buttons.stylePrimary(ok);
        JButton cancel = new JButton("Cancelar");
        Buttons.styleSecondary(cancel);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.add(cancel);
        buttons.add(ok);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));
        content.add(form, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(ok);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        String[] result = new String[1];
        cancel.addActionListener(e -> dialog.dispose());
        ok.addActionListener(e -> {
            char[] cur = current.getPassword();
            char[] nw = fresh.getPassword();
            char[] cf = confirm.getPassword();
            try {
                String problem = validate(nw, cf);
                if (problem != null) {
                    status.setText(problem);
                    (nw.length == 0 ? fresh : confirm).requestFocusInWindow();
                    return;
                }
                String currentText = new String(cur);
                String newText = new String(nw);
                setBusy(true, ok, cancel, current, fresh, confirm);
                status.setForeground(GridTheme.MUTED_TEXT);
                status.setText("Alterando a senha no servidor...");
                Tarefas.emSegundoPlano(new SwingWorker<Void, Void>() {
                    @Override
                    protected Void doInBackground() throws Exception {
                        changer.change(currentText, newText);
                        return null;
                    }

                    @Override
                    protected void done() {
                        try {
                            get();
                            result[0] = newText;
                            dialog.dispose();
                        } catch (Exception ex) {
                            Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
                            setBusy(false, ok, cancel, current, fresh, confirm);
                            status.setForeground(GridTheme.ACCENT_ERROR);
                            String msg = (cause.getMessage() != null) ? cause.getMessage() : cause.toString();
                            status.setText("<html><div style='width:340px'>" + HtmlText.escape(msg) + "</div></html>");
                            dialog.pack();
                        }
                    }
                });
            } finally {
                Arrays.fill(cur, '\0');
                Arrays.fill(nw, '\0');
                Arrays.fill(cf, '\0');
            }
        });

        dialog.pack();
        dialog.setMinimumSize(new Dimension(Math.max(dialog.getWidth(), 420), dialog.getHeight()));
        dialog.setLocationRelativeTo(owner);
        javax.swing.SwingUtilities.invokeLater(() -> (current.getPassword().length == 0 ? current : fresh)
                .requestFocusInWindow());
        dialog.setVisible(true);
        return result[0];
    }

    /** Mensagem do problema, ou {@code null} se nova senha e confirmacao estao ok. Visivel para teste. */
    static String validate(char[] newPassword, char[] confirmation) {
        if (newPassword.length == 0) {
            return "Digite a nova senha.";
        }
        if (!Arrays.equals(newPassword, confirmation)) {
            return "A confirmação não confere com a nova senha.";
        }
        return null;
    }

    private static JPasswordField passwordField(String initial) {
        JPasswordField f = new JPasswordField(initial == null ? "" : initial, 22);
        // Botao de olho do FlatLaf (mostrar/ocultar o que foi digitado).
        f.putClientProperty("FlatLaf.style", "showRevealButton: true");
        return f;
    }

    private static int addRow(JPanel form, GridBagConstraints gc, int row, String label, JComponent field) {
        gc.gridx = 0;
        gc.gridy = row;
        gc.fill = GridBagConstraints.NONE;
        gc.weightx = 0;
        form.add(new JLabel(label), gc);
        gc.gridx = 1;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.weightx = 1;
        form.add(field, gc);
        gc.fill = GridBagConstraints.NONE;
        gc.weightx = 0;
        return row + 1;
    }

    private static void setBusy(boolean busy, JComponent... components) {
        for (JComponent c : components) {
            c.setEnabled(!busy);
        }
    }
}
