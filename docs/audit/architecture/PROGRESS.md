# Progresso da auditoria arquitetural NSS

- Repositório: `Site-Sala-de-Situa-o-de-Saude-Java`; branch exclusiva `feat/national-coverage-validation`.
- Checkpoint de referência: `222082bdcc885f0c2bc21f69c1fba7630061a93e`; baseline pré-refatoração: `7929bc987053edf82176956c5bd08dd6b5a1c5e9`.
- Último commit/push ao iniciar CP-030: `e053d6c refactor(user): remove duplicate response models`; branch sincronizada. As correções M4 de contenção Audit/PostalCode e consolidação das capabilities foram validadas e serão publicadas neste checkpoint. Sem merge, rebase, reset ou force push.
- Início observado da retomada global: 2026-12-01 23:39:09 BRT; o teto teórico de 8h é 07:39:09. Incluindo ~42m de trabalho anterior estimado no CP-001, mantém-se o limite conservador global de **06:57:09 BRT**, sem reiniciar o orçamento.
- No CP-030, horário observado 04:33 BRT. Tempo global estimado acumulado: 5h36m; restam cerca de **144m** até o limite conservador.
- Escopo inalterado: auditoria/refatoração arquitetural e achados confirmados; preservar REST, MVC, regras funcionais, PostgreSQL/Redis e os gates de qualidade.

## Estado atual e próximo passo

- M1 (segurança geral), M2 (S-003, incluindo os quatro pontos reabertos) e M3 foram fechados em CP-006/007/008 e posteriores; não reabrir trabalho concluído sem evidência nova. G-011 segue marcado parcial devido à auditoria semântica global no M4, embora os subfluxos documentados nos checkpoints recentes estejam corrigidos/validados.
- M4 é o marco ativo. O inventário passou a 300 registros: 284 arquivos Java atuais e 16 históricos removidos; 160 ainda têm análise semântica pendente. Sete modelos removidos no lote M5 foram marcados como históricos e três novos tipos foram registrados. A divergência anterior entre fila focal e inventário continua documentada; nenhum item foi fechado sem evidência.
- `FINDINGS.csv`: G-014 foi implementado e validado por 38 casos ArchUnit e contratos direcionados; G-015/IND-007 segue classificado como integração SQL interschema legítima; G-011 permanece parcial até concluir a revisão semântica global. Os gates globais e a validação de qualidade continuam pendentes.
- M6 e M7 seguem pendentes: Maven Verify, JaCoCo (baseline abaixo dos limites 90/75/88), PIT, OpenAPI/cache, Graphify final, reconciliação e publicação. `GRAPH_COMPARISON.md` ainda contém somente o baseline.
- Estado **vermelho**. A estimativa de CP-032 (241m restantes) cai para cerca de 217m após fechar a unidade M5 (aprox. 97m para os 164 itens M4, 110m para M6 e 10m para M7); restam aproximadamente 105m até 06:57:09 BRT. Projeção de baixa confiança, cerca de 112m acima do limite. Manter gates e priorizar os itens restantes por risco e causa comum.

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

### Checkpoint CP-005 — realinhamento quantitativo

- Horário real: 00:33:42 BRT; tempo total desde 23:39:09: 54m33s; limite conservador 06:57:09 BRT; restante 6h23m. M1 consumiu 51m27s/100m. Commit publicado: `16d1f52`; depois do commit, QA levantou fragilidade no IT (contexto de segurança entre MockMvc e chamadas diretas); helper do IT agora reestabelece o principal antes de cada chamada direta; `JwtAuthorizationRevocationPostgresIT` passou novamente usando Redis existente em localhost:16380. A primeira repetição falhou apenas por usar a URL default localhost:6379.
- O cálculo herdado de 18–28h não tem decomposição quantitativa, duração por arquivo ou medição de M4/M5/M6 no ledger: era margem conservadora, não estimativa derivada de throughput. Dados atuais: 295 linhas no inventário, 235 semanticamente pendentes (53 alto, 69 médio, 113 baixo); 16/265 revisões anteriores registradas sem tempo associado. Produtividade observada: três lotes principais de fronteira de segurança em ~40m nesta retomada (~13m/unidade); ArchUnit 30 casos em 12,9s; suíte de grants 23 testes em ~5s; IT PostgreSQL varia conforme build/container e depende de Redis neste caso. RTK no histórico integral do repositório: 1.793 comandos, ~159,5 mil tokens filtrados (14,4%); não é métrica isolada desta retomada.
- Classificação M4 para revisão conjunta: 100 arquivos candidatos a leitura semântica profunda (46 alto: serviços, segurança, controllers, persistência/modelo; 54 médio: persistência/projeção e serviços). 135 podem ser revistos em grupos com verificação semântica breve (7 alto, 15 médio, 113 baixo), organizados por responsabilidade/dependência; integrações SQL e exceções continuam verificadas individualmente. Contagem deriva de `INVENTORY.csv`, não de inspeção concluída.

| Marco restante | Pendente objetivo | Produtividade/evidência | Projeção antes | Estratégia e alvo otimizado |
|---|---|---|---:|---|
| M1 | G-013 (papéis/grants) e G-017 (83 handlers em 28 controllers; 40 sem regra method-level, cobertos por política explícita de classe ou exceção explícita) | ~13m por unidade de fronteira de segurança; ArchUnit 32 e ITs 31 | 35m | matriz RFC + inventário determinístico, política de classe deny-by-default e ITs de acesso; **25m** |
| M2 | 6 famílias S-003: distrito, UF/região, metadata, catálogo municipal, combinação de filtros e cache | 103 testes direcionados já passaram em correção anterior; sem taxa arquivo/minuto | 60m | agrupar por métodos/restrição SQL, manter IT multi-território e cache; **40m** |
| M3 | 4 refatorações: audit port, bulletin port, PublicSearch orquestração, CSV encoder | sem taxa recente medida; 3 pacotes indevidos ainda existem | 40m | `git mv`, atualizar callers por busca, testes existentes em lote; **25m** |
| M4 | 235 pendentes: 100 profundas + 135 agrupáveis | 16/265 revisadas previamente, mas sem duração registrada | 240m | agrupar por responsabilidade/dependência; ler profundamente 100, revisar e reconciliar as outras 135 em grupos; **120m** |
| M5 | G-014: 13 categorias normativas para completar/fiscalizar | ArchUnit atual 30/30 em 12,9s; correção de regra anterior aprovou 25/25 | 40m | regras genéricas descobrindo features; testar classes de fronteira juntas; **30m** |
| M6 | 5 grupos: Verify/integrações, JaCoCo, PIT, contratos/OpenAPI/cache, Graphify final | RTK histórico registra 2 Verify em 3m54 agregado; PIT final e Graphify final sem duração observada | 100m | serializar tarefas que compartilham `target`/serviços, reaproveitar Redis e caches; **110m** |
| M7 | 1 reconciliação e publicação final | sem taxa observada | 20m | fechar ledger/diff/commits sem ampliar escopo; **20m** |

- Projeção pré-otimização desta tabela: 535m; alvo após agrupamento: 370m versus ~383m disponíveis (13m de reserva). Confiança baixa: 100 revisões profundas em 120m e duração final de PIT não foram medidas. O alvo cabe apenas se a revisão em grupos atingir o ritmo previsto; não há redução de critérios. Se a evidência derrubar esse alvo, declarar pendências no teto temporal em vez de omitir gates.
- Estratégia imediata: estabilizar e validar o IT Identity com Redis reutilizável; fechar G-013 e G-017; executar M2/M3; percorrer M4 por grupos de risco e responsabilidade; manter gates M5/M6 intactos.

### M1 — resultado G-013 após CP-005

- RFC v1.5 P-03 consultada no workspace deployment; autoriza ambos os mapas automaticamente para os cinco papéis funcionais previstos. Código atual já unia account type, múltiplos papéis e grants no `VersionedUserDetails`; política de service já considerava `ADMINISTRADOR` broad.
- Divergência confirmada por leitura das seis expressões humanas do controller: `ADMINISTRADOR` era omitido nessas rotas, mas liberado em metadata/export; RFC e descrição OpenAPI de região/estado reconhecem o acesso automático. Corrigidas seis expressões e descrições correspondentes; contratos de request/response e contenção territorial preservados.
- Matriz testada: os seis papéis amplos individualmente, múltiplos papéis `ADMINISTRADOR + ESCRITOR`, grant humano explícito com service real e usuário comum sem grant. `HumanAnalyticsAuthorizationTest` 9/9; `EpidemiologyControllerIntegrationIT` 6/6. Próxima tarefa M1 é G-017: inventariar handlers e comprovar política de negação por padrão.

### Checkpoint CP-006 — G-017 e fechamento do lote (2026-12-02)

- Hora: 00:55 BRT; M1 fechado após G-013 e G-017. Os 18–28h registrados antes da retomada não tinham contagem de tarefas nem produtividade medida; a decomposição registrada no CP-005 é estimativa otimizada de baixa confiança, não prazo comprovado. Trabalho continua sob o teto global conservador de 06:57:09 BRT.
- Varredura determinística: 83 handlers em 28 controllers. 40 handlers não têm `@PreAuthorize` de método; todos herdam política restritiva explícita de classe (26 `denyAll()`, dois role-scoped administrativos). Os demais handlers declaram política de método. Rotas intencionalmente públicas e de sessão têm exceções explícitas; `/api/v1/auth/csrf` foi encontrado pelos ITs e explicitamente liberado em method security.
- `SecurityConfig` agora exige autenticação sob `/api/v1/**` e nega demais rotas sem matcher; REST controllers declaram política de classe, e ArchUnit fiscaliza política restritiva. ITs de autenticação, solicitações públicas, administração e analytics verificam as exceções de acesso.
- O primeiro lote de ITs encontrou falhas relacionadas à omissão de CSRF no escopo method-security; após incluir a anotação, os testes foram repetidos (resultado em VALIDATION.md). Nenhuma mudança de rota ou DTO.
- Próxima etapa: M2 e M3 em sequência; inventário M4 permanece sem revisão semântica integral. Não reabrir achados concluídos.

### Checkpoint CP-007 — M2 residual concluído e plano atualizado (2026-12-02)

- Hora: 01:01 BRT; total desde 23:39:09 = 1h22m; restante até o limite conservador 06:57:09 = 5h56m. O commit/push de G-017 é `2cf9cdc`.
- Fechada a única lacuna registrada em M2/S-003: teste via proxy Spring confirma que export humano sem grant é negado antes de qualquer acesso ao repository. `EpidemiologyControllerIntegrationIT` passou 7/7; as 95 unitárias e 8 ITs anteriores de filtros/cache/território continuam como evidência do restante de S-003. M2 concluído sem reexecutar essas suítes.
- Contagem determinística atual: 295 linhas no inventário, 235 com revisão semântica iniciada como pendente (53 alto, 69 médio, 113 baixo), incluindo pendências prefixadas de arquivos adicionados. M4 segue com 100 candidatos profundos e 135 para revisão conjunta por responsabilidade/dependência. Esta contagem não quer dizer que os 235 sejam trabalho homogêneo.
- A faixa antiga de 18–28h continua sem duração por arquivo ou marco que a sustente. Desde CP-005, ArchUnit 32/32 levou 32,4s e IT M1 31/31 levou 62s; são tempos de comando, não taxa de revisão semântica. Resta medir M3/M4 e PIT; confiança da projeção continua baixa.

| Marco restante | Trabalho objetivo pendente | Ritmo observado | Projeção atual | Gargalo | Estratégia alternativa e tempo após otimização |
|---|---|---|---:|---|---|
| M3 | 4 mudanças listadas: portas audit/bulletin, orquestração PublicSearch, encoder CSV | nenhum tempo por mudança registrado | 40m | fronteiras e callers cruzados | `rg` callers + `git mv` quando necessário, testes existentes em lote; **25m** |
| M4 | 100 revisões profundas + 135 em grupos; 235 registros semanticamente pendentes | 0 arquivo/minuto medido; revisão é heterogênea | 240m | leitura semântica de serviços/security/SQL | usar Graphify/RTK para navegação, padrões de responsabilidade, profundidade proporcional ao risco; **120m**, hipótese não medida |
| M5 | 13 categorias normativas G-014 | ArchUnit 32/32 em 32,4s; análise dos falsos positivos sem taxa registrada | 40m | cobertura entre features e exceções legítimas | regras descobertas automaticamente e verificação por package/type; **30m** |
| M6 | 5 grupos: Verify/integrações, cobertura JaCoCo, PIT, contratos/OpenAPI/cache, Graphify final | Verify antigo 3m54 agregado; PIT final e Graphify final sem duração | 100m | PIT/Verify podem compilar e disputar serviços/cache | serializar Maven, reutilizar Redis/caches e gerar cada artefato uma vez; **110m** |
| M7 | 1 reconciliação final, diff, commit e push | sem tempo de checkpoint registrado | 20m | dependência dos gates anteriores | atualização atômica do ledger e publicação; **20m** |

- Projeção restante: 440m sem otimização versus 305m com a estratégia; margem teórica de 51m ante 356m disponíveis. A previsão depende especialmente da hipótese não medida de 120m para M4 e da duração PIT; se não couber, manter qualidade/gates e declarar o que não coube.
- Próxima ação: iniciar M3 pela menor mudança com fronteira clara e verificar callers/testes afetados; seguir para M4 em grupos, sem reabrir S-003/G-013/G-017.

