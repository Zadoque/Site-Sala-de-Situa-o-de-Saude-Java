# Validação

## Estado final desta sessão — CP-045 (2026-12-02 10:43 BRT)

- Código validado e publicado: `159d1d9d5fb4649c91912b4ef3c3781a26509a3a`. `./mvnw -B clean verify -Dnss.database.root=../NSS-database` passou em 5m15s; Surefire 372 e Failsafe 142, zero falhas/erros/skips. Log `/tmp/nss-verify-final-159d1d9.log`.
- JaCoCo: linhas 4.453/4.935 = **90,233%**; branches 1.518/2.004 = **75,749%**; métodos 1.102/1.204 = **91,528%**. Todos os thresholds passaram. `AnalyticsResponseCacheRedisIT` opt-in 1/1; `LayeredArchitectureTest` 38/38; Checkstyle 0; PMD e Spotless global passaram.
- Testes-alvo da rodada: `BulletinPublicationPostgresIT` 11/11; `PublicAccessRequestPostgresIT` 11/11; `PublicSearchPostgresIT` 2/2; `CmsPublicationPostgresIT` 2/2; `InstitutionalAboutPostgresIT` 4/4; `MunicipalUploadPostgresIT` 5/5; `OpenApiGenerationIT` 2/2.
- OpenAPI: P-19 exige `reason` + `version` nas duas rotas de retirada; teste compara schemas gerados pelo Springdoc com o contrato v1.7 e verifica os headers `Idempotency-Key` de decisão/retirada de boletins. Sem plugin de geração OpenAPI no POM; não foi alegada geração de artefato versionado.
- PIT: não repetido. Escopo oficial `analytics.service.*` e testes-alvo não foram tocados; último PIT aprovado segue documentado em CP-044.
- Graphify incremental somente no backend, versão 0.9.114, no mesmo hash: 3.326 nós, 11.129 relações, 146 comunidades, 84% extraídas/16% inferidas/0% ambíguas. 26 arquivos de código reextraídos, 378 reutilizados, 0 removidos.
- Um primeiro Verify desta rodada foi interrompido por stub antigo em `PublicPostServiceTest`; o stub foi atualizado e o Verify limpo acima passou no hash publicado posterior. Nenhum gate foi flexibilizado.
- Inventário: 284 arquivos M4 continuam fechados; uma DTO `PostUnpublishRequest` criada após M4 foi revisada e adicionada, total atual de 285 arquivos Java e 301 linhas de inventário incluindo históricos.

## Estado final desta sessão — CP-044 (2026-12-02 08:34 BRT)

- Código validado: `719e404`; docs posteriores em `9d8515d` não alteram código. Verify completo em 5m28s: Surefire 365, Failsafe 132, zero falhas/erros/skips. `AnalyticsResponseCacheRedisIT` opt-in passou 1/1 com DB14 isolado e vazio ao término. Log: `/tmp/nss-verify-final-719e.log`.
- JaCoCo: linhas 4.366/4.836 = 90,281%; branches 1.466/1.936 = 75,723%; métodos 1.082/1.186 = 91,231%; todos os thresholds passaram. Checkstyle: 0 violações; PMD passou; Spotless global passou; ArchUnit 38/38 passou.
- PIT oficial do POM: 92 mutações, 84 mortas (91%), 8 sem cobertura, 0 sobreviventes; força de teste 100%, cobertura mutada 209/217 (96%). Thresholds e escopo não foram alterados.
- Verify final executado após autorização `pending()` e namespace Redis v3, então as correções residuais estão cobertas pela suíte; testes focados também passaram: `AccessRequestServiceTest` 15/15 e `AnalyticsResponseCacheTest` 5/5.
- OpenAPI: não há plugin/dependência de geração no `pom.xml`; não foi alegada geração automática. Contrato estático v1.7 foi revisado para os campos opcionais G-024; rotas e DTOs foram reconciliados por inspeção. G-002 ainda carece de testes contratuais específicos para todos os handlers de feature.
- Graphify final em `9d8515d`, backend-only: 3.254 nós, 10.857 relações, 158 comunidades, 84% extraídas/16% inferidas. Comparação descritiva em `GRAPH_COMPARISON.md`; labels LLM permaneceram placeholders sem backend configurado.

