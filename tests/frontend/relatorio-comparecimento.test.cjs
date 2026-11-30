const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  dataIso, validarPeriodo, atalhosDePeriodo, filtrosDaUrl, parametrosDosFiltros, formatarTaxa,
  avisoCobertura, cartoesDoTotal, relatorioVazio, ordenarLinhas, rotuloFaixa, pontosDoPeriodo, pontosDosDias,
  rotuloUltimaFalta, nomeArquivoCsv, nomeDoAnexo, salvarArquivo, momentoCritico, textoMomentoCritico,
  variacaoPp, rotuloVariacao, variacaoDaLinha, rotuloPeriodoAnterior, cartoesDoRetorno, resumoRetorno
} = carregarTs('src/app/relatorio-comparecimento.ts');

/** Quinta, 15/10/2026, no meio do dia local. */
const HOJE = new Date(2026, 9, 15, 12, 0);

const indicadores = (realizados, faltas, pendentes = 0, futuros = 0, cancelados = 0) => {
  const registrados = realizados + faltas;
  const fracao = (parte, todo) => (todo > 0 ? parte / todo : null);
  return {
    realizados, faltas, pendentes, futuros, cancelados,
    taxaComparecimento: fracao(realizados, registrados), taxaFaltas: fracao(faltas, registrados),
    coberturaRegistro: fracao(registrados, registrados + pendentes)
  };
};
const linha = (id, nome, ind) => ({ id, nome, indicadores: ind });

test('dataIso usa a data local com zeros à esquerda', () => {
  assert.equal(dataIso(new Date(2026, 0, 5, 23, 59)), '2026-01-05');
});

test('período válido não tem mensagem', () => {
  assert.equal(validarPeriodo('2026-10-01', '2026-10-31'), null);
  assert.equal(validarPeriodo('2026-10-05', '2026-10-05'), null);
});

test('período vazio, inválido ou invertido tem mensagem', () => {
  assert.equal(validarPeriodo('', '2026-10-31'), 'Informe o início e o fim do período.');
  assert.equal(validarPeriodo('2026-02-30', '2026-03-01'), 'Use datas válidas no período.');
  assert.equal(validarPeriodo('05/10/2026', '2026-10-31'), 'Use datas válidas no período.');
  assert.equal(validarPeriodo('2026-10-31', '2026-10-01'),
    'O início do período deve ser anterior ou igual ao fim.');
});

test('período aceita até 366 dias, como a API', () => {
  assert.equal(validarPeriodo('2028-01-01', '2028-12-31'), null);
  assert.equal(validarPeriodo('2026-01-01', '2027-01-01'), null);
  assert.equal(validarPeriodo('2026-01-01', '2027-01-02'), 'O período pode ter no máximo 366 dias.');
});

test('atalhos de período a partir de hoje', () => {
  const atalhos = Object.fromEntries(atalhosDePeriodo(HOJE).map(a => [a.chave, a]));
  assert.deepEqual([atalhos['7'].de, atalhos['7'].ate], ['2026-10-09', '2026-10-15']);
  assert.deepEqual([atalhos['30'].de, atalhos['30'].ate], ['2026-09-16', '2026-10-15']);
  assert.deepEqual([atalhos.mes.de, atalhos.mes.ate], ['2026-10-01', '2026-10-15']);
  assert.deepEqual([atalhos.anterior.de, atalhos.anterior.ate], ['2026-09-01', '2026-09-30']);
});

test('mês passado em janeiro volta para dezembro do ano anterior', () => {
  const anterior = atalhosDePeriodo(new Date(2027, 0, 10)).find(a => a.chave === 'anterior');
  assert.deepEqual([anterior.de, anterior.ate], ['2026-12-01', '2026-12-31']);
  const marco = atalhosDePeriodo(new Date(2028, 2, 3)).find(a => a.chave === 'anterior');
  assert.equal(marco.ate, '2028-02-29');
});

test('filtros da URL sem parâmetros usam os últimos 30 dias e os padrões', () => {
  assert.deepEqual(filtrosDaUrl({}, HOJE), {
    de: '2026-09-16', ate: '2026-10-15', agrupamento: 'DIA', servicoId: null, profissionalId: null,
    categoriaId: null, minimoFaltas: 2
  });
});

