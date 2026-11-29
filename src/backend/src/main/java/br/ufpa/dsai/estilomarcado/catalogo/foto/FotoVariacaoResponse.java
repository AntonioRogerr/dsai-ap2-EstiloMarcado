package br.ufpa.dsai.estilomarcado.catalogo.foto;

/**
 * Foto de variacao retornada pela API. {@code url} aponta para os bytes, sem
 * extensao, para nao cair nas regras de arquivo estatico do nginx.
 */
public record FotoVariacaoResponse(Long id, Long variacaoId, String url, String textoAlternativo, int ordem,
                                   boolean capa, int largura, int altura, String tipoConteudo) {

    public static String urlDoConteudo(Long fotoId) {
        return "/api/fotos/" + fotoId + "/conteudo";
    }

    public static FotoVariacaoResponse from(FotoVariacao foto) {
        return new FotoVariacaoResponse(foto.getId(), foto.getVariacao().getId(), urlDoConteudo(foto.getId()),
                foto.getTextoAlternativo(), foto.getOrdem(), foto.isCapa(), foto.getLargura(), foto.getAltura(),
                foto.getTipoConteudo());
    }
}
