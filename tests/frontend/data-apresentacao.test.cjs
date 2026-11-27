const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const { formatarData, formatarDataHora } = carregarTs('src/app/data-apresentacao.ts');

test('datas locais aparecem em DD/MM/YYYY sem conversão de fuso', () => {
  assert.equal(formatarData('2026-10-06'), '06/10/2026');
  assert.equal(formatarDataHora('2026-10-06T00:30:00'), '06/10/2026 às 00:30');
  assert.equal(formatarDataHora('2026-10-06T23:45:00'), '06/10/2026 às 23:45');
});
