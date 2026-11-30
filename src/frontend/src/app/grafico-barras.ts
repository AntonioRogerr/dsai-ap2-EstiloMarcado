/**
 * Geometria de um gráfico de colunas de uma série, com escala fixa de 0 a 100%.
 * Sem Angular: o componente só desenha o que estas funções calculam.
 */

/** Um ponto do gráfico; o valor é uma fração de 0 a 1, ou nulo sem registro. */
export interface PontoGrafico { rotulo: string; valor: number | null; }

export interface BarraGrafico {
  rotulo: string;
  valor: number | null;
  /** Centro da faixa, onde fica o rótulo do eixo. */
  centro: number;
  /** Área de foco e de passagem do mouse: a faixa inteira, maior que a barra. */
  faixaX: number;
  faixaLargura: number;
  /** Contorno da coluna com o topo arredondado; vazio quando não há valor. */
  caminho: string;
  topo: number;
  texto: string;
  /** Rótulo do eixo visível (no máximo 14 no eixo). */
  mostrarRotulo: boolean;
  /** Só o maior valor ganha o número sobre a coluna. */
  destaque: boolean;
}

export interface LinhaGrade { y: number; rotulo: string; }

export interface Grafico {
  largura: number; altura: number; base: number; esquerda: number; direita: number;
  barras: BarraGrafico[]; grades: LinhaGrade[];
}

export const LARGURA_MAXIMA_BARRA = 24;
const RAIO = 4;
const MAXIMO_ROTULOS_EIXO = 14;

/** Percentual com uma casa e vírgula; sem valor, "sem registro". */
export function textoPercentual(valor: number | null): string {
  if (valor === null) { return 'sem registro'; }
  return `${(Math.round(valor * 1000) / 10).toFixed(1).replace('.', ',')}%`;
}

/** Coluna que cresce da base, com o topo arredondado e a base reta. */
export function caminhoBarra(x: number, topo: number, largura: number, base: number): string {
  const altura = base - topo;
  if (altura <= 0) { return ''; }
  const r = Math.min(RAIO, largura / 2, altura);
  return `M${x},${base}V${topo + r}Q${x},${topo} ${x + r},${topo}`
    + `H${x + largura - r}Q${x + largura},${topo} ${x + largura},${topo + r}V${base}Z`;
}

function limitar(valor: number): number {
  return Math.max(0, Math.min(1, valor));
}

/**
 * Monta as colunas, a grade de 0/50/100% e decide quais rótulos aparecem: o
 * eixo mostra no máximo 14 rótulos e só o maior valor ganha rótulo na coluna.
 */
export function montarGrafico(pontos: PontoGrafico[], largura = 640, altura = 220): Grafico {
  const esquerda = 40;
  const direita = largura - 8;
  const topoGrafico = 18;
  const base = altura - 28;
  const faixa = pontos.length > 0 ? (direita - esquerda) / pontos.length : 0;
  // A coluna sempre cabe na faixa com folga (2px quando dá), para vizinhas nunca se tocarem.
  const larguraBarra = Math.min(LARGURA_MAXIMA_BARRA, faixa >= 4 ? Math.min(faixa * 0.7, faixa - 2) : faixa * 0.6);
  const passoRotulo = Math.max(1, Math.ceil(pontos.length / MAXIMO_ROTULOS_EIXO));
  const valores = pontos.map(p => p.valor).filter((v): v is number => v !== null);
  const maior = valores.length > 0 ? Math.max(...valores) : null;
  let rotuloDoMaior = false;
  const barras = pontos.map((ponto, i): BarraGrafico => {
    const faixaX = esquerda + i * faixa;
    const centro = faixaX + faixa / 2;
    const topo = ponto.valor === null ? base : base - limitar(ponto.valor) * (base - topoGrafico);
    const destaque = !rotuloDoMaior && maior !== null && maior > 0 && ponto.valor === maior;
    rotuloDoMaior ||= destaque;
    return {
      rotulo: ponto.rotulo, valor: ponto.valor, centro, faixaX, faixaLargura: faixa,
      caminho: ponto.valor === null ? '' : caminhoBarra(centro - larguraBarra / 2, topo, larguraBarra, base),
      topo, texto: textoPercentual(ponto.valor),
      mostrarRotulo: i % passoRotulo === 0, destaque
    };
  });
  return {
    largura, altura, base, esquerda, direita, barras,
    grades: [0, 0.5, 1].map(f => ({ y: base - f * (base - topoGrafico), rotulo: `${f * 100}%` }))
  };
}

/** Texto alternativo: quantos pontos, o maior, o menor e quantos ficaram sem registro. */
export function descricaoGrafico(titulo: string, pontos: PontoGrafico[]): string {
  const comValor = pontos.filter(p => p.valor !== null) as { rotulo: string; valor: number }[];
  if (comValor.length === 0) { return `${titulo}: nenhum valor registrado.`; }
  const maior = comValor.reduce((a, b) => (b.valor > a.valor ? b : a));
  const menor = comValor.reduce((a, b) => (b.valor < a.valor ? b : a));
  const sem = pontos.length - comValor.length;
  const partes = [`maior em ${maior.rotulo} (${textoPercentual(maior.valor)})`,
    `menor em ${menor.rotulo} (${textoPercentual(menor.valor)})`];
  if (sem > 0) { partes.push(`${sem} sem registro`); }
  return `${titulo}: ${partes.join(', ')}.`;
}
