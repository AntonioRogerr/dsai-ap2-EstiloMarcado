"""A chave de deploy nao oferece shell, caminhos arbitrarios ou Docker direto."""

import importlib.util
import json
from pathlib import Path
from types import SimpleNamespace

import pytest

RAIZ = Path(__file__).resolve().parents[2]


def carregar(nome):
    spec = importlib.util.spec_from_file_location(nome, RAIZ / "scripts/deploy" / f"{nome}.py")
    modulo = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(modulo)
    return modulo


@pytest.fixture
def gate(tmp_path, monkeypatch):
    modulo = carregar("acesso_ssh")
    config = tmp_path / "config.json"
    config.write_text(json.dumps({"owner": "ubuntu", "path": "/srv/ap2"}))
    monkeypatch.setattr(modulo, "CONFIG", config)
    return modulo


@pytest.mark.parametrize("comando", ["", "bash", "id", "cat /etc/shadow", "deploy main", "deploy " + "a" * 40 + "; id", "deploy " + "a" * 40 + "\n", "deploy " + "a" * 40 + " /tmp/outro-projeto"])
def test_chave_rejeita_shell_e_injecao(gate, monkeypatch, comando):
    monkeypatch.setenv("SSH_ORIGINAL_COMMAND", comando)
    assert gate.main() == 126


def test_check_nao_precisa_de_sudo(gate, monkeypatch, capsys):
    monkeypatch.setenv("SSH_ORIGINAL_COMMAND", "check")
    assert gate.main() == 0
    assert capsys.readouterr().out == "DEPLOY_ACCESS=ok\n"


def test_gate_encaminha_apenas_sha_para_rotina_fixa(gate, monkeypatch):
    sha = "a" * 40
    monkeypatch.setenv("SSH_ORIGINAL_COMMAND", f"deploy {sha}")
    chamadas = []

    def executar(args, **kwargs):
        chamadas.append((args, kwargs))
        return SimpleNamespace(returncode=17)

    monkeypatch.setattr(gate.subprocess, "run", executar)
    assert gate.main() == 17
    args, kwargs = chamadas[0]
    assert args == ["/usr/bin/sudo", "-n", "-H", "-u", "ubuntu", "--", gate.RUNNER, sha]
    assert kwargs["stdin"] == gate.subprocess.DEVNULL


@pytest.mark.parametrize("args", [["deploy"], ["deploy", "main"], ["deploy", "a" * 40, "extra"]])
def test_rotina_sudo_rejeita_argumentos_arbitrarios(monkeypatch, args):
    modulo = carregar("executar_restrito")
    monkeypatch.setattr(modulo.sys, "argv", args)
    assert modulo.main() == 126


def test_rotina_recusa_usuario_errado(tmp_path, monkeypatch):
    modulo = carregar("executar_restrito")
    config = tmp_path / "config.json"
    config.write_text('{"owner":"ubuntu","path":"/srv/ap2"}')
    monkeypatch.setattr(modulo, "CONFIG", config)
    monkeypatch.setattr(modulo.sys, "argv", ["deploy", "a" * 40])
    monkeypatch.setattr(modulo.pwd, "getpwnam", lambda _: SimpleNamespace(pw_uid=-1))
    assert modulo.main() == 126


def test_rotina_usa_caminho_fixo_e_descarta_ambiente_do_cliente(tmp_path, monkeypatch):
    modulo = carregar("executar_restrito")
    config = tmp_path / "config.json"
    config.write_text('{"owner":"ubuntu","path":"/srv/ap2"}')
    monkeypatch.setattr(modulo, "CONFIG", config)
    monkeypatch.setattr(modulo.sys, "argv", ["deploy", "a" * 40])
    monkeypatch.setenv("BASH_ENV", "/tmp/injetar.sh")
    monkeypatch.setenv("DOCKER_HOST", "tcp://outro-servidor:2375")
    owner = SimpleNamespace(pw_uid=modulo.os.getuid(), pw_name="ubuntu", pw_dir="/home/ubuntu")
    monkeypatch.setattr(modulo.pwd, "getpwnam", lambda _: owner)
    chamadas = []

    def executar(args, **kwargs):
        chamadas.append((args, kwargs))
        return SimpleNamespace(returncode=0)

    monkeypatch.setattr(modulo.subprocess, "run", executar)
    assert modulo.main() == 0
    args, kwargs = chamadas[0]
    assert args == ["/bin/bash", modulo.ENGINE, "/srv/ap2", "a" * 40]
    assert "BASH_ENV" not in kwargs["env"]
    assert "DOCKER_HOST" not in kwargs["env"]
    assert kwargs["stdin"] == modulo.subprocess.DEVNULL
