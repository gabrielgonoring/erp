---
name: frontend-handoff-prompt
description: >-
  Use esta skill sempre que o usuário pedir para gerar um prompt/comando/especificação
  para uma IA de front-end (React) consumir novas rotas, alterações de contrato ou
  funcionalidades implementadas no backend.
---

# Gerador de Prompt de Integração para o Front-end (React)

Esta skill padroniza como transformar alterações ou novas funcionalidades do backend em um **prompt completo, fiel ao código real e pronto para copiar** para o agente de IA do front-end React.

---

## 1. Coleta Obrigatória no Código Real (Zero Suposições)

Antes de redigir o prompt, leia os arquivos reais envolvidos na entrega (não confie apenas em memória ou planos):
1. **Controllers (`*Controller.java`):**
   - Path base (`@RequestMapping`), métodos HTTP (`@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, `@DeleteMapping`), `@PathVariable`, `@RequestParam` (obrigatoriedade, defaults, paginação `@PageableDefault`) e status HTTP retornados (`200`, `201`, `204`).
2. **DTOs de Entrada e Saída (`*Request.java`, `*Response.java`, `*SummaryResponse.java`):**
   - Nomes exatos dos campos, tipos, anotações de validação (`@NotNull`, `@NotBlank`, `@NotEmpty`, `@Positive`, `@Size`, etc.) e campos opcionais.
3. **Enums envolvidos (`*.enums.*`):**
   - Valores exatos de cada enum que o front-end precisa enviar ou exibir.
4. **Services (`*Service.java`):**
   - Regras de negócio que afetam a UI (ex.: bloqueios por status, unicidade/duplicidade, comportamento quando parâmetro opcional é omitido, dados que vêm em endpoint separado vs. embutidos, códigos de erro `400`/`404`/`422`).

---

## 2. Estrutura Padrão do Prompt Gerado

Entregue o prompt **em português**, dentro de um bloco Markdown único (fácil de copiar), seguindo exatamente esta estrutura:

1. **Abertura e Alinhamento Obrigatório:**
   - Contextualize o objetivo da feature no React.
   - Inclua explicitamente a instrução para que a IA do React **analise o projeto front-end atual e faça perguntas objetivas sobre UI/UX** (onde posicionar telas/menus/abas/modais, comportamento visual e confirmações) **antes** de começar a codar.
2. **Rotas e Contratos por Recurso:**
   - Para cada endpoint: Método + URL, Query/Path Params, Status HTTP, Payload de Request (com obrigatoriedades e limites) e exemplo de JSON de Response.
   - Se uma rota existente ganhou campos novos (ex.: campo opcional na criação de um recurso), destaque claramente o campo adicionado.
3. **Regras de Negócio Importantes para a UI:**
   - Liste em tópicos objetivos tudo que muda o comportamento da tela (ex.: quando desabilitar botões em registros finalizados/cancelados, validações de duplicidade, carregamento separado vs. embutido).
4. **Fora de Escopo (Quando Aplicável):**
   - Deixe explícito o que **não** existe no backend (ex.: sem upload de arquivos, sem campos extras), evitando que a IA do front-end invente integrações inexistentes.

---

## 3. Regras de Qualidade

- Cite **apenas** rotas, campos, enums e comportamentos verificados nos arquivos Java atuais.
- Não exponha detalhes internos irrelevantes para o front-end (como nomes de tabelas SQL, repositórios ou mappers), foque no **contrato HTTP + comportamento esperado na UI**.
- Mantenha o prompt direto, organizado por blocos e sem verbosidade desnecessária.