### Checkpoint CP-008 — M3 concluído (2026-12-02)

- Hora: 01:12 BRT; total desde 23:39:09 = 1h33m; restante até 06:57:09 = 5h45m. `2cf9cdc`/`8ba143b` já estão publicados; lote M3 segue em validação e será publicado neste checkpoint.
- M3 levou cerca de 11m de tempo de parede desde CP-007, incluindo ajustes e uma integração com configuração temporária. Foram realocados três contratos/helpers sem mudar assinaturas; `PublicSearchController` agora só faz binding/delegação, e a orquestração é coberta por quatro unitários. Evidência: 70 unitários + 1 IT PostgreSQL passaram; tempo agregado de execução dos comandos foi ~103s, excluindo falhas de setup.
- M4 permanece em 235 itens sem revisão semântica concluída (100 profundos + 135 em grupos); os três contratos movidos e PublicSearchService foram classificados no inventário. Não são adicionados à contagem de arquivos já revisados em profundidade.

| Marco restante | Quantidade pendente | Produtividade observada | Projeção | Gargalo | Alternativa otimizada e projeção |
|---|---|---|---:|---|---|
| M4 | 100 profundos + 135 agrupáveis | nenhuma taxa por arquivo ainda; M3 não é comparável a leitura semântica | 240m | SQL, autorização, concorrência e fluxo pedem leitura contextual | agrupar por dependência/feature, aprofundar todos os de alto risco; **120m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 regras/casos em 13,85s no último comando direcionado | 40m | generalizar regra e controlar falsos positivos | implementar em camadas e rodar ArchUnit por incremento; **30m** |
| M6 | 5 gates/grupos (Verify, JaCoCo, PIT, contratos/cache/OpenAPI, Graphify final) | comandos Maven direcionados levam 45–62s mais inicialização; PIT final não medido | 100m | duração de PIT e suíte integral desconhecida | serializar build, usar serviços existentes e rodar artefatos uma vez; **110m** |
| M7 | 1 reconciliação/publicação final | não medido | 20m | depende dos gates | ledger/diff e push atômicos; **20m** |

- Projeção restante revisada: 400m sem otimização e 280m após otimização, diante de ~345m disponíveis (65m de margem). O ganho de tempo observado em M3 não foi transferido a M4 como produtividade de leitura; a meta de 120m para 235 itens segue hipótese a validar. Priorizar segurança/qualidade se a amostra M4 mostrar que a hipótese falha.
- Próxima ação: iniciar auditoria semântica agrupada M4 pelas features de maior risco, com Graphify como índice e revisão efetiva dos fluxos; preservar M5/M6 e os gates obrigatórios.

### Checkpoint CP-009 — S-003 reaberto de forma restrita; IND-012 no caso de uso (2026-12-02)

- Hora: 01:26 BRT; restam aproximadamente 5h31m até o limite conservador de 06:57:09 BRT. Correções iniciadas após CP-008 dentro do orçamento inicial de 40m (até 01:59 BRT); M4 ficou pausado apenas durante este lote. M3 não foi reaberto.
- S-003 foi reaberto somente para as quatro evidências confirmadas no código: distrito também restringe `Geography.DISTRICT`; `notificationUnitTotals()` usa UF/região; `publicationMetadata()` usa UF/região; a lista nacional de municípios não reconstrói uma lista sem o `regionCode`. PostgreSQL 16 validou filtros com RJ, SP e MG: district, agregado, total notificadora, UF/região e metadata. `EpidemiologyRepositoryPostgresIT` 3/3; `EpidemiologyServiceTest` 16/16.
- Resultados antigos podem conter dados calculados sob os filtros incorretos. O namespace Redis mudou de `nss:analytics:v1` para `nss:analytics:v2`, invalidando as chaves antigas sem apagar cache ou depender de TTL/variável de ambiente.
- IND-012 incorporado a G-011: `assignRole()` e `revokeRole()` validam Step-Up dentro do caso de uso antes de autorização, idempotência ou mutação. HTTP preserva `stepUpProof` no body POST e `X-Step-Up-Proof` no DELETE. `IdentityAuthorizationServiceTest` 24/24, inclusive prova inválida em chamadas diretas sem acesso a idempotência/mutação. ITs PostgreSQL de identidade ainda em execução.
- A faixa anterior de 18–28h segue sem medições quantitativas que a fundamentem; é estimativa conservadora sem taxa observada por revisão. O único ritmo medido aqui foi a bateria focada de 45 testes sem falhas; sua duração total não representa produtividade de revisão M4.

| Marco restante | Quantidade objetiva | Produtividade observada | Projeção | Gargalo | Estratégia e projeção otimizada |
|---|---|---|---:|---|---|
| M4 | 100 arquivos para revisão profunda + 135 agrupáveis por responsabilidade/dependência | sem taxa de leitura medida; não extrapolar a duração dos testes | 240m | fluxos de autorização, persistência e contratos semânticos | Graphify como índice, RTK/rg/Git para callers e diffs, revisão profunda por risco e grupos com checagens determinísticas: **120m (hipótese)** |
| M5 | 13 categorias normativas G-014 | ArchUnit 32 casos em 13,85s no comando anterior | 40m | calibrar regras e exceções reais | descoberta determinística por pacote/tipo e ArchUnit incremental: **30m** |
| M6 | 5 grupos de gates (Verify, JaCoCo, PIT, contratos/OpenAPI/cache, Graphify final) | Verify anterior 3m54 agregado; PIT final não medido | 100m | compilação/PIT e suíte integral | serializar builds, reutilizar serviços e caches, executar cada gate uma vez: **110m** |
| M7 | 1 reconciliação, diff, commit e push | não medido | 20m | gates anteriores | reconciliar ledger e publicar lote atômico: **20m** |

- Projeção restante após este lote: 400m sem otimização versus 280m na hipótese otimizada; há cerca de 331m disponíveis, margem projetada de 51m. A única hipótese dominante ainda não medida é M4 (120m); não reduzir critérios nem gates se ela não se confirmar.
- Próximo passo: concluir os ITs afetados por IND-012, validar diff e publicar commits atômicos; depois retomar M4 pelos riscos mais altos, sem reabrir outros itens concluídos.

### Checkpoint CP-010 — correções publicadas; M4 retomado (2026-12-02)

- Hora: 01:42 BRT; restam cerca de 5h15m até 06:57:09 BRT. O lote consumiu aproximadamente 23m dos 40m iniciais da margem CP-008. S-003 e IND-012 estão corrigidos/publicados; M4 retomado sem reabrir M3.
- Commits publicados: `f0e9082` S-003 (consulta, catálogo e invalidação de cache); commit seguinte separa G-011/IND-012 e reconciliação do ledger.
- Evidência final: 51 testes passaram no lote direcionado antes do IT de identidade (24 service identity, 1 controller, 3 PostgreSQL analytics, 5 cache, 17 service analytics, 1 PostgreSQL JWT); `IdentityAuthorizationPostgresIT` passou 4/4 em execução separada. Soma: 55 casos aprovados; não é execução da suíte integral.
- A primeira execução dos ITs parou na inicialização por `JWT_SECRET` ausente/inválido e Redis em porta padrão indisponível; depois, falhas de fixture foram isoladas (sessão e senha ausentes, geração renovada no meio do teste) e corrigidas sem repetir verificações não afetadas. Testes finais usaram secrets efêmeros e Redis já ativo em `localhost:16380`; nenhuma configuração global foi alterada.
- Replanejamento atualizado a 01:42: há cerca de 315m disponíveis; projeção otimizada restante 280m, margem 35m. O antigo intervalo de 18–28h continua sem decomposição ou medições que o fundamentem.

| Marco restante | Quantidade objetiva | Ritmo observado | Projeção | Gargalo | Alternativa e projeção otimizada |
|---|---|---|---:|---|---|
| M4 | 100 arquivos para revisão semântica profunda + 135 revisáveis em grupos por responsabilidade/dependência | não há taxa de arquivos/minuto; os 55 testes em lotes levam ~4m de parede com startup e não estimam leitura | 240m | revisão contextual de fluxos, segurança e persistência | Graphify como índice; RTK, rg e Git para callers/diffs; grupos determinísticos e profundidade proporcional ao risco: **120m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | falsos positivos/exceções legítimas | regras por package/type, execução incremental: **30m** |
| M6 | 5 grupos de gates | Verify anterior 3m54; PIT final não medido | 100m | PIT e execução integral/compilação | serializar, cache e serviços existentes, uma execução por gate: **110m** |
| M7 | 1 reconciliação final, diff, commit e push | não medido | 20m | depende dos gates | reconciliação e publicação atômica: **20m** |

- Total: 400m conservador e 280m otimizado; a projeção otimizada cabe por cerca de 35m, desde que a hipótese M4 se confirme. Nenhum gate ou critério foi removido.
- M4 recomeça pela próxima família de alto risco ainda pendente, agrupando apenas arquivos com a mesma responsabilidade/dependência e usando verificações determinísticas como filtro, não como substituto da leitura semântica exigida.

### Checkpoint CP-011 — M4, primeiro grupo semântico (2026-12-02)

- Hora: 01:47 BRT; cerca de 5h10m restam até o limite original. A reabertura restrita de S-003/IND-012 foi publicada em 23m, abaixo dos 40m de orçamento inicial. M4 segue ativo.
- Revisados em conjunto: `CmsAssetService`, `CmsAssetReferenceService`, `CmsAssetGarbageCollector` e `CmsAssetRepository`; Graphify guiou os pontos de chamada, e leitura atual/`rg` confirmou atores, transações, referências e testes. O grafo disponível é baseline anterior e foi tratado apenas como índice.
- Encontrada e corrigida uma corrida concreta: a coleta podia excluir o arquivo após selecionar um órfão enquanto uma anexação concorrente inseria referência; a FK impedia a exclusão da linha, mas deixava a referência sem objeto. `findExpiredOrphans()` agora bloqueia cada asset com `FOR UPDATE OF a` até a remoção física e condicional no mesmo escopo transacional. `CmsAssetRepositoryPostgresIT` reproduziu a concorrência e passou 1/1.
- `S-004` registrado em FINDINGS.csv; estes quatro arquivos saem da fila M4: projeção de 98 para revisão profunda + 133 agrupáveis. O trabalho é agrupado pela fronteira mídia/referência/coleta; o teste determinístico PostgreSQL valida o interleaving.
- Projeção permanece 400m conservador / 280m otimizado para marcos restantes, sem reestimar ganho de produtividade a partir de um único grupo; restam ~310m, margem teórica ~30m. O próximo grupo M4 será escolhido por risco e dependência, mantendo gates e escopo.

### Checkpoint CP-012 — IND-004 concluído durante M4 (2026-12-02)

- Hora: 01:55 BRT; cerca de 5h02m restam até 06:57:09. Os 40m reservados inicialmente terminaram sem afetar o teto global; M4 segue em execução normal.
- M4 encontrou uma lacuna normativa no fluxo de grants: `IdentityAuthorizationController` já admitia agente em `/grants/{permission}`, mas `revokeGrant()` no caso de uso só aceitava administradores. RFC P-08 permite ao agente ativo conceder/revogar `map.animal.view` para representante ativo em clínica compartilhada. Corrigido o caso de uso; agente não pode revogar grant humano nem atuar sem associação ativa de ambas as contas à clínica.
- Validação: `IdentityAuthorizationServiceTest` 26/26 e `IdentityAuthorizationPostgresIT` 5/5; lote também incluiu `JwtAuthorizationRevocationPostgresIT` 1/1 no checkpoint anterior. Identity PostgreSQL confirma concessão e revogação direta pelo agente com escopo de clínica.
- Quatro arquivos do grupo CMS e dois de identidade revisados neste início de M4; S-004 corrigido e IND-004 fechado. Fila projetada: 97 para revisão profunda + 132 agrupáveis.

| Marco restante | Quantidade objetiva | Produtividade observada | Projeção | Gargalo | Estratégia e projeção otimizada |
|---|---|---|---:|---|---|
| M4 | 97 profundos + 132 agrupáveis por responsabilidade/dependência | primeiro grupo (4 arquivos) gerou uma corrida reproduzida; segundo grupo (service+repository) validou IND-004; não extrapolar 2 amostras | 240m | cobertura semântica de fluxos restantes | Graphify como índice; RTK/Git/rg para chamadas; revisão por risco e testes determinísticos: **120m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | falsos positivos e exceções | regras por package/type e execução incremental: **30m** |
| M6 | 5 grupos de gates | Verify anterior 3m54; PIT final não medido | 100m | tempo de PIT e suíte integral | serializar builds, reutilizar caches/serviços: **110m** |
| M7 | 1 reconciliação final, diff, commit e push | não medido | 20m | gates finais | ledger e publicação atômica: **20m** |

- 400m conservador versus 280m otimizado; cerca de 302m disponíveis, margem otimizada projetada ~22m. A estimativa M4 segue hipótese, sem produtividade de auditoria homogênea observada. Nenhum gate foi removido.

### Checkpoint CP-013 — grupo Bulletin e atualização de projeção (2026-12-02)