## Baseline anterior à refatoração

- `./mvnw -B test`: passou, 263 testes, 0 falhas/erros/skips.
- Primeira `./mvnw -B verify` sem variáveis de ambiente obrigatórias: falhou. Failsafe registrou 114 testes (6 falhas, 44 erros, 1 skip); causas incluíram `NSS_OUTBOX_PAYLOAD_SECRET` ausente e Redis indisponível em `localhost:6379`. JaCoCo: linhas 86%, branches 71%, métodos 86%, abaixo dos limites 90%/75%/88%. Essa execução não é baseline funcional válida para integrações.
- Segunda execução de `verify` passou em Surefire/Failsafe (263 unitários; 114 integrações, 1 skip) com Redis descartável em `localhost:16380` e PostgreSQL Testcontainers. JaCoCo bloqueou `verify`: linhas 86%, branches 71%, métodos 86%, abaixo dos limites; limites não foram reduzidos.

## Pós-refatoração

- `JwtAuthenticationFilterTest,RequestIdFilterTest,JwtServiceTest,SecurityConfigTest`: 15 testes passaram após mover configuração/filtros globais para `shared`.
- `RefreshSessionRedisIT,JwtAuthenticationIntegrationIT,AuthenticationFlowPostgresIT,JwtAuthorizationRevocationPostgresIT,AdminUserControllerPersistenceIT,AuthControllerContractIT,AuthRateLimitContractIT`: Failsafe passou com 43 testes, 0 falhas/erros/skips. Redis em `localhost:16380`; Postgres descartável via Testcontainers; `SPRING_PROFILES_ACTIVE=test` e segredos temporários.
- `./mvnw -B verify` completo pós-refatoração ainda pendente. Não reduza limites de qualidade ou mutation testing.

## Checkpoint arquitetural (lote atual)

- Compilação Maven compilou 284 fontes de produção e 85 fontes de teste.
- `AuditQueryServiceTest`, `CmsPostServiceTest`, `AnalyticsMapperTest`, `EpidemiologyControllerTest`, `AboutServiceTest`: **18 testes passaram, 0 falhas/erros/skips**.
- `LayeredArchitectureTest`: 25 casos executados; **24 passaram e 1 falhou** pela regra recém-adicionada `services_must_not_depend_on_http_types`. A falha agrupou 83 dependências em 11 classes de service envolvendo `ResponseStatusException`/`HttpStatus`, `MultipartFile` e contexto servlet. Registrada como G-010; não é aprovação arquitetural e a correção segue pendente.
- Não executados neste checkpoint: Maven Verify, PIT, cobertura pós-refatoração, integração completa G-004/G-009 e contratos de todos os novos exception handlers. A cobertura baseline continua 86/71/86 e não foi reavaliada neste lote.

## Pós-checkpoint: G-010 e autorização analítica

- G-010: 82 testes unitários direcionados passaram; `LayeredArchitectureTest` passou 25/25 após restringir a regra de shared às packages de feature. As dependências HTTP/Servlet foram removidas dos services tocados. Integrações PostgreSQL de auditoria/publicação ainda pendem.
- Lote IND-001/002 atual: `./mvnw -B -DskipITs -Dtest=HumanAnalyticsAuthorizationTest,EpidemiologyControllerTest,EpidemiologyServiceTest,AnimalEpidemiologyServiceTest test` passou com **30 testes, 0 falhas/erros/skips**.
- O lote moveu autorização contextual para anotações de método nos services antes de consulta/cache e aplicou filtros UF/região em todas as consultas geográficas. Os testes unitários validam política e contratos existentes, mas ainda não acionam a chamada via proxy Spring Method Security nem provam contenção com PostgreSQL real. Esses são os próximos testes direcionados; não foram executados testes amplos nesta revisão.
- Não executados nesta revisão: Maven Verify, PIT, nova extração JaCoCo, testes de integração ou Graphify. Nenhum limite foi alterado.

