/**
 * Painel de pontos do estabelecimento: tipos da API, cartões do movimento,
 * situação de agora e barras dos pontos creditados por dia. Sem Angular.
 */
import { CartaoDoImpacto, diferencaComSinal, pontos } from './fidelidade-apresentacao';

export interface MovimentoDePontos {
  creditados: number; creditadosPorAtendimento: number; creditadosPorAjuste: number; debitados: number;
  estornados: number; expirados: number; liquido: number; lancamentos: number; atendimentosCreditados: number;
}

export interface SituacaoDasCarteiras {
  emCirculacao: number; saldoNegativo: number; carteiras: number; carteirasComSaldo: number; vencendo: number;
  maioresSaldos: { clienteId: number; clienteNome: string; saldo: number }[];
}

export interface PainelDePontos {
  de: string; ate: string; fusoHorario: string; total: MovimentoDePontos;
  porDia: { data: string; movimento: MovimentoDePontos }[]; agora: SituacaoDasCarteiras;
}

const inteiros = new Intl.NumberFormat('pt-BR');

/** `05/10` a partir de `2026-10-05`. */
export function diaCurto(data: string): string {
  return `${data.slice(8, 10)}/${data.slice(5, 7)}`;
}

/** Cartões do movimento do período, na ordem em que os pontos entram e saem. */
export function cartoesDoPainel(total: MovimentoDePontos): CartaoDoImpacto[] {
  const atendimentos = total.atendimentosCreditados === 1 ? '1 atendimento'
    : `${inteiros.format(total.atendimentosCreditados)} atendimentos`;
  return [
    { rotulo: 'Creditados', valor: pontos(total.creditados),
      detalhe: `${pontos(total.creditadosPorAtendimento)} de ${atendimentos} · ${pontos(total.creditadosPorAjuste)} em ajustes` },
    { rotulo: 'Estornados', valor: pontos(total.estornados), detalhe: 'atendimentos corrigidos para falta' },
    { rotulo: 'Expirados', valor: pontos(total.expirados), detalhe: 'venceram sem uso' },
    { rotulo: 'Debitados', valor: pontos(total.debitados), detalhe: 'ajustes de débito' },
    { rotulo: 'Líquido', valor: diferencaComSinal(total.liquido),
      detalhe: total.lancamentos === 1 ? '1 lançamento no período'
        : `${inteiros.format(total.lancamentos)} lançamentos no período` }
  ];
}

/** Frases da situação de agora das carteiras. */
export function linhasDaSituacao(agora: SituacaoDasCarteiras): string[] {
  if (agora.carteiras === 0) { return ['Nenhum cliente tem carteira de pontos ainda.']; }
  const linhas = [
    `${pontos(agora.emCirculacao)} em circulação em ${inteiros.format(agora.carteirasComSaldo)} de `
      + `${inteiros.format(agora.carteiras)} ${agora.carteiras === 1 ? 'carteira' : 'carteiras'}.`
  ];
  if (agora.vencendo > 0) {
    linhas.push(`${pontos(agora.vencendo)} ${agora.vencendo === 1 ? 'vence' : 'vencem'} nos próximos 30 dias.`);
  }
  if (agora.saldoNegativo < 0) {
    linhas.push(`${pontos(Math.abs(agora.saldoNegativo))} em saldo negativo, de estornos de pontos já usados.`);
  }
  return linhas;
}

export interface BarraDoDia { rotulo: string; valor: number; texto: string; largura: number; }

/** Pontos creditados em cada dia, com a largura relativa ao maior dia (0 a 100). */
export function barrasDosCreditos(porDia: PainelDePontos['porDia']): BarraDoDia[] {
  const maior = Math.max(0, ...porDia.map(dia => dia.movimento.creditados));
  return porDia.map(dia => ({
    rotulo: diaCurto(dia.data), valor: dia.movimento.creditados, texto: pontos(dia.movimento.creditados),
    largura: maior > 0 ? Math.round((dia.movimento.creditados / maior) * 100) : 0
  }));
}

/** Só os dias com lançamento, do mais recente ao mais antigo, para a tabela. */
export function diasComMovimento(porDia: PainelDePontos['porDia']): PainelDePontos['porDia'] {
  return porDia.filter(dia => dia.movimento.lancamentos > 0).reverse();
}