- Hora: 02:02 BRT; restam aproximadamente 295m até o limite global original de 06:57:09. A correção restrita S-003/IND-012 foi concluída dentro dos 40m de trabalho reservados no CP-008; o teste PostgreSQL final terminou às 02:00. Nenhum item de M3 foi reaberto.
- No M4, revisão conjunta de `BulletinAdminController`/`BulletinAdminService` identificou dois limites de confiança: decisão aceitava email fornecido pelo chamador e retirada de publicação confiava apenas no controller. O caso de uso deriva o ator autenticado do `SecurityContext` e exige `ROLE_CHEFE_GERAL` antes de acessar o repository para unpublish. Rotas, DTOs, body e headers permanecem iguais. Graphify e `rg` confirmaram callers; revisão do fluxo e testes foi feita no código atual, não apenas no grafo.
- Validação direcionada: `BulletinAdminServiceTest` 2/2 e `BulletinPublicationPostgresIT` 5/5 (7/7, Maven BUILD SUCCESS; 1m37s). A autorização direta negativa não toca o repository; o IT conserva o cenário concorrente de publicação.
- A fila M4 passa de 97 profundas + 132 agrupáveis para 96 + 131 após este grupo. Uma janela de aproximadamente 7m desde CP-012 incluiu leitura/revisão, alterações e teste; não é taxa generalizável. Faixa anterior de 18–28h continua sem base em medições homogêneas e não orienta a projeção abaixo.

| Marco restante | Quantidade objetiva | Produtividade observada | Tempo projetado | Gargalo | Estratégia alternativa e tempo após otimização |
|---|---|---|---:|---|---|
| M4 | 96 profundas + 131 agrupáveis por responsabilidade/dependência | um grupo de 2 arquivos de produção revisado em ~7m incluindo teste; amostra insuficiente para extrapolar | 235m | leitura contextual e achados emergentes em fluxos de autorização, persistência e concorrência | Graphify para localizar fronteiras, `rg`/Git para callers e diff; grupos por dependência e gates direcionados: **115m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | exceções legítimas e falsos positivos | regras por package/type, executar uma vez por lote: **30m** |
| M6 | 5 grupos de gates (Verify/integrações, JaCoCo, PIT, contratos/OpenAPI/cache, Graphify final) | Verify 3m54 agregado; PIT final sem tempo medido | 100m | compilação/PIT e suíte integral desconhecidos | serializar builds, reutilizar caches e serviços, sem concorrer por `target`: **110m** |
| M7 | 1 reconciliação final, diff, commit e push | 7 testes deste grupo em 1m37 de Maven; publicação não medida | 20m | dependência dos gates completos | reconciliação determinística do ledger e publicação atômica: **20m** |

- Total restante: 395m na projeção conservadora e 275m otimizada, ante ~295m disponíveis (reserva teórica otimizada de 20m). A meta cabe apenas sob a hipótese M4; manter todos os gates/qualidade e explicitar qualquer pendência se a evidência não sustentar o prazo.
- Commits/pushes já publicados durante esta retomada: `f0e9082` (S-003), `97bff15` (G-011/IND-012), `2b35e5b` (S-004), `29ac516` (IND-004). O grupo Bulletin e este checkpoint serão publicados atomicamente antes de prosseguir M4.

### Checkpoint CP-014 — revisão agrupada da outbox (2026-12-02)

- Hora: 02:05 BRT; cerca de 292m até 06:57:09. O grupo Bulletin/checkpoint foi publicado como `13f5883`. Desde então, cinco arquivos do fluxo de notificação foram revisados juntos: `OutboxWorker`, `OutboxRepository`, `MailService`, `OutboxPayloadCrypto` e `MailDeliveryException`, guiados pelo grafo Graphify e conferidos em código atual, SQL e enqueues localizados com `rg`.
- O worker usa lote máximo de 10 com `FOR UPDATE SKIP LOCKED`, backoff configurado (1/5/15/60/240/720m), limite de seis tentativas e classificação de falha SMTP permanente; tokens cifrados saem do payload ao sucesso ou terminalidade. Os testes direcionados existentes (`OutboxWorkerPostgresIT` 7/7 e testes unitários de worker/classificação, registrados em VALIDATION.md) foram consultados como evidência e não repetidos.
- Limite operacional documentado: SMTP e atualização PostgreSQL não formam transação atômica. Se o servidor aceitar a mensagem e a confirmação no banco falhar, a semântica é at-least-once e pode haver duplicata. Não foi reproduzida falha e não foi feita mudança para leasing/migração, que alteraria protocolo operacional e schema.
- Fila M4: 95 revisões profundas + 127 agrupáveis. Quatro dos arquivos saíram do grupo agrupável e o worker profundo foi revisado; os cinco foram contabilizados por responsabilidade, sem extrapolar a taxa desta amostra.

| Marco restante | Quantidade objetiva | Produtividade observada | Tempo projetado | Gargalo | Estratégia alternativa e tempo após otimização |
|---|---|---|---:|---|---|
| M4 | 95 profundas + 127 agrupáveis | grupo de 5 arquivos revisado em ~3m; evidência funcional preexistente, sem execução nova | 230m | fluxo de alto risco e achados possíveis; grupos heterogêneos não têm taxa comum | Graphify + `rg`/Git, lotes por dependência e testes determinísticos já existentes quando aplicáveis: **110m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | exceções legítimas/falsos positivos | regras por package/type e execução por lote: **30m** |
| M6 | 5 grupos de gates | Verify 3m54 agregado; PIT final sem medida | 100m | PIT e execução integral | builds seriais, reutilizar serviços/caches: **110m** |
| M7 | 1 reconciliação, diff, commit e push | grupo documental atual não mede o fechamento | 20m | depende da conclusão dos gates | reconciliação determinística e publicação atômica: **20m** |

- Total restante: 390m conservador e 270m otimizado, ante 292m disponíveis (22m de reserva hipotética). A meta de 8h ainda é alcançável apenas se a hipótese M4 se sustentar; nenhum critério/gate foi retirado. A faixa não quantificada de 18–28h continua sem suporte de medições homogêneas.
- Próximo passo: seguir M4 em outra feature de alto risco, sem retestar as suítes já concluídas e sem reabrir M3 ou achados encerrados.

### Checkpoint CP-015 — claims JWT e principal de autenticação (2026-12-02)

- Hora: 02:09 BRT; cerca de 288m até o limite original 06:57:09. Graphify guiou a cadeia `JwtService`/`CustomUserDetailsService`/principal; o código atual, `UserRepository`, chamadores e testes existentes foram conferidos. Revisão semântica de quatro arquivos de alto risco: `JwtService`, `VersionedUserDetails`, `CustomUserDetailsService` e `RefreshSession` (modelo transitório Redis). `RefreshSessionService` e `JwtAuthenticationFilter` já tinham revisão focada e não foram reabertos.
- Claims: access valida assinatura, tipo, expiração, id, geração da sessão e versões de autorização/conta; step-up também vincula usuário e geração e retorna falso em claims inválidas. O serviço recusa geração vazia e falha no startup para segredo Base64 inválido/fraco. O principal exige conta persistida, desabilita conta inativa e une account type, papéis ativos e grants ativos. Refresh guarda token hash no Redis, gira token atomicamente por Lua e vincula à credencial/versionamento atual.
- Sem defeito novo reproduzido. `JwtServiceTest` (9 casos), `CustomUserDetailsServiceTest` (3 casos), filtro (registrados previamente em VALIDATION.md) e IT Redis foram consultados; nenhum foi reexecutado nesta revisão.
- Fila M4 atualizada: 91 profundas + 127 agrupáveis. Quatro arquivos profundos concluídos; esta revisão levou aproximadamente 4m de parede, que não é taxa generalizável.

| Marco restante | Quantidade objetiva | Produtividade observada | Tempo projetado | Gargalo | Estratégia alternativa e tempo após otimização |
|---|---|---|---:|---|---|
| M4 | 91 profundas + 127 agrupáveis | grupo de quatro arquivos de fronteira JWT em ~4m; amostra pequena e testes não reexecutados | 220m | dependências de domínio e autorização em arquivos heterogêneos | Graphify para callers, `rg` para usos e leitura por fluxo/risco: **106m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | exceções e cobertura entre módulos | regras por package/type em lote: **30m** |
| M6 | 5 grupos de gates | Verify 3m54 agregado; PIT final sem medida | 100m | duração PIT e suíte integral | serializar, reutilizar caches/serviços, uma execução por gate: **110m** |
| M7 | 1 reconciliação final | não medido | 20m | depende dos gates | reconciliar ledger/diff e publicação atômica: **20m** |

- Total: 380m conservador e 266m otimizado ante ~288m disponíveis (22m de reserva hipotética). Continuar a verificar a hipótese M4 sem retirar gates ou critérios.

### Checkpoint CP-016 — controles de entrada e rate limiting (2026-12-02)

- Hora: 02:11 BRT; cerca de 286m até o limite original. `AuthRateLimiter`, `ClientAddress`, `EmailNormalizer` e `RequestIdFilter` foram revisados juntos pelas fronteiras HTTP/abuso; Graphify guiou os callers e `rg` confirmou os usos atuais.
- O rate limiter aplica bucket IP/global, limite por conta onde existe identificador e limite postal; as chaves usam HMAC, os scripts Redis são atômicos por chave e indisponibilidade Redis falha fechado. Configuração valida limites positivos e timeout antes da conexão. IP provém de `RemoteAddr` do servlet com `forward-headers-strategy: native` (a confiança final depende do proxy/container); request ID só aceita allowlist ASCII de até 128 caracteres, e email é canonicalizado por trim/lowercase `Locale.ROOT`.
- Sem defeito objetivo novo. `AuthRateLimiterRedisIT` passou previamente 2/2; `RequestIdFilterTest` está dentro do grupo de 15 testes registrado em VALIDATION.md. Esses testes não foram repetidos. `EmailNormalizerTest` foi inspecionado como código, sem executar verificação nova.
- Fila M4: 87 profundas + 127 agrupáveis. O grupo representa quatro arquivos profundos concluídos; revisão estática levou cerca de 2m e não substitui execução de gates.

| Marco restante | Quantidade objetiva | Produtividade observada | Tempo projetado | Gargalo | Estratégia alternativa e tempo após otimização |
|---|---|---|---:|---|---|
| M4 | 87 profundas + 127 agrupáveis | grupo de quatro arquivos em ~2m, sem testes novos; taxa ainda não generalizável | 215m | semântica heterogênea dos fluxos restantes | Graphify/`rg` para agrupar callers e ler por risco; usar evidência anterior sem retestá-la: **102m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | exceções/falsos positivos | regras por package/type: **30m** |
| M6 | 5 grupos de gates | Verify 3m54 agregado; PIT final não medido | 100m | PIT e suíte integral | serializar builds e reutilizar recursos: **110m** |
| M7 | 1 reconciliação final e publicação | não medido | 20m | depende de todos os gates | ledger/diff determinísticos e publicação atômica: **20m** |

- Total: 375m conservador e 262m otimizado, ante ~286m disponíveis (24m de reserva projetada). A meta continua sob a hipótese M4; nenhum gate/critério foi removido.

### Checkpoint CP-017 — autorização de AccessRequest e escopo de boletins (2026-12-02 02:41 BRT)

- **Solicitação atendida dentro de G-011:** `AccessRequestService.decide()` agora deriva executor do `SecurityContext`, exige papel administrativo e Step-Up no caso de uso e, para cada role efetiva, reutiliza `IdentityAuthorizationService.authorizeRoleMutation()` antes de chave/idempotência, atualização de estado, atribuição, audit ou notificação. Vale para `targetRoles` e fallback `desiredRoles`; o controller conserva rotas, body e header HTTP. `jsonValue()` usa o encoder Jackson já instalado para não quebrar JSON de outbox com controles.
- **Bulletins / RFC:** As pendências residuais de G-011 em `BulletinAdminService.page()` e na divergência entre `decision()` e `BulletinAdminRepository.canApprove()` foram resolvidas nesta revisão focal. Fila e decisão aplicam Chefe Geral ativo ou agente ativo com grant/delegação individual vigente e recorte compatível; `ADMIN` não recebe acesso implícito. `page()` valida reviewer no service e lista somente itens autorizados; `decision()` revalida sob lock. Conciliação normativa: RFC v1.5 consolidada, linhas 110 e 200. Sem ampliação de escopo.
- **Validação direcionada:** `AccessRequestServiceTest` 5/5, `AccessRequestAdminControllerTest` 2/2, `PublicAccessRequestPostgresIT` 8/8, `BulletinAdminServiceTest` 4/4 e `BulletinPublicationPostgresIT` 6/6. PostgreSQL cobriu papéis explícitos e derivados sem autoridade e fila/decisão por territórios distintos. A primeira rodada de Bulletin revelou fechamento SQL incompleto e parâmetros nulos sem tipo; ambos corrigidos e a integração repetida passou. Um ciclo intermediário sem as variáveis de teste falhou ao criar `JwtService`; diagnóstico foi ausência de `JWT_SECRET`, corrigida antes da rodada válida. Sem alterações de schema/migration.
- **Inventário M4:** da fila anterior CP-016 (87 profundas + 127 agrupáveis), quatro arquivos foram agora revisados conjuntamente por fronteira/callers/testes (2 profundas e 2 agrupáveis): `AccessRequestService`, `AccessRequestAdminController`, `BulletinAdminService`, `BulletinAdminRepository`. Restam **85 profundas + 125 agrupáveis**, sujeito a reconciliação quando a próxima feature for fechada. `IdentityAuthorizationService` já estava revisado em M4; esta mudança apenas expôs sua política existente em package scope.
- **Projeção após este lote:** 256 minutos até o limite original (06:57 BRT). Base anterior: estimativas conservadoras/otimizadas não eram medições de produtividade. Ajuste provisório considera aproximadamente 15 minutos de trabalho já concluído no M4; baixa confiança até completar a próxima feature. Nenhum gate ou critério reduzido.

