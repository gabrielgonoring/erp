---
name: new-feature-workflow
description: >-
  Use esta skill ao projetar e implementar uma nova funcionalidade do zero.
  Conduz alinhamento incremental (uma pergunta por vez), revisão crítica de bugs
  e usabilidade antes de codar, implementação aderente às regras do projeto e
  validação pós-entrega.
---

# Fluxo de Criação de Nova Funcionalidade

Este guia define um processo disciplinado e independente de stack para transformar uma ideia em uma funcionalidade limpa, segura e bem integrada ao projeto.

---

## Fase 1 — Descoberta e Alinhamento Incremental (Antes de Codar)

Nunca comece a codar direto quando houver requisitos em aberto.

1. **Entenda o projeto atual primeiro:**
   - Leia as regras do repositório, guias de arquitetura e skills ativas antes de propor qualquer solução.
   - Inspecione os módulos, entidades, contratos e fluxos já existentes que se conectam à nova funcionalidade para basear suas sugestões no sistema real.
2. **Alinhe uma pergunta por vez:**
   - Quando houver decisões em aberto (escopo, fluxo de status, obrigatoriedades, integrações, permissões), faça **uma pergunta objetiva por vez** e aguarde a resposta antes de enviar a próxima.
   - Se o usuário estiver em dúvida entre opções, dê uma recomendação prática baseada em cenários reais de uso.
3. **Roteiro rápido de perguntas essenciais:**
   - Sempre que aplicável ao contexto, alinhe: **permissões/perfis** (quem visualiza, cria, edita e exclui), **ciclo de vida e histórico** (*snapshot* vs. referência viva; exclusão física vs. *soft delete*) e **listagem/filtros** (busca, paginação, filtros padrão e ordenação).
4. **Priorize simplicidade (MVP):**
   - Evite adicionar campos, travas, automações ou integrações que não foram solicitados. Se o usuário pedir simplificação, remova complexidade sem hesitar.

---

## Fase 2 — Desenho Técnico e Auditoria Crítica

Antes de iniciar a implementação, revise o desenho proposto procurando falhas escondidas:

1. **Desacoplamento, extensibilidade e performance:**
   - Se a funcionalidade puder ser reutilizada por outros módulos no futuro, modele o novo domínio de forma desacoplada (ex.: vínculo genérico por tipo + ID de destino) em vez de acoplá-lo diretamente a um único módulo.
   - Avalie se dados pesados ou detalhados devem ser carregados em endpoint separado em vez de sobrecarregar listagens ou payloads principais (evitando consultas N+1).
2. **Caça a bugs e casos de borda:**
   - **Lotes e listas:** o que acontece se o payload trouxer IDs repetidos ou lista vazia?
   - **Unicidade e soft delete:** índices únicos no banco combinados com `status` podem quebrar na segunda remoção/reaplicação; prefira validar unicidade ativa na aplicação quando aplicável.
   - **Transições de estado:** o que acontece se o usuário editar dados sem mudar o status, pular etapas intermediárias ou tentar agir em um registro já finalizado/cancelado?
   - **Auditoria e efeitos colaterais:** atualizações em lote não devem sobrescrever metadados de itens que não foram alterados.
   - **Concorrência e idempotência:** considere cliques duplos ou chamadas simultâneas (evite criações duplicadas e proteja operações críticas com trava/versão quando aplicável).
3. **Usabilidade por perfil real:**
   - Coloque-se no lugar de quem opera o sistema no dia a dia (atendente, operador, técnico, gestor).
   - Garanta que operações de **leitura** continuem funcionando em registros finalizados/cancelados, enquanto **mutações** sejam bloqueadas com mensagens claras.
   - Ofereça valores padrão sensatos na API para campos auxiliares (como ordem de exibição) quando não informados.

---

## Fase 3 — Implementação Limpa e Focada

1. **Siga integralmente as convenções do projeto:**
   - Respeite as regras de banco/migrations, modelagem de dados, separação de camadas, validação de entrada, tratamento de erros, multi-tenancy/isolamento e estilo de código definidos no repositório.
   - Registre logs úteis nos fluxos principais (início, fim e erro com IDs de contexto), sem expor senhas, tokens ou dados sensíveis.
2. **Mantenha o escopo estrito e não adivinhe regras:**
   - Não refatore código fora do necessário para a nova funcionalidade e não altere migrations já aplicadas.
   - Se surgir uma regra de negócio ambígua durante a implementação que não estava no plano, **pare e pergunte ao usuário** em vez de assumir silenciosamente.
   - Atualize mapas de domínio ou documentação estrutural do repositório apenas se exigido pelas regras do projeto.

---

## Fase 4 — Validação e Pós-Entrega

1. **Verifique com testes automatizados (Critério de Pronto):**
   - Escreva testes cobrindo fluxos felizes, casos de borda e cenários de erro.
   - Execute a suíte de testes e o build configurados no projeto após a última edição.
   - Antes de encerrar, confirme que não há código morto/não utilizado e reporte apenas arquivos, comportamentos e resultados realmente verificados.
2. **Evolução controlada de regras e skills:**
   - Se identificar um novo padrão ou regra relevante durante a entrega, **sugira a melhoria e peça autorização explícita após terminar a implementação**, antes de alterar regras ou skills do projeto.
3. **Handoff para o front-end (quando aplicável):**
   - Se o usuário solicitar integração com o front-end, utilize a skill de handoff disponível no projeto (ou forneça rotas, contratos exatos, validações e regras de UI baseados estritamente no código implementado).
