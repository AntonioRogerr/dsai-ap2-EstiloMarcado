const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  taxaComparecimento, rotuloTaxaComparecimento, resumoComparecimento
} = carregarTs('src/app/comparecimento-apresentacao.ts');

const indicadores = (realizados, naoCompareceu, pendentesRegistro) =>
  ({ realizados, naoCompareceu, pendentesRegistro });

test('taxa considera só atendimentos com resultado registrado', () => {
  assert.equal(taxaComparecimento(indicadores(3, 1, 0)), 75);
  assert.equal(taxaComparecimento(indicadores(3, 1, 10)), 75);
  assert.equal(taxaComparecimento(indicadores(2, 0, 0)), 100);
  assert.equal(taxaComparecimento(indicadores(0, 4, 0)), 0);
});

test('taxa arredonda para inteiro', () => {
  assert.equal(taxaComparecimento(indicadores(1, 2, 0)), 33);
  assert.equal(taxaComparecimento(indicadores(2, 1, 0)), 67);
});

test('sem resultado registrado não há taxa, mesmo com pendentes', () => {
  assert.equal(taxaComparecimento(indicadores(0, 0, 0)), null);
  assert.equal(taxaComparecimento(indicadores(0, 0, 5)), null);
  assert.equal(rotuloTaxaComparecimento(indicadores(0, 0, 5)), 'sem registros');
  assert.equal(rotuloTaxaComparecimento(indicadores(3, 1, 0)), '75%');
});

test('resumo do dia mostra só o que existe, na ordem realizados, faltas e pendentes', () => {
  assert.equal(resumoComparecimento(indicadores(2, 1, 3)), 'Realizados 2 · Faltas 1 · Pendentes de registro 3');
  assert.equal(resumoComparecimento(indicadores(0, 1, 0)), 'Faltas 1');
  assert.equal(resumoComparecimento(indicadores(0, 0, 4)), 'Pendentes de registro 4');
  assert.equal(resumoComparecimento(indicadores(0, 0, 0)), 'Sem atendimentos passados');
});
