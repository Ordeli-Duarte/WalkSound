# Chat privado do WalkSound: como ligar

O chat usa o **Firebase** (Google) só como "carteiro": o servidor guarda apenas o ID, a chave pública,
o cofre da chave privada (já cifrado no celular) e mensagens cifradas. Ele não consegue ler nada.
Sem o arquivo `google-services.json` o app funciona normalmente, só que o chat fica desligado.

Tudo abaixo é gratuito (plano **Spark**, sem cartão). Para duas pessoas, o limite gratuito sobra.

## 1. Criar o projeto
1. Entre em https://console.firebase.google.com e clique em **Adicionar projeto**.
2. Nome: `WalkSound`. **Desative o Google Analytics** (o app não usa análise de uso).

## 2. Registrar o app Android
1. Na página do projeto, clique no ícone do Android.
2. **Nome do pacote:** `com.ordeliduarte.walksound` (exatamente assim).
3. Baixe o arquivo **`google-services.json`**. Guarde-o: ele **não** deve ser enviado ao repositório.

## 3. Ligar o login
1. **Build → Authentication → Vamos começar → Método de login.**
2. Ative **E-mail/senha** (e **não** ative "link por e-mail").
3. Em **Configurações**, deixe a **proteção contra enumeração de e-mails** ligada.

(O app usa um "e-mail" falso derivado do ID, só como identificador. Nenhum e-mail real é pedido nem enviado.)

## 4. Criar o banco de dados
1. **Build → Firestore Database → Criar banco de dados.**
2. Modo **produção**.
3. Local: **southamerica-east1 (São Paulo)**. Não dá para mudar depois.

## 5. Colar as regras de segurança
1. **Firestore → Regras.**
2. Apague tudo e cole o conteúdo do arquivo `firestore.rules` deste repositório.
3. Clique em **Publicar**.

## 6. Apagar mensagens antigas sozinho (180 dias)
1. **Firestore → Time to live (TTL)** (ou "Políticas de TTL").
2. **Criar política:** grupo de coleções `messages`, campo `expireAt`.

## 7. Entregar o arquivo ao GitHub, sem expô-lo
No Windows, abra o PowerShell na pasta do arquivo e rode:

    [Convert]::ToBase64String([IO.File]::ReadAllBytes("google-services.json")) | Set-Clipboard

Isso copia o conteúdo em base64. No GitHub: **Settings → Secrets and variables → Actions → New repository secret**
com o nome `GOOGLE_SERVICES_JSON` e cole o valor.

Depois, edite `.github/workflows/build-release.yml` e coloque este passo **antes** do passo "Compilar":

    - name: Configurar o chat (Firebase), se houver
      env:
        GOOGLE_SERVICES_JSON: ${{ secrets.GOOGLE_SERVICES_JSON }}
      run: |
        if [ -n "$GOOGLE_SERVICES_JSON" ]; then
          echo "$GOOGLE_SERVICES_JSON" | base64 -d > app/google-services.json
        fi

Crie também um arquivo `.gitignore` na raiz com a linha `app/google-services.json` (para nunca subir por engano).

## 8. Proteção extra da chave de API (recomendado)
O `google-services.json` contém uma chave de API. Ela não é um segredo (quem baixa o app consegue vê-la), mas
dá para restringi-la ao seu app:
1. https://console.cloud.google.com → seu projeto → **APIs e serviços → Credenciais.**
2. Abra a **chave de API do Android** → **Restrições de aplicativo → Apps Android.**
3. Adicione o pacote `com.ordeliduarte.walksound` e o **SHA-1 da sua chave de assinatura**
   (`keytool -list -v -keystore walksound.jks -alias walksound`).

## 9. Publicar uma versão nova
Crie a release como sempre (ex.: `v0.7.0`). O app só mostra o chat se o build tiver o `google-services.json`.

## Como o chat se protege
- **Criptografia de ponta a ponta:** cada mensagem é cifrada no celular (ECDH P-256 + AES-256-GCM) para você e
  para o amigo. O servidor só vê texto embaralhado.
- **ID aleatório de 12 dígitos**, sem e-mail, telefone ou nome.
- **Chave de acesso** (100 bits) mostrada uma única vez: com ela, ID + chave recuperam a conta depois de
  desinstalar. O servidor nunca recebe a chave (só uma senha derivada dela) e guarda a chave privada cifrada.
- **Pedido de conversa:** quem recebe precisa aceitar antes de ver mensagens, e pode bloquear.
- **Código de segurança** em cada conversa, para conferir que ninguém está no meio.
- **Cofre do Android (Keystore)**, tela protegida contra captura, bloqueio opcional do app e segredos fora de backups.
- **Apagar tudo:** Configurações → Privacidade e segurança → Apagar meu ID e meus dados.

## Limites (seja honesto com seus usuários)
- Nenhum sistema é 100% seguro. Quem tiver a chave de acesso acessa o ID.
- Sem a chave de acesso não há recuperação (nem para você).
- Não há sigilo "para frente" (forward secrecy): se alguém roubar a chave privada de um celular, consegue abrir as
  mensagens antigas daquela conversa.
- As playlists em conjunto só atualizam quando a conversa é aberta.