### Analytics/model consolidation and repository placement (2026-12-01)

- `./mvnw -B -DskipITs -Dtest=EpidemiologyServiceTest,EpidemiologyControllerTest,HumanAnalyticsAuthorizationTest,EpidemiologyFilterRequestTest,AnalyticsMapperTest,AnalyticsResponseCacheTest,AnimalEpidemiologyServiceTest,CsvCellEncoderTest,LayeredArchitectureTest,IdentityAuthorizationControllerTest,IdentityAuthorizationServiceTest,GlobalExceptionHandlerTest test`: **95 passed**.
- `./mvnw -B -Dit.test=EpidemiologyControllerIntegrationIT,EpidemiologyRepositoryPostgresIT test-compile failsafe:integration-test failsafe:verify`: **8 passed** (5 H2 method-security/service ITs, 3 PostgreSQL query/filter ITs).
- Follow-up after moving `TerritoryCatalog` to `analytics/repository`: `TerritoryCatalogTest`, `EpidemiologyServiceTest`, `EpidemiologyRepositoryTest`, and `LayeredArchitectureTest` **53 passed**; repository annotation and package rule pass without a new abstraction.
- Inventory verifier: **290 unique rows / 286 production files**, including 4 removed baseline files documented. `git diff --check` passed after normalizing INVENTORY.csv line endings.
- Not run: full Maven Verify, PIT, JaCoCo gate, Redis-backed IT suite, or final Graphify; these remain later gates.


### Metadata response and G-009 Redis follow-up (2026-12-01)

- `./mvnw -B -DskipITs -Dtest=EpidemiologyServiceTest,EpidemiologyControllerTest,AnalyticsMapperTest,MetadataResponseTest,LayeredArchitectureTest test`: **50 passed**. Includes JSON shape/defaults for `MetadataResponse`, service-level fingerprint/scope assertions and ArchUnit.
- `./mvnw -B -Dit.test=AuthRateLimiterRedisIT test-compile failsafe:integration-test failsafe:verify`: **2 passed** with temporary Redis 8.10.3 launched using `nix-shell -p redis`; the same command without Redis previously errored at connection setup (`localhost:6379`), not an assertion/code failure. Redis process and generated `dump.rdb` were removed after the run.
- Checked-in OpenAPI endpoint still references its existing `PublicationMetadata` component; runtime controller return type remains `MetadataResponse`. No generated OpenAPI diff was run.


### Response DTO extraction and mapper boundary (2026-12-01)

- `./mvnw -B -DskipITs -Dtest=EpidemiologyServiceTest,EpidemiologyControllerTest,AnalyticsMapperTest,AnalyticsResponseCacheTest,MetadataResponseTest,LayeredArchitectureTest test`: **56 passed**. This includes cache legacy JSON, output mapping, coverage values, unmapped neighborhood display name, and the ArchUnit guard against repository dependencies/nested response DTOs.
- `SPRING_DATA_REDIS_URL=redis://localhost:6379 NSS_RUN_REAL_REDIS_TESTS=true ./mvnw -B -Dit.test=AnalyticsResponseCacheRedisIT test-compile failsafe:integration-test failsafe:verify`: **1 passed**. The first invocation skipped because its opt-in `NSS_RUN_REAL_REDIS_TESTS=true` was omitted; rerun enabled the integration.
- No Maven Verify, PIT, JaCoCo gate, or OpenAPI regeneration run in this lot.


### Audit contextual authorization (2026-12-01)

- `./mvnw -B -DskipITs -Dtest=AuditQueryServiceTest,AuditWriteServiceTest,LayeredArchitectureTest test`: **34 passed**. Includes explicit CHEFE_GERAL third-party access and ADMIN denial; role check occurs before user-id lookup and event query.
- No integration with PostgreSQL for audit was rerun in this lot; service unit coverage verifies authorization branch and repository calls.

