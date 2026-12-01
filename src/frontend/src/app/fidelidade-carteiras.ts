/**
 * Carteiras e extrato de pontos na tela da equipe: tipos da API, textos dos
 * lançamentos, validade e regras de forma do ajuste manual. Sem Angular.
 */
import { ResultadoDaSimulacao, diferencaComSinal, explicacaoDoResultado, instanteNaHoraLocal,
  pontos } from './fidelidade-apresentacao';

export type TipoDeLancamento = 'CREDITO' | 'DEBITO' | 'ESTORNO' | 'EXPIRACAO';
export type OrigemDoLancamento = 'ATENDIMENTO' | 'AJUSTE' | 'VALIDADE';

export interface CarteiraDePontos {
  estabelecimentoId: number; estabelecimentoNome: string; clienteId: number | null; clienteNome: string | null;
  saldo: number; vencendo: number; proximoVencimento: string | null; atualizadaEm: string | null;
}

export interface ItemDoExtrato {
  id: number; tipo: TipoDeLancamento; origem: OrigemDoLancamento; pontos: number; saldoApos: number;
  ocorridoEm: string; motivo: string | null; venceEm: string | null;
  atendimento: { id: number; servicoNome: string; inicio: string } | null; versao: number | null;
  autorNome: string | null;
}

export interface PaginaDoExtrato {
  carteira: CarteiraDePontos; itens: ItemDoExtrato[]; pagina: number; tamanho: number; total: number;
  totalPaginas: number;
}

export interface PaginaDeCarteiras {
  itens: CarteiraDePontos[]; pagina: number; tamanho: number; total: number; totalPaginas: number;
}

export interface ValidadeDosPontos { dias: number | null; atualizadaEm: string | null; atualizadaPor: string | null; }

export const VALIDADE_MINIMA = 1;
export const VALIDADE_MAXIMA = 1825;
export const PONTOS_MAXIMOS_DO_AJUSTE = 100000;
export const MOTIVO_MINIMO = 3;
export const MOTIVO_MAXIMO = 500;
export const BUSCA_MAXIMA = 120;

const TIPOS: Record<TipoDeLancamento, { texto: string; classe: string }> = {
  CREDITO: { texto: 'Crédito', classe: 'badge-credito' },
  DEBITO: { texto: 'Débito', classe: 'badge-debito' },
  ESTORNO: { texto: 'Estorno', classe: 'badge-estorno' },
  EXPIRACAO: { texto: 'Expiração', classe: 'badge-expiracao' }
};

export function rotuloDoTipo(tipo: TipoDeLancamento): { texto: string; classe: string } {
  return TIPOS[tipo];
}

/** Opções do filtro do extrato, com "todos" primeiro. */
export const FILTROS_DO_EXTRATO: { valor: TipoDeLancamento | ''; texto: string }[] = [
  { valor: '', texto: 'Todos os lançamentos' },
  ...(Object.keys(TIPOS) as TipoDeLancamento[]).map(valor => ({ valor, texto: TIPOS[valor].texto }))
];

/** Pontos do lançamento com sinal: `+20 pontos` ou `−15 pontos`. */
export function pontosDoLancamento(valor: number): string {
  return diferencaComSinal(valor);
}

/** De onde veio o lançamento, numa linha. */
export function descricaoDoLancamento(item: ItemDoExtrato): string {
  if (item.tipo === 'EXPIRACAO') { return 'Pontos vencidos sem uso'; }
  if (item.atendimento) {
    const atendimento = `${item.atendimento.servicoNome} em ${instanteNaHoraLocal(item.atendimento.inicio)}`;
    const regra = item.versao ? ` · regra versão ${item.versao}` : '';
    return item.tipo === 'ESTORNO'
      ? `Estorno: ${atendimento} foi corrigido para falta${regra}`
      : `${atendimento}${regra}`;
  }
  const quem = item.autorNome ? ` por ${item.autorNome}` : '';
  return `Ajuste manual${quem}${item.motivo ? `: ${item.motivo}` : ''}`;
}

/** Quando o lote do crédito vence, se vence. */
export function vencimentoDoLancamento(item: ItemDoExtrato): string | null {
  return item.tipo === 'CREDITO' && item.venceEm ? `Vence em ${instanteNaHoraLocal(item.venceEm)}` : null;
}

export function textoDaValidade(validade: Pick<ValidadeDosPontos, 'dias'>): string {
  if (validade.dias === null) { return 'Os pontos não vencem.'; }
  return validade.dias === 1 ? 'Os pontos vencem 1 dia depois do crédito.'
    : `Os pontos vencem ${validade.dias} dias depois do crédito.`;
}

