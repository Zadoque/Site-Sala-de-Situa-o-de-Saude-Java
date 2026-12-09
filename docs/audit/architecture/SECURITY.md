# Política de segurança e decisões

## Reconciliação final CP-045 (2026-12-02)

- IND-021: endpoints de decisão e retirada de boletim validam permissão antes do replay; chave/payload repetidos não repetem efeitos; payload diferente conflita. Lock, auditoria, idempotência e cache epoch estão na mesma transação.
- IND-022: despacho foi validado via MockMvc para Analytics, CMS, Institutional e Municipal; User/Veterinary e suas precedências existentes foram preservados, sem alterações de ordenação.
- IND-023: decisão é terminal e os campos retornados no replay (`id`, `status`, criação e confirmação de email) permanecem iguais. A chave expira/reutiliza após 24 h por upsert condicional. Não foi encontrado job oficial para apagar todas as linhas expiradas; sem reuso, registros antigos podem permanecer armazenados.
- IND-025/026: `cache_epochs` usa `JdbcTemplate` do datasource primário sob a transação do boletim; estado/versão/cache permanecem inalterados sem revisão PENDING_REVIEW.
- P-19: retirada CMS e bulletin exige justificativa não vazia, versão, autenticação/autorização e auditoria.
- Verify final em `159d1d9`: zero falhas/erros/skips, Redis IT 1/1, JaCoCo 90,233% linhas e 75,749% branches, Checkstyle 0, PMD/Spotless/ArchUnit aprovados.

## Reconciliação final CP-044 (2026-12-02)

> Registro histórico: os apontamentos abaixo descrevem o estado CP-044 e foram superados pela evidência CP-045 no início deste arquivo. No Verify final, G-002 teve despacho MVC validado para Analytics, CMS, Institutional e Municipal; não houve mudança de precedência. O teste OpenAPI/Springdoc também gerou `/v3/api-docs` em runtime e comparou rotas, schemas, campos obrigatórios e parâmetros com o contrato v1.7.

- S-001…S-004 permanecem corrigidos conforme os testes e revisões registrados; nenhuma vulnerabilidade confirmada nova foi aberta nesta rodada.
- G-011 inclui agora `AccessRequestService.pending()`: a autorização é derivada do `SecurityContext`, com os mesmos papéis administrativos do controller; `AccessRequestServiceTest` comprova negação de agente antes do acesso ao repository. O Verify final passou no código `719e404`.
- G-022 restringe a resposta de distrito e avança o namespace de cache Redis de v2 para v3, impedindo que entradas anteriores à correção sejam reutilizadas. Teste unitário 5/5 e integração Redis final 1/1 aprovados.
- Limitações documentais, sem nova vulnerabilidade confirmada: G-002 ainda não cobre em testes HTTP todos os contratos específicos de handlers por feature; a configuração de segurança e análise de rotas permanecem registradas nas seções abaixo. Geração automatizada OpenAPI não existe no `pom.xml`; o contrato estático v1.7 foi preservado.
- Gates de segurança/qualidade relevantes no Verify final: ArchUnit 38/38, Checkstyle 0, PMD e Spotless global aprovados. A ausência de falha não encerra a pendência contratual G-002.

## Estado observado

A configuração global e os filtros de servlet/Spring Security estão em `shared/config` e `shared/security/filter`. O filtro depende de contratos compartilhados de verificação de token e carregamento de principal; a implementação JWT e o provedor de identidade permanecem em `user`. `HumanAnalyticsAuthorization` e `AnimalAnalyticsAuthorization` ficam nas features que definem seus escopos e agora são aplicadas na fronteira dos services analíticos. Publicação institucional exige `CHEFE_GERAL` também nos métodos de `AboutService` e `LegalService`; o publicador é lido do `SecurityContext`, não recebido como string do controller. `AuthRateLimiter`, o contrato/implementação de geração de tokens e os helpers genéricos de endereço/email estão em `shared.security`; handlers locais convertem exceções próprias sem acoplar exceções de domínio a HTTP. G-010 foi implementado: a regra ArchUnit e 82 testes unitários direcionados passam; as integrações PostgreSQL que validam auditoria/publicação permanecem pendentes.

