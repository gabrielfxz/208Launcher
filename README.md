# 208 Launcher v1.0.2

Tela inicial (launcher) Android para a central Essgoo 10" (4 GB RAM / 64 GB) do
Peugeot 208 Griffe 1.6 16V manual (EC5). Cockpit digital inspirado nos
painéis claros da Porsche: modo **Claro** padrão, modo **Escuro** calibrado
pra noite, acentos roxo elétrico e computador de bordo via OBD2/ELM327.
Especificação visual completa em `docs/208_launcher_design_system.md` e
protótipo interativo em `docs/prototipo-interativo.html`.

![Prévia das telas](docs/preview-telas.png)

Previews individuais em `docs/` (home claro/escuro, OBD2, configurações e
apps), gerados por `docs/generate_previews.py`.

## O que tem (v1.0.2)

- **Home cockpit 1280×720**: barra superior com relógio, temperatura do
  clima, data curta, assinatura do carro, indicadores OBD2/tanque e pílula
  **Claro/Escuro** (alterna tema + brilho diurno/noturno juntos).
- **Conta-giros em arco 0–8** com varredura e faixa redline 6–8 sempre
  em vermelho calibrado (`0 → rpm/1000`), velocidade central e badge
  `EC5 · ETANOL/GASOLINA`, abraçando o **modelo 3D do 208**
  recortado com fundo transparente (sem gradiente ou anel luminoso de
  fundo, pra não misturar com a cor de destaque). A carroceria é
  repintada em tempo real na **cor do carro** escolhida em Configurações
  (prata é o padrão; 10 cores), preservando luz/sombra e brilho
  especular. Foto personalizada continua possível nas configurações.
- **Coluna esquerda**: card `COMPUTADOR OBD2` (consumo médio, gráfico de
  tendência com gradiente, instantâneo) + pod circular `CARGA MOTOR`.
- **Coluna direita**: `STATUS DO VEÍCULO` com 4 sub-cards e barras
  (tanque, bateria, motor, temp. óleo — com fallback automático pra
  admissão/MAP quando a ECU não expõe o PID) + pod `COMBUSTÍVEL`
  (seletor ETANOL/GASOLINA e calibração).
- **Faixa acima da barra inferior**: viagem (km) e custo/km.
- **Barra inferior em duas fileiras** (desde a v1.0.2, no lugar do dock
  curvado): em cima, pills largas com ícone + nome dos **4 apps usados
  mais recentemente** + Rádio + **Apps**; embaixo, botões de **volume
  −/mudo/+** (volume de mídia do sistema), a pill de **música tocando**,
  botões de **anterior/play-pause/próxima** e atalhos com label
  **Bluetooth**, **OBD2** e **Config**. Apps sempre com o **ícone padrão do próprio app** (resolvido
  por pacote ou pelo nome); os recentes vêm do histórico de uso do
  sistema quando autorizado (Configurações → Dock), senão do histórico
  do próprio launcher.
- **Música tocando**: a pill identifica o que está tocando no sistema via
  sessões de mídia — qualquer player (Spotify, Deezer, YouTube Music,
  rádio, Bluetooth): capa/ícone do app, faixa e artista, com controles
  direto na sessão ativa. Requer conceder **acesso a notificações** ao
  launcher uma vez (Configurações do app → Música → Detectar música
  tocando, ou toque na própria pill).
- **Ícones próprios em SVG** (`docs/icons/`, convertidos pra vector
  drawable em `res/drawable/ic_*.xml`): status do veículo, viagem,
  custo/km, volume, player e atalhos internos — sem emoji. São vetores
  de traço tingidos na hora com a cor de destaque.
- **7 cores de destaque** (roxo, azul, verde, coral, âmbar, violeta,
  teal), cada uma com paleta própria calibrada pros temas Claro e
  Escuro; a paleta comanda arco, gráfico, barras, anel, badges, ícones
  e fundos tingidos.
- **Clima** (com internet): temperatura atual na barra superior; toque
  abre previsão das próximas horas e de amanhã. Fonte Open-Meteo (grátis,
  sem chave), cidade padrão Valinhos editável ou GPS da central, cache
  offline e atualização a cada 30 min.
- **Telas internas no mesmo padrão da home**: cabeçalho com eyebrow +
  título, cards arredondados com sombra suave, linhas de métrica
  rótulo/valor com divisórias (OBD2), linhas de configuração em cards e
  gaveta de apps em tiles.
