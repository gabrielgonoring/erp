---
name: erp-project-standards
description: >-
  Use this skill when creating, refactoring, or reviewing controllers, services,
  business rules, paginated queries, error logs, application.yml properties, or unit tests
  in this Spring Boot ERP project. Enforces the architectural conventions modeled after
  OrderController, OrderService, CloudflareR2Service, and application.yml.
---

# Padrões do Projeto ERP

Este guia define as convenções arquiteturais e de implementação deste projeto, tendo como referência principal a classe [OrderService.java](file:///C:/Users/gabriel.borges/Downloads/erp/erp/src/main/java/company/aura/erp/service/OrderService.java).

---

## 1. Estrutura de Services e Injeção de Dependência

- Anote classes de serviço com `@Slf4j`, `@Service` e `@RequiredArgsConstructor` (Lombok).
- Declare todas as dependências como `private final` para injeção via construtor.
- Mantenha o Service principal como **orquestrador**: delegue regras específicas de subdomínios para services especialistas (ex.: `OrderItemService`, `OrderShippingService`, `OrderInvoiceService`, `ReceivedService`, `CommissionService`).
- Extraia validações, construções de entidade e recálculos para métodos `private` coesos e bem nomeados (`findOrder`, `findPartner`, `validateIfOrderIsEditable`, `buildInitialOrder`, `recalculateOrderTotals`).

---

## 2. Logging Estruturado (`START` / `END` / `ERROR`)

Todo método público de Service deve registrar entrada e saída com `log.info` no formato:

```java
log.info("nomeDoMetodo() - START - companyId={}, resourceId={}", companyId, resourceId);
// ... lógica ...
log.info("nomeDoMetodo() - END - companyId={}, resourceId={}, status={}", companyId, response.getId(), response.getStatus());
```

- Sempre inclua `companyId` e os identificadores principais da operação (`orderId`, `serviceOrderId`, `itemId`, etc.).
- Em listagens, registre os filtros no `START` e `totalElements`/`totalPages` no `END`.

Para **logs de erro**, siga o padrão de [CloudflareR2Service.java](file:///C:/Users/gabriel.borges/Downloads/erp/erp/src/main/java/company/aura/erp/modules/bucket/service/CloudflareR2Service.java):

- Falhas inesperadas / erro interno (`500 INTERNAL_SERVER_ERROR`):
  ```java
  log.error("nomeDoMetodo() - ERROR - Error when <acao em ingles> - key: {}, error: {}", key, e.getMessage());
  throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Mensagem amigável em português.", e);
  ```
- Falhas esperadas de negócio / recurso não encontrado (ex.: `NoSuchKeyException` -> `404 NOT_FOUND`):
  ```java
  log.warn("nomeDoMetodo() - ERROR - File not found in bucket - key: {}, error: {}", key, e.getMessage());
  throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Arquivo não encontrado no bucket: " + key, e);
  ```
- Sempre prefixe com `nomeDoMetodo() - ERROR -`, descreva o contexto técnico em inglês com os parâmetros relevantes e inclua `e.getMessage()`, mantendo a mensagem da `ResponseStatusException` em português.

---

## 3. Controle Transacional

- Use `@Transactional` em métodos que alteram estado (criação, edição, exclusão, adição/remoção de itens, cancelamento, fechamento).
- Use `@Transactional(readOnly = true)` em consultas de leitura complexas, verificações (ex.: `checkSimilarOnClose`) e listagens paginadas (`listSummarized`).

---

## 4. Isolamento Multi-Tenant (`companyId`)

- Todo método público deve receber `Long companyId` (ou `UserPrincipal currentUser`, extraindo `currentUser.getCompanyId()`).
- Todas as consultas e verificações em repositórios devem filtrar por `companyId` (`findByIdAndCompanyId`, `existsByIdAndCompanyId`, `findNameByIdAndCompanyId`).
- Nunca confie apenas no ID do recurso sem validar pertencimento à empresa.

---

## 5. Tratamento de Exceções (`ResponseStatusException`)

Lance `ResponseStatusException` com `HttpStatus` semântico e mensagens claras em português:

| Situação | `HttpStatus` | Exemplo |
| :--- | :--- | :--- |
| Entidade não encontrada (ou de outra empresa) | `HttpStatus.NOT_FOUND` (404) | `"Pedido não encontrado com ID: " + orderId`, `"Cliente não encontrado"` |
| Estado inválido ou parâmetro inválido | `HttpStatus.BAD_REQUEST` (400) | `"O pedido não pode ser alterado pois não está aberto."`, `"A data inicial não pode ser posterior à data final."` |
| Violação de regra de negócio / consistência | `HttpStatus.UNPROCESSABLE_ENTITY` (422) | `"A soma das parcelas (R$ %s) não confere com o valor total do pedido (R$ %s)."`, `"Não é possível excluir um pedido que possui nota fiscal vinculada."` |

---

## 6. Cálculos Monetários com `BigDecimal`

- Nunca use `double` ou `float` para valores monetários.
- Proteja valores opcionais contra `null` usando `BigDecimal.ZERO`.
- Separe os totalizadores por tipo (`servicesAmount`, `productsAmount`, `discountAmount`, `freightAmount`, `totalAmount`).
- Ao aplicar descontos, garanta piso em zero (`if (total.compareTo(BigDecimal.ZERO) < 0) total = BigDecimal.ZERO;`).
- Para comparações/formatações monetárias, utilize escala `2` e `RoundingMode.HALF_UP`.

---

## 7. Mappers e DTOs

- Novos DTOs (`*Request`, `*Response`, `*SummaryResponse`) devem ser criados como **POJO com Lombok** (`@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor`), e não como `record`.
- Services públicos devem retornar DTOs (`*Response`, `*SummaryResponse`), nunca entidades JPA diretamente.
- Utilize **mappers estáticos dedicados** nas duas direções:
  - Para montar DTOs de resposta a partir de entidades (ex.: `OrderMapper.fromEntity(...)`, `OrderMapper.fromEntityWithResponses(...)`, `OrderItemMapper.fromEntity(...)`).
  - Para criar/converter uma entidade a partir de um POJO/DTO (ex.: `*Mapper.toEntity(request, ...)`).

---

## 8. Listagens Paginadas e Filtros (`listSummarized`)

Para endpoints de listagem resumida:
- Retorne `Page<*SummaryResponse>` recebendo `Pageable`.
- Normalize `search`: `(search != null && !search.trim().isEmpty()) ? search.trim() : null`.
- Valide intervalo de datas (`startDate.isAfter(endDate)` -> `BAD_REQUEST`) e converta `LocalDate` para `LocalDateTime` usando `atStartOfDay()` e `atTime(LocalTime.MAX)`.
- Passe flags booleanas explícitas para o repositório (`hasDateRange`, `hasStartDateOnly`, `hasEndDateOnly`, `hasStatuses`) e defina status padrão quando a lista vier vazia (ex.: `List.of(OrderStatus.OPEN)`).
- Quando útil, forneça sobrecarga simplificada delegando para a assinatura completa.

---

## 9. Padrão de Testes Unitários

- Use JUnit 5 com `@ExtendWith(MockitoExtension.class)`, `@Mock` para dependências e `@InjectMocks` para o Service testado (conforme [ServiceOrderServiceTest.java](file:///C:/Users/gabriel.borges/Downloads/erp/erp/src/test/java/company/aura/erp/service/ServiceOrderServiceTest.java)).
- Utilize `@DisplayName` descritivo em português explicando o comportamento esperado.
- Cubra tanto o fluxo feliz quanto as exceções (`assertThrows(ResponseStatusException.class, ...)` validando `ex.getStatusCode()` e `verify(..., never()).save(any())` quando aplicável).

---

## 10. Padrões de Controllers (`OrderController`)

Seguindo [OrderController.java](file:///C:/Users/gabriel.borges/Downloads/erp/erp/src/main/java/company/aura/erp/controller/OrderController.java):

- Anote a classe com `@RestController`, `@RequestMapping("/api/<recurso>")` e `@RequiredArgsConstructor`, injetando o Service principal via `private final`.
- Retorne sempre `ResponseEntity<T>` com status HTTP explícito:
  - Criação (`@PostMapping`): `ResponseEntity.status(HttpStatus.CREATED).body(response)`
  - Consulta, atualização e ações (`@GetMapping`, `@PutMapping`, `@PostMapping`): `ResponseEntity.ok(response)`
  - Exclusão (`@DeleteMapping`): `ResponseEntity<Void>` retornando `ResponseEntity.noContent().build()`
- Extraia o usuário autenticado com `@AuthenticationPrincipal UserPrincipal userPrincipal` e passe o objeto `userPrincipal` inteiro para o método do Service chamado.
- Valide payloads JSON com `@RequestBody @Valid`. Para uploads (`consumes = MediaType.MULTIPART_FORM_DATA_VALUE`), utilize `@RequestPart(value = "...", required = false) MultipartFile` e `@ModelAttribute @Valid`.
- Em endpoints de listagem paginada (`@GetMapping`), receba filtros opcionais com `@RequestParam(required = false)`, datas ISO com `@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate` e paginação com `@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable`, retornando `ResponseEntity<Page<*SummaryResponse>>`.

---

## 11. Configuração de Propriedades (`application.yml`)

Seguindo [application.yml](file:///C:/Users/gabriel.borges/Downloads/erp/erp/src/main/resources/application.yml):

- Externalize configurações via variáveis de ambiente com valor padrão usando `${VAR_NAME:default}` (ou `${VAR_NAME:}` quando opcional/vazio).
- Quando houver fallback entre variáveis de ambiente, encadeie os placeholders (ex.: `${AWS_SES_REGION:${AWS_REGION:us-east-2}}` ou `${BANNER_MODE:${SPRING_BANNER_MODE:off}}`).
- Agrupe propriedades customizadas por domínio (`auth`, `cors`, `jwt`, `security.job`, `cloudflare.r2`, `aws.ses`, `springdoc`), mantendo valores sensíveis (segredos, chaves de API, credenciais) sempre parametrizados por variável de ambiente.

---

## 12. Repositories e Prevenção de N+1

- Toda consulta de recurso por ID deve exigir `companyId` (`findByIdAndCompanyId`, `existsByIdAndCompanyId`) para blindar o isolamento multi-tenant na camada de dados.
- Em listagens paginadas (`listSummarized`), utilize projeções direto para `*SummaryResponse` na query JPQL em vez de carregar entidades JPA completas e coleções lazy.

---

## 13. Migrations com Flyway e Soft Delete

- Como `spring.jpa.hibernate.ddl-auto` é `none`, toda criação ou alteração de tabela/coluna deve incluir uma migration versionada do Flyway em `src/main/resources/db/migration/`.
- Prefira **soft delete** por status (`DELETED`, como `OrderStatus.DELETED` e `CollaboratorStatus.DELETED`) quando o registro possuir histórico ou vínculos financeiros/fiscais.

---

## 14. Bean Validation nos DTOs de Entrada

- Concentre validações estruturais nos `*Request` (`@NotNull`, `@NotBlank`, `@Positive`, `List<@Valid ...>`) com mensagens em português, deixando o Service focado em regras de negócio e consistência entre entidades.

---

## 15. Coesão, Métodos Curtos e Proibição de Aninhamento

- **Métodos curtos e coesos:** Mantenha cada método com responsabilidade única e tamanho reduzido (referência: até **30–40 linhas**). Métodos públicos de Service devem atuar apenas como orquestradores de alto nível, extraindo sub-rotinas para métodos privados nomeados por intenção (`validate*`, `resolve*`, `build*`, `recalculate*`).
- **Proibido `if`s aninhados (máximo 2 níveis de indentação):** Utilize **guard clauses / early return** (valide a condição inválida primeiro e lance `ResponseStatusException` ou retorne imediatamente) em vez de `if/else` encadeados. Substitua cadeias de `if / else if` por `Map`, `Enum` ou `switch` expression.
- **Proibido `for`s aninhados (`for` dentro de `for`):** Nunca aninhe laços de repetição. Para cruzar duas coleções, pré-indexe uma delas em um `Map<K, V>` ou `Set<K>` antes do loop. Se o corpo do `for` exigir regras ou condicionais próprias, extraia o processamento do item para um método privado dedicado (ou use Streams simples e curtas, sem lambdas de múltiplas linhas).
- **Mappers puros:** Mappers estáticos devem ser funções puras — nunca injete ou chame repositórios/services dentro de um `*Mapper`.

---

## 16. Segurança em Logs e Uploads

- Nunca registre tokens, senhas, chaves de API ou dados sensíveis em `log.info`, `log.warn` ou `log.error` — logue apenas IDs de contexto e `e.getMessage()`.
- Em uploads (`MultipartFile`), valide arquivo vazio, sanitize o nome com `StringUtils.cleanPath(...)` e prefixe a chave com `UUID`, seguindo [CloudflareR2Service.java](file:///C:/Users/gabriel.borges/Downloads/erp/erp/src/main/java/company/aura/erp/modules/bucket/service/CloudflareR2Service.java).

---

## 17. Domínios Bem Definidos e Fronteiras de Responsabilidade

- **Um agregado/subdomínio por Service (sem *God Classes*):** Cada Service deve representar um único domínio de negócio (ex.: `OrderService` orquestra o pedido; `OrderItemService` cuida dos itens; `OrderShippingService` do frete; `ReceivedService` dos recebíveis; `CommissionService` das comissões). Ao surgir responsabilidade de outro contexto, extraia um Service especialista.
- **Comunicação entre domínios via Service:** Um Service não deve acessar diretamente o `*Repository` de outro domínio para mutações ou regras de negócio — delegue sempre ao `*Service` dono daquele domínio (como `ServiceOrderService` delegando para `OrderService`, `ReceivedService` e `ServiceOrderItemService`).
- **Vocabulário de domínio (*Ubiquitous Language*):** Nomeie classes, métodos, DTOs e Enums com termos fiéis ao negócio (`openOrder`, `closeOrder`, `waitingApproval`, `receivable`), evitando nomes genéricos como `*Helper`, `*Manager`, `*Util` ou `*Processor` sem contexto.
- **Isolamento de pacotes e DTOs por domínio:** Mantenha DTOs, Mappers e Services agrupados por domínio ou módulo (`dto/order/`, `dto/serviceorder/`, `modules/bucket/`), sem compartilhar o mesmo DTO entre domínios distintos apenas por semelhança de campos.
- **Regras de estado no domínio dono:** Validações de ciclo de vida e transição de status (ex.: se o registro é editável ou se determinado status exige itens) devem ficar encapsuladas no próprio domínio (Enum/Entidade/Service dono), nunca duplicadas em Controllers ou Services externos.
