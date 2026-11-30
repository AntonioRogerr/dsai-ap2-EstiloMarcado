package br.ufpa.dsai.estilomarcado.relatorio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.*;
import java.util.UUID;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.regressao.CenarioDeAgenda;

/**
 * Fixture do relatorio de comparecimento. As reservas sao feitas pela API em
 * 01/10 e os resultados registrados pela recepcao em 15/10 as 12:00, quando o
 * relatorio e consultado. No Centro (Corte e Barba, com Ana e Bruno):
 *
 * <pre>
 * 05/10 09:00 Ana   Corte Joana  falta
 * 05/10 10:00 Ana   Corte Pedro  realizado
 * 05/10 09:00 Bruno Barba Carlos realizado
 * 05/10 10:00 Bruno Corte Joana  falta
 * 06/10 09:00 Ana   Barba Rita   realizado
 * 06/10 10:00 Ana   Corte Joana  realizado
 * 06/10 09:00 Bruno Corte Carlos falta
 * 06/10 10:00 Bruno Corte Maria  cancelado
 * 12/10 09:00 Ana   Corte Joana  falta
 * 12/10 09:00 Bruno Barba Pedro  pendente (ja comecou, sem registro)
 * 19/10 09:00 Ana   Corte Rita   futuro
 * </pre>
 *
 * No Norte, Joana tem mais uma falta, que nunca pode aparecer no Centro.
 */
abstract class CenarioDeRelatorio extends CenarioDeAgenda {

    static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    static final LocalDate TERCA = SEGUNDA.plusDays(1);
    static final LocalDate SEGUNDA_SEGUINTE = SEGUNDA.plusWeeks(1);
    static final LocalDate SEGUNDA_DEPOIS = SEGUNDA.plusWeeks(2);
    /** Quinta, 15/10/2026, 12:00 em Sao Paulo. */
    static final LocalDateTime CONSULTA = LocalDateTime.of(2026, 10, 15, 12, 0);

    Equipe centro;
    Equipe norte;
    Servico barba;
    Usuario joana;
    Usuario pedro;
    Usuario carlos;
    Usuario rita;
    Usuario maria;
    long pendenteDoPedro;
    long faltaDaJoanaNoDia12;

    void montarFixture() throws Exception {
        centro = equipe("Centro");
        norte = equipe("Norte");
        barba = servico(centro.unidade(), "Barba", 30, 0, centro.ana(), centro.bruno());
        joana = cliente("Joana");
        pedro = cliente("Pedro");
        carlos = cliente("Carlos");
        rita = cliente("Rita");
        maria = cliente("Maria");
        jdbc.update("update usuario set telefone_contato = ? where id = ?", "91988887777", joana.getId());

        long j1 = reserva(joana, centro.corte(), centro.ana(), SEGUNDA.atTime(9, 0));
        long p1 = reserva(pedro, centro.corte(), centro.ana(), SEGUNDA.atTime(10, 0));
        long c1 = reserva(carlos, barba, centro.bruno(), SEGUNDA.atTime(9, 0));
        long j2 = reserva(joana, centro.corte(), centro.bruno(), SEGUNDA.atTime(10, 0));
        long r1 = reserva(rita, barba, centro.ana(), TERCA.atTime(9, 0));
        long j3 = reserva(joana, centro.corte(), centro.ana(), TERCA.atTime(10, 0));
        long c2 = reserva(carlos, centro.corte(), centro.bruno(), TERCA.atTime(9, 0));
        long m1 = reserva(maria, centro.corte(), centro.bruno(), TERCA.atTime(10, 0));
        faltaDaJoanaNoDia12 = reserva(joana, centro.corte(), centro.ana(), SEGUNDA_SEGUINTE.atTime(9, 0));
        pendenteDoPedro = reserva(pedro, barba, centro.bruno(), SEGUNDA_SEGUINTE.atTime(9, 0));
        reserva(rita, centro.corte(), centro.ana(), SEGUNDA_DEPOIS.atTime(9, 0));
        long joanaNoNorte = id(reservar(joana, norte, norte.corte(), norte.ana(), SEGUNDA.atTime(11, 0),
                UUID.randomUUID()).andExpect(status().isCreated()).andReturn());

        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", m1)).andExpect(status().isOk());
        chegarEm(CONSULTA);
        for (long falta : new long[] {j1, j2, c2, faltaDaJoanaNoDia12}) {
            registrar(centro.recepcao(), falta, "NAO_COMPARECEU");
        }
        for (long realizado : new long[] {p1, c1, r1, j3}) {
            registrar(centro.recepcao(), realizado, "REALIZADO");
        }
        registrar(norte.recepcao(), joanaNoNorte, "NAO_COMPARECEU");
    }

    long reserva(Usuario cliente, Servico servico, Profissional profissional, LocalDateTime inicio) throws Exception {
        return id(reservar(cliente, centro, servico, profissional, inicio, UUID.randomUUID())
                .andExpect(status().isCreated()).andReturn());
    }

    void registrar(Usuario quem, long atendimento, String resultado) throws Exception {
        como(quem, post("/api/agendamentos/{id}/comparecimento", atendimento),
                "{\"resultado\":\"" + resultado + "\"}").andExpect(status().isOk());
    }

    void chegarEm(LocalDateTime local) {
        RELOGIO.irPara(local.atZone(SAO_PAULO).toInstant());
    }

    Instant agora() {
        return CONSULTA.atZone(SAO_PAULO).toInstant();
    }
}
