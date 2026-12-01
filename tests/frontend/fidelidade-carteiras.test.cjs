const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  rotuloDoTipo, FILTROS_DO_EXTRATO, pontosDoLancamento, descricaoDoLancamento, vencimentoDoLancamento,
  textoDaValidade, avisoDeVencimento, textoDoSaldo, validadeDoCampo, ajusteVazio, errosDoAjuste, pedidoDoAjuste,
  textoDaPagina, agruparPorDia, mensagemDoAjuste, resumoDosVencimentos, PRAZOS_DE_VENCIMENTO, telefoneLegivel,
  linhaDoVencimento, textoDosPontosDoAtendimento, linhasDosLancamentosDoAtendimento, urlDoExtratoCsv,
  urlDosLancamentosCsv
} = carregarTs('src/app/fidelidade-carteiras.ts');

const local = (...partes) => new Date(...partes).toISOString();

const item = (campos = {}) => ({
  id: 1, tipo: 'CREDITO', origem: 'ATENDIMENTO', pontos: 20, saldoApos: 20, ocorridoEm: local(2026, 9, 5, 11, 0),
  motivo: null, venceEm: null, atendimento: { id: 7, servicoNome: 'Corte', inicio: local(2026, 9, 5, 10, 0) },
  versao: 1, autorNome: null, ...campos
});

const ajuste = (campos = {}) => ({ ...ajusteVazio(), ...campos });

test('rótulo e classe de cada tipo de lançamento', () => {
  assert.deepEqual(rotuloDoTipo('CREDITO'), { texto: 'Crédito', classe: 'badge-credito' });
  assert.deepEqual(rotuloDoTipo('DEBITO'), { texto: 'Débito', classe: 'badge-debito' });
  assert.deepEqual(rotuloDoTipo('ESTORNO'), { texto: 'Estorno', classe: 'badge-estorno' });
  assert.deepEqual(rotuloDoTipo('EXPIRACAO'), { texto: 'Expiração', classe: 'badge-expiracao' });
});

test('filtro do extrato começa por todos e traz os quatro tipos', () => {
  assert.deepEqual(FILTROS_DO_EXTRATO.map(f => f.valor), ['', 'CREDITO', 'DEBITO', 'ESTORNO', 'EXPIRACAO']);
  assert.equal(FILTROS_DO_EXTRATO[0].texto, 'Todos os lançamentos');
});

test('pontos do lançamento com sinal', () => {
  assert.equal(pontosDoLancamento(20), '+20 pontos');
  assert.equal(pontosDoLancamento(-1), '−1 ponto');
  assert.equal(pontosDoLancamento(-12500), '−12.500 pontos');
});

test('crédito de atendimento mostra o serviço, a hora local e a versão da regra', () => {
  assert.equal(descricaoDoLancamento(item()), 'Corte em 05/10/2026 às 10:00 · regra versão 1');
  assert.equal(descricaoDoLancamento(item({ versao: null })), 'Corte em 05/10/2026 às 10:00');
});

test('estorno explica que o atendimento virou falta', () => {
  assert.equal(descricaoDoLancamento(item({ tipo: 'ESTORNO', pontos: -20 })),
    'Estorno: Corte em 05/10/2026 às 10:00 foi corrigido para falta · regra versão 1');
});

test('ajuste mostra o autor quando a equipe vê e o motivo', () => {
  const manual = item({ origem: 'AJUSTE', atendimento: null, versao: null, motivo: 'Cortesia' });
  assert.equal(descricaoDoLancamento({ ...manual, autorNome: 'Marta' }), 'Ajuste manual por Marta: Cortesia');
  assert.equal(descricaoDoLancamento(manual), 'Ajuste manual: Cortesia');
  assert.equal(descricaoDoLancamento({ ...manual, motivo: null }), 'Ajuste manual');
});