| Marco restante | Quantidade objetiva | Produtividade observada | Tempo projetado | Gargalo | Estratégia alternativa e tempo otimizado |
|---|---|---|---:|---|---|
| M4 | 85 profundas + 125 agrupáveis | grupo desta retomada: 4 arquivos focais; ~15 min ativos, inclui análise/correção; testes PostgreSQL agregados ~2,5 min de execução, fora inicialização | 200m | fluxos de autorização e persistência exigem semântica por feature | Graphify/rg para callers e leituras agrupadas; reaproveitar evidência anterior: **87m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | exceções e falsos positivos | regras por package/type: **30m** |
| M6 | 5 grupos de gates | Verify agregado 3m54; PIT final não medido | 100m | PIT e suíte integral | serializar builds e reutilizar caches/serviços: **110m** |
| M7 | 1 reconciliação e publicação | não medido | 20m | depende dos gates | ledger/diff determinísticos e publicação atômica: **20m** |

- Projeção restante: **360m conservadora / 247m otimizada**, contra 256m disponíveis (~9m de margem apenas na hipótese otimizada). Os 18–28h iniciais não são produtividade medida; a projeção é uma estimativa baseada em blocos e ainda tem baixa confiança. Manter gates e checkpoints; reavaliar após a próxima feature.
- **Estado:** lote pronto para `diff --check`, commit atômico e push. M4 retomado; não reabriu M3 nem achados encerrados fora de G-011.

### Checkpoint CP-018 — G-004 integração PostgreSQL (2026-12-02 02:53 BRT)

- **M4:** revisado `AuditWriteService` junto a `AuditRepository`, `GlobalExceptionHandler`, `CmsPostService` e callers Graphify. Confirmado o desacoplamento de `UserRepository`; a identidade negada vem de `AuthenticatedPrincipal`, e a escrita é isolada em `REQUIRES_NEW`. Nenhuma mudança de produção necessária.
- **Validação:** `CmsPublicationPostgresIT` passou 2/2, incluindo evento `AUTHORIZATION_DENIED` com ator/papéis/recurso e trilha CMS. O fixture agora usa `VersionedUserDetails` de uma conta `ADMIN`, refletindo produção. O problema era a combinação fictícia de principal `USER` e autoridade `ADMIN`, que produzia role snapshot `ADMIN,USER`; corrigido somente o fixture. G-004/IND-015 validado.
- **Progresso observado:** um arquivo de risco alto revisado em ~12 min de parede incluindo bootstrap/IT (~1m25s de execução agregada e análise), sem nova alteração funcional. Restam **83 profundas + 125 agrupáveis** em M4, conforme contagem focal do CP-017.
- **Projeção atual:** aproximadamente 244 minutos até o limite original, 06:57 BRT. Ajuste de cerca de 12 minutos ao lote já concluído; baixa confiança, gates intactos.

| Marco restante | Quantidade objetiva | Produtividade observada | Tempo projetado | Gargalo | Estratégia alternativa e tempo otimizado |
|---|---|---|---:|---|---|
| M4 | 83 profundas + 125 agrupáveis | 1 classe profunda / ~12m de parede, com integração | 188m | revisão semântica de fluxos heterogêneos | agrupar por feature/callers e não repetir evidências: **75m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | exceções/falsos positivos | regra por package/type: **30m** |
| M6 | 5 grupos de gates | Verify agregado 3m54; PIT final sem medição | 100m | execução PIT e suíte completa | serializar builds/reutilizar cache: **110m** |
| M7 | 1 reconciliação e publicação | não medido | 20m | depende dos gates | reconciliação determinística: **20m** |

- Total provisório: **348m conservadores / 235m otimizados**, frente a 244m disponíveis; 9m de margem somente na hipótese otimizada. A estimativa anterior de 18–28h não decorre de produtividade observada. Reavaliar após a próxima feature; manter todas as verificações obrigatórias.


### Checkpoint CP-019 — contenção dos casos de uso veterinários (2026-12-02 03:03 BRT)

- **M4 / G-011:** Graphify e callers confirmaram `VeterinaryNotificationController` como caller da aplicação, junto aos testes e `VeterinaryNotificationRepository`. O controller passava nome do principal e `broadScope` calculado fora do caso de uso; chamadas internas podiam falsificar ambos. `correct()` também consultava conclusão/reivindicava idempotência antes de validar vínculo clínico.
- **Correção:** `VeterinaryNotificationService` agora deriva o executor e as roles do `SecurityContext`, exige as mesmas roles aceitas pela camada HTTP e calcula o escopo amplo por papel autenticado. O controller mantém contratos HTTP e delega sem parâmetros de ator/escopo. `correct()` bloqueia a notificação e confirma vínculo ativo antes de consultar ou reivindicar idempotência; membros revogados não recebem replay de dados.
- **Validação agrupada:** `VeterinaryNotificationServiceTest` 12/12 e `VeterinaryNotificationPostgresIT` 4/4 passaram (16/16). Integração cobriu replay após revogação, que retorna 403 sem revelar o resultado concluído. Foram acrescentados principal de teste aos dois casos diretos já protegidos por `AnimalAnalyticsAuthorization`; todos os casos PostgreSQL da classe passaram. Não foram repetidos outros gates.
- **Inventário M4:** concluídos mais 3 arquivos na unidade serviço/controller/repository: 1 profundo e 2 agrupáveis. Restam **82 profundas + 123 agrupáveis** (contagem focal, a reconciliar ao final da feature).
- **Tempo e projeção:** 234 minutos até 06:57 BRT. Trabalho focal nesta unidade ~10 minutos de parede, com uma execução final agrupada de 1m33s; a suíte de integração anterior precisou do principal de autorização esperado no fixture. Produtividade ainda não generalizável.

| Marco restante | Quantidade objetiva | Produtividade observada | Tempo projetado | Gargalo | Estratégia alternativa e tempo otimizado |
|---|---|---|---:|---|---|
| M4 | 82 profundas + 123 agrupáveis | 3 arquivos focais/~10m, uma feature e regressão; baixa amostra | 178m | semântica de autorização/estado por feature | Graphify/rg para agrupar callers e reaproveitar testes: **65m (hipótese)** |
| M5 | 13 categorias G-014 | ArchUnit 32 casos em 13,85s | 40m | exceções/falsos positivos | regras package/type: **30m** |
| M6 | 5 grupos de gates | Verify agregado 3m54; PIT final não medido | 100m | PIT e suíte integral | serializar builds e reutilizar cache: **110m** |
| M7 | 1 reconciliação/publicação | não medido | 20m | depende dos gates | reconciliação determinística: **20m** |

- Projeção: **338m conservadores / 225m otimizados**, contra 234m disponíveis. Há 9m de margem apenas na hipótese otimizada. Os 18–28h iniciais não são produtividade observada. Manter gates, reavaliar após a próxima feature e não ampliar o escopo funcional.

### Checkpoint CP-020 — fechamento focal de autorização de clínicas (2026-12-02 03:15 BRT)

- **G-011 / M4:** Graphify e busca dos callers confirmaram `ClinicController` como caller produtivo de `ClinicService`. O service aceitava principal/flag ampla do controller em algumas operações, `page()` ignorava o principal e `find()` devolvia qualquer clínica. Agora derive autenticação/roles no caso de uso, valide papel antes de mutações e limite representantes ao vínculo ativo; leitura ampla segue os papéis ADMIN/CHEFE_GERAL/AGENTE_EPIDEMIOLOGICO usados no serviço veterinário existente. Contrato de rotas e payloads HTTP mantido.
- O fluxo de revogação de membro mantém agentes com vínculo ativo autorizados e impede que uma chamada direta finja papel ou escopo. Convites e aceite também derivam identidade do `SecurityContext`. O handler de conflito recebeu precedência explícita para conservar 409 do ETag obsoleto.
- **Validação:** `ClinicInvitationPostgresIT` passou **7/7** no PostgreSQL real, incluindo leitura por vínculo, negação da chamada direta a `assignAgent()`, convite/aceite e conflito/status. `./mvnw -q -DskipTests compile` e `git diff --check` passaram. `spotless:apply` formatou os arquivos tocados, mas o `spotless:check` global falhou em 94 arquivos preexistentes fora do lote, que não foram incluídos para evitar churn. A primeira rodada falhou no JSON path do teste de leitura e revelou o conflito 409 mascarado pelo advice global; ambos foram corrigidos. Uma tentativa intermediária sem `JWT_SECRET` Base64 válido falhou na inicialização e não conta como validação.
- AccessRequest/Bulletin permanecem fechados no CP-017: todos os papéis efetivos `targetRoles`/`desiredRoles` são autorizados via `authorizeRoleMutation()` antes de idempotência/alteração; Bulletin `page()` e `decision()`/`canApprove()` alinham política com RFC NSS v1.5, linhas 110 e 200. Nenhum achado encerrado foi reaberto.
- **M4:** cinco arquivos de produção/teste foram revisados por fluxo; contagem focal atualizada de 80 profundas + 120 agrupáveis, a reconciliar no fechamento global. Restam ~215 minutos até 06:57 BRT. Do CP-019, cerca de 19 minutos observados nesta unidade reduzem apenas a projeção operacional; base otimizada agora **206m (~3h26)**, conservadora **319m (~5h19)**. É estimativa de baixa confiança; reserva otimizada aproximada de 9 minutos. Sem gates ou critérios removidos.

### Checkpoint CP-021 — autorização editorial no caso de uso (2026-12-02 03:32 BRT)

- **M4 / G-011:** revisão Graphify + `rg` confirmou `CmsPostController` como único caller produtivo de `CmsPostService`. Antes, o controller passava email do executor e um booleano `chief`; uma chamada direta a `review()` não aplicava role. O serviço agora exige nos casos de uso os mesmos papéis das rotas, deriva ator/role do `SecurityContext` e calcula `chief` pela autenticação. O controller preserva os endpoints/DTOs e não envia principal ou decisão de role como argumento.
- **Regressão e gates dirigidos:** `CmsPostServiceTest` 9/9 passou, incluindo escritor sem autoridade negado antes da leitura editorial e correção publicada negada a escritor mesmo quando auditoria falha. `CmsPublicationPostgresIT` 2/2 passou em PostgreSQL, incluindo fluxos públicos e auditoria; a primeira tentativa foi inválida por ausência de `NSS_OUTBOX_PAYLOAD_SECRET`, a execução posterior com os segredos de teste passou. `git diff --check` está aplicado ao lote. Nenhum gate global foi ignorado como aprovado.
- **Inventário M4:** revisão focal de três arquivos (service profundo, controller/teste agrupados); fila estimada agora em 79 profundas + 118 agrupáveis, a reconciliar no fechamento. Sobre CP-020, ~10 minutos observados reduziram a projeção otimizada de 206 para **196m (~3h16)** e conservadora de 319 para **309m (~5h09)**. Há ~205 minutos até 06:57 BRT (~9m de margem apenas no cenário otimizado); a estimativa continua de baixa confiança.
- **Próximas projeções otimizadas:** M4 ~36m (callers agrupados, testes existentes reutilizados), M5 30m (13 categorias ArchUnit), M6 110m (gates completos/PIT, maior duração não medida), M7 20m (reconciliação e publicação); total 196m. As 18–28h iniciais continuam sem suporte em produtividade homogênea; sem requisitos/gates removidos.

### Checkpoint CP-022 — revisão semântica institucional (2026-12-02 03:33 BRT)

- Revisados conjuntamente `AboutService`, `LegalService` e os controllers: method security CHEFE_GERAL é aplicada no proxy do service antes da leitura/mutação, e a IT existente chama os services diretamente como ROLE_USER e confirma negação sem alterações. Identidade persistida vem do `SecurityContext`; If-Match/lock/revisão/cache epoch permanecem dentro da transação. Não encontrei defeito semântico novo e não alterei produção.
- A validação existente é suficiente para este bloco e não foi repetida: `AboutServiceTest`, `LegalServiceTest` e `InstitutionalAboutPostgresIT` 4/4 passaram em checkpoints anteriores. Graphify e `rg` foram usados para callers e caminhos HTTP; sem reabrir os achados de autorização concluídos.
- M4: mais quatro arquivos revisados, dois profundos e dois agrupados; fila focal estimada agora 77 profundas + 116 agrupáveis. Restam ~204 minutos até 06:57. Atualização da projeção: cerca de 195m otimizados (3h15) e 308m conservadores (5h08); amostra recente pequena, gate M6/PIT continua sem medição suficiente.

### Checkpoint CP-023 — revisão restante de upload municipal (2026-12-02 03:35 BRT)

