package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;
import java.util.List;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/** Respostas da carteira e do extrato de pontos. */
public final class ExtratoDePontos {

    /** Dias a frente em que a carteira avisa os pontos que vao vencer. */
    public static final int DIAS_DO_AVISO = 30;

    private ExtratoDePontos() {
    }

    /**
     * Situacao da carteira de um cliente num estabelecimento.
     *
     * @param vencendo           pontos que vencem nos proximos {@value #DIAS_DO_AVISO} dias
     * @param proximoVencimento  vencimento mais proximo entre os lotes com pontos, ou nulo
     */
    public record Carteira(Long estabelecimentoId, String estabelecimentoNome, Long clienteId, String clienteNome,
                           long saldo, long vencendo, Instant proximoVencimento, Instant atualizadaEm) {}

    /** Atendimento de um lancamento, com o nome do servico gravado na reserva. */
    public record Atendimento(Long id, String servicoNome, Instant inicio) {}

    /**
     * Um lancamento do extrato.
     *
     * @param pontos    com sinal: credito positivo, os outros negativos
     * @param venceEm   vencimento do lote aberto pelo credito, ou nulo
     * @param versao    numero da versao de regra usada no credito ou estornada
     * @param autorNome quem fez o ajuste; so aparece para a equipe
     */
    public record Item(Long id, Tipo tipo, Origem origem, long pontos, long saldoApos, Instant ocorridoEm,
                       String motivo, Instant venceEm, Atendimento atendimento, Integer versao, String autorNome) {}

    /** Uma pagina do extrato, do lancamento mais novo para o mais antigo. */
    public record Pagina(Carteira carteira, List<Item> itens, int pagina, int tamanho, long total,
                         int totalPaginas) {}

    /** Pagina de carteiras do estabelecimento para a equipe. */
    public record Carteiras(List<Carteira> itens, int pagina, int tamanho, long total, int totalPaginas) {}
}
