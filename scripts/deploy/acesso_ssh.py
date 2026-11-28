#!/usr/bin/python3 -I
"""Comando forcado da chave SSH: aceita somente check ou deploy <SHA>."""

import json
from pathlib import Path
import re
import subprocess
import sys
import os

CONFIG = Path("/etc/estilo-marcado-ap2-deploy.json")
RUNNER = "/usr/local/libexec/estilo-marcado-ap2/deploy.py"


def main():
    comando = os.environ.get("SSH_ORIGINAL_COMMAND", "")
    if comando == "check":
        print("DEPLOY_ACCESS=ok")
        return 0
    pedido = re.fullmatch(r"deploy ([a-f0-9]{40})", comando)
    if not pedido:
        print("Acesso restrito: use check ou deploy <SHA completo>.", file=sys.stderr)
        return 126
    config = json.loads(CONFIG.read_text())
    return subprocess.run(
        ["/usr/bin/sudo", "-n", "-H", "-u", config["owner"], "--", RUNNER, pedido[1]],
        stdin=subprocess.DEVNULL, check=False,
    ).returncode


if __name__ == "__main__":
    sys.exit(main())
