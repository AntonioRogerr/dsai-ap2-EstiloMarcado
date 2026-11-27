const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const { dividirPeriodoAgenda } = carregarTs('src/app/periodo-agenda.ts');

test('grade mensal de 42 dias é dividida em consultas aceitas pela API', () => {
  assert.deepEqual(dividirPeriodoAgenda('2026-09-28', '2026-11-08'), [
    { de: '2026-09-28', ate: '2026-10-28' },
    { de: '2026-10-29', ate: '2026-11-08' }
  ]);
  assert.deepEqual(dividirPeriodoAgenda('2026-10-06', '2026-10-06'), [
    { de: '2026-10-06', ate: '2026-10-06' }
  ]);
  assert.deepEqual(dividirPeriodoAgenda('2026-11-08', '2026-09-28'), []);
});
