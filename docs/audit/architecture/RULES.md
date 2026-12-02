# Matriz normativa de dependências

Fonte de verdade para a auditoria desta branch. Mantém MVC e monólito modular por feature.

| Origem | Dependências internas permitidas |
|---|---|
| config | Componentes necessários à composição de infraestrutura e beans |
| entity | Entidades e tipos de valor de domínio |
| dto/request | DTOs de entrada e tipos de valor |
| dto/response | DTOs de saída e tipos de valor |
| dto/mapper | Entity, request, response, mapper e tipos record/interface de projeção do repository da mesma feature |
| repository | Entity, repository e DTOs request da mesma feature; AnalyticsResponseCache pode serializar seu DTO response |
| service | Entity, repository, DTO, mapper, domínio e contratos explícitos |
| controller | Services, request/response e identidade autenticada |
| exception | Classes de exceção e handlers `@ControllerAdvice`/`@RestControllerAdvice`; exceções independem de HTTP, handlers convertem falhas em respostas HTTP |
| security/authentication | Contratos de identidade, autenticação e sessão |
| security/authorization | Contratos, políticas e provedores autorizados |
| security/filter | Infraestrutura e contratos necessários aos filtros |

## Restrições

- Controllers não acessam repositories, entidades de persistência, HTTP client/security token internamente nem decidem autorização contextual manualmente.
- Controllers não dependem de classes em `entity` ou `dto.mapper`; montagem de respostas pertence ao caso de uso e ao mapper estrutural.
- Services não dependem de controllers nem manipulam tipos HTTP; autorização contextual fica na fronteira do caso de uso.
- Repositories não dependem de services/controllers/mappers. DTOs request usados como filtros e o DTO response serializado por `AnalyticsResponseCache` ficam limitados à mesma feature.
- Um mapper só pode consumir record/interface de projeção do pacote `repository` da mesma feature, não um bean de repository; sufixos de classe não concedem exceção.
- Entities e DTOs não dependem de camadas externas; mappers não consultam persistência nem aplicam regra de negócio.
- Cada DTO de resposta fica em tipo de topo próprio no pacote `dto/response`; mappers convertem estruturas e podem derivar metadados mecânicos de paginação (`totalPages`/`hasNext`) dos valores já fornecidos; regras e cálculos de domínio permanecem no service.
- Classes de exceção e handlers ficam diretamente no pacote `exception`, sem subpacotes. Exceções não dependem de HTTP/Servlet; handlers podem usar infraestrutura HTTP/Servlet para preservar os contratos de erro.
- Services, repositories, entities e DTOs não dependem de handlers de exceção.
- Features não importam implementações internas de outra feature. Integrações necessárias usam contratos públicos e justificativa registrada.
- Features são descobertas pelos pacotes sob `com.example.nss`; cada uma usa somente `config`, `controller`, `dto`, `entity`, `exception`, `repository`, `security` e `service`. Nenhum desses pacotes precisa existir quando não há responsabilidade correspondente.
- `shared` é descoberto separadamente e pode conter `audit`, `config`, `controller`, `dto`, `exception`, `repository`, `security` e `service`; não depende de implementações de feature. Os slices entre features permanecem sem ciclos.
- Os únicos contratos interfeature liberados no código são `AuditEventRecorder`, `PublicBulletinQuery`, `PublicBulletinPageResponse` e `PublicBulletinResponse`, consumidos por CMS.
- `shared` fornece mecanismo/contrato transversal e não importa classes concretas de features.
- Configuração global não contém regras de negócio. Componentes de segurança específicos seguem no módulo que fornece dados/políticas.
- REST, OpenAPI v1.7, autenticação, autorização e interpretação epidemiológica atuais são preservados.

## Integrações SQL interschema — ownership (G-015/IND-007)

- `public.users` pertence ao domínio `user` (migration 0001); `identity.roles`, `identity.user_roles`, `identity.user_grants` e `identity.access_requests` ao domínio de identidade (0003); `audit.user_activity_events` à auditoria (0003); `veterinary.clinic_memberships` ao domínio veterinário (0004).
- FKs entre esses schemas são deliberadas. `AuditRepository` lê usuário/papéis para identificar o ator e grava eventos próprios; `IdentityAuthorizationRepository` lê vínculos clínicos para ReBAC e persiste papel/grant/auditoria no mesmo fluxo transacional; `GrantScopeRepository` é leitura compartilhada de grants ativos para políticas analytics/veterinary.
- Essas integrações permanecem no mesmo PostgreSQL e não devem ser removidas ou separadas se quebrarem atomicidade, autorização ou invalidar o vínculo. Relações SQL não aparecem necessariamente no Graphify; confirme nas migrations e nos repositories.

Exceções serão listadas em `FINDINGS.csv`, com evidência e justificativa específica.
