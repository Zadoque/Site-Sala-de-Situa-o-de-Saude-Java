# Regras de execução do NSS

- Trabalhe na etapa aprovada em ambiente isolado. Preserve alterações existentes e não troque o ambiente ativo sem aprovação explícita.
- Registre critérios de aceite antes de alterar comportamento. Mudanças em contratos de schema, autenticação ou interpretação epidemiológica exigem aprovação.
- Use revisão independente de QA em modo de leitura. Para metas de desempenho, solicite revisão independente da comparação e da evidência.
- Rode as verificações relevantes ao diff. Use PostgreSQL e Redis reais para os contratos críticos e testes de mutação dirigidos quando aplicáveis. Verificações não executadas ficam pendentes.
- Compare alternativas no mesmo snapshot e nas mesmas condições. Confirme paridade antes de medir desempenho.
- Registre no PR os comandos, resultados, achados e limitações. As verificações obrigatórias devem passar na revisão integrada. Não reduza critérios para contornar falhas.

## Backend Java

Consuma o schema preparado pelo NSS-database e mantenha sessões de refresh no Redis. Preserve autenticação, autorização, limites distribuídos e consulta ao lote vigente. Use a suíte Maven e integração com PostgreSQL e Redis. Use PIT dirigido para regras críticas quando aplicável.

### Arquitetura por feature

- Organize cada feature em pacotes próprios com `controller`, `dto/request`, `dto/response`, `dto/mapper`, `entity`, `repository`, `service` e `exception` quando aplicável.
- Use nomes de pacote minúsculos e classes `*Request`, `*Response` e `*Mapper`. Não crie novos DTOs `Input` nem use o pacote maiúsculo `DTO`.
- Cada operação HTTP deve ter o contrato de entrada e saída adequado ao seu caso de uso. Não reutilize uma response apenas para agrupar respostas de telas ou operações diferentes.
- Cada DTO de resposta deve ocupar um tipo/arquivo próprio em `dto/response`; responses compostas podem referenciar outros DTOs de resposta também independentes.
- Mappers são responsáveis pelas conversões entre request, entidade, projection e response. Use MapStruct quando aplicável e explicite os campos sensíveis ou não triviais.
- Controllers cuidam somente da camada HTTP: binding, validação, autenticação/autorização de entrada, status HTTP e delegação ao service.
- Classes de exceção e classes `@ControllerAdvice`/`@RestControllerAdvice` ficam diretamente em `feature/exception` ou `shared/exception`, sem subpacotes. Exceções permanecem independentes de HTTP/Servlet; handlers podem converter falhas em respostas HTTP.
- Services concentram regras de negócio, transações e orquestração. Podem receber requests e devolver responses por meio dos mappers, seguindo o padrão adotado no Rep_Max.
- Repositories cuidam somente de persistência e consultas. Projections e row mappers permanecem internos à camada de persistência; não montam contratos HTTP.
- Entities não dependem de controllers, services, repositories ou DTOs.
- Remova duplicações, código morto e responsabilidades misturadas ao corrigir uma feature. Não preserve compatibilidade artificial com DTOs, rotas ou dados antigos durante esta fase de desenvolvimento.
- Mudanças de comportamento devem atualizar todos os callers, testes, fixtures e contratos afetados. Não mantenha aliases apenas para evitar a migração.

### Regras funcionais e de segurança

- A RFC NSS v1.5 é a base funcional. A RFC v1.7 e seus deltas prevalecem quando alterarem explicitamente a v1.5; o OpenAPI incluído é contrato-alvo e deve ser conciliado com o código real.
- PostgreSQL é autoritativo para identidade, permissões, estado editorial e publicação corrente. Redis não decide autorização sozinho.
- Preserve autorização por papel, grant, vínculo e escopo; revogação deve invalidar direitos antigos na próxima requisição.
- Mantenha auditoria, idempotência, limites distribuídos, sessões de refresh, outbox, cache por epoch e segregação das fontes epidemiológicas conforme a RFC.
- Dados veterinários históricos, clínicos e epidemiológicos humanos não podem ser misturados por conveniência na API ou no service.
- Toda implementação não trivial deve ter testes positivos, negativos e de concorrência quando a regra envolver segurança, dinheiro, estado, idempotência ou competição.

### Verificação arquitetural

