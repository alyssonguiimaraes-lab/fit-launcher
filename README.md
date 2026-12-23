# Fit Launcher

Launcher (tela inicial) para central multimídia Android, feito para o
**Honda Fit 2006** do Alysson. Java puro, sem bibliotecas externas,
APK leve (~320 KB). Projeto original: capa "gosma vermelha" desenhada
em código/Canvas, com render próprio do Fit preto no centro.

**Versão atual: v6.6.1** (versionCode 38) · pacote
`br.com.alysson.fitlauncher` · Android 6+ (minSdk 23), tela
horizontal, layout responsivo.

> Construído com apoio de IA, dirigido, testado e evoluído pelo
> Alysson na central real do carro.

## O que ele faz

- **Capa** — relógio e data em pt-BR, clima da cidade onde o carro está, pelo GPS
  (Open-Meteo), medidores do carro nos cantos (motor, bateria,
  admissão, carga), velocidade (OBD2 ou GPS), consumo estimado e
  atalhos editáveis por toque longo.
- **Música de verdade** — título, artista, capa do álbum e progresso
  da sessão ativa (Spotify, YouTube Music), com anterior/play/próxima.
  Apertar ▶ sem nada tocando abre o último player, dá play e volta
  sozinho para a capa.
- **Mini janela do YouTube** — botão no canto inferior direito:
  expande para pesquisar, o vídeo roda no player incorporado e a
  janela encolhe para o cantinho sem cobrir os controles e sem
  pausar o áudio. Play/pause da capa controla o vídeo.
- **OBD2 (ELM327 Bluetooth ou Wi-Fi)** — medidores ao vivo e painel
  **FIT LAB** em tela cheia: Cockpit (conta-giros, velocidade,
  consumo), Viagem (distância, litros e custo estimados, histórico
  de hoje/7/30 dias) e Saúde (códigos de falha com explicação em
  pt-BR; apagar só com confirmação explícita).
- **Notificações do iPhone (ANCS)** — WhatsApp, ligação e alertas num
  aviso no topo da capa, com o iPhone pareado.
- **Painel rápido** — deslizar do topo: Wi-Fi, Bluetooth, brilho e
  volume, com estados reais do sistema.
- **Iniciação própria** — tela preta com o ícone FIT e o nome
  FITLAUNCHER ao ligar a central.

Sem dado real, a tela mostra `--`: nenhum número é inventado.

## Instalação

1. Baixe o `FitLauncher-v6.6.1.apk` (raiz deste repositório) na
   central pelo navegador ou copie para um pendrive.
2. Abra o arquivo e confirme. Se bloquear, autorize em
   **Configurações → Segurança → Instalar apps desconhecidos**.
3. Aperte o botão **Home**, escolha **Fit Launcher** e toque em
   **Sempre** (ou Configurações → Apps → Apps padrão → Tela inicial).

Atualizações instalam por cima, sem desinstalar — todas as versões
usam a mesma chave de assinatura. Para voltar ao launcher original:
Configurações → Apps → Apps padrão → Tela inicial.

## Permissões (todas opcionais por recurso)

| Permissão | Para quê |
|---|---|
| Localização | Velocímetro por GPS; procura Bluetooth até o Android 11 |
| Bluetooth | Ligar no adaptador OBD2 e ler o iPhone (ANCS) |
| Wi-Fi | Painel rápido mostrar estado/rede |
| Internet | OBD2 Wi-Fi (TCP local), clima e mini YouTube |
| Acesso a notificações | Ler a sessão de mídia (nome da música). **Não lê notificações** |
| Modificar configurações | Brilho valer para a central inteira |

Sem uma permissão, só o recurso correspondente fica desligado, com
aviso na tela. Nenhum dado pessoal sai do aparelho.

## Limites honestos

- Mini YouTube: saiu da capa, o vídeo para; sem conta, playlists nem
  histórico; alguns vídeos bloqueiam incorporação.
- Consumo e custo são **estimativa** via MAF, rotulados na tela.
- Descrição de código de falha é pista, não laudo.
- OBD2 Wi-Fi ocupa a rede da central: enquanto conectado ao
  adaptador, fica sem a internet do roteador. Bluetooth é o caminho
  do dia a dia.

## Compilar

Sem Gradle: `aapt2 + javac + d8 + zipalign + apksigner`, JDK 17 e
Android SDK (plataforma 33, build-tools 33.0.2).

```sh
./build.sh
```

A chave `debug.keystore` (senha `android`, padrão público de debug)
é gerada na primeira compilação e **não vai para o Git**. Guarde a
sua: sem ela, versões novas não instalam por cima das antigas.

## Estrutura do repositório

- `app/` — código-fonte (Java puro)
- `build.sh` — compila e assina o APK
- `FitLauncher-v6.5.apk` — versão atual, pronta para instalar
- `releases/` — APKs das versões anteriores
- `docs/` — histórico de versões, estudos e prévias das telas
- `assets/` — ícone do app

Histórico completo, versão por versão: [docs/HISTORICO.md](docs/HISTORICO.md)
