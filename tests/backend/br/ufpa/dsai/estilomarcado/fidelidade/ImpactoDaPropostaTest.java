package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoDaProposta.Dia;
import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoDaProposta.Grupo;
import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoDaProposta.Numeros;
import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoDaProposta.Realizado;
import br.ufpa.dsai.estilomarcado.fidelidade.ImpactoDaProposta.Resultado;
import br.ufpa.dsai.estilomarcado.fidelidade.RegraDeFidelidade.Bonus;

/**
 * Agregacao do impacto. Ate 03/10 12:00Z vale "10 por atendimento"; depois,
 * a pausa. A proposta da 1 ponto a cada R$ 10, 5 de bonus na Barba e teto 6.
 */
class ImpactoDaPropostaTest {

    static final LocalDate DIA_1 = LocalDate.of(2026, 10, 1);
    static final LocalDate DIA_2 = LocalDate.of(2026, 10, 2);
    static final LocalDate DIA_3 = LocalDate.of(2026, 10, 3);
    static final Instant TROCA = Instant.parse("2026-10-03T12:00:00Z");
    static final long CORTE = 1L;
    static final long BARBA = 2L;

    static final RegraDeFidelidade DEZ = new RegraDeFidelidade(true, 10, 0, null, null, List.of());
    static final Function<Instant, RegraDeFidelidade> VIGENTE =
            instante -> instante.isBefore(TROCA) ? DEZ : RegraDeFidelidade.pausa();
    static final RegraDeFidelidade PROPOSTA = new RegraDeFidelidade(true, 0, 1, new BigDecimal("10.00"), 6,
            List.of(new Bonus(BARBA, null, 5)));

    static Realizado realizado(long id, String filial, long servico, String nome, String preco, LocalDate dia,
                               String inicio) {
        return new Realizado(id, filial, servico, nome, new BigDecimal(preco), dia, Instant.parse(inicio));
    }

    static final List<Realizado> REALIZADOS = List.of(
            realizado(1, "Centro", CORTE, "Corte", "50.00", DIA_1, "2026-10-01T13:00:00Z"),
            realizado(2, "Centro", BARBA, "Barba", "30.00", DIA_1, "2026-10-01T14:00:00Z"),
            realizado(3, "Bairro", CORTE, "Corte", "8.00", DIA_3, "2026-10-03T11:00:00Z"),
            realizado(4, "Bairro", BARBA, "Barba", "40.00", DIA_3, "2026-10-03T13:00:00Z"));

    static Resultado resultado() {
        return ImpactoDaProposta.calcular(DIA_1, DIA_3, REALIZADOS, VIGENTE, PROPOSTA);
    }

    @Test
    void totalComparaAtualEProposta() {
        // atual: 10 + 10 + 10 + 0 (pausa); proposta: 5 + min(3+5,6) + 0 + min(4+5,6)
        assertEquals(new Numeros(4, 30, 17, -13, 1, 1, 2), resultado().total());
    }

    @Test
    void porFilialEmOrdemAlfabetica() {
        assertEquals(List.of(
                new Grupo("Bairro", new Numeros(2, 10, 6, -4, 1, 1, 1)),
                new Grupo("Centro", new Numeros(2, 20, 11, -9, 0, 0, 1))), resultado().porFilial());
    }

    @Test
    void porServicoPeloNomeGravado() {
        assertEquals(List.of(
                new Grupo("Barba", new Numeros(2, 10, 12, 2, 1, 0, 2)),
                new Grupo("Corte", new Numeros(2, 20, 5, -15, 0, 1, 0))), resultado().porServico());
    }

    @Test
    void porDiaTemTodosOsDiasDoPeriodoComZerosNosVazios() {
        List<Dia> dias = resultado().porDia();
        assertEquals(List.of(DIA_1, DIA_2, DIA_3), dias.stream().map(Dia::data).toList());
        assertEquals(new Numeros(2, 20, 11, -9, 0, 0, 1), dias.get(0).numeros());
        assertEquals(new Numeros(0, 0, 0, 0, 0, 0, 0), dias.get(1).numeros());
        assertEquals(new Numeros(2, 10, 6, -4, 1, 1, 1), dias.get(2).numeros());
    }

    @Test
    void semVersaoVigenteOAtualEZero() {
        Resultado resultado = ImpactoDaProposta.calcular(DIA_1, DIA_1, REALIZADOS.subList(0, 1), instante -> null,
                DEZ);
        assertEquals(new Numeros(1, 0, 10, 10, 1, 0, 0), resultado.total());
    }

    @Test
    void periodoSemAtendimentosTemTudoZerado() {
        Resultado resultado = ImpactoDaProposta.calcular(DIA_1, DIA_2, List.of(), VIGENTE, PROPOSTA);
        assertEquals(new Numeros(0, 0, 0, 0, 0, 0, 0), resultado.total());
        assertEquals(List.of(), resultado.porFilial());
        assertEquals(2, resultado.porDia().size());
    }

    @Test
    void propostaIgualAAtualNaoTemDiferenca() {
        Resultado resultado = ImpactoDaProposta.calcular(DIA_1, DIA_1, REALIZADOS.subList(0, 2), VIGENTE, DEZ);
        assertEquals(0, resultado.total().diferenca());
        assertEquals(20, resultado.total().proposta());
    }

    @Test
    void aOrdemDosGruposIgnoraMaiusculas() {
        List<Realizado> realizados = List.of(
                realizado(1, "centro", CORTE, "escova", "10.00", DIA_1, "2026-10-01T13:00:00Z"),
                realizado(2, "Bairro", CORTE, "Corte", "10.00", DIA_1, "2026-10-01T13:00:00Z"));
        Resultado resultado = ImpactoDaProposta.calcular(DIA_1, DIA_1, realizados, VIGENTE, DEZ);
        assertEquals(List.of("Bairro", "centro"), resultado.porFilial().stream().map(Grupo::nome).toList());
        assertEquals(List.of("Corte", "escova"), resultado.porServico().stream().map(Grupo::nome).toList());
    }
}
