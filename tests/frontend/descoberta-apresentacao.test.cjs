const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const { carregarTs, raizFrontend } = require('./carregar-ts.cjs');

const { textoCorrespondencias, CORRESPONDENCIAS_VISIVEIS } = carregarTs('src/app/descoberta-apresentacao.ts');

test('sem correspondências o cartão não mostra a linha', () => {
  for (const vazio of [null, undefined, [], ['  ', '']]) {
    assert.equal(textoCorrespondencias(vazio), null, JSON.stringify(vazio));
  }
});

test('lista uma, duas ou três correspondências com "e" antes da última', () => {
  assert.equal(textoCorrespondencias(['Corte · Degradê']), 'Encontrado em: Corte · Degradê');
  assert.equal(textoCorrespondencias(['Barba', 'Barba completa']), 'Encontrado em: Barba e Barba completa');
  assert.equal(textoCorrespondencias(['Cabelo', 'Corte', 'Corte · Social']),
    'Encontrado em: Cabelo, Corte e Corte · Social');
});

test('acima de três mostra as primeiras e quantas faltam', () => {
  assert.equal(CORRESPONDENCIAS_VISIVEIS, 3);
  assert.equal(textoCorrespondencias(['A1', 'B2', 'C3', 'D4', 'E5']), 'Encontrado em: A1, B2, C3 e mais 2');
});

test('ignora itens vazios antes de contar', () => {
  assert.equal(textoCorrespondencias([' Corte ', '', 'Barba']), 'Encontrado em: Corte e Barba');
});

test('cartão da descoberta usa a linha e o campo de busca cita serviços', () => {
  const componente = readFileSync(path.join(raizFrontend, 'src/app/filiais-publicas.component.ts'), 'utf8');
  assert.match(componente, /textoCorrespondencias\(filial\.correspondencias\)/);
  assert.match(componente, /Buscar filial, salão ou serviço/);
  const servico = readFileSync(path.join(raizFrontend, 'src/app/filial-descoberta.service.ts'), 'utf8');
  assert.match(servico, /correspondencias: string\[\];/);
});
