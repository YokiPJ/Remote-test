# Contribuindo

Mantenha o escopo original: display próprio e jogo experimental, testes locais autorizados, sem root e sem captura de terceiros.

1. Crie mudanças pequenas e explique o motivo.
2. Rode `bash silent-lab/apkprobe/scripts/test-fast.sh` e `bash silent-lab/apkprobe/build.sh --check`.
3. Rode build unsigned em ambiente limpo; teste físico somente com autorização e bateria em boas condições.
4. Registre condições, commit e métricas medidas. Não declare testes físicos executados pela CI.
5. Revise o diff para não incluir APKs, chaves, logs, vídeos ou dados pessoais.
6. Preserve evidências anteriores, marcando limitações e diferenças entre versões.

Abra PR com resumo, comandos efetivamente executados, resultados e pendências. Veja [segurança](docs/security.md).
