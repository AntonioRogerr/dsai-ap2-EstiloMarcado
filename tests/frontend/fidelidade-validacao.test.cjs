const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const { formularioVazio } = carregarTs('src/app/fidelidade-regras.ts');
const { errosDoFormulario } = carregarTs('src/app/fidelidade-validacao.ts');

/** Segunda, 30/11/2026, 15:00 na hora local. */
const AGORA = new Date(2026, 10, 30, 15, 0);

const formulario = (campos = {}) => ({ ...formularioVazio(), pontosPorAtendimento: 10, ...campos });

test('formulário completo e válido não tem erros', () => {
  assert.deepEqual(errosDoFormulario(formulario({
    pontosPorFaixa: 1, valorDaFaixa: 10.5, limitePorAtendimento: 100,
    bonus: [{ servicoId: 4, variacaoId: null, pontos: 5 }, { servicoId: 4, variacaoId: 9, pontos: 15 }]
  }), AGORA), []);
});

test('regra que não dá pontos é recusada', () => {
  assert.deepEqual(errosDoFormulario(formulario({ pontosPorAtendimento: null }), AGORA),
    ['A regra precisa dar pontos por atendimento, por valor gasto ou por bônus.']);
});

test('só bônus já é uma regra', () => {
  assert.deepEqual(errosDoFormulario(formulario({ pontosPorAtendimento: 0,
    bonus: [{ servicoId: 4, variacaoId: null, pontos: 5 }] }), AGORA), []);
});

test('pontos fora do intervalo ou fracionários', () => {
  assert.match(errosDoFormulario(formulario({ pontosPorAtendimento: 10001 }), AGORA)[0], /Pontos por atendimento/);
  assert.match(errosDoFormulario(formulario({ pontosPorAtendimento: -1 }), AGORA)[0], /Pontos por atendimento/);
  assert.match(errosDoFormulario(formulario({ pontosPorAtendimento: 2.5 }), AGORA)[0], /Pontos por atendimento/);
  assert.match(errosDoFormulario(formulario({ pontosPorFaixa: 10001, valorDaFaixa: 1 }), AGORA)[0],
    /Pontos por faixa/);
});

test('faixa sem valor e valor da faixa fora do intervalo', () => {
  assert.deepEqual(errosDoFormulario(formulario({ pontosPorFaixa: 1 }), AGORA),
    ['Informe o valor da faixa para dar pontos por valor gasto.']);
  for (const valor of [0, -5, 100000.01, 9.999]) {
    assert.deepEqual(errosDoFormulario(formulario({ pontosPorFaixa: 1, valorDaFaixa: valor }), AGORA),
      ['Valor da faixa: de R$ 0,01 a R$ 100.000,00, com até 2 casas.'], String(valor));
  }
  assert.deepEqual(errosDoFormulario(formulario({ pontosPorFaixa: 1, valorDaFaixa: 100000 }), AGORA), []);
});

test('teto fora do intervalo', () => {
  assert.match(errosDoFormulario(formulario({ limitePorAtendimento: 0 }), AGORA)[0], /Teto/);
  assert.match(errosDoFormulario(formulario({ limitePorAtendimento: 100001 }), AGORA)[0], /Teto/);
  assert.deepEqual(errosDoFormulario(formulario({ limitePorAtendimento: 100000 }), AGORA), []);
});

test('bônus sem serviço, sem pontos ou repetido', () => {
  const erros = errosDoFormulario(formulario({ bonus: [
    { servicoId: null, variacaoId: null, pontos: 5 },
    { servicoId: 4, variacaoId: null, pontos: null },
    { servicoId: 4, variacaoId: 9, pontos: 3 },
    { servicoId: 4, variacaoId: 9, pontos: 6 }
  ] }), AGORA);
  assert.deepEqual(erros, ['Bônus 1: escolha o serviço.', 'Bônus 2: pontos de 1 a 10000.',
    'Bônus 4: o mesmo serviço ou variação já tem bônus.']);
});

test('mais de 50 bônus', () => {
  const bonus = Array.from({ length: 51 }, (_, i) => ({ servicoId: i + 1, variacaoId: null, pontos: 1 }));
  assert.deepEqual(errosDoFormulario(formulario({ bonus }), AGORA), ['No máximo 50 bônus por versão.']);
});

test('início informado precisa ser válido, futuro e até um ano', () => {
  const comInicio = vigenteDesde => formulario({ comecarAgora: false, vigenteDesde });
  assert.deepEqual(errosDoFormulario(comInicio(''), AGORA), ['Informe a data e a hora de início.']);
  assert.deepEqual(errosDoFormulario(comInicio('2026-11-30T14:00'), AGORA), ['O início não pode estar no passado.']);
  assert.deepEqual(errosDoFormulario(comInicio('2026-11-30T15:00'), AGORA), []);
  assert.deepEqual(errosDoFormulario(comInicio('2027-11-30T15:00'), AGORA), []);
  assert.deepEqual(errosDoFormulario(comInicio('2027-12-01T15:00'), AGORA),
    ['O início pode ser no máximo um ano à frente.']);
});

test('pausa ignora pontos e só confere início e motivo', () => {
  assert.deepEqual(errosDoFormulario(formulario({ programaAtivo: false, pontosPorAtendimento: 99999 }), AGORA), []);
  assert.deepEqual(errosDoFormulario(formulario({ programaAtivo: false, motivo: 'x'.repeat(501) }), AGORA),
    ['O motivo tem no máximo 500 caracteres.']);
});
