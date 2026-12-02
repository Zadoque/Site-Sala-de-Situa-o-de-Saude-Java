# Progresso da auditoria arquitetural NSS

- Repositório: `Site-Sala-de-Situa-o-de-Saude-Java`; branch exclusiva `feat/national-coverage-validation`.
- Checkpoint de referência: `222082bdcc885f0c2bc21f69c1fba7630061a93e`; baseline pré-refatoração: `7929bc987053edf82176956c5bd08dd6b5a1c5e9`.
- Commit `a522f51` (`refactor(architecture): remove transport types from services`) foi publicado em `origin/feat/national-coverage-validation`. Alterações posteriores seguem locais até o checkpoint por causa raiz; sem force push, merge, rebase ou reset.
- Escopo: auditoria/refatoração arquitetural e vulnerabilidades confirmadas no backend; preservar REST, MVC, regras funcionais, PostgreSQL, Redis e os limites de qualidade.
- Estimativa restante: **18–28 horas focadas**, incluindo margem. JaCoCo/PIT são lote final separado.

## Estado atual e próximo passo

A varredura Graphify/estrutural cobre os 265 arquivos do baseline e não será repetida. O inventário contém 288 registros: 265 caminhos baseline (inclui dois tipos removidos nesta tarefa) + 23 adições; 286 fontes Java existem atualmente. A reconciliação automatizada passou. Risco baseline: 67 alto, 76 médio, 122 baixo. Há revisão semântica focada com evidência em 16/265 itens baseline e nos 23 adicionados; isso não equivale à auditoria completa por feature. Evidências adicionais de G-001–G-010 serão reconciliadas antes de qualquer releitura. Classes simples serão verificadas em grupos determinísticos; sem ensaios individuais artificiais.

`FINDINGS.csv` contém 20 IDs: G-001–G-017 e S-001–S-003. G-005 é integração válida; G-007 foi corrigido por contrato público. S-001/S-002 foram corrigidos e validados em testes unitários e integrações Redis/PostgreSQL. G-001–G-009 têm correções/classificações anteriores; G-004/G-009 ainda requerem integrações dirigidas. G-010 removeu dependências HTTP/Servlet dos services e passou 82 testes unitários e 25 ArchUnit; IT PostgreSQL de auditoria/publicação pendentes.

G-012/IND-003 foi implementado localmente e validado: `AuthController` delega a `AuthApplicationService` (HTTP binding/cookies/status permanecem no controller), dois command records redundantes foram removidos. 26 testes unitários e 17 `AuthControllerContractIT` passaram; perfil H2, integração PostgreSQL/Redis ainda pendente. Uma nova classe de produção foi necessária porque nenhum service existente possuía a orquestração completa dos casos de uso de autenticação; o tipo aninhado `AuthenticatedSession` mantém refresh token fora da camada HTTP sem criar DTO/abstração adicional.

S-003/IND-001 e parte de G-011/IND-002 seguem **em implementação local, não publicadas**: autorização contextual humana/animal movida aos services antes de consulta/cache e filtros territoriais estendidos a todos os níveis. Quatro suítes direcionadas passaram (30/30); proxy Spring Method Security e contenção real da consulta PostgreSQL ainda não foram testados. G-011 permanece parcial; IND-004 (concessões) e IND-009 (auditoria contextual) pendentes.

IND-003, IND-005–008 e a negação geral das rotas ainda precisam de tratamento/classificação conforme `FINDINGS.csv`. IND-010 está consolidado com a lacuna ArchUnit/documentação de projections. IND-011 é melhoria opcional e não bloqueia. Não há bypass HTTP público ou rota sem proteção comprovados até aqui.

## Decisões normativas

- Preservar monólito modular por feature, REST/MVC e contratos existentes.
- Shared contém mecanismos transversais; cada feature é dona das suas políticas. RBAC, ReBAC e ABAC são distintos e aplicados conforme o caso.
- Autorização contextual ocorre na fronteira do caso de uso, antes de consulta/cache; chamadas internas falham fechadas.
- Não inventar hierarquias/permissões. Conciliar concessões, papéis e vínculos com RFC v1.7.
- Não abstrair SQL interschema sem alternativa transacional correta demonstrada. Não refatorar `@ModelAttribute` sem ganho observado.
- Déficit JaCoCo preexistente: 86% linhas, 71% branches, 86% métodos vs gates imutáveis 90/75/88. Regressão pós-refatoração ainda não medida.

## Plano, dependências e gates

