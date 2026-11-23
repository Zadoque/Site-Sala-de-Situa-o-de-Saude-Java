# Regras de execução do NSS

- Trabalhe na etapa aprovada em ambiente isolado. Preserve alterações existentes e não troque o ambiente ativo sem aprovação explícita.
- Registre critérios de aceite antes de alterar comportamento. Mudanças em contratos de schema, autenticação ou interpretação epidemiológica exigem aprovação.
- Use revisão independente de QA em modo de leitura. Para metas de desempenho, solicite revisão independente da comparação e da evidência.
- Rode as verificações relevantes ao diff. Use PostgreSQL e Redis reais para os contratos críticos e testes de mutação dirigidos quando aplicáveis. Verificações não executadas ficam pendentes.
- Compare alternativas no mesmo snapshot e nas mesmas condições. Confirme paridade antes de medir desempenho.
- Registre no PR os comandos, resultados, achados e limitações. As verificações obrigatórias devem passar na revisão integrada. Não reduza critérios para contornar falhas.

## Backend Java

Consuma o schema preparado pelo NSS-database e mantenha sessões de refresh no Redis. Preserve autenticação, autorização, limites distribuídos e consulta ao lote vigente. Use a suíte Maven e integração com PostgreSQL e Redis. Use PIT dirigido para regras críticas quando aplicável.

## Ferramentas no NixOS

Procure primeiro um `flake.nix` aplicável. Se o pacote de verificação não estiver declarado, use `nix-shell -p <pacote> --run '<comando>'` ou `nix shell nixpkgs#<pacote> --command <comando>` em vez de instalar globalmente; registre comando e versão e não altere o host ativo.

## Escopo aprovado desta fase

- Todos os testes de integração e E2E usam o backend e os serviços descartáveis do `nss-v1`.
- É permitido recriar o banco/volumes do `nss-v1` e aplicar o schema atual. Não é necessário garantir compatibilidade com cada commit anterior nem migrations de upgrade: não há primeira versão publicada com backend.
- O aceite é o snapshot atual funcionar de forma coerente e segura, mantendo autenticação, autorização, tokens, permissões e contratos.
- DT-10, DT-11 e DT-13 ficam por último.