## Decisões de auditoria

- Configuração de `SecurityFilterChain`, CORS, CSRF, headers e resposta 401/403 pertence a `shared/config`.
- Provedor de identidade que consulta `UserRepository`, entidade `User` e seu mapper permanecem em `user`. Contratos compartilhados não podem importar implementações de `user`.
- RBAC (papéis), concessões diretas por usuário, ABAC (atributos), ReBAC (vínculos) e escopo territorial devem ser descritos separadamente; não se presume que toda decisão use os três modelos.
- PostgreSQL é autoridade para identidade/grants/vínculos; Redis armazena estado de sessão, mas indisponibilidade deve falhar fechado em decisões que dependem dele.
- Nenhuma regra nova ou hierarquia será inventada. Matriz de acesso será conciliada com RFC v1.5/v1.7 e casos existentes antes de refatorar.

## Hipóteses direcionadas

`S-001` e `S-002` em `FINDINGS.csv` registram as vulnerabilidades confirmadas. A correção exige `tokenType=access` e geração ativa para bearer; a prova `step-up` é rejeitada como bearer e vinculada à sessão que a emitiu. Logout/rotação invalida a prova, e falha do Redis fecha a autorização. Testes unitários e fluxos de integração dirigidos passaram; repetir regressão dos contratos após concluir a refatoração arquitetural.

## Cadeia alvo

HTTP → Servlet container → Spring Security filter chain → autenticação JWT e validação de conta/sessão → SecurityContext → autorização geral → DispatcherServlet/controller → autorização contextual no limite do caso de uso → service → repository/PostgreSQL.

## Autorização de papéis e grants de identidade

`IdentityAuthorizationService` deriva o ator do `SecurityContext`; controllers não escolhem a identidade que será auditada. A política é revalidada antes de consultar idempotência: papel exige autoridade administrativa persistida; grants exigem administrador/Chefe Geral ou agente com `map.animal.view` e vínculo ativo compartilhado com a clínica. Um usuário com papel administrativo e papel de agente mantém o escopo administrativo. Revogação de grant permanece administrativa. PostgreSQL segue como fonte para papéis, vínculos, auditoria e idempotência. Cobertura do service e PostgreSQL dirigida passou; precedência completa de authorities RFC e negação por padrão da configuração global continuam pendentes.

### Matriz de mapas humanos/animais — G-013

RFC NSS v1.5, P-03, concede os dois mapas automaticamente a Chefe Geral, Administrador, Agente Epidemiológico, Analista de Dados e Escritor-Chefe. A autoridade de sistema `ADMIN` também permanece ampla, conforme a implementação existente. Escritor, Representante de Clínica, Usuário Comum e Representante Municipal dependem de grants individuais; o último papel sozinho não concede mapa. Grants humanos continuam sujeitos à contenção territorial, e grant animal permanece separado.

| Principal efetivo | Mapa humano | Mapa animal | Evidência |
|---|---|---|---|
| ADMIN, ADMINISTRADOR, CHEFE_GERAL, AGENTE_EPIDEMIOLOGICO, ANALISTA_DADOS, ESCRITOR_CHEFE | Sim, amplo | Sim, amplo | Unitário por autoridade; integração para ADMINISTRADOR |
| ADMINISTRADOR + ESCRITOR | Sim, amplo | Sim, amplo | IT no endpoint humano; união de authorities no principal |
| Usuário com `map.human.view` | Sim, no escopo autorizado | — | IT de consulta humana com grant explícito |
| Usuário comum sem grant | Não | Não | IT nega rota humana; políticas de grant negam escopo ausente |

`EpidemiologyController` agora aplica ADMINISTRADOR às seis rotas geográficas que já reconheciam os demais papéis de mapa; o OpenAPI foi alinhado nas descrições de região e estado. `HumanAnalyticsAuthorization` já tratava esse papel como amplo; o desvio observável estava nas expressões do controller.
