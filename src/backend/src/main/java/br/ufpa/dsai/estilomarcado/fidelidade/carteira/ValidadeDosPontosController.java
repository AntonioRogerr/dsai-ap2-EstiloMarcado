package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Validade dos pontos do estabelecimento. */
@RestController
@RequestMapping("/api/estabelecimentos/{estabelecimentoId}/fidelidade/validade")
public class ValidadeDosPontosController {

    private final ValidadeDosPontosService validade;

    public ValidadeDosPontosController(ValidadeDosPontosService validade) {
        this.validade = validade;
    }

    @GetMapping
    public ValidadeDosPontosService.Validade consultar(@PathVariable Long estabelecimentoId) {
        return validade.consultar(estabelecimentoId);
    }

    @PutMapping
    public ValidadeDosPontosService.Validade alterar(@PathVariable Long estabelecimentoId,
                                                     @RequestBody ValidadeDosPontosService.Pedido pedido) {
        return validade.alterar(estabelecimentoId, pedido);
    }
}
