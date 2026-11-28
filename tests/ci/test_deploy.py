"""Protecoes do deploy e verificacao do commit, sem acessar a producao."""

import gzip
import importlib.util
import io
import json
import os
from pathlib import Path
import subprocess
import sys
from urllib.error import URLError
from unittest.mock import patch

import pytest

RAIZ = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("verificar_versao", RAIZ / "scripts/deploy/verificar_versao.py")
versao = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(versao)
SHA = "a" * 40


def resposta(dados):
    return io.StringIO(json.dumps(dados))


def test_smoke_aguarda_sha_correto_e_nao_aceita_so_http_200():
    with patch.object(versao, "urlopen", side_effect=[resposta({"commit": "b" * 40}), resposta({"commit": SHA})]) as abrir:
        with patch.object(versao.time, "sleep") as dormir:
            assert versao.verificar("https://exemplo.test/", SHA, tentativas=2)
    assert abrir.call_args.args == ("https://exemplo.test/api/versao",)
    dormir.assert_called_once_with(15)


@pytest.mark.parametrize("retorno", [{}, [], {"commit": "<html>"}, {"commit": "b" * 40}])
def test_smoke_rejeita_commit_invalido_ou_antigo(retorno):
    with patch.object(versao, "urlopen", return_value=resposta(retorno)):
        assert not versao.verificar("https://exemplo.test", SHA, tentativas=1)


@pytest.mark.parametrize("erro", [URLError("indisponivel"), TimeoutError(), ValueError("JSON invalido")])
def test_smoke_repete_depois_de_falha_transitoria(erro):
    with patch.object(versao, "urlopen", side_effect=[erro, resposta({"commit": SHA})]):
        with patch.object(versao.time, "sleep"):
            assert versao.verificar("https://exemplo.test", SHA, tentativas=2)


def test_smoke_respeita_limite_total_de_dez_minutos():
    with patch.object(versao.time, "monotonic", side_effect=[0, 601]):
        with patch.object(versao, "urlopen") as abrir:
            assert not versao.verificar("https://exemplo.test", SHA)
    abrir.assert_not_called()


@pytest.mark.parametrize("url", ["http://exemplo.test", "https://", "https://user:pass@exemplo.test", "https://exemplo.test/?a=1", "https://exemplo.test/#fragmento"])
def test_cli_rejeita_url_invalida(url):
    with patch.object(sys, "argv", ["verificar_versao.py", "--url", url, "--sha", SHA]):
        with pytest.raises(SystemExit, match="2"):
            versao.main()


@pytest.mark.parametrize("sha", ["curto", "z" * 40])
def test_cli_rejeita_sha_invalido(sha):
    with patch.object(sys, "argv", ["verificar_versao.py", "--url", "https://exemplo.test", "--sha", sha]):
        with pytest.raises(SystemExit, match="2"):
            versao.main()


@pytest.mark.parametrize("confirmado,codigo", [(True, 0), (False, 1)])
def test_cli_propaga_resultado_do_smoke(confirmado, codigo):
    with patch.object(sys, "argv", ["verificar_versao.py", "--url", "https://exemplo.test", "--sha", SHA]):
        with patch.object(versao, "verificar", return_value=confirmado):
            assert versao.main() == codigo


@pytest.fixture
def servidor_simulado(tmp_path):
    """Executa o shell real com Git/Docker falsos, registrando as operacoes."""
    clone = tmp_path / "clone"
    (clone / ".git").mkdir(parents=True)
    (clone / "deploy").mkdir()
    (clone / "deploy/.env.production").touch()
    binarios = tmp_path / "bin"
    binarios.mkdir()
    registro = tmp_path / "operacoes"
    comandos = {
        "git": '''#!/usr/bin/env bash
echo "git $*" >> "$REGISTRO"
case "$1" in
  status) printf '%s' "${SUJO:-}" ;;
  rev-parse) echo "$MAIN_SHA" ;;
esac
''',
        "docker": '''#!/usr/bin/env bash
echo "docker $*" >> "$REGISTRO"
# Simula um comando que tenta ler a entrada padrao do SSH.
cat >/dev/null
case " $* " in
  *" build "*) exit "${BUILD_EXIT:-0}" ;;
  *" exec "*) echo 'dump de teste'; exit "${BACKUP_EXIT:-0}" ;;
  *"--wait-timeout 300"*) exit "${HEALTH_EXIT:-0}" ;;
esac
''',
    }
    for nome, conteudo in comandos.items():
        arquivo = binarios / nome
        arquivo.write_text(conteudo)
        arquivo.chmod(0o755)
    env = {**os.environ, "PATH": f"{binarios}:{os.environ['PATH']}", "REGISTRO": str(registro), "MAIN_SHA": SHA}

    def executar(**alteracoes):
        resultado = subprocess.run(
            ["bash", "-s", "--", str(clone), SHA],
            input=(RAIZ / "scripts/deploy/producao.sh").read_text(),
            env={**env, **alteracoes}, text=True, capture_output=True, timeout=10,
        )
        return resultado, registro.read_text() if registro.exists() else "", clone

    return executar


def test_deploy_ignora_commit_superado_sem_alterar_servidor(servidor_simulado):
    resultado, operacoes, _ = servidor_simulado(MAIN_SHA="b" * 40)
    assert resultado.returncode == 0
    assert "DEPLOY_RESULT=skipped" in resultado.stdout
    assert "checkout" not in operacoes
    assert "docker" not in operacoes


def test_deploy_preserva_alteracoes_locais(servidor_simulado):
    resultado, operacoes, _ = servidor_simulado(SUJO=" M docker-compose.prod.yml")
    assert resultado.returncode != 0
    assert "fetch" not in operacoes
    assert "docker" not in operacoes


def test_build_falho_nao_altera_containers(servidor_simulado):
    resultado, operacoes, _ = servidor_simulado(BUILD_EXIT="1")
    assert resultado.returncode != 0
    assert " up " not in operacoes


def test_backup_falho_impede_migrations_e_remove_dump_incompleto(servidor_simulado):
    resultado, operacoes, clone = servidor_simulado(BACKUP_EXIT="1")
    assert resultado.returncode != 0
    assert "--wait-timeout 300" not in operacoes
    assert not list((clone / "deploy/backups").glob("*.sql.gz"))


def test_deploy_valida_saude_e_salva_backup_antes_de_publicar(servidor_simulado):
    resultado, operacoes, clone = servidor_simulado()
    assert resultado.returncode == 0, resultado.stderr
    assert f"git checkout --detach {SHA}" in operacoes
    assert operacoes.index(" build ") < operacoes.index(" exec ") < operacoes.index("--wait-timeout 300")
    backups = list((clone / "deploy/backups").glob("*.sql.gz"))
    assert len(backups) == 1
    assert gzip.decompress(backups[0].read_bytes()) == b"dump de teste\n"
    assert backups[0].stat().st_mode & 0o077 == 0
    assert "DEPLOY_RESULT=published" in resultado.stdout


def test_deploy_nao_declara_sucesso_quando_containers_falham(servidor_simulado):
    resultado, _, _ = servidor_simulado(HEALTH_EXIT="1")
    assert resultado.returncode != 0
    assert "DEPLOY_RESULT=published" not in resultado.stdout