| Etapa | Estado/trabalho restante | Volume indicativo | Dependência | Estimativa | Encerramento |
|---|---|---:|---|---:|---|
| 1. Auditoria e consolidação | Reconciliar evidência de G-001–G-010, classificar achados independentes e manter ledger/inventário sem duplicatas; sem nova varredura. | 4–5 artefatos | Nenhuma | 1–2h | Estados implementado/validado/pendente e evidência alinhados. |
| 2. Refatoração arquitetural | Concluir validação de G-010; extrair orquestração de autenticação; alinhar exceções e regra de projections. | 5–10 arquivos de código/teste a revisar ou mudar; 13 services de G-010 não serão refeitos | Etapa 1 | 2.5–4h | Controller focado em HTTP; fronteiras e convenções documentadas/testadas. |
| 3. Modularização e segurança | Completar S-003/G-011, regras de concessão, auditoria contextual, papéis, SQL interschema e cobertura de autorização de todas as rotas. | ~10–16 arquivos de código/teste, contando lote atual | Etapa 1; RFC v1.7 e fixtures existentes | 4–6h | Escopo efetivo contido; negação por padrão; RBAC/ReBAC/ABAC e casos de múltiplos papéis validados. |
| 4. ArchUnit e regressão | Fechar matriz completa, discovery de features, ciclos, dependências de camadas e projections; testes de regressão/IT direcionados. | 1 classe ArchUnit principal + ~4–8 classes teste/docs | Etapas 2–3 | 3–5h | Matriz RULES/ArchUnit coerente; todas as regras e regressões aplicáveis passam. |
| 5. JaCoCo, PIT e Graphify final | Consultar XML para priorizar classes/branches; recuperar gates; executar PIT uma vez; gerar e comparar grafo backend final. | Testes afetados só quantificáveis após XML | Etapas 2–4 | 5–9h | Gates 90/75/88, PIT e comparação registrados sem reduzir critérios. |

Faixa das etapas: 15.5–26h; com cerca de 2h de margem, **18–28h**. Não inclui melhorias opcionais como IND-011.

## Evidência de validação

- Baseline: 263 testes unitários; integração válida 114 (1 skip); JaCoCo bloqueou os gates em 86/71/86.
- Pós-refatoração anterior: 43 IT focadas Redis/PostgreSQL; S-001/S-002 aprovados.
- G-010: 82 unitários direcionados e ArchUnit 25/25; commit `a522f51` publicado, integração PostgreSQL ainda pendente.
- G-012: 26 testes unitários + 17 testes de contrato; `tools/verify_audit_inventory.py` confirma 288 registros únicos, 286 fontes presentes e dois removidos documentados.
- Lote IND-001/002: 30 testes direcionados passaram. Ainda não executados: IT de escopo SQL, proxy Method Security, Maven Verify, PIT, JaCoCo pós-refatoração e Graphify final.
- Não executar Verify/PIT repetidamente durante correções pequenas. Usar logs locais compactos e validação agrupada por causa raiz.

## Arquivos de memória

- `FINDINGS.csv`: ledger único de achados e estados.
- `INVENTORY.csv`: cobertura por arquivo do baseline e adições da tarefa.
- `RULES.md`: matriz normativa.
- `SECURITY.md`: decisões de autorização e sessão.
- `VALIDATION.md`: testes e gates efetivamente executados.
- `GRAPH_COMPARISON.md`: comparação inicial/final; final ainda pendente.

### Checkpoint — consolidação analytics e convenção de exceções (2026-12-01)

