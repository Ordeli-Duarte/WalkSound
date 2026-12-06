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

## Status do projeto

O WalkSound está no início. A versão atual tem a **estrutura do app** (4 abas, tema escuro e cor de destaque). As funções abaixo entram por etapas.

| Etapa | O que entra | Situação |
|---|---|---|
| 0 | Estrutura, tema escuro AMOLED, instalação por APK | ✅ pronto |
| 1 | Busca, reprodução e downloads leves (Opus) | 🔜 próxima |
| 2 | Biblioteca, playlists, importação do YouTube e do Spotify por link | ⏳ |
| 3 | Letras sincronizadas (.lrc e .txt), equalizador, velocidade, normalização de volume, gapless e crossfade | ⏳ |
| 4 | Contas, chat, compartilhar músicas e playlists, **playlist em conjunto** e **temas de fundo do chat** | ⏳ |

## Ideias centrais

- **Leve**: o app e as músicas baixadas ocupam pouco espaço. O áudio é guardado no melhor formato que a fonte entrega, sem recodificar.
- **Simples**: 4 abas, poucos botões, e funções específicas só na tela do player.
- **Offline**: um pontinho colorido marca as músicas disponíveis sem internet.
- **Personalizável**: cor de fundo e cor de destaque independentes.
- **Para ouvir junto**: chat com playlists em conjunto e fundos personalizados.

## Aviso importante

O WalkSound é um projeto independente e **não é afiliado, apoiado ou conectado ao Spotify, ao YouTube ou ao Google**. A busca e a reprodução usam o NewPipeExtractor, que lê o YouTube Music por meios não oficiais, o que pode contrariar os termos de serviço deles e pode parar de funcionar quando o YouTube mudar algo. O Spotify entra apenas para importar listas de nomes. Use por sua conta e risco, sem garantia. Respeite os direitos dos artistas.

## Para quem mantém o projeto

Veja [docs/PUBLICAR.md](docs/PUBLICAR.md) (como publicar versões e assinar o APK) e [branding/LEIA-ME.md](branding/LEIA-ME.md) (como trocar a logo).

## Licença

GPL-3.0. Veja o arquivo `LICENSE`.
