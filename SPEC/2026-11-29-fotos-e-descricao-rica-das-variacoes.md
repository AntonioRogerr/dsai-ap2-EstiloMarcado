# Fotos e descrição rica das variações de serviço (2026-11-29)

## O que é e por que existe

Os autores da AP1 colocaram as opções de corte como prioridade 1: "A
diversificação de várias opções de cortes com descrições, preços, durações e
profissionais habilitados ajudam a melhorar e atrair mais clientes e
indicações" (resposta 4, `docs/entrevista-autores-ap1-2026-11.md`). A
especificação `2026-11-28-categorias-e-variacoes-de-servico.md` criou as
variações (Corte → Degradê, Social, Infantil). Falta mostrar como cada corte
fica e para quem ele é indicado: um cliente escolhe um degradê pela foto, não
pelo nome.

Esta especificação acrescenta às variações:

- **fotos** enviadas pelo administrador da filial, com ordem, uma foto de capa
  e texto alternativo para leitores de tela;
- **recomendações** em texto: para que tipo de cabelo a variação é indicada e
  qual a manutenção.

## Situação encontrada no repositório

- Não há upload de arquivo no backend: nenhum `MultipartFile` nem configuração
  de multipart. O `application.yml` não limita o tamanho da requisição.
- O nginx do host (`deploy/nginx/sites-available/*.conf`) recusa corpos acima
  de 2 MB (`client_max_body_size 2m`) e repassa `/api/` ao backend. A CSP já
  permite `img-src 'self'`, então imagens servidas pela própria origem não
  precisam de domínio novo.
- O nginx do container do frontend tem uma regra por extensão
  (`location ~* \.(png|jpe?g|...)$`) que tem prioridade sobre `/api/`: uma URL
  de API terminada em `.jpg` seria tratada como arquivo estático. As URLs das
  fotos não podem ter extensão.
- O backend roda como usuário `app`, sem volume gravável além dos de leitura
  (`deploy/firebase`, `deploy/mcp`).
- `variacao_servico` (V201) guarda nome, descrição, preço, duração, intervalo,
  ordem e ativa.

## Regras de negócio

### Envio de foto

- Só o administrador da filial da variação envia, edita, reordena, escolhe a
  capa e apaga fotos. Filial inativa não aceita alterações (403).
- Formatos aceitos: **JPEG e PNG**, reconhecidos pelos primeiros bytes do
  arquivo. O `Content-Type` e o nome enviados pelo navegador são ignorados.
- Tamanho máximo de **2 MB** por arquivo, abaixo do limite do nginx. Largura e
  altura entre **200 e 4000 px**.
- Toda imagem aceita é **decodificada e gravada de novo** no mesmo formato.
  Isso descarta metadados (EXIF, incluindo localização GPS) e qualquer conteúdo
  que não seja a imagem. Arquivo que não decodifica é recusado (400).
- **Texto alternativo** obrigatório, de 3 a 200 caracteres após aparar
  espaços.
- No máximo **8 fotos por variação** (422 ao passar disso).
- A primeira foto de uma variação vira a capa. A ordem nova é a seguinte à
  maior existente.

### Organização das fotos

- Editar muda o texto alternativo e a ordem (0 a 999).
- Escolher outra capa tira a marca da capa anterior. O banco garante no máximo
  uma capa por variação.
- Apagar a capa promove a próxima foto pela ordem, se houver. O arquivo é
  removido do armazenamento depois que a transação termina.

### Exibição pública

- `GET /api/variacoes/{id}/fotos` mostra as fotos ao público só quando a
  variação está ativa e o serviço dela é agendável (as mesmas regras da lista
  pública de variações). O administrador da filial vê as fotos de qualquer
  variação dela.
