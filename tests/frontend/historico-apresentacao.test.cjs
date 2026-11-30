const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  nomeEvento, transicao, mostraHorario, comAutores, rotuloMotivo, destinoVoltar, ehEquipe
} = carregarTs('src/app/historico-apresentacao.ts');

const evento = (id, tipo, estadoAnterior, estadoNovo, extra = {}) => ({
  id, tipo, ocorridoEm: '2026-10-05T13:20:00Z', estadoAnterior, estadoNovo,
  inicioAnterior: '2026-10-05T10:00:00', inicioNovo: '2026-10-05T10:00:00', motivo: null, ...extra
});

test('cada tipo de evento ganha nome legível', () => {
  assert.equal(nomeEvento('CRIACAO'), 'Criação');
  assert.equal(nomeEvento('CONFIRMACAO'), 'Confirmação');
  assert.equal(nomeEvento('CANCELAMENTO'), 'Cancelamento');
  assert.equal(nomeEvento('REAGENDAMENTO'), 'Reagendamento');
  assert.equal(nomeEvento('COMPARECIMENTO'), 'Comparecimento');
  assert.equal(nomeEvento('FALTA'), 'Falta');
  assert.equal(nomeEvento('CORRECAO_REGISTRO'), 'Correção do registro');
  assert.equal(nomeEvento('NOVO_TIPO'), 'NOVO_TIPO');
});

test('transição usa os nomes de status das agendas', () => {
  assert.equal(transicao(evento(1, 'CRIACAO', null, 'AGENDADO', { inicioAnterior: null })), 'Novo → Agendado');
  assert.equal(transicao(evento(2, 'COMPARECIMENTO', 'CONFIRMADO', 'REALIZADO')), 'Confirmado → Realizado');
  assert.equal(transicao(evento(3, 'CORRECAO_REGISTRO', 'REALIZADO', 'NAO_COMPARECEU')),
    'Realizado → Não compareceu');
});

test('horário aparece na criação e no reagendamento, não no registro', () => {
  assert.equal(mostraHorario(evento(1, 'CRIACAO', null, 'AGENDADO', { inicioAnterior: null })), true);
  assert.equal(mostraHorario(evento(2, 'REAGENDAMENTO', 'AGENDADO', 'AGENDADO',
    { inicioNovo: '2026-10-06T10:00:00' })), true);
  assert.equal(mostraHorario(evento(3, 'COMPARECIMENTO', 'AGENDADO', 'REALIZADO')), false);
  assert.equal(mostraHorario(evento(4, 'CONFIRMACAO', 'AGENDADO', 'CONFIRMADO')), false);
  assert.equal(mostraHorario(evento(5, 'CONFIRMACAO', 'AGENDADO', 'CONFIRMADO',
    { inicioNovo: '2026-10-07T10:00:00' })), true);
});

test('autor do registro entra só nos eventos com o mesmo id', () => {
  const eventos = [evento(1, 'CRIACAO', null, 'AGENDADO'), evento(5, 'FALTA', 'AGENDADO', 'NAO_COMPARECEU'),
    evento(9, 'CORRECAO_REGISTRO', 'NAO_COMPARECEU', 'REALIZADO')];
  const linha = comAutores(eventos, [{ id: 5, autorNome: 'Recepção' }, { id: 9, autorNome: 'Ana' }]);
  assert.deepEqual(linha.map(e => e.autorNome), [null, 'Recepção', 'Ana']);
  assert.equal(linha[1].tipo, 'FALTA');
  assert.deepEqual(comAutores(eventos, []).map(e => e.autorNome), [null, null, null]);
  assert.equal(eventos[1].autorNome, undefined);
});

test('correção mostra justificativa; os demais, motivo', () => {
  assert.equal(rotuloMotivo('CORRECAO_REGISTRO'), 'Justificativa');
  assert.equal(rotuloMotivo('CANCELAMENTO'), 'Motivo');
});

test('cada perfil volta para a própria agenda', () => {
  assert.deepEqual(destinoVoltar('CLIENTE'), { rota: '/meus-agendamentos', rotulo: 'Voltar aos agendamentos' });
  assert.equal(destinoVoltar('PROFISSIONAL').rota, '/profissional/agenda');
  assert.equal(destinoVoltar('RECEPCAO').rota, '/equipe/agendamentos');
  assert.equal(destinoVoltar('ADMINISTRADOR').rota, '/equipe/agendamentos');
  assert.equal(destinoVoltar(undefined).rota, '/meus-agendamentos');
});

test('só a equipe vê autores e ações', () => {
  assert.equal(ehEquipe('PROFISSIONAL'), true);
  assert.equal(ehEquipe('RECEPCAO'), true);
  assert.equal(ehEquipe('ADMINISTRADOR'), true);
  assert.equal(ehEquipe('CLIENTE'), false);
  assert.equal(ehEquipe(null), false);
});
