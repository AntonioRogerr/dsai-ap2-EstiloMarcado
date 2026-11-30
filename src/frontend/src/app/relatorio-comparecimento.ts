/**
 * Regras de tela do relatório de comparecimento (`/equipe/relatorios/comparecimento`).
 * Sem Angular: filtros da URL, atalhos de período, taxas e ordenação.
 */

export type Agrupamento = 'DIA' | 'SEMANA' | 'MES';
export type VisaoCsv = 'PROFISSIONAL' | 'SERVICO' | 'CATEGORIA' | 'PERIODO' | 'DIA_DA_SEMANA' | 'HORARIO' | 'FALTAS_RECORRENTES'
  | 'RETORNO';
export type Ordenacao = 'nome' | 'faltas';

/** Contagens e taxas de uma linha; as taxas são frações de 0 a 1 ou nulas sem registro. */
export interface IndicadoresRelatorio {
  realizados: number;
  faltas: number;
  pendentes: number;
  futuros: number;
  cancelados: number;
  taxaComparecimento: number | null;
  taxaFaltas: number | null;
  coberturaRegistro: number | null;
}

export interface LinhaRelatorio { id: number; nome: string; indicadores: IndicadoresRelatorio; }
export interface LinhaPeriodo { inicio: string; fim: string; indicadores: IndicadoresRelatorio; }

export interface RelatorioComparecimento {
  geradoEm: string; unidadeId: number; fusoHorario: string; de: string; ate: string;
  agrupamento: Agrupamento; servicoId: number | null; profissionalId: number | null;
  total: IndicadoresRelatorio; porProfissional: LinhaRelatorio[]; porServico: LinhaRelatorio[];
  porPeriodo: LinhaPeriodo[]; porDiaDaSemana: LinhaRelatorio[]; porHorario: LinhaRelatorio[];
  periodoAnterior: PeriodoAnterior; categoriaId: number | null; porCategoria: LinhaRelatorio[];
  categorias: { id: number; nome: string }[];
}

/** Mesmo recorte no período anterior de mesmo tamanho. */
export interface PeriodoAnterior {
  de: string; ate: string; total: IndicadoresRelatorio; porProfissional: LinhaRelatorio[];
  porServico: LinhaRelatorio[]; porCategoria: LinhaRelatorio[];
}

/** O que os clientes fizeram depois da última falta do período. */
export interface RetornoDepoisDaFalta {
  clientes: number; voltaram: number; reagendaram: number; semRetorno: number; taxaRetorno: number | null;
}

export interface Retorno {
  de: string; ate: string; total: RetornoDepoisDaFalta;
  porProfissional: { id: number; nome: string; retorno: RetornoDepoisDaFalta }[];
}

export interface FaltaDoCliente {
  atendimentoId: number; inicio: string; servico: string; profissional: string; registradoEm: string;
  observacao: string | null;
}

export interface FaltasDoCliente { clienteId: number; nome: string; de: string; ate: string; faltas: FaltaDoCliente[]; }

export interface ClienteFaltoso {
  clienteId: number; nome: string; telefone: string | null; faltas: number; realizados: number;
  pendentes: number; taxaFaltas: number | null; ultimaFalta: string;
}

export interface FaltasRecorrentes {
  de: string; ate: string; minimoFaltas: number; limitado: boolean; clientes: ClienteFaltoso[];
}

export interface FiltrosRelatorio {
  de: string;
  ate: string;
  agrupamento: Agrupamento;
  servicoId: number | null;
  profissionalId: number | null;
  categoriaId: number | null;
  minimoFaltas: number;
}

export const MAXIMO_DIAS = 366;
export const MINIMO_FALTAS_PADRAO = 2;
export const MINIMO_FALTAS_MAXIMO = 20;
/** Abaixo disso, a taxa ainda pode mudar muito com os pendentes. */
export const COBERTURA_CONFIAVEL = 0.8;

const DIA_MS = 24 * 60 * 60 * 1000;
const DATA_ISO = /^\d{4}-\d{2}-\d{2}$/;
const AGRUPAMENTOS: Agrupamento[] = ['DIA', 'SEMANA', 'MES'];
const MESES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro',
  'outubro', 'novembro', 'dezembro'];

