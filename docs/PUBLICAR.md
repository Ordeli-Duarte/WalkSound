# Como publicar uma versão do WalkSound

Tudo pode ser feito pelo site do GitHub, sem instalar nada no computador.

## 1. Subir o projeto
1. Crie um repositório **público** chamado `WalkSound` na sua conta.
2. Clique em **Add file → Upload files** e arraste o conteúdo da pasta do projeto
   (inclusive a pasta oculta `.github`). Se o navegador não mostrar pastas ocultas,
   use o GitHub Desktop ou envie `.github` separadamente.
3. Clique em **Commit changes**.

## 2. Adicionar a licença
No repositório: **Add file → Create new file**, nomeie como `LICENSE`, clique em
**Choose a license template** e escolha **GNU General Public License v3.0**.
(O código do NewPipeExtractor, que o app usará, exige GPL-3.0.)

## 3. Criar a versão (gera o APK sozinho)
1. Vá em **Releases → Draft a new release**.
2. Em **Choose a tag**, digite `v0.1.0` e clique em **Create new tag**.
3. Clique em **Publish release**.
4. Abra a aba **Actions**: o build leva alguns minutos. Quando terminar, o arquivo
   `WalkSound.apk` aparece na própria página da release.

Se o build falhar (bolinha vermelha), abra a execução, copie o erro e envie para o Claude.

## 4. Assinar com a sua chave (recomendado, faça antes de divulgar)
Sem chave própria, o APK é assinado com uma chave de teste. Ele instala, mas
quando você trocar de chave o Android exigirá desinstalar antes de atualizar.

Para criar a chave, em um computador com Java:

    keytool -genkeypair -v -keystore walksound.jks -alias walksound -keyalg RSA -keysize 2048 -validity 10000

Depois, em **Settings → Secrets and variables → Actions**, crie:

| Nome | Valor |
|---|---|
| `KEYSTORE_BASE64` | conteúdo do `walksound.jks` em base64 (`base64 -w0 walksound.jks`) |
| `KEYSTORE_PASSWORD` | a senha do arquivo |
| `KEY_ALIAS` | `walksound` |
| `KEY_PASSWORD` | a senha da chave |

**Guarde o arquivo `.jks` e as senhas em lugar seguro. Nunca os envie ao repositório.**

## 5. Trocar a logo
Coloque `branding/logo.png` no repositório e publique uma nova versão.

## Atualização automática dentro do app
Ao abrir, o app consulta a **última release** do repositório (API pública do GitHub, sem login). Para ele reconhecer
a versão nova:
- A tag precisa ter o formato `vX.Y.Z` (ex.: `v0.7.0`), sempre **maior** que a anterior.
- A release precisa conter **um arquivo `.apk`** (o workflow já anexa `WalkSound.apk`).
- Não marque a release como "pré-lançamento" (essas não aparecem como "última").
- Assine sempre com a **mesma chave**: o Android só instala a atualização por cima se a assinatura for igual.
