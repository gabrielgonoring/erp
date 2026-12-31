---
name: erp-project-standards
description: >-
  Use this skill whenever creating, editing, refactoring, debugging, or reviewing
  Spring Boot backend code — including controllers, services, repositories, entities,
  DTOs (POJO + Lombok), static mappers, Flyway migrations, business rules, paginated
  queries, structured/error logging, file uploads, application.yml properties, or unit
  tests. Enforces clean code (no nested ifs/fors), strict domain boundaries,
  multi-tenancy isolation, and consistent REST/service conventions.
---

# Padrões de Arquitetura e Código (Spring Boot)

Este guia define as convenções arquiteturais, de código limpo e de implementação para projetos backend em Spring Boot.

---

## 1. Domínios Bem Definidos e Fronteiras de Responsabilidade

- **Um agregado/subdomínio por Service (sem *God Classes*):** Cada Service deve representar um único domínio de negócio e atuar como orquestrador. Ao surgir responsabilidade de outro contexto (itens, frete, financeiro, comissões, arquivos), extraia um Service especialista.
- **Comunicação entre domínios via Service:** Um Service não deve acessar diretamente o `*Repository` de outro domínio para mutações ou regras de negócio — delegue sempre ao `*Service` dono daquele domínio.
- **Vocabulário de domínio (*Ubiquitous Language*):** Nomeie classes, métodos, DTOs e Enums com termos fiéis ao negócio, evitando nomes genéricos como `*Helper`, `*Manager`, `*Util` ou `*Processor` sem contexto.
- **Isolamento de pacotes e DTOs por domínio:** Agrupe DTOs, Mappers e Services por domínio ou módulo, sem reutilizar o mesmo DTO entre domínios distintos apenas por semelhança de campos.
- **Regras de estado no domínio dono:** Validações de ciclo de vida e transição de status (ex.: se o registro é editável ou exige itens) devem ficar encapsuladas no próprio domínio (Enum/Entidade/Service dono), nunca duplicadas em Controllers ou Services externos.

---

## 2. Coesão, Métodos Curtos e Proibição de Aninhamento

- **Métodos curtos e coesos:** Mantenha cada método com responsabilidade única e tamanho reduzido (referência: até **30–40 linhas**). Métodos públicos de Service devem ler-se como um roteiro de alto nível, extraindo sub-rotinas para métodos `private` nomeados por intenção (`validate*`, `resolve*`, `build*`, `recalculate*`).
- **Proibido `if`s aninhados (máximo 2 níveis de indentação):** Utilize **guard clauses / early return** (valide a condição inválida primeiro e lance exceção ou retorne imediatamente) em vez de `if/else` encadeados. Substitua cadeias de `if / else if` por `Map`, `Enum` ou `switch` expression.
- **Proibido `for`s aninhados (`for` dentro de `for`):** Nunca aninhe laços de repetição. Para cruzar duas coleções, pré-indexe uma delas em um `Map<K, V>` ou `Set<K>` antes do loop. Se o corpo do `for` exigir regras ou condicionais próprias, extraia o processamento do item para um método privado dedicado (ou use Streams simples e curtas, sem lambdas de múltiplas linhas).

---

## 3. Controllers REST

- Anote a classe com `@RestController`, `@RequestMapping("/api/<recurso>")` e `@RequiredArgsConstructor`, injetando o Service principal via `private final`.
- Retorne sempre `ResponseEntity<T>` com status HTTP explícito:
  - Criação (`@PostMapping`): `ResponseEntity.status(HttpStatus.CREATED).body(response)`
  - Consulta, atualização e ações (`@GetMapping`, `@PutMapping`, `@PostMapping`): `ResponseEntity.ok(response)`
  - Exclusão (`@DeleteMapping`): `ResponseEntity<Void>` retornando `ResponseEntity.noContent().build()`
- Extraia o usuário autenticado com `@AuthenticationPrincipal UserPrincipal userPrincipal` e **passe o objeto `userPrincipal` inteiro** para o método do Service chamado.
- Valide payloads JSON com `@RequestBody @Valid`. Para uploads (`consumes = MediaType.MULTIPART_FORM_DATA_VALUE`), utilize `@RequestPart(value = "...", required = false) MultipartFile` e `@ModelAttribute @Valid`.
- Em endpoints de listagem paginada (`@GetMapping`), receba filtros opcionais com `@RequestParam(required = false)`, datas ISO com `@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate` e paginação com `@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable`, retornando `ResponseEntity<Page<*SummaryResponse>>`.

---

## 4. Services, Transações e Multi-Tenancy

