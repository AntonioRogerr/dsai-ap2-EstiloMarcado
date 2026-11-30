package br.ufpa.dsai.estilomarcado.relatorio;

import java.nio.charset.StandardCharsets;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.ufpa.dsai.estilomarcado.relatorio.ExportacaoDoRelatorio.Visao;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.FaltasDoCliente;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.FaltasRecorrentes;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Filtros;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Relatorio;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Retorno;

@RestController
@RequestMapping("/api/unidades/{unidadeId}/relatorios/comparecimento")
public class RelatorioDeComparecimentoController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final RelatorioDeComparecimentoService service;

    public RelatorioDeComparecimentoController(RelatorioDeComparecimentoService service) {
        this.service = service;
    }

    /** Os filtros (de, ate, servicoId, profissionalId e categoriaId) vem dos parametros da URL. */
    @GetMapping
    public ResponseEntity<Relatorio> relatorio(@PathVariable long unidadeId,
            Filtros filtros,
            @RequestParam(required = false) String agrupamento) {
        return semCache(service.relatorio(unidadeId, filtros, Agrupamento.doParametro(agrupamento)));
    }

    @GetMapping("/faltas-recorrentes")
    public ResponseEntity<FaltasRecorrentes> faltasRecorrentes(@PathVariable long unidadeId,
            Filtros filtros,
            @RequestParam(required = false) Integer minimoFaltas) {
        return semCache(service.faltasRecorrentes(unidadeId, filtros, minimoFaltas));
    }

    @GetMapping("/clientes/{clienteId}/faltas")
    public ResponseEntity<FaltasDoCliente> faltasDoCliente(@PathVariable long unidadeId, @PathVariable long clienteId,
            Filtros filtros) {
        return semCache(service.faltasDoCliente(unidadeId, clienteId, filtros));
    }

    @GetMapping("/retorno")
    public ResponseEntity<Retorno> retorno(@PathVariable long unidadeId, Filtros filtros) {
        return semCache(service.retorno(unidadeId, filtros));
    }

    /** Uma visao por arquivo, com os mesmos filtros e regras das consultas JSON. */
    @GetMapping("/exportacao")
    public ResponseEntity<byte[]> exportacao(@PathVariable long unidadeId,
            @RequestParam(required = false) String visao,
            Filtros filtros,
            @RequestParam(required = false) String agrupamento,
            @RequestParam(required = false) Integer minimoFaltas) {
        Visao escolhida = Visao.doParametro(visao);
        PlanilhaCsv planilha = switch (escolhida) {
            case FALTAS_RECORRENTES ->
                    ExportacaoDoRelatorio.planilha(service.faltasRecorrentes(unidadeId, filtros, minimoFaltas));
            case RETORNO -> ExportacaoDoRelatorio.planilha(service.retorno(unidadeId, filtros));
            default -> ExportacaoDoRelatorio.planilha(
                    service.relatorio(unidadeId, filtros, Agrupamento.doParametro(agrupamento)), escolhida);
        };
        ContentDisposition anexo = ContentDisposition.attachment()
                .filename(ExportacaoDoRelatorio.nomeDoArquivo(escolhida, filtros.de(), filtros.ate())).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, anexo.toString())
                .contentType(CSV)
                .body(planilha.bytes());
    }

    private static <T> ResponseEntity<T> semCache(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corpo);
    }
}
