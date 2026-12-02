# Comparação Graphify

## Antes

- Backend Java NSS, baseline commit `7929bc987053edf82176956c5bd08dd6b5a1c5e9`, grafo mantido em `graphify-out/graph.json` e consultado via MCP.
- 2.805 nós, 9.118 relações, 122 comunidades; 85% extraídas e 15% inferidas, conforme estatísticas arquivadas.
- O grafo serviu como índice de navegação. Relações inferidas não foram tratadas como violações sem confirmação no código.

## Depois

- Commit analisado `9d8515d9d75f100e0a96da22553350003601f331`; repositório e escopo: somente backend Java.
- Graphify `0.9.114`; comando: `uvx --from 'graphifyy[mcp,sql]==0.9.114' graphify extract /home/dock/dev/NSS/Site-Sala-de-Situa-o-de-Saude-Java --code-only`, seguido de `graphify cluster-only` no mesmo diretório. Extração incremental levou aproximadamente 48s; clusterização menos de 2s.
- Resultado MCP: 3.254 nós, 10.857 relações, 158 comunidades; 84% extraídas, 16% inferidas, 0% ambíguas. HEAD reportado pelo Graphify coincide com o commit analisado.
- Extração reprocessou 210 arquivos de código, reutilizou 191 inalterados e removeu 38 arquivos excluídos; ignorou 21 arquivos não classificados, um arquivo potencialmente sensível e o script Redis sem símbolos. `--code-only` não executa extração LLM de documentação.
- Comparação das contagens é descritiva: a atualização/reextração do código alterou nós e comunidades; aumento não significa melhoria nem quebra. O baseline preservado e o grafo final cobrem o mesmo repositório backend, mas não há garantia de igualdade da versão/configuração de cada execução histórica.

## Dependências e confirmação

- Navegação Graphify focal para `AccessRequestService` localizou service, controller e símbolos de autorização; a resposta foi truncada e não foi usada como prova completa. `rg`, código atual e testes confirmam que a autorização ocorre no service antes do repository. O baseline ajudou a orientar navegação; o grafo final registra o estado de `9d8515d`.
- `LayeredArchitectureTest` passou 38/38 no Verify final. As regras ArchUnit fiscalizam fronteiras/ciclos descritos em `RULES.md`; não foram identificadas exceções arquiteturais novas neste lote. O número de testes não é tratado como prova de cada relação Graphify.
- Clusterização terminou com rótulos `Community N`: o CLI reportou ausência de backend LLM/API key. Isso afeta nomes descritivos, não a extração nem os clusters. Não foi acessado nem configurado segredo para rotulagem.
- Grafo final validado em `/home/dock/dev/NSS/Site-Sala-de-Situa-o-de-Saude-Java/graphify-out/graph.json`; backup do baseline preservado fora do repositório em `/tmp/nss-graphify-baseline-preserved/`.
