# Handoff final da auditoria NSS

**Repositório:** `/home/dock/dev/NSS/Site-Sala-de-Situa-o-de-Saude-Java`
**Branch autorizada:** `feat/national-coverage-validation`
**Código validado:** `159d1d9d5fb4649c91912b4ef3c3781a26509a3a` (push confirmado)
**Prazo absoluto da sessão:** 2026-12-02 14:22:25 UTC (11:22:25 BRT).

## Estado final

- **Escopo:** M4 preservado fechado em 284/284 arquivos. Uma DTO posterior a M4, `PostUnpublishRequest`, recebeu revisão focada e foi adicionada ao inventário. São 285 arquivos Java atuais, 301 registros no `INVENTORY.csv`, incluindo históricos; 0 duplicatas e cobertura do filesystem consistente.
- **Achados:** IND-021…IND-026 reconciliados no `FINDINGS.csv`. G-002 atualizado com evidência de despacho MVC real para Analytics, CMS, Institutional e Municipal. Sem alteração de precedência; User e Veterinary preservados. P-19 conciliado com DTOs, código MVC, auditoria e OpenAPI.
- **Verify final limpo em `159d1d9`:** 372 Surefire + 142 Failsafe, zero falhas/erros/skips, execução de 5m15s. JaCoCo linhas 4.453/4.935 = 90,233%; branches 1.518/2.004 = 75,749%; métodos 1.102/1.204 = 91,528%. Redis IT real 1/1, ArchUnit 38/38, Checkstyle 0, PMD e Spotless global passaram. Log `/tmp/nss-verify-final-159d1d9.log`.
- **Testes direcionados:** Bulletin 11/11; AccessRequest 11/11; PublicSearch PostgreSQL 2/2 e unitário 6/6; CMS 2/2; Institutional 4/4; Municipal 5/5; OpenAPI/Springdoc 2/2.
- **IND-025:** `CacheEpochRepository` usa `JdbcTemplate` primário do mesmo datasource transacional; `afterCommit` removido. Falha em completion reverte boletim, auditoria, idempotência e epoch.
- **IND-026:** aprovação/rejeição exigem atualizar uma revisão elegível `PENDING_REVIEW`; ausência gera conflito e rollback sem mudar versão, ponteiro ou epoch.
- **IND-023:** replay recompõe resposta equivalente de estado terminal; corpo não é persistido porque o contrato não requer equivalência byte-a-byte e os campos DTO são estáveis. Expiração de 24 h permite reclaim atômico. Não foi encontrado cleaner oficial; linhas vencidas sem reuso podem permanecer fisicamente armazenadas — limitação registrada em `FINDINGS.csv` e `SECURITY.md`.
- **IND-024:** filtros `from/to` em UTC, intervalo invertido rejeitado, limites inclusivos/exclusivos e query FTS aplicados a posts e boletins publicados; count/page compartilham os mesmos filtros. Adaptação da interface está em tarefa/commit frontend separado `7de3eb7`.
- **OpenAPI:** P-19 exige justificativa e versão nas retiradas de posts e boletins. Testes compararam contrato v1.7 ao OpenAPI gerado pelo Springdoc em runtime, incluindo ausência de campos obrigatórios e `Idempotency-Key` em decisão/retirada de boletins. O POM não possui plugin para gerar/guardar artefato; não foi alegada geração versionada.
- **PIT:** não repetido: alterações não afetam o escopo oficial `analytics.service.*` nem seus testes-alvo. PIT anterior aprovado: 92 mutações, 84 mortas, 0 sobreviventes, força de teste 100%.
- **Graphify:** incremental somente no backend, Graphify 0.9.114, hash `159d1d9`; 3.326 nós, 11.129 relações, 146 comunidades, 84% extraídas/16% inferidas/0% ambíguas.
- **Commits novos:** `cf0d99d` IND-025; `a9b4d82` IND-026; `755f9ec` P-19/OpenAPI; `7215bf5` IND-024; `aa6537e` IND-023 retenção; `159d1d9` stub de teste ajustado após o primeiro Verify identificar chamada incompatível. Commits anteriores para IND-021/022/023: `e686235`, `5d11140`, `b7f9aac`, `5634cb7`. Todos pushes foram confirmados.

## Árvore

Após publicar esta reconciliação documental, deve restar somente `dump.rdb` untracked, que já existia antes e não foi alterado. PIT, M4 e investigações ambientais não foram reabertos.
