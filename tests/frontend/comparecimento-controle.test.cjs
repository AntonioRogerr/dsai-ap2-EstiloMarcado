const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const { ControleComparecimento } = carregarTs('src/app/comparecimento-controle.ts');

const AGORA = new Date('2026-10-05T13:20:00Z');
const pendente = { id: 7, status: 'CONFIRMADO', pendenteRegistro: true, corrigivelAte: null };
const realizado = { id: 7, status: 'REALIZADO', pendenteRegistro: false, corrigivelAte: '2026-10-07T13:20:00Z' };
const futuro = { id: 8, status: 'AGENDADO', pendenteRegistro: false, corrigivelAte: null };

/** API falsa: guarda cada chamada e deixa o teste decidir quando e como ela responde. */
function apiFalsa() {
  const chamadas = [];
  const pedido = (tipo, args) => ({
    subscribe(observador) { chamadas.push({ tipo, args, ...observador }); }
  });
  return {
    chamadas,
    registrarComparecimento: (...args) => pedido('registrar', args),
    corrigirComparecimento: (...args) => pedido('corrigir', args)
  };
}

function montar() {
  const api = apiFalsa();
  const desfechos = [];
  const controle = new ControleComparecimento(api, desfecho => desfechos.push(desfecho), () => AGORA);
  return { api, desfechos, controle };
}

const recusa = codigo => ({ status: 409, error: { codigo, mensagem: 'recusado' } });

test('Compareceu envia direto, sem confirmação', () => {
  const { api, controle } = montar();
  controle.compareceu(pendente);
  assert.equal(api.chamadas.length, 1);
  assert.deepEqual(api.chamadas[0].args, [7, 'REALIZADO', undefined]);
  assert.equal(controle.etapa, 'enviando');
  assert.equal(controle.enviando, true);
});

test('sucesso devolve o item atualizado e mostra a mensagem', () => {
  const { api, desfechos, controle } = montar();
  controle.observacao = '  chegou cedo ';
  controle.compareceu(pendente);
  assert.deepEqual(api.chamadas[0].args, [7, 'REALIZADO', 'chegou cedo']);
  api.chamadas[0].next(realizado);
  assert.equal(controle.etapa, 'ocioso');
  assert.equal(controle.sucesso, 'Comparecimento registrado.');
  assert.equal(controle.observacao, '');
  assert.deepEqual(desfechos, [{ atualizado: realizado, recarregar: false }]);
});

test('duplo clique em Compareceu manda um único pedido', () => {
  const { api, controle } = montar();
  controle.compareceu(pendente);
  controle.compareceu(pendente);
  controle.pedirFalta(pendente);
  assert.equal(api.chamadas.length, 1);
});

test('Faltou pede confirmação e só envia ao confirmar', () => {
  const { api, controle } = montar();
  controle.pedirFalta(pendente);
  assert.equal(controle.etapa, 'confirmando-falta');
  assert.equal(api.chamadas.length, 0);
  controle.observacao = 'não avisou';
  controle.confirmarFalta(pendente);
  assert.deepEqual(api.chamadas[0].args, [7, 'NAO_COMPARECEU', 'não avisou']);
  api.chamadas[0].next({ ...pendente, status: 'NAO_COMPARECEU', pendenteRegistro: false });
  assert.equal(controle.sucesso, 'Falta registrada.');
});

test('cancelar a confirmação de falta não envia nada', () => {
  const { api, controle } = montar();
  controle.pedirFalta(pendente);
  controle.cancelar();
  controle.confirmarFalta(pendente);
  assert.equal(controle.etapa, 'ocioso');
  assert.equal(api.chamadas.length, 0);
});

test('atendimento que ainda não começou não aceita registro', () => {
  const { api, controle } = montar();
  controle.compareceu(futuro);
  controle.pedirFalta(futuro);
  assert.equal(controle.etapa, 'ocioso');
  assert.equal(api.chamadas.length, 0);
});

test('observação longa demais é recusada antes de chamar a API', () => {
  const { api, controle } = montar();
  controle.observacao = 'a'.repeat(501);
  controle.compareceu(pendente);
  assert.equal(api.chamadas.length, 0);
  assert.match(controle.erro, /até 500/);
  assert.equal(controle.etapa, 'ocioso');
});