- **Trabalho desta retomada:** revisão semântica conjunta de `AnalyticsResult`/`AnalyticsResponse` e `EpidemiologyFilter`/`EpidemiologyFilterRequest`; CSV e fronteira HTTP de Epidemiology; handlers de exceção em todas as features; localização de `TerritoryCatalog`.
- **Decisão e alterações:** removidos `AnalyticsResult` e `EpidemiologyFilter`, que apenas duplicavam os DTOs e copiavam/validavam seus mesmos campos. `AnalyticsResponse` permanece como contrato de saída; seus tipos aninhados representam partes desse contrato. Filtros agora vivem em `EpidemiologyFilterRequest`; Jakarta Validation roda antes da autorização contextual e preserva opcionais nulos e mensagens existentes. O mapper não copia mais AnalyticsResult. Fixture de JSON legado e testes de cache confirmam os mesmos nomes/valores JSON; key Redis não foi alterada.
- **MVC/CSV:** controller humano só faz binding, delegação e resposta HTTP. Request separado de exportação é justificado pelo conjunto de parâmetros próprio do endpoint. Encoder CSV compartilhado entre humano/veterinário escapa delimitadores, aspas e linhas, além de neutralizar início de fórmula. Nenhuma regra epidemiológica foi alterada.
- **Localização:** handlers e ErrorResponseFactory ficaram diretamente em `feature/exception` ou `shared/exception`; exceções próprias não dependem de HTTP/Servlet. `TerritoryCatalog` mudou para `analytics/repository` com `@Repository`, mantendo TSV em memória e `Entry` aninhado por ser apenas valor retornado pelo catálogo, sem uso autônomo. Nenhum catálogo equivalente adicional foi identificado no inventário existente. O teste focado posterior (53 testes incluindo catálogo, serviços, repository e ArchUnit) passou.
- **Validação:** compilação de testes passou; 95 testes unitários direcionados passaram; 8 ITs passaram (5 H2 de serviço/proxy e 3 PostgreSQL de escopo/filtros). ArchUnit incluiu a nova convenção de advice/exceções e proibição controller→entity/mapper para EpidemiologyController. `verify_audit_inventory.py` confirma 290 linhas únicas, 286 fontes atuais, 265 itens baseline e 4 fontes removidas documentadas; `git diff --check` limpo.
- **Auditoria deste lote:** responsabilidades e consumidores dos três pares de modelos, controller, serviços, mappers, repositório SQL, cache, contratos HTTP e fixtures revisados; 8 testes de integração e 95 unitários executados. O inventário está reconciliado sem reclassificar como revisadas classes sem evidência.
- **Tempo observado:** aproximadamente 0,1 hora de trabalho ativo nesta retomada até este registro; tempo acumulado da tarefa não é recalculado porque o log anterior não registra início/fim por operação.
- **Estado:** correções implementadas e validadas nos escopos acima; prontas para checkpoint após revisão final do diff. Restam G-011 em audit/grants, G-013–G-017, auditoria semântica proporcional das demais features e gates finais JaCoCo/PIT/Graphify.


### Complemento — MetadataResult e validação G-009 com Nix (2026-12-01)

- **MetadataResult:** repetia integralmente `MetadataResponse`, incluindo os construtores com defaults; o mapper apenas copiava valores. Removido e `EpidemiologyService.metadata()` passa a produzir `MetadataResponse`. `publicationFingerprint`, `municipalityOnlyScopes`, defaults `UNAVAILABLE`/lista vazia e nomes/forma JSON mantidos. `MunicipalityOnlyScopeResponse` foi extraído para arquivo próprio como elemento de resposta; o contrato público continua apontando para o mesmo retorno `MetadataResponse`. A versão do veterinário, `AnimalMetadataResponse`, já é produzida diretamente pelo service no inventário; nenhum modelo interno paralelo equivalente foi encontrado. `MetadataCatalogRow` continua projection do repository, responsabilidade distinta.
- **G-009:** os flakes existentes foram consultados; o flake Graphify não contém Redis e o flake do pipeline traz PostgreSQL, não Redis. O primeiro teste sem serviço disponível falhou por conexão recusada em localhost; o teste foi repetido após iniciar Redis com `nix-shell -p redis` e passou **2/2**. O servidor foi encerrado e seu `dump.rdb` temporário removido.
- **Validação incremental:** 50 testes unitários direcionados passaram após a consolidação MetadataResult; `AuthRateLimiterRedisIT` passou 2/2. Inventário agora tem 291 registros, 286 arquivos de produção atuais, 265 baseline, 26 adições e 5 removidos documentados; verificador e `git diff --check` passaram.
- **Tempo incremental estimado por relógio da sessão:** cerca de 0,3h incluindo Nix, validação, correção de compilação e atualização de evidências.
- **Pendente:** continuar IND-004/009 e IND-005/006/007/011, restante da revisão semântica por risco e os gates finais JaCoCo/PIT/Graphify; não houve execução de Maven Verify, PIT ou geração do OpenAPI.


### Complemento — mapeamento estrutural de analytics (2026-12-01)

