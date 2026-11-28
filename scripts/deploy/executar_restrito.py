#!/usr/bin/python3 -I
"""Entrada do sudo: deploy de um SHA, com caminho e script fixados pelo admin."""

import json
import os
from pathlib import Path
import pwd
import re
import subprocess
import sys

CONFIG = Path("/etc/estilo-marcado-ap2-deploy.json")
ENGINE = "/usr/local/libexec/estilo-marcado-ap2/producao.sh"


def main():
    if len(sys.argv) != 2 or not re.fullmatch(r"[a-f0-9]{40}", sys.argv[1]):
        print("Informe somente um SHA completo.", file=sys.stderr)
        return 126
    config = json.loads(CONFIG.read_text())
    owner = pwd.getpwnam(config["owner"])
    if os.getuid() != owner.pw_uid:
        print("Usuario de execucao invalido.", file=sys.stderr)
        return 126
    return subprocess.run(
        ["/bin/bash", ENGINE, config["path"], sys.argv[1]],
        stdin=subprocess.DEVNULL,
        cwd=owner.pw_dir,
        env={"HOME": owner.pw_dir, "USER": owner.pw_name, "LOGNAME": owner.pw_name,
             "PATH": "/usr/local/bin:/usr/bin:/bin", "LANG": "C.UTF-8"},
        check=False,
    ).returncode


if __name__ == "__main__":
    sys.exit(main())
