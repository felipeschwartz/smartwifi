# Como gerar e distribuir o APK (para quem mantém o app)

Para os familiares instalarem sem a Play Store. Os nomes dos menus do Android Studio mudam um pouco entre versões.

## Gerar o APK assinado

1. No Android Studio, abra o projeto na versão mais recente do código (`git pull` em `main`).
2. Menu **Build > Generate Signed App Bundle / APK...** e escolha **APK**.
3. Na primeira vez, toque em **Create new...** para criar a chave de assinatura (um arquivo `.jks`):
   - guarde o arquivo e as duas senhas (do arquivo e da chave) em um lugar seguro, **fora do repositório e fora do OneDrive sincronizado sem proteção**;
   - **faça uma cópia de segurança.** Se você perder essa chave, ninguém consegue atualizar o app por cima: todos precisam desinstalar e instalar de novo. A mesma chave precisa ser usada em todas as versões.
4. Escolha o tipo **release** e conclua. O arquivo sai em `app/release/app-release.apk`.
5. **Nunca** coloque o arquivo `.jks` nem as senhas no Git.

## Gerar pela linha de comando (opcional)

Se você não quer repetir o assistente a cada versão, o projeto já lê a chave de um arquivo local:

1. Crie a chave uma vez (no Android Studio, passo 3 acima, ou com `keytool`) e guarde o `.jks` **fora do repositório**.
2. Copie `keystore.properties.example` para `keystore.properties` (na raiz do projeto), preencha o caminho do `.jks`, o alias e as duas senhas. O arquivo `keystore.properties` já é ignorado pelo Git: **nunca** o envie.
3. Rode `./gradlew assembleRelease`. O APK assinado sai em `app/build/outputs/apk/release/app-release.apk`.

Sem o `keystore.properties`, o mesmo comando gera um APK **sem assinatura**, que o Android não instala. O assistente "Generate Signed..." do Android Studio continua funcionando como antes.

## Debug ou release?

Enquanto o build de lançamento (release) não for testado, é aceitável distribuir o APK de **depuração**: é a versão que foi testada. Ele é um pouco maior e "depurável" (quem tem acesso ao celular por cabo com a depuração USB ligada consegue ler os dados do app, mas as senhas das redes estão criptografadas com uma chave que não sai do aparelho). Se ele for gerado pelo assistente "Generate Signed..." com a variante `debug`, sai em `app/debug/app-debug.apk` assinado com a sua chave, e um release futuro assinado com a mesma chave instala por cima. Se for gerado por **Build > Build APK(s)**, a assinatura é a chave de depuração automática, e trocar depois para a sua chave exige desinstalar antes.

## Antes de mandar para a família

- O build **release** está com a otimização (R8) **desligada**: com ela ligada o app fechava ao abrir (`IllegalAccessError` em `kotlin.collections`, na inicialização do `androidx.startup`). Esse build já foi instalado e testado com o fluxo completo (permissões, redes, ajustes finais, troca de banda) em um aparelho. **Repita esse teste curto em cada versão nova** antes de distribuir. Se algo quebrar só no release, pegue a mensagem do Logcat (`adb logcat -d | grep -i -E "smartwifi|AndroidRuntime|FATAL"`).
- O primeiro APK assinado não atualiza por cima de uma instalação feita pelo Android Studio (a chave de depuração é outra): no seu celular, desinstale antes.
- As senhas das redes ficam criptografadas (chave do Android Keystore) e fora do backup. Quem já tinha uma versão antiga instalada tem as senhas migradas sozinhas na primeira abertura.

## Mandar para a família

- Envie o `.apk` por WhatsApp, Google Drive ou e-mail, junto com o arquivo `docs/guia-familia.md` (ou o texto dele).
- A cada versão nova, envie o novo `.apk`. Não há atualização automática: cada pessoa instala por cima da anterior (a assinatura precisa ser a mesma).
- Aumente o `versionCode` (e, se quiser, o `versionName`) em `app/build.gradle.kts` a cada versão distribuída; o Android não aceita instalar por cima uma versão com `versionCode` menor ou igual à instalada.

## Alternativas

- **Teste interno na Play Store:** atualização automática e convite por e-mail; exige conta de desenvolvedor do Google (taxa única) e a revisão das permissões que o app usa. Não foi avaliado em detalhe.
- **Firebase App Distribution:** convite por e-mail e atualização por um app do Google; é mais um serviço para configurar.
