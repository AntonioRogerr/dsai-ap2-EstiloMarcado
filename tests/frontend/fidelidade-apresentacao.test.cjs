const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  formatarReais, pontos, instanteNaHoraLocal, resumoDaRegra, textoDoBonus, rotuloDaSituacao, periodoDeVigencia,
  emVigorEProxima, rotuloDaLinha, explicacaoDoResultado, diferencaComSinal, cartoesDoImpacto, periodoPadraoDoImpacto
} = carregarTs('src/app/fidelidade-apresentacao.ts');

const local = (...partes) => new Date(...partes).toISOString();

const versao = (campos = {}) => ({
  numero: 1, situacao: 'VIGENTE', vigenteDesde: local(2026, 10, 1, 0, 0), vigenteAte: null, programaAtivo: true,
  pontosPorAtendimento: 10, pontosPorFaixa: 0, valorDaFaixa: null, limitePorAtendimento: null, bonus: [],
  motivo: null, criadaPor: 'Ana', criadaEm: local(2026, 9, 20, 9, 0), canceladaPor: null, canceladaEm: null,
  ...campos
});

const numeros = (campos = {}) => ({ atendimentos: 0, atual: 0, proposta: 0, diferenca: 0, semPontosAtual: 0,
  semPontosProposta: 0, tetoNaProposta: 0, ...campos });

test('reais no formato brasileiro', () => {
  assert.equal(formatarReais(10), 'R$ 10,00');
  assert.equal(formatarReais(1234.5), 'R$ 1.234,50');
});

test('pontos no singular e no plural, com separador de milhar', () => {
  assert.equal(pontos(1), '1 ponto');
  assert.equal(pontos(0), '0 pontos');
  assert.equal(pontos(12500), '12.500 pontos');
  assert.equal(pontos(-1), '-1 ponto');
});

test('instante na hora local e texto original quando inválido', () => {
  assert.equal(instanteNaHoraLocal(local(2026, 10, 1, 9, 5)), '01/11/2026 às 09:05');
  assert.equal(instanteNaHoraLocal('ontem'), 'ontem');
});

test('resumo de uma regra completa', () => {
  assert.equal(resumoDaRegra(versao({ pontosPorFaixa: 1, valorDaFaixa: 10, limitePorAtendimento: 1200,
    bonus: [{}, {}] })), '10 pontos por atendimento · 1 ponto a cada R$ 10,00 · 2 bônus · teto de 1.200 por atendimento');
});

test('resumo só com o que a regra dá', () => {
  assert.equal(resumoDaRegra(versao({ pontosPorAtendimento: 0, bonus: [{}] })), '1 bônus');
  assert.equal(resumoDaRegra(versao({ pontosPorAtendimento: 1 })), '1 ponto por atendimento');
});

test('resumo da pausa', () => {
  assert.equal(resumoDaRegra(versao({ programaAtivo: false, pontosPorAtendimento: 0 })),
    'Programa pausado: nenhum atendimento ganha pontos.');
});

test('texto do bônus de serviço e de variação', () => {
  assert.equal(textoDoBonus({ servicoNome: 'Corte', variacaoNome: null, pontos: 5 }), 'Corte: +5 pontos');
  assert.equal(textoDoBonus({ servicoNome: 'Corte', variacaoNome: 'Degradê', pontos: 1 }), 'Corte — Degradê: +1 ponto');
  assert.equal(textoDoBonus({ servicoNome: null, variacaoNome: null, categoriaNome: 'Cabelo', pontos: 4 }),
    'Categoria Cabelo: +4 pontos');
});

test('rótulo e classe de cada situação', () => {
  assert.deepEqual(rotuloDaSituacao('VIGENTE'), { texto: 'Em vigor', classe: 'badge-vigente' });
  assert.equal(rotuloDaSituacao('PROGRAMADA').texto, 'Programada');
  assert.equal(rotuloDaSituacao('ENCERRADA').texto, 'Encerrada');
  assert.equal(rotuloDaSituacao('CANCELADA').classe, 'badge-cancelada');
});

test('período de vigência conforme a situação', () => {
  assert.equal(periodoDeVigencia(versao()), 'Desde 01/11/2026 às 00:00');
  assert.equal(periodoDeVigencia(versao({ situacao: 'ENCERRADA', vigenteAte: local(2026, 11, 1, 0, 0) })),
    'De 01/11/2026 às 00:00 até 01/12/2026 às 00:00');
  assert.equal(periodoDeVigencia(versao({ situacao: 'PROGRAMADA' })), 'Começa em 01/11/2026 às 00:00');
  assert.equal(periodoDeVigencia(versao({ situacao: 'CANCELADA', canceladaEm: local(2026, 9, 25, 14, 30) })),
    'Começaria em 01/11/2026 às 00:00; cancelada em 25/10/2026 às 14:30');
});

