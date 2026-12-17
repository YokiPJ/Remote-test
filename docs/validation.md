# Validação

## Sem aparelho

Execute `bash scripts/test-fast.sh` em `silent-lab/apkprobe`. Os testes Java usam buffers sintéticos, cabeçalhos HTTP, fila e JPEG; os testes Node verificam fragmentação, métricas, canvas mock, PRNG e automação. Não simulam as APIs Android. O lint checa sintaxe JS/Bash, manifest, presença de arquivos e links Markdown locais. A CI inclui Java 8/17 e build Android unsigned.

## Com aparelho próprio

Instale um APK compatível com sua chave local. Não desinstale apps nem altere segurança automaticamente. O runner não liga/desliga a tela, não carrega o aparelho nem solicita permissões especiais.

```sh
node scripts/physical.mjs --mode=gl --fps=30 --size=360
node scripts/physical.mjs --mode=avc --matrix --seconds=6
node scripts/physical.mjs --mode=mjpeg --fps=30 --size=720 --seconds=10
node scripts/physical.mjs --mode=avc --scenario=locked --seconds=20
node scripts/physical.mjs --mode=avc --scenario=background --seconds=10
node scripts/physical.mjs --mode=avc --scenario=no-audio --seconds=10
node scripts/physical.mjs --mode=avc --inject-failure
node scripts/physical.mjs --mode=avc --fallback
```

Bloqueie o aparelho manualmente antes do cenário locked. Background verifica operação no display próprio, não a visibilidade de outros apps. No-audio desabilita o áudio do próprio jogo, sem interceptar áudio do sistema. O teste de erro injeta falha após criação de recursos e verifica os flags de liberação. Matriz AVC usa 360p/540p/720p e 30/60 FPS. GL aceita os mesmos tamanhos explícitos; sem argumento, conserva o padrão histórico de 480×270. MJPEG preserva a saída 640×360, independentemente do tamanho do display. Não confunda alvos com taxa medida.

O runner verifica temperatura da bateria (<39,5 °C), saúde reportada, carga ≥25%, ausência de carregamento e disponibilidade de telemetria. O limite é conservador para o dispositivo histórico, não garantia de segurança. Pare se houver calor anormal, instabilidade, inchaço ou odor. Nunca rode indefinidamente.

Resultados JSON locais em `results/` (ignorado). Dados incluem data, commit quando disponível, modelo, Android, SoC, encoder, bateria inicial/final, resolução, alvo, FPS médio, contadores e erros categorizados. O cliente HTTP conta pacotes recebidos; **não** afirma decodificação, FPS do monitor ou latência visual. Valores não medidos são null, não zero. PTS duplicado é timestamp repetido, não igualdade visual de imagens.

Para medir latência até o canvas, abra o player em Chrome compatível, sincronize relógios por amostras RTT e passe `?offset=<ms>` (relógio Android menos relógio do cliente). Sem sincronização, descarte a estimativa. O objeto `window.liveStats` contém latências recentes (janela de 120), bytes, frames, keyframes, descartes e PTS duplicados. Use as funções de estatística em `assets/player.js` para média, mediana, P95 e P99. Medição termina no desenho do canvas, não na apresentação física nem na latência input-to-photon. ResetPending é estimativa de frames enfileirados descartados.

## Evidência anterior à revisão

Commit original `39fe9cb502d14a6ca8558cbfd1cb8ab303c40a39`, V11, POCO X3 Pro / Android 13 / Snapdragon 860: 90 s bloqueado, 2.597 frames MP4, 28,51 FPS médio, 54 eliminações registradas, 510 disparos, cinco partidas; 2.244 frames recebidos/decodificados na última amostra de PC; latência final mediana estimada 111 ms, P95 final 161 ms, bateria 35,0 → 36,2 °C. São medidas históricas, não execução da CI; logs brutos/IDs foram mantidos fora do Git. Condição de carga não foi registrada de forma confiável no teste original. V10 60 FPS foi pico, não sustentação. Não há teste de várias horas nem medição física do monitor.

## V12 Stability — primeira etapa (17/12/2026)