- `buildResult()` mantém no service a classificação de cobertura e a decisão/razão `municipalityOnly`; o `AnalyticsMapper` agora monta FilterResponse/CoverageResponse/AnalyticsResponse e timestamps usando apenas valores simples. Mapeamentos repetidos de itens territoriais e a apresentação de bairro CNES foram movidos ao mapper. O mapper não importa repository, entity de persistência nem executa decisão de domínio. O método trivial `toDiseaseListResponse` foi removido; o service cria esse wrapper final diretamente.
- `FilterResponse`, `CoverageResponse` e `TerritoryItemResponse` agora são records de topo próprios. O overload de três argumentos de `CoverageResponse` foi removido conforme solicitado; ambos os fixtures que o usavam agora passam `null, null` explicitamente. Overload curto de FilterResponse permanece e os defaults de MetadataResponse também permanecem.
- ArchUnit passou a proibir classes aninhadas em `dto/response`; RULES.md/AGENTS.md documentam a regra. O mapeamento que importava `TerritoryCatalog.Entry` foi ajustado após ArchUnit sinalizar a dependência proibida; o mapper recebe apenas seus campos.
- Validação: 56 testes unitários direcionados passaram; `AnalyticsResponseCacheRedisIT` passou 1/1 com `NSS_RUN_REAL_REDIS_TESTS=true` e Redis local via Nix. Fixture legacy e round-trip Redis verificam JSON/campos; Redis key/revision não foram alterados. OpenAPI estático revisado e não alterado; geração de schema não executada.
- Revisão por inventário: `AnimalMetadataResponse` segue resposta direta sem modelo interno duplicado; `MunicipalityOnlyScopeRow` segue projection de persistência e não foi confundida com DTO.
- Tempo incremental observado: aproximadamente 0,2h.
- Restam G-011 audit/grants e achados IND-004/005/006/007/011, restante da auditoria semântica por risco e gates finais JaCoCo/PIT/Graphify.


### G-011 — contexto de acesso à auditoria (2026-12-01)

- `AuditController` deixou de interpretar `ROLE_CHEFE_GERAL` e passar booleano. `AuditQueryService` recebe a autenticação e aplica a decisão antes da consulta de eventos; `AuditAuthorization` permite acesso ao próprio ator para ADMIN/CHEFE_GERAL e somente CHEFE_GERAL seleciona outro ator. Role é validada antes de resolver o ID no repository; eventos não são lidos antes da decisão contextual. `MyActivity` também valida identidade autenticada na fronteira do caso de uso.
- Classe nova justificada pela política contextual e reutilizada no caso de uso; nenhuma abstração de role genérica criada. `actorId` igual ao próprio usuário é permitido; acesso a outro actor por ADMIN é negado com 403. Contratos de request/response não alterados.
- Validação: `AuditQueryServiceTest`, `AuditWriteServiceTest` e ArchUnit passaram (34/34); caso positivo de CHEFE_GERAL e negação de ADMIN para terceiro testados. Tempo incremental observado: cerca de 0,1h.
- **Estado de G-011:** IND-002 e IND-009 implementados e validados; IND-004 (`assignGrant` e precedência/vínculos) continua pendente.

### Retomada — CP-001 / M0 recuperação do contexto (2026-12-01)

- Início observado: 23:39:09 BRT; teto de 8h desde este início: 07:39:09 BRT. Histórico anterior registra incrementos estimados de 0,1h + 0,3h + 0,2h + 0,1h (aprox. 42 min), mas não contém início/fim global confiável. Para respeitar o teto global com os dados disponíveis, usar 06:57:09 BRT como limite conservador, sem afirmar que períodos não registrados não existiram.
- Estado inicial: branch `feat/national-coverage-validation`, working tree limpa, HEAD/push `337638c`; desde o checkpoint de referência `0944683`, há somente dois commits de documentação. Não houve alteração em `main` nem rebase/merge.
- Consultas Graphify MCP direcionadas a upload municipal, concessões/IdentityAuthorization e publicação institucional; grafo baseline tem 2.805 nós/9.118 relações/122 comunidades, construído em `7929bc9`, portanto desatualizado. Mantê-lo como índice e confirmar no código.
- Estado reconciliado: S-001/S-002 corrigidos e dirigidos aprovados; S-003 validado em 95 unitários + 8 ITs, com testes adicionais de autorização contextual ainda pendentes. G-011 parcial (IND-004 grants pendente); G-013 drift sem impacto confirmado; G-014 pendente (IND-006/010); G-015 ownership SQL pendente (IND-007); G-017 cobertura deny-by-default pendente; G-010 e G-012 têm validações dirigidas, ITs globais ainda pendentes. Inventário: 295 registros, 236 ainda `pendente`; os riscos altos permanecem priorizados.
- Projeção herdada de 18–28h focadas excede o teto, estado vermelho. Preservar todos os requisitos e gates; priorizar M1 segurança, depois containment territorial e gates, deixando pendências explicitamente se o limite for atingido. Próxima tarefa: remover confiança em `broadScope` caller-controlled e proteger chamadas diretas a `MunicipalUploadService`.

### Retomada — CP-002 / M1 autorização de upload municipal