### M1 institutional publication boundary (2026-12-02)

- `./mvnw -B -DskipITs -Dtest=AboutServiceTest,LegalServiceTest test`: **9 passed**.
- With test-only `JWT_SECRET` and `NSS_OUTBOX_PAYLOAD_SECRET`, `./mvnw -B -Dit.test=InstitutionalAboutPostgresIT test-compile failsafe:integration-test failsafe:verify`: **4 passed** using PostgreSQL Testcontainers. Direct service calls as `ROLE_USER` were denied before database mutation; existing authorized publication/versioning flows still passed.
- Not a global validation gate; Maven Verify, JaCoCo, PIT and full RBAC/grants remain pending.

### M1 — identidade, papéis e grants (2026-12-02)

- `./mvnw -B -DskipITs -Dtest=IdentityAuthorizationServiceTest,IdentityAuthorizationControllerTest test`: **24 passed** (23 service + 1 controller).
- Com segredos efêmeros de teste em `JWT_SECRET` e `NSS_OUTBOX_PAYLOAD_SECRET`, `./mvnw -B -Dit.test=IdentityAuthorizationPostgresIT,JwtAuthorizationRevocationPostgresIT test-compile failsafe:integration-test failsafe:verify`: **5 passed** (4 + 1), PostgreSQL via Testcontainers.
- `./mvnw -B -DskipITs -Dtest=LayeredArchitectureTest,IdentityAuthorizationServiceTest,IdentityAuthorizationControllerTest,AboutServiceTest,LegalServiceTest test`: **63 passed** (30 ArchUnit + 23 identity service + 1 controller + 9 institutional service; suítes repetidas no comando, total 63 casos distintos).
- Os testes cobrem ator sem autoridade, ator sem autenticação, múltiplos papéis, escopo de agente, identidade do ator derivada do contexto e reautorização antes do replay de idempotência. ArchUnit 30/30 passou. Maven Verify, JaCoCo, PIT, G-013 completo e G-017 permanecem pendentes.
- Revisão QA identificou possível limpeza do `SecurityContext` pelo MockMvc antes de chamadas diretas; IT agora autentica explicitamente antes de cada mutação. `JwtAuthorizationRevocationPostgresIT`: **1 passed** com Redis já ativo via `SPRING_DATA_REDIS_URL=redis://localhost:16380`; execução inicialmente falhou porque o teste usou o default localhost:6379, causa ambiental confirmada no relatório Failsafe.

### G-013 — precedência de papéis/grants de mapas

- Fonte normativa lida: RFC NSS v1.5, P-03 (`nss-deployment/RFC_NSS_v1_5_Pacote_Desenvolvimento/RFC_NSS_v1_5_consolidado.md`); os artefatos v1.7 disponíveis e o código divergiam em `ADMINISTRADOR` para consultas geográficas.
- `./mvnw -B -DskipITs -Dtest=HumanAnalyticsAuthorizationTest test`: **9 passed**, cobrindo todos os papéis amplos e um conjunto de múltiplos papéis.
- `./mvnw -B -Dit.test=EpidemiologyControllerIntegrationIT test-compile failsafe:integration-test failsafe:verify`: **6 passed**, incluindo `ADMINISTRADOR + ESCRITOR`, usuário comum sem grant e consulta com permissão explícita.
- O impacto foi confirmado: antes da alteração, seis expressões `@PreAuthorize` de `EpidemiologyController` omitiam `ADMINISTRADOR` apesar da concessão automática prevista em P-03 e da política ampla do service. Corrigidas as seis e alinhadas descrições OpenAPI de região/estado. A matriz completa de todas as features/rotas e G-017 permanecem pendentes.

### G-017 — deny-by-default em rotas

