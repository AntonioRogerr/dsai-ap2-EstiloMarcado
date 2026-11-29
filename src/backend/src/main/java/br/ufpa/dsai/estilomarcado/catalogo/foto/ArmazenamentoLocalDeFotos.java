package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Fotos numa pasta do disco ({@code app.fotos.diretorio}). Em producao a pasta
 * e um volume Docker proprio. A gravacao passa por um arquivo temporario na
 * mesma pasta e so entao troca de nome, para uma leitura nunca ver um arquivo
 * pela metade.
 */
@Component
public class ArmazenamentoLocalDeFotos implements ArmazenamentoDeFotos {

    private final Path pasta;

    public ArmazenamentoLocalDeFotos(@Value("${app.fotos.diretorio:${java.io.tmpdir}/estilo-marcado-fotos}") String diretorio) {
        this.pasta = Path.of(diretorio).toAbsolutePath().normalize();
    }

    @Override
    public void gravar(String nome, byte[] conteudo) {
        Path destino = caminho(nome);
        try {
            Files.createDirectories(pasta);
            Path temporario = Files.createTempFile(pasta, ".envio-", ".tmp");
            try {
                Files.write(temporario, conteudo);
                Files.move(temporario, destino, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temporario);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("nao foi possivel gravar a foto", ex);
        }
    }

    @Override
    public Optional<byte[]> ler(String nome) {
        try {
            return Optional.of(Files.readAllBytes(caminho(nome)));
        } catch (NoSuchFileException ex) {
            return Optional.empty();
        } catch (IOException ex) {
            throw new UncheckedIOException("nao foi possivel ler a foto", ex);
        }
    }

    @Override
    public void apagar(String nome) {
        try {
            Files.deleteIfExists(caminho(nome));
        } catch (IOException ex) {
            throw new UncheckedIOException("nao foi possivel apagar a foto", ex);
        }
    }

    /** So aceita nomes gerados pelo servidor e sempre dentro da pasta configurada. */
    private Path caminho(String nome) {
        if (!ArmazenamentoDeFotos.nomeValido(nome)) {
            throw new IllegalArgumentException("nome de arquivo de foto invalido");
        }
        Path caminho = pasta.resolve(nome).normalize();
        if (!caminho.getParent().equals(pasta)) {
            throw new IllegalArgumentException("nome de arquivo de foto invalido");
        }
        return caminho;
    }
}