- Horário real: 23:59:11 BRT; tempo decorrido da retomada: 20m02s; limite global conservador 06:57:09 BRT; restante estimado 6h58. M0 consumiu 3m06s; M1 consumiu 16m56s de seu orçamento inicial de 100m.
- Consultas Graphify direcionadas relacionaram `MunicipalUploadController`, `MunicipalUploadService`, `MunicipalUploadRepository`, testes e relações de chamada; grafo é baseline de `7929bc9`, e o diff/código atual foi confirmado. Outras consultas localizaram `IdentityAuthorizationService` e serviços de publicação institucional para a sequência de M1.
- Corrigida a fronteira municipal: removido `broadScope` controlado pelo controller; papéis são verificados em `MunicipalUploadService` por `@PreAuthorize` e política `MunicipalUploadAuthorization`; escopo amplo é derivado das authorities do SecurityContext e consultas restritas mantêm vínculo SQL ativo. Serviços leem a identidade autenticada do SecurityContext, sem receber Authentication/identidade arbitrária. Upload, revisão, download e consultas estão protegidos no caso de uso.
- Incluídos testes de combinação de papéis, membro sem vínculo, chamadas diretas ao service, negação sem efeitos colaterais e replay de idempotência após revogação. Resultado: 18 unitários + 5 `MunicipalUploadPostgresIT` passaram com PostgreSQL Testcontainers; `LayeredArchitectureTest` + essas suítes passou 48/48. Tentativas iniciais de IT falharam por configuração de secrets de teste, corrigida antes da execução válida. Revisão QA independente em modo de leitura não encontrou bypass ou regressão no escopo municipal.
- Restam M1: publicação institutional protegida no service, IND-004 grants/papéis e cobertura de negação por padrão. Trabalho restante estimado herdado continua muito acima do limite; sem redução de requisitos/gates. Working tree contém somente esta correção municipal e testes; último push `b3f82c4`. Próxima ação: incorporar QA, fazer commit/push atômico e seguir à publicação institucional.

### Retomada — CP-003 / M1 publicação institucional

- Horário real: 00:06:50 BRT; tempo da retomada 27m41s; limite conservador 06:57:09 BRT, restante aproximado 6h50. M1 consumiu 24m35s/100m; não houve alteração na projeção herdada (18–28h focadas restantes; estado vermelho).
- `AboutService.publish` e `LegalService.publish` agora exigem `CHEFE_GERAL` na fronteira do service e derivam o publicador do `SecurityContext`; controllers não transmitem identidade. Contratos REST, validação de conteúdo, lock, concorrência, transação e cache epoch foram preservados. Teste PostgreSQL chama ambos diretamente com `ROLE_USER` e confirma negação sem gravações.
- Validação: 9 testes unitários e 4 `InstitutionalAboutPostgresIT` passaram; fluxos autorizados e versionamento existentes permanecem aprovados. Revisão QA independente em modo de leitura não encontrou bypass nem regressão de identidade/versionamento/atomicidade.
- O G-011 segue parcial: municipal upload e publicação institucional agora protegidos, analytics/audit já validados; IND-004 grants, G-013 precedência de papéis e G-017 deny-by-default ainda pendentes. Working tree contém a mudança institucional e documentação de evidência; último push `3743023`. Próxima ação: refletir o lote no ledger/inventário e então concluir IND-004 prioritariamente.

### Retomada — CP-004 / M1 autorização de identidade

- Horário real: 00:22:36 BRT; tempo da retomada: 43m27s; limite conservador 06:57:09 BRT; restante aproximado 6h34. M1 consumiu cerca de 40m21s/100m. Projeção permanece vermelha (18–28h focadas restantes); manter gates e priorizar segurança.
- Graphify localizou `IdentityAuthorizationService`, os callers HTTP, os testes e repositório; grafo baseline usado apenas para navegação. `rg` confirmou os callers mutadores do service antes da alteração.
- O service agora deriva o ator do `SecurityContext`, não recebe identidade do controller, exige autoridade persistida para alterar papéis/grants, limita agentes a `map.animal.view` dentro de vínculo ativo compartilhado e revalida antes de replay idempotente. Administrador com múltiplos papéis mantém alcance administrativo. Atualizados callers HTTP e ITs diretos.
- Validação: `IdentityAuthorizationServiceTest` 23 + `IdentityAuthorizationControllerTest` 1; `IdentityAuthorizationPostgresIT` 4 + `JwtAuthorizationRevocationPostgresIT` 1; lote ArchUnit + unitários institucionais 37 casos distintos, com `LayeredArchitectureTest` 30/30. `git diff --check` passou. Sem revisão QA independente neste lote.
- M1 ainda requer G-013 (precedência completa de authorities) e G-017 (cobertura/negação por padrão). Próxima ação: reconciliar authorities com RFC e testar cobertura de routes antes de avançar para M2.