- Varredura de fonte: 83 mappings em 28 REST controllers. Todos os handlers têm política de método ou herdam política restritiva de classe; exceções públicas e de sessão estão declaradas explicitamente.
- `./mvnw -B -DskipITs -Dtest=LayeredArchitectureTest test`: **32 passaram**; incluiu regras de localização, presença de política e política de classe restritiva.
- `./mvnw -B -Dit.test=AuthControllerContractIT,PublicAccessRequestControllerIT,AdminUserAuthorizationIT,EpidemiologyControllerIntegrationIT test-compile failsafe:integration-test failsafe:verify`: repetição final **31 passaram, 0 falhas**.
- A primeira execução dos ITs teve 5 falhas relacionadas a `/api/v1/auth/csrf`: o endpoint estava liberado no filtro, mas herdava `denyAll()` da classe. Foi adicionada regra `permitAll()` ao método; a repetição passou.

### M3 — organização de fronteiras e busca pública

- Movidos `AuditEventRecorder` para `audit.service`, `PublicBulletinQuery` para `bulletin.service` e `CsvCellEncoder` para `shared.service`; callers e teste do encoder foram atualizados. O contrato interfeature do audit continua interface-only; regra ArchUnit agora permite as duas interfaces pelo nome de tipo, não o pacote service inteiro.
- A orquestração de `PublicSearchController` foi movida para `PublicSearchService`; seleção de `all/posts/bulletins`, normalização de `type`, filtros e paginação mantidos. Quatro unitários verificam composição, fontes não consultadas e type inválido.
- `./mvnw -B -DskipITs -Dtest=PublicSearchServiceTest,CmsPostServiceTest,PublicBulletinServiceTest,CsvCellEncoderTest,EpidemiologyServiceTest,AnimalEpidemiologyServiceTest,LayeredArchitectureTest test`: **70 passaram**.
- Com chaves JWT/outbox Base64 aleatórias de 64 bytes geradas temporariamente por `secrets` da biblioteca padrão Python, `./mvnw -B -Dit.test=PublicSearchPostgresIT test-compile failsafe:integration-test failsafe:verify`: **1 teste de integração passou** (5 requisições/assertivas de contrato no mesmo teste). Tentativas sem segredo falharam antes do contexto Spring; não representam falha funcional.

### Correção restrita S-003 e IND-012 (2026-12-02)

- `./mvnw -Dtest=EpidemiologyRepositoryPostgresIT,EpidemiologyServiceTest,IdentityAuthorizationServiceTest,IdentityAuthorizationControllerTest test` — BUILD SUCCESS, 45 testes, zero falhas/erros (1m13s). Inclui PostgreSQL 16 multi-território (3/3), service analytics (16/16), service identity (24/24) e contrato unitário do controller (1/1).
- O teste PostgreSQL adicionou fatos/publicações em municípios de SP e MG além do RJ e comprovou distrito, aggregate, total notificadora, UF/região e metadata filtrados.
- `IdentityAuthorizationPostgresIT` e `JwtAuthorizationRevocationPostgresIT`: execução em andamento, necessária pelos chamadores diretos afetados.

### Fechamento dos ITs de IND-012 (2026-12-02)

- No conjunto direcionado, os 51 casos de `IdentityAuthorizationServiceTest`, `IdentityAuthorizationControllerTest`, `EpidemiologyRepositoryPostgresIT`, `AnalyticsResponseCacheTest`, `EpidemiologyServiceTest` e `JwtAuthorizationRevocationPostgresIT` passaram. A execução agrupada também tentou `IdentityAuthorizationPostgresIT`, inicialmente com fixture incompleto; após correção pontual, `./mvnw -Dtest=IdentityAuthorizationPostgresIT test` passou 4/4 (1m27s).
- A integração validou que prova inválida mantém o contrato `403 STEP_UP_REQUIRED`; as mutações diretas de papel passaram com prova válida e sessão ativa. A precedência de `UserExceptionHandler` sobre o catch-all global preserva os erros específicos da feature quando a exceção vem do caso de uso transacional.
- Setup final local: `.env.local.test`, segredo JWT Base64 temporário e `SPRING_DATA_REDIS_URL`/`AUTH_RATE_LIMIT_REDIS_URL=redis://localhost:16380`; os valores foram apenas variáveis do processo. Não houve reinício ou limpeza do Redis existente.

