# Categorias e variações de serviço (2026-11-28)

## O que é e por que existe

Na entrevista, os autores da AP1 colocaram as opções de corte como prioridade
1: "A diversificação de várias opções de cortes com descrições, preços,
durações e profissionais habilitados ajudam a melhorar e atrair mais clientes
e indicações" (resposta 4, `docs/entrevista-autores-ap1-2026-11.md`).

Hoje o catálogo de cada filial é uma lista plana de serviços. Um salão que
oferece corte degradê, social, infantil e na tesoura precisa cadastrar quatro
serviços soltos, sem nada que os agrupe, e o cliente não encontra "degradê"
quando o serviço se chama "Corte". Esta especificação cria duas camadas sobre
o serviço existente:

- **Categoria** agrupa serviços da filial (ex.: *Cabelo*, *Barba*, *Estética*).
- **Variação** detalha um serviço (ex.: *Corte* → *Degradê*, *Social*,
  *Infantil*, *Tesoura*), com descrição, preço, duração e intervalo próprios.

Também cria a busca pública do catálogo por categoria, serviço ou variação,
sem diferenciar acentos e maiúsculas, como a busca de filiais (V16).

## Situação encontrada no repositório

- `servico` (V3, V14) guarda filial, nome único por filial (sem diferenciar
  maiúsculas, após aparar espaços), descrição, duração, preço, intervalo,
  `ativo` e os profissionais habilitados (`servico_profissional`, V4).
- O motor de disponibilidade e o agendamento usam o `Servico` diretamente.
  O `Atendimento` grava `servicoNome`, `precoAcordado` e `duracaoMinutos` no
  momento da reserva.
- A extensão `unaccent` existe desde a V16 e é usada pela descoberta de
  filiais (`FilialDescobertaRepository`), que normaliza o termo no Java (NFD,
  sem marcas, minúsculas) e aceita de 2 a 80 caracteres.
- `GET /api/unidades/*/servicos` e `GET /api/servicos/*` já são públicos. A
  escrita no catálogo exige o administrador da própria filial
  (`UsuarioAtual.exigirAdministradorDaUnidade`).
- Não existe nenhuma tabela de categoria ou variação.

## Regras de negócio

### Categoria

- Pertence a exatamente uma filial; o vínculo não muda depois de criada.
- Nome obrigatório de 2 a 80 caracteres após aparar espaços. Nomes
  equivalentes (sem diferenciar maiúsculas, após aparar espaços) são únicos na
  filial, inclusive entre categorias inativas. Filiais diferentes podem
  repetir nomes.
- Descrição opcional de até 500 caracteres. `ordem` é um inteiro de 0 a 999
  (padrão 0) usado para exibir as categorias; empate desempata pelo nome.
- Criar, editar, ativar e desativar exige o administrador da filial. Filial
  inativa não aceita alterações.
- Categoria é só agrupamento: desativá-la não desativa serviços nem afeta a
  agenda. No catálogo público, os serviços de uma categoria inativa aparecem
  em "sem categoria".

### Serviço na categoria

- `servico.categoria_id` é opcional. Os serviços existentes continuam sem
  categoria e funcionando como antes.
- A categoria informada precisa ser da mesma filial do serviço (senão, 422).
  Pode ser uma categoria inativa, para o administrador preparar o catálogo.
- Enviar `categoriaId` nulo remove o serviço da categoria.

### Variação

- Pertence a exatamente um serviço; o vínculo não muda depois de criada.
- Nome obrigatório de 2 a 80 caracteres após aparar espaços, único no serviço
  (mesma regra de equivalência da categoria), inclusive entre inativas.
- Descrição opcional de até 1000 caracteres. Preço obrigatório, maior ou igual
  a zero, com até duas casas. Duração obrigatória em minutos inteiros
  positivos. Intervalo opcional, em minutos inteiros não negativos. `ordem` de
  0 a 999 (padrão 0).
- Criar, editar, ativar e desativar exige o administrador da filial do serviço.
- A variação ativa só é **visível ao público** quando o serviço dela é
  agendável (ativo, filial ativa e ao menos um profissional ativo habilitado).
