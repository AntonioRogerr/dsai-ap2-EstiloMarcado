"""Testes da preparacao do LCOV do frontend (scripts/ci/preparar_lcov.py)."""

from __future__ import annotations

import importlib.util
import subprocess
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]
_spec = importlib.util.spec_from_file_location("preparar_lcov", RAIZ / "scripts" / "ci" / "preparar_lcov.py")
lcov = importlib.util.module_from_spec(_spec)
sys.modules[_spec.name] = lcov
_spec.loader.exec_module(lcov)

LCOV_NODE = """TN:
SF:src/app/data-apresentacao.ts
DA:2,3
DA:3,0
LF:2
LH:1
end_of_record
TN:
SF:/home/runner/work/repo/src/frontend/src/app/x.ts
DA:1,1
end_of_record
"""

FONTE_TS = """import { Injectable } from '@angular/core';

/** Calcula o saldo. */
export interface Saldo {
  pontos: number;
  nivel: string;
}

export type Nivel = 'bronze' | 'prata';

/*
 * Comentario em bloco.
 */
export function somar(a: number, b: number): number {
  // soma simples
  const total = a + b;
  return total;
}
"""


def test_reescreve_caminhos_relativos_ao_frontend():
    texto, citados = lcov.reescrever_caminhos(LCOV_NODE)
    assert "SF:src/frontend/src/app/data-apresentacao.ts" in texto
    assert "SF:/home/runner/work/repo/src/frontend/src/app/x.ts" in texto
    assert "DA:2,3" in texto and texto.endswith("end_of_record\n")
    assert citados == {"src/frontend/src/app/data-apresentacao.ts",
                       "/home/runner/work/repo/src/frontend/src/app/x.ts"}


def test_descarta_registros_sem_numero_de_linha_do_source_map():
    entrada = ("SF:src/app/a.ts\nFN:undefined,calcular\nFN:3,somar\nFNDA:1,somar\n"
               "BRDA:undefined,1,0,18\nBRDA:4,0,0,1\nDA:undefined,1\nDA:4,1\nend_of_record\n")
    texto, _ = lcov.reescrever_caminhos(entrada)
    assert "undefined" not in texto
    assert texto == ("SF:src/frontend/src/app/a.ts\nFN:3,somar\nFNDA:1,somar\n"
                     "BRDA:4,0,0,1\nDA:4,1\nend_of_record\n")


def test_caminho_ja_relativo_a_raiz_nao_e_prefixado_de_novo():
    assert lcov.caminho_no_repositorio("src/frontend/src/a.ts") == "src/frontend/src/a.ts"
    assert lcov.caminho_no_repositorio(".\\src\\app\\a.ts") == "src/frontend/src/app/a.ts"


def test_linhas_executaveis_ignora_imports_tipos_comentarios_e_chaves():
    assert lcov.linhas_executaveis(FONTE_TS) == [14, 16, 17]


def test_registro_sem_cobertura_marca_todas_as_linhas_com_zero():
    registro = lcov.registro_sem_cobertura("src/frontend/src/app/novo.ts", [3, 5])
    assert registro == ("TN:\nSF:src/frontend/src/app/novo.ts\nDA:3,0\nDA:5,0\n"
                        "LF:2\nLH:0\nend_of_record\n")


def test_preparar_acrescenta_so_arquivo_novo_que_nenhum_teste_carregou():
    fontes = {"src/frontend/src/app/novo.ts": FONTE_TS,
              "src/frontend/src/app/so-tipos.ts": "export interface A {\n  b: number;\n}\n"}
    texto, acrescentados = lcov.preparar(
        LCOV_NODE,
        ["src/frontend/src/app/data-apresentacao.ts", *sorted(fontes)],
        fontes.__getitem__)
    assert acrescentados == ["src/frontend/src/app/novo.ts"]
    assert texto.count("SF:src/frontend/src/app/data-apresentacao.ts") == 1
    assert "SF:src/frontend/src/app/novo.ts\nDA:14,0\nDA:16,0\nDA:17,0\nLF:3\nLH:0" in texto
    assert "so-tipos.ts" not in texto


def git(raiz: Path, *args: str) -> str:
    return subprocess.run(["git", *args], cwd=raiz, check=True, capture_output=True, text=True).stdout.strip()


def test_main_lista_ts_novos_do_frontend_desde_a_base(tmp_path, capsys):
    git(tmp_path, "init", "-q")
    git(tmp_path, "config", "user.email", "ci@example.invalid")
    git(tmp_path, "config", "user.name", "CI")
    app = tmp_path / "src" / "frontend" / "src" / "app"
    app.mkdir(parents=True)
    (app / "antigo.ts").write_text("export const a = 1;\n")
    git(tmp_path, "add", ".")
    git(tmp_path, "commit", "-q", "-m", "base")
    base = git(tmp_path, "rev-parse", "HEAD")
    (app / "novo.ts").write_text(FONTE_TS)
    (app / "novo.spec.ts").write_text("const x = 1;\n")
    (tmp_path / "README.ts").write_text("const fora = 1;\n")
    git(tmp_path, "add", ".")
    git(tmp_path, "commit", "-q", "-m", "novo")
    entrada, saida = tmp_path / "lcov.info", tmp_path / "lcov-final.info"
    entrada.write_text(LCOV_NODE)

    assert lcov.main(["--lcov", str(entrada), "--base", base, "--saida", str(saida),
                      "--raiz", str(tmp_path)]) == 0

    final = saida.read_text(encoding="utf-8")
    assert "SF:src/frontend/src/app/novo.ts" in final
    assert "novo.spec.ts" not in final and "antigo.ts" not in final and "README.ts" not in final
    assert "sem teste que carregue o arquivo: src/frontend/src/app/novo.ts" in capsys.readouterr().out
