# YOKI Remote-test

Laboratório experimental de renderização e transmissão de um jogo próprio em display virtual Android, sem root. Silent Lab V11 é a prova de conceito validada; não captura a tela de outros aplicativos nem desbloqueia o aparelho.

## Resultados de 17/12/2026

- POCO X3 Pro, Android 13: H.264 por hardware Qualcomm, 1280 × 720.
- V11 com tela bloqueada: 90/90 amostras bloqueadas, 2.597 frames MP4 verificados, 5 partidas, 510 disparos, 54 eliminações registradas, 28,51 FPS de codificação.
- Cliente PC: 2.244/2.244 frames na última amostra, zero descartes reportados; latência mediana final estimada de 111 ms até o canvas, não até o monitor físico.
- Temperatura da bateria: 35,0 °C → 36,2 °C.
- V10: pico de 60 FPS no Chrome do PC. Não equivale a 60 FPS sustentados.

## Compilar

Veja `silent-lab/apkprobe/build.sh`. Requer Android SDK (android.jar, d8, aapt2, apksigner), Java, Node/npm e ADB autorizado. A dependência Three.js é obtida via npm (revisão 187); o script de build publicado ainda precisa de validação em ambiente limpo. Chaves de assinatura locais não são distribuídas.

## Executar

```sh
adb install -r silent-probe-v11.apk
adb shell am instrument -w -e fps 30 -e stream 1 -e seconds 90 com.yoki.silentprobe/.AvcProbe
```

Em outro terminal, enquanto a sessão estiver ativa:

```sh
adb forward tcp:18784 localabstract:yoki_silent_avc_v10
# Abra http://127.0.0.1:18784/ no Chrome do host.
adb forward --remove tcp:18784
```

Use somente com dispositivo próprio e depuração autorizada. Monitore temperatura e bateria; sessões têm duração limitada. O player recebe exclusivamente o display do jogo de teste. O projeto não é um produto final de cloud gaming.

## Escopo deste commit

Fontes Silent Lab V11 e instruções de build. APKs, chaves, logs brutos e dados de dispositivos não incluídos. Os demais experimentos do Virtual Lab ainda não estão neste commit.
