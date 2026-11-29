const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const { carregarTs, raizFrontend } = require('./carregar-ts.cjs');

const { imagemDaVariacao, recomendacoesDaVariacao, IMAGEM_SEM_FOTO } = carregarTs('src/app/variacao-apresentacao.ts');

const capa = {
  fotoId: 77, url: '/api/fotos/77/conteudo', urlMiniatura: '/api/fotos/77/miniatura',
  textoAlternativo: ' Degradê baixo visto de lado ',
};

test('variação com capa lista a miniatura e amplia a original, com o texto alternativo dela', () => {
  assert.deepEqual(imagemDaVariacao('Degradê', capa), {
    src: '/api/fotos/77/miniatura', srcAmpliada: '/api/fotos/77/conteudo',
    alt: 'Degradê baixo visto de lado', temFoto: true,
  });
});

test('miniatura ausente ou fora do formato cai para a foto original', () => {
  for (const urlMiniatura of [undefined, '', 'https://exemplo.test/mini', '/api/fotos/77/miniatura.jpg']) {
    const imagem = imagemDaVariacao('Degradê', { ...capa, urlMiniatura });
    assert.equal(imagem.src, '/api/fotos/77/conteudo', String(urlMiniatura));
    assert.equal(imagem.temFoto, true);
  }
});

test('sem capa mostra a imagem substituta citando a variação', () => {
  for (const vazia of [null, undefined]) {
    assert.deepEqual(imagemDaVariacao('Social', vazia),
      { src: IMAGEM_SEM_FOTO, srcAmpliada: IMAGEM_SEM_FOTO, alt: 'Sem foto de Social', temFoto: false });
  }
  assert.equal(imagemDaVariacao('   ', null).alt, 'Sem foto de opção de corte');
});

test('URL fora do formato da API nunca vai para o src', () => {
  for (const url of ['https://exemplo.test/foto.jpg', '//exemplo.test/api/fotos/1/conteudo',
    'javascript:alert(1)', '/api/fotos/1/conteudo?x=1', '/api/fotos/abc/conteudo', '/api/fotos/1/conteudo.jpg']) {
    const imagem = imagemDaVariacao('Degradê', { ...capa, url });
    assert.equal(imagem.src, IMAGEM_SEM_FOTO, url);
    assert.equal(imagem.srcAmpliada, IMAGEM_SEM_FOTO, url);
    assert.equal(imagem.temFoto, false, url);
  }
});

test('capa sem texto alternativo usa a substituta, para nunca exibir imagem sem alt', () => {
  assert.equal(imagemDaVariacao('Degradê', { ...capa, textoAlternativo: '  ' }).temFoto, false);
});

test('recomendações saem com rótulo e sem linhas vazias', () => {
  assert.deepEqual(recomendacoesDaVariacao({ indicadoPara: ' cabelos lisos ', manutencao: 'retoque a cada 3 semanas' }),
    ['Indicado para: cabelos lisos', 'Manutenção: retoque a cada 3 semanas']);
  assert.deepEqual(recomendacoesDaVariacao({ indicadoPara: null, manutencao: '  ' }), []);
  assert.deepEqual(recomendacoesDaVariacao({ manutencao: 'a cada 15 dias' }), ['Manutenção: a cada 15 dias']);
});

test('a imagem substituta existe e se descreve para leitores de tela', () => {
  const svg = readFileSync(path.join(raizFrontend, 'public', IMAGEM_SEM_FOTO), 'utf8');
  assert.match(svg, /^<svg[^>]+role="img"/);
  assert.match(svg, /<title id="titulo">[^<]+<\/title>/);
});
