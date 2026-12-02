# Validação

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
