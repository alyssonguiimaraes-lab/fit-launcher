# Fit Launcher v6.4.8

Launcher (tela inicial) para central multimídia Android, feito para o
Honda Fit 2006 do Alysson. Java puro, sem bibliotecas externas, APK leve.
Projeto original: funcionalidades genéricas de launcher automotivo, sem
código, imagens ou textos de nenhum produto comercial. A tela "capa"
(gosma vermelha) é desenho próprio em código/Canvas, com render
próprio do Honda Fit preto realista no centro.

- **Pacote:** `br.com.alysson.fitlauncher` · versão 6.4.8 (versionCode 29)
- **Compatibilidade:** Android 6 ou superior (minSdk 23), targetSdk 33,
  tela horizontal (landscape), layout responsivo — sem resolução fixa.
- **Arquivo pronto:** `FitLauncher-v6.4.8.apk` (assinado com a mesma chave de
  debug local das versões anteriores — instala por cima sem desinstalar)
- **Permissões:**
  - localização (precisa e aproximada): velocímetro por GPS e, até o
    Android 11, procura de dispositivos Bluetooth;
  - Bluetooth: até o Android 11, `BLUETOOTH`/`BLUETOOTH_ADMIN`
    (permissões normais); do Android 12 em diante, `BLUETOOTH_CONNECT`
    e `BLUETOOTH_SCAN`, pedidas em uso ao tocar em OBD2. Servem só para
    ligar no adaptador OBD2 (ELM327) e ler os dados do carro.
  - Wi-Fi (`ACCESS_WIFI_STATE`/`CHANGE_WIFI_STATE`, permissões
    normais): painel rápido mostrar o estado/rede e, até o Android 9,
    ligar/desligar direto. Do Android 10 em diante quem alterna é o
    painel do próprio sistema;
  - `INTERNET`/`ACCESS_NETWORK_STATE` (normais, v5.8): socket TCP
    local para o adaptador OBD2 Wi-Fi (ELM327) na rede do próprio
    adaptador e, desde a v6.3, para buscar o clima de São Gonçalo
    na Open-Meteo (grátis, sem chave) quando a central tem
    internet. Nenhum dado pessoal é enviado;
  - `WRITE_SETTINGS` (acesso especial opcional, concedido nas
    Configurações): só para o brilho do painel rápido valer para a
    central inteira. Sem ele, o brilho vale na janela do app;
  - acesso a notificações (acesso especial opcional, v6.0,
    concedido nas Configurações): destrava a leitura da sessão de
    mídia ativa para a capa mostrar título, artista e capa da
    faixa. O app **não lê notificações** e nenhum dado sai do
    aparelho. Sem ele, a música segue por teclas de mídia, sem o
    nome da faixa.
  - Sem nenhuma dessas permissões o launcher abre e funciona; só o
    recurso correspondente fica desligado, com aviso na tela.
- **Estudo da rota de sobreposição:** ver `ESTUDO-SOBREPOSICAO.md`
  (registro histórico; o recurso foi removido na v5.3).
- **Aviso honesto:** a v6.0 foi compilada e verificada (assinatura
  idêntica à da v5.9, pacote, versão, serviço de mídia no manifesto
  e prévia fora do aparelho), mas ainda **não foi testada na
  multimídia real**. A v5.9 já roda na central do Alysson com OBD2
  conectado — foi nela que apareceu o problema corrigido aqui: a
  música tocava no Spotify e a capa só mostrava o texto genérico,
  sem nome da faixa. O teste de verdade é instalar a v6.0 por cima,
  conceder o acesso a notificações (toque longo na barra de
  música) e tocar uma faixa no Spotify/YouTube Music. Se algo
  travar, a v5.9 continua guardada aqui para voltar (desinstalando
  a v6.0 antes, pois o Android não instala versão antiga por cima).

## O que mudou até a v6.4.8

- **v6.1 — memória do player:** apertar ▶ sem nada tocando abre o
  último app de música usado (ou Spotify/YouTube Music), dá play e
  volta sozinho para a capa.
- **v6.2 — notificações do iPhone (ANCS):** com o iPhone pareado e
  "Compartilhar notificações do sistema" ativado nele, WhatsApp,
  ligação e alertas aparecem num aviso no topo da capa.
- **v6.3 — clima e histórico:** temperatura e condição de São
  Gonçalo na capa (Open-Meteo, atualiza a cada 30 min, guarda a
  última leitura) e histórico de viagens no FIT LAB com resumo de
  hoje, 7 e 30 dias (km, litros estimados e custo).
- **v6.3.1 — clima no canto superior esquerdo,** antes do relógio.
- **v6.4.x — mini janela do YouTube:** botão no canto inferior
  direito da capa, depois dos controles de mídia. Expande para
  pesquisar (site móvel, sem conta), o vídeo escolhido roda no
  player incorporado e a janela encolhe para o cantinho sem
  cobrir os controles e sem pausar o áudio (encolher por escala,
  não por redimensionar o player). Play/pause da capa controla o
  vídeo enquanto ele toca; botões de expandir/fechar sempre
  visíveis. Limites: saiu da capa, o vídeo para; sem conta,
  playlists nem histórico; alguns vídeos bloqueiam incorporação.