### M4 — concorrência entre coleta e referência de mídia

- `./mvnw -Dtest=CmsAssetRepositoryPostgresIT test` — BUILD SUCCESS, PostgreSQL 16, 1/1 (20,9s). O teste confirma via `pg_stat_activity` que a inserção concorrente aguarda o lock do órfão; após commit da coleta, a FK rejeita a referência e arquivo/linha não existem.

### M4 — revogação de grant por agente no escopo da clínica

- `./mvnw -Dtest=IdentityAuthorizationServiceTest,IdentityAuthorizationPostgresIT test` — BUILD SUCCESS, 31/31 (1m03s): 26 unitários e 5 testes PostgreSQL. Valida chamada direta de caso de uso do agente e persistência da revogação em clínica compartilhada, mantendo outras restrições de escopo.


## Checkpoint CP-018 (2026-12-02 02:53 BRT)

- `CmsPublicationPostgresIT`: **2/2 passou**. Confirma o registro PostgreSQL de `AUTHORIZATION_DENIED` com `actor_user_id`, `role_snapshot` e recurso HTTP, além dos fluxos CMS e concorrência publicados.
- O fixture de autorização negativa foi alinhado ao principal usado em produção (`VersionedUserDetails`) e ao papel `AccountType.ADMIN`; antes simulava `ROLE_ADMIN` num usuário `USER` genérico, incompatível com o snapshot esperado. Nenhum código de produção foi alterado neste checkpoint.
- G-004/IND-015 fica validado; M4 segue nas demais features. Não foram repetidos testes unitários/ArchUnit já registrados.


## Checkpoint CP-019 (2026-12-02 03:03 BRT)

- `VeterinaryNotificationServiceTest` **12/12** e `VeterinaryNotificationPostgresIT` **4/4** passaram juntos (**16/16**). A integração confirma 403 sem replay de correção concluída depois da revogação do vínculo clínico.
- O principal agora vem do `SecurityContext` no caso de uso; a role administrativa/delegada governa o acesso amplo, e controller não fornece flag de escopo. Endpoints/headers permanecem iguais.
- Dois testes diretos de epidemiologia animal receberam autenticação de teste explícita exigida pela política `AnimalAnalyticsAuthorization`; essa falha de fixture foi encontrada ao rodar a integração completa e todos os casos da classe passaram na execução final.

## Checkpoint CP-020 (2026-12-02 03:22 BRT)

- `ClinicInvitationPostgresIT` **7/7** passou em PostgreSQL Testcontainers: representante lista apenas clínica com vínculo ativo e não lê clínica alheia; uma chamada direta ao caso de uso sem role administrativa é negada antes de atribuir membership; convites, aceite e status permanecem aprovados.
- Após a última edição pequena de escopo amplo para `AGENTE_EPIDEMIOLOGICO`, `./mvnw -q -DskipTests compile` passou. A integração foi executada antes dessa alteração somente no ramo de leitura de representantes; a política do agente segue o padrão já existente de `VeterinaryNotificationService` e foi compilada, mas não teve caso PostgreSQL separado neste checkpoint.
- `git diff --check` passou. `spotless:apply` formatou os arquivos do lote; `spotless:check` global falhou por violações em 94 arquivos fora do diff original. Esses arquivos não foram retocados para evitar alterações de formatação não relacionadas.
- **Não repetidos:** AccessRequest (5 unitários + 8 PostgreSQL), Bulletin (4 unitários + 6 PostgreSQL), serviços veterinários (12 unitários + 4 PostgreSQL) e gates anteriormente concluídos, conforme checkpoints anteriores.

## Checkpoint CP-021 (2026-12-02 03:32 BRT)

