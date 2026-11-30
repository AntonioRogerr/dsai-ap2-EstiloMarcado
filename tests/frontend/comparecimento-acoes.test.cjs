const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  acoesComparecimento, nomeStatus, nomeSituacao, classeSituacao, rotuloResultado, outroResultado,
  mensagemSucesso, validarMotivo, validarObservacao, textoOpcional, falhaComparecimento,
  textoPrazoCorrecao, ehResultado
} = carregarTs('src/app/comparecimento-acoes.ts');

const AGORA = new Date('2026-10-05T13:20:00Z');
const item = (status, extra = {}) => ({ status, pendenteRegistro: false, corrigivelAte: null, ...extra });

test('atendimento pendente oferece Compareceu e Faltou', () => {
  for (const status of ['AGENDADO', 'CONFIRMADO']) {
    const acoes = acoesComparecimento(item(status, { pendenteRegistro: true }), AGORA);
    assert.deepEqual(acoes, { registrar: true, corrigir: false, resultadoAtual: null,
      correcaoPara: null, prazoEncerrado: false });
  }
});

test('atendimento que ainda não começou não oferece nenhuma ação', () => {
  const acoes = acoesComparecimento(item('AGENDADO'), AGORA);
  assert.equal(acoes.registrar, false);
  assert.equal(acoes.corrigir, false);
});

test('atendimento cancelado não oferece registro, mesmo se vier marcado como pendente', () => {
  const acoes = acoesComparecimento(item('CANCELADO', { pendenteRegistro: true }), AGORA);
  assert.equal(acoes.registrar, false);
  assert.equal(acoes.corrigir, false);
  assert.equal(acoes.resultadoAtual, null);
});

test('resultado registrado dentro do prazo oferece corrigir para o outro resultado', () => {
  const realizado = acoesComparecimento(item('REALIZADO', { corrigivelAte: '2026-10-07T13:20:00Z' }), AGORA);
  assert.deepEqual(realizado, { registrar: false, corrigir: true, resultadoAtual: 'REALIZADO',
    correcaoPara: 'NAO_COMPARECEU', prazoEncerrado: false });
  const falta = acoesComparecimento(item('NAO_COMPARECEU', { corrigivelAte: '2026-10-07T13:20:00Z' }), AGORA);
  assert.equal(falta.correcaoPara, 'REALIZADO');
});

test('no último instante do prazo ainda corrige; depois dele, não', () => {
  const limite = '2026-10-07T13:20:00Z';
  assert.equal(acoesComparecimento(item('REALIZADO', { corrigivelAte: limite }),
    new Date(limite)).corrigir, true);
  const depois = acoesComparecimento(item('REALIZADO', { corrigivelAte: limite }),
    new Date(Date.parse(limite) + 1));
  assert.equal(depois.corrigir, false);
  assert.equal(depois.correcaoPara, null);
  assert.equal(depois.prazoEncerrado, true);
  assert.equal(depois.resultadoAtual, 'REALIZADO');
});

test('sem prazo informado a correção não é oferecida nem dada como encerrada', () => {
  for (const corrigivelAte of [null, undefined, 'data invalida']) {
    const acoes = acoesComparecimento(item('REALIZADO', { corrigivelAte }), AGORA);
    assert.equal(acoes.corrigir, false);
    assert.equal(acoes.prazoEncerrado, false);
  }
});

test('nomes de status cobrem os resultados de comparecimento', () => {
  assert.equal(nomeStatus('AGENDADO'), 'Agendado');
  assert.equal(nomeStatus('CONFIRMADO'), 'Confirmado');
  assert.equal(nomeStatus('CANCELADO'), 'Cancelado');
  assert.equal(nomeStatus('REALIZADO'), 'Realizado');
  assert.equal(nomeStatus('NAO_COMPARECEU'), 'Não compareceu');
  assert.equal(nomeStatus('OUTRO'), 'OUTRO');
});

test('atendimento passado sem registro aparece como aguardando registro, nunca como realizado', () => {
  assert.equal(nomeSituacao(item('CONFIRMADO', { pendenteRegistro: true })), 'Aguardando registro');
  assert.equal(nomeSituacao(item('CONFIRMADO')), 'Confirmado');
  assert.equal(nomeSituacao(item('NAO_COMPARECEU')), 'Não compareceu');
});

