#!/usr/bin/env python3
"""Prepara o LCOV do frontend para o diff-cover.

O `node --test` grava os caminhos relativos a `src/frontend` e so lista os
arquivos `.ts` que algum teste carregou. Este script:

1. reescreve cada `SF:` para o caminho relativo a raiz do repositorio;
2. acrescenta, com cobertura zero, os arquivos `.ts` de `src/frontend/src`
   adicionados ou alterados desde o commit base que nenhum teste carregou,
   para que codigo novo sem teste conte como descoberto.

Linhas executaveis de um arquivo nao carregado sao estimadas: entram as linhas
com codigo, e ficam de fora linhas vazias, comentarios, imports, chaves
isoladas e declaracoes so de tipo (`interface`, `type`).

Uso:
    python scripts/ci/preparar_lcov.py --lcov src/frontend/coverage/lcov.info \
        --base 6d92a36 --saida lcov-frontend.info

Especificacao: SPEC/2026-11-27-ci-com-quality-gates.md
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

PREFIXO_FRONTEND = "src/frontend"
FONTES_FRONTEND = "src/frontend/src/"
NAO_EXECUTAVEL = re.compile(
    r"^\s*(?:$|//|/\*|\*|\*/|import\s|export\s+(?:type|interface)\s|(?:type|interface)\s|[{}()\[\];,]+\s*$)")
INICIO_BLOCO_TIPO = re.compile(r"^\s*(?:export\s+)?(?:interface\s|type\s+\w+\s*=\s*\{\s*$)")


def caminho_no_repositorio(caminho: str) -> str:
    caminho = caminho.replace("\\", "/")
    while caminho.startswith("./"):
        caminho = caminho[2:]
    if caminho.startswith("/") or caminho.startswith(PREFIXO_FRONTEND + "/"):
        return caminho
    return f"{PREFIXO_FRONTEND}/{caminho}"


def sem_numero_de_linha(linha: str) -> bool:
    """`FN:`, `DA:` e `BRDA:` sem numero valido, gravados quando o source map nao tem a posicao."""
    for prefixo in ("FN:", "DA:", "BRDA:"):
        if linha.startswith(prefixo):
            return not linha[len(prefixo):].split(",", 1)[0].isdigit()
    return False


def reescrever_caminhos(lcov: str) -> tuple[str, set[str]]:
    """Devolve o LCOV com `SF:` relativos a raiz e o conjunto de arquivos citados."""
    saida, arquivos = [], set()
    for linha in lcov.splitlines():
        if sem_numero_de_linha(linha):
            continue
        if linha.startswith("SF:"):
            caminho = caminho_no_repositorio(linha[3:])
            arquivos.add(caminho)
            linha = f"SF:{caminho}"
        saida.append(linha)
    texto = "\n".join(saida)
    return (texto + "\n" if texto else ""), arquivos


def linhas_executaveis(fonte: str) -> list[int]:
    """Estimativa conservadora das linhas com codigo de um arquivo .ts."""
    executaveis, profundidade_tipo, em_comentario = [], 0, False
    for numero, linha in enumerate(fonte.splitlines(), start=1):
        if em_comentario:
            em_comentario = "*/" not in linha
            continue
        if linha.lstrip().startswith("/*") and "*/" not in linha:
            em_comentario = True
            continue
        if profundidade_tipo or INICIO_BLOCO_TIPO.match(linha):
            profundidade_tipo += linha.count("{") - linha.count("}")
            profundidade_tipo = max(profundidade_tipo, 0)
            continue
        if not NAO_EXECUTAVEL.match(linha):
            executaveis.append(numero)
    return executaveis


def registro_sem_cobertura(caminho: str, linhas: list[int]) -> str:
    corpo = "".join(f"DA:{numero},0\n" for numero in linhas)
    return f"TN:\nSF:{caminho}\n{corpo}LF:{len(linhas)}\nLH:0\nend_of_record\n"


def arquivos_ts_novos(base: str, raiz: Path) -> list[str]:
    comando = ["git", "diff", "--name-only", "--diff-filter=AMR", base, "HEAD", "--", FONTES_FRONTEND]
    saida = subprocess.run(comando, cwd=raiz, check=True, capture_output=True,
                           text=True, encoding="utf-8").stdout
    return sorted(caminho for caminho in saida.splitlines()
                  if caminho.endswith(".ts") and not caminho.endswith((".spec.ts", ".d.ts")))


def preparar(lcov: str, novos: list[str], ler_fonte) -> tuple[str, list[str]]:
    """LCOV final e a lista de arquivos novos acrescentados sem cobertura."""
    texto, citados = reescrever_caminhos(lcov)
    acrescentados = []
    for caminho in novos:
        if caminho in citados:
            continue
        linhas = linhas_executaveis(ler_fonte(caminho))
        if linhas:
            texto += registro_sem_cobertura(caminho, linhas)
            acrescentados.append(caminho)
    return texto, acrescentados


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--lcov", required=True, type=Path)
    parser.add_argument("--base", required=True)
    parser.add_argument("--saida", required=True, type=Path)
    parser.add_argument("--raiz", type=Path, default=Path.cwd())
    args = parser.parse_args(argv)

    raiz = args.raiz.resolve()
    texto, acrescentados = preparar(
        args.lcov.read_text(encoding="utf-8"), arquivos_ts_novos(args.base, raiz),
        lambda caminho: (raiz / caminho).read_text(encoding="utf-8"))
    args.saida.write_text(texto, encoding="utf-8")
    for caminho in acrescentados:
        print(f"sem teste que carregue o arquivo: {caminho}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
