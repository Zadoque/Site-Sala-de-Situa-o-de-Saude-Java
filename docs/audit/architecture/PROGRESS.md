# Progresso da auditoria arquitetural NSS

- Repositório/branch: `Site-Sala-de-Situa-o-de-Saude-Java`, `feat/national-coverage-validation`.
- Referência baseline: `7929bc987053edf82176956c5bd08dd6b5a1c5e9`; não inclui esta refatoração.
- Escopo: auditar/refatorar arquitetura e vulnerabilidades confirmadas dos 265 arquivos Java do snapshot; sem refatorar funcionalidades alheias aos achados.
- Estimativa atual: **12–16 horas focadas restantes**. A estimativa subiu após ArchUnit encontrar 83 dependências de transporte HTTP/Servlet em services, que exigem mudanças e contratos por causa raiz, além da revisão semântica dos 265 arquivos (1/265 formalmente registrada) e da recuperação separada da cobertura.

## Contagem objetiva e eficiência

- Inventário estrutural: **265/265 baseline** registrados; `INVENTORY.csv` acompanha também os arquivos criados durante a refatoração, sem os confundir com baseline. Estado atual: **284 arquivos Java de produção**, 265 baseline e 19 adicionados no curso do trabalho.
- Classificação de esforço: **67 alto, 76 médio, 122 baixo** no baseline. Proxy determinístico baseado em tokens de fluxo (`if/for/while/case/catch/?`), não métrica ciclomática validada.
- Revisão semântica baseline formal: **1/265** (AuditEventRow, anteriormente AuditEventProjection); os demais estão pendentes. Contratos e requests adicionados são contabilizados em separado no inventário.
- Achados em `FINDINGS.csv`: 12 no total (11 anteriores + G-010). G-005 classificado como integração legítima via contrato público. G-007 confirmado e corrigido por contrato público. G-001–G-009/S-001/S-002 têm implementação registrada, mas ainda há validações focadas pendentes. G-010 descoberto e ainda sem correção.
- JaCoCo baseline antes da refatoração: **86% linhas, 71% branches, 86% métodos**, abaixo dos gates fixos de 90/75/88. É déficit preexistente, não regressão demonstrada. Recuperação de cobertura segue lote separado após arquitetura e testes de regressão.

## Etapas, estado e percentuais baseados em evidência

| Etapa | Percentual | Evidência/estado |
|---|---:|---|
| Inventário estrutural baseline | 100% | 265 linhas baseline em INVENTORY.csv; 284 arquivos atuais contabilizados. |
| Classificação de risco baseline | 100% | 265/265 categorizados nos três níveis; proxy identificado como tal. |
| Revisão semântica baseline | 0,4% | 1/265 com decisão e evidência registrada; revisão proporcional por risco ainda não iniciou em lote. |
| S-001/S-002 JWT e sessão | 100% implementação | Correções e testes focados unitários/Redis/PostgreSQL anteriores passaram; repetição ampla pós-refatoração fica na regressão final. |
| G-001–G-009: implementação/classificação | 90% | G-001–G-009 implementados ou classificados; G-004/G-009 precisam IT após mudanças; G-005 classificado; G-007 correção unitária validada. |
| G-001–G-009: validação integrada | 65% | Testes unitários prévios e 18/18 testes de comportamento neste lote; faltam IT direcionados indicados no ledger. |
| Matriz ArchUnit | 85% de cobertura de regra; aceite pendente | 25 casos executados: 24 aprovados; regra services HTTP detecta 83 arestas em 11 classes. Fronteira está fiscalizada, mas código viola a regra; não declarar conformidade. |
| Regressão arquitetural/segurança | 50% | Unitário completo anterior 266/266 e integrações direcionadas 43/43; nesta execução, os 18 testes funcionais direcionados passam e 1 regra ArchUnit falha por G-010. |
| Recuperação do gate JaCoCo | 0% | Lote separado ainda não iniciado; limites preservados. |
| Mutation testing | 0% | Não executado; deixar para após alterações arquiteturais e regressão. |
| Graphify pós-refatoração/comparação | 0% | Atualização final após concluir correções; não repetir grafo baseline. |

Percentuais são por etapa, não uma média de conclusão global. Implementado, testado unitariamente e validado por integração permanecem estados distintos.

## Débito de cobertura

- **Preexistente:** baseline JaCoCo 86/71/86, com gates obrigatórios 90/75/88.
- **Regressão da refatoração:** ainda não mensurada por um relatório pós-refatoração comparável; não atribuir o déficit baseline ao diff.
- **Testes de regressão arquitetural/segurança:** cobrem mudanças de dependência, tokens/sessões, autenticação, erros e interfaces entre features; pendem IT listados em FINDINGS.csv.
- **Recuperação de cobertura:** após concluir arquitetura/regressão, usar XML JaCoCo para priorizar classes/métodos/branches relevantes. Proibidos testes artificiais ou redução de limites.

## Eficiência, retrabalho e automação

- Custos dominantes: revisão semântica proporcional de 265 arquivos, resolução dos 83 usos HTTP/Servlet de services, validação com PostgreSQL/Redis e recuperação JaCoCo.
- Retrabalho registrado: chamadas Maven antes de preparar secret/Redis; regra ArchUnit inicialmente desatualizada e novos mocks ausentes. Ambiente agora usa segredo descartável via Python e Redis em `localhost:16380`. Nenhuma análise estrutural ampla será repetida.
- Não foi identificada expansão funcional deliberada. Mudanças de sessão atendem S-001/S-002; movimentos/contratos atendem G-001–G-009; G-010 é violação direta da matriz normativa, agora exposta pela regra.
- Automatizar com ArchUnit/AST: fronteiras de pacote, imports entre features, camadas, nomes/localização, DTOs e handlers; script: reconciliação de INVENTORY/FINDINGS e contagem JaCoCo XML; bytecode: referência executada/compilada quando AST não cobre reflexão. Raciocínio humano continua necessário para permissões, semântica de DTO, contratos HTTP, e justificativa de dependências.
- Maior consumo de tokens: logs Maven integrais e repetição de contexto/código; usar logs em arquivo com `rg` dirigido, leitura em lotes e suites de testes agrupadas. Não rodar Verify/PIT entre correções pequenas.

## Próximas ações

1. Concluir G-010 por causa raiz preservando status/contratos HTTP; preparar fixtures de upload/auditoria antes dos testes.
2. Validar G-004/G-009 com IT, classificar todos os serviços/contratos impactados e atualizar os ledgers.
3. Completar e passar a matriz ArchUnit e os testes de regressão arquitetural/segurança.
4. Revisar semanticamente por feature/risco; registrar todos os 265 baseline sem tratar esforços como equivalentes.
5. Em lote posterior, recuperar JaCoCo usando relatório XML e manter todos os gates; executar PIT dirigido e Verify uma vez ao final.
6. Atualizar Graphify backend ao fim e comparar com baseline.

Alterações não commitadas até o checkpoint autorizado; não houve merge, rebase, push prévio ou alteração de outros repositórios.
