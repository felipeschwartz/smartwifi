# Smart Wifi

🇧🇷 Português · [🇺🇸 English](README.md)

App Android que troca sozinho entre as duas redes Wi-Fi da casa, a de **2,4 GHz** e a de **5 GHz**, conforme o sinal:

- quando o sinal do **5 GHz** (mais rápido) fica fraco, passa para o **2,4 GHz** (alcança mais longe);
- quando o 5 GHz volta a ficar bom, **volta para o 5 GHz**.

O Android, sozinho, costuma ficar preso na rede em que já está ("boa o bastante"), mesmo quando a outra banda é bem melhor. O Smart Wifi corrige isso.

> **Status: versão de teste.** Usada em Galaxy S21 FE, S23 Ultra e S26 (Samsung, One UI). Não foi publicada em nenhuma loja.

> **Idiomas:** o app tem telas em português (Brasil) e em inglês. A documentação principal está em inglês ([README.md](README.md)); este arquivo é a versão em português. O guia da família ([`docs/guia-familia.md`](docs/guia-familia.md)) é só em português.

## Como funciona

Desde o Android 10, um app comum não pode trocar de rede diretamente (`enableNetwork()`, `reconnect()` e similares sempre falham). O que o Android permite é a **API de sugestões de rede** (`WifiNetworkSuggestion`): o app informa as redes, a senha e uma **prioridade**, e o sistema decide.

O app usa isso assim:

1. O usuário cadastra o par de redes (nomes **diferentes**, por exemplo `casa` e `casa5G`).
2. Um **serviço em primeiro plano** acompanha o sinal **só com a tela ligada**.
3. Uma regra decide quando trocar de banda (em `rules/Decider`, código Kotlin puro e testável):
   - sai do 5 GHz quando o sinal fica abaixo de **-75 dBm** por 6 s, **desde que o 2,4 GHz do par apareça na varredura a -80 dBm ou mais** (senão fica no 5 GHz, para não ficar sem Wi-Fi);
   - volta ao 5 GHz quando o sinal visto em varredura chega a **-65 dBm** ou mais por 6 s;
   - respeita um intervalo mínimo de 60 s entre trocas (histerese, para não ficar alternando).
4. Para trocar, o app reenvia as sugestões com a prioridade invertida. O Android reconecta na banda preferida em poucos segundos (há uma queda de 4 a 5 s).

Os limiares e as esperas são ajustáveis na tela **Avançado**.

## Telas

- **Idioma:** português (Brasil) ou inglês. A primeira tela pergunta qual (ou "Automático", que acompanha o idioma do celular); depois dá para mudar pelo botão **Language / Idioma** do painel. Os textos ficam em `res/values/strings.xml` (inglês) e `res/values-pt-rBR/strings.xml`. O log continua em português de propósito, porque o analisador do app lê essas linhas.
- **Primeiro uso:** permissões, cadastro das redes, ajustes finais (troca automática, bateria, redes salvas, "Wi-Fi inteligente").
- **Redes:** depois de salvas, mostra só os nomes; as senhas não são mostradas de novo, e há botões para mudar o nome e a senha de cada rede.
- **Painel:** um cartão para cada rede do par, com cor pelo sinal: verde (bom), amarelo (razoável), vermelho (ruim; no 5 GHz é quando o app passa para o 2,4 GHz). Mostra a rede conectada, o link, por onde a internet sai e a última troca. Quando o app nota algo no próprio histórico (por exemplo, voltas ao 5 GHz que falham com sinal fraco), aparece um cartão **Sugestões** com Aplicar, Ignorar e Desfazer; nada muda sozinho. O analisador também aponta quedas concentradas em um ponto da mesh ou sempre no mesmo horário. Se o Android encerrar o serviço sem o app pedir, o painel mostra um aviso com os passos para a Samsung (bateria sem restrições e apps que nunca entram em repouso).
- **Avançado:** painel técnico, log, botões de teste manual e ajuste dos limiares.

