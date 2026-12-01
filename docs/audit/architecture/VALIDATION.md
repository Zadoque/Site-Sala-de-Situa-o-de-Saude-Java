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
