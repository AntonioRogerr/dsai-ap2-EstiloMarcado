const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  descricaoDoLancamento, avisoDeVencimento, errosDoAjuste, ajusteVazio, agruparPorDia, textoDaPagina,
  textoDoSaldo, validadeDoCampo, telefoneLegivel, resumoDosVencimentos, textoDosPontosDoAtendimento
} = carregarTs('src/app/fidelidade-carteiras.ts');
const { cartoesDoPainel, linhasDaSituacao, barrasDosCreditos, diasComMovimento } = carregarTs('src/app/fidelidade-painel.ts');

const local = (...partes) => new Date(...partes).toISOString();

const item = (campos = {}) => ({
  id: 1, tipo: 'CREDITO', origem: 'ATENDIMENTO', pontos: 20, saldoApos: 20, ocorridoEm: local(2026, 9, 5, 11, 0),
  motivo: null, venceEm: null, atendimento: { id: 7, servicoNome: 'Corte', inicio: local(2026, 9, 5, 10, 0) },
  versao: 1, autorNome: null, ...campos
});

const movimento = (campos = {}) => ({
  creditados: 0, creditadosPorAtendimento: 0, creditadosPorAjuste: 0, debitados: 0, estornados: 0, expirados: 0,
  liquido: 0, lancamentos: 0, atendimentosCreditados: 0, ...campos
});

test('estorno de atendimento sem versão de regra não cita a versão', () => {
  assert.equal(descricaoDoLancamento(item({ tipo: 'ESTORNO', pontos: -20, versao: null })),
    'Estorno: Corte em 05/10/2026 às 10:00 foi corrigido para falta');
});

test('ajuste com autor e sem motivo', () => {
  assert.equal(descricaoDoLancamento(item({ origem: 'AJUSTE', atendimento: null, versao: null, autorNome: 'Marta' })),
    'Ajuste manual por Marta');
});

test('aviso de vencimento sem próximo vencimento conhecido não inventa data', () => {
  assert.equal(avisoDeVencimento({ vencendo: 12, proximoVencimento: null }), '12 pontos vencem nos próximos 30 dias.');
  assert.equal(avisoDeVencimento({ vencendo: -3, proximoVencimento: null }), null);
});

test('motivo só com espaços conta como vazio e os dois erros aparecem juntos', () => {
  assert.deepEqual(errosDoAjuste({ ...ajusteVazio(), pontos: 0, motivo: '     ' }, 0), [
    'Pontos: um número inteiro de 1 a 100.000.', 'Motivo: de 3 a 500 caracteres.'
  ]);
});

test('débito igual ao saldo é aceito e crédito não olha o saldo', () => {
  assert.deepEqual(errosDoAjuste({ tipo: 'DEBITO', pontos: 20, motivo: 'Troca' }, 20), []);
  assert.deepEqual(errosDoAjuste({ tipo: 'CREDITO', pontos: 20, motivo: 'Volta' }, -50), []);
});

test('lançamentos do mesmo dia local separados por outro dia formam grupos diferentes', () => {
  const grupos = agruparPorDia([
    item({ id: 3, ocorridoEm: local(2026, 9, 6, 9, 0) }),
    item({ id: 2, ocorridoEm: local(2026, 9, 5, 9, 0) }),
    item({ id: 1, ocorridoEm: local(2026, 9, 6, 8, 0) })
  ]);
  assert.deepEqual(grupos.map(g => g.dia), ['06/10/2026', '05/10/2026', '06/10/2026']);
});

test('última página e página única com muitos itens', () => {
  assert.equal(textoDaPagina({ pagina: 4, totalPaginas: 5, total: 87 }, 'cliente', 'clientes'),
    'Página 5 de 5 · 87 clientes');
  assert.equal(textoDaPagina({ pagina: 0, totalPaginas: 1, total: 20 }, 'cliente', 'clientes'), '20 clientes');
});

test('saldo de um ponto negativo', () => {
  assert.equal(textoDoSaldo(-1), '-1 ponto (estorno de pontos já usados)');
});

test('validade com espaços em volta é aceita', () => {
  assert.deepEqual(validadeDoCampo(' 90 '), { dias: 90 });
  assert.ok('erro' in validadeDoCampo('1e2'));
});

test('telefone com menos dígitos fica como veio', () => {
  assert.equal(telefoneLegivel('99990000'), '99990000');
});

test('resumo de vencimentos com vários pontos de um cliente', () => {
  assert.equal(resumoDosVencimentos({ dias: 15, total: 1, pontos: 40 }), '40 pontos de 1 cliente vencem nos próximos 15 dias.');
});

test('atendimento aguardando crédito com teto aplicado mostra o total previsto', () => {
  assert.equal(textoDosPontosDoAtendimento({
    previstos: { motivo: 'PONTUADO', tetoAplicado: true, bruto: 300, total: 200, versao: 2 },
    situacao: 'AGUARDANDO', creditado: 0, lancamentos: []
  }), '200 pontos previstos ainda não entraram na carteira; o sistema tenta de novo automaticamente.');
});

test('cartões do painel só com expirações deixam o líquido negativo', () => {
  const cartoes = cartoesDoPainel(movimento({ expirados: 30, liquido: -30, lancamentos: 2 }));
  assert.equal(cartoes[2].valor, '30 pontos');
  assert.equal(cartoes[4].valor, '−30 pontos');
  assert.equal(cartoes[0].detalhe, '0 pontos de 0 atendimentos · 0 pontos em ajustes');
});

test('situação com carteiras zeradas não fala de vencimento nem de saldo negativo', () => {
  assert.deepEqual(linhasDaSituacao({ emCirculacao: 0, saldoNegativo: 0, carteiras: 3, carteirasComSaldo: 0,
    vencendo: 0, maioresSaldos: [] }), ['0 pontos em circulação em 0 de 3 carteiras.']);
});

test('barras de um dia só ocupam a largura toda', () => {
  const barras = barrasDosCreditos([{ data: '2026-10-05', movimento: movimento({ creditados: 3 }) }]);
  assert.equal(barras[0].largura, 100);
  assert.equal(barras[0].texto, '3 pontos');
});

test('dias sem lançamento somem da tabela mesmo com zeros em todos os tipos', () => {
  assert.deepEqual(diasComMovimento([{ data: '2026-10-05', movimento: movimento() }]), []);
});