test('em vigor e próxima programada mais cedo', () => {
  const v1 = versao({ numero: 1 });
  const v3 = versao({ numero: 3, situacao: 'PROGRAMADA', vigenteDesde: '2027-01-01T03:00:00Z' });
  const v2 = versao({ numero: 2, situacao: 'PROGRAMADA', vigenteDesde: '2026-12-01T03:00:00Z' });
  const v4 = versao({ numero: 4, situacao: 'CANCELADA', vigenteDesde: '2026-11-15T03:00:00Z' });
  assert.deepEqual(emVigorEProxima([v4, v3, v2, v1]), { vigente: v1, proxima: v2 });
  assert.deepEqual(emVigorEProxima([]), { vigente: null, proxima: null });
});

test('rótulo de cada linha do cálculo', () => {
  assert.equal(rotuloDaLinha({ tipo: 'ATENDIMENTO', quantidade: 1, pontos: 10 }), 'Por atendimento');
  assert.equal(rotuloDaLinha({ tipo: 'VALOR', quantidade: 1, pontos: 1 }), '1 faixa de valor');
  assert.equal(rotuloDaLinha({ tipo: 'VALOR', quantidade: 1500, pontos: 1 }), '1.500 faixas de valor');
  assert.equal(rotuloDaLinha({ tipo: 'BONUS_SERVICO', quantidade: 1, pontos: 5 }), 'Bônus do serviço');
  assert.equal(rotuloDaLinha({ tipo: 'BONUS_VARIACAO', quantidade: 1, pontos: 5 }), 'Bônus da variação');
  assert.equal(rotuloDaLinha({ tipo: 'BONUS_CATEGORIA', quantidade: 1, pontos: 5 }), 'Bônus da categoria');
});

test('explicação do resultado da simulação', () => {
  assert.equal(explicacaoDoResultado({ motivo: 'PONTUADO', tetoAplicado: false, bruto: 10 }), '');
  assert.equal(explicacaoDoResultado({ motivo: 'PONTUADO', tetoAplicado: true, bruto: 55 }),
    'O teto cortou 55 pontos para o limite da regra.');
  assert.equal(explicacaoDoResultado({ motivo: 'SEM_REGRA', tetoAplicado: false, bruto: 0 }),
    'Não havia regra em vigor nessa data.');
  assert.equal(explicacaoDoResultado({ motivo: 'PROGRAMA_PAUSADO', tetoAplicado: false, bruto: 0 }),
    'O programa estava pausado nessa data.');
  assert.equal(explicacaoDoResultado({ motivo: 'SEM_PONTOS', tetoAplicado: false, bruto: 0 }),
    'A regra não dá pontos a esse atendimento.');
});

test('diferença com sinal', () => {
  assert.equal(diferencaComSinal(12), '+12 pontos');
  assert.equal(diferencaComSinal(-1), '−1 ponto');
  assert.equal(diferencaComSinal(0), 'sem mudança');
});

test('cartões do impacto com atendimentos sem pontos, teto e percentual', () => {
  assert.deepEqual(cartoesDoImpacto(numeros({ atendimentos: 40, atual: 400, proposta: 300, diferenca: -100,
    semPontosAtual: 0, semPontosProposta: 3, tetoNaProposta: 5 })), [
    { rotulo: 'Atendimentos realizados', valor: '40', detalhe: 'no período' },
    { rotulo: 'Pontos hoje', valor: '400', detalhe: 'todos pontuam' },
    { rotulo: 'Pontos com a proposta', valor: '300', detalhe: '3 sem pontos · 5 no teto' },
    { rotulo: 'Diferença', valor: '−100 pontos', detalhe: '-25% do atual' }
  ]);
});

test('cartões do impacto sem pontos hoje', () => {
  const cartoes = cartoesDoImpacto(numeros({ atendimentos: 2, proposta: 20, diferenca: 20, semPontosAtual: 2 }));
  assert.equal(cartoes[1].detalhe, '2 sem pontos');
  assert.equal(cartoes[2].detalhe, 'todos pontuam');
  assert.deepEqual(cartoes[3], { rotulo: 'Diferença', valor: '+20 pontos', detalhe: 'sem pontos hoje' });
});

test('período padrão do impacto são os 30 dias até ontem', () => {
  assert.deepEqual(periodoPadraoDoImpacto(new Date(2026, 10, 30, 15, 0)), { de: '2026-10-31', ate: '2026-11-29' });
  assert.deepEqual(periodoPadraoDoImpacto(new Date(2026, 2, 1, 8, 0)), { de: '2026-01-30', ate: '2026-02-28' });
});

test('mensagem da API ou a padrão da tela', () => {
  const { mensagemDaApi } = carregarTs('src/app/fidelidade-apresentacao.ts');
  assert.equal(mensagemDaApi({ error: { mensagem: 'ja existe uma versao' } }, 'Falhou.'), 'ja existe uma versao');
  assert.equal(mensagemDaApi({ error: { mensagem: '  ' } }, 'Falhou.'), 'Falhou.');
  assert.equal(mensagemDaApi({ error: 'texto' }, 'Falhou.'), 'Falhou.');
  assert.equal(mensagemDaApi(null, 'Falhou.'), 'Falhou.');
});

