# Regras para Migrations Flyway (`db/migration`)

- **Imutabilidade:** Nunca edite uma migration já versionada/aplicada; para qualquer ajuste, crie um novo arquivo `V<versao>__<descricao>.sql`.
- **Schema manual:** `spring.jpa.hibernate.ddl-auto` é `none` — toda nova tabela, coluna ou índice deve estar refletida aqui.
- **Multi-tenancy:** Tabelas de negócio devem possuir `company_id` indexado para consultas por tenant.
- **Valores monetários:** Utilize precisão explícita (ex.: `DECIMAL(19, 2)`), nunca tipos de ponto flutuante (`FLOAT` / `DOUBLE`).
