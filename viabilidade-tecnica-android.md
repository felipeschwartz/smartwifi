# Smart Wifi — Viabilidade técnica no Android

Registrado em 30/11/2026
Concorrente analisado: SmartWiFiSelector

> Nota: este arquivo foi recriado a partir do histórico da conversa. A versão original (com as 8 hipóteses completas e a seção "Desenho do app") não estava no repositório. Os trechos marcados com **[RECONSTRUIR]** precisam ser refeitos.

## Concorrente: SmartWiFiSelector

* Play Store: https://play.google.com/store/apps/details?id=com.tartar.strongestwifi
* Troca para a rede com sinal mais forte (RSSI), com limiar configurável (ex.: ~20% mais forte), intervalo de scan ajustável, exclusão de redes, preferência por 5 GHz, modo sono e fallback para dados móveis.
* App pago, com trial de 7 dias, cerca de 1,13 mil avaliações; última atualização em 23/07/2022.
* Problemas relatados: parou de trocar sozinho em aparelhos mais novos e o gerenciador de bateria mata o serviço em segundo plano.
* Lacuna: decide só pelo sinal, não pela qualidade real da conexão.

## Restrições do Android (2026)

### 1. App comum não troca de rede diretamente

* Desde o Android 10, a configuração manual da lista de redes Wi-Fi é restrita a apps de sistema e DPCs (device owner/profile owner).
* `enableNetwork()`, `disableNetwork()`, `reconnect()`, `disconnect()`, `removeNetwork()` e `reassociate()` sempre retornam `false` para apps com target 29+.
* `setWifiEnabled()` também retorna `false`; o recomendado é abrir o painel de configurações (`Settings.Panel.ACTION_WIFI`).
* Desde 31/08/2026, apps novos e atualizações no Google Play precisam ter target Android 16 (API 36). Não dá para usar um target antigo como atalho.

### 2. Alternativa: API de sugestões (`WifiNetworkSuggestion`)

* O app informa credenciais e prioridades (`setPriority`, `setPriorityGroup`), mas quem escolhe é o sistema.
* O usuário aprova o app (por app, não por rede): no Android 11+ aparece uma caixa de diálogo com o app em primeiro plano ou uma notificação em segundo plano.
* O app precisa da senha da rede; não consegue ler as redes que o usuário já salvou.
* Se o usuário se desconectar manualmente de uma rede sugerida, ela deixa de ser considerada para conexão automática por um tempo.
* **Prioridade: quanto MAIOR o número, maior a prioridade (0 é a menor).** Confirmado na documentação oficial em 01/12/2026. Antes este documento dizia o contrário (erro). `setPriority` existe desde a API 29; `setPriorityGroup` desde a API 31.
* **minSdk 31 (Android 12)**: decisão mantida, mas o motivo anterior estava errado (`setPriority` não exige API 31). Confirmar a versão do Android do S20 FE (saiu com Android 10).

### 3. Limites de varredura (scan)

* Em primeiro plano: rajada de até 4 varreduras e, depois, cerca de 1 a cada 30 s. Quando há limitação, o Android devolve os resultados anteriores em vez de dar erro.
* Em segundo plano: varreduras completas só algumas vezes por hora; o Android Vitals considera excessivo mais de 4 por hora.
* Dá para ouvir passivamente o broadcast `SCAN_RESULTS_AVAILABLE_ACTION` (varreduras feitas por outros apps ou pelo sistema).
* Exige permissão de localização; em segundo plano, também `ACCESS_BACKGROUND_LOCATION` e serviço em primeiro plano.

### 4. Medição de performance

* Só dá para medir latência, perda de pacotes e vazão da rede conectada no momento.
* De redes onde o aparelho não está conectado, só se obtém o sinal (RSSI) via varredura.

## Direções possíveis

1. Monitorar continuamente a qualidade da conexão atual (latência, perda, vazão).
2. Quando a qualidade cair: (a) ajustar a prioridade das redes cadastradas no app via sugestões, ou (b) notificar o usuário e abrir o painel de Wi-Fi para trocar com um toque.
3. Diferencial: histórico de desempenho por rede/BSSID (por horário, por local) e, eventualmente, dados compartilhados entre usuários, para decidir por qualidade real e não só pelo sinal.
4. Stack: em React Native/Expo, a parte de Wi-Fi exige módulo nativo em Kotlin (development build; não funciona no Expo Go).
5. iOS: ainda mais restrito; não permite listar as redes próximas.

## Decisões (30/11/2026)

* **Plataforma:** só Android. Uso próprio e da família; Play Store fica para depois.
* **Redes:** cada rede 5 GHz tem seu par 2,4 GHz com nomes diferentes (ex.: `schwartz` e `schwartz5G`). Isso é uma regra do app e dispensa a distinção por BSSID.
* **Mesh:** a rede da casa é mesh. Cada nó tem seu BSSID, mas o nome por banda é o mesmo. O app decide só entre 5 GHz e 2,4 GHz; a troca entre nós é do roaming do sistema. Registrar o nó atual no histórico.
* **Troca:** automática, pela API de sugestões. Plano B: notificação + painel de Wi-Fi.
* **Regra:** sai do 5 GHz quando o sinal chega a ~1 ou 2 barras, mesmo com a conexão funcionando. Usar dBm, não barras.
  * Histerese: sai abaixo de -75 dBm, volta acima de -65 dBm (palpites, a calibrar), exigindo que a condição se mantenha por alguns segundos.
  * Não comparar RSSI entre bandas; olhar o 5 GHz isoladamente.
  * A volta ao 5 GHz depende do RSSI de varreduras, então tende a ser mais lenta que a ida.
* **Tela:** o app só age com a tela ligada. Ligou a tela, varre, e se o 5 GHz estiver com bom sinal, troca. Para receber o aviso de tela ligada, o app precisa de serviço em primeiro plano (notificação fixa).
* **Linguagem:** Kotlin nativo, minSdk 31. Pacote sugerido: `com.felipeschwartz.smartwifi`.
* **Aparelhos de teste:** Galaxy S23 Ultra, S26, S21 FE e S20 FE (começar por S23 Ultra ou S26).
* **Ambiente:** Android Studio no Linux; projeto fora de pastas sincronizadas. A pessoa cria o esqueleto no Android Studio, o código é escrito por aqui.

## Hipóteses do protótipo (a confirmar nos aparelhos)

Respostas do Felipe, tratadas como hipóteses e não como fatos:

1. Subir a prioridade de `schwartz` faz o sistema sair do `schwartz5G` mesmo com a conexão ainda funcionando (sinal fraco, 1 ou 2 barras).
2. Com a tela apagada, nada acontece; com a tela ligada, a troca ocorre após a varredura.
3. As redes já salvas no sistema não atrapalham (risco: podem ter preferência sobre as sugestões).
4. A One UI suspende o app em segundo plano (provável; mitigar com isenção da otimização de bateria e serviço em primeiro plano).

**[RECONSTRUIR]** As outras 4 hipóteses da versão original não estão no histórico.

## Desenho do app

**[RECONSTRUIR]** A seção original cobria: conceitos (par de redes, estado atual, preferência, regra com histerese; maior número = maior prioridade), telas (Início, Redes, Regras, Diagnóstico com log exportável, Permissões), componentes (monitor da rede atual, leitor de varredura, enviador de sugestões, decisor puro e testável, serviço em primeiro plano reagindo à tela ligando), fluxo da automação, permissões (tipo do serviço em primeiro plano a confirmar) e quatro fases (sondagem manual, automação, medição de qualidade real, acabamento).

## Primeiro protótipo

* Tela para cadastrar um par de redes (2,4 GHz e 5 GHz) com senha
* Pedido de permissão de localização e aprovação das sugestões
* Painel ao vivo com banda, RSSI e velocidade do link da rede atual
* Botão manual para alternar a prioridade entre as redes

