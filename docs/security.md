# Segurança, privacidade e uso autorizado

Use exclusivamente o próprio dispositivo, próprio jogo e ADB autorizado. O manifesto padrão não solicita permissões, não exporta a Activity, desativa backup, tráfego cleartext de app e debug. O modo `--debug` é explícito, privado e necessário para acessar o mailbox com run-as; não distribua esse APK.

O WebView bloqueia rede externa e acesso a arquivos/content providers, e só serve assets fixos via https://yoki.test. O servidor LocalSocket permite UID shell ou próprio, com HTTP GET restrito a localhost/loopback e rotas permitidas. ADB forward expõe uma porta local no host autorizado: não é autenticação por usuário do host. Não exponha essa porta a LAN/Internet nem use um proxy público. Qualquer processo autorizado no host pode acessar o loopback. O conteúdo é limitado ao display próprio.

Não inclua credenciais, chaves de assinatura, identificadores de aparelho, endereços IP, logs brutos, gravações ou screenshots no Git. APK temporário de CI é unsigned; não publique builds de debug como releases. Relatórios locais são sanitizados, mas revise antes de compartilhar. Encerrar o runner libera forward e recursos; em falha de telemetria, aborta somente o pacote do laboratório. Remova arquivos privados de testes pelo mecanismo normal do app/dispositivo quando não forem necessários.

Nenhum teste deve contornar bloqueio, usar root, desabilitar proteções térmicas, capturar apps de terceiros ou iniciar serviço remoto persistente. Leia [validação](validation.md) para riscos térmicos.
