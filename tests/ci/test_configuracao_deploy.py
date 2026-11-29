"""Confere a ligacao entre o build de producao e o workflow de deploy.

O /api/versao le GIT_SHA do ambiente do container; se o build arg deixar de
ser repassado, o smoke test do deploy nunca encontra o SHA da main.
"""

import os
import re
import shutil
import subprocess
import textwrap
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


PASTA_DAS_FOTOS = "/var/lib/estilo-marcado/fotos"


def test_backend_de_producao_guarda_as_fotos_num_volume_proprio():
    compose = ler("docker-compose.prod.yml")
    backend = bloco_yaml(compose, "backend")
    assert f"APP_FOTOS_DIRETORIO: {PASTA_DAS_FOTOS}" in bloco_yaml(backend, "environment")
    assert f"- fotos_catalogo:{PASTA_DAS_FOTOS}" in bloco_yaml(backend, "volumes")
    volumes_nomeados = compose.split("\nvolumes:\n", 1)[1].split("\nnetworks:", 1)[0]
    assert "fotos_catalogo:" in volumes_nomeados


def test_pasta_das_fotos_e_do_usuario_que_roda_o_backend():
    execucao = estagio_final(ler("src/backend/Dockerfile"))
    criacao = execucao.split("USER app", 1)[0]
    assert f"mkdir -p {PASTA_DAS_FOTOS}" in criacao
    assert "chown -R app:app /var/lib/estilo-marcado" in criacao


# --- Workflow de deploy -----------------------------------------------------

CONFIGURACAO = {
    "DEPLOY_HOST": "deploy.example.test",
    "DEPLOY_USER": "deploy-estilo-ap2",
    "DEPLOY_SSH_KEY": "chave-ficticia-do-teste",
    "DEPLOY_KNOWN_HOSTS": "identidade-ficticia-do-teste",
    "AP2_URL": "https://app.example.test",
}


def script_do_passo(workflow: str, identificador: str) -> str:
    """Busca pelo id estavel, respeitando tambem etapas `uses` sem nome."""
    for trecho in re.split(r"(?m)^      - ", workflow)[1:]:
        linhas = trecho.splitlines()
        if f"        id: {identificador}" not in linhas:
            continue
        for indice, linha in enumerate(linhas):
            if linha == "        run: |":
                script = []
                for seguinte in linhas[indice + 1:]:
                    if seguinte.strip() and not seguinte.startswith("          "):
                        break
                    script.append(seguinte)
                return textwrap.dedent("\n".join(script)).rstrip() + "\n"
            if linha.startswith("        run: "):
                return linha.removeprefix("        run: ") + "\n"
        raise AssertionError(f"passo {identificador!r} sem run")
    raise AssertionError(f"passo {identificador!r} nao encontrado")


def conferir_configuracao(tmp_path, valores: dict) -> tuple[str, str]:
    bash = shutil.which("bash")
    if bash is None:
        pytest.skip("bash indisponivel")
    saida = tmp_path / "github_output"
    ambiente = {
        "PATH": os.environ.get("PATH", ""), "GITHUB_OUTPUT": str(saida),
        "GITHUB_STEP_SUMMARY": str(tmp_path / "github_summary"),
        "DEPLOY_SHA": "a" * 40, "DEPLOY_PORT": "22", **valores,
    }
    script = script_do_passo(ler(".github/workflows/deploy.yml"), "configuracao")
    resultado = subprocess.run([bash, "--noprofile", "--norc", "-e", "-o", "pipefail", "-c", script],
                               env=ambiente, capture_output=True,
                               text=True, check=True)
    return resultado.stdout, saida.read_text(encoding="utf-8")


def test_script_do_passo_remove_a_indentacao_do_yaml():
    workflow = ("      - name: Nome de exibicao alterado\n        id: a\n        run: |\n          echo a\n          echo b\n"
                "      - uses: actions/checkout@v4\n"
                "      - name: Outro nome\n        id: b\n        run: echo c\n")
    assert script_do_passo(workflow, "a") == "echo a\necho b\n"
    assert script_do_passo(workflow, "b") == "echo c\n"


