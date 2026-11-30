const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  formularioVazio, formularioDaVersao, instanteLocal, propostaDoFormulario
} = carregarTs('src/app/fidelidade-regras.ts');

const formulario = (campos = {}) => ({ ...formularioVazio(), pontosPorAtendimento: 10, ...campos });

const versao = {
  numero: 2, situacao: 'VIGENTE', vigenteDesde: '2026-11-01T03:00:00Z', vigenteAte: null, programaAtivo: true,
  pontosPorAtendimento: 10, pontosPorFaixa: 1, valorDaFaixa: 10, limitePorAtendimento: 200,
  bonus: [{ servicoId: 4, servicoNome: 'Corte', variacaoId: 9, variacaoNome: 'Degradê', pontos: 15 }],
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
  assert.deepEqual(f.bonus, [{ servicoId: 4, variacaoId: 9, pontos: 15 }]);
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
    bonus: [{ servicoId: 4, variacaoId: null, pontos: 5 }, { servicoId: 4, variacaoId: 9, pontos: 15 }]
  })), {
    programaAtivo: true, vigenteDesde: new Date(2026, 11, 1, 0, 0).toISOString(), motivo: 'Natal',
    pontosPorAtendimento: 10, pontosPorFaixa: 2, valorDaFaixa: 25, limitePorAtendimento: 50,
    bonus: [{ servicoId: 4, pontos: 5 }, { servicoId: 4, variacaoId: 9, pontos: 15 }]
  });
});

test('proposta ignora o valor da faixa sem pontos por faixa', () => {
  assert.deepEqual(propostaDoFormulario(formulario({ valorDaFaixa: 10 })),
    { programaAtivo: true, pontosPorAtendimento: 10 });
});

test('proposta de pausa leva só início e motivo', () => {
  assert.deepEqual(propostaDoFormulario(formulario({ programaAtivo: false, motivo: 'Reforma', limitePorAtendimento: 9,
    bonus: [{ servicoId: 4, variacaoId: null, pontos: 5 }] })), { programaAtivo: false, motivo: 'Reforma' });
});

test('opções de serviço de uma filial só com o nome, em ordem alfabética', () => {
  const { opcoesDeServico } = carregarTs('src/app/fidelidade-regras.ts');
  assert.deepEqual(opcoesDeServico([{ nome: 'Centro', servicos: [{ id: 2, nome: 'Escova' }, { id: 1, nome: 'Corte' }] }]),
    [{ id: 1, nome: 'Corte' }, { id: 2, nome: 'Escova' }]);
});

test('opções de serviço de várias filiais levam a filial no nome', () => {
  const { opcoesDeServico } = carregarTs('src/app/fidelidade-regras.ts');
  assert.deepEqual(opcoesDeServico([
    { nome: 'Centro', servicos: [{ id: 1, nome: 'Corte' }] },
    { nome: 'Bairro', servicos: [{ id: 7, nome: 'Corte' }, { id: 8, nome: 'Barba' }] },
    { nome: 'Vazia', servicos: [] }
  ]), [{ id: 8, nome: 'Barba (Bairro)' }, { id: 7, nome: 'Corte (Bairro)' }, { id: 1, nome: 'Corte (Centro)' }]);
});
