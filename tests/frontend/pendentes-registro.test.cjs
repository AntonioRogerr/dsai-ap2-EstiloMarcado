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

const { ControleLote } = carregarTs('src/app/pendentes-registro.ts');

function loteFalso() {
  const chamadas = [];
  const concluidos = [];
  const api = {
    registrarComparecimentoEmLote: (...args) => ({ subscribe(observador) { chamadas.push({ args, ...observador }); } })
  };
  return { chamadas, concluidos, controle: new ControleLote(api, registrados => concluidos.push(registrados)) };
}

test('lote de comparecimento envia direto e recarrega a lista no fim', () => {
  const { chamadas, concluidos, controle } = loteFalso();
  controle.observacao = ' turma da manhã ';
  controle.registrar(5, [1, 3], 'REALIZADO');
  assert.deepEqual(chamadas[0].args, [5, 'REALIZADO', [1, 3], 'turma da manhã']);
  assert.equal(controle.enviando, true);
  chamadas[0].next([{ id: 1 }, { id: 3 }]);
  assert.equal(controle.enviando, false);
  assert.equal(controle.sucesso, '2 comparecimentos registrados.');
  assert.equal(controle.observacao, '');
  assert.deepEqual(concluidos, [[{ id: 1 }, { id: 3 }]]);
});

test('lote de falta só envia depois de confirmar', () => {
  const { chamadas, controle } = loteFalso();
  controle.registrar(5, [2], 'NAO_COMPARECEU');
  assert.equal(controle.confirmandoFalta, true);
  assert.equal(chamadas.length, 0);
  controle.registrar(5, [2], 'NAO_COMPARECEU');
  assert.deepEqual(chamadas[0].args, [5, 'NAO_COMPARECEU', [2], undefined]);
  chamadas[0].next([{ id: 2 }]);
  assert.equal(controle.confirmandoFalta, false);
  assert.equal(controle.sucesso, '1 falta registrada.');
});

test('cancelar a confirmação do lote de falta não envia nada', () => {
  const { chamadas, controle } = loteFalso();
  controle.registrar(5, [2], 'NAO_COMPARECEU');
  controle.cancelarFalta();
  assert.equal(controle.confirmandoFalta, false);
  assert.equal(chamadas.length, 0);
});

test('lote sem seleção não chama a API', () => {
  const { chamadas, controle } = loteFalso();
  controle.registrar(5, [], 'REALIZADO');
  assert.equal(controle.erro, 'Selecione pelo menos um atendimento.');
  controle.registrar(5, [], 'NAO_COMPARECEU');
  assert.equal(controle.confirmandoFalta, false);
  assert.equal(chamadas.length, 0);
});

test('lote em andamento ignora novos cliques', () => {
  const { chamadas, controle } = loteFalso();
  controle.registrar(5, [1], 'REALIZADO');
  controle.registrar(5, [1], 'REALIZADO');
  assert.equal(chamadas.length, 1);
});

test('lote recusado mostra o atendimento que travou e recarrega quando a agenda mudou', () => {
  const { chamadas, concluidos, controle } = loteFalso();
  controle.registrar(5, [1, 2], 'REALIZADO');
  chamadas[0].error({ status: 409, error: { codigo: 'AGENDAMENTO_CANCELADO', mensagem: 'atendimento 2: cancelado' } });
  assert.equal(controle.enviando, false);
  assert.match(controle.erro, /^Nada foi registrado\. Atendimento #2:/);
  assert.deepEqual(concluidos, [[]]);
});

test('falha passageira do lote não recarrega e permite tentar de novo', () => {
  const { chamadas, concluidos, controle } = loteFalso();
  controle.registrar(5, [1], 'REALIZADO');
  chamadas[0].error({ status: 503, error: null });
  assert.deepEqual(concluidos, []);
  controle.registrar(5, [1], 'REALIZADO');
  assert.equal(chamadas.length, 2);
});

const { opcoesDeDia, diaInicial, avisoAtrasados } = carregarTs('src/app/pendentes-registro.ts');
const atrasados = (ate, dias) => ({ ate, total: dias.reduce((s, d) => s + d.total, 0), dias });

test('ontem vem sempre primeiro, seguido dos dias atrasados com pendentes', () => {
  const opcoes = opcoesDeDia(atrasados('2026-10-08', [
    { data: '2026-10-08', total: 1 }, { data: '2026-10-06', total: 2 }, { data: '2026-10-02', total: 1 }]));
  assert.deepEqual(opcoes, [
    { data: '2026-10-08', rotulo: 'Ontem (1)', total: 1 },
    { data: '2026-10-06', rotulo: '06/10 (2)', total: 2 },
    { data: '2026-10-02', rotulo: '02/10 (1)', total: 1 }]);
});

test('ontem aparece com zero quando só há atrasados mais antigos', () => {
  const opcoes = opcoesDeDia(atrasados('2026-10-08', [{ data: '2026-10-05', total: 3 }]));
  assert.deepEqual(opcoes.map(o => o.rotulo), ['Ontem (0)', '05/10 (3)']);
  assert.deepEqual(opcoesDeDia(atrasados('2026-10-08', [])).map(o => o.rotulo), ['Ontem (0)']);
});

test('dia inicial prefere ontem, depois o atrasado mais recente', () => {
  assert.equal(diaInicial(atrasados('2026-10-08', [{ data: '2026-10-08', total: 1 },
    { data: '2026-10-05', total: 2 }])), '2026-10-08');
  assert.equal(diaInicial(atrasados('2026-10-08', [{ data: '2026-10-06', total: 1 },
    { data: '2026-10-05', total: 2 }])), '2026-10-06');
  assert.equal(diaInicial(atrasados('2026-10-08', [])), '2026-10-08');
});

test('dia escolhido é mantido enquanto ainda tiver pendentes', () => {
  const dados = atrasados('2026-10-08', [{ data: '2026-10-08', total: 1 }, { data: '2026-10-05', total: 2 }]);
  assert.equal(diaInicial(dados, '2026-10-05'), '2026-10-05');
  assert.equal(diaInicial(dados, '2026-10-03'), '2026-10-08');
  assert.equal(diaInicial(dados, null), '2026-10-08');
});

test('aviso conta só os pendentes de antes de ontem', () => {
  assert.equal(avisoAtrasados(atrasados('2026-10-08', [{ data: '2026-10-08', total: 4 }])), '');
  assert.equal(avisoAtrasados(atrasados('2026-10-08', [{ data: '2026-10-08', total: 4 },
    { data: '2026-10-05', total: 1 }])), 'Há 1 atendimento de dias anteriores sem registro.');
  assert.equal(avisoAtrasados(atrasados('2026-10-08', [{ data: '2026-10-06', total: 2 },
    { data: '2026-10-02', total: 1 }])), 'Há 3 atendimentos de dias anteriores sem registro.');
});