- Anote classes de serviço com `@Slf4j`, `@Service` e `@RequiredArgsConstructor`, declarando dependências como `private final`.
- **Transações:**
  - Use `@Transactional` em métodos que alteram estado (criação, edição, exclusão, gerenciamento de itens, cancelamento, finalização).
  - Use `@Transactional(readOnly = true)` em consultas de leitura, verificações e listagens paginadas.
- **Isolamento Multi-Tenant (`companyId`):**
  - Valide sempre o pertencimento ao tenant (`userPrincipal.getCompanyId()` ou `companyId`) em todas as operações.
  - Nunca confie apenas no ID do recurso sem filtrar por `companyId` no repositório.

---

## 5. DTOs (POJO + Lombok), Bean Validation e Mappers Estáticos

- **DTOs como POJO + Lombok:** Novos DTOs (`*Request`, `*Response`, `*SummaryResponse`) devem ser criados como **POJO com Lombok** (`@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor`), e não como `record`. **Exceção:** projeções usadas exclusivamente para recuperar dados de `SELECT new ...` no JPA/JPQL (ex.: `DueAlertSummary`) podem ser criadas como `record`.
- **Bean Validation nos Requests:** Concentre validações estruturais nos `*Request` (`@NotNull`, `@NotBlank`, `@Positive`, `List<@Valid ...>`) com mensagens em português, deixando o Service focado em regras de negócio.
- **Nunca exponha entidades JPA:** Services públicos devem retornar DTOs.
- **Mappers estáticos puros nas duas direções:**
  - Entidade -> DTO de resposta: `*Mapper.fromEntity(...)` / `*Mapper.fromEntityWithResponses(...)`.
  - POJO/DTO -> Entidade: `*Mapper.toEntity(request, ...)`.
  - Nunca injete ou chame repositórios/services dentro de um `*Mapper`.

---

## 6. Repositories, Paginação e Prevenção de N+1

- Toda consulta de recurso por ID deve exigir `companyId` (`findByIdAndCompanyId`, `existsByIdAndCompanyId`).
- Em listagens paginadas (`listSummarized`):
  - Retorne `Page<*SummaryResponse>` usando projeções direto na query JPQL em vez de carregar entidades JPA completas e coleções lazy (evitando N+1).
  - Normalize `search`: `(search != null && !search.trim().isEmpty()) ? search.trim() : null`.
  - Valide intervalo de datas (`startDate.isAfter(endDate)` -> `BAD_REQUEST`) e converta `LocalDate` para `LocalDateTime` (`atStartOfDay()` e `atTime(LocalTime.MAX)`).
  - Passe flags booleanas explícitas para a query (`hasDateRange`, `hasStartDateOnly`, `hasEndDateOnly`, `hasStatuses`) e defina status padrão quando a lista vier vazia.

---

## 7. Migrations (Flyway) e Soft Delete

- Com `spring.jpa.hibernate.ddl-auto: none`, toda criação ou alteração de tabela/coluna deve incluir uma migration versionada do Flyway em `src/main/resources/db/migration/`.
- Prefira **soft delete** por status (`DELETED`) quando o registro possuir histórico ou vínculos financeiros/fiscais.

---

## 8. Tratamento de Exceções (`ResponseStatusException`)

Lance `ResponseStatusException` com `HttpStatus` semântico e mensagens claras em português:

| Situação | `HttpStatus` | Exemplo |
| :--- | :--- | :--- |
| Recurso não encontrado (ou de outro tenant) | `HttpStatus.NOT_FOUND` (404) | `"Registro não encontrado com ID: " + id` |
| Estado inválido ou parâmetro inválido | `HttpStatus.BAD_REQUEST` (400) | `"A data inicial não pode ser posterior à data final."` |
| Violação de regra de negócio / consistência | `HttpStatus.UNPROCESSABLE_ENTITY` (422) | `"A soma das parcelas não confere com o valor total."` |

---

## 9. Cálculos Monetários (`BigDecimal`)

- Nunca use `double` ou `float` para valores monetários.
- Proteja valores opcionais contra `null` usando `BigDecimal.ZERO`.
- Separe totalizadores por tipo (`servicesAmount`, `productsAmount`, `discountAmount`, `freightAmount`, `totalAmount`).
- Ao aplicar descontos, garanta piso em zero (`if (total.compareTo(BigDecimal.ZERO) < 0) total = BigDecimal.ZERO;`).
- Utilize escala `2` e `RoundingMode.HALF_UP` para comparações e formatações monetárias.

---

## 10. Logging Estruturado (`START` / `END` / `ERROR`) e Segurança

