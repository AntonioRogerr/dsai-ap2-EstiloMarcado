"""Confirma o commit publicado, sem autenticar nem alterar dados da aplicacao."""

import argparse
import json
import re
import sys
import time
from urllib.error import URLError
from urllib.parse import urlsplit
from urllib.request import urlopen


def verificar(url, sha, *, tentativas=40, intervalo=15, timeout=10):
    """Uma resposta HTTP 200 so vale se a API informar o SHA esperado."""
    endpoint = f"{url.rstrip('/')}/api/versao"
    ultimo = "nenhuma resposta valida"
    prazo = time.monotonic() + 600
    for tentativa in range(tentativas):
        restante = prazo - time.monotonic()
        if restante <= 0:
            break
        try:
            with urlopen(endpoint, timeout=min(timeout, restante)) as resposta:
                dados = json.load(resposta)
            commit = dados.get("commit") if isinstance(dados, dict) else None
            if commit == sha:
                print(f"Producao confirmada: {sha}")
                return True
            ultimo = commit if isinstance(commit, str) and re.fullmatch(r"[a-f0-9]{40}", commit) else "versao ausente/invalida"
        except (URLError, OSError, ValueError):
            ultimo = "API indisponivel ou resposta invalida"
        print(f"Tentativa {tentativa + 1}/{tentativas}: {ultimo}", flush=True)
        if tentativa + 1 < tentativas:
            time.sleep(min(intervalo, max(0, prazo - time.monotonic())))
    print(f"Producao nao confirmou {sha}. Ultimo resultado: {ultimo}", file=sys.stderr)
    return False


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--url", required=True)
    parser.add_argument("--sha", required=True)
    args = parser.parse_args()
    partes = urlsplit(args.url)
    if partes.scheme != "https" or not partes.hostname or partes.username or partes.password or partes.query or partes.fragment:
        parser.error("--url deve ser uma URL HTTPS publica, sem credenciais, query ou fragmento")
    if not re.fullmatch(r"[a-f0-9]{40}", args.sha):
        parser.error("--sha deve ser um SHA Git completo")
    return 0 if verificar(args.url, args.sha) else 1


if __name__ == "__main__":
    sys.exit(main())
