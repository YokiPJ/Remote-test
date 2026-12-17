# Evidências da revisão V11

Data: 2026-12-17 (UTC). Fonte testada: revisão de código do commit f5f41dd7e33f69f345f7f37ec7f137b15206a14b, compilada no staging Termux antes dos ajustes finais de cabeçalhos HTTP, parâmetro FPS da prova GL e classificação de métricas. Esses ajustes finais são validados separadamente pelo build e testes rápidos.

## Build e testes rápidos

Termux ARM, OpenJDK 21.0.13.1 (target Java 8), Node 24.24.0, npm 12.2.3, Android API 33. Build unsigned limpo: 19,26 s; 470.090 bytes; sem diretório temporário remanescente. 25 verificações Java e 11 testes Node passaram na primeira rodada. JDK 8/17 e Linux são alvos de CI, não medições locais.

## Testes físicos da revisão

POCO X3 Pro (M2102J20SG), Android 13, Snapdragon 860 (plataforma SM8150), OMX.qcom.video.encoder.avc. Bateria reportada em condição 2 (GOOD), sem carregamento, 33,5–34,5 °C. Sessões AVC de aproximadamente 6 s, não stress prolongado. Contagens de frames são da execução inteira; FPS é média da janela de amostra.

| Modo | Alvo | FPS médio encoder | Codificados | Enviados / recebidos | Descartes servidor |
| --- | --- | ---: | ---: | ---: | ---: |
| AVC 720p | 30 | 29,61 | 203 | 203 / 203 | 0 |
| AVC 360p | 30 | 29,76 | 207 | 207 / 207 | 0 |
| AVC 360p | 60 | 51,01 | 351 | 291 / 291 | 59 |
| AVC 720p | 60 | 52,25 | 355 | 355 / 355 | 0 |
| AVC 720p sem áudio | 30 | 29,66 | 207 | 177 / 177 | 29 |
| MJPEG 360p (display 720p) | intervalo 80 ms | n/a | n/a | 73 / 73 | 0 |

MP4 AVC validado com MediaExtractor. Todos os testes AVC/MJPEG acima passaram e reportaram liberação do display. Teste de falha injetada após criação do display passou: código de instrumentação 0 esperado, display, codec, superfície e muxer liberados. Prova GL 720p produziu 359 frames em 6 s, com alvo real 60 FPS (a versão testada não respeitou o parâmetro 30 da CLI; corrigido após a medição).

Cliente de teste HTTP validou recebimento, não decodificação ou latência. Não há p95/p99 medidos nesta revisão; não reutilizar os números históricos como se fossem novos. A diferença entre frames codificados e enviados pode envolver inicialização, ausência de cliente ou fim da sessão, além de descartes registrados.

## Limitações

Não foram versionados APK, chaves, logs brutos, IP, IDs de sessão ou gravações. Os JSON gerados permanecem locais e o commit não estava disponível no staging durante a coleta; a associação à revisão acima foi feita posteriormente. A tela estava acordada; bloqueio físico da revisão, reconexão em navegador real, fallback forçado e cenário background ainda precisam de execução específica. Os resultados de tela bloqueada do V11 original estão preservados em [validation.md](validation.md).
