"""Testes do medidor de duplicacao no codigo novo (scripts/ci/duplicacao_codigo_novo.py)."""

from __future__ import annotations

import importlib.util
import json
import subprocess
import sys
from pathlib import Path

import pytest

RAIZ = Path(__file__).resolve().parents[2]
_spec = importlib.util.spec_from_file_location(
    "duplicacao_codigo_novo", RAIZ / "scripts" / "ci" / "duplicacao_codigo_novo.py")
dup = importlib.util.module_from_spec(_spec)
sys.modules[_spec.name] = dup
_spec.loader.exec_module(dup)


DIFF = """\
diff --git a/src/novo.ts b/src/novo.ts
new file mode 100644
--- /dev/null
+++ b/src/novo.ts
@@ -0,0 +1,4 @@
+export const a = 1;
+
+export const b = 2;
+export const c = 3;
diff --git a/src/antigo.py b/src/antigo.py
--- a/src/antigo.py
+++ b/src/antigo.py
@@ -3,0 +4,2 @@ def f():
+    x = 1
+    return x
@@ -10 +12 @@ def g():
-    return 0
+    return 1
@@ -20,2 +22,0 @@ def h():
-    a = 1
-    b = 2
diff --git a/src/sem-fim.txt b/src/sem-fim.txt
--- a/src/sem-fim.txt
+++ b/src/sem-fim.txt
@@ -1 +1 @@
-antes
\\ No newline at end of file
+depois
\\ No newline at end of file
"""


def relatorio(duplicatas, fontes):
    return {
        "duplicates": [
            {"format": "typescript",
             "firstFile": {"name": a, "start": ai, "end": af},
             "secondFile": {"name": b, "start": bi, "end": bf}}
            for (a, ai, af), (b, bi, bf) in duplicatas
        ],
        "statistics": {"formats": {"typescript": {"sources": {fonte: {} for fonte in fontes}}}},
    }


def test_linhas_adicionadas_le_trechos_e_ignora_linhas_vazias():
    adicionadas = dup.linhas_adicionadas(DIFF)
    assert adicionadas["src/novo.ts"] == {1, 3, 4}
    assert adicionadas["src/antigo.py"] == {4, 5, 12}
    assert adicionadas["src/sem-fim.txt"] == {1}


def test_linhas_adicionadas_ignora_arquivo_removido():
    diff = "--- a/x.ts\n+++ /dev/null\n@@ -1,2 +0,0 @@\n-a\n-b\n"
    assert dup.linhas_adicionadas(diff) == {}


def test_linhas_duplicadas_marca_as_duas_pontas_e_normaliza_caminho():
    rel = relatorio([(("./src/a.ts", 2, 4), ("src\\b.ts", 10, 11))], [])
    assert dup.linhas_duplicadas(rel) == {"src/a.ts": {2, 3, 4}, "src/b.ts": {10, 11}}


def test_caminhos_absolutos_do_jscpd_ficam_relativos_a_raiz():
    raiz = Path("/home/runner/work/repo")
    rel = relatorio([(("/home/runner/work/repo/src/a.ts", 1, 2), ("/outro/lugar/b.ts", 3, 3))],
                    ["/home/runner/work/repo/src/a.ts"])
    assert dup.linhas_duplicadas(rel, raiz) == {"src/a.ts": {1, 2}, "/outro/lugar/b.ts": {3}}
    assert dup.arquivos_analisados(rel, raiz) == {"src/a.ts"}
    assert dup.normalizar("C:\\repo\\src\\x.py", Path("C:/repo")) == "src/x.py"


def test_calcular_conta_so_arquivos_analisados_e_linhas_novas():
    adicionadas = {"src/a.ts": {1, 2, 3, 4}, "README.md": {1, 2, 3}, "src/b.ts": {7, 8}}
    duplicadas = {"src/a.ts": {3, 4, 5, 6}, "src/b.ts": {1, 2}}
    resultado = dup.calcular(adicionadas, duplicadas, {"src/a.ts", "src/b.ts"})
    assert [(a.caminho, a.novas, a.duplicadas) for a in resultado.arquivos] == [
        ("src/a.ts", 4, 2), ("src/b.ts", 2, 0)]
    assert resultado.novas == 6
    assert resultado.duplicadas == 2
    assert resultado.percentual == pytest.approx(33.333, rel=1e-3)


