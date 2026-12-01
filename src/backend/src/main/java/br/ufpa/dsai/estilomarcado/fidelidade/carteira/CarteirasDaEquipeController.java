package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
    private final PainelDePontosService painel;
    private final PontosAVencerService aVencer;
    private final ExportacaoDeLancamentos exportacao;

    public CarteirasDaEquipeController(CarteirasDaEquipeService carteiras, PainelDePontosService painel,
                                       PontosAVencerService aVencer, ExportacaoDeLancamentos exportacao) {
        this.carteiras = carteiras;
        this.painel = painel;
        this.aVencer = aVencer;
        this.exportacao = exportacao;
    }

    @GetMapping("/carteiras/{clienteId}/extrato.csv")
    public ResponseEntity<byte[]> extratoCsv(@PathVariable Long estabelecimentoId, @PathVariable Long clienteId) {
        return csv(exportacao.extratoDoCliente(estabelecimentoId, clienteId));
    }

    @GetMapping("/lancamentos.csv")
    public ResponseEntity<byte[]> lancamentosCsv(@PathVariable Long estabelecimentoId,
                                                 @RequestParam(required = false) LocalDate de,
                                                 @RequestParam(required = false) LocalDate ate) {
        return csv(exportacao.lancamentosDoPeriodo(estabelecimentoId, de, ate));
    }

    private static ResponseEntity<byte[]> csv(ExportacaoDeLancamentos.Arquivo arquivo) {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(arquivo.nome()).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(arquivo.conteudo().getBytes(StandardCharsets.UTF_8));
    }

    /** Clientes com pontos que vencem nos proximos {@code dias} dias (padrao 30). */
    @GetMapping("/vencimentos")
    public PontosAVencerService.Pagina vencimentos(@PathVariable Long estabelecimentoId,
                                                   @RequestParam(required = false) Integer dias,
                                                   @RequestParam(required = false) Integer pagina,
                                                   @RequestParam(required = false) Integer tamanho) {
        return aVencer.listar(estabelecimentoId, dias, pagina, tamanho);
    }

    /** Movimento do periodo (datas locais, ate 92 dias) e a situacao de agora das carteiras. */
    @GetMapping("/painel")
    public PainelDePontos.Resultado painel(@PathVariable Long estabelecimentoId,
                                           @RequestParam(required = false) LocalDate de,
                                           @RequestParam(required = false) LocalDate ate) {
        return painel.painel(estabelecimentoId, de, ate);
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
