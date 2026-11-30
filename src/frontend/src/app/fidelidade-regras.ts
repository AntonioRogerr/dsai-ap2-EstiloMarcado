/**
 * Regras de tela das versões de regra de fidelidade (`/administracao/fidelidade`).
 * Sem Angular: formulário, validação igual à da API e conversão para a proposta.
 */

export type Situacao = 'PROGRAMADA' | 'VIGENTE' | 'ENCERRADA' | 'CANCELADA';

/** Bônus gravado numa versão: de um serviço (com variação opcional) ou de uma categoria. */
export interface BonusDaVersao {
  servicoId: number | null; servicoNome: string | null; variacaoId: number | null; variacaoNome: string | null;
  categoriaId: number | null; categoriaNome: string | null; pontos: number;
}

export interface VersaoDeRegra {
  numero: number; situacao: Situacao; vigenteDesde: string; vigenteAte: string | null; programaAtivo: boolean;
  pontosPorAtendimento: number; pontosPorFaixa: number; valorDaFaixa: number | null;
  limitePorAtendimento: number | null; bonus: BonusDaVersao[]; motivo: string | null; criadaPor: string;
  criadaEm: string; canceladaPor: string | null; canceladaEm: string | null;
}

/** Corpo aceito por `POST /regras`, pela simulação e pelo impacto. */
export interface PropostaDeRegra {
  vigenteDesde?: string; programaAtivo: boolean; pontosPorAtendimento?: number; pontosPorFaixa?: number;
  valorDaFaixa?: number; limitePorAtendimento?: number;
  bonus?: { servicoId?: number; variacaoId?: number; categoriaId?: number; pontos: number }[]; motivo?: string;
}

export type AlvoDoBonus = 'SERVICO' | 'CATEGORIA';

export interface BonusNoFormulario {
  alvo: AlvoDoBonus; servicoId: number | null; variacaoId: number | null; categoriaId: number | null;
  pontos: number | null;
}

/** Linha nova de bônus no formulário. */
export function bonusVazio(alvo: AlvoDoBonus = 'SERVICO'): BonusNoFormulario {
  return { alvo, servicoId: null, variacaoId: null, categoriaId: null, pontos: null };
}

/** Estado do formulário; `vigenteDesde` no formato do `<input type="datetime-local">`. */
export interface FormularioDeRegra {
  comecarAgora: boolean; vigenteDesde: string; programaAtivo: boolean;
  pontosPorAtendimento: number | null; pontosPorFaixa: number | null; valorDaFaixa: number | null;
  limitePorAtendimento: number | null; bonus: BonusNoFormulario[]; motivo: string;
}

export function formularioVazio(): FormularioDeRegra {
  return { comecarAgora: true, vigenteDesde: '', programaAtivo: true, pontosPorAtendimento: null,
    pontosPorFaixa: null, valorDaFaixa: null, limitePorAtendimento: null, bonus: [], motivo: '' };
}

/** Formulário preenchido com a configuração de uma versão, para partir dela. */
export function formularioDaVersao(versao: VersaoDeRegra): FormularioDeRegra {
  return {
    ...formularioVazio(),
    programaAtivo: versao.programaAtivo,
    pontosPorAtendimento: versao.pontosPorAtendimento || null,
    pontosPorFaixa: versao.pontosPorFaixa || null,
    valorDaFaixa: versao.valorDaFaixa,
    limitePorAtendimento: versao.limitePorAtendimento,
    bonus: versao.bonus.map(b => ({ alvo: b.categoriaId ? 'CATEGORIA' as const : 'SERVICO' as const,
      servicoId: b.servicoId, variacaoId: b.variacaoId, categoriaId: b.categoriaId, pontos: b.pontos }))
  };
}

/** Instante ISO de um valor `AAAA-MM-DDTHH:mm` lido na hora local do navegador, ou null. */
export function instanteLocal(valor: string): string | null {
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(valor)) { return null; }
  const data = new Date(valor);
  return Number.isNaN(data.getTime()) ? null : data.toISOString();
}

/** Campo numérico com valor. */
export const preenchido = (valor: number | null | undefined): valor is number =>
  valor !== null && valor !== undefined && !Number.isNaN(valor);

/** Corpo da proposta: na pausa só vão o início e o motivo; zeros e vazios ficam de fora. */
export function propostaDoFormulario(f: FormularioDeRegra): PropostaDeRegra {
  const proposta: PropostaDeRegra = { programaAtivo: f.programaAtivo };
  const inicio = f.comecarAgora ? null : instanteLocal(f.vigenteDesde);
  if (inicio) { proposta.vigenteDesde = inicio; }
  if (f.motivo.trim()) { proposta.motivo = f.motivo.trim(); }
  if (!f.programaAtivo) { return proposta; }
  if (f.pontosPorAtendimento) { proposta.pontosPorAtendimento = f.pontosPorAtendimento; }
  if (f.pontosPorFaixa) {
    proposta.pontosPorFaixa = f.pontosPorFaixa;
    if (preenchido(f.valorDaFaixa)) { proposta.valorDaFaixa = f.valorDaFaixa; }
  }
  if (preenchido(f.limitePorAtendimento)) { proposta.limitePorAtendimento = f.limitePorAtendimento; }
  if (f.bonus.length) {
    proposta.bonus = f.bonus.map(b => b.alvo === 'CATEGORIA'
      ? { categoriaId: b.categoriaId as number, pontos: b.pontos as number }
      : { servicoId: b.servicoId as number, ...(b.variacaoId ? { variacaoId: b.variacaoId } : {}),
        pontos: b.pontos as number });
  }
  return proposta;
}

export interface OpcaoDoCatalogo { id: number; nome: string; }

/**
 * Serviços ou categorias de todas as filiais para escolher o alvo de um
 * bônus, em ordem alfabética. Com mais de uma filial, o nome leva a filial
 * entre parênteses.
 */
export function opcoesPorFilial(filiais: { nome: string; itens: { id: number; nome: string }[] }[]): OpcaoDoCatalogo[] {
  const variasFiliais = filiais.length > 1;
  return filiais
    .flatMap(f => f.itens.map(s => ({ id: s.id, nome: variasFiliais ? `${s.nome} (${f.nome})` : s.nome })))
    .sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR') || a.id - b.id);
}
