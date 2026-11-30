/**
 * Textos da tela de regras de fidelidade: resumo da regra, situação, vigência,
 * linhas da simulação e cartões do impacto. Sem Angular.
 */
import { BonusDaVersao, PropostaDeRegra, Situacao, VersaoDeRegra, instanteLocal } from './fidelidade-regras';

export type TipoDeLinha = 'ATENDIMENTO' | 'VALOR' | 'BONUS_SERVICO' | 'BONUS_VARIACAO' | 'BONUS_CATEGORIA';
export type MotivoDosPontos = 'PONTUADO' | 'SEM_PONTOS' | 'NAO_REALIZADO' | 'SEM_REGRA' | 'PROGRAMA_PAUSADO';

export interface LinhaDosPontos { tipo: TipoDeLinha; quantidade: number; pontos: number; }

export interface ResultadoDaSimulacao {
  proposta: boolean; versao: number | null; instante: string; motivo: MotivoDosPontos; total: number;
  bruto: number; tetoAplicado: boolean; linhas: LinhaDosPontos[];
}

export interface NumerosDoImpacto {
  atendimentos: number; atual: number; proposta: number; diferenca: number; semPontosAtual: number;
  semPontosProposta: number; tetoNaProposta: number;
}

export interface ImpactoDaProposta {
  de: string; ate: string; total: NumerosDoImpacto; porFilial: { nome: string; numeros: NumerosDoImpacto }[];
  porServico: { nome: string; numeros: NumerosDoImpacto }[];
  porDia: { data: string; numeros: NumerosDoImpacto }[];
}

const inteiros = new Intl.NumberFormat('pt-BR');
const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

/** Valor em reais no formato brasileiro, com o espaço comum depois do símbolo. */
export function formatarReais(valor: number): string {
  return reais.format(valor).replace(/ /g, ' ');
}

export function pontos(quantidade: number): string {
  return `${inteiros.format(quantidade)} ${Math.abs(quantidade) === 1 ? 'ponto' : 'pontos'}`;
}

/** Instante da API na hora local do navegador: `01/11/2026 às 00:00`. */
export function instanteNaHoraLocal(iso: string): string {
  const data = new Date(iso);
  if (Number.isNaN(data.getTime())) { return iso; }
  const dois = (n: number) => String(n).padStart(2, '0');
  return `${dois(data.getDate())}/${dois(data.getMonth() + 1)}/${data.getFullYear()} às `
    + `${dois(data.getHours())}:${dois(data.getMinutes())}`;
}

type Configuracao = Pick<VersaoDeRegra, 'programaAtivo' | 'pontosPorAtendimento' | 'pontosPorFaixa'
  | 'valorDaFaixa' | 'limitePorAtendimento' | 'bonus'>;

/** Uma linha que diz o que a regra dá. */
export function resumoDaRegra(regra: Configuracao): string {
  if (!regra.programaAtivo) { return 'Programa pausado: nenhum atendimento ganha pontos.'; }
  const partes: string[] = [];
  if (regra.pontosPorAtendimento > 0) { partes.push(`${pontos(regra.pontosPorAtendimento)} por atendimento`); }
  if (regra.pontosPorFaixa > 0 && regra.valorDaFaixa) {
    partes.push(`${pontos(regra.pontosPorFaixa)} a cada ${formatarReais(regra.valorDaFaixa)}`);
  }
  if (regra.bonus.length > 0) {
    partes.push(regra.bonus.length === 1 ? '1 bônus' : `${regra.bonus.length} bônus`);
  }
  if (regra.limitePorAtendimento) { partes.push(`teto de ${inteiros.format(regra.limitePorAtendimento)} por atendimento`); }
  return partes.join(' · ');
}

export function textoDoBonus(bonus: BonusDaVersao): string {
  const alvo = bonus.categoriaNome ? `Categoria ${bonus.categoriaNome}`
    : bonus.variacaoNome ? `${bonus.servicoNome} — ${bonus.variacaoNome}` : bonus.servicoNome;
  return `${alvo}: +${pontos(bonus.pontos)}`;
}

const SITUACOES: Record<Situacao, { texto: string; classe: string }> = {
  PROGRAMADA: { texto: 'Programada', classe: 'badge-programada' },
  VIGENTE: { texto: 'Em vigor', classe: 'badge-vigente' },
  ENCERRADA: { texto: 'Encerrada', classe: 'badge-encerrada' },
  CANCELADA: { texto: 'Cancelada', classe: 'badge-cancelada' }
};

export function rotuloDaSituacao(situacao: Situacao): { texto: string; classe: string } {
  return SITUACOES[situacao];
}

