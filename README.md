# YOKI Remote-test

Laboratório privado e experimental para renderizar **um jogo próprio** em um display virtual Android e transmitir exclusivamente o conteúdo desse display. Sem root, sem captura da tela de outros aplicativos e sem contornar o bloqueio. A linha funcional validada fisicamente é Silent Lab V11; V12 Stability está em desenvolvimento, preservando seu escopo.

## Comece aqui

- Android 10/API 29 ou superior; Android 13 é a plataforma originalmente validada.
- Bash, Node.js 20+, npm 9+, JDK 8 ou 17+ para compilar Java 8, Android SDK (plataforma API 33+), d8, aapt2, apksigner; ADB autorizado apenas para testes físicos.
- Linux: instale SDK e build-tools. Termux: ferramentas nativas compatíveis são necessárias; um SDK Linux x86 não roda diretamente em ARM. Defina `ANDROID_JAR` se o SDK não tiver layout convencional.

```sh
cd silent-lab/apkprobe
bash build.sh --check
bash scripts/test-fast.sh
bash build.sh
```

O APK local fica em `build/silent-probe-v11.apk`. O build usa `npm ci` com lockfile, compila os fontes Java 8 e remove o diretório temporário. Não instala nada automaticamente. A assinatura padrão é efêmera; builds distintos podem exigir desinstalar a cópia anterior **manualmente**, ou assinar o APK unsigned com a mesma chave local, fora do repositório. Não use uma chave de produção.

```sh
bash build.sh --unsigned  # artefato não assinado para CI
bash build.sh --debug     # habilita run-as para o mailbox privado; não é o padrão
bash build.sh --clean     # remove somente build/
```

Opções: `ANDROID_SDK_ROOT` ou `ANDROID_HOME`, `ANDROID_JAR`, `ANDROID_BUILD_TOOLS`, `D8`, `AAPT2`, `APKSIGNER`, `JAVAC`, `JAR`. O SDK tools Java pode precisar de JDK 17 mesmo se `JAVAC` apontar para JDK 8.

## Executar em dispositivo autorizado

```sh
adb install build/silent-probe-v11.apk
node scripts/physical.mjs --mode=avc --fps=30 --size=720 --seconds=20
```

Para assistir manualmente, em dois terminais (o limite continua sendo 90 s):

```sh
adb shell am instrument -w -e fps 30 -e stream 1 -e seconds 90 com.yoki.silentprobe/.AvcProbe
# Em outro terminal:
adb forward tcp:18784 localabstract:yoki_silent_avc_v10
# Chrome: http://127.0.0.1:18784/
adb forward --remove tcp:18784
```

MJPEG: use `.WebProbe`, `-e stream 1 -e autoplay 1`, socket `yoki_silent_game_preview_v8`. O mailbox manual permanece opcional em builds debug privados. Veja [validação](docs/validation.md).

## Estrutura

```text
silent-lab/apkprobe/
  src/common/          ciclo de vida, protocolo, captura e configuração
  src/experimental/    prova GL e Activity de teste
  src/instrumentation/ WebView/MJPEG e benchmark AVC
  src/streaming/       servidores locais
  assets/              jogo, player e JSON de configuração
  scripts/             lint, testes rápidos, runner físico e relatórios
  tests/               testes rápidos sem Android
  build/               saída local ignorada pelo Git
docs/                  arquitetura, segurança e evidências
```

## Evidência histórica V11 (17/12/2026)

| Medida | Resultado original |
| --- | --- |
| Dispositivo | POCO X3 Pro, Snapdragon 860, Android 13 |
| Encoder | OMX.qcom.video.encoder.avc, hardware |
| Resolução / alvo | 1280 × 720 / 30 FPS |
| Tela bloqueada | 90/90 amostras |
| MP4 | 2.597 frames verificados; 28,51 FPS médio na amostra |
| Simulação | 5 partidas, 510 disparos, 54 eliminações (contadores originais) |
| Cliente | 2.244/2.244 frames na última amostra |
| Latência | mediana final estimada 111 ms até o canvas |
| Bateria | 35,0 °C → 36,2 °C |

V10: pico reportado de 60 FPS no Chrome do PC, não 60 FPS sustentados. Esses resultados são do código original, não comprovam automaticamente a revisão atual. Consulte [validação](docs/validation.md), [arquitetura](docs/architecture.md), [segurança](docs/security.md) e [contribuição](CONTRIBUTING.md).

Resultados da revisão: [evidências de build e testes físicos](docs/review-evidence.md).

Licença proposta: MIT ([LICENSE](LICENSE)); Three.js mantém sua própria licença MIT. Não distribua chaves, APKs assinados, registros brutos nem vídeos de dispositivos.
