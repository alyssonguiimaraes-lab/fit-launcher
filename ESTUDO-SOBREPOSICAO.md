# Estudo da rota de sobreposição — Rota Launcher → Fit Launcher

Estudo feito em 20/12/2026 sobre o APK `br.com.rotalauncher` v0.27.5
(versionCode 175, minSdk 23, targetSdk 34), enviado pelo Alysson com
consentimento do dono para mostrar as rotas do código da permissão de
sobrepor outros apps. Método: manifesto (`aapt`), strings e bytecode
(`dexdump`) apenas para identificar rotas e decisões — nenhum código,
texto, imagem ou asset do Rota foi copiado. O Fit Launcher continua
código original.

## A descoberta principal

**O Rota não desenha janela flutuante nenhuma.** Não há no bytecode
nenhum `WindowManager.addView` com janela de sobreposição — o único
`addView` de janela é o Popup interno do Jetpack Compose (tipo 1002,
dentro da própria tela do app). A permissão `SYSTEM_ALERT_WINDOW` nele
serve para outra coisa: **abrir sozinho quando a central liga**.

Desde o Android 10, um app em segundo plano não pode abrir tela por
conta própria (restrição de *background activity launch*). Uma das
exceções oficiais é justamente ter a permissão de sobrepor outros
apps. É por isso que o texto do aviso dele diz, em resumo, que a
central precisa deixar o app abrir sozinho e pede para ligar
"Sobrepor outros apps". O `BootReceiver` escuta boot, quickboot e os
eventos de ACC liga/desliga dos fabricantes (FYT `com.fyt.boot.ACCON`,
Autochips `autochips.intent.action.QB_POWERON`, `com.ts.main.uiaccon`,
`android.intent.action.ACC_ON` etc.), espera alguns instantes com
`Handler.postDelayed` (tentativas escalonadas) e abre a tela
principal. No log interno ele registra se é o launcher padrão
(`home=`) e se tem a permissão (`sobrepor=`) — os dois fatores que
decidem se a abertura automática funciona.

Ou seja: no Rota, "sobrepor" = chave para autoabertura no ACC/boot,
não painel flutuante. O painel dele é uma activity comum
(`PanelActivity`, tarefa própria `taskAffinity` separada), usada em
tela dividida ao lado do app de navegação.

## A rota completa, em passos

1. **Declarar** `android.permission.SYSTEM_ALERT_WINDOW` no manifesto
   (ele declara também `EXPAND_STATUS_BAR`, usada via reflexão em
   `expandNotificationsPanel`/`expandSettingsPanel` do
   `StatusBarManager` para abrir a cortina de notificações — recurso
   separado, não adotado por nós).
2. **Verificar** com `Settings.canDrawOverlays(context)` — é a única
   verificação usada (3 chamadas no bytecode: aviso na tela inicial,
   tela de configurações e boot). Sem fallbacks exóticos: em Android
   6+ essa é a fonte da verdade. Antes do Android 6 a permissão era
   concedida na instalação; como o piso é minSdk 23, não há caso
   legado a tratar.
3. **Pedir** abrindo a tela do sistema:
   `Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + packageName))`
   com `FLAG_ACTIVITY_NEW_TASK`. É o intent padrão do Android, direto
   na página do próprio app, onde fica o interruptor
   "Sobrepor outros apps" / "Exibir sobre outros apps".
4. **Se o intent falhar** (central genérica sem essa tela, ou tela
   escondida pelo fabricante): a chamada é envolvida em try/catch e o
   fallback é abrir `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`
   com o `package:` do app (a página do app nas Configurações, de
   onde dá para chegar em "Acesso especial"). Se nem isso abrir, um
   aviso na tela diz que a central não abriu aquela tela de
   configurações — sem travar, sem crash.
5. **Não insistir**: se o usuário dispensar o aviso, ele grava a data
   da dispensa (`sobrepor_dispensado_em` em SharedPreferences) e para
   de cobrar por um tempo. O app funciona normalmente sem a
   permissão; só perde a abertura automática.
6. **Usar**: com a permissão, o receiver de boot/ACC consegue abrir a
   activity principal em segundo plano mesmo no Android 10+. Sem ela,
   a abertura pode ser bloqueada silenciosamente pelo sistema.

### O padrão geral de "abrir configurações" dele

Vale registrar porque é a parte mais bem resolvida para central
genérica: existe um ajudante único que recebe uma **lista de intents
em ordem de preferência**, tenta um a um (sempre com
`FLAG_ACTIVITY_NEW_TASK`, sempre em try/catch) e, se todos falharem,
mostra um aviso amigável em vez de quebrar. Para acessos especiais
mais escondidos (ex.: acesso a notificações), a lista mistura o
intent padrão novo, o antigo e até as activities explícitas do
`com.android.settings` de versões velhas do Android, conferindo antes
com `resolveActivity` se a tela existe naquela central; se nenhuma
existir, abre um diálogo explicando o caminho manual
(Configurações › Apps › Acesso especial › ...) com botões para abrir
Configurações ou a página do app. É esse desenho — cadeia de
fallbacks + instrução manual — que adotamos.