## O que mudou na v6.0

**Música de verdade na capa.** Relato do Alysson com foto da
central: a música tocava no Spotify, mas a tela principal só
mostrava "Música / Toque em ▶ para controlar o app de música" —
sem nome da faixa. Sem o acesso especial, o Android esconde a
sessão de mídia dos outros apps; sobravam só as teclas de mídia.

- **Leitor de mídia próprio** (`MediaListenerService`, na nossa
  chave — a ideia que existia na antiga v4.1 excluída, refeita
  aqui): com o **acesso a notificações** concedido, a sessão ativa
  do Spotify/YouTube Music entrega **título, artista, álbum, capa
  do álbum, estado e posição/duração**.
- A **barra de música** mostra a faixa real: miniatura da capa do
  álbum (quando a sessão informa), título e artista truncados com
  "…" sem passar por baixo dos botões, barrinha de progresso
  quando há posição/duração, e anterior/play-pause/próxima pela
  própria sessão (fallback para teclas de mídia como antes).
  Troca de faixa e pausa atualizam na hora, por callbacks da
  sessão — sem esperar o próximo ciclo da capa.
- **Fluxo de concessão sem travar:** sem o acesso, a barra ensina
  o caminho ("Segure aqui para mostrar o nome da música"); toque
  longo na barra abre a explicação em pt-BR e o botão **Ativar
  agora**, que leva à tela do sistema. Lá é tocar em
  **"Fit Launcher — nome da música"** e ativar. O serviço não lê
  notificações; o acesso só destrava a sessão de mídia.
- Nada tocando (ou sem concessão): volta o texto de convite, sem
  inventar faixa.
- Prévia em `previa-musica-v6.0.png` (1280×720, composição fora
  do aparelho, faixa de exemplo rotulada).

Todo o resto segue igual à v5.9: iniciação, capa, painel rápido,
atalhos editáveis, FIT LAB, OBD2 — sem painel flutuante, sem
mapa/disco.

## O que mudou na v5.9

**Menu OBD2 sem beco sem saída.** Bug relatado pelo Alysson com print
do LDPlayer: ao tocar na pílula **OBD2: desconectado**, aparecia um
diálogo cinza padrão do Android prometendo a SIMULAÇÃO, mas o único
botão era **FECHAR**. Causa: o diálogo misturava mensagem + lista de
opções, e o Android esconde a lista nesse caso.

- O menu da pílula virou **painel próprio preto/vermelho**
  (`ObdMenuView`), combinando com o painel rápido e o editor de
  atalhos: título, estado e botões grandes de ação, sempre visíveis.
- Desconectado, as ações são: **Conectar via Bluetooth**
  (dispositivos pareados / procurar próximo, e reconectar o último
  adaptador quando houver), **Conectar via Wi-Fi (TCP)** e **Ver
  painel em SIMULAÇÃO (sem adaptador)** — que abre o FIT LAB em modo
  SIMULAÇÃO, com dados de exemplo rotulados.
- **Sem Bluetooth** no aparelho (ex.: LDPlayer), a opção Bluetooth
  aparece desabilitada com explicação curta, e Wi-Fi + SIMULAÇÃO
  continuam acessíveis. Nunca mais só FECHAR.
- O mesmo painel substitui os diálogos cinza de Bluetooth
  indisponível/desligado, dispositivos pareados, busca de adaptador
  próximo (que tinha o mesmo defeito de lista escondida) e conexão
  Wi-Fi. Fechar no ✕, tocando fora, no botão Fechar ou com voltar
  (voltar nunca fecha o launcher); fechar para a busca.
- Prévia em `previa-obd2-v5.9.png` (1280×720, composição fora do
  aparelho, aparelho sem Bluetooth como no LDPlayer).

Todo o resto segue igual à v5.8: iniciação, capa, painel rápido,
atalhos editáveis, FIT LAB, música — sem painel flutuante, sem
mapa/disco.

## O que mudou na v5.8

**Painel FIT LAB: o carro ao vivo em tela cheia.** Pedido do Alysson
com imagem de referência de painel OBD2: "quero um sistema dentro da
multimidia onde conectado ao obd2 apareça esse painel". Visual
original próprio (nome FIT LAB, tema escuro azul/ciano só neste
painel — a capa segue gosma vermelha), navegação lateral e layout
responsivo de 800×480 a 1920×1080:

- **Abre sozinho ao conectar** no OBD2 com o launcher em primeiro
  plano (uma vez por conexão; se fechar e continuar conectado, não
  reabre sozinho). Toque na **pílula OBD2 conectado** também abre.
  Voltar/botão CAPA fecha o painel sem desconectar; DESCONECTAR fica
  no topo. Estado da conexão sempre visível.