- `GET /api/fotos/{id}/conteudo` devolve os bytes com o `Content-Type` gravado,
  `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `ETag` e
  `Cache-Control` público de 1 dia. `If-None-Match` igual responde 304. Foto de
  variação que o público não vê responde 404.
- O catálogo público da filial e a lista pública de variações trazem a capa
  (`id`, `url` e `textoAlternativo`) e as recomendações.

### Miniaturas

- No envio, se a foto tiver mais de **400 px** no lado maior, o servidor grava
  também uma miniatura reduzida para 400 px nesse lado, no mesmo formato e na
  mesma proporção, sem metadados. Foto com até 400 px nos dois lados não ganha
  cópia: a miniatura é a própria foto.
- `GET /api/fotos/{id}/miniatura` segue as mesmas regras de visibilidade e os
  mesmos cabeçalhos de `/conteudo`, com ETag próprio. Sem miniatura gravada,
  devolve a foto original.
- As respostas de foto e a capa trazem `urlMiniatura`, para a listagem carregar
  a versão pequena e abrir a original só quando o cliente pedir.
- Apagar a foto apaga também a miniatura.

### Recomendações

- `indicadoPara` (ex.: "cabelos lisos e ondulados") e `manutencao` (ex.:
  "retoque a cada 3 semanas"), opcionais, até 300 caracteres cada; texto vazio
  é gravado como ausente.

## Modelo de dados

**V202**:

- `foto_variacao`: `id`, `variacao_id` (FK), `arquivo` `VARCHAR(64)` único
  (nome gerado, sem dado do cliente), `tipo_conteudo` (`image/jpeg` ou
  `image/png`), `tamanho_bytes`, `largura`, `altura`, `texto_alternativo`
  `VARCHAR(200)`, `ordem` (`CHECK 0..999`), `capa` `BOOLEAN`, `criada_em`.
  Índice único parcial `(variacao_id) WHERE capa`.
- `variacao_servico` ganha `indicado_para` e `manutencao` `VARCHAR(300)`.

**V203**: `foto_variacao` ganha `arquivo_miniatura` (`VARCHAR(64)`, único,
nulo quando a foto não precisa de miniatura), `largura_miniatura` e
`altura_miniatura`, preenchidos juntos ou todos nulos.

## Armazenamento

- Interface `ArmazenamentoDeFotos` (gravar, ler, apagar), com implementação em
  disco na pasta `app.fotos.diretorio` (padrão `./dados/fotos`). Em produção, a
  pasta é um volume Docker próprio (`fotos_catalogo`), gravável pelo usuário
  `app`.
- O nome do arquivo é um UUID gerado pelo servidor. Leitura e escrita recusam
  qualquer caminho fora da pasta configurada.

## API

| Método e rota | Quem | O que faz |
|---|---|---|
| `POST /api/variacoes/{id}/fotos` (multipart `arquivo`, `textoAlternativo`) | admin da filial | envia (201) |
| `GET /api/variacoes/{id}/fotos` | público / admin | lista por ordem |
| `PUT /api/fotos/{id}` | admin da filial | texto alternativo e ordem |
| `PATCH /api/fotos/{id}/capa` | admin da filial | escolhe a capa |
| `DELETE /api/fotos/{id}` | admin da filial | apaga (204) |
| `GET /api/fotos/{id}/conteudo` | público | bytes da imagem |
| `GET /api/fotos/{id}/miniatura` | público | bytes da miniatura (ou da original) |

`VariacaoServicoRequest` e `VariacaoServicoResponse` ganham `indicadoPara` e
`manutencao`; a resposta ganha `capa`.

## Telas

Nenhuma tela nova: a vitrine (#14) e a gestão (#15) vão exibir e enviar as
fotos. Esta entrega inclui a função de apresentação do frontend que monta a
capa de uma variação (URL, texto alternativo e imagem substituta quando não há
foto), testada com `node --test`.

## Implantação

- `spring.servlet.multipart.max-file-size: 2MB` e `max-request-size: 2MB`.
- `docker-compose.prod.yml`: volume `fotos_catalogo` montado em
  `/var/lib/estilo-marcado/fotos` e `APP_FOTOS_DIRETORIO` apontando para ele.
- O nginx do host mantém `client_max_body_size 2m` e a CSP `img-src 'self'`,
  já compatíveis. Um teste em `tests/ci` confere que nenhuma das duas regras
  muda sem que o limite do backend acompanhe.

## O que não pode quebrar

- Reserva, motor de disponibilidade e snapshot do `Atendimento`: as fotos e as
  recomendações são só apresentação da variação.
- Permissões por perfil e filial: nada de foto ou conteúdo de variação inativa
  aparece ao público.
- O catálogo e as variações existentes continuam respondendo igual, só com os
  campos novos.

## Critérios de aceite

- Testes de validação de upload, de permissão e de renderização.

## Fora do escopo

- Armazenamento S3 (a interface permite acrescentá-lo depois).
- Gerar outros tamanhos além da miniatura de 400 px.
- Exibir e enviar fotos nas telas (#14 e #15).