def test_deploy_roda_depois_da_ci_verde_na_main():
    workflow = ler(".github/workflows/deploy.yml")
    gatilho = bloco_yaml(workflow, "workflow_run")
    nome_da_ci = ler(".github/workflows/ci.yml").split("\nname: ", 1)[1].splitlines()[0]
    assert f"workflows: [{nome_da_ci}]" in gatilho
    assert "types: [completed]" in gatilho
    assert "branches: [main]" in gatilho
    assert "github.event.workflow_run.conclusion == 'success'" in workflow
    assert "github.event.workflow_run.head_repository.full_name == github.repository" in workflow


def test_deploy_novo_aguarda_o_deploy_em_andamento():
    assert "cancel-in-progress: false" in bloco_yaml(ler(".github/workflows/deploy.yml"), "concurrency")


def test_publica_o_sha_aprovado_pela_ci_e_confere_em_api_versao():
    workflow = ler(".github/workflows/deploy.yml")
    assert "DEPLOY_SHA: ${{ github.event.workflow_run.head_sha }}" in workflow
    assert "ref: ${{ github.event.workflow_run.head_sha }}" in workflow
    publicar = script_do_passo(workflow, "publicar")
    assert '"deploy $DEPLOY_SHA"' in publicar
    assert '< scripts/deploy/producao.sh' not in publicar
    smoke = script_do_passo(workflow, "smoke")
    assert 'scripts/deploy/verificar_versao.py --url "$AP2_URL" --sha "$DEPLOY_SHA"' in smoke


def test_sem_configuracao_o_deploy_avisa_e_nao_falha(tmp_path):
    stdout, saida = conferir_configuracao(tmp_path, {})
    assert "ready=false" in saida
    assert "::warning::" in stdout
    for nome in CONFIGURACAO:
        assert nome in stdout


def test_aviso_lista_somente_o_que_falta(tmp_path):
    valores = {nome: valor for nome, valor in CONFIGURACAO.items() if nome != "DEPLOY_KNOWN_HOSTS"}
    stdout, saida = conferir_configuracao(tmp_path, valores)
    assert "ready=false" in saida
    assert "Configure DEPLOY_KNOWN_HOSTS" in stdout
    assert all(nome not in stdout for nome in valores)


def test_com_tudo_configurado_o_deploy_segue(tmp_path):
    stdout, saida = conferir_configuracao(tmp_path, CONFIGURACAO)
    assert saida.strip() == "ready=true"
    assert "::warning" not in stdout


@pytest.mark.parametrize("nome,valor", [
    ("DEPLOY_HOST", "-oProxyCommand=sh"),
    ("DEPLOY_USER", "usuario;comando"),
    ("DEPLOY_SHA", "main"),
    ("DEPLOY_PORT", "0"),
    ("DEPLOY_PORT", "65536"),
    ("DEPLOY_PORT", "invalida"),
    ("AP2_URL", "http://app.example.test"),
])
def test_configuracao_invalida_impede_o_deploy(tmp_path, nome, valor):
    with pytest.raises(subprocess.CalledProcessError):
        conferir_configuracao(tmp_path, {**CONFIGURACAO, nome: valor})


# --- README -----------------------------------------------------------------

URL_AP1 = "https://estilomarcado.samuelsantos.qzz.io"


def url_de_producao_do_guia() -> str:
    linha = next(linha for linha in ler("deploy/CI_CD.md").splitlines() if linha.startswith("| `AP2_URL` |"))
    return re.search(r"`(https://[^`]+)`", linha.split("|")[2]).group(1)


def test_readme_publica_a_url_que_o_deploy_verifica():
    readme = ler("README.md")
    topo = next(linha for linha in readme.splitlines() if linha.startswith("- **Aplicação em produção:**"))
    implantacao = readme.split("## 14. Implantação em produção", 1)[1].split("\n## ", 1)[0]
    assert f"<{url_de_producao_do_guia()}>" in topo
    assert f"<{url_de_producao_do_guia()}>" in implantacao


def test_readme_nao_aponta_a_producao_para_a_url_da_ap1():
    assert URL_AP1 not in ler("README.md")