A regra automática e o serviço de "tela ligada" ficam para a segunda rodada.

## Resultados com a prioridade corrigida (01/12/2026, Galaxy S23 Ultra ou S26, sinal forte)

Só as sugestões do app estavam em jogo (redes salvas esquecidas; o Wi-Fi do Samsung mostrava "Connected via SmartWifi").

* Em 6 de 6 envios de prioridade, o celular foi sozinho para a banda preferida em 4 a 5 s (11:09:30 a 11:10:45), sempre com o evento de conexão por sugestão e estado COMPLETED.
* A conexão ao 5 GHz por sugestão funciona (senha e segurança corretas, link de 1080 a 1200 Mbps).
* Cada troca tem uma queda de cerca de 3 a 4 s ("Desconectado"), porque o app remove todas as sugestões e as reenvia. Não se sabe se dá para mudar a prioridade sem derrubar a conexão.
* Todos os testes foram com sinal forte nas duas bandas (-27 a -43 dBm). Falta testar com o 5 GHz fraco (perto de -75 dBm).
* Conectar a uma rede manualmente nas configurações salva a rede de novo e pode anular as sugestões. Testes devem evitar conexão manual.

Próximos testes: 5 GHz fraco com "Priorizar 2,4 GHz" (a troca acontece?), 5 GHz fraco com "Priorizar 5 GHz" (o sistema fica preso no 5 GHz fraco?), e mudança de prioridade sem remover as sugestões.

### Teste com o 5 GHz fraco (01/12/2026, 11:14 a 11:22)

* O celular ficou no 5 GHz a -75, -77 e -82 dBm por cerca de 4 min, com o 5 GHz preferido e o 2,4 GHz disponível a -64 dBm. O sistema não saiu por conta própria. O link caiu de 1200 Mbps (-39 dBm) para 34 Mbps (-82 dBm).
* "Priorizar 2,4 GHz" nesse ponto levou o celular ao 2,4 GHz em 11 s (11:18:42 a 11:18:53), passando por ASSOCIATING e ASSOCIATED.
* "Priorizar 5 GHz" num ponto fraco (5 GHz a -71 dBm no nó mais próximo, -83 no outro): o sistema reconectou no 2,4 GHz (-65 dBm) em 14 s. A prioridade é uma preferência; o sistema recusa um 5 GHz fraco demais. Amostra única.
* Voltar ao 5 GHz sozinho, estando perto do nó com o 5 GHz preferido: ainda não comprovado (a captura foi poucos segundos depois da chegada).
* Com sinal ruim a troca é mais lenta (11 a 14 s) do que com sinal forte (4 a 5 s).

### Automação e escolha entre Wi-Fi e dados móveis (01/12/2026, 13:57 a 14:05)

* A automação funcionou nos dois sentidos: saiu do 5 GHz a -78 dBm depois de 10 s (14:03:22) e conectou no 2,4 GHz em 4 s (14:03:26); voltou ao 5 GHz com o 5 GHz visto a -54 dBm depois de 16 s (14:05:10) e conectou em 5 s (14:05:15). Antes, em outra rodada, a saída levou 14 s com sinal pior.
* O Wi-Fi 2,4 GHz continuou conectado, mas o Android passou o tráfego para os dados móveis: às 14:03:42 a internet passou a sair pelos dados móveis com o Wi-Fi ainda conectado e validado pelo Android (nenhuma linha "Desconectado" entre 14:03:26 e 14:05:10); voltou ao Wi-Fi às 14:04:36. O mesmo aconteceu às 14:01:45, ainda no 5 GHz a -68/-74 dBm.
* Quem decide por onde a internet sai (Wi-Fi ou dados móveis) é o sistema, não a API de sugestões. Não se sabe se é a pontuação de rede do Android ou um recurso da Samsung (algo como trocar para dados móveis quando o Wi-Fi está instável). A confirmar desativando o recurso e repetindo o teste.
* O app não tem como forçar o uso do Wi-Fi. Pode apenas mostrar o que está acontecendo (painel "Internet sai pelo" e "Wi-Fi validado pelo Android").

### Com o "Wi-Fi inteligente" da Samsung desativado (01/12/2026, 14:10 a 14:13)

* O usuário desativou o recurso "Wi-Fi inteligente" da One UI antes desta rodada.
* Depois de conectar no 2,4 GHz (14:12:04, validado às 14:12:10), a internet ficou no Wi-Fi por cerca de 63 s, até o app voltar ao 5 GHz (14:13:17). Nenhuma troca para dados móveis. Na rodada anterior (recurso ligado), a internet saiu do Wi-Fi 14 s depois de conectar no 2,4 GHz.
* É uma rodada só; falta repetir algumas vezes para confirmar. Se confirmar, o app deve orientar o usuário a desativar esse recurso, e a instalação deve incluir esse passo.
* Tempos nesta rodada: saída do 5 GHz fraco (-82 dBm) em cerca de 8 s até conectar no 2,4 GHz, internet validada 14 s depois do disparo; volta ao 5 GHz em 4 s, validada 6 s depois.

## Resultados dos testes (30/11/2026, Galaxy S23 Ultra ou S26, protótipo)

Observações do log do protótipo. Onde há dúvida, está dito. Nada aqui é conclusão final.

> **Atenção:** todos os testes abaixo, até 01/12/2026, usaram a prioridade ao contrário. O app mandava 0 para a banda preferida, mas na API 0 é a MENOR prioridade. Os botões "Priorizar 2,4 GHz" e "Priorizar 5 GHz" davam, na prática, prioridade à banda oposta. Em 5 de 5 reenvios de sugestões o sistema conectou na banda oposta à que o app dizia preferir, o que bate com isso. Os resultados precisam ser refeitos com a numeração corrigida (commit de 01/12/2026). Conclusões abaixo sobre "a prioridade não manda" ficam suspensas até lá.

**Função principal (voltar ao 5 GHz sem barrar o 2,4 GHz)**
* Sem sugestões do app, o celular ficou no 2,4 GHz (-36 dBm) por mais de 1,5 min perto do nó, mesmo com o 5 GHz forte (~-40 dBm). Esse é o problema que o app deve resolver.
* Depois de "Priorizar 5 GHz", o celular passou para o 5 GHz em cerca de 40 s (17:38:38 para 17:39:24). Não está provado que foi pela sugestão: o evento de conexão por sugestão não apareceu (ver erro abaixo).

**Sinal fraco**
* Com o 5 GHz a -73/-74 dBm e o 2,4 GHz priorizado, o celular ficou no 5 GHz por mais de 2 min. Só trocou para o 2,4 GHz cerca de 20 s depois de "Remover sugestões", e a causa não ficou clara (a remoção ou o sinal ter piorado). Só a prioridade provavelmente não tira o celular de um 5 GHz fraco.
* Com o 5 GHz priorizado, o celular ficou nele a -70/-72 dBm e não deixou o 2,4 GHz entrar. Risco: priorizar o 5 GHz o tempo todo barra o 2,4 GHz. A regra deve baixar a prioridade do 5 GHz quando o sinal dele enfraquecer.

**Remover e reenviar sugestões**
* Derruba a conexão atual e o sistema reconecta na banda oposta (2 amostras: 17:41:09 e 17:41:29). Pode ser uma alavanca de troca rápida. Precisa de mais amostras.

**Outras observações**
* Roaming entre os nós da mesh funciona pelo sistema, mesmo a -70 dBm.
* O 2,4 GHz mostra sinal 13 a 15 dB mais forte que o 5 GHz no mesmo nó. Não comparar entre bandas.
* Em trocas de rede aparecem leituras transitórias (nome oculto, BSSID vazio ou 00:00..., RSSI -127). O decisor deve ignorá-las.
* Alternância rápida entre bandas (5 vezes em 25 s, 17:39:42 a 17:40:06) sem toque nos botões: a regra precisa de histerese e de tempo mínimo.
* O app aparece como autorizado a sugerir redes (a lista do sistema mostra as sugestões), mas nenhum aviso de aprovação apareceu na rodada 1.
* "Ver sugestões do sistema" lista as sugestões guardadas (Android 13+).

