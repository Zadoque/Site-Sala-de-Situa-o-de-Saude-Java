# Acesso público aos mapas epidemiológicos

Data: 2026-12-09

## Contexto e baseline

Esta variante da aplicação oferece consulta pública a mapas epidemiológicos agregados e preserva a política de autenticação vigente por padrão. O baseline veio do repositório `Zadoque/NSS-deployment`, commit `8670fb6d74707f08756d259a762e487bf190853e`, cujo workflow `Deploy NSS` (run 6, conclusão `success`) foi associado ao manifesto `releases.yaml`. A cópia byte a byte está em `releases/baselines/pre-public-access-2026-12-09.yml` no repositório de deployment.

| Componente | Branch/SHA de origem |
|---|---|
| NSS-deployment | `main` — `8670fb6d74707f08756d259a762e487bf190853e` |
| Front-end | `feat/national-coverage-validation` — `0c17b28acf0b92f78900cf400f475c8d017dd21c` |
| Back-end Java | `feat/national-coverage-validation` — `b52e75fa72e58b2fff6afc8745d982083b1a0a90` |
| Banco de dados | `feat/national-coverage-validation` — `5540d8e0a706561e8b9c65389e6d41a82af58990` |
| Pipeline | `feat/national-coverage-validation` — `928d91f570c79671e606b7c2a933573184b92e33` |

Schema app `003`, analytics `001`; catálogo `ibge-dtb-2025`, ano `2025`, SHA-256 de referência `d077a0e48c36cf18bcc96268b4a436200c014c6b8522c1a62d894acaf39dad27`; CNES usa 8 workers e checkpoint `cnes-national-ibge-2025.json`.

Branches de implementação: `feat/public-epidemiological-access` em ambos os repositórios, criadas diretamente dos SHAs front-end e Java acima. Nenhuma branch anterior foi alterada.

## Política de acesso

Antes, a cadeia HTTP exigia autenticação em `/api/v1/**`, e controllers/services exigiam papel ou grant específico (`map.human.view` ou `map.animal.view`); a autorização humana também validava escopo territorial. O `anyRequest().denyAll()` e a verificação dos serviços permanecem.

Com a mudança, somente os GETs abaixo são candidatos a acesso anônimo. As rotas são liberadas no filtro HTTP para que a autorização de método possa decidir; as duas flags são verificadas nos controllers e serviços e têm valor padrão `false`. Se desligadas, o acesso anônimo permanece negado. Sessões autenticadas seguem pelas regras RBAC/ReBAC/ABAC anteriores.

- Humano: `GET /api/v1/diseases`, `GET /api/v1/epidemiology/metadata` e `GET /api/v1/epidemiology/{region,state,municipalities,districts,neighborhoods}`.
- Veterinário: `GET /api/v1/animal/epidemiology/{municipalities,metadata}`. O endpoint alternativo `/summary` permanece restrito porque a interface consulta `/municipalities`.

As rotas `/api/v1/epidemiology/export`, `/api/v1/animal/epidemiology/export` e `/api/v1/animal/epidemiology/summary` continuam autenticadas/autorizadas. Notificações veterinárias brutas, usuários, clínicas, solicitações de acesso, uploads, auditoria e operações administrativas continuam restritos. Nenhum token, conta, grant ou papel fictício é usado para visitantes.

Configuração explícita para ativação, em ambiente aprovado:

```dotenv
NSS_PUBLIC_HUMAN_ANALYTICS_ENABLED=false
NSS_PUBLIC_VETERINARY_ANALYTICS_ENABLED=false
```

Ativar uma variável como `true` expõe somente os GETs correspondentes. O rate limiter distribuído existente aplica limite por IP com Redis (`AUTH_RATE_LIMIT_IP_PER_MINUTE`, padrão 60/minuto) e limite global (`AUTH_RATE_LIMIT_GLOBAL_PER_MINUTE`, padrão 6000/minuto), falhando fechado se Redis não estiver disponível. O cache humano inclui namespace `public` ou `private`; a resposta veterinária não usa o cache Redis de resposta analítica humano.

## Interface

Os links públicos dos dois mapas estão no menu e na página inicial; visitante sem sessão não é redirecionado ao login. Requisições analíticas anônimas usam `credentials: "omit"` e não enviam bearer token. Sessões válidas continuam usando o cliente autenticado.