/** Data local do navegador em AAAA-MM-DD. */
export function dataIso(data: Date): string {
  const mes = String(data.getMonth() + 1).padStart(2, '0');
  const dia = String(data.getDate()).padStart(2, '0');
  return `${data.getFullYear()}-${mes}-${dia}`;
}

/** Converte AAAA-MM-DD em dias desde a época, sem passar pelo fuso. */
function diaAbsoluto(iso: string): number {
  const [ano, mes, dia] = iso.split('-').map(Number);
  return Date.UTC(ano, mes - 1, dia) / DIA_MS;
}

function dataValida(iso: string): boolean {
  if (!DATA_ISO.test(iso)) { return false; }
  const [ano, mes, dia] = iso.split('-').map(Number);
  const data = new Date(Date.UTC(ano, mes - 1, dia));
  return data.getUTCFullYear() === ano && data.getUTCMonth() === mes - 1 && data.getUTCDate() === dia;
}

/** Mensagem do problema do período, ou nula se a API pode ser chamada. */
export function validarPeriodo(de: string, ate: string): string | null {
  if (!de || !ate) { return 'Informe o início e o fim do período.'; }
  if (!dataValida(de) || !dataValida(ate)) { return 'Use datas válidas no período.'; }
  const dias = diaAbsoluto(ate) - diaAbsoluto(de) + 1;
  if (dias < 1) { return 'O início do período deve ser anterior ou igual ao fim.'; }
  if (dias > MAXIMO_DIAS) { return `O período pode ter no máximo ${MAXIMO_DIAS} dias.`; }
  return null;
}

export interface AtalhoPeriodo { chave: string; rotulo: string; de: string; ate: string; }

/** Atalhos de período a partir de hoje, no fuso do navegador. */
export function atalhosDePeriodo(hoje: Date): AtalhoPeriodo[] {
  const ano = hoje.getFullYear();
  const mes = hoje.getMonth();
  const menosDias = (dias: number) => dataIso(new Date(ano, mes, hoje.getDate() - dias));
  return [
    { chave: '7', rotulo: 'Últimos 7 dias', de: menosDias(6), ate: dataIso(hoje) },
    { chave: '30', rotulo: 'Últimos 30 dias', de: menosDias(29), ate: dataIso(hoje) },
    { chave: 'mes', rotulo: 'Este mês', de: dataIso(new Date(ano, mes, 1)), ate: dataIso(hoje) },
    { chave: 'anterior', rotulo: 'Mês passado', de: dataIso(new Date(ano, mes - 1, 1)),
      ate: dataIso(new Date(ano, mes, 0)) }
  ];
}

function inteiroPositivo(valor: string | null | undefined): number | null {
  if (!valor || !/^\d+$/.test(valor)) { return null; }
  const numero = Number(valor);
  return numero > 0 ? numero : null;
}

/** Filtros a partir da URL; o que faltar ou vier inválido usa os últimos 30 dias e o padrão. */
export function filtrosDaUrl(parametros: Record<string, string | null | undefined>, hoje: Date): FiltrosRelatorio {
  const padrao = atalhosDePeriodo(hoje)[1];
  const de = parametros['de'] ?? '';
  const ate = parametros['ate'] ?? '';
  const periodoValido = validarPeriodo(de, ate) === null;
  const agrupamento = (parametros['agrupamento'] ?? '').toUpperCase() as Agrupamento;
  const minimo = inteiroPositivo(parametros['minimoFaltas']);
  return {
    de: periodoValido ? de : padrao.de,
    ate: periodoValido ? ate : padrao.ate,
    agrupamento: AGRUPAMENTOS.includes(agrupamento) ? agrupamento : 'DIA',
    servicoId: inteiroPositivo(parametros['servicoId']),
    profissionalId: inteiroPositivo(parametros['profissionalId']),
    categoriaId: inteiroPositivo(parametros['categoriaId']),
    minimoFaltas: minimo !== null && minimo >= MINIMO_FALTAS_PADRAO && minimo <= MINIMO_FALTAS_MAXIMO
      ? minimo : MINIMO_FALTAS_PADRAO
  };
}

