# Comparação Graphify

## Antes

- Backend Java NSS, baseline commit `7929bc987053edf82176956c5bd08dd6b5a1c5e9`, grafo mantido em `graphify-out/graph.json` e consultado via MCP.
- 2.805 nós, 9.118 relações, 122 comunidades; 85% extraídas e 15% inferidas, conforme estatísticas arquivadas.
- O grafo serviu como índice de navegação. Relações inferidas não foram tratadas como violações sem confirmação no código.

## Depois

- Commit analisado `159d1d9d5fb4649c91912b4ef3c3781a26509a3a`; repositório e escopo: somente backend Java.
- Graphify `0.9.114`; comando incremental `uvx --from 'graphifyy[mcp,sql]==0.9.114' graphify extract /home/dock/dev/NSS/Site-Sala-de-Situa-o-de-Saude-Java --code-only`, seguido de `graphify cluster-only` no backend. HEAD do Graphify coincide com o commit validado.
- Resultado MCP: 3.326 nós, 11.129 relações, 146 comunidades; 84% extraídas, 16% inferidas, 0% ambíguas.
- Extração reprocessou 26 arquivos de código, reutilizou 378 inalterados e removeu 0; ignorou 21 arquivos não classificados e um arquivo potencialmente sensível. `--code-only` não executa extração LLM de documentação.
- Comparação das contagens é descritiva: a atualização/reextração do código alterou nós e comunidades; aumento não significa melhoria nem quebra. O baseline preservado e o grafo final cobrem o mesmo repositório backend, mas não há garantia de igualdade da versão/configuração de cada execução histórica.

## Dependências e confirmação

- Navegação Graphify focal para Bulletin, PublicSearch e AccessRequest foi usada como índice; callers, SQL e autorização foram confirmados no código atual e nos ITs. O grafo final registra o estado de `159d1d9`.
- `LayeredArchitectureTest` passou 38/38 no Verify final. As regras ArchUnit fiscalizam fronteiras/ciclos descritos em `RULES.md`; não foram identificadas exceções arquiteturais novas neste lote. O número de testes não é tratado como prova de cada relação Graphify.
- Clusterização terminou com rótulos `Community N`: o CLI reportou ausência de backend LLM/API key. Isso afeta nomes descritivos, não a extração nem os clusters. Não foi acessado nem configurado segredo para rotulagem.
- Grafo final validado em `/home/dock/dev/NSS/Site-Sala-de-Situa-o-de-Saude-Java/graphify-out/graph.json`; backup do baseline preservado fora do repositório em `/tmp/nss-graphify-baseline-preserved/`.
