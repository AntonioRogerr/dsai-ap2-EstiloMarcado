package br.ufpa.dsai.estilomarcado.relatorio;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.Celula;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.ClienteComFaltas;
import br.ufpa.dsai.estilomarcado.relatorio.RelatorioDeComparecimentoRepository.Recorte;

/** Consultas do relatorio sobre a fixture de {@link CenarioDeRelatorio}. */
class ConsultasDoRelatorioDeComparecimentoTest extends CenarioDeRelatorio {

    @Autowired RelatorioDeComparecimentoRepository consultas;

    private PeriodoDoRelatorio outubro;

    @BeforeEach
    void montar() throws Exception {
        montarFixture();
        outubro = new PeriodoDoRelatorio(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
    }

    @Test
    void celulasSomamTodosOsAtendimentosDaFilialPorStatus() {
        Indicadores total = somar(celulas(null, null), c -> true);
        assertEquals(Indicadores.de(4, 4, 1, 1, 1), total);
        assertEquals(contar("select count(*) from atendimento a join profissional p on p.id = a.profissional_id"
                + " where p.unidade_id = ?", centro.unidade().getId()), total.total());
    }

    @Test
    void separaPorProfissionalEServico() {
        List<Celula> celulas = celulas(null, null);
        assertEquals(Indicadores.de(3, 2, 0, 1, 0), somar(celulas, c -> c.profissionalId() == centro.ana().getId()));
        assertEquals(Indicadores.de(1, 2, 1, 0, 1), somar(celulas, c -> c.profissionalId() == centro.bruno().getId()));
        assertEquals(Indicadores.de(2, 4, 0, 1, 1), somar(celulas, c -> c.servicoId() == centro.corte().getId()));
        assertEquals(Indicadores.de(2, 0, 1, 0, 0), somar(celulas, c -> c.servicoId() == barba.getId()));
    }

    @Test
    void cadaCelulaTrazDiaENomes() {
        Celula pendente = celulas(null, null).stream()
                .filter(c -> c.dia().equals(SEGUNDA_SEGUINTE) && c.servicoId() == barba.getId())
                .findFirst().orElseThrow();
        assertEquals("Bruno Centro", pendente.profissionalNome());
        assertEquals("Barba", pendente.servicoNome());
        assertEquals(Indicadores.de(0, 0, 1, 0, 0), pendente.indicadores());
    }

    @Test
    void filtrosDeServicoEProfissionalSeCombinam() {
        assertEquals(Indicadores.de(0, 2, 0, 0, 1),
                somar(celulas(centro.corte().getId(), centro.bruno().getId()), c -> true));
        assertEquals(Indicadores.de(1, 0, 0, 0, 0), somar(celulas(barba.getId(), centro.ana().getId()), c -> true));
    }

    @Test
    void periodoUsaODiaLocalDoInicioComLimitesInclusivos() {
        var soSegunda = new Recorte(centro.unidade().getId(), new PeriodoDoRelatorio(SEGUNDA, SEGUNDA), null, null);
        assertEquals(Indicadores.de(2, 2, 0, 0, 0), somar(consultas.celulas(soSegunda, agora()), c -> true));
        var tercaAteDia12 = new Recorte(centro.unidade().getId(), new PeriodoDoRelatorio(TERCA, SEGUNDA_SEGUINTE),
                null, null);
        assertEquals(Indicadores.de(2, 2, 1, 0, 1), somar(consultas.celulas(tercaAteDia12, agora()), c -> true));
    }

    @Test
    void pendenteViraFuturoSeOInicioAindaNaoChegou() {
        var antesDoDia12 = SEGUNDA_SEGUINTE.atTime(8, 59).atZone(SAO_PAULO).toInstant();
        Indicadores total = somar(consultas.celulas(recorte(null, null), antesDoDia12), c -> true);
        assertEquals(0, total.pendentes());
        assertEquals(2, total.futuros());
    }

    @Test
    void outraFilialNaoAparece() {
        var recorteNorte = new Recorte(norte.unidade().getId(), outubro, null, null);
        assertEquals(Indicadores.de(0, 1, 0, 0, 0), somar(consultas.celulas(recorteNorte, agora()), c -> true));
    }

    @Test
    void clientesComFaltasRecorrentesTrazemContagensETelefone() {
        List<ClienteComFaltas> clientes = consultas.clientesComFaltas(recorte(null, null), agora(), 2, 10);
        assertEquals(1, clientes.size());
        ClienteComFaltas joanaNoCentro = clientes.get(0);
        assertEquals("Joana", joanaNoCentro.nome());
        assertEquals("91988887777", joanaNoCentro.telefone());
        assertEquals(3, joanaNoCentro.faltas());
        assertEquals(1, joanaNoCentro.realizados());
        assertEquals(0, joanaNoCentro.pendentes());
        assertEquals(SEGUNDA_SEGUINTE.atTime(9, 0), joanaNoCentro.ultimaFalta());
    }

    @Test
    void minimoDeFaltasELimiteCortamALista() {
        assertEquals(List.of("Joana", "Carlos"), nomes(consultas.clientesComFaltas(recorte(null, null), agora(), 1, 10)));
        assertEquals(List.of("Joana"), nomes(consultas.clientesComFaltas(recorte(null, null), agora(), 1, 1)));
        assertEquals(List.of(), consultas.clientesComFaltas(recorte(null, null), agora(), 4, 10));
    }

    @Test
    void faltasRecorrentesRespeitamOsFiltros() {
        assertEquals(List.of(), nomes(consultas.clientesComFaltas(recorte(null, centro.bruno().getId()), agora(), 2, 10)));
        assertEquals(List.of("Joana"),
                nomes(consultas.clientesComFaltas(recorte(centro.corte().getId(), centro.ana().getId()), agora(), 2, 10)));
    }

    @Test
    void verificaSeServicoEProfissionalSaoDaFilial() {
        long centroId = centro.unidade().getId();
        assertTrue(consultas.servicoDaFilial(barba.getId(), centroId));
        assertFalse(consultas.servicoDaFilial(norte.corte().getId(), centroId));
        assertTrue(consultas.profissionalDaFilial(centro.bruno().getId(), centroId));
        assertFalse(consultas.profissionalDaFilial(norte.ana().getId(), centroId));
        assertTrue(consultas.fusoDaFilial(centroId).isPresent());
        assertTrue(consultas.fusoDaFilial(-1).isEmpty());
    }

    private List<Celula> celulas(Long servicoId, Long profissionalId) {
        return consultas.celulas(recorte(servicoId, profissionalId), agora());
    }

    private Recorte recorte(Long servicoId, Long profissionalId) {
        return new Recorte(centro.unidade().getId(), outubro, servicoId, profissionalId);
    }

    private static Indicadores somar(List<Celula> celulas, Predicate<Celula> filtro) {
        return celulas.stream().filter(filtro).map(Celula::indicadores).reduce(Indicadores.ZERO, Indicadores::somar);
    }

    private static List<String> nomes(List<ClienteComFaltas> clientes) {
        return clientes.stream().map(ClienteComFaltas::nome).toList();
    }
}
