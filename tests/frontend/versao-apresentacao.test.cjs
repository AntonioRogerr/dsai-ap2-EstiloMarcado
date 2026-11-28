const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const { carregarTs, raizFrontend } = require('./carregar-ts.cjs');

const { shaCurto, textoVersao, detalheVersao } = carregarTs('src/app/versao-apresentacao.ts');

const SHA = 'efa50b9c2b1d4e6f8a0b1c2d3e4f5a6b7c8d9e0f';
const versao = { commit: SHA, dataBuild: '2026-11-28T16:23:41.575Z', versaoSchema: '18' };

test('rodapé mostra os sete primeiros caracteres do SHA', () => {
  assert.equal(shaCurto(SHA), 'efa50b9');
  assert.equal(shaCurto(`  ${SHA}\n`), 'efa50b9');
  assert.equal(textoVersao(versao), 'versão efa50b9');
});

test('commit desconhecido, vazio ou que não é SHA vira versão desconhecida', () => {
  for (const commit of ['desconhecido', '', '   ', 'abc12', 'zzzzzzz', null, undefined]) {
    assert.equal(shaCurto(commit), null, String(commit));
    assert.equal(textoVersao({ ...versao, commit }), 'versão desconhecida', String(commit));
  }
});

test('falha ao consultar a API também mostra versão desconhecida', () => {
  assert.equal(textoVersao(null), 'versão desconhecida');
  assert.equal(detalheVersao(null), 'Versão indisponível');
});

test('detalhe traz o SHA completo, a data do build em UTC e o schema', () => {
  assert.equal(detalheVersao(versao), `Commit ${SHA} · build 28/11/2026 às 16:23 UTC · schema V18`);
});

test('detalhe omite data e schema ausentes e não repete commit inválido', () => {
  assert.equal(detalheVersao({ commit: 'desconhecido', dataBuild: null, versaoSchema: null }),
    'Commit desconhecido');
  assert.equal(detalheVersao({ commit: SHA, dataBuild: null, versaoSchema: '200' }),
    `Commit ${SHA} · schema V200`);
});

test('rodapé público e rodapé da barra lateral exibem a versão', () => {
  const app = readFileSync(path.join(raizFrontend, 'src/app/app.component.ts'), 'utf8');
  const lateral = app.slice(app.indexOf('class="sidebar-footer"'), app.indexOf('</aside>'));
  const publico = app.slice(app.indexOf('class="public-footer-bottom"'), app.indexOf('</footer>'));
  assert.match(lateral, /<app-versao-rodape \/>/);
  assert.match(publico, /<app-versao-rodape \/>/);
  assert.match(app, /imports: \[[^\]]*VersaoRodapeComponent[^\]]*\]/);
});
