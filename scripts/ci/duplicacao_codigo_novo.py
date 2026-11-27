#!/usr/bin/env python3
"""Mede a duplicacao nas linhas adicionadas desde um commit base.

Cruza o relatorio JSON do jscpd com o `git diff --unified=0` entre o commit
base e o HEAD. Uma linha nova conta como duplicada quando cai dentro de algum
trecho apontado pelo jscpd, mesmo que a outra ponta da duplicacao seja codigo
antigo. Linhas em branco nao entram na conta, e so contam arquivos que o jscpd
analisou.

Uso:
    python scripts/ci/duplicacao_codigo_novo.py --relatorio jscpd-report.json \
        --base 6d92a36 [--head HEAD] [--limite 5]

Sai com codigo 1 quando a porcentagem passa do limite. Quando a variavel
`GITHUB_STEP_SUMMARY` existe, o resumo em Markdown tambem e gravado nela.

Especificacao: SPEC/2026-11-27-ci-com-quality-gates.md
"""

from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
from dataclasses import dataclass, field
from pathlib import Path

CABECALHO_TRECHO = re.compile(r"^@@ -\d+(?:,\d+)? \+(?P<inicio>\d+)(?:,(?P<qtd>\d+))? @@")
LIMITE_PADRAO = 5.0
MAX_ARQUIVOS_RESUMO = 15


@dataclass(frozen=True)
class ArquivoMedido:
    caminho: str
    novas: int
    duplicadas: int

    @property
    def percentual(self) -> float:
        return 100.0 * self.duplicadas / self.novas if self.novas else 0.0


@dataclass
class Resultado:
    arquivos: list[ArquivoMedido] = field(default_factory=list)

    @property
    def novas(self) -> int:
        return sum(arquivo.novas for arquivo in self.arquivos)

    @property
    def duplicadas(self) -> int:
        return sum(arquivo.duplicadas for arquivo in self.arquivos)

    @property
    def percentual(self) -> float:
        return 100.0 * self.duplicadas / self.novas if self.novas else 0.0


def normalizar(caminho: str, raiz: Path | None = None) -> str:
    """Caminho com `/`, sem `./` inicial e relativo a `raiz` quando vier absoluto.

    O jscpd grava caminhos absolutos no relatorio; o git diff usa caminhos
    relativos a raiz do repositorio.
    """
    caminho = caminho.replace("\\", "/")
    if raiz is not None:
        prefixo = str(raiz).replace("\\", "/").rstrip("/") + "/"
        if caminho.startswith(prefixo):
            caminho = caminho[len(prefixo):]
    while caminho.startswith("./"):
        caminho = caminho[2:]
    return caminho


def linhas_adicionadas(diff: str) -> dict[str, set[int]]:
    """Le um diff unificado com contexto zero e devolve as linhas novas nao vazias."""
    adicionadas: dict[str, set[int]] = {}
    atual: str | None = None
    proxima = 0
    for linha in diff.splitlines():
        if linha.startswith("+++ "):
            destino = linha[4:].strip()
            atual = None if destino == "/dev/null" else normalizar(destino.removeprefix("b/"))
            continue
        if linha.startswith("@@"):
            cabecalho = CABECALHO_TRECHO.match(linha)
            if cabecalho:
                proxima = int(cabecalho.group("inicio"))
            continue
        if atual is None or linha.startswith(("---", "\\")):
            continue
        if linha.startswith("+"):
            if linha[1:].strip():
                adicionadas.setdefault(atual, set()).add(proxima)
            proxima += 1
    return adicionadas


def obter_diff(base: str, head: str, raiz: Path) -> str:
    comando = ["git", "diff", "--unified=0", "--no-color", "--no-ext-diff",
               "--diff-filter=AMR", "-M", base, head]
    return subprocess.run(comando, cwd=raiz, check=True, capture_output=True,
                          text=True, encoding="utf-8").stdout


def linhas_duplicadas(relatorio: dict, raiz: Path | None = None) -> dict[str, set[int]]:
    """Linhas cobertas por algum trecho duplicado, nas duas pontas de cada par."""
    duplicadas: dict[str, set[int]] = {}
    for par in relatorio.get("duplicates", []):
        for lado in ("firstFile", "secondFile"):
            trecho = par.get(lado) or {}
            if "name" not in trecho:
                continue
            caminho = normalizar(trecho["name"], raiz)
            duplicadas.setdefault(caminho, set()).update(range(trecho["start"], trecho["end"] + 1))
    return duplicadas


def arquivos_analisados(relatorio: dict, raiz: Path | None = None) -> set[str]:
    formatos = relatorio.get("statistics", {}).get("formats", {})
    return {normalizar(fonte, raiz) for formato in formatos.values() for fonte in formato.get("sources", {})}


def calcular(adicionadas: dict[str, set[int]], duplicadas: dict[str, set[int]],
             analisados: set[str]) -> Resultado:
    resultado = Resultado()
    for caminho in sorted(adicionadas):
        if caminho not in analisados:
            continue
        novas = adicionadas[caminho]
        repetidas = novas & duplicadas.get(caminho, set())
        resultado.arquivos.append(ArquivoMedido(caminho, len(novas), len(repetidas)))
    return resultado


def formatar_resumo(resultado: Resultado, limite: float) -> str:
    situacao = "dentro do limite" if resultado.percentual <= limite else "ACIMA DO LIMITE"
    linhas = [
        "## Duplicacao no codigo novo",
        "",
        f"**{resultado.percentual:.2f}%** ({resultado.duplicadas} de {resultado.novas} linhas novas) "
        f"- limite {limite:.2f}% - {situacao}",
    ]
    com_duplicacao = sorted((a for a in resultado.arquivos if a.duplicadas),
                            key=lambda a: (-a.duplicadas, a.caminho))
    if com_duplicacao:
        linhas += ["", "| Arquivo | Linhas novas | Duplicadas | % |", "|---|---:|---:|---:|"]
        for arquivo in com_duplicacao[:MAX_ARQUIVOS_RESUMO]:
            linhas.append(f"| `{arquivo.caminho}` | {arquivo.novas} | {arquivo.duplicadas} "
                          f"| {arquivo.percentual:.1f} |")
        if len(com_duplicacao) > MAX_ARQUIVOS_RESUMO:
            linhas.append(f"| ... mais {len(com_duplicacao) - MAX_ARQUIVOS_RESUMO} arquivos | | | |")
    return "\n".join(linhas) + "\n"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--relatorio", required=True, type=Path, help="jscpd-report.json")
    parser.add_argument("--base", required=True, help="commit base da comparacao")
    parser.add_argument("--head", default="HEAD")
    parser.add_argument("--limite", type=float, default=LIMITE_PADRAO, help="porcentagem maxima")
    parser.add_argument("--raiz", type=Path, default=Path.cwd(), help="raiz do repositorio git")
    args = parser.parse_args(argv)

    relatorio = json.loads(args.relatorio.read_text(encoding="utf-8"))
    raiz = args.raiz.resolve()
    resultado = calcular(linhas_adicionadas(obter_diff(args.base, args.head, raiz)),
                         linhas_duplicadas(relatorio, raiz), arquivos_analisados(relatorio, raiz))
    resumo = formatar_resumo(resultado, args.limite)
    print(resumo, end="")
    destino = os.environ.get("GITHUB_STEP_SUMMARY")
    if destino:
        with open(destino, "a", encoding="utf-8") as saida:
            saida.write(resumo)
    return 1 if resultado.percentual > args.limite else 0


if __name__ == "__main__":
    sys.exit(main())
