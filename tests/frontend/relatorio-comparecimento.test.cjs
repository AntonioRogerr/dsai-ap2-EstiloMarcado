const assert = require('node:assert/strict');
const test = require('node:test');
const { carregarTs } = require('./carregar-ts.cjs');

const {
  dataIso, validarPeriodo, atalhosDePeriodo, filtrosDaUrl, parametrosDosFiltros, formatarTaxa,
  avisoCobertura, cartoesDoTotal, relatorioVazio, ordenarLinhas, rotuloFaixa, larguraBarra,
  rotuloUltimaFalta, nomeArquivoCsv, nomeDoAnexo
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
    minimoFaltas: 2
  });
});

test('filtros da URL aproveitam o que é válido', () => {
  assert.deepEqual(filtrosDaUrl({
    de: '2026-10-01', ate: '2026-10-31', agrupamento: 'semana', servicoId: '7', profissionalId: '3',
    minimoFaltas: '4'
  }, HOJE), {
    de: '2026-10-01', ate: '2026-10-31', agrupamento: 'SEMANA', servicoId: 7, profissionalId: 3,
    minimoFaltas: 4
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
  const completo = { ...padrao, agrupamento: 'MES', servicoId: 7, profissionalId: 3, minimoFaltas: 5 };
  const parametros = parametrosDosFiltros(completo);
  assert.deepEqual(parametros, {
    de: '2026-10-01', ate: '2026-10-31', agrupamento: 'MES', servicoId: '7', profissionalId: '3',
    minimoFaltas: '5'
  });
  assert.deepEqual(filtrosDaUrl(parametros, HOJE), completo);
});