test('filtros da URL aproveitam o que é válido', () => {
  assert.deepEqual(filtrosDaUrl({
    de: '2026-10-01', ate: '2026-10-31', agrupamento: 'semana', servicoId: '7', profissionalId: '3',
    categoriaId: '12', minimoFaltas: '4'
  }, HOJE), {
    de: '2026-10-01', ate: '2026-10-31', agrupamento: 'SEMANA', servicoId: 7, profissionalId: 3,
    categoriaId: 12, minimoFaltas: 4
  });
});

test('filtros da URL descartam valores inválidos', () => {
  const filtros = filtrosDaUrl({
    de: '2026-10-31', ate: '2026-10-01', agrupamento: 'ANO', servicoId: 'abc', profissionalId: '-1',
    minimoFaltas: '1'
  }, HOJE);
  assert.equal(filtros.de, '2026-09-16');
  assert.equal(filtros.agrupamento, 'DIA');
  assert.equal(filtros.servicoId, null);
  assert.equal(filtros.profissionalId, null);
  assert.equal(filtros.minimoFaltas, 2);
  assert.equal(filtrosDaUrl({ minimoFaltas: '21' }, HOJE).minimoFaltas, 2);
  assert.equal(filtrosDaUrl({ minimoFaltas: '20' }, HOJE).minimoFaltas, 20);
});

test('parâmetros omitem o que está no padrão e fazem o caminho de volta', () => {
  const padrao = filtrosDaUrl({ de: '2026-10-01', ate: '2026-10-31' }, HOJE);
  assert.deepEqual(parametrosDosFiltros(padrao), { de: '2026-10-01', ate: '2026-10-31' });
  const completo = { ...padrao, agrupamento: 'MES', servicoId: 7, profissionalId: 3, categoriaId: 12,
    minimoFaltas: 5 };
  const parametros = parametrosDosFiltros(completo);
  assert.deepEqual(parametros, {
    de: '2026-10-01', ate: '2026-10-31', agrupamento: 'MES', servicoId: '7', profissionalId: '3',
    categoriaId: '12', minimoFaltas: '5'
  });
  assert.deepEqual(filtrosDaUrl(parametros, HOJE), completo);
});

test('taxa em percentual com uma casa e vírgula', () => {
  assert.equal(formatarTaxa(0.875), '87,5%');
  assert.equal(formatarTaxa(0.6667), '66,7%');
  assert.equal(formatarTaxa(1), '100,0%');
  assert.equal(formatarTaxa(0), '0,0%');
  assert.equal(formatarTaxa(null), '—');
  assert.equal(formatarTaxa(undefined), '—');
});

test('aviso de cobertura só com pendentes e cobertura abaixo de 80%', () => {
  assert.equal(avisoCobertura(indicadores(3, 1, 0)), null);
  assert.equal(avisoCobertura(indicadores(7, 1, 2)), null);
  assert.equal(avisoCobertura(indicadores(2, 1, 1)),
    '1 atendimento aguarda registro de comparecimento. Registre os pendentes antes de tirar conclusões.');
  assert.match(avisoCobertura(indicadores(0, 0, 3)), /^3 atendimentos aguardam/);
});

test('cartões do total mostram taxas e contagens', () => {
  const cartoes = Object.fromEntries(cartoesDoTotal(indicadores(4, 4, 1)).map(c => [c.chave, c.valor]));
  assert.equal(cartoes.comparecimento, '50,0%');
  assert.equal(cartoes.faltas, '50,0%');
  assert.equal(cartoes.realizados, '4');
  assert.equal(cartoes['faltas-qtd'], '4');
  assert.equal(cartoes.pendentes, '1');
  assert.equal(cartoes.cobertura, '88,9%');
  assert.equal(cartoesDoTotal(indicadores(0, 0)).find(c => c.chave === 'comparecimento').valor, '—');
});

test('relatório vazio quando não há nenhum atendimento, nem futuro ou cancelado', () => {
  assert.equal(relatorioVazio({ total: indicadores(0, 0) }), true);
  assert.equal(relatorioVazio({ total: indicadores(0, 0, 0, 0, 1) }), false);
  assert.equal(relatorioVazio({ total: indicadores(0, 0, 0, 2) }), false);
});

