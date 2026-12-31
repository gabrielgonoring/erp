# Regras do Projeto ERP

## Visão Geral do Projeto
- Backend de um **sistema ERP multi-tenant** (isolado por `companyId`) em **Java 21 + Spring Boot + MySQL (Flyway)**, responsável pela gestão de pedidos, ordens de serviço, financeiro (recebíveis e pagáveis), comissões, fiscal/NF-e, catálogo, clientes/fornecedores e colaboradores.

## Ambiente e Build (Java 21 + Maven)
- Este projeto compila e executa testes com **Java 21** (`release 21`).
- Se o `java` padrão do ambiente for outra versão (ex.: Java 17), defina `JAVA_HOME` para o JDK 21 antes de rodar o Maven no PowerShell:
  ```powershell
  $env:JAVA_HOME = "$env:USERPROFILE\.jdks\ms-21.0.13.0.2"; $env:Path = "$env:JAVA_HOME\bin;$env:Path"
  ```
- Para validar alterações rapidamente, execute:
  ```powershell
  mvn -o test -Dtest=NomeDaClasseTest
  ```

## Idioma e Convenções
- Responda sempre em **português**, mantendo mensagens de erro da API (`ResponseStatusException`), Bean Validation e `@DisplayName` dos testes em português.
- Antes de criar, editar, refatorar ou revisar código backend (controllers, services, repositories, entities, DTOs, mappers, migrations, `application.yml` ou testes), **leia e siga a skill `erp-project-standards`** em `.agents/skills/erp-project-standards/SKILL.md`.
- Ao gerar prompts ou especificações para o front-end React consumir rotas/features do backend, **leia e siga a skill `frontend-handoff-prompt`** em `.agents/skills/frontend-handoff-prompt/SKILL.md`.
- **Entidades JPA:** Nunca utilize relacionamentos JPA (`@ManyToOne`, `@OneToMany`, `@OneToOne`, `@ManyToMany`); mapeie apenas o campo de ID da chave estrangeira (ex.: `companyId`, `partnerId`, `orderId`).
- **Migrations / DDL:** Ao criar ou alterar tabelas, colunas, índices, chaves estrangeiras ou migrations DDL, **leia e siga a skill `database-ddl-standards`** em `.agents/skills/database-ddl-standards/SKILL.md`. Nunca defina valores `DEFAULT` em colunas do tipo string (`varchar`, `text`, etc.) via DDL; atribua os valores padrão explicitamente na aplicação.

## Segurança, Validação e Escopo
- **Alinhamento antes de implementar:** Ao receber o pedido de uma nova feature ou alteração com regras de negócio em aberto, **não comece a codar direto**; **leia e siga a skill `new-feature-workflow`** em `.agents/skills/new-feature-workflow/SKILL.md`, faça perguntas objetivas para esclarecer requisitos, campos, fluxos de status, validações, endpoints esperados e impactos em outros módulos, e só implemente após a confirmação.
- **Credenciais:** Nunca hardcode segredos, tokens ou chaves (`JWT_SECRET`, `CLOUDFLARE_R2_*`, `AWS_SES_*`) em código ou `application.yml`; use sempre variáveis de ambiente.
- **Validação pós-edição:** Após alterar código Java, execute os testes unitários afetados (`mvn -o test -Dtest=...`) e confirme que passaram antes de finalizar.
- **Escopo:** Não faça refatorações fora do que foi pedido nem edite migrations Flyway já existentes.
- **Evolução de regras e skills:** Sempre que identificar um novo padrão, correção recorrente ou aprendizado relevante que justifique criar uma nova skill, adicionar uma regra no `AGENTS.md` ou atualizar uma skill existente, **sugira a mudança e peça autorização explícita ao usuário após terminar a implementação**, antes de aplicá-la.

## Mapa de Domínios (Services)
Consulte este mapa para saber qual Service é dono de cada domínio antes de criar ou alterar regras de negócio. **Sempre que criar, renomear ou remover um `*Service` (ou novo domínio), atualize esta tabela:**

| Domínio | Services |
| :--- | :--- |
| **Pedidos** | `OrderService` (orquestrador), `OrderItemService`, `OrderShippingService`, `OrderInvoiceService`, `OrderInvoiceNotificationService` |
| **Orçamentos** | `QuoteService` (orquestrador), `QuoteItemService`, `QuoteNotificationService` |
| **Ordens de Serviço** | `ServiceOrderService` (orquestrador), `ServiceOrderItemService`, `ServiceOrderUpdateService` |
| **Checklists** | `ChecklistTemplateService`, `ChecklistService` |
| **Financeiro e Comissões** | `ReceivedService` (recebíveis), `PayableService` (pagáveis), `CommissionService`, `CommissionRuleService`, `ReportPaymentService`, `ReportCashFlowService` |
| **Fiscal / NF-e** | `InvoiceService`, `InvoiceXmlImportService`, `InvoiceXmlReaderService` (`modules/invoice`) |
| **Catálogo e Cadastros** | `CatalogItemService`, `CatalogCategoryService`, `PartnerService`, `CollaboratorService` |
| **Empresa e Auth** | `CompanyService`, `CompanyTermService`, `CompanyEmailService`, `UserService`, `AuthService`, `JwtService`, `CustomUserDetailsService` |
| **Monitoramento e Jobs** | `DashboardService`, `AlertService`, `JobService` |
| **Storage e E-mail** | `CloudflareR2Service` (`modules/bucket`), `EmailService`, `AmazonSesService`, `AttachmentService`, `TemplateResolverService` (`modules/email`) |
