package com.nureal.ide.conexao.tela;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ChangePasswordDialogTest {

    @Test
    void validaNovaSenhaEConfirmacao() {
        assertEquals("Digite a nova senha.", ChangePasswordDialog.validate(new char[0], new char[0]));
        assertEquals("A confirmacao nao confere com a nova senha.",
                ChangePasswordDialog.validate("abc".toCharArray(), "abd".toCharArray()));
        assertNull(ChangePasswordDialog.validate("Nov@Senha1".toCharArray(), "Nov@Senha1".toCharArray()));
    }
}
