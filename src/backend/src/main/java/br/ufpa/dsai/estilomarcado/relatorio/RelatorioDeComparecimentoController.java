package br.ufpa.dsai.estilomarcado.relatorio;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.FaltasRecorrentes;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Filtros;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoService.Relatorio;

@RestController
@RequestMapping("/api/unidades/{unidadeId}/relatorios/comparecimento")
public class RelatorioDeComparecimentoController {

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

    private static <T> ResponseEntity<T> semCache(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corpo);
    }
}