- **Cockpit:** conta-giros grande em arco (0–7 mil rpm, faixa
  vermelha), velocidade em número grande, RPM numérico, consumo
  instantâneo **estimado** e cartões MOTOR, ADMISSÃO, BATERIA,
  CARGA, ACELERAÇÃO e MAP. Entraram os PIDs de acelerador (0x11) e
  MAP (0x0B) no rodízio de leitura, sem atrasar RPM/velocidade.
  Sem dado = `--`, nunca número inventado como real.
- **Viagem:** média km/L grande, distância (integrando a velocidade
  no tempo), litros estimados (integrando o MAF), custo estimado,
  tempo, velocidade média e máxima. **Preço do litro editável e
  salvo** (o app não sabe preço de posto; sem preço definido, o
  custo mostra `--`). **Nova viagem** zera a atual e guarda o
  resumo dela na faixa "viagem anterior" (fica salvo no aparelho).
  Consumo e custo são **estimativa**, rotulados na tela.
- **Saúde:** carro visto de cima desenhado em Canvas (cofre do motor
  destacado em laranja quando há código), rotação/carga/**avanço de
  ignição** (PID 0x0E novo) ao vivo e códigos da luz de injeção
  (modo 03, lidos ao abrir a aba) com **explicação curta em pt-BR**
  de dicionário local de códigos comuns (falha de combustão, mistura,
  sondas, catalisador, EVAP, sensores etc.). Código fora do
  dicionário mostra só o código e "sem descrição local — anote e
  verifique", sem diagnóstico inventado. Apagar códigos continua só
  com **confirmação explícita**. Sem código, a tela diz isso sem
  fingir diagnóstico completo.
- **Adaptador Wi-Fi (TCP)** além do Bluetooth: mesmo protocolo
  ELM327 e mesmo polling, só muda o transporte. Endereço padrão
  comum `192.168.0.10:35000`, editável (alguns usam
  `192.168.0.1:35000` ou `192.168.1.10:35000`). **Conflito prático:**
  para usar, a central precisa estar na rede Wi-Fi do próprio
  adaptador — enquanto estiver nela, fica **sem a internet do
  roteador do iPhone**. Bluetooth não tem esse problema e continua
  sendo o caminho recomendado para o dia a dia.
- **Modo SIMULAÇÃO** claramente rotulado (faixa laranja permanente
  "SIMULAÇÃO — dados de exemplo, não é leitura do carro"): no menu
  OBD2 desconectado, "Ver painel em SIMULAÇÃO" abre as três telas
  com dados animados de exemplo e código P0300 de exemplo, para
  testar o visual no LDPlayer sem adaptador. Simulação nunca se
  mistura com leitura real.
- Prévias das três telas em `previa-fitlab-cockpit-v5.8.png`,
  `previa-fitlab-viagem-v5.8.png` e `previa-fitlab-saude-v5.8.png`
  (1280×720, composição fora do aparelho, rotuladas como simulação).

Todo o resto segue igual à v5.7: capa gosma vermelha com Fit
realista, atalhos editáveis, painel rápido, iniciação, grade,
música e OBD2/Bluetooth intactos.

### Como conectar o OBD2 Wi-Fi

1. Encaixe o adaptador ELM327 Wi-Fi na porta OBD2 e ligue a chave.
2. Nas **Configurações > Wi-Fi** da central, conecte na rede do
   adaptador (costuma ser `WiFi_OBDII` ou parecida). A partir daí a
   central fica sem internet do roteador do celular enquanto durar
   a conexão com o adaptador.
3. No Fit Launcher, toque na pílula **OBD2** → **Conectar via
   Wi-Fi (TCP)** → **Conectar** (padrão `192.168.0.10:35000`; se o
   seu for outro, use **Editar endereço**).
4. Conectado, o painel FIT LAB abre sozinho no Cockpit. Para voltar
   à internet, desconecte e reconecte a central no roteador do
   iPhone nas Configurações de Wi-Fi.

## O que mudou na v5.7

**Atalhos da capa editáveis.** Pedido do Alysson: "poe a opçao de
editar esses botoes com apps instalados". **Toque longo** (segurar
cerca de meio segundo) em qualquer um dos cinco botões da fileira de
atalhos abre o **editor daquele botão**: lista dos apps instalados
que podem ser abertos, com ícone e nome, em ordem alfabética,
rolável e com **busca por nome** (ignora acento: "musica" acha
"Música"). Visual preto/vermelho combinando com a capa.

- Tocar num app da lista **substitui o atalho daquele botão**: o
  botão passa a mostrar **ícone + nome do app escolhido**, mantendo
  o estilo inclinado vermelho da fileira. Nome longo encolhe a fonte
  e trunca com "…" se precisar, sem corte feio.
- A escolha fica **salva no aparelho** (`SharedPreferences`):
  sobrevive a fechar/abrir o launcher e a atualizar o app por cima.
- Toque normal no botão abre o app escolhido. Se ele tiver sido
  **desinstalado** depois, o botão mantém o nome salvo (sem ícone) e
  o toque avisa: "não encontrado — toque longo para trocar o app
  deste botão", sem travar.
- **Restaurar atalhos padrão** no rodapé do editor, com confirmação:
  os cinco botões voltam para Waze, Google Maps, Spotify, YouTube
  Music e Android Auto.
- Dica discreta no painel rápido: "toque longo num atalho da capa
  para trocar o app do botão". O **botão de grade** de apps continua
  fixo e não editável.
- Prévia do editor aberto em `previa-editor-atalhos-v5.7.png`
  (1280×720, composição fora do aparelho, com apps de exemplo).

Todo o resto segue igual à v5.6: iniciação preta separada, capa com
o Fit realista no centro, painel rápido (Wi-Fi, Bluetooth, brilho e
volume), ícone, grade, barra de música e OBD2/Bluetooth intactos —
sem painel flutuante e sem mapa/disco no centro.

## O que mudou na v5.6

**Painel rápido: Wi-Fi, Bluetooth, brilho e volume.** Pedido do
Alysson. **Deslizar de cima para baixo a partir da borda superior da
capa** abre o painel sobre a tela principal — há um indicador
discreto no topo central (linhazinha com seta, acima do relógio)
para descobrir o gesto. Fecha deslizando para cima, tocando fora do
painel, no ✕ ou com o botão voltar (voltar nunca fecha o launcher).
É tudo dentro do app, **sem permissão de sobreposição** e sem painel
flutuante. Visual no tema da capa: preto/vermelho, cantos
arredondados, textos grandes e legíveis dirigindo, layout responsivo
de 800×480 a 1920×1080 sem cortes.

Conteúdo, com **estados sempre reais** lidos do sistema ao abrir e
atualizados enquanto o painel está aberto:

- **Wi-Fi:** mostra ligado/desligado e o nome da rede quando o
  sistema informa. Até o **Android 9**, tocar liga/desliga direto.
  Do **Android 10 em diante** o sistema não deixa app alternar
  Wi-Fi, então tocar abre o **painel de Wi-Fi do próprio Android**
  (`Settings.Panel`), onde o toque de ligar/desligar é do usuário —
  o app nunca finge que alternou.
- **Bluetooth:** mostra o estado real (ligado, desligado, ligando,
  desligando ou sem Bluetooth na central). Alterna direto até o
  **Android 12** (no 12, pede a permissão `BLUETOOTH_CONNECT` se
  faltar). Do **Android 13 em diante**, onde o sistema removeu essa
  possibilidade para apps, tocar abre as **configurações de
  Bluetooth** do Android.
- **Brilho:** controle deslizante (5–100%) que ajusta o brilho da
  janela do app **de imediato**, partindo do valor atual. O botão
  **"Aplicar brilho ao sistema"** leva à tela de acesso especial
  "modificar configurações do sistema"; com ele concedido, o
  controle passa a valer para a central inteira. Sem conceder, nada
  trava — o brilho segue valendo na janela do app.
- **Volume:** controle deslizante do volume de mídia
  (`STREAM_MUSIC`) com efeito imediato, refletindo o volume atual ao
  abrir e mostrando a porcentagem.
- **Configurações do Android:** atalho direto, útil na central.

Todo o resto segue igual à v5.5: iniciação preta separada, capa com
o Fit realista no centro, ícone, relógio/data, medidores,
velocidade, consumo, atalhos, grade, barra de música e
OBD2/Bluetooth intactos. Prévia do painel aberto em
`previa-painel-rapido-v5.6.png` (1280×720, composição fora do
aparelho, aproximada).

## O que mudou na v5.5

**Tela de iniciação separada e limpa.** Rodando a v5.4 no LDPlayer, o
Alysson viu que a iniciação acontecia por cima da imagem principal (o
fade de saída revelava a capa por trás) e pediu: "quero uma iniciação
separada onde uma tela preta com o icone do app em cima e o nome
fitlauncher em baixo". A splash foi refeita exatamente assim:

- Fundo **preto sólido e opaco** em todos os frames — nada da capa
  aparece atrás durante a iniciação. A saída apaga só o conteúdo
  sobre o preto; a tela nunca fica translúcida.
- **Ícone do app** (FIT com tentáculos) grande e nítido, centralizado
  na parte superior — embutido em alta resolução como
  `drawable-nodpi/fit_icon_splash.webp` (640×640, gerado do
  ícone-fonte em `assets/`).
- Nome **FITLAUNCHER** embaixo do ícone (FIT em vermelho vivo,
  LAUNCHER em branco), "INICIANDO" pequeno e barra de carregamento
  discreta com a dica "toque para entrar".
- Sem gosma nem outros elementos competindo. Dura cerca de **2
  segundos**, toque pula, voltar não fecha, só no cold start —
  comportamento de antes mantido, layout responsivo sem corte.
- Prévia da tela em `previa-iniciacao-v5.5.png` (composição fora do
  aparelho, aproximada).

Todo o resto segue igual à v5.4: capa realista, ícone, sem painel
flutuante, atalhos, música e OBD2/Bluetooth intactos.

## O que mudou na v5.4

**O carro da capa agora é imagem realista.** O Alysson mandou a
referência de como quer a capa ("é para deixar assim") e, ao rodar a
v5.3 no LDPlayer, recusou o carro desenhado em Canvas ("não assim").
O desenho saiu e entrou um render próprio do Honda Fit preto
realista, três-quartos de frente, faróis acesos, piso escuro
reflexivo com brilho vermelho — embutido no APK como
`drawable-nodpi/fit_capa.webp` (1024×576, ~49 KB; fonte em
`assets/`). A imagem ocupa o centro da capa com as bordas fundidas
ao fundo por máscara em gradiente (laterais, topo e base), para não
parecer retângulo colado; velocidade à esquerda e consumo à direita
ficam por cima das bordas sem esconder o carro. Todo o resto segue
igual: gosma no topo, relógio, medidores nos cantos (com `--` sem
dado), atalhos, música, splash FITLAUNCHER, ícone, sem painel
flutuante e OBD2/Bluetooth intacto. Prévia da capa em
`previa-capa-v5.4.png` (composição fora do aparelho, aproximada).

## O que mudou na v5.3

**Painel flutuante removido** (pedido do Alysson: "pode tirar o painel
flutuante"). Saiu por completo: o botão "Painel flutuante" do canto
superior esquerdo da capa, o serviço que desenhava o botão FIT sobre
outros apps e a permissão especial `SYSTEM_ALERT_WINDOW` ("sobrepor
outros apps"), que não é mais pedida nem necessária. O canto superior
esquerdo fica limpo, só com a gosma; relógio central, pílula OBD2 no
canto direito, medidores, painéis de velocidade/consumo, atalhos,
música, splash FITLAUNCHER, ícone e o carro Fit redesenhado da v5.2
seguem intactos. Se a permissão de sobreposição tinha sido liberada
para o Fit Launcher numa versão anterior, ela pode ser desligada nas
Configurações da central — o app não a usa mais. O
`ESTUDO-SOBREPOSICAO.md` fica só como registro histórico do estudo
feito na época da v3.

## O que mudou na v5.2

**O carro da capa agora é um Honda Fit 2006 reconhecível.** No teste
da v5.1 no LDPlayer, o Alysson apontou que a silhueta genérica não
parecia o Fit. O desenho em Canvas foi refeito com as proporções do
modelo de primeira geração: carroceria alta e curta, capô curto e
inclinado, para-brisa grande quase contínuo com o capô, teto alto e
quase reto, traseira de hatch quase vertical, vidro dianteiro
triangular, farol grande varrido ao longo do para-lama (aceso, com
brilho contido — sem o clarão gigante de antes), lanterna vertical
na coluna traseira, entre-eixos longo com balanços curtos, portas,
maçanetas, retrovisor e rodas pretas com raios. O carro continua
preto murdered-out, mas com contorno claro e gradiente grafite para
não fundir no fundo vermelho escuro.

Ajustes no mesmo print: a gosma para acima dos medidores nos cantos
(nada de gota sobre MOTOR/BATERIA/ADMISSÃO/CARGA) e o consumo sem
dado mostra dois tracinhos limpos em vez de blocos. Comportamento
intacto: splash FITLAUNCHER, ícone FIT com tentáculos, atalhos,
grade, música e OBD2/Bluetooth. Prévia da capa em
`previa-capa-v5.2.png` (renderização fora do aparelho, aproximada).

## O que mudou na v5.1

**Ícone novo do app** — o "FIT com tentáculos" escolhido pelo Alysson
entre três opções: nome **FIT** em branco e vermelho cercado de
tentáculos de gosma vermelha escura sobre preto, combinando com a
capa e com a tela de iniciação. O ícone-fonte fica guardado em
`assets/icone-fitlauncher.webp`; os `ic_launcher.png` dos cinco
tamanhos mipmap (48–192 px) foram gerados dele com recorte central,
sem deformar. É a única mudança em relação à v5: splash FITLAUNCHER,
capa gosma vermelha, atalhos, música e OBD2/Bluetooth seguem
intactos.

## O que mudou na v5

**Tela de iniciação FITLAUNCHER** (pedida pelo Alysson ao deixar o
launcher como principal): ao abrir o app do zero (cold start — por
exemplo, ligando a multimídia com o Fit Launcher definido como tela
inicial padrão), aparece uma tela de abertura própria desenhada em
Canvas, no tema preto/vermelho gosma da capa:

- Gosma orgânica escorrendo do topo, mais densa nos cantos.
- Nome **FITLAUNCHER** grande no centro — FIT em vermelho vivo,
  LAUNCHER em branco — surgindo com fade, leve escala e brilho,
  linha vermelha abrindo embaixo e subtítulo "INICIANDO".
- Barra de carregamento vermelha embaixo e dica "toque para entrar".
- Dura cerca de **2,3 segundos** e some com fade para a tela
  principal. **Toque na tela pula direto** para a home; o botão
  voltar durante a iniciação também só pula — nunca fecha o launcher.
- Aparece **só na abertura do processo**: voltar de outro app
  (Waze, Spotify etc.) para a tela inicial não mostra a iniciação
  de novo. Ela só volta se o app for fechado de verdade e aberto
  outra vez, ou ao religar a central.
- Não pede permissão nenhuma (o pedido de localização, quando
  falta, só aparece depois que ela sai) e não atrasa GPS/OBD2:
  tudo inicializa por baixo dela.

O resto é a v4 intacta: capa gosma vermelha, atalhos, grade de apps,
música e OBD2/Bluetooth.

## O que mudou na v4

**Tela inicial nova — "capa gosma vermelha"** (visual escolhido pelo
Alysson no simulador, desenhado do zero em Canvas):

- Fundo preto/vermelho escuro com gosma orgânica escorrendo do topo
  (tentáculos assimétricos, mais densos nos cantos, sem cruzar o
  relógio nem os medidores).
- Hatch preto em silhueta própria no centro, faróis acesos, sombra,
  reflexo vermelho no piso e brilho vermelho em volta.
- Relógio e data em pt-BR no topo central.
- Medidores circulares nos cantos: motor (°C), bateria (V), admissão
  (°C) e carga do motor (%). **Sem OBD2 conectado, mostram `--`** —
  nenhum número é inventado.
- Painel inclinado à esquerda: **VELOCIDADE** em número grande (do
  OBD2 se conectado, senão do GPS) e barra de RPM.
- Painel inclinado à direita: **CONSUMO EST.** em km/L estimado a
  partir do sensor MAF + média da viagem desde a conexão. É
  **estimativa** (mistura ar/combustível presumida), não medição.
  Sem OBD2, mostra `--`.
- Fileira de atalhos inclinados: **Waze, Google Maps, Spotify,
  YouTube Music, Android Auto** e botão de grade com todos os apps.
  Atalho abre o app real se estiver instalado; se não estiver, mostra
  aviso curto. A grade é a mesma lista de apps da v3.
- Barra de música embaixo: anterior, play/pause e próxima. Se o
  Android deixar enxergar a sessão de mídia, mostra título/artista e
  controla direto; se não deixar (o Android não liberou a sessão), os
  botões enviam as teclas de mídia do sistema para o app que estiver
  tocando. Sem app de música aberto, nada acontece — abra o Spotify
  ou o YouTube Music primeiro.
- Pílula no topo direito: **OBD2** com o estado da conexão (toque
  para conectar/diagnosticar).

**OBD2/Bluetooth funcional (ELM327 via Bluetooth clássico SPP):**

- Toque na pílula **OBD2** no canto superior direito: reconectar no
  último adaptador com um toque, listar dispositivos pareados ou
  procurar adaptador próximo (aparecem como "OBDII", "OBD2", "ELM327";
  PIN comum: 1234 ou 0000). O último adaptador fica lembrado.
- Conectado, os medidores leem o carro de verdade: RPM, velocidade,
  temperatura do motor, tensão da bateria, temperatura de admissão,
  carga e MAF (consumo estimado). A leitura roda em thread separada;
  se a conexão cair, volta para desconectado com aviso e o launcher
  segue normal.
- **Diagnóstico:** no menu OBD2 (conectado), "Diagnóstico: ler códigos
  de falha" lê os códigos armazenados na ECU (modo 03). Apagar
  códigos (modo 04) só acontece pelo botão "Apagar códigos..." com
  **confirmação explícita** — apaga a memória de falhas da ECU, não
  conserta defeito nenhum. Nunca é automático. Anote os códigos antes.
- Sem Bluetooth na central, sem permissão, adaptador ausente ou ECU
  sem resposta: mensagens claras em pt-BR e o launcher continua
  funcionando (velocidade pelo GPS, medidores em `--`).

### Como conectar o OBD2 (primeira vez)

1. Encaixe o adaptador ELM327 Bluetooth na porta OBD2 do carro e
   ligue a chave (motor pode ficar desligado para conectar; para ler
   RPM/consumo, ligue o motor).
2. Na tela do Fit Launcher, toque na pílula **OBD2** (canto superior
   direito). Aceite a permissão de Bluetooth se o Android pedir
   (Android 12+; nas versões antigas ele pede localização para
   procurar — é exigência do sistema, não do app).
3. Toque em **Procurar adaptador próximo** e escolha o seu
   ("OBDII"/"ELM327"). Se pedir PIN: 1234 ou 0000. Se já estiver
   pareado nas Configurações da central, use **Dispositivos pareados**.
4. Conectado, a pílula fica verde ("OBD2: conectado") e os medidores
   passam a mostrar os dados. Nas próximas vezes, é só tocar em OBD2
   → **Reconectar** no adaptador lembrado.
5. Para desligar: OBD2 → **Desconectar**. Tirar o adaptador da porta
   também derruba a conexão sem travar nada.

### Limitações honestas da v4 (valem também para a v5)

- Não testada em central real nem com adaptador real (ver aviso no topo).
  Vale também para o FIT LAB, para o transporte Wi-Fi/TCP e para os
  PIDs novos (acelerador, MAP, avanço): se a ECU do Fit 2006 não
  responder algum deles, o cartão fica em `--` sem travar.
- Consumo/custo são estimativa via MAF; em carro sem sensor MAF (só
  MAP), ficam em `--`. Temperatura ambiente/clima não existe (sem
  fonte de dado). Descrição de código de falha é pista, não laudo.
- Título da música só aparece se o Android liberar a sessão de mídia;
  os botões funcionam por teclas de mídia de qualquer forma.
- Adaptadores ELM327 muito baratos podem conectar e não responder aos
  comandos; o app avisa e volta para desconectado, sem travar.
- Abertura automática ao ligar a central (ACC/boot) continua fora —
  depende de testar quais eventos a central dispara.

## O que mudou na v3

Na v3 entrou um painel flutuante sobre outros apps (botão FIT
arrastável com relógio, velocidade e atalhos), que dependia da
permissão especial de sobreposição. **Esse recurso foi removido na
v5.3** a pedido do Alysson — ver "O que mudou na v5.3" acima. O
estudo da rota de permissão da época ficou registrado em
`ESTUDO-SOBREPOSICAO.md`.

## O que mudou na v2

1. **Barra superior fina:** nome "Fit Launcher" à esquerda e estado do GPS
   à direita (buscando / ativo / desligado / sem permissão).
2. **Layout em duas colunas:** esquerda com relógio grande (dois-pontos em
   vermelho) e data em pt-BR; direita com a grade de aplicativos.
3. **Velocímetro circular** desenhado em código (Canvas): arco com
   progresso vermelho, marcações de 0 a 180 km/h e número grande no
   centro. Sem permissão ou sem sinal de GPS, mostra `--`.
4. **Cartões de app arredondados:** fundo cinza bem escuro, borda fina,
   ícone + nome, e destaque vermelho ao tocar.

## O que a v5.9 mantém das versões anteriores

Tela cheia (immersive), horizontal, registrada como **HOME** — pode virar
a tela inicial da central — e também funciona como app comum. O botão
voltar não fecha. A lista de apps atualiza ao voltar para a tela. Toque
num cartão abre o app.

## O que ficou de fora (de propósito)

Temas alternativos (a garagem âmbar ficou só no simulador), clima,
abertura automática ao ligar a central
(ACC/boot — exige testar quais eventos a sua central dispara) e
qualquer coisa de Play Store.

## Como instalar / atualizar na central

A v5.9 é assinada com a **mesma chave** das versões anteriores: basta
instalar por cima da v5.8 (ou de qualquer versão anterior), sem
desinstalar e sem perder a definição de launcher padrão.

1. Baixe o `FitLauncher-v6.4.8.apk` direto na central pelo navegador (Wi-Fi
   roteado do celular) ou copie para um pendrive e conecte na central.
2. Abra o arquivo baixado (ou pelo **gerenciador de arquivos**, no caso
   do pendrive) e toque nele.
3. Se aparecer bloqueio, autorize a instalação: em geral é
   **Configurações → Segurança → Instalar apps desconhecidos** (ou
   "Fontes desconhecidas") e permita para o navegador/gerenciador.
   O caminho exato varia por modelo de central.
4. Confirme a atualização/instalação e abra o **Fit Launcher** para
   testar. Aceite a permissão de localização se quiser o velocímetro.

## Como definir como tela inicial (launcher padrão)

1. Aperte o botão **Home** da central. Se o Android perguntar qual app
   usar, escolha **Fit Launcher** e toque em **Sempre**.
2. Se não perguntar: **Configurações → Apps → Apps padrão → App da tela
   inicial** (em centrais antigas: Configurações → Tela inicial /
   Launcher) e selecione **Fit Launcher**.

## Como voltar ao launcher original

**Configurações → Apps → Apps padrão → App da tela inicial** e escolha o
launcher original da central. Se não achar, desinstalar o Fit Launcher
(Configurações → Apps → Fit Launcher → Desinstalar) faz o Android voltar
sozinho ao launcher anterior. Nada é apagado da central ao trocar de
launcher. Para voltar só da v5.9 para uma versão anterior, seria preciso desinstalar
antes (o Android não instala versão mais antiga por cima).

## Como compilar de novo

Sem Gradle: o `build.sh` usa `aapt2 + javac + d8 + zipalign + apksigner`
e gera o `FitLauncher-v6.4.8.apk` (versionCode 15 / versão 5.9).

Requisitos: JDK 17 e Android SDK com `platforms;android-33` e
`build-tools;33.0.2`. Nesta máquina eles já estão em `tools/` (JDK 17 e
SDK baixados localmente, sem sudo), então basta:

```sh
cd ~/workspace/launcher-fit
./build.sh
```

Em outra máquina (ex.: notebook Windows com Android Studio), instale o
Android Studio, abra o SDK Manager e baixe a plataforma Android 13
(API 33) e o Build-Tools 33.0.2; depois aponte as variáveis e rode o
script (no Windows, use Git Bash ou WSL):

```sh
JAVA_HOME=/caminho/do/jdk17 ANDROID_HOME=/caminho/do/android-sdk ./build.sh
```

A chave de assinatura de debug (`debug.keystore`, senha `android`) é
gerada automaticamente na primeira compilação se não existir. Guarde
esse arquivo: atualizações do app precisam ser assinadas com a mesma
chave para instalar por cima sem desinstalar.

## Estrutura

```
launcher-fit/
├── FitLauncher-v1.apk        # versão anterior (referência)
├── FitLauncher-v2.apk        # versão anterior (referência)
├── FitLauncher-v3.apk        # versão anterior (referência)
├── FitLauncher-v4.apk        # versão anterior (referência)
├── FitLauncher-v5.apk        # versão anterior (referência)
├── FitLauncher-v5.1.apk      # versão anterior (referência)
├── FitLauncher-v5.2.apk      # versão anterior (referência)
├── FitLauncher-v5.3.apk      # versão anterior (referência)
├── FitLauncher-v5.4.apk      # versão anterior (referência)
├── FitLauncher-v5.5.apk      # versão anterior (referência)
├── FitLauncher-v5.6.apk      # versão anterior (referência)
├── FitLauncher-v5.7.apk      # versão anterior (referência)
├── FitLauncher-v5.8.apk      # versão anterior (referência)
├── FitLauncher-v5.9.apk      # APK atual, pronto para instalar
├── previa-obd2-v5.9.png      # prévia do menu OBD2 fora do aparelho
├── previa-fitlab-cockpit-v5.8.png # prévia do Cockpit (simulação)
├── previa-fitlab-viagem-v5.8.png  # prévia da Viagem (simulação)
├── previa-fitlab-saude-v5.8.png   # prévia da Saúde (simulação)
├── previa-editor-atalhos-v5.7.png # prévia do editor de atalhos fora do aparelho
├── previa-painel-rapido-v5.6.png # prévia do painel rápido fora do aparelho
├── previa-capa-v5.2.png      # prévia da capa fora do aparelho
├── previa-capa-v5.4.png      # prévia da capa realista fora do aparelho
├── previa-iniciacao-v5.5.png # prévia da tela de iniciação
├── assets/
│   └── icone-fitlauncher.webp  # ícone-fonte escolhido (FIT com tentáculos)
├── ESTUDO-SOBREPOSICAO.md    # estudo histórico (recurso removido na v5.3)
├── build.sh                  # script de compilação (sem Gradle)
├── debug.keystore            # chave de assinatura (guardar!)
├── README.md
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── java/br/com/alysson/fitlauncher/MainActivity.java
│   ├── java/br/com/alysson/fitlauncher/SplashView.java      # tela de iniciação
│   ├── java/br/com/alysson/fitlauncher/CapaView.java        # tela capa (Canvas)
│   ├── java/br/com/alysson/fitlauncher/QuickPanelView.java  # painel rápido
│   ├── java/br/com/alysson/fitlauncher/ShortcutEditorView.java # editor de atalhos
│   ├── java/br/com/alysson/fitlauncher/FitLabView.java      # painel FIT LAB
│   ├── java/br/com/alysson/fitlauncher/ObdMenuView.java     # menu OBD2 (painel)
│   ├── java/br/com/alysson/fitlauncher/DtcDescriptions.java # códigos em pt-BR
│   ├── java/br/com/alysson/fitlauncher/ObdManager.java      # OBD2 ELM327 BT/Wi-Fi
│   ├── res/drawable-nodpi/fit_capa.webp        # Fit realista da capa
│   ├── res/drawable-nodpi/fit_icon_splash.webp # ícone da iniciação
│   └── res/mipmap-*/ic_launcher.png
└── tools/                    # JDK 17 + Android SDK locais (não é código do app)
```

## Estrutura do repositório

- `app/` — código-fonte (Java puro, sem bibliotecas externas)
- `build.sh` — compila e assina o APK
- `FitLauncher-v6.4.8.apk` — versão atual, pronta para instalar
- `releases/` — APKs das versões anteriores
- `docs/` — estudos e prévias das telas
- `assets/` — ícone do app
