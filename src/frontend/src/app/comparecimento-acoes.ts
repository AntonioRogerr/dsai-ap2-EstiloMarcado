/**
 * Regras de tela do registro de comparecimento, descritas em
 * SPEC/2026-11-29-marcacao-de-comparecimento-na-agenda.md.
 *
 * Funções puras: a agenda do profissional, a agenda da recepção e a lista de
 * pendentes decidem do mesmo modo quais ações mostrar, como nomear cada
 * situação e que mensagem exibir quando a API recusa um registro.
 */

export type ResultadoComparecimento = 'REALIZADO' | 'NAO_COMPARECEU';

/** O mínimo de um atendimento que as ações precisam conhecer. */
export interface SituacaoAtendimento {
  status: string;
  pendenteRegistro?: boolean;
  corrigivelAte?: string | null;
}

export interface AcoesDisponiveis {
  /** Compareceu / Faltou: atendimento em aberto cujo início já passou. */
  registrar: boolean;
  /** Corrigir: resultado registrado e prazo de correção ainda aberto. */
  corrigir: boolean;
  /** Resultado gravado, quando houver. */
  resultadoAtual: ResultadoComparecimento | null;
  /** Resultado que a correção gravaria. */
  correcaoPara: ResultadoComparecimento | null;
  /** Há resultado registrado, mas o prazo de correção já passou. */
  prazoEncerrado: boolean;
}

export const LIMITE_TEXTO = 500;
export const MINIMO_MOTIVO = 3;

export function ehResultado(status: string): status is ResultadoComparecimento {
  return status === 'REALIZADO' || status === 'NAO_COMPARECEU';
}

export function outroResultado(resultado: ResultadoComparecimento): ResultadoComparecimento {
  return resultado === 'REALIZADO' ? 'NAO_COMPARECEU' : 'REALIZADO';
}

/**
 * Quais ações de comparecimento a tela oferece para o atendimento. A API
 * revalida tudo; a tela só evita oferecer o que certamente seria recusado.
 * Sem `corrigivelAte` (resposta antiga ou incompleta), a correção não é oferecida.
 */
export function acoesComparecimento(item: SituacaoAtendimento, agora: Date): AcoesDisponiveis {
  const resultadoAtual = ehResultado(item.status) ? item.status : null;
  const registrar = !resultadoAtual && item.pendenteRegistro === true
    && (item.status === 'AGENDADO' || item.status === 'CONFIRMADO');
  if (!resultadoAtual) {
    return { registrar, corrigir: false, resultadoAtual: null, correcaoPara: null, prazoEncerrado: false };
  }
  const limite = item.corrigivelAte ? Date.parse(item.corrigivelAte) : NaN;
  const dentroDoPrazo = !Number.isNaN(limite) && agora.getTime() <= limite;
  return {
    registrar: false,
    corrigir: dentroDoPrazo,
    resultadoAtual,
    correcaoPara: dentroDoPrazo ? outroResultado(resultadoAtual) : null,
    prazoEncerrado: !Number.isNaN(limite) && !dentroDoPrazo
  };
}

/**
 * A lista mostra o bloco de comparecimento para quem precisa de registro ou já
 * tem resultado (para corrigir ou ver o prazo). Reservas futuras e canceladas
 * ficam só com as ações de confirmação, reagendamento e cancelamento.
 */
export function mostraComparecimento(item: SituacaoAtendimento): boolean {
  return ehResultado(item.status) || (item.pendenteRegistro === true && item.status !== 'CANCELADO');
}

const NOMES_STATUS: Record<string, string> = {
  AGENDADO: 'Agendado',
  CONFIRMADO: 'Confirmado',
  CANCELADO: 'Cancelado',
  REALIZADO: 'Realizado',
  NAO_COMPARECEU: 'Não compareceu'
};

/** Nome do status gravado, para chips e listas. */
export function nomeStatus(status: string): string {
  return NOMES_STATUS[status] ?? status;
}

/** Nome da situação: um atendimento passado sem registro aparece como "Aguardando registro". */
export function nomeSituacao(item: SituacaoAtendimento): string {
  return item.pendenteRegistro ? 'Aguardando registro' : nomeStatus(item.status);
}

/** Classe CSS da situação, no padrão `estado-<status>` já usado pelo calendário. */
export function classeSituacao(item: SituacaoAtendimento): string {
  if (item.pendenteRegistro) { return 'estado-pendente'; }
  return `estado-${item.status.toLowerCase().replace(/_/g, '-')}`;
}

/** Rótulo do botão que grava o resultado. */
export function rotuloResultado(resultado: ResultadoComparecimento): string {
  return resultado === 'REALIZADO' ? 'Compareceu' : 'Faltou';
}

/** Mensagem de sucesso depois de gravar ou corrigir. */
export function mensagemSucesso(resultado: ResultadoComparecimento, correcao: boolean): string {
  if (correcao) {
    return `Registro corrigido para ${resultado === 'REALIZADO' ? 'comparecimento' : 'falta'}.`;
  }
  return resultado === 'REALIZADO' ? 'Comparecimento registrado.' : 'Falta registrada.';
}