- Revisto o fluxo completo de `MunicipalUploadService` com Graphify/`rg`, autorização, controller/DTO e repositório focados em receive, page/find, validate e download. Autorização/vínculo vêm antes de replay/idempotência ou mutação; limite por tamanho, hash, quarantine seguro, object key interna e resolução dentro do diretório de upload conferidos. A decisão de validação desconhecida mapeia a quarantine deliberadamente e está coberta por teste existente; não alterei esse fallback seguro.
- Testes prévios usados sem repetição: `MunicipalUploadServiceTest` (18 casos na execução registrada), `MunicipalUploadPostgresIT` (5/5) e ArchUnit; testes existentes incluem limpeza de arquivo após falha de persistência. Não surgiu achado novo que justifique mudança de produção. Limite não coberto: rollback que ocorra somente no commit JDBC após o arquivo ser movido não tem teste de falha injetada neste lote; riscos de arquivo órfão nesse cenário permanecem para gate/revisão final.
- Inventário atualizado para o service, sem reabrir S-003/G-011 municipal já concluídos. M4: um arquivo profundo fechado; fila aproximada **76 profundas + 115 agrupáveis**. Restam ~202m até 06:57; projeção ajustada para **192m otimizada (~3h12)** e **305m conservadora (~5h05)**, baixa confiança, ~10m de reserva otimizada. M6/PIT ainda domina a incerteza.

### Checkpoint CP-024 — segurança dos casos de uso de assets CMS (2026-12-02 03:44 BRT)

- **M4 / G-011:** Graphify e `rg` confirmaram controllers de assets como callers produtivos. `CmsAssetService.upload()` confiava em um principal fornecido e `CmsAssetReferenceService.attach()` aceitava principal e flag `chief`; chamadas diretas podiam atribuir owner por email alheio ou editar referência em revisão de outro escritor. Os dois services agora exigem as roles existentes nas rotas e derivam executor/autoridade do `SecurityContext`; controllers preservam rotas e request DTOs sem transmitir esses campos confiáveis.
- **Regressões:** 7 testes unitários passaram: `CmsAssetServiceTest` 3/3, `CmsAssetReferenceServiceTest` 3/3 e `CmsAssetReferenceControllerTest` 1/1. Cobrem upload autorizado e negação direta sem role antes do owner lookup, escritor sem ownership negado antes de procurar asset e CHEFE podendo anexar a draft alheio. `git diff --check` aplicado; S-004/IT concorrente PostgreSQL do repositório não foi repetido.
- A role segue como antes no HTTP (`ADMIN`, `ESCRITOR`, `ESCRITOR_CHEFE`); o `chief` efetivo deriva de ADMIN/CHEFE. Sem alteração de comportamento público ou achados encerrados reabertos. Risco residual: este lote não executou MockMvc/PostgreSQL ponta a ponta de upload, embora os services e a autorização direta estejam cobertos por unit tests; IT anterior de S-004 cobre FK/coleta concorrente.
- M4: duas classes de caso de uso concluídas e dois controllers agrupados; contagem focal aproximada **74 profundas + 113 agrupáveis**, a reconciliar. Restam ~193m até 06:57; projeção revista para **183m otimizada (~3h03)** e **296m conservadora (~4h56)**, baixa confiança e cerca de 10m de margem só no cenário otimizado. Projeções restantes: M4 23m; M5 30m; M6 110m (PIT e suíte); M7 20m.

### Checkpoint CP-025 — proteção do caso de uso AdminUser (2026-12-02 03:56 BRT)

- **G-011/M4:** Graphify/`rg` confirmaram `AdminUserController` como caller produtivo. `AdminUserService` não verificava papéis fora do controller, aceitava `actorEmail` em `setActive()` e permitia reset de senha direto sem Step-Up. Agora todas as operações públicas exigem `ROLE_ADMIN` antes de consultar/delegar; ator vem do `SecurityContext`; prova Step-Up é validada no service antes de buscar o usuário alvo. Rotas, DTOs e header HTTP permanecem iguais.
- **Validação:** 20 testes unitários passaram (`AdminUserServiceTest`, controller e WebMvc); persistência H2 3/3 e `AdminUserEmailUniquenessPostgresIT` PostgreSQL 1/1 passaram. A regressão negativa comprova negação ROLE_USER antes de Step-Up/repository e prova inválida antes do lookup. A primeira execução inválida foi diagnosticada: Redis não ativo e segredo JWT Base64 ausente; repetição com Redis local reutilizável e segredos efêmeros passou. `git diff --check` passou.
- **Inventário M4:** uma revisão profunda (`AdminUserService`) e uma agrupada (`AdminUserController`) concluídas. Fila focal: **73 profundas + 112 agrupáveis**. Os três arquivos de teste e um IT também foram inspecionados/atualizados, sem contabilizá-los como registros de produção do inventário.
- **Estimativa:** às 03:56 restam 181m até o prazo 06:57. M4 ~14m; M5 30m; M6 110m; M7 20m. Total otimizado **174m (2h54)**, com ~7m de reserva; conservador permanece **296m (4h56)**. M6/PIT e suíte integral dominam a incerteza e ainda não foram medidos como bloco. A antiga faixa de 18–28h não decorre de medições observadas.

### Checkpoint CP-026 — revisão do fluxo FirstAccess (2026-12-02 03:59 BRT)

- Graphify/`rg` e callers revisaram `FirstAccessService` junto a `UserService`, `AuthApplicationService` e ao contrato de `AuthController`. Confirmei token de 256 bits gerado aleatoriamente, somente hash SHA-256 persistido, separação de propósito, expiração, locking pessimista na conclusão, revogação de sessões no reset e política de envio de e-mail após commit para caminhos recuperáveis. `AdminUserService` é o único caller produtivo das operações administrativas de emissão/lista/renovação/cancelamento e agora protege o acesso; os caminhos públicos de recuperação passam por rate limiter e resposta não enumerável. Nenhum achado novo ou alteração de produção necessário.
- Evidência já registrada e reutilizada, sem reexecução: `FirstAccessServiceTest` 14/14, `FirstAccessIntegrationIT` 4/4, `FirstAccessConcurrencyPostgresIT` 1/1 PostgreSQL, `UserServiceTest` 3/3, `AuthApplicationServiceTest` 7/7 e `AuthenticationFlowPostgresIT` 6/6. G-012/contrato de `AuthController` continua encerrado conforme ledger, sem reabertura.
- M4: mais um arquivo profundo e um agrupado; fila aproximada **72 profundas + 111 agrupáveis**. Às 03:59 restam 178m até 06:57. Projeção otimizada: M4 11m + M5 30m + M6 110m + M7 20m = **171m (2h51)**; reserva ~7m. Cenário conservador segue em 296m (4h56). M6/PIT e suíte integral continuam sem duração observada suficiente.

### Checkpoint CP-027 — prova Step-Up e rotas de identidade (2026-12-02 04:00 BRT)

- Revisados `StepUpProofService` e `IdentityAuthorizationController` em conjunto com as regras do `IdentityAuthorizationService`, já auditadas: rotas mantêm deny-by-default e papéis por operação; Step-Up compara usuário e geração Redis vigente. `assignRole()`/`revokeRole()` validam dentro do caso de uso e antes de idempotência/mutação; os outros consumidores (`AccessRequestService` e AdminUser) também validam no caso de uso. Sem duplicar validação no controller nem alterar contrato.
- Evidência prévia, sem repetir: `IdentityAuthorizationServiceTest` 26/26, controller 1/1, `IdentityAuthorizationPostgresIT` 5/5 e `JwtAuthorizationRevocationPostgresIT` 1/1; AccessRequest e AdminUser têm regressões diretas documentadas em CP-017 e CP-025. Nenhum achado reaberto.
- Inventário: mais um item profundo (StepUpProofService) e um agrupado (IdentityAuthorizationController); fila focal **71 profundas + 110 agrupáveis**. Às 04:00 restam 177m. Projeção otimizada agora M4 7m + M5 30m + M6 110m + M7 20m = **167m (2h47)**; reserva estimada 10m. Conservadora ajustada para ~292m (4h52). Confiança baixa, M6/PIT/suíte final ainda sem medição.

### Checkpoint CP-028 — recuperação de contexto e realinhamento (2026-12-02 04:04 BRT)

- **Horário/limite:** início global observado CP-001: 23:39:09 BRT; acumulado estimado incluindo os ~42m anteriores: 5h07m; limite conservador permanece 06:57:09; restam **173m**. M0 desta retomada começou às 04:01:38 e consumiu 2m39s.
- **Recuperação:** branch exclusiva sincronizada com `origin`, working tree limpa, último commit `b84b04f`. Graphify existente permanece baseline `7929bc9` (2.805 nós/9.118 relações/122 comunidades); não regenerado. M1/M2/M3 encerrados; M4 ativo; S-003 fechado; não reabrir M3 nem gates aprovados.
- **Inconsistência a resolver:** CP-027 indica 181 itens M4 pendentes (71 profundos + 110 agrupáveis), mas o CSV contém 198 registros com `analise_semantica` iniciando por `pendente`: 194 baseline + quatro adicionados; 26 alto, 60 médio e 112 baixo. Diferença de 17 ante o CP precisa ser conciliada no inventário antes de alegar cobertura completa. `FINDINGS.csv` continua: G-011 parcial/global, G-014 pendente e G-015/IND-007 sem decisão de ownership. M6: Verify global, JaCoCo final (baseline 86/71/86 abaixo dos limites), PIT, OpenAPI/cache e Graphify final sem aprovação atual.
- **Realinhamento:** reduzir M5 de 25 para 20m usando as 32 regras/casos ArchUnit existentes como base; M7 de 20 para 10m dado working tree limpa e publicação frequente. Sem remover validações. Projeção otimizada de baixa confiança: M4 28m + M5 20m + M6 110m + M7 10m = **168m**, cinco minutos de folga. M4 agrupará baixo/médio risco por responsabilidade e aprofundará os 26 itens de alto risco; M6 será serializado, caches/Redis reaproveitados e cada gate executado uma vez. Conservador excede o limite; se gate ou correção de cobertura extrapolar, não mascarar pendências nem ultrapassar 06:57:09.
- **Próximo objetivo (20m):** reconciliar a discrepância M4 de 17 registros; usar Graphify + Git/rg para fechar um grupo coerente dos itens de alto risco pendentes.

### Checkpoint CP-029 — consolidação de modelos de usuário (2026-12-02 04:20 BRT)

- **M4:** Graphify foi consultado como índice; callers e usos foram confirmados por `rg` e código atual, pois o grafo é o baseline pré-refatoração. Removidos quatro registros de saída duplicados em `user/entity` (`GrantSummary`, `ManagedUserView`, `UserAuthorizationSummary`, `UserPageView`); serviços devolvem os DTOs existentes, controllers continuam delegando e o mapper só converte estruturas. `UserRepository` agora devolve projeção tipada de grant em vez de `Object[]`. Atualizados consumidores e testes; nomes e campos REST permanecem iguais.
- **Validação:** 52 testes focados passaram (12 service, 5 controller, 3 WebMvc, 3 autorização H2, 26 autorização unitários, 1 controller de autorização e 2 mapper). `AdminUserServicePersistenceIT` passou 3/3 e `IdentityAuthorizationPostgresIT` 5/5. A primeira tentativa da IT PostgreSQL não tinha `JWT_SECRET` (5 erros de inicialização); repetição com segredos efêmeros de teste passou. `git diff --check` passou. Primeiro lote do M4 foi validado, pronto para commit/push.
- **Inventário:** 196 registros continuam com `analise_semantica` pendente (24 altos, 60 médios, 112 baixos); esta unidade esclareceu duas linhas pendentes. O desvio de 17 registros ante CP-027 continua sem reconciliação completa. Não atribuir como revisados os registros apenas por efeito indireto deste lote.
- **Projeção e limite:** aproximadamente 157m até 06:57:09. O plano otimizado anterior (M4 28m + M5 20m + M6 110m + M7 10m =168m) excede o tempo restante em ~11m; estado vermelho e baixa confiança. Gargalo M6/PIT/cobertura ainda sem medição, além de 196 pendências M4. Estratégia: reconciliar inventário, agrupar verificações de baixo/médio risco por responsabilidade e reservar revisão profunda para riscos altos; executar cada gate global uma vez e preservar critérios. Próximo marco: checkpoint antes de 04:40 BRT ou após unidade validada.
- **Versionamento:** último commit/push base `7707de4`; alterações atuais ainda locais nesta gravação. Próximo passo imediato: conferir diff, criar commit atômico e publicar somente na branch autorizada.

### Checkpoint CP-030 — contenção de identidade em Audit e PostalCode (2026-12-02 04:33 BRT)