**Erro corrigido no protótipo:** o evento "conectou por sugestão" não chegava porque faltava `setIsAppInteractionRequired(true)`. Corrigido na branch; ainda não testado.

**Pendente**
* Repetir o teste de voltar ao 5 GHz com o evento ativo (3 repetições).
* Rodada 2: só as sugestões do app, sem as redes salvas no sistema. O usuário já a fez, mas o resultado ainda não foi analisado.
* Testar a alavanca de remover/reenviar sugestões como troca forçada.
* Botões "Priorizar 2,4 GHz / 5 GHz" são ferramentas de teste e não existem no app final.

## Serviço em segundo plano (01/12/2026, ainda não testado no aparelho)

* `WifiGuardService`: serviço em primeiro plano (tipo `location`) com notificação fixa. Escuta o aviso de tela ligada/apagada; com a tela ligada roda a regra a cada 2 s (varredura a cada 30 s), com a tela apagada fica em espera. Ao ligar a tela a espera do decisor recomeça do zero.
* Limiares e o estado "automação ligada" ficam gravados no aparelho; o serviço os lê. A tela só liga/desliga o serviço e mostra o log compartilhado.
* Permissões novas: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. A tela tem botão para pedir a isenção da otimização de bateria.
* Pontos a verificar: se a One UI suspende o serviço mesmo com a isenção; se a varredura e a leitura da rede funcionam com o app em segundo plano; se o serviço sobrevive à tela apagada por horas; religar depois de reiniciar o celular só acontece ao abrir o app (inicialização automática ainda não implementada). Correção em 01/12/2026, conferida na documentação oficial: o tipo `location` NÃO está na lista de tipos bloqueados em BOOT_COMPLETED (Android 15: dataSync, camera, mediaPlayback, phoneCall, mediaProjection, microphone), mas um serviço `location` não pode ser criado com o app em segundo plano (caso do boot) a menos que o usuário tenha concedido ACCESS_BACKGROUND_LOCATION ("Permitir o tempo todo"). Ou seja: é possível iniciar pelo boot, desde que a localização esteja liberada o tempo todo. A documentação consultada não trata de varredura de Wi-Fi nem de RECEIVE_BOOT_COMPLETED.

### Serviço em segundo plano: primeiro teste (01/12/2026, 14:25 a 14:29, Galaxy S23 Ultra ou S26)

* Permissões concedidas, app isento da otimização de bateria, automação ligada às 14:26:26.
* O serviço acompanhou a tela: em espera às 14:26:55 e 14:28:36 (tela apagou), ativo às 14:27:57 e 14:29:10 (tela ligou).
* Saída do 5 GHz fraco: tela ligou às 14:27:57; às 14:28:07 (10 s depois, com o 5 GHz a -82 dBm) a regra decidiu; conectou no 2,4 GHz às 14:28:13 (6 s) e a internet ficou validada pelo Wi-Fi às 14:28:17.
* Volta ao 5 GHz: tela ligou às 14:29:10; às 14:29:30 a regra decidiu (5 GHz visto a -35 dBm por 16 s); conectou às 14:29:34 e a internet ficou validada às 14:29:36.
* O evento de conexão por sugestão passou a ser registrado pelo serviço.
* A espera recomeça do zero quando a tela liga (a primeira decisão sai 10 a 20 s depois de ligar a tela).
* Informado pelo usuário: antes de se afastar do roteador, o app foi fechado por completo (removido dos recentes); a notificação continuou ativa e as trocas acima aconteceram com o app fechado. O app só foi reaberto longe do roteador para olhar o sinal.
* Não verificado: notificação por longos períodos, tela apagada por horas, reinício do aparelho.

### Log em arquivo (01/12/2026, ainda não testado no aparelho)

* O log é gravado também em arquivo (`smartwifi.log`, girado em 512 KB; o anterior fica em `smartwifi.log.1`) e recarregado quando o app abre. Cada início de processo registra a linha `PROCESSO: o app iniciou (processo novo)`: se aparecer no meio do dia sem o usuário ter aberto o app, o Android encerrou o processo (é o sinal de que a Samsung matou o serviço).
* Botões "Compartilhar log" (envia o arquivo completo por `FileProvider`) e "Limpar log".

### Esperas ajustáveis (01/12/2026)

* As esperas para sair do 5 GHz fraco e para voltar ao 5 GHz bom passaram a ser ajustáveis na tela (segundos) e a ter padrão menor: 6 s para sair e 6 s para voltar (antes 10 s e 15 s). Intervalo mínimo entre trocas continua 60 s.
* A volta ao 5 GHz ainda depende de uma varredura recente (3 a 5 s, limitada pelo Android); a saída usa o sinal da conexão atual e não precisa de varredura.

### Lembrete após reiniciar o celular (01/12/2026, ainda não testado no aparelho)

* Em vez de iniciar o serviço sozinho no boot (exigiria a localização "o tempo todo"), o app recebe `BOOT_COMPLETED` e, se a automação estava ligada, mostra uma notificação "Smart Wifi parado: toque para abrir o app". Ao abrir o app, a tela religa o serviço (como já fazia) e o lembrete é removido.
* Registra no log a linha `BOOT: ...`. Sem a permissão de notificações o aviso não aparece (fica registrado no log).
* Limitação: a troca automática só volta depois que o usuário toca na notificação. A Samsung pode impedir o recebimento do aviso de reinício se o app estiver em "apps em suspensão".

### Teste de 22 h 48 min com o app fechado (01/12 14:39 a 02/12 13:27, Galaxy S23 Ultra ou S26)

Condições: serviço em segundo plano ligado, app fechado e isento da otimização de bateria, esperas de 6 s, limiares -75 e -65 dBm, versão com log em arquivo (sem o lembrete de reinício). Log de 146 linhas.

* **O processo não foi encerrado em nenhum momento**: só uma linha `PROCESSO:` (a do início, às 14:39:20). Nenhum erro, varredura negada ou falha de sugestão no log. Isso responde à principal dúvida sobre a Samsung matar o serviço: não matou nas 22 h 48 min do teste, incluindo um período de 7 h 43 min com a tela apagada (22:17 a 06:00).
* O serviço acompanhou a tela: 62 sessões de tela ligada (254,6 min no total, a maior com 31,2 min); 5 delas com menos de 6 s (a tela acende e apaga, por exemplo por notificações), 57 com 6 s ou mais.
* **4 trocas automáticas em ~23 h**, todas bem-sucedidas, com o evento de conexão por sugestão em 3 a 7 s depois do pedido: 22:07:27 saída do 5 GHz (-78 dBm, tela ligada havia 228 s); 06:04:05 volta ao 5 GHz (-54 dBm, 11 s depois de ligar a tela); 08:03:49 saída (-84 dBm, 16 s depois de ligar a tela); 08:20:26 volta (-58 dBm, 7 s depois de ligar a tela).
* Dois eventos de conexão por sugestão com a tela apagada e sem decisão do app (17:10:59 e 10:28:15): o próprio sistema reconectou usando as sugestões do app.
* **Lacuna do log**: o serviço só registra decisões. As linhas de conexão (rede, banda, sinal, internet validada) vêm só da tela e só aparecem com o app aberto. Por isso não dá saber a que banda o sistema conectou nos dois eventos com a tela apagada, nem o sinal ao longo do dia.
* Informado pelo usuário: nenhum problema notado durante o dia (sem quedas, trocas indesejadas ou lentidão). Bateria (tela "Battery activity" da Samsung, 01/12): SmartWifi 1,3% do consumo do dia (uso diário total de 98%, tela ligada 4 h 51 min), com 11 min de tela do próprio app. Esse dia inclui os testes manuais com o app aberto, então o custo do serviço sozinho é menor. Em 02/12 o app não aparece na lista. Para comparação no mesmo dia: Black Deck 15,3%, Instagram 5,7%, Maps 4,6%, Google 1,2%.

