---
name: database-ddl-standards
description: >-
  Use esta skill sempre que criar ou alterar tabelas, colunas, índices, chaves
  estrangeiras ou scripts/migrations DDL no banco de dados.
---

# Padrões de DDL e Estrutura de Banco de Dados

Esta skill define regras estruturais e de DDL independentes de framework para criação e alteração segura de tabelas no banco de dados.

---

## 1. Versionamento e Segurança de Migrations

- **Nunca edite migrations já aplicadas:** qualquer alteração de schema deve ser feita em uma nova migration versionada seguindo a convenção do projeto.
- **Inspecione antes de criar/alterar:** antes de escrever um `CREATE TABLE` ou `ALTER TABLE`, verifique a definição atual da tabela envolvida (e das tabelas referenciadas por FK) para garantir compatibilidade exata de tipos, tamanhos e `signed/unsigned`.

---

## 2. Isolamento por Dono (Multi-Tenancy)

- **Sempre inclua o ID do dono na tabela de recursos:** toda tabela de recurso de domínio deve possuir a coluna que identifica o dono/tenant (ex.: `company_id`, `tenant_id`, `owner_id`, conforme o padrão do projeto), como `NOT NULL`, com índice dedicado e chave estrangeira para a tabela dona.
- **Índices compostos com o ID do dono:** em tabelas consultadas por status, data ou chave de busca, priorize índices compostos iniciando pelo ID do dono (ex.: `(owner_id, status)`).

---

## 3. Regras de Colunas e Tipos

- **Proibido `DEFAULT` em colunas string:** **nunca** defina cláusula `DEFAULT` em colunas de texto (`varchar`, `char`, `text`, etc.) via DDL. Valores padrão de string (como `status`, `type`, etc.) devem ser atribuídos explicitamente na aplicação.
- **Nomenclatura e encoding:** use `snake_case` em tudo; tabelas no plural, FKs no formato `<entidade>_id`, timestamps com sufixo `_at` e booleanos com nome claro (`is_default`, `active`). Garanta charset Unicode completo (ex.: `utf8mb4`) para suportar acentuação e caracteres especiais.
- **Dimensionamento de textos:** use tamanhos proporcionais ao dado (`varchar(30)` para status/enums, `varchar(150)`–`255` para nomes/títulos, `TEXT` apenas para descrições longas) e evite criar índices comuns diretamente em colunas `TEXT`.
- **Chaves primárias e estrangeiras (`FK`):**
  - Use tipo inteiro de alta capacidade (`bigint` ou equivalente) com autoincremento/identity ou UUID conforme o padrão do projeto.
  - O tipo da coluna filha (FK) deve ser **idêntico** ao da coluna pai (incluindo `signed/unsigned`).
- **Valores monetários e quantidades:** use sempre tipo decimal de precisão fixa (`decimal(12,2)` / `decimal(19,2)` para moeda; `decimal(12,4)` para quantidades fracionáveis), nunca ponto flutuante (`float`/`double`).
- **Booleanos:** use o tipo booleano nativo ou `tinyint(1)` com `NOT NULL` e valor padrão explícito (`0`/`false` ou `1`/`true`).
- **Auditoria temporal:** mantenha `created_at` (preenchido na criação) e `updated_at` (atualizado em alterações, para tabelas mutáveis).

---

## 4. Índices, Constraints e Soft Delete

- **Nomenclatura padronizada:**
  - Índices: `idx_<tabela>_<contexto>`
  - Chaves únicas: `uq_<tabela>_<contexto>`
  - Chaves estrangeiras: `fk_<tabela>_<destino>`
- **Índices de consulta:** crie índices para o ID do dono, chaves estrangeiras e colunas usadas frequentemente em filtros, buscas e ordenações.
- **Cuidado com `UNIQUE` + Soft Delete / Cancelamento:** evite `UNIQUE` combinando chaves de negócio com `status` se um registro puder ser excluído/cancelado e recriado mais de uma vez; nesses casos, valide a unicidade dos registros ativos na aplicação.
- **Política de `ON DELETE` nas FKs:**
  - `CASCADE`: para tabelas-filhas puramente dependentes do registro pai (ex.: itens de um documento).
  - `RESTRICT`: para referências que preservam histórico e não devem ser removidas enquanto referenciadas.
  - `SET NULL`: apenas para referências opcionais que podem desaparecer sem invalidar o registro pai.

---

## 5. Boas Práticas em `ALTER TABLE`

- Ao adicionar coluna `NOT NULL` em uma tabela que já pode ter dados:
  - Se for **não-string** (numérico/booleano) com padrão seguro, defina o `DEFAULT` apropriado.
  - Se for **string** (respeitando a proibição de `DEFAULT` em string), crie como `NULL`, execute o `UPDATE` de preenchimento para registros existentes (quando aplicável) e depois altere para `NOT NULL`.
- Agrupe múltiplas alterações na mesma tabela em um único `ALTER TABLE` quando suportado pelo SGBD, evitando múltiplas reconstruções de tabela.
- **Segurança em alterações destrutivas (`DROP` / `RENAME`):** antes de remover ou renomear colunas/tabelas, verifique dependências (FKs, índices e código em uso) e evite `DROP` destrutivo sem plano de transição ou migração de dados.

---

## 6. Checklist Rápido Antes de Concluir

- [ ] Nova migration criada sem editar migrations antigas.
- [ ] ID do dono presente, `NOT NULL`, indexado e com FK na tabela de recurso.
- [ ] Zero cláusulas `DEFAULT` em colunas string (`varchar` / `text` / `char`).
- [ ] Tipos das FKs idênticos às PKs referenciadas.
- [ ] Nenhum `UNIQUE` que quebre fluxos de soft delete / reaplicação.
