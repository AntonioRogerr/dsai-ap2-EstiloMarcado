package br.ufpa.dsai.estilomarcado.catalogo.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CatalogoPublicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.service.CatalogoPublicoService;

/**
 * Catalogo da filial para quem vai agendar: categorias, servicos e variacoes
 * ativas, com busca sem diferenciar acentos e maiusculas.
 */
@RestController
public class CatalogoPublicoController {

    private final CatalogoPublicoService catalogo;

    public CatalogoPublicoController(CatalogoPublicoService catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping("/api/unidades/{unidadeId}/catalogo")
    public CatalogoPublicoResponse consultar(@PathVariable Long unidadeId,
                                             @RequestParam(required = false) String busca) {
        return catalogo.consultar(unidadeId, busca);
    }
}