/** Parâmetros de consulta (URL da tela e da API), omitindo o que está no padrão. */
export function parametrosDosFiltros(filtros: FiltrosRelatorio): Record<string, string> {
  const parametros: Record<string, string> = { de: filtros.de, ate: filtros.ate };
  if (filtros.agrupamento !== 'DIA') { parametros['agrupamento'] = filtros.agrupamento; }
  if (filtros.servicoId) { parametros['servicoId'] = String(filtros.servicoId); }
  if (filtros.profissionalId) { parametros['profissionalId'] = String(filtros.profissionalId); }
  if (filtros.categoriaId) { parametros['categoriaId'] = String(filtros.categoriaId); }
  if (filtros.minimoFaltas !== MINIMO_FALTAS_PADRAO) { parametros['minimoFaltas'] = String(filtros.minimoFaltas); }
  return parametros;
}

/** Fração em percentual com uma casa e vírgula ("87,5%"); sem registro, um traço. */
export function formatarTaxa(fracao: number | null | undefined): string {
  if (fracao === null || fracao === undefined) { return '—'; }
  return `${(Math.round(fracao * 1000) / 10).toFixed(1).replace('.', ',')}%`;
}

/** Aviso quando muitos atendimentos que já começaram ainda estão sem registro. */
export function avisoCobertura(total: IndicadoresRelatorio): string | null {
  if (total.pendentes === 0 || total.coberturaRegistro === null) { return null; }
  if (total.coberturaRegistro >= COBERTURA_CONFIAVEL) { return null; }
  const atendimentos = total.pendentes === 1 ? '1 atendimento aguarda' : `${total.pendentes} atendimentos aguardam`;
  return `${atendimentos} registro de comparecimento. Registre os pendentes antes de tirar conclusões.`;
}

export interface CartaoTotal { chave: string; titulo: string; valor: string; variacao?: Variacao | null; }

/** Cartões do total; as taxas ganham a variação quando há o total do período anterior. */
export function cartoesDoTotal(total: IndicadoresRelatorio, anterior?: IndicadoresRelatorio): CartaoTotal[] {
  return [
    { chave: 'comparecimento', titulo: 'Comparecimento', valor: formatarTaxa(total.taxaComparecimento),
      variacao: rotuloVariacao(total.taxaComparecimento, anterior?.taxaComparecimento, true) },
    { chave: 'faltas', titulo: 'Faltas', valor: formatarTaxa(total.taxaFaltas),
      variacao: rotuloVariacao(total.taxaFaltas, anterior?.taxaFaltas, false) },
    { chave: 'realizados', titulo: 'Realizados', valor: String(total.realizados) },
    { chave: 'faltas-qtd', titulo: 'Faltas registradas', valor: String(total.faltas) },
    { chave: 'pendentes', titulo: 'Aguardando registro', valor: String(total.pendentes) },
    { chave: 'cobertura', titulo: 'Cobertura do registro', valor: formatarTaxa(total.coberturaRegistro) }
  ];
}

/** Cartões do retorno; sem clientes que faltaram, a tela mostra só a frase de vazio. */
export function cartoesDoRetorno(total: RetornoDepoisDaFalta): CartaoTotal[] {
  return [
    { chave: 'taxa', titulo: 'Taxa de retorno', valor: formatarTaxa(total.taxaRetorno) },
    { chave: 'clientes', titulo: 'Clientes que faltaram', valor: String(total.clientes) },
    { chave: 'voltaram', titulo: 'Voltaram', valor: String(total.voltaram) },
    { chave: 'reagendaram', titulo: 'Reagendaram', valor: String(total.reagendaram) },
    { chave: 'sem-retorno', titulo: 'Sem retorno', valor: String(total.semRetorno) }
  ];
}

/** Frase curta do retorno: "2 de 5 clientes voltaram depois de faltar." */
export function resumoRetorno(total: RetornoDepoisDaFalta): string {
  if (total.clientes === 0) { return 'Nenhum cliente faltou no período.'; }
  const clientes = total.clientes === 1 ? 'cliente voltou' : 'clientes voltaram';
  return `${total.voltaram} de ${total.clientes} ${clientes} depois de faltar.`;
}

