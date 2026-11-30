const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  agruparPorProfissional, resumoPendentes, SelecaoPendentes, pedidoLote, falhaDoLote, sucessoDoLote, LIMITE_LOTE
} = carregarTs('src/app/pendentes-registro.ts');

const pendente = (id, hora, profissionalId, profissionalNome) =>
  ({ id, inicio: `2026-10-05T${hora}:00`, profissionalId, profissionalNome });

const ana9 = pendente(1, '09:00', 10, 'Ana');
const bruno10 = pendente(2, '10:00', 20, 'Bruno');
const ana14 = pendente(3, '14:00', 10, 'Ana');
const ana10 = pendente(4, '10:00', 10, 'Ana');

test('agrupa por profissional, com os horários em ordem', () => {
  const grupos = agruparPorProfissional([ana14, bruno10, ana9, ana10]);
  assert.deepEqual(grupos.map(grupo => grupo.profissionalNome), ['Ana', 'Bruno']);
  assert.deepEqual(grupos[0].itens.map(item => item.id), [1, 4, 3]);
  assert.deepEqual(grupos[1].itens.map(item => item.id), [2]);
});

test('grupos seguem o primeiro horário de cada profissional', () => {
  const grupos = agruparPorProfissional([ana14, bruno10]);
  assert.deepEqual(grupos.map(grupo => grupo.profissionalId), [20, 10]);
});

test('mesmo horário desempata pelo id e profissional sem nome ganha rótulo', () => {
  const semNome = pendente(9, '10:00', 30);
  const outro = pendente(8, '10:00', 30);
  const [grupo] = agruparPorProfissional([semNome, outro]);
  assert.equal(grupo.profissionalNome, 'Profissional #30');
  assert.deepEqual(grupo.itens.map(item => item.id), [8, 9]);
  assert.deepEqual(agruparPorProfissional([]), []);
});

test('agrupar não altera a lista recebida', () => {
  const lista = [ana14, ana9];
  agruparPorProfissional(lista);
  assert.deepEqual(lista, [ana14, ana9]);
});

test('resumo da lista de pendentes', () => {
  assert.equal(resumoPendentes(0, '2026-10-05'), 'Todos os atendimentos de 05/10/2026 já têm registro.');
  assert.equal(resumoPendentes(1, '2026-10-05'), '1 atendimento de 05/10/2026 sem registro');
  assert.equal(resumoPendentes(4, '2026-10-05'), '4 atendimentos de 05/10/2026 sem registro');
});

test('seleção marca e desmarca um atendimento', () => {
  const selecao = new SelecaoPendentes();
  selecao.alternar(1);
  selecao.alternar(2);
  assert.equal(selecao.total, 2);
  assert.equal(selecao.contem(1), true);
  selecao.alternar(1);
  assert.equal(selecao.contem(1), false);
  assert.equal(selecao.total, 1);
});

test('selecionar todos marca todos e, repetido, desmarca todos', () => {
  const selecao = new SelecaoPendentes();
  const itens = [ana9, bruno10, ana14];
  selecao.alternar(2);
  assert.equal(selecao.todosMarcados(itens), false);
  selecao.alternarTodos(itens);
  assert.equal(selecao.todosMarcados(itens), true);
  assert.deepEqual(selecao.selecionados(itens), [1, 2, 3]);
  selecao.alternarTodos(itens);
  assert.equal(selecao.total, 0);
  assert.equal(selecao.todosMarcados([]), false);
});

test('depois de recarregar, a seleção esquece o que já foi registrado', () => {
  const selecao = new SelecaoPendentes();
  selecao.alternarTodos([ana9, bruno10, ana14]);
  selecao.manterSo([bruno10]);
  assert.deepEqual(selecao.selecionados([ana9, bruno10, ana14]), [2]);
  selecao.limpar();
  assert.equal(selecao.total, 0);
});

test('selecionados seguem a ordem dos itens exibidos', () => {
  const selecao = new SelecaoPendentes();
  selecao.alternar(3);
  selecao.alternar(1);
  assert.deepEqual(selecao.selecionados([ana9, bruno10, ana14]), [1, 3]);
});

test('pedido de lote exige seleção e respeita o limite', () => {
  assert.equal(pedidoLote([], 'REALIZADO', ''), 'Selecione pelo menos um atendimento.');
  const muitos = Array.from({ length: LIMITE_LOTE + 1 }, (_, i) => i + 1);
  assert.equal(pedidoLote(muitos, 'REALIZADO', ''), 'Registre no máximo 100 atendimentos por vez.');
  assert.deepEqual(pedidoLote(muitos.slice(0, LIMITE_LOTE), 'REALIZADO', '').atendimentoIds.length, 100);
});

test('pedido de lote leva o resultado e a observação aparada', () => {
  assert.deepEqual(pedidoLote([1, 3], 'NAO_COMPARECEU', '  feriado local '),
    { resultado: 'NAO_COMPARECEU', atendimentoIds: [1, 3], observacao: 'feriado local' });
  assert.deepEqual(pedidoLote([1], 'REALIZADO', '   '),
    { resultado: 'REALIZADO', atendimentoIds: [1], observacao: undefined });
  assert.match(pedidoLote([1], 'REALIZADO', 'a'.repeat(501)), /até 500/);
});

test('falha do lote aponta o atendimento que travou e avisa que nada foi gravado', () => {
  const falha = falhaDoLote({ status: 409, error: { codigo: 'COMPARECIMENTO_JA_REGISTRADO',
    mensagem: 'atendimento 12: comparecimento ja registrado; use a correcao' } });
  assert.equal(falha.atendimentoId, 12);
  assert.equal(falha.recarregar, true);
  assert.equal(falha.mensagem,
    'Nada foi registrado. Atendimento #12: Outra pessoa já registrou este atendimento. A agenda foi atualizada.');
});

test('falha do lote sem atendimento citado usa a mensagem comum', () => {
  const falha = falhaDoLote({ status: 400, error: { mensagem: 'informe de 1 a 100 atendimentos' } });
  assert.equal(falha.atendimentoId, null);
  assert.equal(falha.mensagem, 'informe de 1 a 100 atendimentos');
  assert.equal(falhaDoLote(null).atendimentoId, null);
});

test('atendimento de outra filial no lote pede recarga', () => {
  const falha = falhaDoLote({ status: 404, error: { mensagem: 'atendimento 7 nao encontrado' } });
  assert.equal(falha.atendimentoId, 7);
  assert.equal(falha.recarregar, true);
});

test('mensagem de sucesso do lote concorda com a quantidade', () => {
  assert.equal(sucessoDoLote(1, 'REALIZADO'), '1 comparecimento registrado.');
  assert.equal(sucessoDoLote(3, 'REALIZADO'), '3 comparecimentos registrados.');
  assert.equal(sucessoDoLote(1, 'NAO_COMPARECEU'), '1 falta registrada.');
  assert.equal(sucessoDoLote(2, 'NAO_COMPARECEU'), '2 faltas registradas.');
});