/** Aviso dos pontos que vencem nos próximos 30 dias, ou nulo. */
export function avisoDeVencimento(carteira: Pick<CarteiraDePontos, 'vencendo' | 'proximoVencimento'>): string | null {
  if (carteira.vencendo <= 0) { return null; }
  const quando = carteira.proximoVencimento ? `; o primeiro lote vence em ${instanteNaHoraLocal(carteira.proximoVencimento)}`
    : '';
  const verbo = carteira.vencendo === 1 ? 'vence' : 'vencem';
  return `${pontos(carteira.vencendo)} ${verbo} nos próximos 30 dias${quando}.`;
}

/** Saldo da carteira; saldo negativo vem de um estorno de pontos já gastos. */
export function textoDoSaldo(saldo: number): string {
  return saldo < 0 ? `${pontos(saldo)} (estorno de pontos já usados)` : pontos(saldo);
}

/** Validade digitada: vazio é "não vence"; senão, dias inteiros entre 1 e 1.825. */
export function validadeDoCampo(texto: string): { dias: number | null } | { erro: string } {
  const limpo = texto.trim();
  if (limpo === '') { return { dias: null }; }
  const dias = /^\d+$/.test(limpo) ? Number(limpo) : NaN;
  if (!Number.isInteger(dias) || dias < VALIDADE_MINIMA || dias > VALIDADE_MAXIMA) {
    return { erro: `Informe de ${VALIDADE_MINIMA} a ${VALIDADE_MAXIMA} dias, ou deixe vazio para os pontos não vencerem.` };
  }
  return { dias };
}

export interface FormularioDeAjuste { tipo: 'CREDITO' | 'DEBITO'; pontos: number | null; motivo: string; }

export function ajusteVazio(): FormularioDeAjuste {
  return { tipo: 'CREDITO', pontos: null, motivo: '' };
}

/** As mesmas regras de forma da API. O débito também não pode passar do saldo conhecido. */
export function errosDoAjuste(formulario: FormularioDeAjuste, saldo: number): string[] {
  const erros: string[] = [];
  const valor = formulario.pontos;
  if (valor === null || !Number.isInteger(valor) || valor < 1 || valor > PONTOS_MAXIMOS_DO_AJUSTE) {
    erros.push(`Pontos: um número inteiro de 1 a ${PONTOS_MAXIMOS_DO_AJUSTE.toLocaleString('pt-BR')}.`);
  } else if (formulario.tipo === 'DEBITO' && valor > saldo) {
    erros.push(`O débito passa do saldo de ${pontos(Math.max(saldo, 0))}.`);
  }
  const motivo = formulario.motivo.trim();
  if (motivo.length < MOTIVO_MINIMO || motivo.length > MOTIVO_MAXIMO) {
    erros.push(`Motivo: de ${MOTIVO_MINIMO} a ${MOTIVO_MAXIMO} caracteres.`);
  }
  return erros;
}

export function pedidoDoAjuste(formulario: FormularioDeAjuste): { tipo: 'CREDITO' | 'DEBITO'; pontos: number; motivo: string } {
  return { tipo: formulario.tipo, pontos: formulario.pontos ?? 0, motivo: formulario.motivo.trim() };
}

/** Confirmação do ajuste lançado, com o saldo novo. */
export function mensagemDoAjuste(lancamento: Pick<ItemDoExtrato, 'pontos' | 'saldoApos'>): string {
  return `Ajuste lançado: ${pontosDoLancamento(lancamento.pontos)}. Saldo agora: ${pontos(lancamento.saldoApos)}.`;
}

export interface ClienteComPontosAVencer {
  clienteId: number; clienteNome: string; telefoneContato: string | null; pontos: number;
  primeiroVencimento: string; saldo: number;
}

export interface PontosAVencer {
  dias: number; ate: string; itens: ClienteComPontosAVencer[]; pagina: number; tamanho: number; total: number;
  totalPaginas: number; pontos: number;
}

/** Prazos oferecidos na lista de pontos a vencer. */
export const PRAZOS_DE_VENCIMENTO = [7, 15, 30, 60, 90];

/** Resumo da lista: `120 pontos de 4 clientes vencem até 30/10/2026`. */
export function resumoDosVencimentos(lista: Pick<PontosAVencer, 'dias' | 'total' | 'pontos'>): string {
  if (lista.total === 0) { return `Nenhum cliente tem pontos vencendo nos próximos ${lista.dias} dias.`; }
  const clientes = lista.total === 1 ? '1 cliente' : `${lista.total.toLocaleString('pt-BR')} clientes`;
  const verbo = lista.pontos === 1 ? 'vence' : 'vencem';
  return `${pontos(lista.pontos)} de ${clientes} ${verbo} nos próximos ${lista.dias} dias.`;
}