test('classe da situação segue o padrão estado-<status>', () => {
  assert.equal(classeSituacao(item('AGENDADO', { pendenteRegistro: true })), 'estado-pendente');
  assert.equal(classeSituacao(item('NAO_COMPARECEU')), 'estado-nao-compareceu');
  assert.equal(classeSituacao(item('REALIZADO')), 'estado-realizado');
  assert.equal(classeSituacao(item('CANCELADO')), 'estado-cancelado');
});

test('rótulos, resultado oposto e reconhecimento de resultado', () => {
  assert.equal(rotuloResultado('REALIZADO'), 'Compareceu');
  assert.equal(rotuloResultado('NAO_COMPARECEU'), 'Faltou');
  assert.equal(outroResultado('REALIZADO'), 'NAO_COMPARECEU');
  assert.equal(outroResultado('NAO_COMPARECEU'), 'REALIZADO');
  assert.equal(ehResultado('REALIZADO'), true);
  assert.equal(ehResultado('CONFIRMADO'), false);
});

test('mensagens de sucesso distinguem registro e correção', () => {
  assert.equal(mensagemSucesso('REALIZADO', false), 'Comparecimento registrado.');
  assert.equal(mensagemSucesso('NAO_COMPARECEU', false), 'Falta registrada.');
  assert.equal(mensagemSucesso('REALIZADO', true), 'Registro corrigido para comparecimento.');
  assert.equal(mensagemSucesso('NAO_COMPARECEU', true), 'Registro corrigido para falta.');
});

test('motivo da correção: de 3 a 500 caracteres depois de aparar espaços', () => {
  assert.match(validarMotivo(''), /pelo menos 3/);
  assert.match(validarMotivo(null), /pelo menos 3/);
  assert.match(validarMotivo('  ab  '), /pelo menos 3/);
  assert.equal(validarMotivo(' abc '), null);
  assert.equal(validarMotivo('a'.repeat(500)), null);
  assert.match(validarMotivo('a'.repeat(501)), /até 500/);
  assert.equal(validarMotivo(`  ${'a'.repeat(500)}  `), null);
});

test('observação é opcional e limitada a 500 caracteres', () => {
  assert.equal(validarObservacao(undefined), null);
  assert.equal(validarObservacao(''), null);
  assert.equal(validarObservacao('a'.repeat(500)), null);
  assert.match(validarObservacao('a'.repeat(501)), /até 500/);
  assert.equal(textoOpcional('   '), undefined);
  assert.equal(textoOpcional(null), undefined);
  assert.equal(textoOpcional('  chegou cedo '), 'chegou cedo');
});

test('cada recusa conhecida da API vira mensagem própria', () => {
  const recusa = codigo => falhaComparecimento({ status: 409, error: { codigo, mensagem: 'texto da api' } });
  assert.deepEqual(recusa('COMPARECIMENTO_JA_REGISTRADO'),
    { mensagem: 'Outra pessoa já registrou este atendimento. A agenda foi atualizada.', recarregar: true });
  assert.equal(recusa('PRAZO_CORRECAO_ENCERRADO').mensagem, 'O prazo para corrigir este registro acabou.');
  assert.equal(recusa('AGENDAMENTO_NAO_INICIADO').recarregar, false);
  assert.match(recusa('AGENDAMENTO_CANCELADO').mensagem, /cancelado/);
  assert.match(recusa('COMPARECIMENTO_SEM_MUDANCA').mensagem, /já está registrado/);
  assert.match(recusa('COMPARECIMENTO_NAO_REGISTRADO').mensagem, /não tem registro/);
});

test('recusa desconhecida usa a mensagem da API ou a genérica', () => {
  assert.deepEqual(falhaComparecimento({ status: 400, error: { codigo: 'OUTRO', mensagem: 'motivo invalido' } }),
    { mensagem: 'motivo invalido', recarregar: false });
  assert.equal(falhaComparecimento({ status: 0, error: null }).mensagem,
    'Não foi possível registrar o comparecimento. Tente novamente.');
  assert.equal(falhaComparecimento(null).recarregar, false);
  assert.equal(falhaComparecimento(new Error('rede')).mensagem,
    'Não foi possível registrar o comparecimento. Tente novamente.');
});