- **M4 / G-011:** revisão Graphify + código atual confirmou que `AuditQueryService` aceitava `Authentication` arbitrária dos callers e permitia chamada interna escolher identidade/role; nenhuma rota HTTP para falsificar ator foi comprovada. O caso de uso agora deriva Authentication do `SecurityContext`, remove o parâmetro e rejeita `AnonymousAuthenticationToken`. `PostalCodeService.lookup()` também confiava no principal do controller e tinha RBAC apenas na rota; agora aplica a allowlist no service e usa identidade do contexto no rate limit antes do cache. Rotas e JSON mantidos.
- **M4 / consistência de permissões:** `UserIdentityController` repetia a transformação de authorities de login. O helper passou a ser compartilhado via `AuthApplicationService.permissions`; teste cobre ADMIN, representante municipal e grant `PERM_*`, sem alterar os campos do contrato.
- **Validações:** `AuditQueryServiceTest` 4/4, `PostalCodeServiceTest` 3/3 e `AuthApplicationServiceTest` 8/8; `AuthControllerContractIT` 17/17 e `IdentityAuthorizationPostgresIT` 5/5 passaram com PostgreSQL. Total desta unidade: 37 testes. `git diff --check` passou. `spotless:check` reportou o primeiro arquivo e mais 92 arquivos com violações no projeto; o `spotless:apply` foi executado, mantendo a formatação dos arquivos deste lote e restaurando mudanças de estilo fora do escopo. O resultado global de Spotless ainda não foi verificado após esse restore.
- **Inventário reconciliado:** 297 registros; 288 arquivos Java existentes e 9 entradas históricas explicitamente marcadas como removidas; nenhuma classe Java atual ficou fora do índice. 188 registros pendentes (17 altos, 60 médios, 111 baixos). No CP-027 a fila focal (181) subcontava os 198 pendentes que já estavam no INVENTORY; dez foram encerrados/removidos com evidência desde então, deixando 188, sete acima daquela projeção focal. O CP-027 não deve servir como total de inventário.
- **Projeção/limite:** restam ~144m. M4 mantém 188 linhas pendentes e exige reconciliação semântica; M5 G-014 e M6 Verify/JaCoCo/PIT/OpenAPI/cache/Graphify ainda pendentes. A projeção anterior de 168m excede o tempo restante em ~24m; M6/PIT segue sem duração medida e Spotless global já tem falha objetiva. Estado vermelho, baixa confiança. Próximo passo: publicar as correções validadas, então fechar agrupamentos de maior impacto e iniciar M5/M6 no primeiro intervalo seguro.
- **Versionamento:** último commit/push `e053d6c`; lote atual validado localmente, sem commit/push ainda.

### Checkpoint CP-031 — limite de reenvio no caso de uso (2026-12-02 04:43 BRT)

- Graphify/`rg` confirmaram `PublicAccessRequestController` como caller produtivo de `AccessRequestService.resendVerification()`. O limiter estava no controller; agora é injetado no service e roda antes do lock/consulta, protegendo também chamadas diretas. Resposta HTTP 202 e rota não mudaram.
- Teste direcionado já executado: `AccessRequestServiceTest` 6/6 (8,13s) e `PublicAccessRequestPostgresIT` 8/8 (37,81s). Teste novo confirma limite excedido sem consulta ao repository. Surefire registrou atraso de 30s no shutdown por hooks de Spring/Ryuk após resultados aprovados; não repetido.
- Inventário atualizado: controller fechado com evidência; 187 registros pendentes (16 altos, 60 médios, 111 baixos). `git diff --check` passou. Lote de código e ledger pronto para commit/push; base `be9514e`.
- Restam ~133m até o limite conservador 06:57:09 BRT. A projeção otimizada de 168m ainda excede em ~35m; confiança baixa e estado vermelho. M4/M5/M6/M7 permanecem; não reduzir gates. Próximo passo: publicar este lote e fechar uma unidade coerente do grupo alto usando Graphify/código atual antes de reestimar.

### Checkpoint CP-032 — serialização segura do snapshot de boletim (2026-12-02 04:52 BRT)

- A revisão Graphify + código atual dos componentes de segurança/Redis, upload municipal, escopos de grants, DTOs de identidade e worker de publicação fechou 17 registros M4 desde CP-030 (inclui o controlador reenvio em CP-031): cache (2), upload/grants/DTOs (6), contratos de identidade/security (7) e worker (1), além do controller já fechado. O grafo baseline tinha métodos/caminhos removidos; callers foram confirmados com `rg` e diff atual.
- G-019: batch_id tem apenas limite de comprimento na pipeline e pode conter aspas. `PublicationCheckpointWorker` interpolava-o em JSON manual; a regressão falhou no primeiro run com `invalid input syntax for type json`, reproduzindo o defeito. `JsonStringEncoder` agora codifica todos os campos textuais do snapshot e payload. `BulletinPublicationPostgresIT` passou **7/7** (36,954s), inclusive round-trip do batch_id com aspas.
- Inventário agora registra 171 pendências semânticas (0 altas, 60 médias, 111 baixas); G-019 corrigido. `git diff --check` passou. Redis, cache namespace v2 e contratos de DTOs revisados com evidência prévia, sem reexecutar suítes.
- Restam cerca de 125m até 06:57:09. A extrapolação focal de 17 registros/10m aponta ~101m só para M4; M5 20m, M6 110m e M7 10m levariam o total restante a ~241m. Amostra pequena e heterogênea, projeção de baixa confiança: estado vermelho, cerca de 116m acima do limite. Realinhamento: fechar médio/baixo por grupos determinísticos, concluir ArchUnit e começar gates finais antecipadamente em paralelo somente se isolados; nenhum critério será reduzido. Próximo marco: publicar lote validado e executar regra ArchUnit direcionada após revisão rápida dos componentes que afetam camadas.
- Último commit/push `72a22ee`; working tree contém o lote G-019/inventário ainda não publicado.

### Checkpoint CP-033 — fiscalização ArchUnit e fronteiras MVC (2026-12-02 05:11:46 BRT)

- **Tempo e projeção:** 19m46s desde CP-032; restam aproximadamente 105m até o limite conservador 06:57:09 BRT. Trabalho restante estimado: M4 ~97m (164 registros pendentes, amostra de CP-032 como referência), M6 ~110m e M7 ~10m = **~217m**, aproximadamente 112m acima do limite. Baixa confiança; M6/PIT ainda não medido. Estado vermelho, sem redução de critérios.
- **M5/G-014:** ArchUnit expandido para descoberta dinâmica das features e categorias de pacote, ausência de ciclos, contratos explícitos entre features, fronteiras controller/service/repository/entity/mapper/DTO, tipos response de topo e exceção explícita para records/interfaces de projeção no repository da própria feature. RULES.md alinhado. Os controllers tocados passaram a delegar mapeamento ao caso de uso; tipos de transporte redundantes foram removidos e callers passaram a usar request/response DTOs já existentes.
- **Evidência:** `LayeredArchitectureTest` 38/38 (15,79s), `AuthApplicationServiceTest` 10/10 (8,33s) e grupo combinado de contratos/persistência 41/41: `AuthControllerContractIT` 17, `ClinicInvitationPostgresIT` 7, `PublicAccessRequestControllerIT` 5, `PublicAccessRequestPostgresIT` 8, `AdminUserServicePersistenceIT` 3 e `AdminUserEmailUniquenessPostgresIT` 1. `git diff --check` passou. A execução Maven ficou ativa por 1m49s incluindo o atraso conhecido de shutdown de 30s; sem nova inicialização Nix.
- **Ledger e descoberta:** G-014 atualizado como implementado/validado. Inventário agora contém 300 registros: 284 arquivos Java atuais, 16 históricos removidos e 164 análises semânticas pendentes. Graphify baseline consultado para os callers MVC; consulta BFS ampla retornou 674 nós truncados, então a confirmação final foi feita por `rg`, diff e código atual. Não reabertos achados concluídos.
- **Versionamento:** lote M5 ainda local; diff limpo quanto a whitespace, pronto para revisão final/commit/push. `dump.rdb` permanece untracked e fora do lote, sem limpeza ou inclusão.

### Checkpoint CP-034 — bypass da quarentena de fórmula em CSV (2026-12-02 05:19 BRT)

- **M4:** Graphify baseline e código confirmaram relações dos quatro componentes restantes de alta complexidade. `PublicBulletinService` consulta apenas revisões `PUBLISHED`, escapa conteúdo HTML e gera PDF somente do snapshot; `MunicipalUploadRepository` mantém queries parametrizadas e escopo amplo/vínculo ativo; `EmailTemplateCatalog` escapa dados HTML e valida URL HTTPS contra origens, enquanto o renderer exige digest e fallback. Evidências anteriores foram reutilizadas sem repetir suites concluídas.
- **G-020:** regressão nova falhou antes da correção: `MunicipalUploadSafety.hasCsvFormula` não detectava fórmula em célula delimitada por ponto e vírgula ou entre aspas. Scanner agora reconhece aspas CSV, vírgula/ponto e vírgula, espaços e BOM sem nova dependência. `MunicipalUploadSafetyTest` 28/28 e `MunicipalUploadServiceTest` 15/15 passaram; PostgreSQL IT prévia continua 5/5 no CP-023.
- **Ledger:** quatro registros de alta complexidade fechados com evidência; 160 análises semânticas seguem pendentes. G-020 adicionado ao findings como média, corrigido/validado. `git diff --check` passou.
- **Tempo/projeção:** cerca de 8m desde CP-033; aproximadamente 98m até 06:57:09. M4 ~94m, M6 ~110m, M7 ~10m = **~214m**, projeção baixa confiança, ~116m acima do prazo; estado vermelho. Manter todos os gates e atualizar projeção quando iniciar M6.
- **Versionamento:** `2e54806` M5 já publicado em `origin/feat/national-coverage-validation`; lote G-020 ainda local. `dump.rdb` segue untracked e fora do commit.

### Checkpoint CP-035 — regressões de cobertura de autorização e exportação (2026-12-02 05:39 BRT)

- **Tempo:** início global registrado às 23:39:09 BRT; o limite conservador permanece 06:57:09. Restam cerca de 78 minutos. Este checkpoint ocorre ~20 minutos após CP-034; estado vermelho.
- **Trabalho:** fixture de RefreshSessionIntegrationIT passou a emitir sessão persistente, evitando colisão de IDs Redis entre testes; o teste direcionado passou 3/3 e a correção foi publicada em c619bff. Graphify foi consultado como índice; a busca não localizou a classe atual HumanAnalyticsAuthorization no grafo baseline (pré-refatoração), então callers foram confirmados por rg/código. Foram adicionadas regressões para derivação das cinco regiões por UF, UF desconhecida e autorização canRead() com/sem grant amplo. Dois testes adicionais exercitam CSV histórico/clínico, metadata de publicação e neutralização de fórmulas. Grupo final: HumanAnalyticsAuthorizationTest + AnimalEpidemiologyServiceTest, 20/20.
- **Lacuna global:** último relatório completo ainda está em 88% linhas/72% branches (gate 90/75); método acima do limiar documentado. As regressões recentes são direcionadas e não provam os limiares globais. O primeiro teste após a edição dos CSVs falhou na compilação por tipo de projection no fixture; corrigido para AnimalHistoricalAggregate, sem alterações de produção.
- **Pendências e projeção:** 160 análises semânticas M4 continuam no inventário. M6 ainda exige Verify aprovado, recuperação JaCoCo, PIT, OpenAPI/cache e Graphify final/comparação; M7/reconciliação também pendentes. Com projeção atual de 3–4h adicionais, a conclusão integral excede o limite em pelo menos ~2h; não reduzir gates nem declarar conclusão. Prioridade no período restante: uma única execução global com DB Redis isolado e fixture corrigido; seguir lacunas de cobertura reais e publicar apenas unidades validadas. Confiança baixa; PIT permanece sem duração medida.
- **Versionamento:** c619bff publicado em origin/feat/national-coverage-validation; lote de testes JaCoCo descrito neste CP está validado e pronto para commit. dump.rdb permanece untracked e fora do lote.

### Checkpoint CP-036 — nova medição global de cobertura (2026-12-02 05:57 BRT)

- **Tempo:** início global CP-001 23:39:09 BRT; limite conservador 06:57:09; restam cerca de 60 minutos. ~18m desde CP-035. Estado vermelho.
- **Trabalho e publicação:** regressões adicionais cobrem autorização prévia dos papéis de targetRoles e desiredRoles em AccessRequestService.decide(), evitando consulta de decisão/idempotência, atribuição e notificação após negação; pending bounds, políticas de reenvio/submissão, replay de verificação e sucesso de token também cobertos. Autorização territorial exercita os códigos UF mapeados. Grupo focado passou 60/60. Publicados commits atômicos 6639c9c e f8a263f, após c619bff e 56217be.
- **Verify global:** execução isolada com Redis DB 3 terminou em 5m23s. Surefire: 347 testes, 0 falhas; Failsafe: 132 testes, 0 falhas/erros, 1 ignorado. Integrações incluem Redis, PostgreSQL, contrato HTTP e RefreshSessionIntegrationIT 3/3. Maven falhou somente no gate JaCoCo.
- **Cobertura medida no XML:** linhas 4.339/4.825 = 89,927%; branches 1.425/1.932 = 73,758%; métodos 90,372%. Limites continuam 90/75/88. Faltam cobrir pelo menos 4 linhas e 24 branches para atingir os dois gates; o avanço confirma ganho, mas ainda não aprova JaCoCo. Spotless global já tinha 94 arquivos preexistentes fora do lote; checkstyle/PMD/PIT não foram alcançados pela fase verify, e PIT não foi executado.
- **Restante/projeção:** 160 análises semânticas M4 (56 médias, 104 baixas) continuam pendentes. M6 ainda precisa JaCoCo aprovado, checkstyle/PMD, PIT, revisão final de OpenAPI/cache e Graphify comparativo. M7 também pendente. Projeção integral atual 3–4h adicionais versus ~60m disponíveis; excede o limite em pelo menos 2h, baixa confiança. Não reduzir gates; prioridade imediata: fechar a lacuna JaCoCo com testes comportamentais, depois PIT e validações restantes, registrar qualquer pendência real no teto temporal.
- **Versionamento:** f8a263f é HEAD e está publicado. Working tree contém apenas dump.rdb não rastreado, mantido fora dos commits.

### Checkpoint CP-037 — JaCoCo aprovado; Spotless global impede Verify (2026-12-02 06:13 BRT)

