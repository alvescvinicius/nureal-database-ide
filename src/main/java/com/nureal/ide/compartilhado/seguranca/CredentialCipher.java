package com.nureal.ide.compartilhado.seguranca;

import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Contrato de cifragem/decifragem de texto sensivel (senhas de conexao,
 * chaves de API) — extraido de {@link LocalVault} para que
 * {@code ConnectionStore} dependa de "algo que
 * cifra e decifra", nao especificamente de AES-256/GCM em arquivo local.
 * {@link LocalVault} continua sendo, por enquanto, a unica implementacao.
 */
public interface CredentialCipher {

    /** Cifra {@code plainText}, devolvendo um texto codificado (Base64) seguro para gravar em disco. */
    String encrypt(String plainText) throws GeneralSecurityException, IOException;

    /** Decifra um texto produzido por {@link #encrypt(String)}. */
    String decrypt(String base64) throws GeneralSecurityException, IOException;
}