test('ordenação por nome ignora acento e caixa', () => {
  const linhas = [linha(1, 'Érica', indicadores(1, 0)), linha(2, 'bianca', indicadores(1, 0)),
    linha(3, 'Davi', indicadores(1, 0))];
  assert.deepEqual(ordenarLinhas(linhas, 'nome').map(l => l.nome), ['bianca', 'Davi', 'Érica']);
  assert.deepEqual(linhas.map(l => l.id), [1, 2, 3], 'não altera a lista original');
});

test('ordenação por faltas: maior taxa primeiro e sem registro por último', () => {
  const linhas = [
    linha(1, 'Ana', indicadores(3, 1)),
    linha(2, 'Bruno', indicadores(0, 0, 2)),
    linha(3, 'Caio', indicadores(1, 1)),
    linha(4, 'Davi', indicadores(2, 2)),
    linha(5, 'Eva', indicadores(0, 0))
  ];
  assert.deepEqual(ordenarLinhas(linhas, 'faltas').map(l => l.nome), ['Davi', 'Caio', 'Ana', 'Bruno', 'Eva']);
});

test('rótulo da faixa por dia, semana e mês', () => {
  assert.equal(rotuloFaixa({ inicio: '2026-10-05', fim: '2026-10-05' }, 'DIA'), '05/10');
  assert.equal(rotuloFaixa({ inicio: '2026-10-05', fim: '2026-10-11' }, 'SEMANA'), '05/10 a 11/10');
  assert.equal(rotuloFaixa({ inicio: '2026-10-01', fim: '2026-10-31' }, 'MES'), 'outubro de 2026');
  assert.equal(rotuloFaixa({ inicio: '2028-02-01', fim: '2028-02-29' }, 'MES'), 'fevereiro de 2028');
  assert.equal(rotuloFaixa({ inicio: '2026-10-15', fim: '2026-10-31' }, 'MES'), '15/10 a 31/10');
  assert.equal(rotuloFaixa({ inicio: '2026-11-01', fim: '2026-11-03' }, 'MES'), '01/11 a 03/11');
});

test('pontos do gráfico do período usam o rótulo da faixa e a taxa de comparecimento', () => {
  const relatorio = { agrupamento: 'SEMANA', porPeriodo: [
    { inicio: '2026-10-05', fim: '2026-10-11', indicadores: indicadores(4, 3) },
    { inicio: '2026-10-12', fim: '2026-10-18', indicadores: indicadores(0, 0, 1) }] };
  assert.deepEqual(pontosDoPeriodo(relatorio), [
    { rotulo: '05/10 a 11/10', valor: 4 / 7 }, { rotulo: '12/10 a 18/10', valor: null }]);
});

test('pontos do gráfico dos dias usam o nome curto e a taxa de faltas', () => {
  const relatorio = { porDiaDaSemana: [linha(1, 'Segunda', indicadores(2, 3)), linha(7, 'Domingo', indicadores(0, 0))] };
  assert.deepEqual(pontosDosDias(relatorio), [{ rotulo: 'Seg', valor: 0.6 }, { rotulo: 'Dom', valor: null }]);
});

test('rótulo da última falta em data e hora brasileiras', () => {
  assert.equal(rotuloUltimaFalta('2026-10-12T09:00:00'), '12/10/2026 às 09:00');
  assert.equal(rotuloUltimaFalta('2026-10-12'), '2026-10-12');
});

test('nome do arquivo CSV igual ao do backend', () => {
  assert.equal(nomeArquivoCsv('FALTAS_RECORRENTES', '2026-10-01', '2026-10-31'),
    'comparecimento-faltas-recorrentes-2026-10-01-a-2026-10-31.csv');
  assert.equal(nomeArquivoCsv('SERVICO', '2026-10-01', '2026-10-31'),
    'comparecimento-servico-2026-10-01-a-2026-10-31.csv');
});

test('nome do anexo vem do cabeçalho e rejeita caminhos', () => {
  assert.equal(nomeDoAnexo('attachment; filename="comparecimento-servico.csv"', 'r.csv'),
    'comparecimento-servico.csv');
  assert.equal(nomeDoAnexo('attachment; filename=simples.csv', 'r.csv'), 'simples.csv');
  assert.equal(nomeDoAnexo('attachment; filename="../../x.csv"', 'r.csv'), 'r.csv');
  assert.equal(nomeDoAnexo(null, 'r.csv'), 'r.csv');
});

