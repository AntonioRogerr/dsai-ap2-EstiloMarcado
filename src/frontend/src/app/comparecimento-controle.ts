import {
  AcoesDisponiveis, ResultadoComparecimento, SituacaoAtendimento, acoesComparecimento, falhaComparecimento,
  mensagemSucesso, textoOpcional, validarMotivo, validarObservacao
} from './comparecimento-acoes';

/** O que o HttpClient devolve, sem depender do rxjs: algo em que dá para se inscrever. */
export interface Assinavel<T> {
  subscribe(observador: { next: (valor: T) => void; error: (erro: unknown) => void }): unknown;
}

/** Chamadas de que as ações precisam; a `AgendamentoApi` cumpre este contrato. */
export interface PortaComparecimento<T> {
  registrarComparecimento(id: number, resultado: ResultadoComparecimento, observacao?: string): Assinavel<T>;
  corrigirComparecimento(id: number, resultado: ResultadoComparecimento, motivo: string): Assinavel<T>;
}

export type EtapaComparecimento = 'ocioso' | 'confirmando-falta' | 'corrigindo' | 'enviando';

/** Resultado de uma ação: o item atualizado pela API ou o aviso de que a agenda mudou. */
export interface Desfecho<T> {
  atualizado?: T;
  recarregar: boolean;
}

type ItemComparecimento = SituacaoAtendimento & { id: number };

/**
 * Estado das ações de comparecimento de um atendimento: Compareceu envia
 * direto, Faltou pede confirmação e Corrigir exige motivo válido. Enquanto um
 * pedido está em andamento, qualquer outro clique é ignorado.
 */
export class ControleComparecimento<T extends ItemComparecimento> {
  etapa: EtapaComparecimento = 'ocioso';
  observacao = '';
  motivo = '';
  erro = '';
  sucesso = '';
  private etapaAnterior: EtapaComparecimento = 'ocioso';

  constructor(
    private readonly porta: PortaComparecimento<T>,
    private readonly aoConcluir: (desfecho: Desfecho<T>) => void,
    private readonly agora: () => Date = () => new Date()
  ) { }

  get enviando(): boolean { return this.etapa === 'enviando'; }

  acoes(item: ItemComparecimento): AcoesDisponiveis {
    return acoesComparecimento(item, this.agora());
  }

  /** Erro do motivo enquanto a pessoa digita; `null` quando já pode enviar. */
  get erroMotivo(): string | null { return validarMotivo(this.motivo); }

  compareceu(item: ItemComparecimento): void {
    if (this.enviando || !this.acoes(item).registrar) { return; }
    this.enviarRegistro(item, 'REALIZADO');
  }

  pedirFalta(item: ItemComparecimento): void {
    if (this.enviando || !this.acoes(item).registrar) { return; }
    this.limparMensagens();
    this.etapa = 'confirmando-falta';
  }

  confirmarFalta(item: ItemComparecimento): void {
    if (this.etapa !== 'confirmando-falta') { return; }
    this.enviarRegistro(item, 'NAO_COMPARECEU');
  }

  abrirCorrecao(item: ItemComparecimento): void {
    if (this.enviando || !this.acoes(item).corrigir) { return; }
    this.limparMensagens();
    this.motivo = '';
    this.etapa = 'corrigindo';
  }

  enviarCorrecao(item: ItemComparecimento): void {
    if (this.etapa !== 'corrigindo') { return; }
    const para = this.acoes(item).correcaoPara;
    if (!para) {
      this.etapa = 'ocioso';
      this.erro = 'O prazo para corrigir este registro acabou.';
      this.aoConcluir({ recarregar: true });
      return;
    }
    const invalido = validarMotivo(this.motivo);
    if (invalido) { this.erro = invalido; return; }
    this.enviar(this.porta.corrigirComparecimento(item.id, para, this.motivo.trim()), para, true);
  }

  /** Fecha a confirmação ou a correção sem enviar nada. */
  cancelar(): void {
    if (this.enviando) { return; }
    this.etapa = 'ocioso';
    this.erro = '';
  }

  private enviarRegistro(item: ItemComparecimento, resultado: ResultadoComparecimento): void {
    const invalida = validarObservacao(this.observacao);
    if (invalida) { this.erro = invalida; return; }
    this.enviar(this.porta.registrarComparecimento(item.id, resultado, textoOpcional(this.observacao)),
      resultado, false);
  }

  private enviar(pedido: Assinavel<T>, resultado: ResultadoComparecimento, correcao: boolean): void {
    this.limparMensagens();
    this.etapaAnterior = this.etapa;
    this.etapa = 'enviando';
    pedido.subscribe({
      next: atualizado => {
        this.etapa = 'ocioso';
        this.observacao = '';
        this.motivo = '';
        this.sucesso = mensagemSucesso(resultado, correcao);
        this.aoConcluir({ atualizado, recarregar: false });
      },
      error: erro => {
        const falha = falhaComparecimento(erro);
        this.erro = falha.mensagem;
        this.etapa = falha.recarregar ? 'ocioso' : this.etapaAnterior;
        if (falha.recarregar) { this.aoConcluir({ recarregar: true }); }
      }
    });
  }

  private limparMensagens(): void {
    this.erro = '';
    this.sucesso = '';
  }
}