### Registro de rede pelo serviço (02/12/2026, ainda não testado no aparelho)

* O serviço passou a registrar as mudanças de conexão mesmo com o app fechado e com a tela apagada, usando os avisos do próprio Android (`NetworkCallback`), sem varredura nem consulta periódica: linhas `REDE: <rede> em <banda>, <sinal> dBm, bssid ..., link ... Mbps, internet validada/NÃO validada` (só quando rede, banda, nó ou validação mudam), `REDE: Wi-Fi desconectado.` e `INTERNET: agora sai pelo Wi-Fi/dados móveis.`
* Com o serviço rodando, a tela deixa de registrar as mesmas linhas (para não duplicar). Sem o serviço, a tela continua registrando como antes.

### Tela amigável (02/12/2026, ainda não testada no aparelho)

* **Tela inicial**: cartão grande com o estado ("Wi-Fi 5 GHz, Schwartz_5G, sinal bom (-48 dBm)"; aviso quando a internet está saindo pelos dados móveis), interruptor "Troca automática", "Última troca" (gravada pelo serviço) e uma lista "Para funcionar bem": redes configuradas, permissões, isenção de bateria e confirmação de que o "Wi-Fi inteligente" da Samsung foi desativado.
* **Tela de redes**: cadastro do par com validação (nomes diferentes, senha WPA2 de 8 a 63 caracteres) e atalho "Usar a rede conectada agora" para evitar erros de maiúsculas e minúsculas.
* **Avançado**: o painel técnico anterior, com o log e os botões de teste, acessível por um botão na tela inicial.
* Rótulos de sinal (excelente, boa, regular, fraca): 5 GHz a partir de -55, -65 e -75 dBm; 2,4 GHz a partir de -60, -70 e -80 dBm. São valores iniciais, sem calibração.
* Ainda sem ícone e nome definitivos, sem tema próprio e sem criptografia das senhas.

### Primeiro uso: permissões antes das redes (02/12/2026, sugestão do usuário; ainda não testado)

* No primeiro uso o app abre numa tela de **permissões** (localização precisa, dispositivos Wi-Fi por perto e notificações), antes do cadastro das redes, porque sem elas o atalho "Usar a rede conectada agora" não funciona. Se o usuário negar, a tela oferece abrir as configurações do app ou continuar mesmo assim.
* Ao salvar as redes (e também ao conceder as permissões, se as redes já existirem), o app envia ao Android as duas redes como sugestões com **preferência pelo 5 GHz**, e avisa que o Android pode pedir autorização para sugerir redes.
* Observado pelo usuário: no S21 FE a depuração USB ficou bloqueada ("Bloqueado pelo Bloqueador automático", o Auto Blocker do One UI) até desligar a opção de comandos por cabo USB em Segurança e privacidade. O mesmo recurso pode barrar a instalação de um APK de fora da loja nos celulares da família.

### Fluxo de configuração e painel (02/12/2026, sugestões do usuário; ainda não testado)

* **Fluxo do primeiro uso**: permissões, depois redes (com botão Mostrar/Ocultar nas senhas), depois uma **tela intermediária "Quase pronto"** com o interruptor da troca automática, a isenção da bateria e a confirmação do "Wi-Fi inteligente" da Samsung, terminando no botão **"Concluir configuração inicial"**. Depois disso o app abre direto no painel. Quem já tinha redes e automação ligada antes desta versão pula a configuração inicial. A tela intermediária também abre depois, pelo botão "Ajustes da automação" do painel (com o botão "Voltar").
* **Painel**: banner "Rede conectada" (nome, banda, sinal em dBm, rótulo do sinal, velocidade do link, ponto de acesso, por onde a internet sai) e, abaixo, um cartão para cada rede do par (5 GHz e 2,4 GHz) com o sinal ao vivo (da conexão ou da varredura), "visto há X s" e o aviso de que o app troca de banda quando o 5 GHz está ruim. Também mostra se a troca automática está ligada e a última troca.
* **Cores**: verde (bom), amarelo (razoável), vermelho (ruim). 5 GHz usa os mesmos limiares da regra: bom a partir do limite de volta (-65 dBm), razoável até o limite de saída (-75 dBm), ruim abaixo dele, que é quando o app passa para o 2,4 GHz. 2,4 GHz: bom a partir de -70 dBm, razoável até -80 dBm, ruim abaixo disso (cortes iniciais, sem calibração).
* O painel pede varredura a cada 30 s apenas quando o serviço não está rodando (com o serviço, é ele quem pede).

### Ajustes de tela pedidos pelo usuário após testar no S21 FE (02/12/2026; ainda não testados)

* **Teclado cobrindo o campo**: com `enableEdgeToEdge()` o `adjustResize` do manifesto não faz efeito no Android atual; as telas com campos de texto (redes e Avançado) passaram a usar `imePadding()` (a área rolável encolhe quando o teclado abre e o campo em foco rola para ficar visível), e a raiz consome os insets já aplicados pelo Scaffold para não somar a barra de navegação.
* **Tela de redes**: cada rede agora é um cartão separado (2,4 GHz e 5 GHz) com nome e senha; o atalho "Usar atual" ficou dentro do campo do nome (como o "Mostrar/Ocultar" da senha).
* **Painel**: dois cartões em vez de três. O cartão da rede conectada reúne os detalhes (link, ponto de acesso, internet); o cartão de "rede conectada" separado só aparece quando o celular está sem Wi-Fi ou numa rede fora do par.

### Redes já salvas no Android com o mesmo nome (02/12/2026)

* **O app não pode esquecer redes salvas.** Conferido na documentação oficial: para apps com target 29 ou mais, `removeNetwork()` sempre retorna `false` e `getConfiguredNetworks()` sempre retorna lista vazia; a configuração da lista de redes é restrita a apps de sistema e DPCs. O app também não consegue nem ver quais redes estão salvas.
* **Se uma rede salva atrapalha as sugestões, a documentação não diz.** As páginas consultadas não trazem nenhuma frase sobre a ordem entre redes salvas pelo usuário e sugestões do app, nem sobre o mesmo nome (SSID) nos dois casos. A única frase de ordem é que a plataforma escolhe o ponto de acesso com base na entrada do app e de outros.
* **Evidência própria**: todos os testes confiáveis de troca foram feitos depois de esquecer as redes (o Wi-Fi do Samsung mostrava "Connected via SmartWifi"). Os testes anteriores, com as redes salvas, usavam a prioridade invertida, então não separam as duas causas. **Falta o teste direto**: redes salvas presentes, prioridade correta, e ver se a troca funciona e se aparece o evento de conexão por sugestão.
* **Como detectar**: o evento `ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION` só chega quando a conexão veio de uma sugestão do app. Se o app pedir uma troca e o celular cair na rede esperada sem esse evento, é sinal de que uma rede salva está sendo usada no lugar da sugestão.
* **Resultado do teste direto (02/12/2026, S21 FE, informado pelo usuário)**: com as redes salvas no Android, o sistema **não seguiu a regra** (não foi para o 2,4 GHz com o sinal fraco nem voltou ao 5 GHz com o sinal bom) enquanto elas não foram apagadas. Ou seja, **redes salvas com o mesmo nome atrapalham**: é preciso esquecê-las manualmente nas configurações do Wi-Fi.
* **Implementado em resposta (ainda não testado)**: (1) na tela intermediária do primeiro uso, um item com a explicação, o caminho (Configurações > Conexões > Wi-Fi > engrenagem > Esquecer), um botão que abre as configurações de Wi-Fi e uma confirmação; (2) detecção no serviço: depois de pedir uma troca, se em 30 s não chegar o evento de conexão por sugestão, o app registra `AVISO: ...` e mostra no painel o cartão "Atenção: rede salva no Android", com os botões "Abrir Wi-Fi" e "Já esqueci"; o aviso some quando um evento de sugestão chega.
* **Se o teste mostrar interferência**: acrescentar ao primeiro uso um passo com instruções e um botão que abre as configurações de Wi-Fi para esquecer as redes, e um aviso no painel quando a detecção acima disparar.

