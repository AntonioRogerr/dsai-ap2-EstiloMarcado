const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  formularioVazio, formularioDaVersao, instanteLocal, propostaDoFormulario, bonusVazio, opcoesPorFilial
} = carregarTs('src/app/fidelidade-regras.ts');

const formulario = (campos = {}) => ({ ...formularioVazio(), pontosPorAtendimento: 10, ...campos });
const bonus = (servicoId, variacaoId, pontos) => ({ ...bonusVazio(), servicoId, variacaoId, pontos });

const versao = {
  numero: 2, situacao: 'VIGENTE', vigenteDesde: '2026-11-01T03:00:00Z', vigenteAte: null, programaAtivo: true,
  pontosPorAtendimento: 10, pontosPorFaixa: 1, valorDaFaixa: 10, limitePorAtendimento: 200,
  bonus: [{ servicoId: 4, servicoNome: 'Corte', variacaoId: 9, variacaoNome: 'Degradê', categoriaId: null,
    categoriaNome: null, pontos: 15 },
  { servicoId: null, servicoNome: null, variacaoId: null, variacaoNome: null, categoriaId: 2, categoriaNome: 'Cabelo',
    pontos: 3 }],
  motivo: 'Lançamento', criadaPor: 'Ana', criadaEm: '2026-10-20T12:00:00Z', canceladaPor: null, canceladaEm: null
};

test('formulário vazio começa agora, ativo e sem nada', () => {
  assert.deepEqual(formularioVazio(), {
    comecarAgora: true, vigenteDesde: '', programaAtivo: true, pontosPorAtendimento: null, pontosPorFaixa: null,
    valorDaFaixa: null, limitePorAtendimento: null, bonus: [], motivo: ''
  });
});

test('formulário a partir de uma versão copia a configuração, mas não o início nem o motivo', () => {
  const f = formularioDaVersao(versao);
  assert.equal(f.comecarAgora, true);
  assert.equal(f.motivo, '');
  assert.equal(f.pontosPorFaixa, 1);
  assert.equal(f.limitePorAtendimento, 200);
  assert.deepEqual(f.bonus, [{ alvo: 'SERVICO', servicoId: 4, variacaoId: 9, categoriaId: null, pontos: 15 },
    { alvo: 'CATEGORIA', servicoId: null, variacaoId: null, categoriaId: 2, pontos: 3 }]);
});

test('formulário a partir de uma versão troca zeros por campos vazios', () => {
  const f = formularioDaVersao({ ...versao, pontosPorAtendimento: 0, pontosPorFaixa: 0, valorDaFaixa: null });
  assert.equal(f.pontosPorAtendimento, null);
  assert.equal(f.pontosPorFaixa, null);
});

test('instante local vira ISO pela hora do navegador', () => {
  assert.equal(instanteLocal('2026-12-01T09:30'), new Date(2026, 11, 1, 9, 30).toISOString());
});

test('instante local inválido é null', () => {
  for (const valor of ['', '2026-12-01', '01/12/2026 09:30', '2026-13-01T09:30', '2026-12-01T9:30']) {
    assert.equal(instanteLocal(valor), null, valor);
  }
});

test('proposta leva só o que foi preenchido', () => {
  assert.deepEqual(propostaDoFormulario(formulario({ motivo: '  ' })), { programaAtivo: true, pontosPorAtendimento: 10 });
});

test('proposta completa com início, faixa, teto, bônus e motivo aparado', () => {
  assert.deepEqual(propostaDoFormulario(formulario({
    comecarAgora: false, vigenteDesde: '2026-12-01T00:00', pontosPorFaixa: 2, valorDaFaixa: 25,
    limitePorAtendimento: 50, motivo: ' Natal ',
    bonus: [bonus(4, null, 5), bonus(4, 9, 15), { ...bonusVazio('CATEGORIA'), categoriaId: 2, pontos: 3 }]
  })), {
    programaAtivo: true, vigenteDesde: new Date(2026, 11, 1, 0, 0).toISOString(), motivo: 'Natal',
    pontosPorAtendimento: 10, pontosPorFaixa: 2, valorDaFaixa: 25, limitePorAtendimento: 50,
    bonus: [{ servicoId: 4, pontos: 5 }, { servicoId: 4, variacaoId: 9, pontos: 15 }, { categoriaId: 2, pontos: 3 }]
  });
});

test('proposta ignora o valor da faixa sem pontos por faixa', () => {
  assert.deepEqual(propostaDoFormulario(formulario({ valorDaFaixa: 10 })),
    { programaAtivo: true, pontosPorAtendimento: 10 });
});

test('proposta de pausa leva só início e motivo', () => {
  assert.deepEqual(propostaDoFormulario(formulario({ programaAtivo: false, motivo: 'Reforma', limitePorAtendimento: 9,
    bonus: [bonus(4, null, 5)] })), { programaAtivo: false, motivo: 'Reforma' });
});

test('opções de uma filial só com o nome, em ordem alfabética', () => {
  assert.deepEqual(opcoesPorFilial([{ nome: 'Centro', itens: [{ id: 2, nome: 'Escova' }, { id: 1, nome: 'Corte' }] }]),
    [{ id: 1, nome: 'Corte' }, { id: 2, nome: 'Escova' }]);
});

test('opções de várias filiais levam a filial no nome', () => {
  assert.deepEqual(opcoesPorFilial([
    { nome: 'Centro', itens: [{ id: 1, nome: 'Corte' }] },
    { nome: 'Bairro', itens: [{ id: 7, nome: 'Corte' }, { id: 8, nome: 'Barba' }] },
    { nome: 'Vazia', itens: [] }
  ]), [{ id: 8, nome: 'Barba (Bairro)' }, { id: 7, nome: 'Corte (Bairro)' }, { id: 1, nome: 'Corte (Centro)' }]);
});

test('bônus vazio é de serviço, a não ser que se peça a categoria', () => {
  assert.deepEqual(bonusVazio(), { alvo: 'SERVICO', servicoId: null, variacaoId: null, categoriaId: null, pontos: null });
  assert.equal(bonusVazio('CATEGORIA').alvo, 'CATEGORIA');
});

test('bônus de categoria na proposta não leva serviço nem variação que sobraram no formulário', () => {
  const sobra = { alvo: 'CATEGORIA', servicoId: 4, variacaoId: 9, categoriaId: 2, pontos: 3 };
  assert.deepEqual(propostaDoFormulario(formulario({ bonus: [sobra] })).bonus, [{ categoriaId: 2, pontos: 3 }]);
});
