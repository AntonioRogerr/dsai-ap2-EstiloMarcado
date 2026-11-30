package br.ufpa.dsai.estilomarcado.fidelidade;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Quantos pontos um atendimento vale pela regra vigente no inicio dele. */
@RestController
public class PontosDoAtendimentoController {

    private final PontosDoAtendimentoService pontos;

    public PontosDoAtendimentoController(PontosDoAtendimentoService pontos) {
        this.pontos = pontos;
    }

    @GetMapping("/api/agendamentos/{id}/pontos-previstos")
    public PontosDoAtendimento previstos(@PathVariable Long id) {
        return pontos.previstos(id);
    }
}