/** Sem nenhum atendimento no período, a tela mostra o estado vazio. */
export function relatorioVazio(relatorio: RelatorioComparecimento): boolean {
  const t = relatorio.total;
  return t.realizados + t.faltas + t.pendentes + t.futuros + t.cancelados === 0;
}

const portugues = new Intl.Collator('pt-BR', { sensitivity: 'base' });

/**
 * Por nome, ou pela taxa de faltas (maior primeiro; linhas sem registro por
 * último), desempatando pelo número de faltas e depois pelo nome.
 */
export function ordenarLinhas(linhas: LinhaRelatorio[], ordem: Ordenacao): LinhaRelatorio[] {
  const porNome = (a: LinhaRelatorio, b: LinhaRelatorio) => portugues.compare(a.nome, b.nome) || a.id - b.id;
  if (ordem === 'nome') { return [...linhas].sort(porNome); }
  return [...linhas].sort((a, b) => {
    const ta = a.indicadores.taxaFaltas;
    const tb = b.indicadores.taxaFaltas;
    if (ta === null || tb === null) {
      if (ta !== tb) { return ta === null ? 1 : -1; }
    } else if (ta !== tb) {
      return tb - ta;
    }
    return b.indicadores.faltas - a.indicadores.faltas || porNome(a, b);
  });
}

function diaMes(iso: string): string {
  return `${iso.slice(8, 10)}/${iso.slice(5, 7)}`;
}

/** Rótulo da faixa: "05/10", "05/10 a 11/10" ou "outubro de 2026" quando o mês está inteiro. */
export function rotuloFaixa(linha: LinhaPeriodo, agrupamento: Agrupamento): string {
  if (linha.inicio === linha.fim) { return diaMes(linha.inicio); }
  if (agrupamento === 'MES') {
    const [ano, mes] = linha.inicio.split('-').map(Number);
    const ultimoDia = new Date(Date.UTC(ano, mes, 0)).getUTCDate();
    if (linha.inicio.endsWith('-01') && Number(linha.fim.slice(8, 10)) === ultimoDia) {
      return `${MESES[mes - 1]} de ${ano}`;
    }
  }
  return `${diaMes(linha.inicio)} a ${diaMes(linha.fim)}`;
}

/** Linhas com menos registros que isso não entram no momento crítico: é ruído. */
export const MINIMO_REGISTROS_MOMENTO = 3;

/**
 * Linha com a maior taxa de faltas entre as que têm registros suficientes.
 * Empate: mais faltas, depois a primeira da lista. Nula se nenhuma for elegível.
 */
export function momentoCritico(linhas: LinhaRelatorio[], minimo = MINIMO_REGISTROS_MOMENTO): LinhaRelatorio | null {
  let escolhida: LinhaRelatorio | null = null;
  for (const linha of linhas) {
    const { realizados, faltas, taxaFaltas } = linha.indicadores;
    if (realizados + faltas < minimo || taxaFaltas === null || faltas === 0) { continue; }
    const atual = escolhida?.indicadores;
    if (!atual || taxaFaltas > (atual.taxaFaltas ?? 0)
      || (taxaFaltas === atual.taxaFaltas && faltas > atual.faltas)) {
      escolhida = linha;
    }
  }
  return escolhida;
}

/** Frase do destaque: "Mais faltas na segunda (60,0%) e às 09h (60,0%)." */
export function textoMomentoCritico(dia: LinhaRelatorio | null, horario: LinhaRelatorio | null): string | null {
  const partes: string[] = [];
  if (dia) { partes.push(`na ${dia.nome.toLowerCase()} (${formatarTaxa(dia.indicadores.taxaFaltas)})`); }
  if (horario) { partes.push(`às ${horario.nome} (${formatarTaxa(horario.indicadores.taxaFaltas)})`); }
  if (partes.length === 0) { return null; }
  return `Mais faltas ${partes.join(' e ')}.`;
}

export type Tendencia = 'melhorou' | 'piorou' | 'estavel';
export interface Variacao { texto: string; tendencia: Tendencia; descricao: string; }

/** Diferença entre duas taxas em pontos percentuais, com uma casa; nula se faltar uma delas. */
export function variacaoPp(atual: number | null | undefined, anterior: number | null | undefined): number | null {
  if (atual === null || atual === undefined || anterior === null || anterior === undefined) { return null; }
  return Math.round((atual - anterior) * 1000) / 10;
}