### Teste de rotina de 24 h 51 min no Galaxy S23 Ultra (02/12 13:43 a 03/12 14:34, versão anterior do app)

Versão com serviço e log de rede, sem as telas novas nem o aviso de rede salva. Limiares ajustados pelo usuário neste aparelho: saída do 5 GHz abaixo de -85 dBm, volta a partir de -75 dBm (esperas de 6 s). Log de 428 linhas.

* **O serviço não foi encerrado**: nenhuma linha `PROCESSO:` no período, nenhum erro. 84 sessões de tela ligada (255,9 min), 4 delas com menos de 6 s.
* **4 trocas automáticas**: 22:20:11 saída do 5 GHz (-87 dBm), 05:43:32 volta (-60 dBm), 12:46:46 saída (-87 dBm), 12:56:17 volta (-61 dBm). Duas voltas e duas saídas, sem alternância entre as bandas.
* **Tempo entre a decisão e a conexão por sugestão**: 4 s nas duas voltas; 34 s na primeira saída (a tela apagou 2 s depois da desconexão e a conexão veio 6 s depois da tela ligar de novo); 224 s na segunda saída (5 GHz a -87 dBm, usuário longe; só conectou no 2,4 GHz, a -45 dBm, depois de se aproximar do roteador).
* **Chegada em casa**: às 11:01:44, com a tela apagada, o próprio Android conectou por uma sugestão do app direto no 5 GHz (-38 dBm), sem nenhuma decisão do app.
* **Validação da internet depois de conectar**: mediana de 3 s (33 conexões), máximo de 44 s (2,4 GHz a -74 dBm, link de 6 Mbps).
* **Reconexões repetidas à noite, a investigar**: 26 ciclos de "Wi-Fi desconectado, dados móveis, reconexão por sugestão" entre 23:00:12 e 00:22:33 (82 min), todos com a tela apagada, na rede 2,4 GHz a -69 a -74 dBm (link de 6 Mbps no começo, 78 Mbps depois). Intervalo entre desconexões: mínimo 47 s, mediana 128 s, máximo 604 s. Cada reconexão voltou em 2 a 10 s pela sugestão do app. Depois disso, 5 h 21 min sem nenhuma desconexão (00:22 a 05:43). O app não decidiu nada nesse período (tela apagada). Causa desconhecida: sinal marginal no 2,4 GHz, direcionamento da mesh, economia de energia do aparelho ou interferência. Comparar com os logs do S21 FE e do S26 da mesma noite separa "roteador/mesh" (se também caíram) de "aparelho ou posição" (se só o S23 caiu).
* Os limiares do S23 (-85/-75) mostram que o ajuste por aparelho importa: com o 5 GHz a -87 dBm o link ainda era de 175 Mbps.

### Teste de rotina no Galaxy S26 e comparação com o S23 Ultra (02/12 15:08 a 03/12 14:44)

Versão nova do app (telas novas, aviso de rede salva, lembrete de reinício) no S26; limiares padrão (-75 e -65 dBm). Log de 304 linhas, 37 sessões de tela ligada (227,1 min).

* **Primeiro uso validado**: às 15:11:33 o app enviou a "preferência inicial pelo 5 GHz"; entre 15:12:29 e 15:12:43 o usuário esqueceu as redes salvas (primeiro o celular caiu para o 2,4 GHz sem evento de sugestão, isto é, por uma rede salva; depois conectou no 5 GHz por uma sugestão do app). Nenhuma linha `AVISO:` de rede salva.
* **5 trocas automáticas, todas bem-sucedidas**: saídas do 5 GHz às 17:13:11 (-84 dBm), 21:23:37 (-84 dBm) e 11:39:25 (-77 dBm); voltas às 18:00:08 (-40 dBm) e 12:46:31 (-41 dBm). Conexão por sugestão 3 a 14 s depois da decisão (14 s na primeira, 3 a 5 s nas outras); a decisão saiu 6 a 11 s depois de ligar a tela.
* **O processo foi encerrado uma vez**: linha `PROCESSO:` às 21:43:45, com a tela apagada desde 21:25:55 e sem nenhuma abertura do app (não há "religando o serviço"). O Android encerrou o processo entre 21:34:47 e 21:43:45 e **reiniciou o serviço sozinho** (`START_STICKY`) em no máximo 9 min; o serviço voltou a registrar e a decidir normalmente depois (EVENTOs às 23:00, 11:01, 11:39, 12:46). No S23 não houve nenhum encerramento em 24 h 51 min. A verificar se o S26 estava isento da otimização de bateria.
* **Quedas do Wi-Fi acontecem na rede de 2,4 GHz, e nos dois aparelhos**: das desconexões com o aparelho no 2,4 GHz, S23 28 e S26 22; no 5 GHz só 3 (S23) e 4 (S26), explicadas pelas decisões do app e pela saída de casa. Na noite de 22:30 a 01:00, o S23 (sinal -69 a -74 dBm, link de 6 a 78 Mbps) teve 26 quedas e o S26 (sinal -59 a -61 dBm, link de 78 Mbps) teve 7; **3 das 7 quedas do S26 caíram a até 7 s de uma queda do S23** (23:00:05 e 23:00:12; 23:08:56 e 23:08:58; 00:06:42 e 00:06:43). À tarde (17:13 a 17:56) o S26, no 2,4 GHz a -55 a -66 dBm com a tela ligada, teve 12 quedas, enquanto o S23, no 5 GHz, teve 0. Conclusão provisória: a rede de 2,4 GHz do roteador/mesh é instável em rajadas, independentemente do aparelho; o sinal fraco do S23 provavelmente aumenta o número de quedas, mas não é a única causa. Cada reconexão voltou em 2 a 10 s por uma sugestão do app.
* **Internet saindo para os dados móveis sem queda do Wi-Fi**: S23 1 vez, S26 14 vezes (12 delas entre 17:14 e 17:53, cada uma seguida, uns 15 s depois, de queda e reconexão). Compatível com o "Wi-Fi inteligente" da Samsung ainda ligado no S26 (no S23 estava desativado). A confirmar com o usuário.
* Chegada em casa: às 11:01:40, com a tela apagada, o Android conectou por uma sugestão do app direto no 5 GHz (-72 dBm, nó mais distante), como no S23.
* **Os dois nós da mesh**: o roteador informado pelo usuário é um Huawei WS5200 V3, cujos rádios aparecem nos logs com o prefixo de endereço `80:cf:a2:34:06` (`:f4` no 2,4 GHz e `:f8` no 5 GHz). O outro nó tem o prefixo `88:8e:68:c8:fa` (`:74` no 2,4 GHz e `:78` no 5 GHz). O roteador é gerenciado pela operadora, e o usuário não consegue ver as configurações dele.
* **As quedas do 2,4 GHz se concentram num dos nós**: contando a banda e o nó em que o aparelho estava ao cair, 48 das 50 quedas no 2,4 GHz foram no nó `88:8e:68:c8:fa:74` (S23: 28; S26: 20) e só 2 no Huawei (`80:cf:a2:34:06:f4`, ambas no S26). No 5 GHz as 7 quedas (S23: 3; S26: 4) foram explicadas por decisões do app e pela saída de casa.
* **Alternância entre os dois nós no 2,4 GHz (S26, 17:20 a 17:48)**: 12 trocas de ponto de acesso em 28 min, a cada uns 2 min, sempre com sinais parecidos (-55 a -66 dBm nos dois). No total, o S26 trocou de nó 22 vezes no 2,4 GHz e 8 no 5 GHz; o S23, 6 e 5. Hipótese a investigar: dois nós com o mesmo nome e sinal parecido no 2,4 GHz fazem o aparelho alternar entre eles, e cada troca pode derrubar a conexão por instantes.
* **Topologia informada pelo usuário**: o nó principal (`88:8e:68:c8:fa:…`) fica na sala e está ligado por cabo ao computador; o Huawei WS5200 V3 (`80:cf:a2:34:06:…`) fica no escritório e se liga ao principal pela própria rede Wi-Fi (o cabo não chega lá). O quarto, onde o S23 passa a noite, recebe sinal fraco e quase não usa internet. A página de login em `192.168.3.1` se identifica como "HUAWEI WiFi AX2S" e pede a senha do roteador (não disponível ao usuário): o painel de configuração continua inacessível. Atenção: o botão de reset do equipamento (ou "esqueci a senha") restaura a fábrica e pode derrubar a configuração feita pela operadora.
* Sem acesso ao roteador, o que dá para fazer é pedir à operadora que verifique o canal e a largura do 2,4 GHz e as interferências, levando os horários das quedas, e acompanhar se ela muda algo.
* Bateria (informado pelo usuário, 03/12, tela de consumo da Samsung): nenhum impacto percebido. S23 Ultra: 0,3% do consumo em 02/12 e em 03/12 (o app rodando em segundo plano com a tela ligada por ~4 h por dia, sem uso manual). S21 FE: o app não aparece na lista de consumo nos dois dias. S26: ainda será conferido. Comparação: no primeiro dia de testes no S23 (01/12, com muito uso manual do app aberto) foram 1,3%.
* **S21 FE (controle, versão nova; 02/12 15:26 a 03/12 15:15, 23 h 48 min)**: o aparelho ficou perto do roteador, no 5 GHz a -42 a -47 dBm. Depois da configuração inicial (às 15:28:15 o usuário esqueceu as redes salvas e às 15:28:18 o aparelho conectou no 5 GHz por uma sugestão do app, link de 1134 Mbps), o log não tem **nenhuma linha de rede, de queda ou de troca** em quase 24 h: conexão estável, sem desconexões, sem trocas de nó, sem `AVISO:` e sem nenhum encerramento do processo (uma única linha `PROCESSO:`, a do início). Só 6 sessões de tela ligada concluídas, somando uns 5 min de tela, ou seja, o aparelho quase não foi usado, o que torna o consumo de bateria dele (não aparece na lista) pouco informativo. Serve de controle: no 5 GHz, perto do roteador, não há quedas, o que reforça que as quedas do S23 e do S26 estão ligadas à rede de 2,4 GHz do nó da sala.
* Bateria do S26 (informado pelo usuário, tela de consumo da Samsung): 0,3% em 02/12 e, em 03/12, o app não aparece na lista. Os três aparelhos ficam, portanto, em 0,3% ou menos por dia com o serviço rodando em segundo plano.
* Falta: a conferência no roteador/mesh (a operadora controla o painel).