- Nesta entrega a reserva continua sendo feita pelo serviço. Escolher a
  variação no agendamento e gravá-la no `Atendimento` é escopo da vitrine (#14).

### Busca pública do catálogo

- `GET /api/unidades/{id}/catalogo?busca=<termo>` devolve o catálogo agendável
  da filial agrupado por categoria ativa.
- Termo opcional; com valor, de 2 a 80 caracteres sem caracteres de controle
  (senão, 400). É normalizado como na busca de filiais e comparado com
  `unaccent(lower(...))` dos nomes de categoria, serviço e variação.
- Se a categoria ou o serviço casar com o termo, o serviço aparece com todas
  as variações ativas. Se só variações casarem, o serviço aparece só com elas.
- Ordem: categorias por `ordem` e nome; serviços por nome; variações por
  `ordem` e nome. Os serviços sem categoria (ou de categoria inativa) vêm em
  `semCategoria`.
- Filial inexistente ou inativa responde 404.

### Busca de filiais pelo catálogo

- `GET /api/filiais/publicas?busca=<termo>` (descoberta de filiais) passa a
  encontrar a filial também quando o termo casa com o nome de uma categoria
  ativa, de um serviço agendável ou de uma variação ativa da filial, além do
  nome do estabelecimento e da filial. A regra de comparação é a mesma da busca
  do catálogo, definida num único trecho de SQL usado pelas duas consultas.
- Cada filial da resposta traz `correspondencias`: os itens do catálogo que
  casaram com o termo, como `Cabelo` (categoria), `Corte` (serviço) ou
  `Corte · Degradê` (variação), sem repetição e em ordem alfabética. Sem
  termo, ou quando só o nome da filial casou, a lista vem vazia.
- O cartão da filial no frontend mostra "Encontrado em:" com até três
  correspondências e "e mais N" para o restante. O campo de busca passa a
  citar serviços ("Buscar filial, salão ou serviço").

## Modelo de dados

Migrations da faixa V200:

- **V200** `categoria_servico`: `id`, `unidade_id` (FK), `nome`
  `VARCHAR(80)`, `descricao` `VARCHAR(500)`, `ordem` `INTEGER DEFAULT 0`
  (`CHECK 0..999`), `ativa` `BOOLEAN DEFAULT TRUE`; índice único
  `(unidade_id, lower(btrim(nome)))`. `servico.categoria_id` `BIGINT NULL`
  com FK para `categoria_servico`. Nenhuma coluna existente muda.
- **V201** `variacao_servico`: `id`, `servico_id` (FK), `nome`
  `VARCHAR(80)`, `descricao` `VARCHAR(1000)`, `preco` `NUMERIC(12,2)`
  (`CHECK >= 0`), `duracao_minutos` (`CHECK > 0`), `intervalo_minutos`
  (`CHECK NULL ou >= 0`), `ordem` (`CHECK 0..999`), `ativa`; índice único
  `(servico_id, lower(btrim(nome)))`.

## API

| Método e rota | Quem | O que faz |
|---|---|---|
| `GET /api/unidades/{id}/categorias` | admin da filial | lista ativas e inativas |
| `POST /api/unidades/{id}/categorias` | admin da filial | cria (201) |
| `PUT /api/categorias/{id}` | admin da filial | edita nome, descrição e ordem |
| `PATCH /api/categorias/{id}/ativar` · `/desativar` | admin da filial | muda `ativa` |
| `POST /api/unidades/{id}/servicos` · `PUT /api/servicos/{id}` | admin da filial | aceitam `categoriaId` opcional |
| `GET /api/servicos/{id}/variacoes` | público | variações ativas de um serviço agendável |
| `GET /api/servicos/{id}/variacoes?somenteAtivas=false` | admin da filial | todas as variações |
| `POST /api/servicos/{id}/variacoes` | admin da filial | cria (201) |
| `PUT /api/variacoes/{id}` | admin da filial | edita |
| `PATCH /api/variacoes/{id}/ativar` · `/desativar` | admin da filial | muda `ativa` |
| `GET /api/unidades/{id}/catalogo?busca=` | público | catálogo agrupado e busca |
| `GET /api/filiais/publicas?busca=` | público | já existia; passa a buscar no catálogo e devolve `correspondencias` |

`ServicoResponse` ganha `categoriaId` e `categoriaNome` (nulos sem categoria).

Erros seguem o padrão existente: 400 para dados inválidos, 403 sem
permissão, 404 para recurso inexistente ou não público, 409 para nome
duplicado e 422 para categoria de outra filial.

## Telas

Só o cartão da descoberta de filiais muda (correspondências da busca). A
vitrine do cliente é a #14 e a gestão pelo
administrador é a #15; ambas consomem esta API.

## O que não pode quebrar

- Sequência serviço → profissional → horário e a simplicidade de marcar: a
  reserva continua usando o serviço, com ou sem categoria e variações.
- Motor de disponibilidade (jornadas, folgas, bloqueios) e proteção contra
  reservas simultâneas: nenhuma regra de agenda muda.
- Permissões por perfil e filial: só o administrador da filial altera
  categorias e variações; a visão pública não revela itens inativos.
- Condições acordadas na reserva (`servicoNome`, `precoAcordado`,
  `duracaoMinutos` do `Atendimento`): mudar variações ou categorias não altera
  reservas feitas.
- As migrations V1–V18 continuam aplicadas na mesma ordem num banco novo, e
  os testes existentes do catálogo seguem passando.

## Critérios de aceite

- Testes de domínio, repositório (Testcontainers) e API.

## Fora do escopo

- Escolher a variação no agendamento (#14) e preço ou duração por
  profissional (#13).
- Fotos das variações (#12) e telas de administração (#15).
