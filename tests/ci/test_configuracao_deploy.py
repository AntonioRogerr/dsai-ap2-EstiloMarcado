"""Confere a ligacao entre o build de producao e o workflow de deploy.

O /api/versao le GIT_SHA do ambiente do container; se o build arg deixar de
ser repassado, o smoke test do deploy nunca encontra o SHA da main.
"""

import os
import shutil
import subprocess
from pathlib import Path

import pytest

RAIZ = Path(__file__).resolve().parents[2]


def ler(caminho: str) -> str:
    return (RAIZ / caminho).read_text(encoding="utf-8")


def bloco_yaml(texto: str, chave: str) -> str:
    """Devolve as linhas indentadas abaixo da primeira ocorrencia de `chave:`."""
    linhas = texto.splitlines()
    for indice, linha in enumerate(linhas):
        if linha.strip() == f"{chave}:":
            recuo = len(linha) - len(linha.lstrip())
            bloco = []
            for seguinte in linhas[indice + 1:]:
                if seguinte.strip() and len(seguinte) - len(seguinte.lstrip()) <= recuo:
                    break
                bloco.append(seguinte)
            return "\n".join(bloco)
    raise AssertionError(f"chave {chave!r} nao encontrada")


def estagio_final(dockerfile: str) -> str:
    return dockerfile.rsplit("\nFROM ", 1)[1]


def test_bloco_yaml_para_na_proxima_chave_do_mesmo_nivel():
    texto = "a:\n  b: 1\n  c:\n    d: 2\ne: 3\n"
    assert bloco_yaml(texto, "a") == "  b: 1\n  c:\n    d: 2"
    assert bloco_yaml(texto, "c") == "    d: 2"


def test_estagio_final_ignora_o_estagio_de_build():
    dockerfile = "FROM maven AS build\nARG X=1\nFROM jre AS runtime\nARG Y=2\n"
    assert "ARG Y=2" in estagio_final(dockerfile)
    assert "ARG X=1" not in estagio_final(dockerfile)


def test_imagem_do_backend_exporta_git_sha_com_padrao_desconhecido():
    execucao = estagio_final(ler("src/backend/Dockerfile"))
    assert "ARG GIT_SHA=desconhecido" in execucao
    assert "ENV GIT_SHA=${GIT_SHA}" in execucao


def test_compose_de_producao_repassa_git_sha_ao_build_do_backend():
    backend = bloco_yaml(ler("docker-compose.prod.yml"), "backend")
    args = bloco_yaml(bloco_yaml(backend, "build"), "args")
    assert "GIT_SHA: ${GIT_SHA:-desconhecido}" in args


# --- Workflow de deploy -----------------------------------------------------

CONFIGURACAO = ("DEPLOY_HOST", "DEPLOY_USER", "DEPLOY_SSH_KEY", "DEPLOY_KNOWN_HOSTS",
                "DEPLOY_PATH", "AP2_URL")


def script_do_passo(workflow: str, passo: str) -> str:
    """Devolve, sem a indentacao do YAML, o `run: |` do passo com esse nome."""
    trecho = workflow.split(f"- name: {passo}\n", 1)[1].split("\n      - name: ", 1)[0]
    linhas = trecho.split("run: |\n", 1)[1].splitlines()
    recuo = min(len(linha) - len(linha.lstrip()) for linha in linhas if linha.strip())
    return "\n".join(linha[recuo:] for linha in linhas) + "\n"


def conferir_configuracao(tmp_path, valores: dict) -> tuple[str, str]:
    bash = shutil.which("bash")
    if bash is None:
        pytest.skip("bash indisponivel")
    saida = tmp_path / "github_output"
    ambiente = {"PATH": os.environ.get("PATH", ""), "GITHUB_OUTPUT": str(saida), **valores}
    script = script_do_passo(ler(".github/workflows/deploy.yml"), "Conferir configuracao do deploy")
    resultado = subprocess.run([bash, "-c", script], env=ambiente, capture_output=True,
                               text=True, check=True)
    return resultado.stdout, saida.read_text(encoding="utf-8")


def test_script_do_passo_remove_a_indentacao_do_yaml():
    workflow = ("      - name: A\n        run: |\n          echo a\n          echo b\n"
                "      - name: B\n        run: |\n          echo c\n")
    assert script_do_passo(workflow, "A") == "echo a\necho b\n"
    assert script_do_passo(workflow, "B") == "echo c\n"


def test_deploy_roda_depois_da_ci_verde_na_main():
    workflow = ler(".github/workflows/deploy.yml")
    gatilho = bloco_yaml(workflow, "workflow_run")
    nome_da_ci = ler(".github/workflows/ci.yml").split("\nname: ", 1)[1].splitlines()[0]
    assert f"workflows: [{nome_da_ci}]" in gatilho
    assert "types: [completed]" in gatilho
    assert "branches: [main]" in gatilho
    assert "github.event.workflow_run.conclusion == 'success'" in workflow
    assert "github.event.workflow_run.head_repository.full_name == github.repository" in workflow


def test_deploy_novo_cancela_o_antigo():
    assert "cancel-in-progress: true" in bloco_yaml(ler(".github/workflows/deploy.yml"), "concurrency")


def test_publica_o_sha_aprovado_pela_ci_e_confere_em_api_versao():
    workflow = ler(".github/workflows/deploy.yml")
    assert "GIT_SHA: ${{ github.event.workflow_run.head_sha }}" in workflow
    publicar = script_do_passo(workflow, "Publicar o commit aprovado")
    assert 'git checkout --detach "$2"' in publicar
    assert ('GIT_SHA="$2" docker compose --env-file deploy/.env.production '
            '-f docker-compose.prod.yml up -d --build') in publicar
    smoke = script_do_passo(workflow, "Smoke test da versao publicada")
    assert '${AP2_URL%/}/api/versao' in smoke
    assert '[ "$publicado" = "$GIT_SHA" ]' in smoke


def test_sem_configuracao_o_deploy_avisa_e_nao_falha(tmp_path):
    stdout, saida = conferir_configuracao(tmp_path, {})
    assert "pronto=false" in saida
    assert "::warning title=Deploy nao executado::" in stdout
    for nome in CONFIGURACAO:
        assert nome in stdout


def test_aviso_lista_somente_o_que_falta(tmp_path):
    valores = {nome: "valor" for nome in CONFIGURACAO if nome != "DEPLOY_KNOWN_HOSTS"}
    stdout, saida = conferir_configuracao(tmp_path, valores)
    assert "pronto=false" in saida
    assert "Configure no GitHub: DEPLOY_KNOWN_HOSTS." in stdout


def test_com_tudo_configurado_o_deploy_segue(tmp_path):
    stdout, saida = conferir_configuracao(tmp_path, {nome: "valor" for nome in CONFIGURACAO})
    assert saida.strip() == "pronto=true"
    assert "::warning" not in stdout
