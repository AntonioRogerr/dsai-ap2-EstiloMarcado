package br.ufpa.dsai.estilomarcado.catalogo.foto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import br.ufpa.dsai.estilomarcado.catalogo.api.exception.GlobalExceptionHandler;

/** Upload barrado pelo limite do multipart responde 413 com a mesma mensagem do validador. */
class UploadGrandeDemaisTest {

    @Test
    void limiteDoMultipartResponde413() {
        var resposta = new GlobalExceptionHandler()
                .handleArquivoGrande(new MaxUploadSizeExceededException(ValidadorDeImagem.TAMANHO_MAXIMO));

        assertEquals(413, resposta.getStatusCode().value());
        assertTrue(resposta.getBody().mensagem().contains("2 MB"));
    }
}
