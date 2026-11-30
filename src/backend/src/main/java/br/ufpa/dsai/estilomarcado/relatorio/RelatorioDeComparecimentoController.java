package br.ufpa.dsai.estilomarcado.relatorio;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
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

@RestController
@RequestMapping("/api/unidades/{unidadeId}/relatorios/comparecimento")
public class RelatorioDeComparecimentoController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final RelatorioDeComparecimentoService service;

    public RelatorioDeComparecimentoController(RelatorioDeComparecimentoService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<Relatorio> relatorio(@PathVariable long unidadeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String agrupamento,
            @RequestParam(required = false) Long servicoId,
            @RequestParam(required = false) Long profissionalId) {
        return semCache(service.relatorio(unidadeId, new Filtros(de, ate, servicoId, profissionalId),
                Agrupamento.doParametro(agrupamento)));
    }

    @GetMapping("/faltas-recorrentes")
    public ResponseEntity<FaltasRecorrentes> faltasRecorrentes(@PathVariable long unidadeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) Integer minimoFaltas,
            @RequestParam(required = false) Long servicoId,
            @RequestParam(required = false) Long profissionalId) {
        return semCache(service.faltasRecorrentes(unidadeId, new Filtros(de, ate, servicoId, profissionalId),
                minimoFaltas));
    }

    @GetMapping("/clientes/{clienteId}/faltas")
    public ResponseEntity<FaltasDoCliente> faltasDoCliente(@PathVariable long unidadeId, @PathVariable long clienteId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) Long servicoId,
            @RequestParam(required = false) Long profissionalId) {
        return semCache(service.faltasDoCliente(unidadeId, clienteId,
                new Filtros(de, ate, servicoId, profissionalId)));
    }

    /** Uma visao por arquivo, com os mesmos filtros e regras das consultas JSON. */
    @GetMapping("/exportacao")
    public ResponseEntity<byte[]> exportacao(@PathVariable long unidadeId,
            @RequestParam(required = false) String visao,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) String agrupamento,
            @RequestParam(required = false) Integer minimoFaltas,
            @RequestParam(required = false) Long servicoId,
            @RequestParam(required = false) Long profissionalId) {
        Visao escolhida = Visao.doParametro(visao);
        Filtros filtros = new Filtros(de, ate, servicoId, profissionalId);
        PlanilhaCsv planilha = escolhida == Visao.FALTAS_RECORRENTES
                ? ExportacaoDoRelatorio.planilha(service.faltasRecorrentes(unidadeId, filtros, minimoFaltas))
                : ExportacaoDoRelatorio.planilha(
                        service.relatorio(unidadeId, filtros, Agrupamento.doParametro(agrupamento)), escolhida);
        ContentDisposition anexo = ContentDisposition.attachment()
                .filename(ExportacaoDoRelatorio.nomeDoArquivo(escolhida, de, ate)).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, anexo.toString())
                .contentType(CSV)
                .body(planilha.bytes());
    }

    private static <T> ResponseEntity<T> semCache(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corpo);
    }
}