test('salvar arquivo clica num link temporário e libera a URL depois', async () => {
  const eventos = [];
  const link = {
    click: () => eventos.push(`click ${link.download} ${link.href}`),
    remove: () => eventos.push('remove')
  };
  const documento = {
    createElement: tipo => { eventos.push(`create ${tipo}`); return link; },
    body: { appendChild: elemento => eventos.push(elemento === link ? 'append' : 'outro') }
  };
  const criar = URL.createObjectURL;
  const revogar = URL.revokeObjectURL;
  URL.createObjectURL = () => 'blob:relatorio';
  URL.revokeObjectURL = url => eventos.push(`revoke ${url}`);
  try {
    salvarArquivo({ nome: 'comparecimento.csv', conteudo: new Blob(['a;b']) }, documento);
    assert.deepEqual(eventos, ['create a', 'append', 'click comparecimento.csv blob:relatorio', 'remove']);
    await new Promise(resolve => setTimeout(resolve, 5));
    assert.equal(eventos.at(-1), 'revoke blob:relatorio');
  } finally {
    URL.createObjectURL = criar;
    URL.revokeObjectURL = revogar;
  }
});

test('momento crítico é a linha com maior taxa de faltas e registros suficientes', () => {
  const dias = [
    linha(1, 'Segunda', indicadores(2, 3)),
    linha(2, 'Terça', indicadores(2, 1)),
    linha(3, 'Quarta', indicadores(0, 2)),
    linha(4, 'Quinta', indicadores(0, 0, 5))
  ];
  assert.equal(momentoCritico(dias).nome, 'Segunda', 'Quarta tem 100% mas só 2 registros');
  assert.equal(momentoCritico(dias, 2).nome, 'Quarta');
});

test('momento crítico desempata por número de faltas e mantém a primeira', () => {
  const horarios = [linha(9, '09h', indicadores(1, 1)), linha(10, '10h', indicadores(3, 3)),
    linha(11, '11h', indicadores(3, 3))];
  assert.equal(momentoCritico(horarios, 2).nome, '10h');
});

test('sem faltas ou sem registros não há momento crítico', () => {
  assert.equal(momentoCritico([linha(1, 'Segunda', indicadores(5, 0))]), null);
  assert.equal(momentoCritico([]), null);
});

test('texto do momento crítico junta dia e horário', () => {
  const segunda = linha(1, 'Segunda', indicadores(2, 3));
  const nove = linha(9, '09h', indicadores(1, 3));
  assert.equal(textoMomentoCritico(segunda, nove), 'Mais faltas na segunda (60,0%) e às 09h (75,0%).');
  assert.equal(textoMomentoCritico(null, nove), 'Mais faltas às 09h (75,0%).');
  assert.equal(textoMomentoCritico(segunda, null), 'Mais faltas na segunda (60,0%).');
  assert.equal(textoMomentoCritico(null, null), null);
});

test('nome do arquivo das visões por dia da semana e horário', () => {
  assert.equal(nomeArquivoCsv('DIA_DA_SEMANA', '2026-10-01', '2026-10-31'),
    'comparecimento-dia-da-semana-2026-10-01-a-2026-10-31.csv');
  assert.equal(nomeArquivoCsv('HORARIO', '2026-10-01', '2026-10-31'),
    'comparecimento-horario-2026-10-01-a-2026-10-31.csv');
});

test('variação em pontos percentuais com uma casa', () => {
  assert.equal(variacaoPp(0.75, 0.6), 15);
  assert.equal(variacaoPp(0.5714, 0.6), -2.9);
  assert.equal(variacaoPp(0.5, 0.5), 0);
  assert.equal(variacaoPp(null, 0.5), null);
  assert.equal(variacaoPp(0.5, undefined), null);
});

