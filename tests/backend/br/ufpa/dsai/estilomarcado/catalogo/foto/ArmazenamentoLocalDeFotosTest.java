package br.ufpa.dsai.estilomarcado.catalogo.foto;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ArmazenamentoLocalDeFotosTest {

    @TempDir
    Path raiz;

    @Test
    void gravaLeEApagaCriandoAPastaQuandoPrecisa() {
        ArmazenamentoLocalDeFotos armazenamento = new ArmazenamentoLocalDeFotos(raiz.resolve("fotos").toString());
        String nome = ArmazenamentoDeFotos.novoNome();

        armazenamento.gravar(nome, new byte[] {1, 2, 3});

        assertArrayEquals(new byte[] {1, 2, 3}, armazenamento.ler(nome).orElseThrow());
        assertTrue(Files.exists(raiz.resolve("fotos").resolve(nome)));
        armazenamento.apagar(nome);
        assertTrue(armazenamento.ler(nome).isEmpty());
    }

    @Test
    void gravarDeNovoSubstituiONaoDeixaTemporarios() throws IOException {
        ArmazenamentoLocalDeFotos armazenamento = new ArmazenamentoLocalDeFotos(raiz.toString());
        String nome = ArmazenamentoDeFotos.novoNome();

        armazenamento.gravar(nome, new byte[] {1});
        armazenamento.gravar(nome, new byte[] {9, 9});

        assertArrayEquals(new byte[] {9, 9}, armazenamento.ler(nome).orElseThrow());
        try (var arquivos = Files.list(raiz)) {
            assertEquals(1, arquivos.count());
        }
    }

    @Test
    void lerOuApagarArquivoQueNaoExisteNaoFalha() {
        ArmazenamentoLocalDeFotos armazenamento = new ArmazenamentoLocalDeFotos(raiz.toString());
        String nome = ArmazenamentoDeFotos.novoNome();

        assertTrue(armazenamento.ler(nome).isEmpty());
        assertDoesNotThrow(() -> armazenamento.apagar(nome));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"../segredo", "..", "/etc/passwd", "foto.jpg", "ABCDEF0123456789ABCDEF0123456789",
            "0123456789abcdef0123456789abcde", "0123456789abcdef0123456789abcdef0", "0123456789abcdef/123456789abcdef"})
    void recusaNomeQueNaoFoiGeradoPeloServidor(String nome) {
        ArmazenamentoLocalDeFotos armazenamento = new ArmazenamentoLocalDeFotos(raiz.toString());

        assertThrows(IllegalArgumentException.class, () -> armazenamento.gravar(nome, new byte[] {1}));
        assertThrows(IllegalArgumentException.class, () -> armazenamento.ler(nome));
        assertThrows(IllegalArgumentException.class, () -> armazenamento.apagar(nome));
    }

    @Test
    void nomesGeradosSaoValidosEDiferentes() {
        String primeiro = ArmazenamentoDeFotos.novoNome();
        String segundo = ArmazenamentoDeFotos.novoNome();

        assertTrue(ArmazenamentoDeFotos.nomeValido(primeiro));
        assertNotEquals(primeiro, segundo);
    }
}
