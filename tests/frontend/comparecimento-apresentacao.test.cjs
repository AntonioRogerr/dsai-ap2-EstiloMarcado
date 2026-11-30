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

const { cartoesResumoCliente, trajetoriaCliente } = carregarTs('src/app/comparecimento-apresentacao.ts');
const resumoCliente = (proximosAtivos, realizados, naoCompareceu, pendentesRegistro, cancelados) =>
  ({ proximosAtivos, realizados, naoCompareceu, pendentesRegistro, cancelados });

test('cartões do cliente separam realizados, faltas e cancelados', () => {
  const cartoes = cartoesResumoCliente(resumoCliente(2, 3, 1, 0, 4));
  assert.deepEqual(cartoes.map(c => [c.chave, c.valor]),
    [['proximos', 2], ['realizados', 3], ['faltas', 1], ['cancelados', 4]]);
  assert.equal(cartoes[2].titulo, 'Faltas');
});

test('pendentes de registro aparecem à parte e não somam nos realizados', () => {
  const cartoes = cartoesResumoCliente(resumoCliente(0, 1, 0, 2, 0));
  assert.deepEqual(cartoes.map(c => c.chave), ['proximos', 'realizados', 'faltas', 'pendentes', 'cancelados']);
  const pendentes = cartoes.find(c => c.chave === 'pendentes');
  assert.equal(pendentes.valor, 2);
  assert.equal(pendentes.titulo, 'Aguardando registro');
  assert.match(pendentes.dica, /equipe/);
  assert.equal(cartoes.find(c => c.chave === 'realizados').valor, 1);
});

test('trajetória do cliente usa só os atendimentos com resultado', () => {
  assert.equal(trajetoriaCliente(indicadores(3, 1, 5)), 'Você compareceu a 3 de 4 atendimentos registrados (75%).');
  assert.equal(trajetoriaCliente(indicadores(1, 0, 0)), 'Você compareceu a 1 de 1 atendimento registrado (100%).');
  assert.equal(trajetoriaCliente(indicadores(0, 2, 0)), 'Você compareceu a 0 de 2 atendimentos registrados (0%).');
  assert.equal(trajetoriaCliente(indicadores(0, 0, 3)), '');
});

test('atalho do relatório só aparece em dia com pendentes e leva o filtro de profissional', () => {
  const { destinoRegistroPendentes } = carregarTs('src/app/comparecimento-apresentacao.ts');
  assert.equal(destinoRegistroPendentes('2026-10-05', indicadores(3, 1, 0)), null);
  assert.deepEqual(destinoRegistroPendentes('2026-10-05', indicadores(0, 0, 2)), { data: '2026-10-05' });
  assert.deepEqual(destinoRegistroPendentes('2026-10-05', indicadores(0, 0, 2), null), { data: '2026-10-05' });
  assert.deepEqual(destinoRegistroPendentes('2026-10-05', indicadores(1, 0, 1), 7),
    { data: '2026-10-05', profissionalId: 7 });
});

test('cliente sem atendimentos vê os cartões zerados, sem o de aguardando registro', () => {
  const cartoes = cartoesResumoCliente(resumoCliente(0, 0, 0, 0, 0));
  assert.deepEqual(cartoes.map(c => c.chave), ['proximos', 'realizados', 'faltas', 'cancelados']);
  assert.ok(cartoes.every(c => c.valor === 0 && !c.dica));
  assert.equal(trajetoriaCliente(resumoCliente(0, 0, 0, 0, 0)), '');
});
