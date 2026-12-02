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