- A suíte ArchUnit deve impedir controllers de acessar repositories, repositories de acessar services e entities de acessar camadas externas.
- Siga `docs/audit/architecture/RULES.md`: features descobertas sob `com.example.nss` usam somente os pacotes autorizados; controllers não dependem de entities/mappers, repositories não dependem de controllers e slices de features não formam ciclos. Mappers podem usar apenas projeções record/interface do repository da mesma feature; sufixos não concedem exceções.
- A suíte deve exigir a localização correta de controllers, services, repositories, configurações e DTOs, além de rejeitar novos contratos HTTP genéricos ou `Input` quando houver contrato específico.
- Antes de concluir uma feature, execute as verificações relevantes do Maven, incluindo testes unitários, integração com PostgreSQL/Redis, Spotless, Checkstyle, PMD e PIT dirigido quando aplicável.
- Registre no PR os comandos executados, resultados, achados e limitações. Falhas ou verificações não executadas permanecem explícitas.

## Ferramentas no NixOS

Procure primeiro um `flake.nix` aplicável. Se o pacote de verificação não estiver declarado, use `nix-shell -p <pacote> --run '<comando>'` ou `nix shell nixpkgs#<pacote> --command <comando>` em vez de instalar globalmente; registre comando e versão e não altere o host ativo.

## Escopo aprovado desta fase

- Todos os testes de integração e E2E usam o backend e os serviços descartáveis do `nss-v1`.
- É permitido recriar o banco/volumes do `nss-v1` e aplicar o schema atual. Não é necessário garantir compatibilidade com cada commit anterior nem migrations de upgrade: não há primeira versão publicada com backend.
- O aceite é o snapshot atual funcionar de forma coerente e segura, mantendo autenticação, autorização, tokens, permissões e contratos.
- DT-10, DT-11 e DT-13 ficam por último.

### Eficiência na execução de ferramentas

- Ambiente observado: Bash, Git, rg, findutils, coreutils, awk, sed, jq, Python 3.14 e Java 21 já estão no PATH; o projeto exige Java 21 e inclui `./mvnw`. Redis/psql/pg_dump não estão no PATH. Não presuma que Graphify é binário local: o flake `/home/dock/dev/NSS/flake.nix` o fornece via `nix run /home/dock/dev/NSS#nss-graphify -- build`.
- Este backend não tem flake próprio. `presentation/shell.nix` só fornece Quarto; o flake NSS fornece Git/coreutils/jq/uv, e o flake do pipeline tem PostgreSQL/Docker mas instala requirements num `.venv` pelo hook, então não são shells Java completos.
- Prefira ferramentas nativas já no PATH; depois Git/rg/find/awk/sed/sort/uniq/comm/jq; ferramentas do projeto; Python disponível para processamento estruturado; outras linguagens apenas com ganho concreto. Não use Python ou Nix para tarefas triviais, nem `nix-shell -p python3` quando o Python disponível serve.
- Medição repetível nesta preparação, cache Nix já aquecido: `rg --version >/dev/null` direto levou 0,00–0,01 s em quatro execuções; o mesmo comando via `timeout 30 nix-shell -p redis --run 'rg --version >/dev/null'` levou 3,35–3,58 s em quatro execuções. `nix-shell -p redis --run true` levou 3,35–3,66 s. Isto mede principalmente avaliação/inicialização do shell com derivação disponível, não build frio nem execução útil do Redis; não atribua a diferença ao Python. Não foram limpos caches para simular frio. Os logs acessíveis continham 13 menções textuais a Nix, e o histórico RTK do repositório continha só uma busca por esses nomes, sem invocações registradas; a frequência histórica de execução Nix é desconhecida. O histórico RTK disponível registra Git (590) e `./mvnw` (566) com frequência, mas não delimita o período da auditoria.
- Para uso pontual do Redis, agrupe comandos numa única inicialização (`nix-shell -p redis --run 'comando1 && comando2'`) ou mantenha um shell `nix-shell -p redis` aberto. Não invoque um shell novo por comando. Ferramentas já no PATH, Maven Wrapper e execução Graphify pela app do flake não precisam desse shell Redis.
- Não há devShell existente que reúna o backend Java e Redis. Para o Codex CLI, se necessário herdar Redis e o PATH atual, inicie com `nix-shell -p redis --run 'exec codex'`; não é possível aplicar esse wrapper ao app desktop já aberto. Não crie um novo shell nem altere flakes/lock sem necessidade comprovada.
- Use comandos não interativos, limite-os com `timeout` proporcional à operação e preserve caches. Em espera longa, verifique se é avaliação, download ou build antes de concluir que travou; não repita às cegas, limpe caches ou reinicie serviços/containers reutilizáveis.