/** Valida o motivo da correção. Devolve a mensagem de erro, ou `null` se válido. */
export function validarMotivo(motivo: string | null | undefined): string | null {
  const limpo = (motivo ?? '').trim();
  if (limpo.length < MINIMO_MOTIVO) {
    return `Informe o motivo da correção (pelo menos ${MINIMO_MOTIVO} caracteres).`;
  }
  if (limpo.length > LIMITE_TEXTO) {
    return `O motivo pode ter até ${LIMITE_TEXTO} caracteres.`;
  }
  return null;
}

/** Valida a observação opcional do registro. Devolve a mensagem de erro, ou `null`. */
export function validarObservacao(observacao: string | null | undefined): string | null {
  return (observacao ?? '').trim().length > LIMITE_TEXTO
    ? `A observação pode ter até ${LIMITE_TEXTO} caracteres.` : null;
}

/** Texto aparado, ou `undefined` quando vazio, para não mandar observação em branco. */
export function textoOpcional(texto: string | null | undefined): string | undefined {
  const limpo = (texto ?? '').trim();
  return limpo ? limpo : undefined;
}

export interface FalhaComparecimento {
  mensagem: string;
  /** O estado no servidor mudou: a tela deve recarregar a agenda. */
  recarregar: boolean;
}

const FALHAS: Record<string, FalhaComparecimento> = {
  COMPARECIMENTO_JA_REGISTRADO: {
    mensagem: 'Outra pessoa já registrou este atendimento. A agenda foi atualizada.', recarregar: true
  },
  PRAZO_CORRECAO_ENCERRADO: {
    mensagem: 'O prazo para corrigir este registro acabou.', recarregar: true
  },
  AGENDAMENTO_NAO_INICIADO: {
    mensagem: 'O atendimento ainda não começou. Registre depois do horário marcado.', recarregar: false
  },
  AGENDAMENTO_CANCELADO: {
    mensagem: 'Este agendamento foi cancelado e não pode ter comparecimento registrado.', recarregar: true
  },
  COMPARECIMENTO_SEM_MUDANCA: {
    mensagem: 'Este resultado já está registrado.', recarregar: true
  },
  COMPARECIMENTO_NAO_REGISTRADO: {
    mensagem: 'Este atendimento ainda não tem registro para corrigir.', recarregar: true
  }
};

/**
 * Traduz a recusa da API. Aceita o erro do HttpClient (`{ error: { codigo, mensagem } }`)
 * sem depender do Angular. Código desconhecido usa a mensagem da API ou a genérica.
 */
export function falhaComparecimento(erro: unknown): FalhaComparecimento {
  const corpo = (erro as { error?: { codigo?: unknown; mensagem?: unknown } } | null)?.error;
  const codigo = typeof corpo?.codigo === 'string' ? corpo.codigo : '';
  if (FALHAS[codigo]) { return FALHAS[codigo]; }
  const status = (erro as { status?: unknown } | null)?.status;
  if (status === 404) {
    return { mensagem: 'Atendimento não encontrado na sua agenda.', recarregar: true };
  }
  const mensagem = typeof corpo?.mensagem === 'string' && corpo.mensagem
    ? corpo.mensagem : 'Não foi possível registrar o comparecimento. Tente novamente.';
  return { mensagem, recarregar: false };
}

/** "Correção até 07/10 às 10:20", no fuso informado (o da filial). */
export function textoPrazoCorrecao(corrigivelAte: string | null | undefined, fuso: string): string {
  if (!corrigivelAte) { return ''; }
  const instante = new Date(corrigivelAte);
  if (Number.isNaN(instante.getTime())) { return ''; }
  const partes = new Intl.DateTimeFormat('pt-BR', { timeZone: fuso, day: '2-digit', month: '2-digit',
    hour: '2-digit', minute: '2-digit', hour12: false }).formatToParts(instante);
  const valor = (tipo: string) => partes.find(parte => parte.type === tipo)?.value ?? '';
  return `Correção até ${valor('day')}/${valor('month')} às ${valor('hour')}:${valor('minute')}`;
}

/** Campos do registro que a resposta da API traz e que a tela precisa refletir no item. */
export interface RegistroDoAtendimento extends SituacaoAtendimento {
  id: number;
  registradoEm?: string | null;
  observacao?: string | null;
}

/**
 * Copia o resultado devolvido pela API para um item de outra listagem (por
 * exemplo, a agenda do profissional), preservando os demais campos do item.
 */
export function aplicarRegistro<T extends RegistroDoAtendimento>(item: T, resposta: RegistroDoAtendimento): T {
  if (item.id !== resposta.id) { return item; }
  return {
    ...item,
    status: resposta.status,
    pendenteRegistro: resposta.pendenteRegistro ?? false,
    registradoEm: resposta.registradoEm ?? null,
    observacao: resposta.observacao ?? null,
    corrigivelAte: resposta.corrigivelAte ?? null
  };
}

/** Lista com o item de mesmo id atualizado pela resposta da API. */
export function aplicarRegistroNaLista<T extends RegistroDoAtendimento>(itens: readonly T[],
  resposta: RegistroDoAtendimento): T[] {
  return itens.map(item => aplicarRegistro(item, resposta));
}
