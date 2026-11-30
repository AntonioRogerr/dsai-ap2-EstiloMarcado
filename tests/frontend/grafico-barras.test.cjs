const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  textoPercentual, caminhoBarra, montarGrafico, descricaoGrafico, LARGURA_MAXIMA_BARRA
} = carregarTs('src/app/grafico-barras.ts');

const pontos = valores => valores.map((valor, i) => ({ rotulo: `D${i + 1}`, valor }));

test('percentual do gráfico com uma casa e sem registro', () => {
  assert.equal(textoPercentual(0.875), '87,5%');
  assert.equal(textoPercentual(0), '0,0%');
  assert.equal(textoPercentual(null), 'sem registro');
});

test('coluna com topo arredondado e base reta', () => {
  assert.equal(caminhoBarra(10, 50, 20, 150), 'M10,150V54Q10,50 14,50H26Q30,50 30,54V150Z');
  assert.equal(caminhoBarra(10, 150, 20, 150), '', 'altura zero não desenha nada');
  assert.equal(caminhoBarra(10, 148, 20, 150), 'M10,150V150Q10,148 12,148H28Q30,148 30,150V150Z',
    'o raio não passa da altura');
});

test('escala fixa de 0 a 100% com grade em 0, 50 e 100', () => {
  const g = montarGrafico(pontos([1, 0.5, 0]), 640, 220);
  assert.deepEqual(g.grades.map(l => l.rotulo), ['0%', '50%', '100%']);
  assert.equal(g.grades[0].y, g.base);
  assert.equal(g.barras[0].topo, g.grades[2].y, '100% chega na linha do topo');
  assert.equal(g.barras[1].topo, g.grades[1].y, '50% fica na linha do meio');
  assert.equal(g.barras[2].caminho, '', '0% não desenha coluna');
});

test('valores fora de 0 a 1 ficam dentro do gráfico', () => {
  const g = montarGrafico(pontos([1.4, -0.2]));
  assert.equal(g.barras[0].topo, g.grades[2].y);
  assert.equal(g.barras[1].caminho, '');
});

test('coluna tem no máximo 24px e nunca ocupa a faixa inteira', () => {
  const poucas = montarGrafico(pontos([0.5, 0.6]));
  const larguraPoucas = Number(poucas.barras[0].caminho.match(/H([\d.]+)/)[1]) + 4
    - Number(poucas.barras[0].caminho.match(/^M([\d.]+)/)[1]);
  assert.equal(Math.round(larguraPoucas), LARGURA_MAXIMA_BARRA);
  const muitas = montarGrafico(pontos(Array(366).fill(0.5)));
  const faixa = muitas.barras[0].faixaLargura;
  const x = Number(muitas.barras[0].caminho.match(/^M([\d.]+)/)[1]);
  assert.ok(x > muitas.barras[0].faixaX, 'sobra espaço entre colunas vizinhas');
  assert.ok(faixa < LARGURA_MAXIMA_BARRA);
});

test('sem valor não há coluna, mas a faixa continua focável', () => {
  const g = montarGrafico(pontos([null, 0.4]));
  assert.equal(g.barras[0].caminho, '');
  assert.equal(g.barras[0].texto, 'sem registro');
  assert.ok(g.barras[0].faixaLargura > 0);
});

test('só o maior valor ganha o número sobre a coluna, uma vez', () => {
  const g = montarGrafico(pontos([0.3, 0.9, 0.9, 0.1]));
  assert.deepEqual(g.barras.map(b => b.destaque), [false, true, false, false]);
  assert.deepEqual(montarGrafico(pontos([0, 0])).barras.map(b => b.destaque), [false, false]);
  assert.deepEqual(montarGrafico(pontos([null])).barras.map(b => b.destaque), [false]);
});

test('eixo mostra no máximo 14 rótulos', () => {
  assert.ok(montarGrafico(pontos(Array(7).fill(0.5))).barras.every(b => b.mostrarRotulo));
  const ano = montarGrafico(pontos(Array(366).fill(0.5)));
  assert.ok(ano.barras.filter(b => b.mostrarRotulo).length <= 14);
  assert.equal(ano.barras[0].mostrarRotulo, true);
});

test('gráfico vazio não quebra', () => {
  const g = montarGrafico([]);
  assert.deepEqual(g.barras, []);
  assert.equal(g.grades.length, 3);
});

test('texto alternativo cita o maior, o menor e os sem registro', () => {
  const dias = [{ rotulo: 'Segunda', valor: 0.6 }, { rotulo: 'Terça', valor: 0.3333 },
    { rotulo: 'Quarta', valor: null }];
  assert.equal(descricaoGrafico('Faltas por dia da semana', dias),
    'Faltas por dia da semana: maior em Segunda (60,0%), menor em Terça (33,3%), 1 sem registro.');
  assert.equal(descricaoGrafico('Faltas', [{ rotulo: 'Segunda', valor: null }]), 'Faltas: nenhum valor registrado.');
});
