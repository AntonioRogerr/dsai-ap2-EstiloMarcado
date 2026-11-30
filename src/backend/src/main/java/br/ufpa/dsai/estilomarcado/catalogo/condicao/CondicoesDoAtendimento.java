package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Unico ponto que decide preco, duracao e intervalo de um atendimento. A
 * agenda, a reserva, a pre-reserva e a lista de espera perguntam aqui, nunca
 * direto ao servico.
 */
@Component
public class CondicoesDoAtendimento {

    private final CondicaoProfissionalServicoRepository condicoes;

    public CondicoesDoAtendimento(CondicaoProfissionalServicoRepository condicoes) {
        this.condicoes = condicoes;
    }

    public CondicoesEfetivas para(Servico servico, Profissional profissional) {
        return CondicoesEfetivas.combinar(servico, condicoes
                .findById(new CondicaoProfissionalServico.Chave(servico.getId(), profissional.getId()))
                .orElse(null));
    }

    /** Condicoes de cada profissional do servico, numa consulta; quem nao tem proprias usa as do servico. */
    public Map<Long, CondicoesEfetivas> porProfissional(Servico servico) {
        Map<Long, CondicaoProfissionalServico> proprias = condicoes.findByChaveServicoId(servico.getId()).stream()
                .collect(Collectors.toMap(CondicaoProfissionalServico::getProfissionalId, Function.identity()));
        return servico.getProfissionais().stream().collect(Collectors.toMap(Profissional::getId,
                profissional -> CondicoesEfetivas.combinar(servico, proprias.get(profissional.getId()))));
    }
}
