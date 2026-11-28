"""Confere que o SHA do commit chega a imagem de producao do backend.

O /api/versao le GIT_SHA do ambiente do container; se o build arg deixar de
ser repassado, o smoke test do deploy nunca encontra o SHA da main.
"""

from pathlib import Path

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