## Requisitos

- Android **12** (API 31) ou mais novo.
- Roteador (ou mesh) com **duas redes de nomes diferentes**, uma em cada banda.
- Testado em celulares **Samsung**. Em outras marcas, deve funcionar, mas não foi verificado.

## Limitações conhecidas

- **Redes salvas atrapalham.** O app não pode esquecer redes salvas no Android (o sistema bloqueia). Com as redes de mesmo nome salvas, o Android ignora as sugestões do app. É preciso esquecê-las nas configurações do Wi-Fi. O app detecta esse caso e avisa no painel.
- **"Wi-Fi inteligente" da Samsung** (trocar para dados móveis quando o Wi-Fi está ruim) manda a internet para os dados móveis. É preciso desativá-lo.
- A troca só acontece com a **tela ligada**.
- Depois de **reiniciar o celular**, o serviço não volta sozinho: o app mostra uma notificação pedindo para abri-lo.
- As **senhas das redes** ficam **criptografadas** no aparelho (AES-256-GCM, com uma chave do Android Keystore que não sai dele) e **fora do backup**. Os nomes das redes ficam em texto.
- O build de lançamento (`release`, assinado, sem a otimização do R8) foi testado em um aparelho com o fluxo completo. A primeira versão, com o R8 ligado, fechava ao abrir, e por isso ele ficou desligado.

## Privacidade

O app **não tem permissão de internet**: nada sai do celular. A permissão de localização é exigida pelo Android para qualquer app ler o nome e o sinal das redes Wi-Fi; o app não usa o GPS e não guarda a posição.

## Instalar

- **Download:** o APK assinado está na [página de Releases](https://github.com/felipeschwartz/smartwifi/releases/latest) (requer Android 12 ou superior).
- Para quem vai **usar**: [`docs/guia-familia.md`](docs/guia-familia.md) (instalação do APK, primeiro uso e ajustes no celular).
- Para quem **distribui** o APK: [`docs/distribuir-apk.md`](docs/distribuir-apk.md).

## Compilar

Requisitos: Android Studio recente, com o SDK do Android instalado, e um celular com a depuração USB ligada (ou um emulador).

```bash
git clone https://github.com/felipeschwartz/smartwifi.git
```

Abra a pasta no Android Studio, espere o Gradle sincronizar e rode no aparelho. O projeto usa Kotlin, Jetpack Compose, `minSdk` 31 e `targetSdk` 37. Evite clonar dentro de pastas sincronizadas (OneDrive, Dropbox), porque o Gradle gera muitos arquivos.

Os testes de unidade (regra de decisão, analisador do log, criptografia e textos dos dois idiomas) são comuns e rodam pelo Android Studio ou com `./gradlew test`. Os testes das telas (`app/src/androidTest`) precisam de um celular ou emulador: botão direito na pasta > Run.

## Estrutura

```
app/src/main/java/top/felipeschwartz/smartwifi/
├── rules/     decisor da troca de banda e detecção de serviço encerrado (Kotlin puro, com testes)
├── analysis/  analisador do log que gera as sugestões (Kotlin puro, com testes)
├── wifi/      leitura da rede, varredura e envio das sugestões
├── service/   serviço em primeiro plano e lembrete após reiniciar
├── i18n/      escolha e aplicação do idioma
├── ui/        telas (Jetpack Compose)
└── AppLog.kt  log em memória e em arquivo
docs/          guia da família e distribuição do APK
viabilidade-tecnica-android.md   análise técnica, decisões e resultados dos testes
```

## Documentação

[`viabilidade-tecnica-android.md`](viabilidade-tecnica-android.md) reúne as restrições do Android, as decisões de projeto e os resultados medidos nos testes, com as fontes oficiais.

## Licença

Todos os direitos reservados. Veja o arquivo [LICENSE](LICENSE). O código está visível para consulta, mas não pode ser copiado, modificado nem distribuído sem autorização por escrito.
