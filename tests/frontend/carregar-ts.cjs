'use strict';

// Carrega arquivos TypeScript do frontend como modulos CommonJS nos testes.
//
// O codigo e transpilado com source map embutido, de modo que a cobertura do
// `node --test --enable-source-maps` aponta para as linhas do `.ts` original.
// Imports relativos entre arquivos `.ts` sao resolvidos pelo proprio Node,
// porque a extensao fica registrada em `Module._extensions`.

const { readFileSync } = require('node:fs');
const Module = require('node:module');
const path = require('node:path');

const raizFrontend = path.resolve(__dirname, '../../src/frontend');
const typescript = require(require.resolve('typescript', { paths: [raizFrontend] }));

const opcoesCompilacao = {
  module: typescript.ModuleKind.CommonJS,
  target: typescript.ScriptTarget.ES2022,
  inlineSourceMap: true,
  inlineSources: true
};

function transpilar(arquivo) {
  const fonte = readFileSync(arquivo, 'utf8');
  const resultado = typescript.transpileModule(fonte, {
    fileName: arquivo,
    compilerOptions: opcoesCompilacao,
    reportDiagnostics: true
  });
  const erros = (resultado.diagnostics || [])
    .filter(diagnostico => diagnostico.category === typescript.DiagnosticCategory.Error);
  if (erros.length > 0) {
    const mensagens = erros.map(erro => typescript.flattenDiagnosticMessageText(erro.messageText, '\n'));
    throw new SyntaxError(`Falha ao transpilar ${arquivo}: ${mensagens.join('; ')}`);
  }
  return resultado.outputText;
}

if (!Module._extensions['.ts']) {
  Module._extensions['.ts'] = (modulo, arquivo) => {
    modulo._compile(transpilar(arquivo), arquivo);
  };
}

/**
 * Carrega um arquivo `.ts` e devolve os seus exports.
 *
 * @param {string} caminho relativo a `src/frontend` (ex.: `src/app/data-apresentacao.ts`)
 *   ou absoluto.
 */
function carregarTs(caminho) {
  const arquivo = path.isAbsolute(caminho) ? caminho : path.resolve(raizFrontend, caminho);
  if (path.extname(arquivo) !== '.ts') {
    throw new TypeError(`carregarTs espera um arquivo .ts, recebeu ${caminho}`);
  }
  return require(arquivo);
}

module.exports = { carregarTs, transpilar, raizFrontend };