/** Telefone brasileiro legível: `(91) 99999-0000`; outros formatos ficam como vieram. */
export function telefoneLegivel(telefone: string | null): string | null {
  if (!telefone) { return null; }
  const digitos = telefone.replace(/\D/g, '');
  if (digitos.length === 11) { return `(${digitos.slice(0, 2)}) ${digitos.slice(2, 7)}-${digitos.slice(7)}`; }
  if (digitos.length === 10) { return `(${digitos.slice(0, 2)}) ${digitos.slice(2, 6)}-${digitos.slice(6)}`; }
  return telefone;
}

/** Uma linha da lista: quanto vence, quando e quanto o cliente tem no total. */
export function linhaDoVencimento(cliente: ClienteComPontosAVencer): string {
  return `${pontos(cliente.pontos)} até ${instanteNaHoraLocal(cliente.primeiroVencimento)} · saldo ${pontos(cliente.saldo)}`;
}

export type SituacaoDosPontos = 'CREDITADO' | 'ESTORNADO' | 'AGUARDANDO' | 'SEM_CREDITO';

export interface PontosDoAtendimentoNaCarteira {
  previstos: Pick<ResultadoDaSimulacao, 'motivo' | 'tetoAplicado' | 'bruto' | 'total' | 'versao'>;
  situacao: SituacaoDosPontos; creditado: number;
  lancamentos: { id: number; tipo: TipoDeLancamento; pontos: number; ocorridoEm: string; versao: number | null }[];
}

/** O que aconteceu com os pontos do atendimento, numa frase para a equipe. */
export function textoDosPontosDoAtendimento(resposta: PontosDoAtendimentoNaCarteira): string {
  const regra = resposta.previstos.versao ? ` pela regra versão ${resposta.previstos.versao}` : '';
  switch (resposta.situacao) {
    case 'CREDITADO':
      return `${pontos(resposta.creditado)} na carteira do cliente${regra}.`;
    case 'ESTORNADO':
      return 'Os pontos foram estornados porque o registro foi corrigido para falta.';
    case 'AGUARDANDO':
      return `${pontos(resposta.previstos.total)} previstos ainda não entraram na carteira; o sistema tenta de novo `
        + 'automaticamente.';
    default:
      return explicacaoDoResultado(resposta.previstos);
  }
}

/** Uma linha por lançamento do atendimento: `Crédito · +20 pontos · 05/10/2026 às 11:00`. */
export function linhasDosLancamentosDoAtendimento(resposta: PontosDoAtendimentoNaCarteira): string[] {
  return resposta.lancamentos.map(lancamento => `${rotuloDoTipo(lancamento.tipo).texto} · `
    + `${pontosDoLancamento(lancamento.pontos)} · ${instanteNaHoraLocal(lancamento.ocorridoEm)}`);
}

/** Endereço do extrato do cliente em CSV, para baixar com a sessão do navegador. */
export function urlDoExtratoCsv(estabelecimentoId: number, clienteId: number): string {
  return `/api/estabelecimentos/${estabelecimentoId}/fidelidade/carteiras/${clienteId}/extrato.csv`;
}

/** Endereço dos lançamentos do período em CSV; datas no formato `aaaa-mm-dd`. */
export function urlDosLancamentosCsv(estabelecimentoId: number, de: string, ate: string): string {
  const params = new URLSearchParams({ de, ate });
  return `/api/estabelecimentos/${estabelecimentoId}/fidelidade/lancamentos.csv?${params}`;
}

/** Texto da paginação: `Página 2 de 5 · 87 lançamentos`. */
export function textoDaPagina(pagina: Pick<PaginaDoExtrato, 'pagina' | 'totalPaginas' | 'total'>,
                              singular: string, plural: string): string {
  if (pagina.total === 0) { return `Nenhum ${singular}`; }
  const quantidade = `${pagina.total.toLocaleString('pt-BR')} ${pagina.total === 1 ? singular : plural}`;
  return pagina.totalPaginas <= 1 ? quantidade : `Página ${pagina.pagina + 1} de ${pagina.totalPaginas} · ${quantidade}`;
}

/** Lançamentos agrupados pelo dia local em que aconteceram, na ordem recebida. */
export function agruparPorDia(itens: ItemDoExtrato[]): { dia: string; itens: ItemDoExtrato[] }[] {
  const grupos: { dia: string; itens: ItemDoExtrato[] }[] = [];
  for (const item of itens) {
    const dia = instanteNaHoraLocal(item.ocorridoEm).split(' às ')[0];
    const ultimo = grupos[grupos.length - 1];
    if (ultimo && ultimo.dia === dia) { ultimo.itens.push(item); } else { grupos.push({ dia, itens: [item] }); }
  }
  return grupos;
}
