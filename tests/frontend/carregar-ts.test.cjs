const assert = require('node:assert/strict');
const path = require('node:path');
const test = require('node:test');
const { carregarTs, transpilar, raizFrontend } = require('./carregar-ts.cjs');

const fixtures = path.join(__dirname, 'fixtures');

function mapaEmbutido(codigo) {
  const marcador = '//# sourceMappingURL=data:application/json;base64,';
  const inicio = codigo.lastIndexOf(marcador);
  assert.notEqual(inicio, -1, 'o codigo transpilado deve trazer o source map embutido');
  const base64 = codigo.slice(inicio + marcador.length).trim();
  return JSON.parse(Buffer.from(base64, 'base64').toString('utf8'));
}

test('carrega um arquivo .ts e remove as anotacoes de tipo', () => {
  const { aplicarDesconto, TAXA_PADRAO } = carregarTs(path.join(fixtures, 'preco-base.ts'));
  assert.deepEqual(aplicarDesconto({ valor: 80, moeda: 'BRL' }, 25), { valor: 60, moeda: 'BRL' });
  assert.equal(TAXA_PADRAO, 0.1);
});

test('resolve imports relativos entre arquivos .ts', () => {
  const { precoFinal } = carregarTs(path.join(fixtures, 'preco-com-import.ts'));
  assert.deepEqual(precoFinal(50, 10), { valor: 45.1, moeda: 'BRL' });
});

test('caminho relativo parte de src/frontend', () => {
  const relativo = carregarTs('src/app/data-apresentacao.ts');
  const absoluto = carregarTs(path.join(raizFrontend, 'src/app/data-apresentacao.ts'));
  assert.equal(relativo, absoluto);
  assert.equal(typeof relativo.formatarData, 'function');
});

test('recusa arquivo que nao e .ts', () => {
  assert.throws(() => carregarTs('src/app/inexistente.js'), {
    name: 'TypeError',
    message: /espera um arquivo \.ts/
  });
});

test('erro de sintaxe informa o arquivo em vez de executar codigo quebrado', () => {
  const arquivo = path.join(fixtures, 'sintaxe-invalida.ts');
  assert.throws(() => carregarTs(arquivo), error => {
    assert.equal(error.name, 'SyntaxError');
    assert.match(error.message, /sintaxe-invalida\.ts/);
    return true;
  });
});

test('source map embutido aponta para o .ts original com o codigo-fonte', () => {
  const arquivo = path.join(fixtures, 'preco-base.ts');
  const mapa = mapaEmbutido(transpilar(arquivo));
  assert.equal(mapa.version, 3);
  assert.deepEqual(mapa.sources.map(fonte => path.basename(fonte)), ['preco-base.ts']);
  assert.match(mapa.sourcesContent[0], /export function aplicarDesconto\(preco: Preco/);
  assert.ok(mapa.mappings.length > 0);
});