- `CmsPostServiceTest` **9/9** passou após adicionar exigência de papel no caso de uso. Inclui negação de `review()` a escritor sem consulta ao repository e regra de correção de publicação apenas para `ESCRITOR_CHEFE`.
- `CmsPublicationPostgresIT` **2/2** passou em PostgreSQL após fornecer `JWT_SECRET` Base64 de teste e `NSS_OUTBOX_PAYLOAD_SECRET`; verificou conteúdo público/despublicação e evento de auditoria. A primeira tentativa falhou na carga do contexto apenas porque faltou a variável de outbox; não foi contada.
- `CmsPostController` conserva as autorizações `@PreAuthorize`; signatures internas deixam de receber `principal` e `chief`. Mapeamento e rotas não mudaram. Graphify e `rg` confirmaram controller + testes como callers e não há outros callers de produção.
- Não reexecutados testes de S-003, AccessRequest, Bulletin nem outros gates anteriormente concluídos. G-011 continua parcial por itens residuais registrados no ledger.

## Checkpoint CP-022 (2026-12-02 03:33 BRT)

- Revisão semântica estática agrupou `AboutService`/`LegalService` com controllers e os testes existentes. Não foram executados testes nesta unidade: `AboutServiceTest`, `LegalServiceTest` e `InstitutionalAboutPostgresIT` 4/4 já tinham resultado aprovado registrado anteriormente.
- A cobertura anterior inclui invocações diretas dos services com `ROLE_USER`, verificando AccessDenied antes de inserir revisões; os fluxos de publicação autorizada, controle de versão e epoch também foram cobertos.
- Sem mudança de código e sem alteração de critérios ou reabertura de achados encerrados.

## Checkpoint CP-023 (2026-12-02 03:35 BRT)

- `MunicipalUploadService` e dependências relacionadas revisados estaticamente; nenhum teste foi executado neste checkpoint. Evidência existente reaproveitada: `MunicipalUploadServiceTest`, `MunicipalUploadPostgresIT` 5/5 e ArchUnit aprovados em execução anterior. A cobertura existente inclui escopo antes de replay, quota, deduplicação, quarentena, limpeza de arquivo após erro de persistência e contenção de leitura.
- Limitação residual: não foi injetada falha exclusiva do commit JDBC depois da movimentação atômica do arquivo. Nenhum gate foi classificado como aprovado por essa leitura estática.

## Checkpoint CP-024 (2026-12-02 03:44 BRT)

- `CmsAssetServiceTest` **3/3**, `CmsAssetReferenceServiceTest` **3/3** e `CmsAssetReferenceControllerTest` **1/1** passaram (**7/7**) após mover exigência de papel e identidade de executor para os casos de uso.
- Os testes unitários cobrem upload sem role negado antes de buscar/gravar owner, writer sem ownership incapaz de anexar a draft alheio e chief autorizado a anexar. Controllers deixam de enviar principal ou boolean `chief` ao service; rotas, DTOs e `@PreAuthorize` são mantidos.
- Não foi executado novo IT PostgreSQL para o upload neste lote; `CmsAssetRepositoryPostgresIT` de S-004 e seus cenários concorrentes ficam como evidência anterior e não foram reabertos.

## Checkpoint CP-031 (2026-12-02 04:43 BRT)

- `AccessRequestServiceTest` **6/6** (8,13 s) e `PublicAccessRequestPostgresIT` **8/8** (37,81 s) passaram. O caso direto verifica `AuthRateLimiter` antes de qualquer consulta; o contrato HTTP continua retornando 202 no reenvio.
- A limitação de reenvio saiu do controller e é aplicada no caso de uso, incluindo chamadas internas. O relatório Surefire confirmou a execução com PostgreSQL Testcontainers. O fork do Surefire demorou o timeout de shutdown de 30 s em hooks de Spring/Ryuk; resultados dos testes foram aprovados e não houve nova execução apenas para repetir a limpeza.

