# Histórico de versões — Fit Launcher

## v6.6.2 — FIT LAB só digital (23/12/2026)

- Ponteiro do conta-giros removido a pedido do Alysson: fica o
  arco vermelho de rotação e os números digitais no centro
  (velocidade, rpm e consumo estimado), reposicionados.

## v6.6.1 — FIT LAB mais harmônico (23/12/2026)

- Ajuste fino do tema vermelho a partir do print do Alysson no
  LDPlayer: mostrador um pouco menor com arco mais fino, agulha
  mais curta, velocidade reposicionada para não cobrir o centro,
  faixa de simulação discreta (fundo translúcido, texto laranja),
  aba ativa menos saturada, cabeçalho com corte mais curto e
  cartões com borda e filete mais suaves. Só visual.

## v6.6.0 — FIT LAB vermelho esportivo (22/12/2026)

- Tema do FIT LAB trocado do azul/ciano para o vermelho esportivo
  da referência do Alysson: fundo preto com brilho vermelho,
  cabeçalho em faixa vermelha com corte angular, aba ativa vermelha,
  conta-giros com anel, arco e agulha vermelhos, cartões escuros
  com filete superior vermelho e valores brancos. Vale para
  Cockpit, Viagem e Saúde; nenhuma função ou dado mudou. Verde
  segue só para status conectado/ok e laranja para simulação.

## O que mudou até a v6.5

- **v6.5 — clima pelo GPS:** a capa mostra cidade e temperatura de
  onde o carro está (atualiza a cada 30 min ou ao andar 5 km), com
  São Gonçalo como ponto de partida sem sinal.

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


## v6.5.1 a v6.5.3 (22/12/2026)
- v6.5.1: capa mais harmoniosa — gosma dos cantos mais curta e sem gota
  sobre os medidores; detalhe do clima em tom discreto.
- v6.5.2: carro mais baixo na capa, relógio livre no topo.
- v6.5.3: atalhos configurados sobrevivem ao desligar a central
  (salvamento síncrono; o assíncrono se perdia no corte de energia).

## v6.5.4 a v6.5.6 (22/12/2026)
- v6.5.4: iniciação sempre antes da capa, inclusive ao voltar de
  outro app (launcher principal).
- v6.5.5: assinatura "Alysson Guimarães" sob a barra de
  carregamento; iniciação mais demorada (~3,2 s, toque pula).
- v6.5.6: lista de apps fora da thread principal — fim do
  "não está a responder" ao voltar para a capa.
