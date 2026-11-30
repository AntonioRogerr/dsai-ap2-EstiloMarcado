package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import br.ufpa.dsai.estilomarcado.catalogo.model.*;

@ExtendWith(MockitoExtension.class)
class CondicoesDoAtendimentoTest {

    @Mock CondicaoProfissionalServicoRepository repositorio;
    @Mock Unidade filial;
    @InjectMocks CondicoesDoAtendimento condicoes;

    Servico corte;
    Profissional ana;
    Profissional bruno;

    @BeforeEach
    void servicoComDoisProfissionais() {
        corte = new Servico(filial, "Corte", 30, new BigDecimal("40.00"));
        corte.setIntervaloMinutos(10);
        ReflectionTestUtils.setField(corte, "id", 1L);
        ana = profissional(11L, "Ana");
        bruno = profissional(12L, "Bruno");
        corte.substituirProfissionais(Set.of(ana, bruno));
    }

    @Test
    void semCondicaoPropriaValemOsDoServico() {
        CondicoesEfetivas efetivas = CondicoesEfetivas.doServico(corte);

        assertEquals(0, new BigDecimal("40.00").compareTo(efetivas.preco()));
        assertEquals(30, efetivas.duracaoMinutos());
        assertEquals(10, efetivas.intervaloMinutos());
        assertFalse(efetivas.proprias());
    }

    @Test
    void intervaloAusenteNoServicoEZero() {
        corte.setIntervaloMinutos(null);

        assertEquals(0, CondicoesEfetivas.doServico(corte).intervaloMinutos());
    }

    @Test
    void cadaCampoDoProfissionalSobrepoeSoOProprioCampo() {
        CondicoesEfetivas soPreco = CondicoesEfetivas.combinar(corte, condicao(ana, new BigDecimal("70.00"), null, null));
        assertEquals(0, new BigDecimal("70.00").compareTo(soPreco.preco()));
        assertEquals(30, soPreco.duracaoMinutos());
        assertEquals(10, soPreco.intervaloMinutos());
        assertTrue(soPreco.proprias());

        CondicoesEfetivas soTempo = CondicoesEfetivas.combinar(corte, condicao(ana, null, 60, 0));
        assertEquals(0, new BigDecimal("40.00").compareTo(soTempo.preco()));
        assertEquals(60, soTempo.duracaoMinutos());
        assertEquals(0, soTempo.intervaloMinutos());
    }

    @Test
    void precoZeroDoProfissionalValeEmVezDoServico() {
        CondicoesEfetivas gratis = CondicoesEfetivas.combinar(corte, condicao(ana, BigDecimal.ZERO, null, null));

        assertEquals(0, BigDecimal.ZERO.compareTo(gratis.preco()));
    }

    @Test
    void paraBuscaAsCondicoesDoParServicoProfissional() {
        when(repositorio.findById(new CondicaoProfissionalServico.Chave(1L, 11L)))
                .thenReturn(Optional.of(condicao(ana, null, 45, null)));
        when(repositorio.findById(new CondicaoProfissionalServico.Chave(1L, 12L))).thenReturn(Optional.empty());

        assertEquals(45, condicoes.para(corte, ana).duracaoMinutos());
        assertEquals(30, condicoes.para(corte, bruno).duracaoMinutos());
    }

    @Test
    void porProfissionalResolveTodosNumaConsultaSo() {
        when(repositorio.findByChaveServicoId(1L)).thenReturn(List.of(condicao(bruno, null, 60, null)));

        Map<Long, CondicoesEfetivas> porProfissional = condicoes.porProfissional(corte);

        assertEquals(30, porProfissional.get(11L).duracaoMinutos());
        assertEquals(60, porProfissional.get(12L).duracaoMinutos());
        verify(repositorio, times(1)).findByChaveServicoId(1L);
        verify(repositorio, never()).findById(any());
    }

    @Test
    void chavesIguaisPeloParServicoProfissional() {
        assertEquals(new CondicaoProfissionalServico.Chave(1L, 11L), new CondicaoProfissionalServico.Chave(1L, 11L));
        assertEquals(new CondicaoProfissionalServico.Chave(1L, 11L).hashCode(),
                new CondicaoProfissionalServico.Chave(1L, 11L).hashCode());
        assertNotEquals(new CondicaoProfissionalServico.Chave(1L, 11L), new CondicaoProfissionalServico.Chave(1L, 12L));
    }

    private Profissional profissional(Long id, String nome) {
        Profissional profissional = new Profissional(nome, filial);
        ReflectionTestUtils.setField(profissional, "id", id);
        return profissional;
    }

    private static CondicaoProfissionalServico condicao(Profissional profissional, BigDecimal preco, Integer duracao,
                                                        Integer intervalo) {
        CondicaoProfissionalServico condicao = new CondicaoProfissionalServico(1L, profissional.getId());
        condicao.definir(preco, duracao, intervalo, Instant.EPOCH);
        return condicao;
    }
}
