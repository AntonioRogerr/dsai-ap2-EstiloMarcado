package br.ufpa.dsai.estilomarcado.catalogo.api.dto;

/** Foto de capa de uma variacao, como a vitrine precisa para exibi-la. */
public record CapaResponse(Long fotoId, String url, String textoAlternativo) {

    public static CapaResponse daFoto(Long fotoId, String textoAlternativo) {
        return new CapaResponse(fotoId, urlDoConteudo(fotoId), textoAlternativo);
    }

    /**
     * Endereco de {@code GET /api/fotos/{id}/conteudo}. Sem extensao, para nao
     * cair nas regras de arquivo estatico do nginx do frontend.
     */
    public static String urlDoConteudo(Long fotoId) {
        return "/api/fotos/" + fotoId + "/conteudo";
    }
}
