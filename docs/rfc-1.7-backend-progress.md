# RFC 1.7 — progresso do backend

## Evidências executadas

- `./mvnw -q test`: aprovado.
- `./mvnw -q spotless:apply compile test-compile pmd:check checkstyle:check`: aprovado.
- `IdentityAuthorizationPostgresIT` com PostgreSQL Testcontainer: aprovado, incluindo proteção da última conta `CHEFE_GERAL`.
- `VeterinaryNotificationPostgresIT` com PostgreSQL Testcontainer: aprovado, incluindo metadata publicada.
- `AnimalEpidemiologyServiceTest` unitário: aprovado.
- `nss-pipeline/tests/test_veterinary_clinical_gold.py`: 4 testes aprovados usando o Python do flake com `LD_LIBRARY_PATH` local.
- `NSS-database/tests/schema-smoke.sh` com imagem `nss-database:animal-metadata-v0004`: aprovado, incluindo upgrade para analytics `0004` e grants.
- `docker compose config --quiet`: aprovado no deployment e na pipeline.
- Execução inicial de `./mvnw clean verify` com Redis/PostgreSQL/Mailpit: testes passaram; o build falhou no gate JaCoCo. As medições detalhadas mais recentes estão registradas abaixo.
- A Gold clínica agora grava `pipeline_metadata_current/history` na mesma transação dos fatos.
- O graphify foi consultado para impacto, mas o `graphify-out` está defasado em relação ao código atual; seus nós não são evidência de estado final.
- O access token passou a ter padrão RFC de 15 minutos (`900000` ms), inclusive no Compose.
- Mutação de papéis sensíveis mantém `X-Step-Up-Proof`; grants seguem o contrato OpenAPI v1.6, que exige idempotência mas não esse header.
- A resposta clínica agora usa fingerprint e `published_at` do `pipeline_metadata_current`; o service não consulta mais a tabela de fatos para identificar a publicação vigente.
- `AnimalMetadataRepository` passou a usar explicitamente o datasource analítico, e deixou de ser instanciado manualmente pelo service.
- Step-up inválido ou expirado agora retorna `403 STEP_UP_REQUIRED` em erro estruturado, com teste PostgreSQL cobrindo o contrato.
- O alias legado `/api/v1/auth/me` foi removido; callers e testes usam exclusivamente `/api/v1/users/me`, conforme o contrato oficial.
- Os TTLs de identidade foram separados: primeiro acesso em 72h e reset de senha em 1h, conforme RFC; `FirstAccessServiceTest` (14 testes) passou.
- Reset administrativo de senha agora exige step-up; testes unitário, WebMvc e integração H2 passaram.
- O token secreto de acompanhamento de solicitação agora recebe os 30 dias de validade no momento da decisão, não no envio; testes de service e controller passaram.

## Entregas verificadas

- Organização por feature com `dto/request`, `dto/response` e `dto/mapper`.
- Controllers sem acesso direto a repositories/JDBC.
- Respostas HTTP explícitas nos endpoints migrados; erros de solicitação duplicada e solicitação inexistente não usam mais `Map` genérico.
- Autorização de mapas humanos/animais com grants independentes e papéis amplos da RFC.
- Proteção transacional do último `CHEFE_GERAL`, com erro `409 LAST_CHIEF_PROTECTED`.
- API animal em granularidade municipal; a rota de bairros não é publicada.

## Limitações ainda abertas