/**
 * Variação para a tela. Na taxa de comparecimento, subir é bom; na de faltas,
 * subir é ruim. A tendência vai em texto, não só no sinal ou na cor.
 */
export function rotuloVariacao(atual: number | null | undefined, anterior: number | null | undefined,
  subirEhBom: boolean): Variacao | null {
  const pp = variacaoPp(atual, anterior);
  if (pp === null) { return null; }
  const numero = Math.abs(pp).toFixed(1).replace('.', ',');
  if (pp === 0) { return { texto: '0,0 p.p.', tendencia: 'estavel', descricao: 'estável' }; }
  const tendencia: Tendencia = (pp > 0) === subirEhBom ? 'melhorou' : 'piorou';
  return { texto: `${pp > 0 ? '+' : '−'}${numero} p.p.`, tendencia, descricao: tendencia };
}

/** Variação da taxa de faltas de uma linha em relação à mesma linha (mesmo id) do período anterior. */
export function variacaoDaLinha(linha: LinhaRelatorio, anteriores: LinhaRelatorio[] | undefined): Variacao | null {
  const anterior = anteriores?.find(outra => outra.id === linha.id);
  return anterior ? rotuloVariacao(linha.indicadores.taxaFaltas, anterior.indicadores.taxaFaltas, false) : null;
}

/** "Comparado a 05/10/2026 a 11/10/2026". */
export function rotuloPeriodoAnterior(anterior: PeriodoAnterior): string {
  const data = (iso: string) => `${iso.slice(8, 10)}/${iso.slice(5, 7)}/${iso.slice(0, 4)}`;
  return `Comparado a ${data(anterior.de)} a ${data(anterior.ate)}`;
}

/** Pontos do gráfico de comparecimento ao longo do período, com o rótulo de cada faixa. */
export function pontosDoPeriodo(relatorio: RelatorioComparecimento): { rotulo: string; valor: number | null }[] {
  return relatorio.porPeriodo.map(f => ({
    rotulo: rotuloFaixa(f, relatorio.agrupamento), valor: f.indicadores.taxaComparecimento
  }));
}

/** Pontos do gráfico de faltas por dia da semana, com o nome curto do dia ("Seg"). */
export function pontosDosDias(relatorio: RelatorioComparecimento): { rotulo: string; valor: number | null }[] {
  return relatorio.porDiaDaSemana.map(d => ({ rotulo: d.nome.slice(0, 3), valor: d.indicadores.taxaFaltas }));
}

/** "12/10/2026 às 09:00", a partir da data e hora local da falta. */
export function rotuloUltimaFalta(dataHora: string): string {
  const [data, hora] = dataHora.split('T');
  if (!data || !hora) { return dataHora; }
  return `${data.slice(8, 10)}/${data.slice(5, 7)}/${data.slice(0, 4)} às ${hora.slice(0, 5)}`;
}

/** Nome do arquivo igual ao do backend; usado quando o cabeçalho não traz o nome. */
export function nomeArquivoCsv(visao: VisaoCsv, de: string, ate: string): string {
  return `comparecimento-${visao.toLowerCase().replaceAll('_', '-')}-${de}-a-${ate}.csv`;
}

/** Extrai o nome do arquivo do `Content-Disposition`, com o nome padrão como reserva. */
export function nomeDoAnexo(cabecalho: string | null, reserva: string): string {
  const nome = cabecalho?.match(/filename="?([^";]+)"?/i)?.[1]?.trim();
  return nome && /^[\w.-]+$/.test(nome) ? nome : reserva;
}

/** Arquivo CSV baixado da API, pronto para ser salvo pelo navegador. */
export interface ArquivoCsv { nome: string; conteudo: Blob; }

/** Entrega o arquivo ao navegador por um link temporário. */
export function salvarArquivo(arquivo: ArquivoCsv, documento: Document = document): void {
  const url = URL.createObjectURL(arquivo.conteudo);
  const link = documento.createElement('a');
  link.href = url;
  link.download = arquivo.nome;
  documento.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 0);
}
