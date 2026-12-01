package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Pontos previstos e lancados de um atendimento. */
@RestController
public class PontosLancadosController {

    private final PontosLancadosDoAtendimento pontos;

    public PontosLancadosController(PontosLancadosDoAtendimento pontos) {
        this.pontos = pontos;
    }

    @GetMapping("/api/agendamentos/{id}/pontos")
    public PontosLancadosDoAtendimento.Resposta consultar(@PathVariable Long id) {
        return pontos.consultar(id);
    }
}