- **Entrada e saída em métodos públicos de Service:**
  ```java
  log.info("nomeDoMetodo() - START - companyId={}, resourceId={}", companyId, resourceId);
  // ... lógica ...
  log.info("nomeDoMetodo() - END - companyId={}, resourceId={}, status={}", companyId, response.getId(), response.getStatus());
  ```
  Em listagens, registre os filtros no `START` e `totalElements`/`totalPages` no `END`.
- **Métodos privados e validações (`DEBUG` / `WARN`):**
  - Registre `log.debug(...)` em métodos privados relevantes (cálculos de totais, montagens de payload, regras de decisão e resumos) com os IDs e valores de contexto para facilitar diagnóstico em produção sem poluir o nível `INFO`.
  - Registre `log.warn(...)` antes de lançar exceções esperadas de validação ou estado inválido (`404` / `422`).
- **Logs de erro e alerta:**
  - Falha inesperada / erro interno (`500`):
    ```java
    log.error("nomeDoMetodo() - ERROR - Error when <acao em ingles> - key: {}, error: {}", key, e.getMessage());
    throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Mensagem amigável em português.", e);
    ```
  - Falha esperada / recurso ausente (`404`):
    ```java
    log.warn("nomeDoMetodo() - ERROR - Resource not found - key: {}, error: {}", key, e.getMessage());
    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recurso não encontrado: " + key, e);
    ```
- **Segurança em logs e uploads:**
  - Nunca registre tokens, senhas, chaves de API ou dados sensíveis nos logs — registre apenas IDs de contexto e `e.getMessage()`.
  - Em uploads (`MultipartFile`), valide arquivo vazio, sanitize o nome com `StringUtils.cleanPath(...)` e prefixe a chave com `UUID`.

---

## 11. Configuração de Propriedades (`application.yml`)

- Externalize configurações via variáveis de ambiente com valor padrão usando `${VAR_NAME:default}` (ou `${VAR_NAME:}` quando opcional/vazio).
- Quando houver fallback entre variáveis de ambiente, encadeie os placeholders (ex.: `${AWS_SES_REGION:${AWS_REGION:us-east-2}}`).
- Agrupe propriedades customizadas por domínio (`auth`, `cors`, `jwt`, `security`, `cloudflare.r2`, `aws.ses`, etc.), mantendo segredos e credenciais sempre parametrizados por variável de ambiente.

---

## 12. Testes Unitários (JUnit 5 + Mockito)

- Use JUnit 5 com `@ExtendWith(MockitoExtension.class)`, `@Mock` para dependências e `@InjectMocks` para o Service testado.
- Utilize `@DisplayName` descritivo em português explicando o comportamento esperado.
- Cubra tanto o fluxo feliz quanto os cenários de erro (`assertThrows(ResponseStatusException.class, ...)` validando `ex.getStatusCode()` e `verify(..., never()).save(any())` quando aplicável).

---

## 13. Entidades JPA (`@Entity`)

- **Proibido relacionamentos JPA (`@ManyToOne`, `@OneToMany`, `@OneToOne`, `@ManyToMany`):** Mapeie **apenas o campo de ID** da chave estrangeira (ex.: `private Long companyId;`, `private Long partnerId;`, `private Long orderId;`), evitando lazy loading, N+1, `LazyInitializationException` e recursão infinita.
- Busque entidades ou coleções relacionadas explicitamente via Services/Repositories quando necessário.
- Defina precisão explícita em colunas monetárias (`@Column(precision = 19, scale = 2)`) e mantenha campos de auditoria (`createdAt`, `updatedAt`).

---

## 14. Concorrência, Transações Enxutas e Integrações Externas

- Utilize controle de concorrência (`@Version` ou lock pessimista no repositório) em operações críticas como baixa de estoque e movimentações financeiras.
- Evite manter transações `@Transactional` abertas durante chamadas lentas a APIs externas ou uploads de arquivos.
- Configure timeouts explícitos (conexão e leitura) em todo client HTTP/SDK de integração externa.

---

## 15. Checklist Rápido de Revisão

Antes de finalizar qualquer implementação ou refatoração, valide:
- [ ] Domínio bem delimitado, sem acessar `*Repository` de outro domínio diretamente para regras de negócio.
- [ ] Métodos curtos, com **guard clauses / early return** e zero `if` ou `for` aninhados.
- [ ] Isolamento multi-tenant (`companyId` / `userPrincipal`) aplicado em Controller, Service e Repository.
- [ ] DTOs criados como **POJO + Lombok** e conversões feitas por **mappers estáticos puros**.
- [ ] Migration Flyway criada se houve alteração de schema.
- [ ] Logs estruturados (`START` / `END` / `ERROR`) sem dados sensíveis e testes unitários cobrindo sucesso e exceções.
