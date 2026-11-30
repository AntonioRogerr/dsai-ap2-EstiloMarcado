/**
 * Regras de tela do relatório de comparecimento (`/equipe/relatorios/comparecimento`).
 * Sem Angular: filtros da URL, atalhos de período, taxas e ordenação.
 */

export type Agrupamento = 'DIA' | 'SEMANA' | 'MES';
export type VisaoCsv = 'PROFISSIONAL' | 'SERVICO' | 'PERIODO' | 'FALTAS_RECORRENTES';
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
  porPeriodo: LinhaPeriodo[];
}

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
  if (filtros.minimoFaltas !== MINIMO_FALTAS_PADRAO) { parametros['minimoFaltas'] = String(filtros.minimoFaltas); }
  return parametros;
}

