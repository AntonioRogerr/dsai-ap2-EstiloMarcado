package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Versoes de regra do programa de fidelidade de um estabelecimento. */
@RestController
@RequestMapping("/api/estabelecimentos/{estabelecimentoId}/fidelidade")
public class RegrasDeFidelidadeController {

    private final RegrasDeFidelidadeService regras;
    private final ProgramaPublicoService publico;
    private final SimulacaoService simulacao;
    private final ImpactoService impacto;

    public RegrasDeFidelidadeController(RegrasDeFidelidadeService regras, ProgramaPublicoService publico,
                                        SimulacaoService simulacao, ImpactoService impacto) {
        this.regras = regras;
        this.publico = publico;
        this.simulacao = simulacao;
        this.impacto = impacto;
    }

    /** Pontos atuais e propostos dos atendimentos realizados de um periodo. */
    @PostMapping("/impacto")
    public ImpactoDaProposta.Resultado impacto(@PathVariable Long estabelecimentoId,
                                               @RequestBody ImpactoService.Pedido pedido) {
        return impacto.impacto(estabelecimentoId, pedido);
    }

    /** Pontos de um atendimento hipotetico pela regra vigente ou por uma proposta. */
    @PostMapping("/simulacao")
    public SimulacaoDePontos.Resultado simular(@PathVariable Long estabelecimentoId,
                                               @RequestBody SimulacaoDePontos.Pedido pedido) {
        return simulacao.simular(estabelecimentoId, pedido);
    }

    /** Resumo das regras de agora, aberto a qualquer pessoa. */
    @GetMapping("/publica")
    public ProgramaPublicoResponse publica(@PathVariable Long estabelecimentoId) {
        return publico.consultar(estabelecimentoId);
    }

    @GetMapping("/regras")
    public List<VersaoDeRegraResponse> historico(@PathVariable Long estabelecimentoId) {
        return regras.historico(estabelecimentoId);
    }

    /** Versao vigente no instante {@code em} (ISO-8601), ou agora. */
    @GetMapping("/regras/vigente")
    public VersaoDeRegraResponse vigente(@PathVariable Long estabelecimentoId,
                                         @RequestParam(required = false) Instant em) {
        return regras.vigente(estabelecimentoId, em);
    }

    @GetMapping("/regras/{de:\\d+}/comparacao/{para:\\d+}")
    public ComparacaoDeVersoes.Comparacao comparar(@PathVariable Long estabelecimentoId, @PathVariable int de,
                                                   @PathVariable int para) {
        return regras.comparar(estabelecimentoId, de, para);
    }

    @GetMapping("/regras/{numero:\\d+}")
    public VersaoDeRegraResponse versao(@PathVariable Long estabelecimentoId, @PathVariable int numero) {
        return regras.versao(estabelecimentoId, numero);
    }

    @PostMapping("/regras")
    @ResponseStatus(HttpStatus.CREATED)
    public VersaoDeRegraResponse publicar(@PathVariable Long estabelecimentoId,
                                          @RequestBody PropostaDeRegra proposta) {
        return regras.publicar(estabelecimentoId, proposta);
    }

    /** Cancela uma versao programada; a resposta e a versao com a situacao CANCELADA. */
    @DeleteMapping("/regras/{numero:\\d+}")
    public VersaoDeRegraResponse cancelar(@PathVariable Long estabelecimentoId, @PathVariable int numero) {
        return regras.cancelar(estabelecimentoId, numero);
    }
}
