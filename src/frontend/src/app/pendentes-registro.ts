import { FalhaComparecimento, ResultadoComparecimento, falhaComparecimento, textoOpcional, validarObservacao }
  from './comparecimento-acoes';
import { Assinavel } from './comparecimento-controle';
import { formatarData } from './data-apresentacao';

/** O mínimo de um pendente que a lista precisa para agrupar e selecionar. */
export interface PendenteResumo {
  id: number;
  inicio: string;
  profissionalId: number;
  profissionalNome?: string;
}

export interface GrupoPendentes<T extends PendenteResumo> {
  profissionalId: number;
  profissionalNome: string;
  itens: T[];
}

export const LIMITE_LOTE = 100;

/**
 * Agrupa os pendentes por profissional, em ordem de horário dentro do grupo.
 * Os grupos seguem o horário do primeiro atendimento de cada profissional.
 */
export function agruparPorProfissional<T extends PendenteResumo>(itens: readonly T[]): GrupoPendentes<T>[] {
  const ordenados = [...itens].sort((a, b) => a.inicio.localeCompare(b.inicio) || a.id - b.id);
  const grupos = new Map<number, GrupoPendentes<T>>();
  for (const item of ordenados) {
    const grupo = grupos.get(item.profissionalId)
      ?? { profissionalId: item.profissionalId,
        profissionalNome: item.profissionalNome || `Profissional #${item.profissionalId}`, itens: [] };
    grupo.itens.push(item);
    grupos.set(item.profissionalId, grupo);
  }
  return [...grupos.values()];
}

/** "3 atendimentos de 05/10/2026 sem registro" ou a frase de tudo registrado. */
export function resumoPendentes(total: number, data: string): string {
  const dia = formatarData(data);
  if (total <= 0) { return `Todos os atendimentos de ${dia} já têm registro.`; }
  return total === 1 ? `1 atendimento de ${dia} sem registro`
    : `${total} atendimentos de ${dia} sem registro`;
}

/** Seleção de pendentes para o registro em lote, sempre restrita aos itens exibidos. */
export class SelecaoPendentes {
  private readonly ids = new Set<number>();

  get total(): number { return this.ids.size; }

  contem(id: number): boolean { return this.ids.has(id); }

  alternar(id: number): void {
    if (this.ids.has(id)) { this.ids.delete(id); } else { this.ids.add(id); }
  }

  /** Marca todos os itens exibidos, ou desmarca todos se já estavam marcados. */
  alternarTodos(itens: readonly PendenteResumo[]): void {
    if (this.todosMarcados(itens)) { this.limpar(); return; }
    itens.forEach(item => this.ids.add(item.id));
  }

  todosMarcados(itens: readonly PendenteResumo[]): boolean {
    return itens.length > 0 && itens.every(item => this.ids.has(item.id));
  }

  /** Depois de recarregar a lista, esquece o que não está mais pendente. */
  manterSo(itens: readonly PendenteResumo[]): void {
    const visiveis = new Set(itens.map(item => item.id));
    [...this.ids].filter(id => !visiveis.has(id)).forEach(id => this.ids.delete(id));
  }

  limpar(): void { this.ids.clear(); }

  /** Ids marcados na ordem dos itens exibidos. */
  selecionados(itens: readonly PendenteResumo[]): number[] {
    return itens.filter(item => this.ids.has(item.id)).map(item => item.id);
  }
}

export interface PedidoLote {
  resultado: ResultadoComparecimento;
  atendimentoIds: number[];
  observacao?: string;
}

/** Monta o pedido de lote ou devolve a mensagem que impede o envio. */
export function pedidoLote(ids: readonly number[], resultado: ResultadoComparecimento,
  observacao: string): PedidoLote | string {
  if (ids.length === 0) { return 'Selecione pelo menos um atendimento.'; }
  if (ids.length > LIMITE_LOTE) { return `Registre no máximo ${LIMITE_LOTE} atendimentos por vez.`; }
  const invalida = validarObservacao(observacao);
  if (invalida) { return invalida; }
  return { resultado, atendimentoIds: [...ids], observacao: textoOpcional(observacao) };
}

/**
 * O lote é tudo ou nada: a API recusa citando o atendimento ("atendimento 12: ...").
 * A mensagem indica qual item travou o lote, com o texto da recusa conhecida.
 */
export function falhaDoLote(erro: unknown): FalhaComparecimento & { atendimentoId: number | null } {
  const falha = falhaComparecimento(erro);
  const texto = (erro as { error?: { mensagem?: unknown } } | null)?.error?.mensagem;
  const achado = typeof texto === 'string' ? /atendimento (\d+)/.exec(texto) : null;
  const atendimentoId = achado ? Number(achado[1]) : null;
  const mensagem = atendimentoId === null ? falha.mensagem
    : `Nada foi registrado. Atendimento #${atendimentoId}: ${falha.mensagem}`;
  return { mensagem, recarregar: falha.recarregar, atendimentoId };
}