O formulário público de solicitação de acesso e as rotas públicas de acompanhamento/confirmação deixam de ser renderizados e respondem página não encontrada. Componentes, contratos e APIs de solicitação permanecem no código para reativação futura. Convite institucional, login, recuperação de senha, gestão de usuários, administração editorial e páginas dedicadas de notícias/boletins permanecem disponíveis segundo suas regras atuais.

A página inicial deixa de exibir notícias, notícias recentes, boletins e a expressão “Indicadores epidemiológicos”; também deixa de buscar notícias recentes. Notícias e boletins não foram removidos do sistema.

## Segurança, privacidade e riscos

As respostas disponibilizadas são agregações territoriais e metadados de publicação existentes; não são abertos endpoints de registro individual, dados pessoais, notificações brutas ou exportações. A validação de filtros existente permanece no método de autorização antes da consulta, incluindo os limites de domínio dos campos.

Risco residual: combinações de doença, período, sexo, faixa etária e território de pequena população podem produzir contagens pequenas e aumentar reidentificação por inferência. O sistema não apresenta supressão de pequenas células nas respostas existentes. Não foi feita auditoria epidemiológica dos dados publicados nem se alterou a metodologia. A exposição das rotas humanas em granularidade fina exige avaliação institucional/de privacidade antes de ligar a flag; se essa avaliação não aceitar o risco, mantenha a flag humana desligada. A flag veterinária é independente.

Rate limit e cache reduzem abuso e mistura de respostas entre visibilidades, mas não removem risco de inferência a partir de agregados válidos. `npm audit` reportou advisories em dependências transitivas de desenvolvimento (`cross-spawn` 7.0.6, severity crítica, e `minimatch`, baixa); `npm audit --omit=dev` não reportou vulnerabilidades de produção. As dependências foram mantidas por estarem fora do escopo autorizado. A implementação técnica não constitui homologação epidemiológica, jurídica ou institucional dos dados.

## Rollback

Para reverter a variante antes de qualquer ativação, mantenha as duas variáveis `false` e reverta os commits das branches de implementação. Para restaurar a versão publicada em release futuro, repor no manifesto ativo os SHAs front-end `0c17b28acf0b92f78900cf400f475c8d017dd21c`, Java `b52e75fa72e58b2fff6afc8745d982083b1a0a90`, banco `5540d8e0a706561e8b9c65389e6d41a82af58990` e pipeline `928d91f570c79671e606b7c2a933573184b92e33`. Nenhuma edição do manifesto ativo ou deployment faz parte desta tarefa; ambos aguardam autorização expressa.

## Validações

- Baseline: `releases.yaml` corresponde ao último deployment bem-sucedido observado em `origin/main`; a cópia preservada foi conferida byte a byte. Os SHAs do manifesto existem nos repositórios remotos e as branches de implementação partem exatamente dos SHAs registrados.
- Front-end: build TypeScript/Vite e ESLint passaram. `npm run test:builds` passou (200 testes). A execução Playwright integral obteve 90 aprovados, 9 condicionais ignorados e 2 falhas; a investigação corrigiu o foco inicial e as suítes de acessibilidade e geografia/responsividade passaram em seguida (19/19), cobrindo ambas. Os testes direcionados dos mapas públicos também passaram. A CI do commit front-end atual `ee45606fc6023d9c3d6041ca9514fae3727e4896` ainda está em andamento; a execução do commit imediatamente anterior passou.
- Back-end: as suítes locais executaram 444 testes unitários e 149 de integração; JaCoCo superou 75% de cobertura de branches e ArchUnit passou. Após restringir o endpoint veterinário `/summary`, os testes direcionados de segurança, integração e rate limit Redis passaram (13 testes); PMD e Spotless foram corrigidos e passaram localmente. A CI GitHub no commit `9538f290e4164386f1007a9c34a5120ff4a4acef` passou nos jobs completos de verificação, mutation testing e container: https://github.com/Zadoque/Site-Sala-de-Situa-o-de-Saude-Java/actions/runs/48395557923.
- As verificações completas não alteram a metodologia nem equivalem à homologação epidemiológica, jurídica ou institucional dos dados.