### Senhas criptografadas (03/12/2026; ainda não testado no aparelho)

* **Antes**: as senhas das duas redes ficavam em texto puro no arquivo de preferências do app. Além disso, o `backup_rules.xml` e o `data_extraction_rules.xml` eram os modelos padrão (tudo comentado) e o app tem `allowBackup="true"`, então, com o backup do Google ligado, esse arquivo, com as senhas em texto puro, podia ir para o backup na nuvem. Backups já feitos antes desta mudança não podem ser apagados pelo app.
* **Agora**: as senhas são criptografadas com AES-256-GCM (IV aleatório a cada gravação; o nome do campo é autenticado junto) usando uma chave do **Android Keystore** (não exportável, sem exigir desbloqueio da tela, para o serviço em segundo plano poder ler). O arquivo das redes foi **excluído do backup** (nuvem e transferência entre aparelhos).
* **Migração**: na primeira leitura, as senhas antigas em texto puro são criptografadas e o texto puro é apagado; se a migração falhar, o texto antigo continua funcionando e a migração é tentada de novo. Se a gravação não conseguir criptografar, nada é gravado em texto puro e a tela avisa.
* **Se a chave se perder** (por exemplo, aparelho restaurado ou chave removida), as senhas não podem ser decifradas: a rede passa a contar como "não configurada" (`isComplete` agora também exige as duas senhas) e o app pede o cadastro de novo.
* Testes na JVM (9, passando): ida e volta, texto com acentos e símbolos, IV diferente a cada cifragem, o texto cifrado não contém a senha, dado de outro campo recusado, chave diferente recusada, dado adulterado recusado, entradas inválidas não derrubam o app. A parte do Keystore, da migração e da integração com as telas só roda no aparelho e ainda não foi testada.
* O que não muda: a senha aparece em memória enquanto o app a usa e na tela de redes (botão Mostrar). Quem tiver acesso ao celular desbloqueado e ao app aberto vê as senhas.

### Tela Redes: senhas ocultas e botões para mudar (03/12/2026, pedido do usuário; ainda não testado)

* Antes, a tela Redes carregava as senhas salvas nos campos e o botão "Mostrar" as revelava.
* Agora, no primeiro uso a tela é um formulário (as senhas começam vazias, nunca carregadas do armazenamento). Com as redes já completas, a tela mostra só os nomes, a linha "Senha: salva e oculta" e, por rede, os botões **Mudar o nome da rede** e **Mudar a senha**, que abrem uma janela com um campo (o "Mostrar" da janela revela apenas o que foi digitado agora). A senha salva não é exibida em nenhum lugar desta tela.
* Ao salvar uma mudança, o app valida (nomes diferentes, senha de 8 a 63 caracteres), grava com criptografia e reenvia as sugestões ao Android mantendo a banda preferida do momento (2,4 GHz se o celular está conectado nela, senão 5 GHz).
* A tela Avançado deixou de ter campos de nome e senha das redes: mostra só os nomes, "Senhas: salvas e ocultas" e um botão que abre a tela Redes, onde é feita toda a edição. As ferramentas de teste do Avançado (priorizar, remover e listar sugestões) usam as redes já salvas, sem regravá-las.

### Teste de 3 dias e 14 h no Galaxy S23 Ultra, versão com detecção de rede salva (03/12 18:01 a 07/12 08:23)

Limiares do aparelho: saída do 5 GHz abaixo de -85 dBm e volta a partir de -75 dBm (esperas de 6 s). Log de 955 linhas, 257 sessões de tela ligada (14,1 h no total, 36 com menos de 6 s). Sem erros.

