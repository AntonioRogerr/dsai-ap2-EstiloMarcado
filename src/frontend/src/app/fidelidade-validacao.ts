/**
 * Validação do formulário de regra de fidelidade, com as mesmas regras de
 * forma da API e mensagens para a tela.
 */
import { BonusNoFormulario, FormularioDeRegra, instanteLocal, preenchido } from './fidelidade-regras';

export const MAXIMO_PONTOS = 10_000;
export const MAXIMO_LIMITE = 100_000;
export const MAXIMO_BONUS = 50;
export const LIMITE_MOTIVO = 500;
export const MAIOR_FAIXA = 100_000;
const UM_ANO_MS = 365 * 24 * 60 * 60 * 1000;

const inteiroEntre = (valor: number, minimo: number, maximo: number) =>
  Number.isInteger(valor) && valor >= minimo && valor <= maximo;

/**
 * As mesmas regras de forma da API, com mensagens para a tela. Lista vazia
 * quando o formulário pode ser enviado.
 */
export function errosDoFormulario(f: FormularioDeRegra, agora: Date): string[] {
  const erros: string[] = [];
  if (!f.comecarAgora) {
    const inicio = instanteLocal(f.vigenteDesde);
    if (!inicio) {
      erros.push('Informe a data e a hora de início.');
    } else if (new Date(inicio).getTime() < agora.getTime() - 60_000) {
      erros.push('O início não pode estar no passado.');
    } else if (new Date(inicio).getTime() > agora.getTime() + UM_ANO_MS) {
      erros.push('O início pode ser no máximo um ano à frente.');
    }
  }
  if (f.motivo.trim().length > LIMITE_MOTIVO) { erros.push(`O motivo tem no máximo ${LIMITE_MOTIVO} caracteres.`); }
  if (!f.programaAtivo) { return erros; }

  const porAtendimento = f.pontosPorAtendimento ?? 0;
  const porFaixa = f.pontosPorFaixa ?? 0;
  if (!inteiroEntre(porAtendimento, 0, MAXIMO_PONTOS)) {
    erros.push(`Pontos por atendimento: um número inteiro de 0 a ${MAXIMO_PONTOS}.`);
  }
  if (!inteiroEntre(porFaixa, 0, MAXIMO_PONTOS)) {
    erros.push(`Pontos por faixa: um número inteiro de 0 a ${MAXIMO_PONTOS}.`);
  }
  if (porFaixa > 0 && !preenchido(f.valorDaFaixa)) {
    erros.push('Informe o valor da faixa para dar pontos por valor gasto.');
  }
  if (preenchido(f.valorDaFaixa) && (f.valorDaFaixa < 0.01 || f.valorDaFaixa > MAIOR_FAIXA
      || Math.round(f.valorDaFaixa * 100) !== f.valorDaFaixa * 100)) {
    erros.push('Valor da faixa: de R$ 0,01 a R$ 100.000,00, com até 2 casas.');
  }
  if (preenchido(f.limitePorAtendimento) && !inteiroEntre(f.limitePorAtendimento, 1, MAXIMO_LIMITE)) {
    erros.push(`Teto por atendimento: um número inteiro de 1 a ${MAXIMO_LIMITE}.`);
  }
  erros.push(...errosDosBonus(f.bonus));
  if (porAtendimento === 0 && porFaixa === 0 && f.bonus.length === 0) {
    erros.push('A regra precisa dar pontos por atendimento, por valor gasto ou por bônus.');
  }
  return erros;
}

function errosDosBonus(bonus: BonusNoFormulario[]): string[] {
  const erros: string[] = [];
  if (bonus.length > MAXIMO_BONUS) { erros.push(`No máximo ${MAXIMO_BONUS} bônus por versão.`); }
  const alvos = new Set<string>();
  bonus.forEach((item, indice) => {
    const posicao = `Bônus ${indice + 1}`;
    const categoria = item.alvo === 'CATEGORIA';
    if (categoria ? !preenchido(item.categoriaId) : !preenchido(item.servicoId)) {
      erros.push(`${posicao}: escolha ${categoria ? 'a categoria' : 'o serviço'}.`);
      return;
    }
    if (!preenchido(item.pontos) || !inteiroEntre(item.pontos, 1, MAXIMO_PONTOS)) {
      erros.push(`${posicao}: pontos de 1 a ${MAXIMO_PONTOS}.`);
    }
    const alvo = categoria ? `c:${item.categoriaId}` : `s:${item.servicoId}:${item.variacaoId ?? ''}`;
    if (alvos.has(alvo)) { erros.push(`${posicao}: o mesmo serviço, variação ou categoria já tem bônus.`); }
    alvos.add(alvo);
  });
  return erros;
}

export const MAXIMO_DIAS_IMPACTO = 92;

/** Período do impacto em datas locais `AAAA-MM-DD`, com a mesma regra da API; null quando válido. */
export function erroDoPeriodoDoImpacto(de: string, ate: string): string | null {
  const data = (valor: string) => (/^\d{4}-\d{2}-\d{2}$/.test(valor) ? new Date(`${valor}T00:00:00Z`) : null);
  const inicio = data(de);
  const fim = data(ate);
  if (!inicio || !fim || Number.isNaN(inicio.getTime()) || Number.isNaN(fim.getTime())
      || inicio.toISOString().slice(0, 10) !== de || fim.toISOString().slice(0, 10) !== ate) {
    return 'Informe datas válidas no período.';
  }
  if (inicio > fim) { return 'O início do período deve ser anterior ou igual ao fim.'; }
  const dias = Math.round((fim.getTime() - inicio.getTime()) / 86_400_000) + 1;
  return dias > MAXIMO_DIAS_IMPACTO ? `O período pode ter no máximo ${MAXIMO_DIAS_IMPACTO} dias.` : null;
}
