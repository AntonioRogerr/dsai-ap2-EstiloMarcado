"""Confere que os limites de upload de fotos combinam em todas as camadas.

A foto passa pelo nginx do host, pelo multipart do Spring e pelo validador do
backend. Se uma camada ficar abaixo da seguinte, o envio de uma foto valida
falha com um erro que nao e o da API.
"""

import re
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]
NGINX_AP2 = RAIZ / "deploy/nginx/sites-available/estilomarcado-ap2.samuelsantos.qzz.io.conf"
APLICACAO = RAIZ / "src/backend/src/main/resources/application.yml"
VALIDADOR = RAIZ / "src/backend/src/main/java/br/ufpa/dsai/estilomarcado/catalogo/foto/ValidadorDeImagem.java"

UNIDADES = {"": 1, "k": 1024, "kb": 1024, "m": 1024 ** 2, "mb": 1024 ** 2}


def bytes_de(texto: str) -> int:
    valor = re.fullmatch(r"(\d+)\s*([a-zA-Z]*)", texto.strip())
    assert valor, f"tamanho invalido: {texto!r}"
    return int(valor.group(1)) * UNIDADES[valor.group(2).lower()]


def limite_do_multipart(chave: str) -> int:
    trecho = re.search(r"multipart:\n((?:\s{6}.+\n)+)", APLICACAO.read_text(encoding="utf-8"))
    assert trecho, "application.yml sem spring.servlet.multipart"
    valor = re.search(rf"{chave}:\s*(\S+)", trecho.group(1))
    assert valor, f"multipart sem {chave}"
    return bytes_de(valor.group(1))


def limite_do_validador() -> int:
    codigo = VALIDADOR.read_text(encoding="utf-8")
    expressao = re.search(r"TAMANHO_MAXIMO = ([\d\s*]+);", codigo).group(1)
    total = 1
    for fator in expressao.split("*"):
        total *= int(fator)
    return total


def test_bytes_de_entende_as_unidades_do_spring_e_do_nginx():
    assert bytes_de("2MB") == 2 * 1024 ** 2
    assert bytes_de("3m") == 3 * 1024 ** 2
    assert bytes_de("512k") == 512 * 1024
    assert bytes_de("10") == 10


def test_multipart_aceita_o_maior_arquivo_que_o_validador_aceita():
    assert limite_do_multipart("max-file-size") == limite_do_validador()


def test_requisicao_cabe_o_arquivo_mais_o_texto_alternativo():
    assert limite_do_multipart("max-request-size") > limite_do_multipart("max-file-size")


def test_nginx_do_host_nao_barra_uma_requisicao_que_o_backend_aceita():
    configuracao = NGINX_AP2.read_text(encoding="utf-8")
    limites = re.findall(r"client_max_body_size\s+(\S+);", configuracao)
    assert limites, "nginx sem client_max_body_size"
    assert all(bytes_de(limite) >= limite_do_multipart("max-request-size") for limite in limites)


def test_csp_permite_as_fotos_servidas_pela_propria_origem():
    csp = re.search(r'Content-Security-Policy "([^"]+)"', NGINX_AP2.read_text(encoding="utf-8")).group(1)
    img_src = next(diretiva for diretiva in csp.split(";") if diretiva.strip().startswith("img-src"))
    assert "'self'" in img_src.split()