/** Mensagem de sucesso do lote. */
export function sucessoDoLote(total: number, resultado: ResultadoComparecimento): string {
  if (resultado === 'REALIZADO') {
    return total === 1 ? '1 comparecimento registrado.' : `${total} comparecimentos registrados.`;
  }
  return total === 1 ? '1 falta registrada.' : `${total} faltas registradas.`;
}

/** Chamada do lote; a `AgendamentoApi` cumpre este contrato. */
export interface PortaLote<T> {
  registrarComparecimentoEmLote(unidadeId: number, resultado: ResultadoComparecimento,
    atendimentoIds: number[], observacao?: string): Assinavel<T[]>;
}

/**
 * Envio do registro em lote: Compareceu envia direto, Faltou pede
 * confirmação e um lote em andamento ignora novos cliques. Depois de
 * qualquer resposta, a lista é recarregada para refletir o servidor.
 */
export class ControleLote<T> {
  enviando = false;
  confirmandoFalta = false;
  observacao = '';
  erro = '';
  sucesso = '';

  constructor(private readonly porta: PortaLote<T>,
              private readonly aoConcluir: (registrados: T[]) => void) { }

  registrar(unidadeId: number, ids: readonly number[], resultado: ResultadoComparecimento): void {
    if (this.enviando) { return; }
    this.erro = '';
    this.sucesso = '';
    if (resultado === 'NAO_COMPARECEU' && !this.confirmandoFalta) {
      if (ids.length === 0) { this.erro = 'Selecione pelo menos um atendimento.'; return; }
      this.confirmandoFalta = true;
      return;
    }
    const pedido = pedidoLote(ids, resultado, this.observacao);
    if (typeof pedido === 'string') { this.erro = pedido; return; }
    this.enviando = true;
    this.porta.registrarComparecimentoEmLote(unidadeId, pedido.resultado, pedido.atendimentoIds,
      pedido.observacao).subscribe({
      next: registrados => {
        this.enviando = false;
        this.confirmandoFalta = false;
        this.observacao = '';
        this.sucesso = sucessoDoLote(registrados.length, resultado);
        this.aoConcluir(registrados);
      },
      error: erro => {
        this.enviando = false;
        this.confirmandoFalta = false;
        const falha = falhaDoLote(erro);
        this.erro = falha.mensagem;
        if (falha.recarregar) { this.aoConcluir([]); }
      }
    });
  }

  cancelarFalta(): void {
    if (!this.enviando) { this.confirmandoFalta = false; }
  }
}

/** Contagem por dia dos pendentes atrasados, como a API devolve. */
export interface Atrasados {
  ate: string;
  total: number;
  dias: readonly { data: string; total: number }[];
}

export interface OpcaoDia {
  data: string;
  rotulo: string;
  total: number;
}

/**
 * Dias que a equipe pode escolher: ontem sempre primeiro (mesmo sem
 * pendentes) e depois os dias atrasados que têm pendentes, do mais recente.
 */
export function opcoesDeDia(atrasados: Atrasados): OpcaoDia[] {
  const ontem = atrasados.dias.find(dia => dia.data === atrasados.ate)?.total ?? 0;
  const opcoes: OpcaoDia[] = [{ data: atrasados.ate, rotulo: `Ontem (${ontem})`, total: ontem }];
  for (const dia of atrasados.dias) {
    if (dia.data === atrasados.ate || dia.total <= 0) { continue; }
    opcoes.push({ data: dia.data, rotulo: `${formatarData(dia.data).slice(0, 5)} (${dia.total})`, total: dia.total });
  }
  return opcoes;
}

/**
 * Dia que o bloco abre: o escolhido antes, se ainda tem pendentes; senão
 * ontem, se tem; senão o dia mais recente com pendentes; senão ontem.
 */
export function diaInicial(atrasados: Atrasados, escolhido?: string | null): string {
  const comPendentes = opcoesDeDia(atrasados).filter(opcao => opcao.total > 0);
  if (escolhido && comPendentes.some(opcao => opcao.data === escolhido)) { return escolhido; }
  return comPendentes[0]?.data ?? atrasados.ate;
}

/** Aviso dos pendentes de antes de ontem; vazio quando não há. */
export function avisoAtrasados(atrasados: Atrasados): string {
  const antes = atrasados.dias.filter(dia => dia.data !== atrasados.ate)
    .reduce((soma, dia) => soma + dia.total, 0);
  if (antes <= 0) { return ''; }
  return antes === 1 ? 'Há 1 atendimento de dias anteriores sem registro.'
    : `Há ${antes} atendimentos de dias anteriores sem registro.`;
}