## Diferenças por versão do Android

- **Android 6–7 (API 23–25):** surge o acesso especial "sobrepor
  outros apps"; verificação por `canDrawOverlays`; janela flutuante
  usaria `TYPE_PHONE` (2002) ou `TYPE_SYSTEM_ALERT` (2003). Abrir
  activity em segundo plano ainda era livre.
- **Android 8+ (API 26+):** janela de sobreposição passa a ser
  `TYPE_APPLICATION_OVERLAY` (2038); os tipos antigos são bloqueados
  para apps comuns. A tela de permissão continua a mesma.
- **Android 10+ (API 29+):** bloqueio de abertura de tela em segundo
  plano — é aqui que a permissão vira a chave da autoabertura no
  boot/ACC, o uso principal que o Rota faz dela.
- **Android 12+ (API 31+):** janelas de sobreposição ganham limites
  de toque (toques que atravessam janelas muito transparentes são
  bloqueados) e o sistema pode revogar acessos especiais de apps
  pouco usados em alguns aparelhos. Para central multimídia, o
  impacto prático é pequeno, mas botão flutuante deve ser opaco e
  bem visível ao toque.

## Armadilhas em centrais genéricas e como contornar

- **A tela "Sobrepor outros apps" não existe ou está escondida** no
  app de Configurações capado do fabricante. Contorno: cadeia de
  fallbacks (intent direto → página do app → Configurações gerais) +
  instrução manual na tela. Nunca presumir que o primeiro intent
  funciona.
- **O nome muda**: "Sobrepor outros apps", "Exibir sobre outros
  apps", "Permitir exibição sobre outros apps". A instrução para o
  usuário precisa citar as variantes.
- **ACC não é boot**: em muita central, girar a chave não reinicia o
  Android — só acorda do modo de espera e dispara broadcast próprio
  do fabricante (FYT, Autochips/MediaTek, NWD, HCT...). Quem só
  escuta `BOOT_COMPLETED` não abre quando o carro liga. O Rota
  escuta uma lista de ações de fabricantes além das padrão.
- **Abrir cedo demais falha**: logo no ACC, o sistema ainda está
  acordando; tentar uma vez só, na hora, costuma perder. O Rota
  agenda tentativas com atraso via `Handler`.
- **Sem a permissão, nada quebra**: o launcher segue sendo a tela
  inicial; só a autoabertura e qualquer janela flutuante ficam de
  fora. Cobrar a permissão repetidamente só irrita — registrar a
  dispensa e espaçar o aviso.

## O que adotamos no Fit Launcher v3

Adotado, com código próprio:

1. Declaração de `SYSTEM_ALERT_WINDOW` (única permissão nova).
2. Verificação com `Settings.canDrawOverlays` antes de qualquer
   tentativa de desenhar; sem permissão, o launcher funciona igual.
3. Pedido pela rota padrão
   `ACTION_MANAGE_OVERLAY_PERMISSION` + `package:`, com a cadeia de
   fallbacks estudada: página do app
   (`ACTION_APPLICATION_DETAILS_SETTINGS`) e, por último,
   Configurações gerais (`ACTION_SETTINGS`), tudo em try/catch e com
   instrução manual em pt-BR se a central bloquear tudo.
4. Uso diferente do Rota, de propósito: além de a permissão deixar a
   porta aberta para uma futura autoabertura no ACC, a v3 a usa para
   o que o nome promete — um **botão flutuante** que abre um painel
   simples (relógio, velocidade GPS, voltar ao Fit Launcher, fechar)
   sobre qualquer app, arrastável, com `TYPE_APPLICATION_OVERLAY` no
   Android 8+ e `TYPE_PHONE` nos anteriores, janela opaca e
   removível a qualquer momento.

Não adotado agora: receiver de boot/ACC com lista de fabricantes
(exige a permissão `RECEIVE_BOOT_COMPLETED` e teste na central real
do Alysson para saber quais ações ela dispara), `EXPAND_STATUS_BAR`
e os demais acessos especiais do Rota.

## Limites do estudo

- Análise por manifesto, strings e bytecode ofuscado (classes com
  nomes curtos): as rotas e decisões acima estão confirmadas pelas
  chamadas de API e textos internos, mas a ordem exata de algumas
  verificações internas e os tempos de atraso do boot não foram
  reconstruídos linha a linha.
- Não foi possível confirmar em aparelho real como cada fabricante
  de central reage; isso só o teste na central do Alysson mostra.
- Se versões futuras do Rota desenharem janela flutuante de verdade,
  este estudo vale para a v0.27.5 analisada.
