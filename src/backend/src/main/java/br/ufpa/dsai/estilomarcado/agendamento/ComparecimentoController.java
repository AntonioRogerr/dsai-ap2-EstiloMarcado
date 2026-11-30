package br.ufpa.dsai.estilomarcado.agendamento;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.ufpa.dsai.estilomarcado.agendamento.AgendamentoService.Resposta;
import br.ufpa.dsai.estilomarcado.agendamento.model.AtendimentoStatus;

@RestController
public class ComparecimentoController {

    private final ComparecimentoService service;

    public ComparecimentoController(ComparecimentoService service) {
        this.service = service;
    }

    public record Registro(AtendimentoStatus resultado, String observacao) {}

    @PostMapping("/api/agendamentos/{id}/comparecimento")
    public ResponseEntity<Resposta> registrar(@PathVariable Long id, @RequestBody Registro pedido) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.registrar(id, pedido.resultado(), pedido.observacao()));
    }

    public record Correcao(AtendimentoStatus resultado, String motivo) {}

    @PatchMapping("/api/agendamentos/{id}/comparecimento")
    public ResponseEntity<Resposta> corrigir(@PathVariable Long id, @RequestBody Correcao pedido) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.corrigir(id, pedido.resultado(), pedido.motivo()));
    }

    public record Lote(AtendimentoStatus resultado, List<Long> atendimentoIds, String observacao) {}

    @PostMapping("/api/unidades/{unidadeId}/comparecimentos")
    public ResponseEntity<List<Resposta>> registrarLote(@PathVariable Long unidadeId, @RequestBody Lote pedido) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.registrarLote(unidadeId, pedido.resultado(), pedido.atendimentoIds(), pedido.observacao()));
    }

    @GetMapping("/api/agendamentos/{id}/comparecimento/historico")
    public ResponseEntity<List<ComparecimentoService.EventoDeRegistro>> historico(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.historico(id));
    }

    @GetMapping("/api/unidades/{unidadeId}/comparecimentos/pendentes")
    public ResponseEntity<List<Resposta>> pendentesDaUnidade(@PathVariable Long unidadeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) Long profissionalId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.pendentesDaUnidade(unidadeId, de, ate, profissionalId));
    }

    @GetMapping("/api/unidades/{unidadeId}/comparecimentos/pendentes/dia-anterior")
    public ResponseEntity<ComparecimentoService.PendentesDoDia> pendentesDoDiaAnteriorDaUnidade(
            @PathVariable Long unidadeId, @RequestParam(required = false) Long profissionalId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.pendentesDoDiaAnteriorDaUnidade(unidadeId, profissionalId));
    }

    @GetMapping("/api/unidades/{unidadeId}/comparecimentos/pendentes/atrasados")
    public ResponseEntity<ComparecimentoService.PendentesAtrasados> pendentesAtrasadosDaUnidade(
            @PathVariable Long unidadeId, @RequestParam(required = false) Long profissionalId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.pendentesAtrasadosDaUnidade(unidadeId, profissionalId));
    }

    @GetMapping("/api/painel/comparecimentos/pendentes/atrasados")
    public ResponseEntity<ComparecimentoService.PendentesAtrasados> pendentesAtrasadosDoProfissional() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.pendentesAtrasadosDoProfissional());
    }

    @GetMapping("/api/painel/comparecimentos/pendentes/dia-anterior")
    public ResponseEntity<ComparecimentoService.PendentesDoDia> pendentesDoDiaAnteriorDoProfissional() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.pendentesDoDiaAnteriorDoProfissional());
    }

    @GetMapping("/api/painel/comparecimentos/pendentes")
    public ResponseEntity<List<Resposta>> pendentesDoProfissional(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.pendentesDoProfissional(de, ate));
    }
}