test('atendimento que sumiu do alcance da sessão pede recarga', () => {
  assert.deepEqual(falhaComparecimento({ status: 404, error: { mensagem: 'agendamento nao encontrado' } }),
    { mensagem: 'Atendimento não encontrado na sua agenda.', recarregar: true });
});

test('prazo de correção é mostrado no fuso da filial', () => {
  assert.equal(textoPrazoCorrecao('2026-10-07T13:20:00Z', 'America/Sao_Paulo'), 'Correção até 07/10 às 10:20');
  assert.equal(textoPrazoCorrecao('2026-10-07T13:20:00Z', 'America/Manaus'), 'Correção até 07/10 às 09:20');
  assert.equal(textoPrazoCorrecao('2026-10-08T02:30:00Z', 'America/Sao_Paulo'), 'Correção até 07/10 às 23:30');
  assert.equal(textoPrazoCorrecao(null, 'America/Sao_Paulo'), '');
  assert.equal(textoPrazoCorrecao('invalida', 'America/Sao_Paulo'), '');
});

test('resposta da API atualiza o item da agenda sem perder os outros campos', () => {
  const { aplicarRegistro } = carregarTs('src/app/comparecimento-acoes.ts');
  const daAgenda = { id: 7, inicio: '2026-10-05T10:00:00', servico: 'Corte', cliente: 'Joana',
    status: 'CONFIRMADO', pendenteRegistro: true, registradoEm: null, observacao: null, corrigivelAte: null };
  const resposta = { id: 7, status: 'REALIZADO', pendenteRegistro: false, registradoEm: '2026-10-05T13:20:00Z',
    observacao: 'pontual', corrigivelAte: '2026-10-07T13:20:00Z', servicoNome: 'Outro nome' };
  assert.deepEqual(aplicarRegistro(daAgenda, resposta), { ...daAgenda, status: 'REALIZADO',
    pendenteRegistro: false, registradoEm: '2026-10-05T13:20:00Z', observacao: 'pontual',
    corrigivelAte: '2026-10-07T13:20:00Z' });
  assert.equal(daAgenda.status, 'CONFIRMADO');
});

test('resposta de outro atendimento não altera o item', () => {
  const { aplicarRegistro, aplicarRegistroNaLista } = carregarTs('src/app/comparecimento-acoes.ts');
  const a = { id: 1, status: 'AGENDADO', pendenteRegistro: true };
  const b = { id: 2, status: 'AGENDADO', pendenteRegistro: true };
  assert.equal(aplicarRegistro(a, { id: 2, status: 'REALIZADO' }), a);
  const lista = aplicarRegistroNaLista([a, b], { id: 2, status: 'NAO_COMPARECEU' });
  assert.equal(lista[0], a);
  assert.deepEqual(lista[1], { id: 2, status: 'NAO_COMPARECEU', pendenteRegistro: false,
    registradoEm: null, observacao: null, corrigivelAte: null });
});

test('agenda da recepção mostra o bloco de comparecimento só para pendentes e registrados', () => {
  const { mostraComparecimento } = carregarTs('src/app/comparecimento-acoes.ts');
  assert.equal(mostraComparecimento(item('AGENDADO', { pendenteRegistro: true })), true);
  assert.equal(mostraComparecimento(item('CONFIRMADO', { pendenteRegistro: true })), true);
  assert.equal(mostraComparecimento(item('REALIZADO')), true);
  assert.equal(mostraComparecimento(item('NAO_COMPARECEU')), true);
  assert.equal(mostraComparecimento(item('AGENDADO')), false);
  assert.equal(mostraComparecimento(item('CONFIRMADO')), false);
  assert.equal(mostraComparecimento(item('CANCELADO')), false);
  assert.equal(mostraComparecimento(item('CANCELADO', { pendenteRegistro: true })), false);
});
