package br.ufpa.dsai.estilomarcado.catalogo.foto;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CapaResponse;

/** Foto de variacao retornada pela API; {@code url} aponta para os bytes. */
public record FotoVariacaoResponse(Long id, Long variacaoId, String url, String urlMiniatura,
                                   String textoAlternativo, int ordem, boolean capa, int largura, int altura,
                                   String tipoConteudo) {

    public static FotoVariacaoResponse from(FotoVariacao foto) {
        return new FotoVariacaoResponse(foto.getId(), foto.getVariacao().getId(),
                CapaResponse.urlDoConteudo(foto.getId()), CapaResponse.urlDaMiniatura(foto.getId()),
                foto.getTextoAlternativo(), foto.getOrdem(), foto.isCapa(), foto.getLargura(), foto.getAltura(),
                foto.getTipoConteudo());
    }
}