- **Tempo:** limite conservador 06:57:09 BRT; restam ~44 minutos. ~16 minutos desde CP-036; estado amarelo para M6 isoladamente, vermelho para conclusão integral.
- **Trabalho:** cobertura das rotas faltantes de tracking/reenvio e catálogo clínico passou 28/28 focado. Lote publicado em 3ce5c6d. Nova execução global, Redis DB 5 vazio no início, levou 5m30s: 357 testes unitários e 132 integrações passaram; 1 integração está ignorada. Nenhuma falha de teste.
- **JaCoCo:** relatório global aprovado nos limites imutáveis: linhas 4.348/4.825 = 90,114%; branches 1.449/1.932 = 75,000%; métodos 1.075/1.184 = 90,794%. Branches estão exatamente no limiar, sem margem para perder cobertura.
- **Verify:** avançou até Spotless e falhou porque o plugin identificou violações em 91 arquivos (primeiro reportado: JwtAuthenticationFilterTest.java e mais 90). A execução anterior já documentava violações globais preexistentes em dezenas de arquivos; não aplicar formatação global, que geraria churn fora do escopo. Checkstyle e PMD não foram alcançados; serão executados explicitamente uma vez. PIT permanece pendente. Testes de contrato OpenAPI/cache e Redis foram incluídos na suíte concluída, mas a comparação Graphify final ainda não foi gerada.
- **Restante/projeção:** 160 análises semânticas M4 (56 médias, 104 baixas), PIT, Checkstyle/PMD, Graphify final e reconciliação documental permanecem. A conclusão integral ainda exige mais que os ~44m disponíveis; preservar critérios, executar os gates pendentes viáveis e publicar pendências objetivas no teto temporal.
- **Versionamento:** HEAD/push `3ce5c6d`; working tree de código limpa após o lote, com dump.rdb untracked fora do commit.

### Checkpoint CP-038 — qualidade local, revisão agrupada de exceções e Verify limpo em andamento (2026-12-02 06:33 BRT)

- **Tempo/projeção:** início global em 23:39:09 BRT; limite 06:57:09; restam ~24m. A projeção atual é ~90–120m ativos para fechar M4, PIT, Graphify final e reconciliação, baixa confiança e ~66–96m acima do prazo. Para M4, 56 itens continuam com revisão direcionada e 91 com revisão breve agrupável; o inventário comprova 147/284 arquivos atuais pendentes, 137 semânticos revisados. Estado vermelho; nenhum gate reduzido.
- **M4:** revisão conjunta de 13 exceções percorreu tipos, lançadores, advice e contratos HTTP atuais. Escopo/códigos preservados, incluindo token tracking opaco (404), step-up (403), rate limit (429/Retry-After/no-store), conflitos (409), catálogo indisponível (503), filtro inválido (400) e duplicidade municipal (409 com ID). Graphify baseline consultado, mas BFS retornou contexto amplo/truncado; `rg` e código atual confirmaram callers e advice. INVENTORY.csv registra as 13 análises.
- **Qualidade:** `7ad6c48` publicado após 66 testes focados passarem, Checkstyle 0 e PMD aprovado; Spotless limitado aos nove arquivos tocados passou. O primeiro Verify falhou na inicialização por chave JWT Base64 abaixo de 256 bits e foi parado; a segunda execução passou Surefire/Failsafe (357 unitários, 132 IT, 0 falhas/erros, 1 ignorado), mas JaCoCo encontrou `Unknown block type 70` em dados de build deixados por aquela interrupção. Removidos somente os três `.exec` gerados; Verify limpo com Redis DB 8 e chave aleatória Base64 de 64 bytes está em execução. Nenhum cache/dependência foi limpo.
- **Próximo passo:** aguardar esse handle, registrar JaCoCo/Spotless, executar PIT e Graphify final se couberem no limite; publicar checkpoint e pendências antes de 06:57:09.
- **Versionamento:** `7ad6c48` em origin; lote documental do CP-038 ainda local. `dump.rdb` permanece untracked e fora do escopo.

### Checkpoint CP-039 — comparação de cobertura limpa e transferência de sessão (2026-12-02 06:58:33 BRT)

- **Prazo/estimativa:** o limite conservador registrado é 06:57:09 BRT e foi ultrapassado em 1m24s durante a preparação de transferência solicitada. Não iniciei nova frente. Trabalho ainda não concluído; a estimativa é **90–120 minutos ativos**, confiança baixa: M4 ~75m (56 revisões direcionadas a 17/10m observados + 91 agrupáveis a 13/6m neste lote); PIT, Graphify final, OpenAPI/reconciliação e gate Spotless ainda sem duração atual medida.
- **Inventário:** 284 arquivos Java atuais; 137 revisados e 147 pendentes: 56 risco médio e 91 baixo; nenhum pendente alto. A lista nominal está em `INVENTORY.csv`, filtrando `analise_semantica=pendente`; riscos e abordagem por arquivo estão nas mesmas linhas.
- **Comparação JaCoCo, sem atribuição causal presumida:** execução CP-038 aprovada: 4.348/4.825 linhas (90,114%), 1.449/1.932 branches (75,000%), 1.075/1.184 métodos (90,794%). Verify limpo CP-039: 4.333/4.829 (89,729%), 1.443/1.932 (74,689%), 1.072/1.184 (90,541%). Classes analisadas: 304 em ambas; os logs reportam 357 testes Surefire e o Failsafe summary 132 testes, 0 falhas/erros, 1 ignorado em ambas. Logo, não há diferença observada de escopo de testes/classes. Entre as execuções entrou `7ad6c48`: 8 arquivos de produção; mudanças executáveis principais foram `Objects.equals` em autorização analítica e reescrita do loop CSV `for`→`while`; restantes foram rename/annotations. Denominador de linhas cresceu 4; branches manteve 1.932. XML/`.exec` CP-038 não foram preservados e a limpeza prévia não está registrada, então não se prova nem regressão de código nem contaminação anterior. `COVERAGE_GAPS_CP039.csv` lista os 310 métodos com linhas ou branches perdidos; o XML atual, gerado após remover somente os `.exec` anteriores, é a referência limpa. Faltam pelo menos 14 linhas e 6 branches cobertos para os limiares; métodos passam.
- **Gates atuais:** testes passam (357 + 132; 1 skip ambiental); `LayeredArchitectureTest` 38/38. Checkstyle 0 e PMD aprovado no grupo de qualidade focado de 66 testes; Spotless scoped passou nos 9 arquivos tocados. JaCoCo falha nos limiares acima. Spotless global mais recente (CP-038) falhou com violações em 91 arquivos; não foi alcançado no CP-039 por JaCoCo. PIT não executado; Graphify final/comparação e geração OpenAPI pendentes. Achados e subvalidações estão em `FINDINGS.csv`; G-011 permanece parcial por revisão semântica global. IND-012 e os itens Bulletin `page()`/`decision()`/`canApprove()` foram resolvidos em código/revisão focal nos checkpoints anteriores. S-001/S-002 estão corrigidos segundo `SECURITY.md` e histórico; os estados em branco do ledger foram normalizados neste handoff.
- **Ambiente/comandos:** Verify usa Docker/Testcontainers para PostgreSQL e Redis já ativo `nss-audit-redis` em `localhost:16380`; usar DB Redis vazio e exclusivo, sem flush/restart. `JWT_SECRET` deve decodificar de Base64 para pelo menos 32 bytes; gerar chave teste efêmera, nunca persistir. Definir `NSS_OUTBOX_PAYLOAD_SECRET`, URLs `SPRING_DATA_REDIS_URL` e `AUTH_RATE_LIMIT_REDIS_URL`; `-Dnss.database.root=../NSS-database`. A IT real do cache Redis exige `NSS_RUN_REAL_REDIS_TESTS=true` e usa DB 14 próprio; ficou ignorada sem esse opt-in. `./mvnw -B verify -Dnss.database.root=../NSS-database` executou 357 + 132 testes; `git diff --check` passou. Grupo focado `MunicipalUploadSafetyTest,HumanAnalyticsAuthorizationTest,GlobalExceptionHandlerTest,JwtServiceTest,AccessRequestServiceTest` passou 66/66 com Checkstyle/PMD; comando e logs em `/tmp/nss-quality-cp038b.log`.
- **Erros já diagnosticados:** a primeira execução CP-039 usou JWT Base64 curto e falhou na criação do contexto; a interrupção deixou `.exec` parcial e causou `Unknown block type 70` na execução seguinte. Remover apenas os três artefatos gerados `target/jacoco{,-unit,-integration}.exec` resolveu a corrupção e permitiu o Verify limpo; este então revelou o déficit de cobertura real desta execução. Não limpar caches/dependências. Relatórios `surefire-reports` retêm XML de execuções selecionadas antigas; usar resumo Surefire no log (357), não somar os 81 XML como se fossem uma só execução.
- **Publicação/transferência:** antes deste lote, HEAD publicado era `276fa4e`; working tree tinha apenas `dump.rdb` não rastreado, mantido fora. Este checkpoint/handoff compõe o commit documental publicado em seguida na branch autorizada; ao finalizar, a árvore conserva somente esse dump não rastreado. Entrada recomendada: `HANDOFF.md`.


### CP-040 — retomada auditada e primeiras correções (2026-12-02 07:42:41 BRT)

- **Relógio:** sessão iniciada às 07:22:25 BRT (10:22:25 UTC); limite absoluto 11:22:25 BRT (14:22:25 UTC). Decorridos 20m16s; restam 219m44s. F1 em execução.
- **M4:** 50 dos 147 arquivos semânticos pendentes foram revisados neste intervalo: institutional (10), CMS (10), analytics (8), shared/user (9), veterinary (9) e contratos/paginadores (4). Restam **97**: 7 de risco médio e 90 baixo. O ritmo inclui recuperação de contexto, testes e registro; projeção de M4 ~40m, confiança moderada.
- **Achados:** G-021 corrigiu overflow da paginação de posts; G-022 corrigiu itens de distrito fora do filtro territorial; G-023 corrigiu overflow de `page*size`/`page+1` nos paginadores localizados. Todos têm teste focado aprovado; G-022 ainda aguarda validação PostgreSQL final. Nenhum novo achado aberto nesta rodada; G-011 e pendências já documentadas permanecem.
- **Testes:** `BrandServiceTest,AboutServiceTest,LegalServiceTest,PublicBrandAssetControllerTest` 12/12 (28,25s); CMS público 7/7 (35,32s); `EpidemiologyServiceTest,HumanAnalyticsAuthorizationTest` 32/32 (40,25s); lote de paginadores/serviços 88/88 (44,89s); primeiro acesso/cache/email/outbox 27/27 (30,61s); animal analytics/CEP 17/17 (32,45s). `git diff --check` passou. Sem Verify global nesta sessão.
- **Gates:** herança CP-039: JaCoCo falhou (89,729% linhas; 74,689% branches; 90,541% métodos); Spotless global falhou em 91 arquivos; Checkstyle/PMD aprovados no escopo anterior; ArchUnit 38/38 anterior. Verify integral, PIT, Redis opt-in, OpenAPI e Graphify final seguem pendentes.
- **Graphify/ambiente:** grafo consultado como índice baseline obsoleto em `7929bc9`: 2.805 nós, 9.118 arestas, 122 comunidades, 85% extraídas/15% inferidas. Consultas cobriram institutional, CMS, analytics, shared e veterinary; callers confirmados por código/`rg`. Nix inicializado: 0 vezes.
- **Publicação/projeção:** branch autorizada sincronizada em `3e2d24f` no início; ainda sem novo commit/push. Working tree contém correções, testes e ledgers locais; `dump.rdb` permanece intocado e untracked. Projeção otimizada ~190m restantes (M4 ~40m + gates/fechamento ~150m): **amarela**, PIT e Spotless global ainda sem duração atual medida. Próxima ação: concluir os 7 médios restantes e fechar atomicamente os lotes G-021 a G-023 após checagem de formatação.

### CP-041 — M4 concluído e transição para cobertura (2026-12-02 07:50 BRT)

- **Relógio:** início 07:22:25 BRT; limite absoluto 11:22:25 BRT. Decorridos ~28m; restam ~212m. F1 concluído; inicia F2. Desde CP-040 foram revisados os 97 arquivos restantes, incluindo os sete médios; agora 284/284 arquivos Java de produção atuais possuem registro semântico, 0 pendentes. Os 16 demais registros são históricos/removidos.
- **Revisão:** user: DTOs de entrada/saída, mapper e entidades; veterinary: requests, responses, projections e mappers; root entry point. Revisados validadores, contratos, persistência/lifecycle e callers; políticas contextuais permanecem nos services. A listagem real (`rg --files`) contém 284 caminhos e todos aparecem no inventory sem pendências. O CSV ainda conserva cinco linhas malformadas preexistentes, reservadas para F5; nenhum registro foi reconstruído.
- **Achados:** G-021 a G-024 corrigidos localmente (overflow de paginação; contenção do filtro distrital; paginação em múltiplos recursos; JSON opcional nullable/OpenAPI). Evidências direcionadas registradas em FINDINGS. Teste de mapper municipal 1/1 passou; grupos anteriores do CP-040 conforme CP-040. Sem novo gate global.
- **Gates:** herança CP-039/CP-040 permanece: JaCoCo 89,729% linhas, 74,689% branches, 90,541% métodos (não aprovado); Spotless global reprovado em 91 arquivos; Checkstyle/PMD aprovados apenas no escopo anterior; ArchUnit 38/38 anterior; Verify integral e Redis opt-in, PIT, OpenAPI geração e Graphify final pendentes.
- **Ferramentas/ambiente:** Graphify baseline já usado nesta rodada, sem nova consulta neste intervalo; Nix 0 inicializações. Três lotes de código publicados: `fa02ca6` (filtro district), `8c8dac9` (paginação) e `8fb93d2` (serialização opcional). `dump.rdb` mantido intacto e fora do escopo.
- **Projeção:** F1 fechou em ~28m totais desde retomada. Restam F2 JaCoCo/Spotless/Verify, F3 PIT, F4 Graphify/OpenAPI e F5 reconciliação/publicação, estimados ~150–175m, com incerteza de PIT; **amarelo**, margem ~37–62m. Próxima ação: ordenar gaps CP-039 e cobrir comportamentos de maior valor, sem mexer em thresholds.