## Checkpoint CP-032 (2026-12-02 04:52 BRT)

- `BulletinPublicationPostgresIT` **7/7** passou em PostgreSQL (Surefire, classe explicitamente selecionada; tempo dos testes 36,954 s). A regressão grava `batch_id` com aspas e confirma round-trip correto em `snapshot_json` jsonb. Primeira execução falhou no caso novo como esperado, reproduzindo a interpolação JSON inválida; após aplicar escaping a todos os campos textuais, a execução completa passou.
- Nenhum gate global foi repetido. Testes focados de user/analytics/veterinary anteriores foram reaproveitados conforme CP-031; não houve dump de shutdown novo nesta execução.

## CP-039 — resultado limpo para transferência (2026-12-02)

- **Execução:** `./mvnw -B verify -Dnss.database.root=../NSS-database`, com chave `JWT_SECRET` Base64 efêmera que decodifica para 64 bytes, `NSS_OUTBOX_PAYLOAD_SECRET` de teste e `SPRING_DATA_REDIS_URL`/`AUTH_RATE_LIMIT_REDIS_URL` no Redis local `localhost:16380`, DB 8 vazio antes do teste. PostgreSQL veio de Testcontainers/Docker. 357 testes unitários passaram; Failsafe: 132 concluídos, 0 falhas/erros, 1 skip (`AnalyticsResponseCacheRedisIT`, protegido por `NSS_RUN_REAL_REDIS_TESTS=true`).
- **JaCoCo:** execução de `.exec` removidos após detectar arquivo truncado: 4.333/4.829 linhas (89,729%), 1.443/1.932 branches (74,689%) e 1.072/1.184 métodos (90,541%). Gate requer 90%/75%/88%; linhas precisam +14 cobertas e branches +6. Detalhamento por método em `COVERAGE_GAPS_CP039.csv`; relatório XML em `target/site/jacoco/jacoco.xml`. O Build falhou somente em `jacoco-check`; Spotless/Checkstyle/PMD não foram alcançados nesta execução.
- **Comparação CP-038:** aprovação anterior em 4.348/4.825 linhas, 1.449/1.932 branches e 1.075/1.184 métodos, com as mesmas 304 classes e a mesma execução reportada (357 unitários + 132 IT, 1 skip). `7ad6c48` entrou entre as verificações; ver comparação e limites de atribuição no CP-039 em `PROGRESS.md`. Artefatos `.exec`/XML anteriores não existem para comparação por classe.
- **Gates correlatos:** ArchUnit (`LayeredArchitectureTest`) 38/38 na execução limpa. Checkstyle 0 e PMD aprovado no grupo focado de 66 testes (`/tmp/nss-quality-cp038b.log`). Spotless nos 9 arquivos tocados passou; última verificação global CP-038 acusou 91 arquivos, enquanto CP-039 parou antes desse gate. PIT não executado; Graphify final pendente; baseline Graphify segue preservado.
- **Falhas ambientais diagnosticadas:** chave JWT de tamanho insuficiente causa `WeakKeyException` durante criação do Spring context; Base64 deve decodificar para ≥32 bytes. A interrupção desse primeiro run deixou JaCoCo `.exec` inválido (`Unknown block type 70`); apagar somente outputs JaCoCo e rodar novamente corrigiu o formato. Não somar XMLs antigos da pasta Surefire como uma execução; logs atuais reportam 357. Redis DB8 foi consumido; verificar DB vazio e usar outro DB na próxima execução. Não registrar segredos.
- **Comandos focados aprovados:** `git diff --check`; teste/grupo de qualidade para `MunicipalUploadSafetyTest,HumanAnalyticsAuthorizationTest,GlobalExceptionHandlerTest,JwtServiceTest,AccessRequestServiceTest` (66/66) com `checkstyle:check` e `pmd:check`; `LayeredArchitectureTest` 38/38 dentro do Verify. Arquivo completo de relatório limpo: `/tmp/nss-verify-cp039-clean.log`.