test('subir o comparecimento melhora e subir as faltas piora', () => {
  assert.deepEqual(rotuloVariacao(0.75, 0.6, true), { texto: '+15,0 p.p.', tendencia: 'melhorou', descricao: 'melhorou' });
  assert.deepEqual(rotuloVariacao(0.75, 0.6, false), { texto: '+15,0 p.p.', tendencia: 'piorou', descricao: 'piorou' });
  assert.deepEqual(rotuloVariacao(0.4286, 0.4, true), { texto: '+2,9 p.p.', tendencia: 'melhorou', descricao: 'melhorou' });
  assert.deepEqual(rotuloVariacao(0.3, 0.5, false), { texto: '−20,0 p.p.', tendencia: 'melhorou', descricao: 'melhorou' });
  assert.deepEqual(rotuloVariacao(0.5, 0.5, true), { texto: '0,0 p.p.', tendencia: 'estavel', descricao: 'estável' });
  assert.equal(rotuloVariacao(0.5, null, true), null);
});

test('variação da linha procura a mesma linha pelo id no período anterior', () => {
  const atual = linha(7, 'Ana', indicadores(1, 3));
  const anteriores = [linha(8, 'Bruno', indicadores(0, 1)), linha(7, 'Ana', indicadores(3, 1))];
  assert.deepEqual(variacaoDaLinha(atual, anteriores), { texto: '+50,0 p.p.', tendencia: 'piorou', descricao: 'piorou' });
  assert.equal(variacaoDaLinha(linha(9, 'Caio', indicadores(1, 1)), anteriores), null);
  assert.equal(variacaoDaLinha(atual, undefined), null);
});

test('cartões do total ganham a variação das taxas', () => {
  const cartoes = cartoesDoTotal(indicadores(3, 1), indicadores(1, 1));
  assert.equal(cartoes.find(c => c.chave === 'comparecimento').variacao.texto, '+25,0 p.p.');
  assert.equal(cartoes.find(c => c.chave === 'faltas').variacao.tendencia, 'melhorou');
  assert.equal(cartoes.find(c => c.chave === 'realizados').variacao, undefined);
  assert.equal(cartoesDoTotal(indicadores(3, 1)).find(c => c.chave === 'faltas').variacao, null);
});

test('rótulo do período anterior em datas brasileiras', () => {
  assert.equal(rotuloPeriodoAnterior({ de: '2026-10-05', ate: '2026-10-11' }), 'Comparado a 05/10/2026 a 11/10/2026');
});

test('categoria inválida na URL é descartada', () => {
  assert.equal(filtrosDaUrl({ categoriaId: '0' }, HOJE).categoriaId, null);
  assert.equal(filtrosDaUrl({ categoriaId: 'cabelo' }, HOJE).categoriaId, null);
  assert.equal(parametrosDosFiltros(filtrosDaUrl({ categoriaId: '0' }, HOJE)).categoriaId, undefined);
});

test('nome do arquivo da visão por categoria', () => {
  assert.equal(nomeArquivoCsv('CATEGORIA', '2026-10-01', '2026-10-31'),
    'comparecimento-categoria-2026-10-01-a-2026-10-31.csv');
});

const retorno = (clientes, voltaram, reagendaram) => ({
  clientes, voltaram, reagendaram, semRetorno: clientes - voltaram - reagendaram,
  taxaRetorno: clientes > 0 ? voltaram / clientes : null
});

test('cartões do retorno mostram a taxa e as contagens', () => {
  const cartoes = Object.fromEntries(cartoesDoRetorno(retorno(5, 2, 1)).map(c => [c.chave, c.valor]));
  assert.deepEqual(cartoes, { taxa: '40,0%', clientes: '5', voltaram: '2', reagendaram: '1', 'sem-retorno': '2' });
  assert.equal(cartoesDoRetorno(retorno(0, 0, 0))[0].valor, '—');
});

test('resumo do retorno no singular, no plural e sem faltas', () => {
  assert.equal(resumoRetorno(retorno(5, 2, 1)), '2 de 5 clientes voltaram depois de faltar.');
  assert.equal(resumoRetorno(retorno(1, 1, 0)), '1 de 1 cliente voltou depois de faltar.');
  assert.equal(resumoRetorno(retorno(0, 0, 0)), 'Nenhum cliente faltou no período.');
});

test('nome do arquivo do retorno', () => {
  assert.equal(nomeArquivoCsv('RETORNO', '2026-10-01', '2026-10-31'),
    'comparecimento-retorno-2026-10-01-a-2026-10-31.csv');
});
