# Smart Wifi — guia de instalação e uso

O Smart Wifi troca sozinho o seu celular entre as duas redes Wi-Fi da casa:

- quando o sinal da rede de **5 GHz** (mais rápida) fica fraco, ele passa para a rede de **2,4 GHz** (alcança mais longe);
- quando você volta para perto do roteador e o 5 GHz fica bom, ele volta para o **5 GHz**.

Isso só acontece com a **tela ligada**. A troca causa uma queda rápida da internet (4 a 5 segundos).

> Esta é uma **versão de teste**, só para celulares Samsung Galaxy com Android 12 ou mais novo. Pode ter defeitos.

## Antes de começar

Você precisa de:

- o arquivo do app (`.apk`), que a pessoa que te passou o app enviou;
- o **nome e a senha das duas redes** da casa (a de 2,4 GHz e a de 5 GHz). Elas precisam ter **nomes diferentes**, por exemplo `casa` e `casa5G`. Digite os nomes exatamente como aparecem no Wi-Fi: letra maiúscula e minúscula fazem diferença.

## 1. Instalar o app

1. Abra o arquivo `.apk` no celular (pelo WhatsApp, Drive, e-mail ou pelo gerenciador de arquivos).
2. O Android vai avisar que não pode instalar apps desse lugar. Toque em **Configurações** e ligue **Permitir desta fonte**. Volte e toque em **Instalar**.
3. Se aparecer um aviso do **Play Protect** ("app não verificado"), toque em **Instalar mesmo assim**. O app não está na loja, por isso o aviso aparece.
4. Se a instalação for **bloqueada** e a tela citar o **Bloqueador automático**: abra **Configurações > Segurança e privacidade > Bloqueador automático** e desligue o que impede instalar apps de fora da loja. Depois instale de novo. (Você pode religar o Bloqueador automático depois.)

## 2. Primeiro uso

O app guia você por três telas.

**Tela 1 — Permissões.** Toque em **Conceder permissões** e aceite tudo:
- Localização: escolha **Precisa** (não "Aproximada") e **Durante o uso do app**. O Android exige essa permissão para qualquer app ler o nome e o sinal das redes Wi-Fi. O app não usa o GPS e não guarda a sua posição.
- Dispositivos Wi-Fi por perto e Notificações: toque em **Permitir**.

**Tela 2 — Suas redes.** Preencha as duas redes:
- Para não errar o nome: conecte o celular à rede, toque no campo do nome e depois em **Usar atual**.
- Para conferir a senha digitada, toque em **Mostrar**.
- Toque em **Salvar**. O Android vai mostrar uma **notificação pedindo para autorizar o app a sugerir redes**. Abra a notificação e toque em **Permitir**. Depois, na tela do app, toque em **Continuar**.

**Tela 3 — Quase pronto.** Faça os quatro ajustes:
1. **Ligue** a **Troca automática**.
2. **Isentar** do limite de bateria: toque no botão e aceite. Sem isso, a Samsung pode desligar o app sozinha.
3. **Esqueça as redes salvas** (veja o passo 3 abaixo). **Este é o ajuste mais importante.**
4. **Desative o "Wi-Fi inteligente"** (veja o passo 4 abaixo) e marque a caixa.

Quando terminar, toque em **Concluir configuração inicial**.

## 3. Esquecer as redes salvas (obrigatório)

Se o celular já tinha as redes da casa salvas, o Android ignora a troca feita pelo app. Por isso é preciso esquecer as **duas** redes:

1. Abra **Configurações > Conexões > Wi-Fi** (ou toque em **Abrir configurações de Wi-Fi** no app).
2. Toque na **engrenagem** ao lado do nome da rede.
3. Toque em **Esquecer**. Faça isso para a rede de 2,4 GHz e para a de 5 GHz.
4. O celular vai se reconectar sozinho, agora pelo app. Na lista do Wi-Fi, a rede passa a aparecer como **"Conectada via SmartWifi"**. Isso é o sinal de que está certo.

## 4. Desativar o "Wi-Fi inteligente" da Samsung (obrigatório)

Esse recurso da Samsung manda a internet para os **dados móveis** quando acha o Wi-Fi ruim, e isso atrapalha o app.

1. Abra **Configurações > Conexões > Wi-Fi**.
2. Toque nos **três pontinhos** no canto e procure **Wi-Fi inteligente** (em algumas versões aparece em **Avançado**).
3. Desligue as opções de **trocar para dados móveis** e de trocar de rede automaticamente.

Os nomes mudam um pouco entre as versões do celular. Se não achar, peça ajuda a quem te passou o app.

## Trocar o nome ou a senha de uma rede depois

Se a senha do Wi-Fi mudar, abra o app, toque em **Redes** e use **Mudar a senha** na rede certa. O mesmo vale para **Mudar o nome da rede**. Por segurança, o app **não mostra** as senhas já salvas: só aceita uma nova. Depois de salvar, o celular pode reconectar em alguns segundos, e o Android pode pedir de novo a autorização para o app sugerir redes: aceite.

## 5. Como saber se está funcionando

Abra o app. O **painel** mostra um cartão para cada rede da casa, com a cor do sinal:

- **Verde:** sinal bom.
- **Amarelo:** sinal razoável.
- **Vermelho:** sinal ruim. No 5 GHz, é o ponto em que o app passa para o 2,4 GHz.

O cartão da rede em que você está mostra **"conectada agora"**. O painel também mostra se a **Troca automática** está ligada e a **última troca** feita. Uma notificação fixa, **"Smart Wifi ativo"**, aparece no topo do celular enquanto o serviço funciona. Não precisa deixar o app aberto.

## 6. Depois de reiniciar o celular

O app não liga sozinho. Quando o celular terminar de ligar, aparece a notificação **"Smart Wifi parado"**. **Toque nela** para abrir o app e reativar a troca automática.

## 7. Se algo não funcionar

| O que acontece | O que fazer |
|---|---|
| Não troca de rede, ou o painel mostra **"Atenção: rede salva no Android"** | Esqueça as duas redes no Wi-Fi do celular (passo 3). |
| O Wi-Fi está conectado, mas a internet passa pelos **dados móveis** | Desative o "Wi-Fi inteligente" (passo 4). |
| A notificação "Smart Wifi ativo" some | Abra o app. Confira a isenção de bateria na tela **Ajustes da automação**. |
| A troca está lenta ou estranha | Anote a hora e envie o log (veja abaixo). |

## 8. Enviar o log para quem fez o app

Se algo estranho acontecer: abra o app, toque em **Avançado (painel técnico e log)**, role até o fim e toque em **Compartilhar log**. Envie o arquivo e diga que modelo de celular você usa e o que viu, com a hora aproximada.

## Privacidade

- O app **não tem permissão de internet**: nada sai do seu celular.
- A localização é usada só para o Android deixar o app ler as redes Wi-Fi; o app não guarda a sua posição.
- As **senhas das redes ficam guardadas no celular com criptografia** e fora do backup do Google. Mesmo assim, esta é uma versão de teste: instale apenas em celulares seus e de pessoas de confiança.

## Desinstalar

Segure o ícone do app e toque em **Desinstalar** (ou **Configurações > Apps > Smart Wifi > Desinstalar**). Depois, o celular volta a usar as redes como antes. Se quiser, conecte de novo às redes pelo Wi-Fi do celular.