* **Uma única linha `PROCESSO:`** (04/12 23:19:36, 35 min depois de a tela apagar): o Android encerrou o processo e o serviço voltou sozinho (`START_STICKY`), como no S26. Um encerramento em 86 h.
* **12 trocas automáticas** (4 saídas do 5 GHz, 8 voltas): 9 conectaram por sugestão em até 6 s; as outras 3 (1220 s, 439 s e 52 s) coincidem com o usuário estar longe ou sem alcance e só reconectar ao se aproximar do roteador (reconexão a -28, -34 e -49 dBm).
* **Todas as 3 linhas `AVISO:` de rede salva foram alarmes falsos**: nos três casos o Android acabou conectando por uma sugestão do app ("as sugestões voltaram a ser usadas"). A detecção contava os 30 s em tempo corrido, mesmo com a tela apagada e sem Wi-Fi. Corrigido: só conclui algo quando o celular está conectado a uma rede do par, e a espera conta só com a tela ligada.
* **Quedas espontâneas** (28 de 40; as outras 12 foram causadas pela própria decisão do app): 16 no 2,4 GHz do nó da sala (A), 4 no 2,4 GHz do Huawei (H), 5 no 5 GHz do nó A, 3 no 5 GHz do H. Concentradas em rajadas no fim da noite: 03/12 22:42 a 23:58 (15 quedas no 2,4 GHz) e 06/12 21:48 a 22:24 (6 quedas); as demais são isoladas, no 5 GHz com sinal bom, e coincidem com o usuário sair de casa (depois, 77 e 85 min sem Wi-Fi). Com o log de 02/12 (S23 e S26), as rajadas no 2,4 GHz já aparecem em 3 noites diferentes, entre 21:48 e 00:22; nas noites de 04/12 e 05/12 não houve rajada.
* **Tempo por estado do Wi-Fi** (82,5 h): 5 GHz 56%, 2,4 GHz 38%, sem Wi-Fi 5% (4,4 h, quase tudo com o usuário fora de casa).
* **Internet sem validação por mais de 30 s**: 4 vezes, todas dentro da rajada de 03/12 (116 s, 31 s, 35 s e 48 s).
* **Volta ao 5 GHz com sinal fraco**: a volta de 05/12 14:56 (5 GHz visto a -66 dBm) não foi para o 5 GHz: o Android reconectou no 2,4 GHz (-53 dBm); o app pediu de novo às 15:00 (5 GHz a -49 dBm) e deu certo. As outras 7 voltas foram feitas com o 5 GHz a -42 a -58 dBm e deram certo em 4 a 7 s. O limite de volta de -75 dBm deste aparelho é mais baixo do que o que o Android aceita; o padrão de -65 dBm evitaria essa tentativa.
* **Saída do 5 GHz sem 2,4 GHz disponível**: nas saídas de 04/12 14:59 e 05/12 10:15 (5 GHz a -86 dBm, o que ainda funcionava), o celular ficou 20 min e 7 min sem Wi-Fi até o usuário chegar perto do roteador. O app não confere se o 2,4 GHz está visível antes de sair. Proposta: só sair se uma varredura recente mostrar o 2,4 GHz do par com sinal aceitável (por exemplo -80 dBm ou mais).

### Só sair do 5 GHz se o 2,4 GHz estiver disponível (07/12/2026; ainda não testado no aparelho)

* Motivo: no log de 3 dias do S23 Ultra, duas saídas do 5 GHz (5 GHz a -86 dBm, ainda funcionando) deixaram o celular 20 min e 7 min sem Wi-Fi, porque o 2,4 GHz do par não estava ao alcance.
* Regra nova: ao completar a espera de saída, o decisor consulta o melhor sinal recente do 2,4 GHz do par na varredura (resultados de até 60 s). Se ele não apareceu, ou apareceu abaixo do mínimo (padrão -80 dBm, ajustável no Avançado), o app **fica no 5 GHz**, registra uma vez por episódio `AUTO: 5 GHz a ... dBm (limite ...), mas o 2,4 GHz não apareceu na varredura (mínimo -80): ficando no 5 GHz` e mantém a espera: se o 2,4 GHz aparecer depois, sai na hora. A volta ao 5 GHz não depende dessa conferência. A decisão de sair passa a registrar também o sinal do 2,4 GHz visto.
* Testes na JVM: 18 do decisor (7 novos: 2,4 GHz ausente, fraco demais, aviso uma vez por episódio, saída imediata quando o 2,4 GHz aparece, exatamente no mínimo, mínimo personalizado, volta ao 5 GHz sem a conferência) e 9 da criptografia, todos passando. A integração com o serviço e a tela só roda no aparelho.
* Limite conhecido: a conferência depende de uma varredura recente. Com a varredura limitada pelo Android ou sem resultado fresco do 2,4 GHz, o app fica no 5 GHz até aparecer um resultado.

## Ideias futuras

Nada desta seção foi implementado. São ideias discutidas, com o que se sabe e o que falta decidir. Foram pensadas para uma eventual publicação na Play Store, mas as duas primeiras valem também para uso pessoal.

### 1. IA para avaliar o desempenho e sugerir parâmetros

**Objetivo:** olhar o comportamento do app ao longo dos dias (trocas, quedas, sinal, tempo de reconexão) e sugerir ajustes dos limites ao usuário, com explicação. É o que foi feito à mão nas análises dos logs deste documento: por exemplo, perceber que a volta ao 5 GHz a -66 dBm falha e a -58 dBm dá certo, ou que duas saídas deixaram o celular sem Wi-Fi.

**Princípios**
* Nada é aplicado sozinho: o usuário vê "antes e depois" e confirma.
* Todo valor sugerido é validado e limitado antes de entrar (veja as faixas abaixo), venha ele de uma regra do app ou de uma IA.
* A promessa atual de privacidade é "o app não tem permissão de internet". Qualquer caminho que a mude é uma decisão à parte.

#### Etapa A: análise dentro do app, sem IA (implementada)

**Estado da implementação:** em vez de gravar eventos JSON novos, o analisador lê o próprio arquivo de log de texto (`analysis/LogParser.kt`, `Events.kt`, `Analyzer.kt`). Implementadas as regras 1 a 5 abaixo (a 6 ficou de fora: o log não registra o link a cada sinal fraco em quantidade suficiente) e a regra 3 sem separar por hora do dia ou nó, só detectando rajadas de quedas. Cartão "Sugestões" na tela inicial (`ui/SuggestionsSection.kt`) só aparece quando há algo; Aplicar/Ignorar/Desfazer; valores limitados às faixas de `RuleLimits`. Cobertura: 26 testes JVM em `AnalyzerTest`. A parte de tela (Compose) não foi compilada no ambiente de desenvolvimento: precisa de teste no Android Studio e no aparelho.

Sem nova permissão, funciona offline e pode ser testada na JVM, inclusive com os logs reais dos três aparelhos como exemplos (depois de anonimizados).

* **Eventos estruturados** gravados junto com o log de texto (uma linha de JSON por evento), por exemplo:
  * `decisao`: hora, tipo (saída ou volta), sinal do 5 GHz, sinal do 2,4 GHz visto, link, há quantos segundos a tela estava ligada.
  * `conexao`: hora, banda, nó (rótulo local, sem endereço), sinal, link, em quantos segundos a internet foi validada.
  * `queda`: hora, banda, nó, sinal, causa (decisão do app ou espontânea).
  * `servico`: hora e motivo do início (usuário, reinício automático do Android, depois do boot).
* **Regras do analisador**, todas já observadas nos logs:
  1. *Volta que falha por sinal fraco:* se as voltas tentadas abaixo de certo sinal do 5 GHz quase sempre falham, sugerir subir o limite de volta (observado: -66 dBm falhou; de -42 a -58 dBm deu certo).
  2. *Saída que deixa sem Wi-Fi:* se saídas do 5 GHz foram seguidas de muito tempo sem Wi-Fi, sugerir ativar ou subir o mínimo do 2,4 GHz (a regra do mínimo já existe).
  3. *Rajadas de quedas por hora do dia e por nó:* mostrar "o 2,4 GHz do nó X cai entre 21h e 00h" e sugerir falar com a operadora (observado: 48 de 50 quedas no 2,4 GHz do nó da sala).
  4. *Internet indo para os dados móveis sem queda do Wi-Fi:* lembrar de desativar o "Wi-Fi inteligente" da Samsung.
  5. *Serviço encerrado várias vezes:* lembrar de conferir a isenção da bateria.
  6. *5 GHz com link ainda alto em sinal fraco:* sugerir limite de saída mais baixo, por aparelho (observado: no S23 Ultra, a -87 dBm o link era de 175 Mbps; o limite de -85 dBm foi ajustado à mão).
