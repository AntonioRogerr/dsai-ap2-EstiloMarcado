package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.fidelidade.LinhaDoTempo.Marco;
import br.ufpa.dsai.estilomarcado.fidelidade.LinhaDoTempo.Situacao;

/** Bordas da vigencia: inicio inclusivo, fim exclusivo, cancelamento e ordem. */
class LinhaDoTempoTest {

    static final Instant OUTUBRO = Instant.parse("2026-10-01T03:00:00Z");
    static final Instant NOVEMBRO = Instant.parse("2026-11-01T03:00:00Z");
    static final Instant DEZEMBRO = Instant.parse("2026-12-01T03:00:00Z");

    static final Marco V1 = new Marco(1, OUTUBRO, false);
    static final Marco V2 = new Marco(2, NOVEMBRO, false);
    static final Marco V3 = new Marco(3, DEZEMBRO, false);

    @Test
    void semVersoesNadaVale() {
        assertTrue(new LinhaDoTempo(List.of()).vigenteEm(NOVEMBRO).isEmpty());
    }

    @Test
    void antesDaPrimeiraVersaoNadaVale() {
        assertTrue(new LinhaDoTempo(List.of(V1, V2)).vigenteEm(OUTUBRO.minusSeconds(1)).isEmpty());
    }

    @Test
    void inicioEInclusivoEFimEExclusivo() {
        LinhaDoTempo linha = new LinhaDoTempo(List.of(V1, V2));
        assertEquals(Optional.of(V1), linha.vigenteEm(OUTUBRO));
        assertEquals(Optional.of(V1), linha.vigenteEm(NOVEMBRO.minusNanos(1)));
        assertEquals(Optional.of(V2), linha.vigenteEm(NOVEMBRO));
        assertEquals(Optional.of(V2), linha.vigenteEm(Instant.parse("2030-01-01T00:00:00Z")));
    }

    @Test
    void aOrdemDaListaNaoImporta() {
        LinhaDoTempo linha = new LinhaDoTempo(List.of(V3, V1, V2));
        assertEquals(Optional.of(V2), linha.vigenteEm(NOVEMBRO.plusSeconds(60)));
        assertEquals(Optional.of(NOVEMBRO), linha.fimDe(V1));
    }

    @Test
    void versaoCanceladaNuncaValeEAAnteriorSeEstende() {
        Marco v2Cancelada = new Marco(2, NOVEMBRO, true);
        LinhaDoTempo linha = new LinhaDoTempo(List.of(V1, v2Cancelada, V3));
        assertEquals(Optional.of(V1), linha.vigenteEm(NOVEMBRO));
        assertEquals(Optional.of(DEZEMBRO), linha.fimDe(V1));
        assertEquals(Optional.empty(), linha.fimDe(v2Cancelada));
        assertEquals(Optional.of(V3), linha.vigenteEm(DEZEMBRO));
    }

    @Test
    void numeroMaiorNaoVenceInicioAnterior() {
        Marco v3QueComecaAntes = new Marco(3, OUTUBRO.plusSeconds(3600), false);
        LinhaDoTempo linha = new LinhaDoTempo(List.of(V1, V2, v3QueComecaAntes));
        assertEquals(Optional.of(v3QueComecaAntes), linha.vigenteEm(OUTUBRO.plusSeconds(7200)));
        assertEquals(Optional.of(V2), linha.vigenteEm(NOVEMBRO));
        assertEquals(Optional.of(NOVEMBRO), linha.fimDe(v3QueComecaAntes));
    }

    @Test
    void ultimaVersaoNaoTemFim() {
        assertEquals(Optional.empty(), new LinhaDoTempo(List.of(V1, V2)).fimDe(V2));
    }

    @Test
    void situacaoDeCadaVersaoNoMeioDeNovembro() {
        Instant agora = Instant.parse("2026-11-15T15:00:00Z");
        Marco cancelada = new Marco(4, DEZEMBRO.plusSeconds(86400), true);
        LinhaDoTempo linha = new LinhaDoTempo(List.of(V1, V2, V3, cancelada));
        assertEquals(Situacao.ENCERRADA, linha.situacao(V1, agora));
        assertEquals(Situacao.VIGENTE, linha.situacao(V2, agora));
        assertEquals(Situacao.PROGRAMADA, linha.situacao(V3, agora));
        assertEquals(Situacao.CANCELADA, linha.situacao(cancelada, agora));
    }

    @Test
    void situacaoNasBordas() {
        LinhaDoTempo linha = new LinhaDoTempo(List.of(V1, V2));
        assertEquals(Situacao.PROGRAMADA, linha.situacao(V2, NOVEMBRO.minusNanos(1)));
        assertEquals(Situacao.VIGENTE, linha.situacao(V2, NOVEMBRO));
        assertEquals(Situacao.VIGENTE, linha.situacao(V1, NOVEMBRO.minusNanos(1)));
        assertEquals(Situacao.ENCERRADA, linha.situacao(V1, NOVEMBRO));
    }

    @Test
    void oMesmoHorarioLocalCaiEmVersoesDiferentesConformeOFuso() {
        // V2 comeca a meia-noite de 01/11 em Sao Paulo (03:00Z). As 23:30 de
        // 31/10 em Manaus (UTC-4) ja sao 00:30 de 01/11 em Sao Paulo; as 21:30
        // em Rio Branco (UTC-5) ainda sao 23:30 de 31/10 em Sao Paulo.
        LocalDateTime local = LocalDateTime.of(2026, 10, 31, 23, 30);
        LinhaDoTempo linha = new LinhaDoTempo(List.of(V1, V2));
        assertEquals(Optional.of(V1), linha.vigenteEm(local.atZone(ZoneId.of("America/Sao_Paulo")).toInstant()));
        assertEquals(Optional.of(V2), linha.vigenteEm(local.atZone(ZoneId.of("America/Manaus")).toInstant()));
        assertEquals(Optional.of(V1), linha.vigenteEm(LocalDateTime.of(2026, 10, 31, 21, 30)
                .atZone(ZoneId.of("America/Rio_Branco")).toInstant()));
    }
}