O guard do runner rejeita telemetria ausente, estado de bateria desconhecido, fontes de energia inconsistentes, bateria ausente, nivel fora de 25–100% ou temperatura fora de 0–39,5 °C (limite superior exclusivo). O fallback exige opt-in e limpeza confirmada; `--mode=avc --inject-failure --fallback` permite testar a transicao, preservando o resultado de falha AVC e exigindo sucesso do MJPEG para aprovar a combinacao.

Validacao local: 25 checks Java, 13 testes Node e lint aprovados. O novo guard recusou iniciar uma sessao no Android 13 durante carregamento (exit 1, sem processo ou display do laboratorio detectado). Fallback combinado ainda nao exercitado em aparelho nesta etapa; nenhuma nova medicao de FPS ou latencia. O APK permanece V11. Sessões acima de 90 s e reconexão prolongada continuam pendentes.

### Matriz V12 em desenvolvimento

960×540 foi acrescentado à configuração do display, ao probe GL e ao runner. A resolução explícita 360 do probe GL agora corresponde a 640×360; a opção histórica sem tamanho permanece 480×270. O runner distingue a mensagem de falha injetada de falhas não relacionadas. A matriz estendida ainda precisa de validação física. Não foi instalado um novo APK.

### Evidencia de tela bloqueada (V12)

AVC e MJPEG agora amostram PowerManager e KeyguardManager no inicio, durante a sessao e ao final. O runner exige pelo menos duas amostras e igualdade entre total, nao interativas e bloqueadas; a ausencia de telemetria nao aprova o teste. Sao amostras discretas, nao prova de estado continuo entre elas. O APK novo precisa ser instalado antes do teste; GL nao oferece essa evidencia e o runner rejeita o cenario locked nesse modo. Nenhuma configuracao de tela ou bloqueio e alterada. A sessao fisica permanece pendente enquanto o dispositivo esta carregando; a protecao da bateria nao foi relaxada.

### Novos testes de reconexao e fragmentacao

O teste Node usa servidor HTTP em loopback real: responde 409, encerra a segunda resposta com pacote incompleto e envia um keyframe completo na terceira tentativa. Ha testes adicionais de fragmentacao de 1 MiB, truncamento, limite de retries, falha permanente e cancelamento durante backoff. Esses testes nao usam decoder real nem rede ADB, e nao substituem a validacao fisica V11 nem a regressao da V12.

### V12 runner: desconexoes deliberadas e fallback fisico (17/12/2026)

O runner suporta --reconnects=1..3 em sessoes de streaming de pelo menos 12 s. Cada desconexao deliberada ocorre apos 30 pacotes AVC ou 10 JPEGs; a nova conexao exige primeiro pacote keyframe no AVC. O relatorio distingue numero de conexoes, retries, bytes recebidos e tempo ate primeiro pacote de cada tentativa bem-sucedida (nao inclui retries anteriores nem decodificacao). O limite termico e o bloqueio durante carregamento continuam intactos.

Evidencia nova, com APK V11 instalado e runner V12 em desenvolvimento: AVC 720p30 durante 20 s, duas desconexoes deliberadas, tres conexoes, seis retries, 458 pacotes recebidos, 578 amostras MP4 verificadas, 27,53 FPS de codificacao na janela de amostra, 20/20 amostras bloqueadas reportadas pelo APK antigo. Tempos do primeiro pacote nas tentativas bem-sucedidas: 175/337/432 ms. Vinte descartes reportados pelo servidor, nao zero. Em seguida a falha deliberada AVC liberou display/codec/surface/muxer e acionou MJPEG: 93/93 frames recebidos, zero descartes, saida 0 do comando combinado. Temperaturas 32,5 -> 32,5 C e 32,2 -> 32,2 C, sem carregamento; nenhum processo, display ou forward do laboratorio detectado apos a sessao. Evidencia sanitizada em docs/benchmarks/v12-runner-v11-reconnect-fallback.json. Nao e validacao do APK V12, decodificacao no Chrome ou prova de ausencia de vazamentos prolongados.

O manifest candidato agora identifica versionCode 12 / versionName 2.1. Build unsigned local aprovado; nome historico do artefato mantido para compatibilidade com CI. Assinatura/instalacao local nao concluida nesta rodada.