test('expiração diz que os pontos venceram', () => {
  assert.equal(descricaoDoLancamento(item({ tipo: 'EXPIRACAO', origem: 'VALIDADE', atendimento: null })),
    'Pontos vencidos sem uso');
});

test('só o crédito com lote que vence mostra o vencimento', () => {
  const vence = local(2026, 11, 30, 9, 0);
  assert.equal(vencimentoDoLancamento(item({ venceEm: vence })), 'Vence em 30/12/2026 às 09:00');
  assert.equal(vencimentoDoLancamento(item()), null);
  assert.equal(vencimentoDoLancamento(item({ tipo: 'DEBITO', venceEm: vence })), null);
});

test('texto da validade no singular, no plural e sem vencimento', () => {
  assert.equal(textoDaValidade({ dias: null }), 'Os pontos não vencem.');
  assert.equal(textoDaValidade({ dias: 1 }), 'Os pontos vencem 1 dia depois do crédito.');
  assert.equal(textoDaValidade({ dias: 180 }), 'Os pontos vencem 180 dias depois do crédito.');
});

test('aviso de vencimento só quando há pontos vencendo', () => {
  assert.equal(avisoDeVencimento({ vencendo: 0, proximoVencimento: null }), null);
  assert.equal(avisoDeVencimento({ vencendo: 20, proximoVencimento: local(2026, 10, 4, 8, 30) }),
    '20 pontos vencem nos próximos 30 dias; o primeiro lote vence em 04/11/2026 às 08:30.');
  assert.equal(avisoDeVencimento({ vencendo: 1, proximoVencimento: null }), '1 ponto vence nos próximos 30 dias.');
});

test('saldo negativo explica o estorno', () => {
  assert.equal(textoDoSaldo(35), '35 pontos');
  assert.equal(textoDoSaldo(0), '0 pontos');
  assert.equal(textoDoSaldo(-15), '-15 pontos (estorno de pontos já usados)');
});

test('validade vazia é sem vencimento e números fora da faixa são recusados', () => {
  assert.deepEqual(validadeDoCampo('  '), { dias: null });
  assert.deepEqual(validadeDoCampo('180'), { dias: 180 });
  assert.deepEqual(validadeDoCampo('1'), { dias: 1 });
  assert.deepEqual(validadeDoCampo('1825'), { dias: 1825 });
  for (const invalido of ['0', '1826', '-3', '2.5', 'trinta']) {
    assert.ok('erro' in validadeDoCampo(invalido), invalido);
  }
});

test('ajuste válido não tem erros', () => {
  assert.deepEqual(errosDoAjuste(ajuste({ pontos: 50, motivo: 'Cortesia' }), 0), []);
  assert.deepEqual(errosDoAjuste(ajuste({ tipo: 'DEBITO', pontos: 35, motivo: 'Troca' }), 35), []);
});

test('pontos do ajuste precisam ser inteiros de 1 a 100.000', () => {
  for (const valor of [null, 0, -1, 2.5, 100001]) {
    assert.deepEqual(errosDoAjuste(ajuste({ pontos: valor, motivo: 'Cortesia' }), 10),
      ['Pontos: um número inteiro de 1 a 100.000.'], String(valor));
  }
  assert.deepEqual(errosDoAjuste(ajuste({ pontos: 100000, motivo: 'Cortesia' }), 0), []);
});

test('débito não passa do saldo conhecido', () => {
  assert.deepEqual(errosDoAjuste(ajuste({ tipo: 'DEBITO', pontos: 36, motivo: 'Troca' }), 35),
    ['O débito passa do saldo de 35 pontos.']);
  assert.deepEqual(errosDoAjuste(ajuste({ tipo: 'DEBITO', pontos: 1, motivo: 'Troca' }), -15),
    ['O débito passa do saldo de 0 pontos.']);
});