def test_sem_linhas_novas_o_percentual_e_zero():
    resultado = dup.calcular({}, {"src/a.ts": {1}}, {"src/a.ts"})
    assert resultado.novas == 0
    assert resultado.percentual == 0.0


def test_resumo_lista_arquivos_duplicados_e_situacao():
    resultado = dup.Resultado([dup.ArquivoMedido("src/a.ts", 10, 4), dup.ArquivoMedido("src/b.ts", 90, 0)])
    resumo = dup.formatar_resumo(resultado, 5.0)
    assert "**4.00%** (4 de 100 linhas novas)" in resumo
    assert "dentro do limite" in resumo
    assert "| `src/a.ts` | 10 | 4 | 40.0 |" in resumo
    assert "src/b.ts" not in resumo
    assert "ACIMA DO LIMITE" in dup.formatar_resumo(resultado, 3.0)


def test_resumo_limita_a_quantidade_de_arquivos():
    arquivos = [dup.ArquivoMedido(f"src/{i:02d}.ts", 10, 1) for i in range(dup.MAX_ARQUIVOS_RESUMO + 3)]
    resumo = dup.formatar_resumo(dup.Resultado(arquivos), 50.0)
    assert resumo.count("| `src/") == dup.MAX_ARQUIVOS_RESUMO
    assert "mais 3 arquivos" in resumo


def git(raiz: Path, *args: str) -> str:
    return subprocess.run(["git", *args], cwd=raiz, check=True, capture_output=True, text=True).stdout.strip()


@pytest.fixture
def repositorio(tmp_path: Path) -> tuple[Path, str]:
    git(tmp_path, "init", "-q")
    git(tmp_path, "config", "user.email", "ci@example.invalid")
    git(tmp_path, "config", "user.name", "CI")
    (tmp_path / "src").mkdir()
    (tmp_path / "src" / "antigo.ts").write_text("".join(f"export const v{i} = {i};\n" for i in range(10)))
    git(tmp_path, "add", ".")
    git(tmp_path, "commit", "-q", "-m", "base")
    base = git(tmp_path, "rev-parse", "HEAD")
    (tmp_path / "src" / "novo.ts").write_text("".join(f"export const n{i} = {i};\n" for i in range(20)))
    git(tmp_path, "add", ".")
    git(tmp_path, "commit", "-q", "-m", "novo")
    return tmp_path, base


@pytest.mark.parametrize("fim_duplicado, limite, saida_esperada", [(4, 5.0, 1), (1, 5.0, 0), (4, 25.0, 0)])
def test_main_falha_quando_passa_do_limite(repositorio, tmp_path_factory, monkeypatch, capsys,
                                           fim_duplicado, limite, saida_esperada):
    raiz, base = repositorio
    saida = tmp_path_factory.mktemp("saida")
    arquivo_relatorio = saida / "jscpd-report.json"
    novo, antigo = (str(raiz.resolve() / "src" / nome) for nome in ("novo.ts", "antigo.ts"))
    arquivo_relatorio.write_text(json.dumps(relatorio(
        [((novo, 1, fim_duplicado), (antigo, 1, fim_duplicado))], [novo, antigo])))
    resumo = saida / "resumo.md"
    monkeypatch.setenv("GITHUB_STEP_SUMMARY", str(resumo))

    codigo = dup.main(["--relatorio", str(arquivo_relatorio), "--base", base,
                       "--limite", str(limite), "--raiz", str(raiz)])

    assert codigo == saida_esperada
    esperado = f"({fim_duplicado} de 20 linhas novas)"
    assert esperado in capsys.readouterr().out
    assert esperado in resumo.read_text(encoding="utf-8")
