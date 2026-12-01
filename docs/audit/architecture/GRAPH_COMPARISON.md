# Comparação Graphify

## Antes

- Repositório: backend Java NSS em `/home/dock/dev/NSS/Site-Sala-de-Situa-o-de-Saude-Java`; branch `feat/national-coverage-validation`; HEAD local `7929bc987053edf82176956c5bd08dd6b5a1c5e9`.
- O grafo atual `graphify-out/graph.json` foi confirmado pelo MCP Graphify como atualizado no commit de referência e restrito a este repositório backend.
- 2.805 nós, 9.118 relações, 122 comunidades; estimativa de 85% relações extraídas e 15% inferidas segundo estatística Graphify. Não confundir biblioteca referenciada com implementação percorrida.
- Projeção exploratória apenas de arquivos Java de produção: 265 arquivos, 472 pares relacionados, 13 componentes (com componente principal de 230 arquivos, cinco subgrafos conectados e sete nós isolados). Essa projeção foi corrigida para recuperar 47 referências FQCN locais e não é base de comparação arquitetural final.
- Evidência Graphify atual inclui `SecurityConfig`, `GrantScopeAuthorization` e relações de imports; relação inferida não é prova sem confirmação no Java.

## Depois

Pendente até implementação final. Regenerar somente o backend na mesma branch; comparar relações AST elegíveis, dependências proibidas, ciclos, fluxos entre features e dependências de `shared`, mantendo distinguíveis relações extraídas e inferidas.

## Estado do checkpoint intermediário

Este documento continua descrevendo o grafo baseline. O Graphify não foi regenerado neste checkpoint; novos contratos, DTOs de request e tipos realocados ainda não estão refletidos. Atualizar e comparar uma vez após concluir a auditoria/refatoração, conforme `PROGRESS.md`.