test('motivo do ajuste de 3 a 500 caracteres, sem contar os espaços das pontas', () => {
  assert.deepEqual(errosDoAjuste(ajuste({ pontos: 5, motivo: '  ab  ' }), 0), ['Motivo: de 3 a 500 caracteres.']);
  assert.deepEqual(errosDoAjuste(ajuste({ pontos: 5, motivo: 'x'.repeat(501) }), 0), ['Motivo: de 3 a 500 caracteres.']);
  assert.deepEqual(errosDoAjuste(ajuste({ pontos: 5, motivo: 'x'.repeat(500) }), 0), []);
  assert.equal(errosDoAjuste(ajuste(), 0).length, 2);
});

test('pedido do ajuste leva o motivo sem espaços nas pontas', () => {
  assert.deepEqual(pedidoDoAjuste(ajuste({ tipo: 'DEBITO', pontos: 8, motivo: '  Troca  ' })),
    { tipo: 'DEBITO', pontos: 8, motivo: 'Troca' });
});

test('confirmação do ajuste com o saldo novo', () => {
  assert.equal(mensagemDoAjuste({ pontos: 15, saldoApos: 35 }), 'Ajuste lançado: +15 pontos. Saldo agora: 35 pontos.');
  assert.equal(mensagemDoAjuste({ pontos: -1, saldoApos: 0 }), 'Ajuste lançado: −1 ponto. Saldo agora: 0 pontos.');
});

test('resumo da lista de pontos a vencer', () => {
  assert.equal(resumoDosVencimentos({ dias: 30, total: 0, pontos: 0 }),
    'Nenhum cliente tem pontos vencendo nos próximos 30 dias.');
  assert.equal(resumoDosVencimentos({ dias: 7, total: 1, pontos: 1 }), '1 ponto de 1 cliente vence nos próximos 7 dias.');
  assert.equal(resumoDosVencimentos({ dias: 90, total: 1200, pontos: 35000 }),
    '35.000 pontos de 1.200 clientes vencem nos próximos 90 dias.');
});

test('prazos oferecidos na lista', () => {
  assert.deepEqual(PRAZOS_DE_VENCIMENTO, [7, 15, 30, 60, 90]);
});

test('telefone legível com e sem nono dígito', () => {
  assert.equal(telefoneLegivel('91999990000'), '(91) 99999-0000');
  assert.equal(telefoneLegivel('(91) 3222-1100'), '(91) 3222-1100');
  assert.equal(telefoneLegivel('9132221100'), '(91) 3222-1100');
  assert.equal(telefoneLegivel('+55 91 99999-0000'), '+55 91 99999-0000');
  assert.equal(telefoneLegivel(null), null);
  assert.equal(telefoneLegivel(''), null);
});

test('linha do cliente com pontos a vencer', () => {
  assert.equal(linhaDoVencimento({ clienteId: 1, clienteNome: 'Lia', telefoneContato: null, pontos: 8,
    primeiroVencimento: local(2026, 9, 11, 9, 0), saldo: 30 }), '8 pontos até 11/10/2026 às 09:00 · saldo 30 pontos');
});

const doAtendimento = (campos = {}) => ({
  previstos: { motivo: 'PONTUADO', tetoAplicado: false, bruto: 20, total: 20, versao: 1 },
  situacao: 'CREDITADO', creditado: 20,
  lancamentos: [{ id: 1, tipo: 'CREDITO', pontos: 20, ocorridoEm: local(2026, 9, 5, 11, 0), versao: 1 }],
  ...campos
});

test('pontos do atendimento creditados, com a versão da regra', () => {
  assert.equal(textoDosPontosDoAtendimento(doAtendimento()), '20 pontos na carteira do cliente pela regra versão 1.');
  assert.equal(textoDosPontosDoAtendimento(doAtendimento({ previstos: { ...doAtendimento().previstos, versao: null } })),
    '20 pontos na carteira do cliente.');
});