- **Computador de bordo OBD2** (ELM327 Bluetooth clássico/SPP): consumo
  instantâneo com gráfico, média/distância/combustível/tempo/vel. média/
  custo por km da viagem, RPM, temperaturas, carga, MAP, bateria, tanque,
  óleo, ambiente, avanço, trims e VIN quando a ECU expõe. Leitura e
  limpeza de DTC genérico (modos 03/04, com confirmação).
- **Configurações**: nome do carro/motor, foto do carro, cor do carro
  (modelo 3D), cor de destaque, apps recentes no dock, combustível e
  preços, clima (cidade/GPS), reconexão automática do OBD2,
  esquecer adaptador, manter tela ligada, relógio 24h/12h, tema/brilho
  (níveis diurno/noturno por slider, automático por horário 6h30–18h30,
  aplicar ao sistema todo com permissão), dados do veículo e informações
  da central.
- **Fontes embarcadas**: Afacad Flux (números), Radio Canada Big (texto) e
  Source Code Pro (técnico), em `app/src/main/assets/fonts/` (OFL).
- **Modo demo** com dados simulados; reconexão automática ao último
  adaptador; viagem salva entre sessões.

Rádio, câmera de ré e Bluetooth da central continuam os de fábrica — só
muda a tela inicial.

## Consumo: como é calculado (importante)

O EC5 é *speed-density* (MAP, sem MAF), então a vazão de combustível é
**estimada**: fluxo de ar por MAP + RPM + cilindrada (1,598 L) e eficiência
volumétrica, dividido pelo AFR do combustível selecionado (etanol hidratado
~9,0; gasolina C ~12,8). Se a ECU expuser MAF (PID 0110), ele é usado.
Compare com a média da bomba e ajuste o **fator de calibração** na tela OBD2.

## Instalação na central

1. Copie o APK (`dist/208-launcher-v1.0.2.apk` no build manual, ou
   `app/build/outputs/apk/debug/app-debug.apk` no Gradle) pra central e
   instale, permitindo "instalar apps desconhecidos" se ela bloquear.
2. Abra o **208 Launcher** e confira o visual (Modo demo ajuda).
3. Pra virar tela inicial: aperte **Home** → 208 Launcher → **Sempre**
   (ou Configurações → Apps → Apps padrão → App inicial). Pra voltar ao
   launcher de fábrica, o mesmo caminho.
4. **OBD2**: pareie o ELM327 no Bluetooth da central (geralmente `OBDII`,
   PIN `1234`), feche Torque/Car Scanner e conecte pelo app.

Requisitos: Android 8.0+ (API 26), tela landscape. Ainda **não testado na
central real** — validar visual/escala, dock (Zlink/Rádio) e ELM327.

## Problemas prováveis

- **Adaptador não aparece**: precisa estar pareado antes, às vezes pelo app
  Bluetooth de fábrica da central.
- **Conecta mas não lê**: ignição ligada? Outro app segurando o adaptador?
  BLE/Wi-Fi não são suportados — só Bluetooth clássico SPP.
- **Botão do dock não abre**: pacote diferente na sua central; anote o nome
  na gaveta de apps pra ajustar o atalho.
- **Layout apertado/cortado**: foto da tela + Android/resolução em
  Configurações → Sobre esta central.

## Código e build

Java puro, sem dependências (só framework Android), um arquivo:
`app/src/main/java/br/gabriel/p208launcher/MainActivity.java`.
Contexto pra quem for mexer (Muse, Antigravity): `AGENTS.md`.

- Windows/Android Studio: abrir a pasta e rodar, ou
  `gradlew.bat assembleDebug` (AGP 8.5.2, Gradle 8.7, JDK 17).
- Linux sem Gradle: `./build.sh` (aapt2 + javac + d8 + zipalign +
  apksigner, JDK/SDK em `tools/`, fora do Git).
- APK assinado com chave de debug.

## E o CANBUS da central?

OBD2/ELM327 lê o que a ECU expõe nos PIDs padrão. O CAN interno (portas,
ar, volante, ré) chega ao adaptador CANBUS do chicote e ao MCU da central
por protocolo proprietário do fabricante — app comum não acessa sem
identificar a plataforma exata (foto de Configurações → Sobre/MCU ajuda).
