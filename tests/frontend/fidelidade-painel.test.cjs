const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  diaCurto, cartoesDoPainel, linhasDaSituacao, barrasDosCreditos, diasComMovimento
} = carregarTs('src/app/fidelidade-painel.ts');

const movimento = (campos = {}) => ({
  creditados: 0, creditadosPorAtendimento: 0, creditadosPorAjuste: 0, debitados: 0, estornados: 0, expirados: 0,
  liquido: 0, lancamentos: 0, atendimentosCreditados: 0, ...campos
});

const situacao = (campos = {}) => ({
  emCirculacao: 0, saldoNegativo: 0, carteiras: 0, carteirasComSaldo: 0, vencendo: 0, maioresSaldos: [], ...campos
});

const dia = (data, campos) => ({ data, movimento: movimento(campos) });

test('dia curto a partir da data ISO', () => {
  assert.equal(diaCurto('2026-10-05'), '05/10');
  assert.equal(diaCurto('2026-01-31'), '31/01');
});

test('cartões do movimento com a origem dos créditos e o líquido com sinal', () => {
  const cartoes = cartoesDoPainel(movimento({ creditados: 1250, creditadosPorAtendimento: 1200,
    creditadosPorAjuste: 50, estornados: 20, expirados: 30, debitados: 100, liquido: 1100, lancamentos: 64,
    atendimentosCreditados: 60 }));
  assert.deepEqual(cartoes.map(c => c.rotulo), ['Creditados', 'Estornados', 'Expirados', 'Debitados', 'Líquido']);
  assert.equal(cartoes[0].valor, '1.250 pontos');
  assert.equal(cartoes[0].detalhe, '1.200 pontos de 60 atendimentos · 50 pontos em ajustes');
  assert.equal(cartoes[1].valor, '20 pontos');
  assert.equal(cartoes[2].valor, '30 pontos');
  assert.equal(cartoes[3].valor, '100 pontos');
  assert.equal(cartoes[4].valor, '+1.100 pontos');
  assert.equal(cartoes[4].detalhe, '64 lançamentos no período');
});

test('cartões no singular e líquido negativo ou zerado', () => {
  const um = cartoesDoPainel(movimento({ creditados: 1, creditadosPorAtendimento: 1, atendimentosCreditados: 1,
    liquido: -19, lancamentos: 1 }));
  assert.equal(um[0].detalhe, '1 ponto de 1 atendimento · 0 pontos em ajustes');
  assert.equal(um[4].valor, '−19 pontos');
  assert.equal(um[4].detalhe, '1 lançamento no período');
  assert.equal(cartoesDoPainel(movimento())[4].valor, 'sem mudança');
});

test('situação sem carteiras', () => {
  assert.deepEqual(linhasDaSituacao(situacao()), ['Nenhum cliente tem carteira de pontos ainda.']);
});

test('situação com pontos vencendo e saldo negativo', () => {
  assert.deepEqual(linhasDaSituacao(situacao({ emCirculacao: 3500, carteiras: 12, carteirasComSaldo: 10,
    vencendo: 200, saldoNegativo: -15 })), [
    '3.500 pontos em circulação em 10 de 12 carteiras.',
    '200 pontos vencem nos próximos 30 dias.',
    '15 pontos em saldo negativo, de estornos de pontos já usados.'
  ]);
});

test('situação de uma carteira só, sem avisos', () => {
  assert.deepEqual(linhasDaSituacao(situacao({ emCirculacao: 20, carteiras: 1, carteirasComSaldo: 1 })),
    ['20 pontos em circulação em 1 de 1 carteira.']);
  assert.deepEqual(linhasDaSituacao(situacao({ emCirculacao: 1, carteiras: 2, carteirasComSaldo: 1, vencendo: 1 }))[1],
    '1 ponto vence nos próximos 30 dias.');
});

test('barras relativas ao dia com mais créditos', () => {
  const barras = barrasDosCreditos([
    dia('2026-10-04', {}), dia('2026-10-05', { creditados: 40 }), dia('2026-10-06', { creditados: 10 })
  ]);
  assert.deepEqual(barras.map(b => b.rotulo), ['04/10', '05/10', '06/10']);
  assert.deepEqual(barras.map(b => b.largura), [0, 100, 25]);
  assert.deepEqual(barras.map(b => b.valor), [0, 40, 10]);
  assert.equal(barras[1].texto, '40 pontos');
});

test('barras de um período sem créditos ficam zeradas', () => {
  assert.deepEqual(barrasDosCreditos([dia('2026-10-04', { estornados: 5 })]).map(b => b.largura), [0]);
  assert.deepEqual(barrasDosCreditos([]), []);
});

test('tabela só com os dias com lançamento, do mais recente', () => {
  const dias = diasComMovimento([
    dia('2026-10-04', { lancamentos: 2 }), dia('2026-10-05', {}), dia('2026-10-06', { lancamentos: 1 })
  ]);
  assert.deepEqual(dias.map(d => d.data), ['2026-10-06', '2026-10-04']);
});
