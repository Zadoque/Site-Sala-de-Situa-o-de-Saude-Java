# Handoff da auditoria NSS

**Repositório:** `/home/dock/dev/NSS/Site-Sala-de-Situa-o-de-Saude-Java`
**Branch:** `feat/national-coverage-validation`
**HEAD-base desta transferência:** `276fa4e`; o pacote foi publicado em commit subsequente na mesma branch. Confirme o hash de entrega com `git log -1`.
**Limite original:** 06:57:09 BRT (já alcançado); não reiniciar os 480 minutos.

## Estado em uma leitura

- A auditoria/refatoração continua incompleta. M4: 284 arquivos Java atuais; 137 revisados, 147 pendentes (56 médios, 91 baixos). A lista nominal e o risco por arquivo estão em [INVENTORY.csv](INVENTORY.csv), estado `analise_semantica=pendente`.
- O ledger tem 24 achados: S-001 a S-004 corrigidos; G-015 é integração legítima, não violação; G-011 segue parcial devido à auditoria semântica geral. G-002 mantém teste dos contratos dos handlers como pendência; G-007/G-010/G-012 registram validações de integração; G-018 ainda não tem geração OpenAPI. Bulletin `page()`/`decision()`/`canApprove()` e IND-012 foram conciliados/corrigidos conforme `PROGRESS.md`. Ver status integral em [FINDINGS.csv](FINDINGS.csv) e aspectos de segurança em [SECURITY.md](SECURITY.md).
- Último Verify limpo: 357 unitários e 132 IT, sem falhas/erros; uma IT de cache Redis foi ignorada por opt-in ausente. JaCoCo **falha**: 4.333/4.829 linhas (89,729%), 1.443/1.932 branches (74,689%), 1.072/1.184 métodos (90,541%). O XML autoritativo está em `target/site/jacoco/jacoco.xml`; lacunas das 310 combinações classe/método em [COVERAGE_GAPS_CP039.csv](COVERAGE_GAPS_CP039.csv). Gate exige 90/75/88; faltam 14 linhas e 6 branches cobertos.
- CP-038 passou JaCoCo com 304 classes; o Verify limpo CP-039 também analisou 304 e executou os mesmos totais registrados. Houve mudanças em oito arquivos de produção no `7ad6c48`, incluindo `Objects.equals` e reescrita do scanner CSV. Os `.exec`/XML antigos não foram preservados e não há prova de execução limpa no CP-038; possível contaminação antiga não está provada. Compare em [PROGRESS.md](PROGRESS.md) e [VALIDATION.md](VALIDATION.md); use o relatório limpo atual como verdade operacional.

## Gates e próximos passos

- **Passaram:** `LayeredArchitectureTest` 38/38; Checkstyle 0; PMD; Spotless scoped nos nove arquivos tocados; `git diff --check`.
- **Falharam/pendem:** JaCoCo falhou; Spotless global mais recente falhou em 91 arquivos no CP-038 e não foi alcançado no CP-039; PIT não executado; Graphify final/comparação não executado; geração OpenAPI pendente; restam 147 itens M4.
- Retomar M4 pelos 56 itens de risco médio antes dos 91 baixos agrupáveis; depois cobrir gaps JaCoCo por comportamento (sem alterar thresholds), revisar Spotless global e executar PIT/Graphify/OpenAPI. Não reabrir achados concluídos sem evidência nova.

## Ambiente de validação

Docker/Testcontainers fornece PostgreSQL. Redis existente: `nss-audit-redis` em `localhost:16380`; antes da próxima execução verificar `docker exec nss-audit-redis redis-cli -n <DB> DBSIZE` e usar DB vazio exclusivo. O DB8 desta rodada foi usado. Configure `JWT_SECRET` Base64 com ≥32 bytes decodificados, `NSS_OUTBOX_PAYLOAD_SECRET` de teste e URLs Redis; passar `-Dnss.database.root=../NSS-database`. Não persistir segredos. Para executar `AnalyticsResponseCacheRedisIT`, definir `NSS_RUN_REAL_REDIS_TESTS=true`; a própria IT usa DB14.

Comando global validado quanto a inicialização/testes (gate JaCoCo falhou):

```sh
JWT_SECRET="$(head -c 64 /dev/urandom | base64 | tr -d '\n')" \
NSS_OUTBOX_PAYLOAD_SECRET="$TEST_ONLY_SECRET" \
SPRING_DATA_REDIS_URL="redis://localhost:16380/$REDIS_DB" \
AUTH_RATE_LIMIT_REDIS_URL="redis://localhost:16380/$REDIS_DB" \
./mvnw -B verify -Dnss.database.root=../NSS-database
```

O Verify anterior com JWT curto falhou ao criar o contexto; a interrupção deixou `.exec` truncado (`Unknown block type 70`). A limpeza limitada aos três artefatos JaCoCo de `target/` resolveu essa falha ambiental. Não limpar caches ou dependências. Os XMLs Surefire antigos persistem entre invocações selecionadas; contar a suíte pelo resumo do log, não pela soma indiscriminada dos arquivos XML.

## Publicação e árvore

Base antes do pacote: `276fa4e`; handoff e relatórios foram commitados e enviados para a mesma branch. Working tree final mantém apenas `dump.rdb` untracked, fora do commit. A estimativa fundamentada registrada é **90–120 minutos ativos**, baixa confiança (M4 cerca de 75m mais PIT/Graphify/OpenAPI/Spotless e fechamento ainda sem tempos medidos).

**Entrada para continuar:** este arquivo, depois [PROGRESS.md](PROGRESS.md), [VALIDATION.md](VALIDATION.md), [INVENTORY.csv](INVENTORY.csv), [FINDINGS.csv](FINDINGS.csv), [RULES.md](RULES.md) e [GRAPH_COMPARISON.md](GRAPH_COMPARISON.md). Contexto operacional está em `AGENTS.md` e `RTK.md`.