### CP-042 — Verify limpo, Redis opt-in e formatação global (2026-12-02 08:02 BRT)

- **Relógio:** início 07:22:25 BRT; limite absoluto 11:22:25 BRT; decorreram 40m03s e restam 199m57s. F2 em execução.
- **Verify/integrações:** execução limpa com JaCoCo unit+integration separados, PostgreSQL Testcontainers, Redis app DB 9 vazio e cache IT DB 14 vazio/isolado. Surefire 360 testes e Failsafe 132, zero falhas/erros/ignorados. `AnalyticsResponseCacheRedisIT` opt-in passou 1/1; DB 14 terminou vazio. Execução levou 5m19s. Verify parou no JaCoCo; Checkstyle, PMD e Spotless do lifecycle não foram alcançados nessa execução.
- **JaCoCo autoritativo do commit `8fb93d2` (código funcional semântico atual):** linhas 4.340/4.836 = **89,744%**; branches 1.449/1.936 = **74,845%**; métodos 1.073/1.185 = **90,549%**. Linhas e branches reprovam; métodos passam. Para denominadores desta execução faltam 13 linhas e 3 branches. Relatório global em `target/site/jacoco`; dados CP-039 preservados em `/tmp/nss-jacoco-cp039-preserved` antes da substituição. Testes recentes deram aumento, mas não cruzaram os gates.
- **Spotless:** o check global inicial apontou 90 arquivos; `spotless:apply` ajustou exatamente 90, sem mudanças de POM, e `spotless:check` global passou (3,276s). Commit de formatação separado `5859834`, push confirmado. Branch checkpoint atual inclui em seguida `6e71d6a` (`test(shared): cover global exception contracts`), também push confirmado; teste focado passou 2/2 e contrato cobre status comuns e ocultação de detalhes internos. O diff deste último commit adiciona apenas teste.
- **PIT:** escopo oficial inspecionado: `analytics.service.*`, testes `analytics.*`, mutação e força mínimas 80%, 2 threads, HTML/XML/CSV, sem alterações de threshold. Execução oficial iniciada, ainda ativa.
- **Inventário/achados:** M4 completo, 284 caminhos atuais reconciliados e 0 pendentes; CSV uniforme com 12 colunas e 16 registros históricos separados, sem duplicatas. G-021…G-024 constam corrigidos localmente e seus lotes funcionais publicados em `fa02ca6`, `8c8dac9` e `8fb93d2`.
- **Graphify/ambiente:** baseline consultado como índice, não regenerado; 0 inicializações Nix nesta etapa. `dump.rdb` continua intocado. Working tree contém apenas atualizações documentais de auditoria e esse dump untracked.
- **Próxima ação/projeção:** fechar PIT, adicionar o mínimo de testes comportamentais para recuperar pelo menos 13 linhas/3 branches, então reexecutar Verify limpo, Checkstyle/PMD e finalizar OpenAPI/Graphify. Estimativa 100–135m; confiança moderada, projeção **amarela** com margem de 65–100m.

### CP-043 — Verify e PIT aprovados; residuais incorporados (2026-12-02 08:21 BRT)

- **Relógio:** início 07:22:25 BRT; limite 11:22:25 BRT; decorreram ~59m21s e restam ~181m. F2 e PIT passaram em `bc7c7a5`; nova execução global será feita após os residuais em `719e404`.
- **M4:** 284/284 arquivos Java atuais registrados e revisados; 0 pendentes, 16 históricos. O inventário corresponde ao filesystem sem ausências ou duplicatas. `INVENTORY.csv` tem 12 colunas em todos os 300 registros; `FINDINGS.csv` tem 15 colunas em todos os 28 registros após correção de S-001/S-002.
- **Verify de `bc7c7a5`:** 364 testes unitários + 132 IT, zero falhas, erros ou skips; `AnalyticsResponseCacheRedisIT` real passou. Duração 5m37s. JaCoCo linhas 4.363/4.833 = **90,275%**, branches 1.465/1.936 = **75,671%**, métodos 1.081/1.185 = **91,224%**; todos aprovados. Checkstyle 0, PMD aprovado, Spotless global aprovado, ArchUnit incluído na suíte e passou. Relatório preservado em `/tmp/nss-jacoco-bc7-preserved`.
- **PIT oficial:** escopo do POM mantido; 92 mutações, 84 eliminadas (**91%**, limiar 80%), 8 sem cobertura, 0 sobreviventes; força de teste 100%, cobertura mutada 209/217 (96%); BUILD SUCCESS em 19,669s. A última execução incluiu as asserts exatas de nomes regionais.
- **Residuais da revisão independente:** `AccessRequestService.pending()` agora deriva a autorização do `SecurityContext`, aceita somente os três papéis administrativos do controller e nega agente antes do repository. Guarda compartilhada com `decide`; `AccessRequestServiceTest` passou 15/15. G-022 agora avança cache analítico de `v2` para `v3`, invalidando respostas Redis anteriores à correção independentemente de `ANALYTICS_CACHE_REVISION`; `AnalyticsResponseCacheTest` passou 5/5. `RULES.md` esclarece que `totalPages`/`hasNext` podem ser derivados mecanicamente pelo mapper e que cálculos de domínio ficam no service.
- **Publicação:** correções residuais em commits `165aeda` (autorização) e `719e404` (cache v3), ambos push confirmados em `feat/national-coverage-validation`. `dump.rdb` segue intocado e untracked.
- **Graphify/ambiente:** índice baseline consultado em buscas focais, truncamento confirmado por escopo largo do grafo antigo; relações atuais conferidas com `rg`/código. Não regenerado ainda; Nix 0 inicializações.
- **Próxima ação/projeção:** executar Verify limpo em `719e404` com Redis DB 12 e IT DB14 vazios; depois fechar Graphify/OpenAPI/G-002/G-011 e reconciliar HANDOFF, VALIDATION, SECURITY e ledgers. Estimativa 65–100m restantes; **verde**, margem ampla no limite.


### CP-044 — reconciliação final de resíduos e gates (2026-12-02 08:34 BRT)

- **Relógio:** início desta sessão 07:22:25 BRT; checkpoint 08:34 BRT; limite absoluto 11:22:25 BRT. Decorreram ~72m e restam ~168m; objetivo amplo originalmente projetado como incompleto por G-002/geração OpenAPI, sem consumir o restante em escopo não autorizado.
- **Pendências independentes:** `AccessRequestService.pending()` agora exige no service um dos papéis administrativos do controller antes do repository; teste `AccessRequestServiceTest` 15/15 confirma negação pré-repository. G-022 invalida respostas Redis preexistentes via namespace v3; teste unitário 5/5 e Redis IT 1/1. `RULES.md` permite ao mapper apenas cálculo mecânico de `totalPages`/`hasNext`.
- **Gates finais no código 719e404:** Verify 5m28s; Surefire 365, Failsafe 132, sem falhas/erros/skips; JaCoCo 4.366/4.836 linhas (90,281%), 1.466/1.936 branches (75,723%), 1.082/1.186 métodos (91,231%); Checkstyle 0, PMD, Spotless global e ArchUnit 38/38 aprovados. AnalyticsResponseCacheRedisIT 1/1 real passou com DB14 isolado. PIT oficial: 84/92 mutantes mortos (91%), 0 sobreviventes, 8 sem cobertura, força 100%, linhas mutadas 209/217 (96%), thresholds/escopo originais. Log Verify `/tmp/nss-verify-final-719e.log`.
- **Graphify:** regenerado incrementalmente no backend apenas, Graphify 0.9.114 `--code-only`, HEAD `9d8515d`: 3.254 nós, 10.857 relações, 158 comunidades, 84% extraídas/16% inferidas; baseline 2.805/9.118/122 e 85%/15%. Aumento descritivo, sem inferir melhoria. Clusterização concluída; labels LLM não disponíveis sem backend configurado.
- **Contratos e segurança:** G-007/G-010/G-012/G-016/G-017 também foram reconciliados pelos testes de publicação/auditoria PostgreSQL, contratos de autenticação, autorização e ArchUnit executados no Verify final. G-011, G-022 e G-021/023/024 reconciliados com o mesmo gate. S-001…S-004 continuam corrigidos; não surgiu vulnerabilidade nova. G-002 segue pendente de testes HTTP de todos os contratos específicos por feature. `pom.xml` não contém gerador OpenAPI; contrato estático v1.7 foi revisado, não foi alegada geração automática.
- **Inventário:** 284/284 arquivos atuais semanticamente revisados; 0 pendentes, 16 históricos removidos; inventário 300 linhas de dados, 12 colunas, sem duplicatas. Nenhuma mudança de escopo PIT ou reabertura M4.
- **Publicação:** código validado em `719e404`; documentos iniciais CP-044 publicados em `384a119`, atualização dos status FINDINGS baseada no log de Verify em `5e9d58860915e0bc72e83aa456ba2b9a49029fb9`; ambos push e recebimento remoto confirmados na branch autorizada. `dump.rdb` permanece untracked e intocado.
- **Projeção/veredito:** quatro resíduos solicitados concluídos; critérios integrais originais ainda incompletos por G-002 e ausência de mecanismo de geração OpenAPI. Registrar como incompleto, sem ampliar escopo.

### CP-045 — achados finais, Verify e grafo publicados (2026-12-02 10:43 BRT)

- **Prazo:** absoluto permanece 11:22:25 BRT; checkpoint concluído antes do limite. Escopo congelado após IND-021…IND-026 e P-19; M4 não foi reaberto.
- **Commits de código publicados e recebidos pelo remoto:** `cf0d99d` IND-025 (epoch PostgreSQL dentro da transação); `a9b4d82` IND-026 (transições exigem revisão pendente e uma linha atualizada); `755f9ec` P-19 (justificativa obrigatória nas retiradas CMS/bulletin e schema); `7215bf5` IND-024 (filtros UTC inclusivos e FTS para posts/boletins); `aa6537e` IND-023 (reclaim atômico de chave após 24 h); `159d1d9` atualização de stub de teste descoberta pelo Verify. Cada SHA foi confirmado via `git ls-remote`.
- **Verify limpo do código `159d1d9`:** 372 Surefire + 142 Failsafe, zero falhas/erros/skips; Redis real opt-in 1/1; PostgreSQL Testcontainers; JaCoCo linhas 4.453/4.935 = 90,233%, branches 1.518/2.004 = 75,749%, métodos 1.102/1.204 = 91,528%; ArchUnit 38/38, Checkstyle 0, PMD e Spotless global passaram. Log `/tmp/nss-verify-final-159d1d9.log`.
- **Achados:** IND-021 e IND-023 também mantêm commits anteriores (`e686235`, `5d11140`, `5634cb7`). IND-022 validado por despacho MVC específico: Analytics `OpenApiGenerationIT`; CMS `CmsPublicationPostgresIT`; Institutional `InstitutionalAboutPostgresIT`; Municipal `MunicipalUploadPostgresIT`. User/Veterinary e precedências foram preservados. `FINDINGS.csv` atualizado.
- **Replay/retenção IND-023:** corpo recomposto é funcionalmente equivalente porque decisão é terminal e os campos DTO não mudam; contrato não exige persistir corpo byte-a-byte. `expires_at` é renovado após 24 h. Nenhum cleaner global foi localizado; linhas expiradas sem reuso permanecem um risco de retenção física, registrado em FINDINGS/SECURITY. Nenhum job de limpeza foi adicionado.
- **IND-024/OpenAPI:** RFC v1.7 descreve busca FTS em conteúdo publicado e a operação já expunha from/to opcionais. Ambos filtram posts e boletins publicados. Calendário UTC, from inclusivo, to inclusivo traduzido para limite superior exclusivo, query+datas, intervalo invertido e contagem/página foram testados. A adaptação de interface permanece separada no commit frontend `7de3eb7`.
- **PIT:** não repetido porque o escopo oficial `analytics.service.*` e testes-alvo não foram alterados; aprovação anterior (92 mutações, 84 mortas, 0 sobreviventes) permanece vigente.
- **Graphify incremental backend-only:** HEAD `159d1d9`, 3.326 nós, 11.129 relações, 146 comunidades, 84%/16%; 26 arquivos reextraídos, 378 reutilizados, nenhum removido. `GRAPH_COMPARISON.md` atualizado.
- **Inventário:** 285 arquivos Java de produção: 284 cobertos por M4 + `PostUnpublishRequest` revisado após M4. 301 registros incluindo históricos; script de consistência aprovado. M4 permanece fechado.
- **Árvore/publicação:** ledgers reconciliados neste lote; commit documental será publicado como checkpoint próprio. `dump.rdb` é o único arquivo untracked preexistente e permanece intocado.