- A metadata `VET_WEB_VERIFIED` continua `UNAVAILABLE` até existir publicação materializada dessa fonte; não é calculada por scan de fatos.
- A publicação clínica exige snapshot de metadata; fixtures de integração agora o inserem explicitamente antes de consultar o endpoint.
- O fixture `AuthenticationFlowPostgresIT` limpa o DB Redis antes de cada caso para evitar colisões de IDs entre bancos Testcontainers; a suíte passou com Redis no DB 15.
- O gate JaCoCo ainda precisa de cobertura adicional em controllers/services recém-adicionados; os limites não foram reduzidos nem mascarados por exclusões amplas.
- Autorização de identidade: SQL, gravações, bloqueios, idempotência e projections foram movidos de `IdentityAuthorizationService` para `IdentityAuthorizationRepository`; teste de controller e `IdentityAuthorizationPostgresIT` passaram após a extração, mantendo a proteção do último Chefe Geral.
- CMS: nenhum service acessa JDBC diretamente. Persistência de posts, uploads, assets públicos, referências e coleta de órfãos está em repositories; serviços preservam validação, regras de publicação e segurança do filesystem. Testes CMS focados passaram, incluindo rejeição de traversal e entrega de arquivo dentro da raiz configurada.
- Autorização territorial compartilhada: `GrantScopeAuthorization` consulta grants pelo `GrantScopeRepository`; a regra de correspondência territorial permanece no service. `GrantScopeAuthorizationTest` passou após a extração.
- Componentes compartilhados: cache epochs, templates de email, grants territoriais e outbox agora usam repositories. `OutboxWorkerPostgresIT` passou (7/7), exercitando retry, envio e falha permanente no PostgreSQL; testes unitários relacionados passaram. ArchUnit, PMD, Checkstyle e diff check também passaram após as extrações.
- Identidade — solicitações de acesso: `AccessRequestService` não acessa JDBC diretamente. `AccessRequestRepository` concentra submissão, política de limite, tracking, paginação, verificação, reenvio, decisão administrativa, tokens, grants de papel, outbox, auditoria e idempotência. `PublicAccessRequestPostgresIT` cobre rejeição e aprovação com vínculo do usuário/papel, `assigned_by`, idempotência, auditoria e outbox (7/7).
- Uploads municipais: persistência e consultas foram movidas de `MunicipalUploadService` para `MunicipalUploadRepository`; o service mantém validação, acesso aos arquivos e fluxo transacional. `MunicipalUploadPostgresIT` passou (2/2), além de `MunicipalUploadSafetyTest` e ArchUnit. PMD apontou inicialmente parâmetro de mapper não usado; foi suprimido localmente no mapper RowMapper requerido pelo Spring, e PMD/Checkstyle/diff check passaram depois.
- Veterinária: cache de CEP, agregações animal (live e clínica), clínicas e notificações agora passam por repositories; nenhum service veterinário contém JDBC inline. `VeterinaryNotificationPostgresIT` passou (4/4), `ClinicInvitationPostgresIT` (5/5), testes unitários de CEP, epidemiologia e envio de notificação passaram; ArchUnit, PMD, Checkstyle e diff check passaram. A integração cobre submissão idempotente, escopo, correção/retificação e metadata publicada.
- Aprovação de solicitações de acesso: `PublicAccessRequestPostgresIT` agora cobre aprovação ligando a solicitação ao usuário preexistente, atribuindo o papel solicitado com `assigned_by` correto e verificando estado idempotente concluído, auditoria e outbox; suíte passou (7/7). ArchUnit, PMD, Checkstyle e diff check passaram após o novo caso.
- Epidemiologia veterinária: `AnimalEpidemiologyServiceTest` ampliado para cobrir resumo live parcial, exportação CSV segura, metadata clínica publicada, resumo clínico e validação de fonte; suíte passou (7/7).
- Upload municipal: `MunicipalUploadServiceTest` ampliado para 15 casos, cobrindo recebimento válido, fórmula em quarentena, arquivo não permitido, autorização, quota, duplicidade, chave idempotente inválida/replay, limpeza após falha de persistência, paginação, consulta, validação e download seguro; passou (15/15).
- Upload municipal: `MunicipalUploadPostgresIT` agora cobre paginação e consulta com escopo de representante, paginação ampla de analista, validação do arquivo e download do arquivo validado; integração passou (2/2). `./mvnw verify` completo passou por todos os testes e checks estáticos; falhou apenas no gate JaCoCo.
- Segurança de upload municipal: `MunicipalUploadSafetyTest` ampliado para 24 testes, cobrindo prefixes de fórmulas CSV, CSV binário/malformado, todos os MIME aceitos por formato, estrutura XLSX incompleta/malformada, limite e traversal de entradas ZIP, conteúdo incorporado, VBA legado e fórmulas XLS; suíte passou (24/24).
- Analytics: `EpidemiologyRepositoryPostgresIT` ampliado para validar catálogo de doenças/metadata, filtro de metadados da publicação e totais/unidades de notificação no PostgreSQL real; integração passou (2/2), e `EpidemiologyRepositoryTest` passou (2/2).
- Autorização territorial compartilhada: `GrantScopeAuthorizationTest` ampliado para cobrir escopos municipal/distrital/UF/região, escopo global, rejeição de território incompatível, grants veterinários escopados, papel amplo e principal sem identidade verificável; passou (7/7).
- `./mvnw verify` mais recente: Surefire 300 testes e Failsafe 111 testes, sem falhas/erros (1 teste Failsafe pulado). ArchUnit, PMD, Checkstyle e Spotless passaram. O único gate que falhou foi JaCoCo: linhas 86,12% (mínimo 90%), branches 70,32% (75%) e métodos 86,63% (88%).
- Impacto Graphify consultado para autorização territorial: confirmou vizinhança entre `GrantScopeAuthorization`, controllers de epidemiologia humana/animal e os métodos internos de regra. O grafo ainda não inclui os novos casos de teste, portanto é evidência de dependências existentes, não índice atualizado da árvore atual.
- Veterinary notification: `VeterinaryNotificationServiceTest` ampliado para 10 casos, cobrindo replay e conflito de submissão, replay idempotente de correção, cancelamento, recusa de chave concorrente, retificação e regras de acesso/paginação. Suíte passou (10/10); PMD e Checkstyle passaram após a alteração.
- CMS: novo `CmsPostServiceTest` cobre criação de draft, conflito de submissão, negação de correção com auditoria indisponível, decisão inválida, conflito de publicação, pedido de alteração, publicação bem-sucedida e rejeição de troca de slug ao corrigir publicação; passou (8/8). `test-compile`, PMD, Checkstyle e `git diff --check` passaram.
- A suíte de integração Python contra PostgreSQL ainda não foi executada; a suíte unitária foi executada.
- O graphify precisa ser reindexado para uma análise de impacto final confiável.

