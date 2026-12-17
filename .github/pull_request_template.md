## O que muda
<!-- Uma ou duas frases. Se for regra de negócio, cite a spec (specs/... ou specsPAST/...). -->

## Spec e critérios de aceite
- Spec:
- Critérios cobertos por teste:

## Como foi verificado
- [ ] `./mvnw verify` local passou (testes, cobertura, PMD, CPD, SpotBugs, Spotless)
- [ ] Testes escritos a partir dos critérios de aceite, antes da implementação

## Checklist do revisor (humano)
- [ ] Li o diff dos **testes** antes do diff de produção
- [ ] Nenhum teste apagado, `@Disabled` ou asserção enfraquecida sem justificativa escrita
- [ ] Nenhum `catch` vazio ou `catch (Exception e)` engolindo erro
- [ ] Nenhum piso de gate rebaixado (cobertura, PIT, regras de lint, `.trivyignore`)
- [ ] Nenhum segredo, número de telefone ou dado pessoal no diff
- [ ] Consigo explicar a mudança com minhas próprias palavras
