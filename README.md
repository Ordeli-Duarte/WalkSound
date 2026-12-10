<!--
LOGO: quando enviar branding/logo.png, apague estas marcas de comentário
e a linha abaixo vira a logo no topo do README:

<p align="center"><img src="branding/logo.png" width="140" alt="WalkSound"></p>
-->

<h1 align="center">WalkSound</h1>

<p align="center">
  Seu player de música offline, leve e personalizável, para Android.
</p>

<p align="center">
  <a href="https://github.com/Ordeli-Duarte/WalkSound/releases/latest/download/WalkSound.apk"><b>⬇️ Baixar o APK</b></a>
  ·
  <a href="https://github.com/Ordeli-Duarte/WalkSound/releases/latest">Ver versão e novidades</a>
  ·
  <a href="https://github.com/Ordeli-Duarte/WalkSound/discussions">Ajuda e sugestões</a>
</p>

<p align="center">
  <img alt="Versão" src="https://img.shields.io/github/v/release/Ordeli-Duarte/WalkSound?label=vers%C3%A3o">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <img alt="Licença GPL-3.0" src="https://img.shields.io/badge/licen%C3%A7a-GPL--3.0-blue">
</p>

---

## Como instalar

1. No celular, toque em **Baixar o APK** acima (ou abra a página de **Releases** e toque em `WalkSound.apk`).
2. Abra o arquivo baixado. Se o Android pedir, permita **instalar apps desta fonte**.
3. Toque em **Instalar** e abra o WalkSound.

Requer Android 8.0 ou superior. O app não está na Play Store.

## O que o WalkSound faz

**Ouvir**
- Busca de músicas, artistas e álbuns; página do artista com músicas e álbuns.
- Player em tela cheia com aleatório, repetir, **velocidade** (0,5× a 2×), fila e **letra sincronizada** (ou texto simples) embaixo, como no Spotify. A letra pode ser salva em **.txt**.
- Notificação com controles, **widget** na tela inicial e **Android Auto**.
- **Transição suave** entre músicas, **normalização de volume** e **fila inteligente** (quando a fila acaba, continua com músicas do mesmo artista).
- **Equalizador** com 14 predefinições e botão de redefinir, e **escolha da saída de áudio** (alto-falante, fones, Bluetooth, USB).

**Guardar**
- **Downloads** para ouvir sem internet, com um pontinho colorido nas músicas offline. O áudio é guardado no melhor formato que a fonte entrega, sem recodificar, para ocupar pouco espaço.
- Tela de **Downloads e armazenamento** (barra por tipo de dado, falhas, recomendados, remover todos, limpar cache).
- **Playlists** suas, e **importação por link** de música, álbum ou playlist do YouTube / YouTube Music e do Spotify (as músicas do Spotify são procuradas no YouTube Music pelo nome).
- **Backup e restauração** das playlists, histórico e configurações num arquivo.

**Conversar (opcional)**
- **Chat privado por ID**: sem e-mail, telefone ou nome. O app cria um ID aleatório de 12 dígitos para você, que você compartilha com quem quiser. As mensagens têm **criptografia de ponta a ponta**.
- Compartilhe músicas e playlists no chat, baixe o que receber, crie **playlists em conjunto** e escolha **fundos de conversa** (cores, degradês e corações).
- Recupere seu ID depois de desinstalar com a **chave de acesso**. Veja [docs/CHAT.md](docs/CHAT.md) para ligar o chat no seu build.

**Segurança e privacidade**
- Bloqueio opcional do app com digital, rosto ou PIN; tela protegida contra capturas no chat; segredos guardados no cofre do Android e fora de backups.
- Sem anúncios, sem análise de uso e sem pedir dados pessoais. Exportar e apagar seus dados dentro do app (LGPD).
- **Atualização dentro do app**: ao abrir, o app avisa se há versão nova e baixa direto do GitHub, sem você precisar abrir o site. Atualizar é opcional.

**Personalizar**
- 6 idiomas: Português, English (United States), Español, Français, Deutsch e Русский (segue o idioma do aparelho).
- Tema: padrão do aparelho, claro, escuro e **preto puro** (apaga os pixels em telas OLED).
- **Cor de fundo e cor de destaque de qualquer cor**, com roda de cores e código hexadecimal. O app aplica uma paleta 60-30-10: o fundo vira um tom mais escuro ou mais claro da cor escolhida (nunca a cor pura), os cartões ficam num segundo tom e a cor de destaque aparece só nos detalhes.
- Tela inicial no estilo do Spotify, com mais ouvidas, recentes e recomendações.

## Status e próximos passos

| Etapa | O que entra | Situação |
|---|---|---|
| 0–1 | Estrutura, busca, reprodução e downloads | ✅ pronto |
| 2 | Playlists, importação por link, biblioteca, artistas | ✅ pronto |
| 3 | Letras, equalizador, velocidade, saída de áudio, configurações, idiomas, temas e cores | ✅ pronto |
| 4 | Widget, Android Auto, backup, normalização, transição suave, fila inteligente | ✅ pronto |
| 5 | Chat privado por ID, playlist em conjunto, fundos de conversa, atualização dentro do app, bloqueio do app | ✅ pronto |

## Android Auto

O app já se anuncia como app de mídia. Como ele não vem da Play Store, o Android Auto só o mostra se você ativar as opções de desenvolvedor: no app Android Auto, toque na versão várias vezes até liberar o modo desenvolvedor, abra **Configurações do desenvolvedor** e ative **Fontes desconhecidas**.

## Aviso importante

O WalkSound é um projeto independente e **não é afiliado, apoiado ou conectado ao Spotify, ao YouTube ou ao Google**. A busca e a reprodução usam o NewPipeExtractor, que lê o YouTube Music por meios não oficiais, o que pode contrariar os termos de serviço deles e pode parar de funcionar quando o YouTube mudar algo. O Spotify entra apenas para importar listas de nomes, por uma página pública que também pode mudar. As letras vêm da LRCLIB, um serviço aberto. Use por sua conta e risco, sem garantia. Respeite os direitos dos artistas.

## Para quem mantém o projeto

Veja [docs/CHAT.md](docs/CHAT.md) (ligar o chat), [docs/PUBLICAR.md](docs/PUBLICAR.md) (como publicar versões e assinar o APK) e [branding/LEIA-ME.md](branding/LEIA-ME.md) (como trocar a logo).

## Licença

GPL-3.0. Veja o arquivo `LICENSE`.
