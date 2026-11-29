package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.util.Optional;
import java.util.UUID;

/**
 * Onde ficam os bytes das fotos. O nome de cada arquivo e gerado pelo
 * servidor ({@link #novoNome()}); nenhum dado enviado pelo cliente vira
 * caminho.
 */
public interface ArmazenamentoDeFotos {

    /** 32 caracteres hexadecimais, sem extensao. */
    static String novoNome() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    static boolean nomeValido(String nome) {
        return nome != null && nome.matches("[0-9a-f]{32}");
    }

    void gravar(String nome, byte[] conteudo);

    Optional<byte[]> ler(String nome);

    /** Nao faz nada se o arquivo ja nao existir. */
    void apagar(String nome);
}