test('pedido de simulação exige serviço e preço não negativo', () => {
  const { pedidoDeSimulacao } = carregarTs('src/app/fidelidade-apresentacao.ts');
  const campos = { servicoId: 4, variacaoId: null, preco: 50, quando: '', usarProposta: false };
  assert.equal(pedidoDeSimulacao({ ...campos, servicoId: null }, null), null);
  assert.equal(pedidoDeSimulacao({ ...campos, preco: null }, null), null);
  assert.equal(pedidoDeSimulacao({ ...campos, preco: -1 }, null), null);
  assert.deepEqual(pedidoDeSimulacao({ ...campos, preco: 0 }, null), { servicoId: 4, preco: 0 });
});

test('pedido de simulação com variação, data local e proposta sem início nem motivo', () => {
  const { pedidoDeSimulacao } = carregarTs('src/app/fidelidade-apresentacao.ts');
  const proposta = { programaAtivo: true, pontosPorAtendimento: 5, vigenteDesde: '2026-12-01T03:00:00.000Z',
    motivo: 'Natal' };
  assert.deepEqual(pedidoDeSimulacao({ servicoId: 4, variacaoId: 9, preco: 80, quando: '2026-12-10T10:00',
    usarProposta: true }, proposta), {
    servicoId: 4, variacaoId: 9, preco: 80, instante: new Date(2026, 11, 10, 10, 0).toISOString(),
    proposta: { programaAtivo: true, pontosPorAtendimento: 5 }
  });
});

test('pedido de simulação ignora a proposta quando não escolhida ou inválida', () => {
  const { pedidoDeSimulacao } = carregarTs('src/app/fidelidade-apresentacao.ts');
  const campos = { servicoId: 4, variacaoId: null, preco: 50, quando: '', usarProposta: true };
  assert.deepEqual(pedidoDeSimulacao(campos, null), { servicoId: 4, preco: 50 });
  assert.deepEqual(pedidoDeSimulacao({ ...campos, usarProposta: false }, { programaAtivo: false }),
    { servicoId: 4, preco: 50 });
});

test('linhas da comparação com campos e bônus', () => {
  const { linhasDaComparacao } = carregarTs('src/app/fidelidade-apresentacao.ts');
  assert.deepEqual(linhasDaComparacao({ de: 1, para: 2, campos: [
    { campo: 'programaAtivo', antes: true, depois: false },
    { campo: 'pontosPorAtendimento', antes: 10, depois: 1200 },
    { campo: 'valorDaFaixa', antes: null, depois: 10 },
    { campo: 'limitePorAtendimento', antes: 200, depois: null }
  ], bonus: [
    { alvo: 'Categoria Cabelo', antes: null, depois: 3 },
    { alvo: 'Corte', antes: 5, depois: null },
    { alvo: 'Corte — Degradê', antes: 1, depois: 20 }
  ] }), [
    'Programa: ativo → pausado',
    'Pontos por atendimento: 10 → 1.200',
    'Valor da faixa: — → R$ 10,00',
    'Teto por atendimento: 200 → —',
    'Categoria Cabelo: bônus incluído, +3 pontos',
    'Corte: bônus removido (era +5 pontos)',
    'Corte — Degradê: +1 ponto → +20 pontos'
  ]);
});

test('comparação sem mudanças não tem linhas', () => {
  const { linhasDaComparacao } = carregarTs('src/app/fidelidade-apresentacao.ts');
  assert.deepEqual(linhasDaComparacao({ de: 1, para: 1, campos: [], bonus: [] }), []);
});

test('par padrão da comparação são as duas últimas versões', () => {
  const { parPadraoDeComparacao } = carregarTs('src/app/fidelidade-apresentacao.ts');
  assert.deepEqual(parPadraoDeComparacao([3, 1, 2]), { de: 2, para: 3 });
  assert.equal(parPadraoDeComparacao([1]), null);
  assert.equal(parPadraoDeComparacao([]), null);
});

const impactoDeTresDias = () => ({
  de: '2026-10-05', ate: '2026-10-07', total: numeros(), porFilial: [], porServico: [],
  porDia: [
    { data: '2026-10-05', numeros: numeros({ atendimentos: 4, atual: 40, proposta: 9, semPontosProposta: 1 }) },
    { data: '2026-10-06', numeros: numeros() },
    { data: '2026-10-07', numeros: numeros({ atendimentos: 2, atual: 20, proposta: 0, semPontosProposta: 2 }) }
  ]
});

test('gráfico do impacto mostra a parcela que pontua com a proposta em cada dia', () => {
  const { pontosDoImpactoPorDia } = carregarTs('src/app/fidelidade-apresentacao.ts');
  assert.deepEqual(pontosDoImpactoPorDia(impactoDeTresDias()), [
    { rotulo: '05/10', valor: 0.75 }, { rotulo: '06/10', valor: null }, { rotulo: '07/10', valor: 0 }
  ]);
});

test('tabela do impacto por dia tem só os dias com atendimento, do mais recente', () => {
  const { diasComAtendimentos } = carregarTs('src/app/fidelidade-apresentacao.ts');
  const dias = diasComAtendimentos(impactoDeTresDias());
  assert.deepEqual(dias.map(d => d.data), ['07/10/2026', '05/10/2026']);
  assert.equal(dias[1].numeros.proposta, 9);
});