test('pontos do atendimento estornados ou aguardando o crédito', () => {
  assert.equal(textoDosPontosDoAtendimento(doAtendimento({ situacao: 'ESTORNADO', creditado: 0 })),
    'Os pontos foram estornados porque o registro foi corrigido para falta.');
  assert.equal(textoDosPontosDoAtendimento(doAtendimento({ situacao: 'AGUARDANDO', creditado: 0, lancamentos: [] })),
    '20 pontos previstos ainda não entraram na carteira; o sistema tenta de novo automaticamente.');
});

test('sem crédito, a explicação vem do motivo do cálculo', () => {
  const semCredito = motivo => textoDosPontosDoAtendimento(doAtendimento({ situacao: 'SEM_CREDITO', creditado: 0,
    lancamentos: [], previstos: { motivo, tetoAplicado: false, bruto: 0, total: 0, versao: null } }));
  for (const motivo of ['NAO_REALIZADO', 'SEM_REGRA', 'PROGRAMA_PAUSADO', 'SEM_PONTOS']) {
    assert.ok(semCredito(motivo).length > 0, motivo);
  }
  assert.notEqual(semCredito('NAO_REALIZADO'), semCredito('SEM_REGRA'));
});

test('linhas dos lançamentos do atendimento', () => {
  const resposta = doAtendimento({ lancamentos: [
    { id: 1, tipo: 'CREDITO', pontos: 20, ocorridoEm: local(2026, 9, 5, 11, 0), versao: 1 },
    { id: 2, tipo: 'ESTORNO', pontos: -20, ocorridoEm: local(2026, 9, 6, 9, 15), versao: 1 }
  ] });
  assert.deepEqual(linhasDosLancamentosDoAtendimento(resposta), [
    'Crédito · +20 pontos · 05/10/2026 às 11:00', 'Estorno · −20 pontos · 06/10/2026 às 09:15'
  ]);
  assert.deepEqual(linhasDosLancamentosDoAtendimento(doAtendimento({ lancamentos: [] })), []);
});

test('endereços dos arquivos CSV', () => {
  assert.equal(urlDoExtratoCsv(3, 42), '/api/estabelecimentos/3/fidelidade/carteiras/42/extrato.csv');
  assert.equal(urlDosLancamentosCsv(3, '2026-10-01', '2026-10-31'),
    '/api/estabelecimentos/3/fidelidade/lancamentos.csv?de=2026-10-01&ate=2026-10-31');
  assert.equal(urlDosLancamentosCsv(3, 'a&b', ''), '/api/estabelecimentos/3/fidelidade/lancamentos.csv?de=a%26b&ate=');
});

test('texto da paginação', () => {
  assert.equal(textoDaPagina({ pagina: 0, totalPaginas: 0, total: 0 }, 'lançamento', 'lançamentos'), 'Nenhum lançamento');
  assert.equal(textoDaPagina({ pagina: 0, totalPaginas: 1, total: 1 }, 'lançamento', 'lançamentos'), '1 lançamento');
  assert.equal(textoDaPagina({ pagina: 1, totalPaginas: 5, total: 87 }, 'lançamento', 'lançamentos'),
    'Página 2 de 5 · 87 lançamentos');
  assert.equal(textoDaPagina({ pagina: 0, totalPaginas: 2, total: 1200 }, 'carteira', 'carteiras'),
    'Página 1 de 2 · 1.200 carteiras');
});

test('extrato agrupado pelo dia local, mantendo a ordem', () => {
  const grupos = agruparPorDia([
    item({ id: 3, ocorridoEm: local(2026, 9, 6, 18, 0) }),
    item({ id: 2, ocorridoEm: local(2026, 9, 6, 8, 0) }),
    item({ id: 1, ocorridoEm: local(2026, 9, 5, 23, 59) })
  ]);
  assert.deepEqual(grupos.map(g => g.dia), ['06/10/2026', '05/10/2026']);
  assert.deepEqual(grupos.map(g => g.itens.map(i => i.id)), [[3, 2], [1]]);
  assert.deepEqual(agruparPorDia([]), []);
});
