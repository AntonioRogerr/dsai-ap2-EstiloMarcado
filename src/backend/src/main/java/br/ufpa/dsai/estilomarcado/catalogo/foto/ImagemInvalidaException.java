package br.ufpa.dsai.estilomarcado.catalogo.foto;

/**
 * Arquivo enviado que nao e uma imagem aceita. Estende
 * {@link IllegalArgumentException}, que a API ja traduz em 400.
 */
public class ImagemInvalidaException extends IllegalArgumentException {

    public ImagemInvalidaException(String mensagem) {
        super(mensagem);
    }
}