/** Período de vigência da versão em texto, na hora local. */
export function periodoDeVigencia(versao: VersaoDeRegra): string {
  const inicio = instanteNaHoraLocal(versao.vigenteDesde);
  if (versao.situacao === 'CANCELADA') {
    return `Começaria em ${inicio}; cancelada${versao.canceladaEm ? ` em ${instanteNaHoraLocal(versao.canceladaEm)}` : ''}`;
  }
  if (versao.situacao === 'PROGRAMADA') { return `Começa em ${inicio}`; }
  return versao.vigenteAte ? `De ${inicio} até ${instanteNaHoraLocal(versao.vigenteAte)}` : `Desde ${inicio}`;
}

/** A versão em vigor e a próxima programada, para o resumo do topo. */
export function emVigorEProxima(versoes: VersaoDeRegra[]): { vigente: VersaoDeRegra | null; proxima: VersaoDeRegra | null } {
  const vigente = versoes.find(v => v.situacao === 'VIGENTE') ?? null;
  const programadas = versoes.filter(v => v.situacao === 'PROGRAMADA')
    .sort((a, b) => a.vigenteDesde.localeCompare(b.vigenteDesde));
  return { vigente, proxima: programadas[0] ?? null };
}

export function rotuloDaLinha(linha: LinhaDosPontos): string {
  switch (linha.tipo) {
    case 'ATENDIMENTO': return 'Por atendimento';
    case 'VALOR': return linha.quantidade === 1 ? '1 faixa de valor' : `${inteiros.format(linha.quantidade)} faixas de valor`;
    case 'BONUS_SERVICO': return 'Bônus do serviço';
    case 'BONUS_VARIACAO': return 'Bônus da variação';
    case 'BONUS_CATEGORIA': return 'Bônus da categoria';
  }
}

const MOTIVOS: Record<MotivoDosPontos, string> = {
  PONTUADO: '',
  SEM_PONTOS: 'A regra não dá pontos a esse atendimento.',
  NAO_REALIZADO: 'Só atendimentos realizados ganham pontos.',
  SEM_REGRA: 'Não havia regra em vigor nessa data.',
  PROGRAMA_PAUSADO: 'O programa estava pausado nessa data.'
};

/** Explicação curta do resultado, ou vazio quando houve pontos. */
export function explicacaoDoResultado(resultado: Pick<ResultadoDaSimulacao, 'motivo' | 'tetoAplicado' | 'bruto'>): string {
  if (resultado.motivo === 'PONTUADO' && resultado.tetoAplicado) {
    return `O teto cortou ${pontos(resultado.bruto)} para o limite da regra.`;
  }
  return MOTIVOS[resultado.motivo];
}

export function diferencaComSinal(diferenca: number): string {
  if (diferenca === 0) { return 'sem mudança'; }
  return `${diferenca > 0 ? '+' : '−'}${pontos(Math.abs(diferenca))}`;
}

export interface CartaoDoImpacto { rotulo: string; valor: string; detalhe: string; }

export function cartoesDoImpacto(total: NumerosDoImpacto): CartaoDoImpacto[] {
  const sem = (n: number) => (n === 0 ? 'todos pontuam' : `${inteiros.format(n)} sem pontos`);
  return [
    { rotulo: 'Atendimentos realizados', valor: inteiros.format(total.atendimentos), detalhe: 'no período' },
    { rotulo: 'Pontos hoje', valor: inteiros.format(total.atual), detalhe: sem(total.semPontosAtual) },
    { rotulo: 'Pontos com a proposta', valor: inteiros.format(total.proposta),
      detalhe: total.tetoNaProposta > 0 ? `${sem(total.semPontosProposta)} · ${inteiros.format(total.tetoNaProposta)} no teto`
        : sem(total.semPontosProposta) },
    { rotulo: 'Diferença', valor: diferencaComSinal(total.diferenca),
      detalhe: total.atual > 0 ? `${Math.round((total.diferenca / total.atual) * 100)}% do atual` : 'sem pontos hoje' }
  ];
}

/** Últimos 30 dias até ontem, em datas locais `AAAA-MM-DD`. */
export function periodoPadraoDoImpacto(hoje: Date): { de: string; ate: string } {
  const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  const ate = new Date(hoje.getFullYear(), hoje.getMonth(), hoje.getDate() - 1);
  const de = new Date(ate.getFullYear(), ate.getMonth(), ate.getDate() - 29);
  return { de: iso(de), ate: iso(ate) };
}

/** Mensagem que a API mandou no corpo do erro, ou a mensagem padrão da tela. */
export function mensagemDaApi(erro: unknown, padrao: string): string {
  const corpo = (erro as { error?: { mensagem?: unknown } } | null)?.error;
  return typeof corpo?.mensagem === 'string' && corpo.mensagem.trim() ? corpo.mensagem : padrao;
}