## Atualização de convergência arquitetural

- Auditoria: consultas, gravações e snapshots de papéis estão em `audit.repository`; os services mantêm a regra de visibilidade, transação e coleta do contexto HTTP.
- Boletins: leitura administrativa, decisão, publicação e checkpoint do worker foram movidos para repositories; os services mantêm autorização/orquestração, epoch, fingerprint e snapshot.
- Reconciliação inicial de rotas: as 61 operações do OpenAPI v1.6 tinham mapping Java; havia 22 operações Java adicionais. O OpenAPI v1.5 também tem 61 operações; entre as versões, a v1.6 adicionou `GET /api/v1/animal/epidemiology/municipalities` e retirou `GET /api/v1/animal/epidemiology/neighborhoods`.
- Removido `GET /analytics/casos` e seu controller/service/repository/DTO exclusivos: a rota sem versão não consta nas RFCs/OpenAPI, não tinha caller no workspace, e expunha fatos detalhados que já têm APIs epidemiológicas próprias. Busca global no código Java e testes confirmou que não restaram referências; os testes do analytics epidemiológico mantidos passaram.
- Criado `documentation/contracts/openapi-nss-v1.7-backend.yaml` como cópia reconciliada do OpenAPI v1.6 do pacote RFC v1.7; o arquivo de referência dentro do ZIP não foi alterado. Foram adicionadas as 22 operações confirmadas em controllers e DTOs: GET brand, asset de marca, HTML/PDF de boletim, gestão/listagem de usuários e convites, detalhes de primeiro acesso, catálogo de doenças, epidemiologia por região/estado e atividade própria; PATCH ativação; POST resend de confirmação, convite/admin, renovação/cancelamento, resets, primeiro acesso, upload CMS e vínculo de asset.
- O `yq` v4.54.1 validou a sintaxe e a estrutura: 78 paths, 83 operações/operationIds únicos, 516 referências locais resolvidas e todos os parâmetros de path declarados. A comparação automatizada encontrou paridade exata: 83 operações OpenAPI correspondem a 83 mappings Java, sem rota faltante ou excedente.
- O alias `GET /api/v1/metadata` foi removido; o frontend, seus fixtures E2E, o health-check do deployment, os testes Java e a documentação ativa usam `GET /api/v1/epidemiology/metadata`, path do OpenAPI-base. A rota `GET /api/v1/diseases` permanece no contrato reconciliado porque é chamada pelo frontend e pelo deployment.
- A integração `EpidemiologyControllerIntegrationIT` passou após a remoção do alias. Os testes Playwright `api.spec.ts` (1/1) e cinco cenários afetados pelos mocks de metadata passaram; os fixtures wildcard agora delegam `/epidemiology/metadata` aos handlers específicos.
- Verificação completa do frontend: `nix shell nixpkgs#chromium --command npx playwright test --workers=1` passou com 70 testes e 5.579 skips (fluxos nacionais/live sem credenciais ou ambiente externo). `npm run lint` passou e `npm run build` passou; permanece o aviso existente de chunk JS acima de 500 kB.
- A classificação confirmou suporte funcional explícito na RFC/callers para `/api/v1/me/activity`, primeiro acesso/reset de senha, catálogo de doenças/metadata e saída pública de marca/boletins; há callers frontend/deployment para a maior parte das rotas adicionadas. Todas as operações Java agora têm definição de path e método no contrato reconciliado.
- `ManagedUserResponse` representa o recurso administrativo de usuário e é compartilhada por listagem, convite e ativação; removidos construtores parciais e mapper a partir de `User` que fabricavam listas vazias de papéis/grants. Agora a response e o view exigem os campos completos, com mapper a partir de `ManagedUserView`.
- Respostas de identidade deixaram de expor `entity.GrantSummary`: `GrantSummaryResponse` agora é convertido pelo `UserMapper`, que também monta `UserSummaryResponse`; o controller não monta mais DTO diretamente. Compilação, teste do mapper, controllers de usuário e ArchUnit passaram após a mudança.
- `IdentityAuthorizationServiceTest` agora cobre 20 casos, incluindo replay e conflito idempotente, colisão de chave, chave inválida, autorização de papéis administrativos, alvo inexistente, último `CHEFE_GERAL`, grants válidos e recusados para agente, sucesso de revogação e falha de persistência; todos passaram. ArchUnit e integrações PostgreSQL de autorização também passaram.
- Eliminado o seam de persistência legacy de refresh (constructor, caminho de rotação e `RefreshSessionRepository`, usado apenas pelo teste unitário antigo). Redis é agora o único armazenamento de sessão; `RefreshSessionRedisIT` substituiu os testes de seam e passou com cinco cenários, incluindo snapshot de credencial, sessão única, substituição e revogação global. `rg` não encontrou referências ao repositório legacy.
- `clean verify` após essa extração: Surefire 260/260 e Failsafe 113/113 (1 skip), sem falhas/erros; ArchUnit, PMD, Checkstyle e Spotless concluíram. O gate JaCoCo segue abaixo dos mínimos: linhas 86,09%, branches 71,08%, métodos 86,61% (mínimos 90%, 75%, 88%).
- O contrato OpenAPI reconciliado agora declara `GrantSummary` compartilhado em `UserSummary` e `ManagedUser`, conforme o response DTO; parse, 61 referências locais, 83 operationIds e todos os parâmetros de path foram validados. A versão atual do OpenAPI tem 78 paths e 83 operações.
- O nss-graphify foi consultado para o impacto em autorização. O grafo retornou `JdbcTemplate` como dependência direta de `IdentityAuthorizationService`, embora o código atual dependa de `IdentityAuthorizationRepository`; esse resultado confirma que o índice está desatualizado e não deve orientar mudanças até ser reindexado.
- `./mvnw verify` com PostgreSQL Testcontainers, Redis, `JWT_SECRET` e `NSS_OUTBOX_PAYLOAD_SECRET` temporários: última execução global 86,12% de linhas, 70,32% de branches e 86,63% de métodos. O gate JaCoCo ainda falha; seus limites foram mantidos.
- `MunicipalUploadSafetyTest` passou (24/24); quatro casos novos cobrem MIME alternativos, VBA aninhado, XLSX com conteúdo externo/embutido e traversal absoluto/backslash/`..`. No `verify` global seguinte a suíte passou junto com Surefire 300/300 e Failsafe 110/110 (1 skip); JaCoCo subiu para 86,12% de linhas, 70,32% de branches e 86,63% de métodos, ainda abaixo dos limites.
- Pipeline ESPORO: testes de gold passaram (2); 28 testes de integração foram pulados por ausência de `TEST_DATABASE_URL`. A migration 0005 e grants passaram em `NSS-database/tests/schema-smoke.sh`.
