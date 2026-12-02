# NSS — backend da Sala de Situação de Saúde

Backend Java da Sala de Situação de Saúde (NSS/UENF), sistema institucional da Universidade Estadual do Norte Fluminense Darcy Ribeiro. Este repositório oferece a API REST para autenticação, administração de usuários, consulta epidemiológica, publicação de conteúdo e recursos operacionais. A aplicação é um monólito modular; não é responsável por preparar o schema central nem por executar a pipeline analítica.

O backend consome o PostgreSQL preparado pelo [NSS-database](https://github.com/Zadoque/NSS-database). O [NSS-pipeline](https://github.com/Zadoque/NSS-pipeline) processa e publica os dados analíticos. O [NSS-front-end](https://github.com/Zadoque/NSS-front-end) consome a API, e o [NSS-deployment](https://github.com/Zadoque/NSS-deployment) coordena infraestrutura e execução integrada. A compatibilidade transversal entre esses repositórios ainda depende de auditoria independente.

## Sumário

- [Tecnologias](#tecnologias)
- [Arquitetura](#arquitetura)
- [Regras de dependência](#regras-de-dependência)
- [Módulos funcionais](#módulos-funcionais)
- [Ecossistema NSS](#ecossistema-nss)
- [Persistência e publicação analítica](#persistência-e-publicação-analítica)
- [Segurança](#segurança)
- [Cache](#cache)
- [API REST e OpenAPI](#api-rest-e-openapi)
- [Desenvolvimento local](#desenvolvimento-local)
- [Testes e qualidade](#testes-e-qualidade)
- [Indicadores da auditoria](#indicadores-da-auditoria)
- [Convenções de desenvolvimento](#convenções-de-desenvolvimento)
- [Limitações conhecidas](#limitações-conhecidas)
- [Documentação complementar](#documentação-complementar)

## Tecnologias

| Tecnologia | Versão declarada ou gerenciada | Responsabilidade |
|---|---|---|
| Java | 21 | Linguagem e runtime. |
| Spring Boot | 4.1.1 | Inicialização, configuração e integração dos componentes Spring. |
| Spring MVC e Spring Security | Gerenciadas pelo Spring Boot 4.1.1 | API HTTP, filtros, autenticação e autorização. |
| PostgreSQL | Servidor/schema geridos pelo NSS-database e NSS-deployment | Persistência operacional e leitura relacional/analítica. A versão do servidor não é fixada neste POM. |
| Redis | `redis:7-alpine` no Compose local; versão do ambiente integrado é gerida pelo deployment | Sessões de refresh, rate limiting e cache analítico configurável. |
| Maven | 3.9.16 pelo Maven Wrapper 3.3.4 | Build e execução dos gates. Use `./mvnw`. |
| Spring Data JPA / Hibernate | Gerenciados pelo Spring Boot | Mapeamento e persistência operacional. Hibernate valida o schema em vez de criá-lo. |
| Spring JDBC | Gerenciado pelo Spring Boot | Consultas SQL e atualizações transacionais explícitas. |
| JUnit Jupiter e Mockito | Gerenciados pelo Spring Boot | Testes unitários e testes de integração com mocks. |
| Testcontainers | 2.0.5 | Integrações com PostgreSQL descartável durante testes. |
| JaCoCo | 0.8.13 | Cobertura unitária, de integração e agregada. |
| PIT | 1.19.4; plugin JUnit 5 1.2.3 | Mutação dirigida ao pacote de services analíticos, conforme o POM. |
| ArchUnit | 1.4.1 | Verificação automatizada das fronteiras arquiteturais. |
| Spotless | Plugin 2.44.4; Google Java Format 1.27.0 | Formatação Java. |
| Checkstyle / PMD | Plugins 3.6.0 / 3.27.0 | Análise estática e regras de estilo/qualidade. |
| Springdoc / OpenAPI | Springdoc 3.2.1, escopo de teste; contrato OpenAPI 3.1, versão 1.7.0 | Geração Springdoc no teste de contrato e comparação com o contrato versionado. |
| MapStruct | 1.6.3 | Geração de mapeadores estruturais quando aplicável. |
| JJWT | 0.12.6 | Emissão e validação de JWT. |

As versões de bibliotecas Spring, JUnit, Mockito, Hibernate e do driver PostgreSQL são gerenciadas pelo parent Spring Boot, salvo quando o POM declara outra versão explicitamente.

## Arquitetura

O NSS Java é um monólito modular organizado por funcionalidade. Cada feature concentra seus endpoints, casos de uso e persistência. MVC define a separação HTTP, enquanto os limites entre features restringem dependências e contratos.

```mermaid
flowchart LR
  Client[Cliente HTTP] --> Security[Spring Security e filtros]
  Security --> Controller[Controller da feature]
  Controller --> Service[Service e caso de uso]
  Service --> Repository[Repository]
  Repository --> Operational[(PostgreSQL operacional)]
  Service --> AnalyticsRepo[Consulta analítica JDBC]
  AnalyticsRepo --> AnalyticsDB[(PostgreSQL analítico, leitura)]
  Service --> Shared[Contratos e serviços compartilhados]
  Service --> Mapper[Mapper estrutural]
  Mapper --> DTO[DTO de resposta]
  DTO --> Controller
```

### Árvore real de pacotes de produção

Cada ramo abaixo existe em `src/main/java/com/example/nss`. A presença de um tipo de pacote varia conforme a responsabilidade de cada módulo.

```text
com.example.nss
├── analytics/
│   ├── config/
│   ├── controller/
│   ├── dto/
│   │   ├── mapper/
│   │   ├── request/
│   │   └── response/
│   ├── entity/
│   ├── exception/
│   ├── repository/
│   ├── security/
│   └── service/
├── audit/
│   ├── controller/
│   ├── dto/
│   │   ├── mapper/
│   │   ├── request/
│   │   └── response/
│   ├── repository/
│   ├── security/
│   └── service/
├── bulletin/
│   ├── controller/
│   ├── dto/
│   │   ├── mapper/
│   │   ├── request/
│   │   └── response/
│   ├── entity/
│   ├── repository/
│   └── service/
├── cms/
│   ├── controller/
│   ├── dto/
│   │   ├── mapper/
│   │   ├── request/
│   │   └── response/
│   ├── exception/
│   ├── repository/
│   └── service/
├── institutional/
│   ├── controller/
│   ├── dto/
│   │   ├── mapper/
│   │   ├── request/
│   │   └── response/
│   ├── exception/
│   ├── repository/
│   └── service/
├── municipal/
│   ├── controller/
│   ├── dto/
│   │   ├── mapper/
│   │   ├── request/
│   │   └── response/
│   ├── exception/
│   ├── repository/
│   ├── security/
│   └── service/
├── shared/
│   ├── audit/
│   ├── config/
│   ├── controller/
│   ├── dto/
│   │   ├── mapper/
│   │   └── response/
│   ├── exception/
│   ├── repository/
│   ├── security/
│   │   ├── authentication/
│   │   ├── filter/
│   │   ├── ratelimit/
│   │   └── token/
│   └── service/
├── user/
│   ├── config/
│   ├── controller/
│   ├── dto/
│   │   ├── mapper/
│   │   ├── request/
│   │   └── response/
│   ├── entity/
│   ├── exception/
│   ├── repository/
│   ├── security/
│   └── service/
└── veterinary/
    ├── controller/
    ├── dto/
    │   ├── mapper/
    │   ├── request/
    │   └── response/
    ├── entity/
    ├── exception/
    ├── repository/
    ├── security/
    └── service/
```

### Fluxo de uma requisição

```mermaid
sequenceDiagram
  participant C as Cliente
  participant F as Filtros / Spring Security
  participant H as Controller
  participant S as Service
  participant R as Repository
  participant DB as PostgreSQL
  C->>F: HTTP + credenciais
  F->>F: autentica e cria SecurityContext
  F->>H: encaminha a requisição autorizada
  H->>S: request validado
  S->>S: autorização contextual e regras do caso de uso
  S->>R: consulta ou comando
  R->>DB: SQL / JPA dentro da transação quando aplicável
  DB-->>R: registros / projeções
  R-->>S: resultado de persistência
  S-->>H: response mapeada
  H-->>C: status, headers e JSON
```

## Regras de dependência

As regras desta tabela são as convenções deste código NSS, fiscalizadas pelas regras ArchUnit; não são afirmações universais sobre MVC.

| Camada | Responsabilidade e limite |
|---|---|
| `controller` | Binding, validação de transporte, status/headers e delegação. Não acessa repository, entity ou mapper e não decide autorização contextual. |
| `service` | Caso de uso, autorização contextual, regras de negócio, transações e coordenação de mapeamento. Não depende de controller nem de tipos HTTP. |
| `repository` | Persistência e consultas. Não depende de service, controller ou mapper; projeções e row mappers ficam na persistência. |
| `entity` | Modelo de persistência/domínio; não depende de camadas externas nem de DTOs. |
| `dto/request` | Contrato de entrada e valores de transporte. Não consulta persistência nem aplica regras de negócio. |
| `dto/response` | Contrato de saída, com um DTO por tipo de topo. |
| `dto/mapper` | Transformações estruturais. Pode usar somente projection `record`/interface do repository da mesma feature; não consulta o repository nem aplica política de negócio. Cálculos mecânicos de paginação podem ficar no mapper. |
| `security` | Filtros e contratos compartilhados ficam em `shared` quando transversais; políticas contextuais pertencem à feature responsável. Identidade vem do `SecurityContext`, não de uma escolha arbitrária do caller. |
| `exception` | Exceções e handlers ficam diretamente no pacote da feature ou em `shared/exception`, sem subpacotes. Exceções não dependem de HTTP; handlers traduzem falhas para respostas HTTP. |
| `config` | Composição de infraestrutura e beans, sem regras de negócio. |

```mermaid
flowchart TD
  Controller --> Service
  Service --> Repository
  Service --> Mapper
  Mapper --> DTO[Request / response]
  Repository --> Entity
  Config --> Infrastructure[Beans e infraestrutura]
  Exception --> HTTP[Tradução de falhas HTTP]
  Controller -. proibido .-> Repository
  Controller -. proibido .-> Entity
  Repository -. proibido .-> Service
  Entity -. proibido .-> Controller
  Entity -. proibido .-> DTO
```

Features não importam implementações internas umas das outras. Os contratos interfeature documentados em [`RULES.md`](docs/audit/architecture/RULES.md) são `AuditEventRecorder`, `PublicBulletinQuery`, `PublicBulletinPageResponse` e `PublicBulletinResponse`; estes últimos dão ao CMS uma interface explícita para consulta pública de boletins. `shared` fornece infraestrutura transversal e não depende de implementações de features. Nenhum módulo precisa criar pacotes vazios para seguir uma árvore uniforme.

## Módulos funcionais

| Módulo | Responsabilidade atual | Integrações relevantes |
|---|---|---|
| `analytics` | Consultas epidemiológicas humanas por território, doenças, metadados e exportação; autorização contextual e cache analítico opcional. | JDBC read-only para a fonte analítica; políticas/grants autorizados pela camada de identidade. |
| `audit` | Consulta de eventos de auditoria e atividade do usuário autenticado. | Publica escrita por `AuditEventRecorder`; lê dados próprios e dados mínimos de identidade por SQL interschema documentado. |
| `bulletin` | Leitura pública de boletins vigentes e workflow administrativo de decisão/despublicação, com histórico e idempotência. | Expõe `PublicBulletinQuery` e responses públicas para o CMS; auditoria compartilhada. |
| `cms` | Posts, busca pública, upload e referências de mídia, revisão e despublicação. | Consulta boletins pelo contrato público; registra ações auditáveis. |
| `institutional` | Conteúdo público institucional, páginas sobre a instituição, documentos legais e assets de marca; edição autorizada. | Auditoria e cache epoch compartilhados. |
| `municipal` | Recepção, listagem, validação e download de arquivos enviados por municípios. | Autorização municipal e armazenamento em volume configurado. |
| `user` | Login, primeiro acesso, redefinição de senha, sessões, identidade, papéis/grants e solicitações de acesso. | Redis para refresh sessions e limites; PostgreSQL para identidade, decisões e autorizações. |
| `veterinary` | Clínicas e vínculos, notificações veterinárias, consulta epidemiológica animal e busca de CEP. | Dados e políticas veterinários próprios; contratos de autorização compartilhados. |
| `shared` | Segurança/configuração transversal, auditoria, cache epochs, rate limiting, outbox, email e handlers comuns. | Oferece mecanismos comuns sem importar implementações de features. |

## Ecossistema NSS

```mermaid
flowchart LR
  DBRepo[NSS-database<br/>schema e roles] -->|schema provisionado| PG[(PostgreSQL NSS)]
  Pipeline[NSS-pipeline<br/>processa e publica Gold] -->|lotes / metadados vigentes| PG
  Backend[NSS Java<br/>API e casos de uso] -->|operacional e consultas analíticas| PG
  Backend -->|JSON / HTTP| Frontend[NSS-front-end]
  Deployment[NSS-deployment<br/>Compose e operação] -->|coordena serviços, roles e migrations| PG
  Deployment --> Backend
  Deployment --> Pipeline
```

`NSS-database` é a fonte de verdade do schema, das migrations e do provisionamento do banco. O backend consome esse schema; não mantém uma migration concorrente. `NSS-pipeline` transforma os dados e é responsável pela publicação analítica e indicação dos lotes correntes. O backend lê essa publicação. O deployment integra os repositórios, bancos, Redis e aplicação. A integração transversal completa entre esses componentes ainda aguarda auditoria independente.

## Persistência e publicação analítica

O código configura duas conexões nomeadas. `spring.datasource` é a fonte principal para operações e recebe o `JdbcTemplate` primário usado por JDBC transacional. `analytics.datasource` é uma pool separada, configurada read-only, utilizada pelas consultas analíticas. O ambiente pode fornecer URLs, usuários e senhas diferentes. O papel efetivo e suas grants são responsabilidade da configuração central do NSS-database/deployment; não se deve presumir que defaults locais equivalham aos papéis de produção.

JPA/Hibernate valida (`ddl-auto=validate`) o schema operacional preparado externamente; não o cria. JDBC é usado onde consultas explícitas, projeções ou atualizações condicionais são necessárias. Consultas humanas e veterinárias permanecem em seus modelos separados. A API analítica filtra fatos através das dimensões e da publicação vigente, em vez de somar dados antigos no cliente. `analytics.pipeline_current_publication` determina lotes correntes por escopo; `analytics.pipeline_metadata_current` oferece o catálogo corrente de anos, meses e escopos, e `analytics.pipeline_metadata_history` preserva a trilha por batch. Metadados disponíveis não significam que um lote analítico seja atualizado em tempo real.

Operações de publicação usam transações PostgreSQL, controle de versão e atualização condicional para impedir transições concorrentes inválidas. Auditoria e efeitos persistidos são coordenados com a operação. Endpoints de decisão/despublicação de boletins usam `Idempotency-Key`; repetição de chave e payload retorna o resultado original, payload divergente conflita e os efeitos não são repetidos. As chaves têm janela de validade de 24 horas. Para decisões de solicitações de acesso, chaves vencidas podem ser reclaimadas atomicamente quando reutilizadas; não existe limpeza global documentada, portanto linhas vencidas nunca reutilizadas podem permanecer armazenadas.

O outbox é opcional e desabilitado por padrão. Quando habilitado, o worker processa tarefas duráveis e exige uma chave de payload configurada. Não se deve confundir controle de versão de registro, versão de cache e lote analítico publicado: são controles distintos.

## Segurança

| Mecanismo | Implementação e finalidade |
|---|---|
| Autenticação | Access token JWT assinado; a validade padrão declarada é 15 minutos (`JWT_EXPIRATION=900000` ms). A autenticação coloca a identidade autenticada no `SecurityContext`. |
| Refresh | Refresh token em cookie HTTP-only, com rotação, família de sessão, revogação e expiração configurável (padrão de 7 dias). O cookie é `Secure` em produção e `SameSite=Strict`; CSRF usa cookie SPA e as exceções são definidas por rota em `SecurityConfig`. |
| Sessões | Redis armazena estado de sessão/generation usado na rotação e revogação; refresh não é validado somente por decodificação do JWT. |
| Step-up | Fluxo autenticado separado para operações privilegiadas; a prova é limitada à sessão e tem ciclo de vida/revogação próprios. |
| Autorização | Spring Security aplica proteção de rota e papéis; services aplicam autorização contextual por identidade, grants, vínculos e escopo territorial quando necessário. PostgreSQL é autoridade para papel/grant/vínculo. Autenticação confirma quem fez a requisição; não concede por si só acesso ao recurso. |
| Rate limiting | Limites configuráveis para login, redefinição e consultas específicas, com Redis distribuído e scripts atômicos. É separado do cache analítico e do estado da sessão; falha do Redis não libera a operação protegida. |
| Auditoria | Eventos registram ações protegidas/administrativas e seu ator autenticado. Auditoria registra a ação; não substitui autenticação ou autorização. |
| Erros | Handlers por feature convertem falhas específicas; handler global trata erros comuns. A resolução dos handlers foi testada via Spring MVC. |
| Banco | O serviço usa credenciais providas pelo ambiente. O deployment e NSS-database provisionam papéis separados por responsabilidade (runtime, migration, leitura/escrita analítica). Não embuta credenciais nem use a conta de migration como conta de runtime. |

`JWT_SECRET`, `NSS_OUTBOX_PAYLOAD_SECRET` e senhas devem ser fornecidos pelo secret store ou ambiente protegido. Não os grave no Git. Os endpoints públicos são explicitamente marcados; os demais seguem as regras de autenticação/autorização em [`SecurityConfig`](src/main/java/com/example/nss/shared/config/SecurityConfig.java) e nos controllers. Uma rota pública não torna públicos os recursos administrativos da mesma feature.

## Cache

O cache de resposta epidemiológica é opcional e vem desabilitado por padrão. Quando habilitado, usa uma conexão Redis dedicada (`ANALYTICS_CACHE_REDIS_URL`), TTL padrão de 600 segundos e revisão configurável (`ANALYTICS_CACHE_REVISION`). A chave inclui o namespace `nss:analytics:v3` e hash do identificador de requisição/revisão; a troca do namespace invalida entradas antigas. O cache não é fonte de autorização nem de verdade dos dados.

Falhas de leitura/gravação do Redis de cache são best-effort: a consulta analítica continua e pode ir ao PostgreSQL. Cache epochs de conteúdo são contadores em `operational.cache_epochs`; atualizações de boletins/posts e incremento da epoch são transacionais na conexão operacional. O endpoint público de epochs permite que clientes reconheçam mudança de conteúdo. O epoch não substitui a revisão/namespace do cache analítico.

| Redis lógico | Uso | Configuração |
|---|---|---|
| Sessões | Estado de refresh e revogação | `SPRING_DATA_REDIS_URL` |
| Rate limit | Contadores e janelas distribuídas | `AUTH_RATE_LIMIT_REDIS_URL` (por padrão, herda a URL de sessão) |
| Cache analítico | Respostas epidemiológicas opcionais | `ANALYTICS_CACHE_REDIS_URL`; habilitar com `ANALYTICS_CACHE_ENABLED=true` |

Podem apontar para processos/DBs diferentes; não compartilhe dados de teste com uma instância que contenha sessões ou cache de outro ambiente.

## API REST e OpenAPI

Os principais grupos de endpoints são:

| Prefixo | Responsabilidade |
|---|---|
| `/api/v1/auth` | Primeiro acesso, login, refresh, logout, redefinição de senha e step-up. |
| `/api/v1/users`, `/api/v1/admin/users`, `/api/v1/access-requests`, `/api/public/access-requests` | Identidade, papéis/grants e solicitações de acesso. |
| `/api/v1/epidemiology`, `/api/v1/diseases`, `/api/v1/animal/epidemiology` | Consulta epidemiológica humana e veterinária, metadados e exportações. |
| `/api/v1/clinics`, `/api/v1/animal/notifications`, `/api/v1/addresses/postal-code` | Operações veterinárias, notificações e lookup de endereço. |
| `/api/v1/audit/events`, `/api/v1/me/activity` | Auditoria administrativa e atividade do usuário. |
| `/api/v1/posts`, `/api/public/posts`, `/api/public/search`, `/api/v1/media`, `/api/public/media` | CMS, consulta pública, busca e mídia. |
| `/api/v1/bulletins`, `/api/public/bulletins` | Workflow administrativo e consulta/renderização pública de boletins. |
| `/api/v1/institutional`, `/api/public/about`, `/api/public/legal`, `/api/public/brand` | Conteúdo institucional e assets públicos. |
| `/api/v1/municipal/uploads` | Upload municipal, validação, consulta e download. |
| `/api/public/cache/epochs` | Versões de conteúdo para invalidação pelos clientes. |

O contrato estático mantido pelo projeto é [`openapi-nss-v1.7-backend.yaml`](documentation/contracts/openapi-nss-v1.7-backend.yaml). O POM não inclui Swagger UI, plugin para gerar um artefato OpenAPI em cada build nem publicação automática. Springdoc é dependência de teste: `OpenApiGenerationIT` solicita `/v3/api-docs` em um contexto de teste e grava `target/generated-openapi/openapi-nss-v1.7.json`. Para gerar e comparar localmente esse documento, o teste de integração pode ser executado assim, após configurar o ambiente de testes descrito abaixo:

```bash
./mvnw -Dit.test=OpenApiGenerationIT test-compile failsafe:integration-test failsafe:verify
```

O teste compara versão, operações/rotas, alguns parâmetros, schemas selecionados (propriedades e campos obrigatórios) e nomes de esquemas de segurança. Essa comparação é automatizada, mas não cobre todas as descrições, respostas, semânticas RFC ou o contrato inteiro campo a campo; consulte também o YAML e a implementação.

## Desenvolvimento local

### Pré-requisitos

- JDK 21, Git e shell POSIX.
- Docker com Compose v2 para Testcontainers e/ou stack integrada.
- PostgreSQL inicializado a partir do schema central do NSS-database.
- Redis descartável/local quando se executam os testes Redis ou se habilitam sessões/cache.
- Repositórios NSS-database e NSS-deployment disponíveis para o fluxo integrado.

No NixOS, este backend não tem `flake.nix` próprio. O Maven Wrapper está versionado; use o JDK 21 do sistema ou, se ele não estiver instalado, abra um ambiente pontual com `nix shell nixpkgs#jdk21 --command ./mvnw -version`. Para executar o projeto, aplique o mesmo prefixo `nix shell nixpkgs#jdk21 --command` ao comando Maven. As regras de seleção de ferramentas estão em [`AGENTS.md`](AGENTS.md).

### Preparar serviços e configurar

Para a stack integrada, siga [`NSS-deployment`](https://github.com/Zadoque/NSS-deployment): `scripts/nss-deploy.sh` é o ponto de entrada operacional para Compose, provisionamento de roles, migration central, Java e smoke test. Use o arquivo de ambiente modelo desse repositório, mantenha o ambiente efetivo fora do Git e configure credenciais distintas por função. O NSS-database descreve o schema e seus contratos; não use SQL legado para inicializar manualmente o banco.

Para executar o backend diretamente na máquina, copie [`.env.local.example`](.env.local.example) para `.env.local`, preencha os valores localmente e aponte `SPRING_DATASOURCE_URL`/`SPRING_DATASOURCE_USERNAME`/`SPRING_DATASOURCE_PASSWORD` para o banco já preparado. O exemplo usa `nss` como banco operacional e `situacao_saude` como banco analítico. Configure também `ANALYTICS_DATASOURCE_URL` e credenciais de leitura, `SPRING_DATA_REDIS_URL`, `JWT_SECRET`, `NSS_OUTBOX_PAYLOAD_SECRET`, CORS, SMTP e diretórios persistentes quando os recursos correspondentes forem usados. `.env.local` não deve ser versionado. O `compose.yaml` deste repositório contém o app, Redis e Mailpit, mas não inicializa PostgreSQL: a conexão aponta para o PostgreSQL externo no host. A operação integrada do deployment é preferível a reproduzir manualmente seus passos.

### Compilar e executar

```bash
./mvnw -version
./mvnw -B -DskipTests package
./mvnw spring-boot:run
```

O server usa a porta 8080 por padrão. O healthcheck de readiness está em `/actuator/health/readiness`; os endpoints web de Actuator expostos são `health` e `prometheus`. Não inicie sem banco/schema preparado e segredos configurados. No profile Maven `dev`, o POM adiciona suporte Spring Boot Docker Compose; o compose local ainda espera configuração externa do PostgreSQL.

Exemplo de variáveis necessárias (forneça valores por mecanismo seguro, sem copiá-los para o README ou Git):

```text
SPRING_DATASOURCE_URL
SPRING_DATASOURCE_USERNAME
SPRING_DATASOURCE_PASSWORD
ANALYTICS_DATASOURCE_URL
ANALYTICS_DATASOURCE_USERNAME
ANALYTICS_DATASOURCE_PASSWORD
SPRING_DATA_REDIS_URL
JWT_SECRET
NSS_OUTBOX_PAYLOAD_SECRET
CORS_ALLOWED_ORIGINS
```

### Testes e gates

Veja [Estratégia de testes](#testes-e-qualidade) para comandos e requisitos de cada grupo. `./mvnw verify` pressupõe Docker/Testcontainers para as integrações PostgreSQL; habilite explicitamente as integrações Redis que exigem um serviço real. Não aponte testes de Redis para uma base compartilhada ou de produção.

## Testes e qualidade

| Grupo | O que valida | Comando / requisito |
|---|---|---|
| Unitários (Surefire) | Regras isoladas, autorização, mapeamentos, erros, cache e serviços com mocks. | `./mvnw -B test`; classes `*IT` são excluídas do Surefire. |
| PostgreSQL (Failsafe/Testcontainers) | SQL, migrations/fixtures de teste, transações, concorrência, persistência e auditoria com PostgreSQL real descartável. | `./mvnw -B -Dit.test=PublicSearchPostgresIT test-compile failsafe:integration-test failsafe:verify`; Docker deve estar disponível. Troque pelo nome de uma classe `*IT`. |
| Redis | Sessões, rate limiting e integração de cache quando habilitada; o teste de cache real é opt-in. | Com Redis exclusivo, `NSS_RUN_REAL_REDIS_TESTS=true SPRING_DATA_REDIS_URL="$REDIS_TEST_URL" ./mvnw -Dit.test=AnalyticsResponseCacheRedisIT test-compile failsafe:integration-test failsafe:verify`. Para outros fluxos, troque o seletor por `AuthRateLimiterRedisIT` ou `RefreshSessionRedisIT`. |
| HTTP / MockMvc | Binding, validação, handlers Spring MVC, status, headers e contratos de endpoint. | `./mvnw -B test` executa os testes unitários/MockMvc; `./mvnw -B verify` inclui os contratos MVC de integração. |
| OpenAPI | Documento Springdoc em runtime de teste reconciliado com o contrato v1.7 nos campos selecionados. | Comando `OpenApiGenerationIT` na seção [API REST e OpenAPI](#api-rest-e-openapi); utiliza perfil de teste e H2. |
| ArchUnit | Módulos, dependências entre camadas, ciclos e localização dos tipos. | `./mvnw -B -Dtest=LayeredArchitectureTest test`. |
| Cobertura JaCoCo | Relatórios unitário, integração e agregado; gates mínimos no POM: 90% linhas, 75% branches e 88% métodos. | Gerados durante `./mvnw -B verify`; relatórios em `target/site/jacoco/`. |
| PIT | Efeito dos testes sobre mutações em `com.example.nss.analytics.service.*`; não cobre todo o backend. | `./mvnw org.pitest:pitest-maven:mutationCoverage`; alvo e thresholds estão no POM. |
| Análise estática | Formatação, Checkstyle e PMD. | Executados como gates do ciclo `verify`: `./mvnw -B verify`. |

Fixtures H2 isolam testes de aplicação e não substituem evidência de PostgreSQL. Os testes `*IT` que inicializam PostgreSQL via Testcontainers validam o comportamento contra banco real e devem ser executados com Docker disponível. As integrações Redis isoladas são habilitadas por opt-in; a integração real não deve compartilhar base lógica com uma instalação ativa.

Antes do comando Redis, defina `REDIS_TEST_URL` para uma base lógica exclusiva, por exemplo `redis://localhost:6379/14`, num Redis descartável. Não use esse exemplo se a base 14 já estiver em uso.

Verificação integral, com variáveis temporárias de teste e PostgreSQL acessível por Testcontainers:

```bash
export JWT_SECRET="$(openssl rand -base64 64 | tr -d '\n')"
export NSS_OUTBOX_PAYLOAD_SECRET="$(openssl rand -base64 48 | tr -d '\n')"
NSS_RUN_REAL_REDIS_TESTS=true \
SPRING_DATA_REDIS_URL=redis://localhost:16380/9 \
AUTH_RATE_LIMIT_REDIS_URL=redis://localhost:16380/9 \
./mvnw -B clean verify -Dnss.database.root=../NSS-database
```

Use a base lógica indicada somente se for exclusiva e descartável para testes. Se a topologia local exigir outra URL/DB, configure-a; não use `FLUSHALL` nem apague dados de serviços compartilhados. A execução global também produz os relatórios JaCoCo e roda Spotless, Checkstyle, PMD e ArchUnit.

## Indicadores da auditoria

Resultados do Verify limpo do código **`159d1d9d5fb4649c91912b4ef3c3781a26509a3a`**, publicado em `feat/national-coverage-validation`:

| Indicador | Resultado |
|---|---:|
| Testes unitários (Surefire) | 372 |
| Testes de integração (Failsafe) | 142 |
| Total | 514 |
| Falhas / erros / skips | 0 / 0 / 0 |
| Cobertura de linhas | 90,233% |
| Cobertura de branches | 75,749% |
| Cobertura de métodos | 91,528% |
| ArchUnit | 38/38 |
| Checkstyle | 0 violações |
| PMD / Spotless | Aprovados |
| PIT | 84/92 mutações eliminadas |
| Test strength PIT | 100% |

Esses números são um retrato daquele commit, não valores continuamente atualizados neste README pelo CI. O [workflow de CI](.github/workflows/test.yml) executa Verify e gates de qualidade, PIT dirigido e build da imagem de produção em jobs separados; publica seus resultados como status/logs de execução. Ele não atualiza automaticamente esta tabela e não habilita o teste Redis real opt-in. A configuração PIT direciona mutações a `analytics.service.*`, com testes `analytics.*`; os 84/92 mutantes não representam a cobertura de mutação do backend inteiro. O Verify final e as limitações estão detalhados em [`VALIDATION.md`](docs/audit/architecture/VALIDATION.md) e [`HANDOFF.md`](docs/audit/architecture/HANDOFF.md).

## Convenções de desenvolvimento

- Coloque novos tipos dentro do módulo responsável e só crie subpacotes quando houver aquela responsabilidade. Siga `*Request`, `*Response` e `*Mapper`, os contratos próprios e a árvore real acima.
- Antes de adicionar dependência entre features, prefira um contrato público mínimo; registre e justifique exceções em [`RULES.md`](docs/audit/architecture/RULES.md). ArchUnit protege localização, dependências proibidas e ciclos.
- Use Graphify como índice de navegação arquitetural; confirme relações no código atual, Git e testes. Não trate arestas inferidas como prova. A comparação registrada está em [`GRAPH_COMPARISON.md`](docs/audit/architecture/GRAPH_COMPARISON.md).
- Use RTK para condensar saídas de terminal e evitar leituras redundantes. As instruções locais estão no arquivo de configuração `/home/dock/.codex/RTK.md` quando disponível.
- Antes de publicar mudanças, execute testes e gates relevantes; `verify` é o gate integral do POM. Registre comandos, resultados e limitações. Consulte [`AGENTS.md`](AGENTS.md) para regras do ambiente de trabalho.

## Limitações conhecidas

- O prazo de idempotência é de 24 horas, mas não há cleaner global documentado. Chaves vencidas nunca reutilizadas podem continuar fisicamente na tabela.
- PIT mede somente o pacote de services analíticos definido no POM.
- A comparação OpenAPI é executada por teste de integração e cobre rotas, subconjunto de parâmetros/schemas/campos obrigatórios e esquemas de segurança; não substitui revisão de todas as semânticas da RFC. O artefato JSON de teste não é gerado/publicado automaticamente pelo build, e não há Swagger UI configurada.
- A integração completa entre backend, pipeline, schema/banco central e deployment ainda requer auditoria transversal independente. Este README descreve as responsabilidades e contratos documentados, não certifica essa integração.
- Redis é dividido por finalidade em configuração, mas indisponibilidade tem comportamento diferente: o cache analítico é best-effort e pode cair para consulta ao banco; sessão e controles de segurança dependentes de Redis não devem ser tratados como disponíveis quando o Redis falha.

## Documentação complementar

- [Contrato OpenAPI NSS v1.7](documentation/contracts/openapi-nss-v1.7-backend.yaml)
- [AGENTS.md — regras do repositório](AGENTS.md)
- [RULES.md — matriz de dependências](docs/audit/architecture/RULES.md)
- [HANDOFF.md — estado e limitações da auditoria](docs/audit/architecture/HANDOFF.md)
- [VALIDATION.md — evidências de testes e gates](docs/audit/architecture/VALIDATION.md)
- [SECURITY.md — decisões de segurança](docs/audit/architecture/SECURITY.md)
- [GRAPH_COMPARISON.md — comparação do grafo](docs/audit/architecture/GRAPH_COMPARISON.md)
- [INVENTORY.csv — inventário semântico](docs/audit/architecture/INVENTORY.csv)
- [FINDINGS.csv — achados arquiteturais e funcionais](docs/audit/architecture/FINDINGS.csv)
- [NSS-database — schema, migrations e roles](https://github.com/Zadoque/NSS-database)
- [NSS-pipeline — preparação e publicação analítica](https://github.com/Zadoque/NSS-pipeline)
- [NSS-front-end — cliente web](https://github.com/Zadoque/NSS-front-end)
- [NSS-deployment — execução integrada](https://github.com/Zadoque/NSS-deployment)
