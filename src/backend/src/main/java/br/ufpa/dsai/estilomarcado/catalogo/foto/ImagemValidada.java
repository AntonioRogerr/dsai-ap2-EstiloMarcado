package br.ufpa.dsai.estilomarcado.catalogo.foto;

/**
 * Imagem aceita pelo {@link ValidadorDeImagem}: os bytes ja regravados, sem
 * metadados, e o tipo e as dimensoes lidos da propria imagem.
 */
public record ImagemValidada(byte[] bytes, String tipoConteudo, int largura, int altura) {
}
