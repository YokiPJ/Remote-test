# Arquitetura e escopo

`Probe` é a prova básica GL/cores/toque próprio, `TestActivity` é uma Activity experimental interna, e `SilentDisplayProbe.java` é a prova histórica de shell (fora do build e não recomendada como execução atual).

`BaseWebProbe` concentra o WebView, allowlist de assets e ciclo de vida; `PrivateDisplay` cria apenas OWN_CONTENT_ONLY e PRESENTATION. `WebProbe` usa ImageReader, `FrameCapture` e MJPEG; `AvcProbe` usa Surface do MediaCodec, drena buffers e valida MP4 com MediaExtractor. Não usa MediaProjection, root ou captura de display físico.

`LocalHttpServer` verifica UID do par (shell 2000 ou UID próprio), limita workers e conexões, valida HTTP via `LocalHttp`. `AvcStream` normaliza Annex B, publica em fila limitada por GOP e envia em worker separado. `MjpegStream` mantém apenas o frame mais recente e verifica dimensões JPEG. Timeout de leitura/progresso e fechamento de sockets evitam espera indefinida. Uma sessão por consumidor; outro recebe 409.

O player usa WebCodecs, parsing incremental de cabeçalho de 13 bytes (uint32 tamanho, int64 PTS em microssegundos, byte keyframe, big-endian), canvas e ressincronização após backlog. A reconexão é explícita; não existe retry infinito. A simulação automatizada, PRNG e marcador estão em `lab-simulation.js`; o motor Three.js permanece em `game.js`. Seed fixa torna escolhas pseudoaleatórias repetíveis, mas não garante física bit a bit devido ao relógio e GPU.

Fallback é opt-in no runner físico, AVC → MJPEG somente após falha e limpeza verificada; o resultado AVC permanece falho. Nenhum fallback captura outra tela.

Configuração central de resolução, FPS, duração, bitrate e limites em `assets/lab-config.json`; constantes de protocolo permanecem no código para validação de compatibilidade.

Na revisão V12 em desenvolvimento, o runner exige bateria presente, descarregando, todas as fontes externas explicitamente desligadas e telemetria completa. A matriz de displays inclui 640×360, 960×540 e 1280×720; a saída MJPEG permanece 640×360 por compatibilidade. O limite de 90 s continua vigente até existir proteção independente do host e validação física.

### V12 — reconexao e parser AVC

O parser incremental usa um cabecalho fixo de 13 bytes e uma alocacao por payload validado, evitando copiar todo o prefixo a cada fragmento. O player inicia uma nova sessao de decoder por tentativa, libera o reader e o decoder, ignora callbacks antigos e permite ate quatro retries com backoff de 250/500/1000/2000 ms. Erros permanentes (WebCodecs/codec indisponivel ou HTTP nao transitorio) nao provocam retries. Pagehide cancela a cadeia. EOF normal e perda na fronteira de pacote ainda sao indistinguiveis no protocolo; por isso EOF aciona retries limitados. firstCanvasMs mede o tempo local da tentativa ate o primeiro desenho, nao latencia do jogo ao monitor. A melhoria de FPS e latencia precisa de benchmark fisico.
