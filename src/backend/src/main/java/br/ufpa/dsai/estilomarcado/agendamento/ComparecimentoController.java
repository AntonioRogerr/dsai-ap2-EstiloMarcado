package br.ufpa.dsai.estilomarcado.agendamento;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
}
