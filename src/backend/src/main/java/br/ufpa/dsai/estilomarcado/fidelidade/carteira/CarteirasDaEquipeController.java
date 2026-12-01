package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/** Carteiras de pontos do estabelecimento, para a equipe. */
@RestController
@RequestMapping("/api/estabelecimentos/{estabelecimentoId}/fidelidade")
public class CarteirasDaEquipeController {

    private final CarteirasDaEquipeService carteiras;

    public CarteirasDaEquipeController(CarteirasDaEquipeService carteiras) {
        this.carteiras = carteiras;
    }

    @GetMapping("/carteiras")
    public ExtratoDePontos.Carteiras listar(@PathVariable Long estabelecimentoId,
                                            @RequestParam(required = false) String busca,
                                            @RequestParam(required = false) Integer pagina,
                                            @RequestParam(required = false) Integer tamanho) {
        return carteiras.listar(estabelecimentoId, busca, pagina, tamanho);
    }

    @GetMapping("/carteiras/{clienteId}")
    public ExtratoDePontos.Carteira carteira(@PathVariable Long estabelecimentoId, @PathVariable Long clienteId) {
        return carteiras.carteira(estabelecimentoId, clienteId);
    }

    @GetMapping("/carteiras/{clienteId}/extrato")
    public ExtratoDePontos.Pagina extrato(@PathVariable Long estabelecimentoId, @PathVariable Long clienteId,
                                          @RequestParam(required = false) Integer pagina,
                                          @RequestParam(required = false) Integer tamanho,
                                          @RequestParam(required = false) Tipo tipo) {
        return carteiras.extrato(estabelecimentoId, clienteId, pagina, tamanho, tipo);
    }

    @PostMapping("/carteiras/{clienteId}/ajustes")
    @ResponseStatus(HttpStatus.CREATED)
    public ExtratoDePontos.Item ajustar(@PathVariable Long estabelecimentoId, @PathVariable Long clienteId,
                                        @RequestBody CarteirasDaEquipeService.PedidoDeAjuste pedido) {
        return carteiras.ajustar(estabelecimentoId, clienteId, pedido);
    }
}
