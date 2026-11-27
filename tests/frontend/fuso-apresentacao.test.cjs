const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const { formatarFuso } = carregarTs('src/app/fuso-apresentacao.ts');

test('mostra o deslocamento UTC da data local do agendamento', () => {
  assert.equal(formatarFuso('America/Sao_Paulo', '2026-10-06T14:00:00'), 'UTC-3');
  assert.equal(formatarFuso('America/Manaus', '2026-10-06'), 'UTC-4');
  assert.equal(formatarFuso('Asia/Kolkata', '2026-10-06T14:00'), 'UTC+5:30');
  assert.equal(formatarFuso('Etc/UTC', '2026-10-06'), 'UTC+0');
});

test('acompanha a mudança sazonal de deslocamento quando existe', () => {
  assert.equal(formatarFuso('America/New_York', '2026-01-15T10:00'), 'UTC-5');
  assert.equal(formatarFuso('America/New_York', '2026-07-15T10:00'), 'UTC-4');
});

test('preserva identificador inválido em vez de mostrar um deslocamento incorreto', () => {
  assert.equal(formatarFuso('America/Zona_Inexistente', '2026-10-06'),
    'America/Zona_Inexistente');
});