* **Tela:** um cartão "Sugestões", cada uma com o motivo em uma frase, os valores "antes → depois" e os botões Aplicar e Ignorar; o valor anterior fica guardado para desfazer.
* **Limite:** só encontra o que foi programado para procurar. Com poucos eventos por dia, a estatística é simples e há risco de tirar conclusões de poucas amostras, então cada regra precisa de um número mínimo de eventos.

#### Etapa B: relatório para o usuário levar à IA que ele já usa

Fecha o ciclo com IA sem mudar a privacidade do app e sem custo para o desenvolvedor: o app **gera o relatório**, o usuário o **compartilha pelo menu do Android** para o aplicativo de IA que ele já tem (com a conta e o plano dele), e **cola de volta** uma resposta num formato fixo, que o app valida.

* **Relatório (texto simples), resumido e anonimizado**, sem senhas, nomes de rede nem endereços dos roteadores (os nós viram "nó 1" e "nó 2", mapeados só no aparelho). Exemplo do formato:

```
SMARTWIFI-RELATORIO v1
periodo: 7 dias | android: 15
parametros: saida5=-75 volta5=-65 espera_saida_s=6 espera_volta_s=6 min24=-80 intervalo_s=60
tempo_por_estado: 5GHz=56% 2,4GHz=38% sem_wifi=5%
trocas: total=12 saidas=4 voltas=8
voltas_por_sinal_5GHz: [-50,-41]=5/5 ok | [-60,-51]=4/4 ok | [-70,-61]=0/1 ok
saidas: 4 | com mais de 5 min sem Wi-Fi depois: 2
conexao_apos_decisao_s: mediana=5 p90=439 max=1220
quedas_espontaneas: 28 | 2,4GHz_no1=16 2,4GHz_no2=4 5GHz_no1=5 5GHz_no2=3
quedas_por_hora_2,4GHz: 21h=2 22h=8 23h=12
link_mediano_Mbps: 5GHz=648 2,4GHz=78
internet_para_moveis_sem_queda: 1
encerramentos_do_servico: 1
```

* **Instrução que o app coloca antes do relatório:** pede análise em português, no máximo dois parâmetros alterados por vez, o motivo e o risco de cada um, e **um único bloco final neste formato**:

```
SMARTWIFI-SUGESTAO v1
volta5=-65
min24=-80
```

* **Validação ao colar de volta** (qualquer coisa fora disso é ignorada ou recusada, e o usuário vê o "antes → depois" antes de confirmar):

| Parâmetro | Faixa aceita |
|---|---|
| `saida5` (sair do 5 GHz abaixo de) | -90 a -60 dBm |
| `volta5` (voltar ao 5 GHz a partir de) | -75 a -50 dBm, e pelo menos 5 dBm acima de `saida5` |
| `espera_saida_s`, `espera_volta_s` | 0 a 60 s |
| `min24` (mínimo do 2,4 GHz para sair) | -90 a -65 dBm |
| `intervalo_s` (entre trocas) | 30 a 600 s |

* **O que o usuário precisa fazer:** compartilhar, esperar a resposta, copiar o bloco e colar no app. Funciona com qualquer aplicativo de IA que aceite texto compartilhado.
* **Cuidado com privacidade:** mesmo anonimizado, horários e padrões de uso dizem algo sobre a rotina da casa. O app deve mostrar o relatório completo antes de compartilhar e só compartilhar quando o usuário tocar no botão.

### 2. Alternativas avaliadas e deixadas para depois

| Alternativa | Por que ficou para depois |
|---|---|
| **App chama uma IA na nuvem com a chave de API do próprio usuário** | Exige a permissão de internet e guardar a chave (dá para reaproveitar a criptografia das senhas). Chave de API é um produto à parte, com cobrança própria: a assinatura de um chat de IA, em geral, não dá acesso a ela. Difícil para o usuário comum. |
| **App chama uma IA na nuvem por um servidor do desenvolvedor** | Custo, manutenção e responsabilidade sobre dados dos usuários; a chave do desenvolvedor nunca pode ficar dentro do APK. Só faria sentido se o app crescesse. |
| **Modelo de linguagem dentro do celular** | A disponibilidade para apps de terceiros varia por aparelho e fabricante e não foi verificada; o S21 FE e o S20 FE provavelmente ficariam de fora. |
| **App como "plug-in" de um chat de IA** | Existem protocolos para chats de IA usarem ferramentas externas, mas não se conhece um caminho prático para um app Android comum virar ferramenta de um chat hoje. |
| **Entrar com a conta do chat de IA do usuário** | Não se conhece mecanismo geral em que um app de terceiros use a cota de uma assinatura de chat. A confirmar com cada fornecedor. |

### 3. Considerações para a Play Store (a confirmar na política atual)

* Enviar dados a um serviço de IA precisa constar no formulário de segurança de dados e na política de privacidade, com consentimento explícito. Pelo que se sabe, apps com IA generativa também têm exigências próprias (por exemplo, um meio de denunciar conteúdo inadequado). Na Etapa B o app não envia nada: quem compartilha é o usuário.
* **O maior obstáculo para a loja não é a IA, e sim as permissões que o app já usa:** o serviço em primeiro plano do tipo localização e, principalmente, o pedido de isenção da otimização de bateria, que a loja restringe a poucos tipos de app. Precisa ser verificado antes de qualquer investimento em publicação.
* Também será preciso: política de privacidade, o alvo de API exigido pela loja na data, e a revisão do uso de localização.

### 4. Outras ideias ainda não avaliadas

* **Calibração assistida por aparelho:** limites diferentes para cada celular (o S23 Ultra tolera o 5 GHz a -85 dBm; o S26 teve link de 40 Mbps a -82 dBm), aprendidos com o uso.
* **Regra que considera a estabilidade do 2,4 GHz:** evitar passar para ele quando ele está caindo muito (hoje só se confere se ele aparece na varredura).
* **Fixar a sugestão do 2,4 GHz a um nó (`setBssid`)** para evitar a alternância entre dois nós de sinal parecido (observada no S26 entre 17:20 e 17:48). Hipótese; pode impedir o uso do outro nó.
* **Medir a qualidade real** (latência, velocidade) em vez de só sinal e link. Exigiria a permissão de internet, que muda a promessa de privacidade.
* **Mais de um par de redes** (por exemplo, casa e trabalho).
* **Cartão de estabilidade no painel:** quedas das últimas 24 horas por banda.

### 5. O que decidir antes de começar

1. A Etapa A vale por si só e pode começar já? (Sugestão: sim.)
2. A Etapa B é suficiente para a primeira versão com IA, ou há interesse real em chamar uma IA de dentro do app?
3. Manter a promessa "o app não tem permissão de internet" é importante para o produto?
4. Há intenção real de publicar na Play Store, a ponto de verificar antes as restrições de permissões?

## Fontes

* Wi-Fi suggestion API: https://developer.android.com/develop/connectivity/wifi/wifi-suggest
* Visão geral da infraestrutura Wi-Fi: https://developer.android.com/develop/connectivity/wifi/wifi-infrastructure
* Mudanças de privacidade do Android 10: https://developer.android.com/about/versions/10/privacy/changes
* Visão geral de varredura Wi-Fi: https://developer.android.com/develop/connectivity/wifi/wifi-scan
* Varredura excessiva em segundo plano (Vitals): https://developer.android.com/topic/performance/vitals/bg-wifi
* Limitação de scan (WiFiAnalyzer): https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer/wiki/Android-Wi%E2%80%90Fi-scanning-throttling
* Requisito de target API do Google Play: https://developer.android.com/google/play/requirements/target-sdk