test('registro feito por outra pessoa pede recarga da agenda', () => {
  const { api, desfechos, controle } = montar();
  controle.compareceu(pendente);
  api.chamadas[0].error(recusa('COMPARECIMENTO_JA_REGISTRADO'));
  assert.equal(controle.etapa, 'ocioso');
  assert.match(controle.erro, /Outra pessoa já registrou/);
  assert.deepEqual(desfechos, [{ recarregar: true }]);
});

test('falha passageira volta à etapa anterior para tentar de novo', () => {
  const { api, desfechos, controle } = montar();
  controle.pedirFalta(pendente);
  controle.confirmarFalta(pendente);
  api.chamadas[0].error({ status: 503, error: null });
  assert.equal(controle.etapa, 'confirmando-falta');
  assert.match(controle.erro, /Tente novamente/);
  assert.deepEqual(desfechos, []);
  controle.confirmarFalta(pendente);
  assert.equal(api.chamadas.length, 2);
});

test('Corrigir só abre dentro do prazo e começa com o motivo vazio', () => {
  const { controle } = montar();
  controle.motivo = 'sobra de antes';
  controle.abrirCorrecao(pendente);
  assert.equal(controle.etapa, 'ocioso');
  controle.abrirCorrecao(realizado);
  assert.equal(controle.etapa, 'corrigindo');
  assert.equal(controle.motivo, '');
  const encerrado = { ...realizado, corrigivelAte: '2026-10-05T13:19:59Z' };
  const outro = montar().controle;
  outro.abrirCorrecao(encerrado);
  assert.equal(outro.etapa, 'ocioso');
});

test('correção sem motivo válido não chama a API', () => {
  const { api, controle } = montar();
  controle.abrirCorrecao(realizado);
  assert.match(controle.erroMotivo, /pelo menos 3/);
  controle.motivo = ' ok ';
  controle.enviarCorrecao(realizado);
  assert.equal(api.chamadas.length, 0);
  assert.match(controle.erro, /pelo menos 3/);
  assert.equal(controle.etapa, 'corrigindo');
});

test('correção envia o outro resultado com o motivo aparado', () => {
  const { api, desfechos, controle } = montar();
  controle.abrirCorrecao(realizado);
  controle.motivo = '  registrei no cliente errado ';
  assert.equal(controle.erroMotivo, null);
  controle.enviarCorrecao(realizado);
  assert.equal(api.chamadas[0].tipo, 'corrigir');
  assert.deepEqual(api.chamadas[0].args, [7, 'NAO_COMPARECEU', 'registrei no cliente errado']);
  const corrigido = { ...realizado, status: 'NAO_COMPARECEU' };
  api.chamadas[0].next(corrigido);
  assert.equal(controle.sucesso, 'Registro corrigido para falta.');
  assert.equal(controle.motivo, '');
  assert.deepEqual(desfechos, [{ atualizado: corrigido, recarregar: false }]);
});

test('prazo que acaba com o formulário aberto recarrega a agenda', () => {
  let agora = AGORA;
  const api = apiFalsa();
  const desfechos = [];
  const controle = new ControleComparecimento(api, d => desfechos.push(d), () => agora);
  controle.abrirCorrecao(realizado);
  controle.motivo = 'motivo valido';
  agora = new Date('2026-10-07T13:20:00.001Z');
  controle.enviarCorrecao(realizado);
  assert.equal(api.chamadas.length, 0);
  assert.equal(controle.etapa, 'ocioso');
  assert.match(controle.erro, /prazo/);
  assert.deepEqual(desfechos, [{ recarregar: true }]);
});

test('prazo encerrado no servidor fecha a correção e recarrega', () => {
  const { api, desfechos, controle } = montar();
  controle.abrirCorrecao(realizado);
  controle.motivo = 'motivo valido';
  controle.enviarCorrecao(realizado);
  api.chamadas[0].error(recusa('PRAZO_CORRECAO_ENCERRADO'));
  assert.equal(controle.etapa, 'ocioso');
  assert.equal(controle.erro, 'O prazo para corrigir este registro acabou.');
  assert.deepEqual(desfechos, [{ recarregar: true }]);
});

test('não dá para cancelar enquanto o pedido está em andamento', () => {
  const { controle } = montar();
  controle.compareceu(pendente);
  controle.cancelar();
  assert.equal(controle.etapa, 'enviando');
});

test('nova ação limpa a mensagem de sucesso anterior', () => {
  const { api, controle } = montar();
  controle.compareceu(pendente);
  api.chamadas[0].next(realizado);
  controle.abrirCorrecao(realizado);
  assert.equal(controle.sucesso, '');
});
