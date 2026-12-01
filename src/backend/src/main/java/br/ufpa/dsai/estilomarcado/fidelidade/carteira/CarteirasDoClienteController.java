package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/** Carteiras de pontos do cliente com sessao. */
@RestController
@RequestMapping("/api/fidelidade/carteiras")
public class CarteirasDoClienteController {

    private final CarteirasDoClienteService service;

    public CarteirasDoClienteController(CarteirasDoClienteService service) {
        this.service = service;
    }

    @GetMapping
    public List<ExtratoDePontos.Carteira> minhas() {
        return service.minhas();
    }

    @GetMapping("/{estabelecimentoId}/extrato")
    public ExtratoDePontos.Pagina extrato(@PathVariable Long estabelecimentoId,
                                          @RequestParam(required = false) Integer pagina,
                                          @RequestParam(required = false) Integer tamanho,
                                          @RequestParam(required = false) Tipo tipo) {
        return service.extrato(estabelecimentoId, pagina, tamanho, tipo);
    }
}
