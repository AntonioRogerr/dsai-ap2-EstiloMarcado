const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const { lerRascunho, retornoRevisaoSeguro, chaveIdempotencia, limparChaveIdempotencia } = carregarTs('src/app/agendamento-rascunho.ts');

function parametros(valores) {
  const url = new URLSearchParams(valores);
  return { get: chave => url.get(chave), getAll: chave => url.getAll(chave) };
}

function escolha(criadoEm = Date.now()) {
  return parametros({ servicoId: '20', profissionalId: '30', inicio: '2026-10-20T14:00:00',
    criadoEm: String(criadoEm) });
}

test('aceita somente rascunho recente e com IDs e data válidos', () => {
  assert.equal(lerRascunho('10', escolha())?.profissionalId, 30);
  assert.equal(lerRascunho('10', escolha(Date.now() - 31 * 60_000)), null);
  assert.equal(lerRascunho('10', parametros({ servicoId: '20', profissionalId: '30',
    inicio: '2026-02-30T14:00:00', criadoEm: String(Date.now()) })), null);
  assert.equal(lerRascunho('10', parametros('servicoId=20&servicoId=21&profissionalId=30'
    + '&inicio=2026-10-20T14%3A00%3A00&criadoEm=' + Date.now())), null);
});

test('retorno após autenticação aceita revisão, checkout e autorização internos', () => {
  const interno = '/unidades/10/revisar?servicoId=20&profissionalId=30'
    + '&inicio=2026-10-20T14%3A00%3A00&criadoEm=' + Date.now();
  assert.equal(retornoRevisaoSeguro(interno), interno);
  assert.equal(retornoRevisaoSeguro('https://evil.example' + interno), null);
  assert.equal(retornoRevisaoSeguro('//evil.example' + interno), null);
  assert.equal(retornoRevisaoSeguro('/administracao/estabelecimento'), null);
  assert.equal(retornoRevisaoSeguro(interno + '&token=abc'), null);
  const checkout = '/checkout#t=' + 'a'.repeat(43);
  assert.equal(retornoRevisaoSeguro(checkout), checkout);
  assert.equal(retornoRevisaoSeguro('/checkout#t=curto'), null);
  const oauth = '/oauth/authorize?client_id=em-1&state=abc&code_challenge=xyz&redirect_uri=http%3A%2F%2F127.0.0.1%3A1234%2Fcb';
  assert.equal(retornoRevisaoSeguro(oauth), oauth);
  assert.equal(retornoRevisaoSeguro('//evil.example/oauth/authorize?' + oauth.split('?')[1]), null);
});

test('repetição usa a mesma chave e conclusão a limpa', () => {
  const dados = { unidadeId: 10, servicoId: 20, profissionalId: 30,
    preferenciaId: null, inicio: '2026-10-20T14:00:00', criadoEm: Date.now() };
  const memoria = new Map();
  global.sessionStorage = {
    getItem: chave => memoria.get(chave) ?? null,
    setItem: (chave, valor) => memoria.set(chave, valor),
    removeItem: chave => memoria.delete(chave)
  };
  global.crypto = require('node:crypto').webcrypto;
  const primeira = chaveIdempotencia(dados);
  assert.match(primeira, /^[0-9a-f-]{36}$/);
  assert.equal(chaveIdempotencia(dados), primeira);
  limparChaveIdempotencia(dados);
  assert.notEqual(chaveIdempotencia(dados), primeira);
});