export interface CamposDaSimulacao {
  servicoId: number | null; variacaoId: number | null; preco: number | null; quando: string; usarProposta: boolean;
}

export interface PedidoDeSimulacao {
  servicoId: number; variacaoId?: number; preco: number; instante?: string; proposta?: PropostaDeRegra;
}

/**
 * Corpo da simulação a partir dos campos da tela, ou null sem serviço ou
 * preço válido. Data vazia simula agora; a proposta só vai quando escolhida.
 */
export function pedidoDeSimulacao(campos: CamposDaSimulacao, proposta: PropostaDeRegra | null): PedidoDeSimulacao | null {
  if (!campos.servicoId || campos.preco === null || Number.isNaN(campos.preco) || campos.preco < 0) { return null; }
  const pedido: PedidoDeSimulacao = { servicoId: campos.servicoId, preco: campos.preco };
  if (campos.variacaoId) { pedido.variacaoId = campos.variacaoId; }
  const instante = instanteLocal(campos.quando);
  if (instante) { pedido.instante = instante; }
  if (campos.usarProposta && proposta) {
    const { vigenteDesde, motivo, ...regra } = proposta;
    pedido.proposta = regra;
  }
  return pedido;
}

export interface ComparacaoDeVersoes {
  de: number; para: number;
  campos: { campo: string; antes: number | boolean | null; depois: number | boolean | null }[];
  bonus: { alvo: string; antes: number | null; depois: number | null }[];
}

const NOMES_DOS_CAMPOS: Record<string, string> = {
  programaAtivo: 'Programa', pontosPorAtendimento: 'Pontos por atendimento', pontosPorFaixa: 'Pontos por faixa',
  valorDaFaixa: 'Valor da faixa', limitePorAtendimento: 'Teto por atendimento'
};

function valorDoCampo(campo: string, valor: number | boolean | null): string {
  if (valor === null) { return '—'; }
  if (campo === 'programaAtivo') { return valor ? 'ativo' : 'pausado'; }
  if (campo === 'valorDaFaixa') { return formatarReais(valor as number); }
  return inteiros.format(valor as number);
}

/** Uma linha por mudança, na ordem da API: primeiro os campos, depois os bônus. */
export function linhasDaComparacao(comparacao: ComparacaoDeVersoes): string[] {
  const campos = comparacao.campos.map(m => `${NOMES_DOS_CAMPOS[m.campo] ?? m.campo}: `
    + `${valorDoCampo(m.campo, m.antes)} → ${valorDoCampo(m.campo, m.depois)}`);
  const bonus = comparacao.bonus.map(b => {
    if (b.antes === null) { return `${b.alvo}: bônus incluído, +${pontos(b.depois ?? 0)}`; }
    if (b.depois === null) { return `${b.alvo}: bônus removido (era +${pontos(b.antes)})`; }
    return `${b.alvo}: +${pontos(b.antes)} → +${pontos(b.depois)}`;
  });
  return [...campos, ...bonus];
}

/** Par padrão para comparar: a penúltima e a última versão publicadas. */
export function parPadraoDeComparacao(numeros: number[]): { de: number; para: number } | null {
  const ordenados = [...numeros].sort((a, b) => a - b);
  return ordenados.length < 2 ? null : { de: ordenados[ordenados.length - 2], para: ordenados[ordenados.length - 1] };
}

/**
 * Parcela dos atendimentos de cada dia que pontuam com a proposta, para o
 * gráfico de colunas; dia sem atendimento fica sem valor.
 */
export function pontosDoImpactoPorDia(impacto: ImpactoDaProposta): { rotulo: string; valor: number | null }[] {
  return impacto.porDia.map(dia => ({
    rotulo: `${dia.data.slice(8, 10)}/${dia.data.slice(5, 7)}`,
    valor: dia.numeros.atendimentos > 0
      ? (dia.numeros.atendimentos - dia.numeros.semPontosProposta) / dia.numeros.atendimentos : null
  }));
}

/** Só os dias com atendimento, do mais recente ao mais antigo, para a tabela. */
export function diasComAtendimentos(impacto: ImpactoDaProposta): { data: string; numeros: NumerosDoImpacto }[] {
  return impacto.porDia.filter(dia => dia.numeros.atendimentos > 0).reverse()
    .map(dia => ({ data: `${dia.data.slice(8, 10)}/${dia.data.slice(5, 7)}/${dia.data.slice(0, 4)}`, numeros: dia.numeros }));
}
