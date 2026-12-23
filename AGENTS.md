# AGENTS.md — contexto do projeto (Muse, Antigravity e quem mais for mexer)

## O que é

Launcher (tela inicial) Android para a central multimídia **Essgoo 10",
4 GB RAM / 64 GB** (versão exata do Android ainda não confirmada) do
**Peugeot 208 Griffe 1.6 16V manual 2013/2014, prata, motor EC5** do Gabriel.
Inspirado num launcher que um dono de Citroën C4 Lounge compartilhou:
carro em destaque, relógio, velocidade, consumo, música e dock numa tela só,
com computador de bordo via OBD2/ELM327.

O Gabriel trabalha neste projeto tanto com o Muse quanto no Antigravity,
então: **mantenha este arquivo e o README atualizados** quando algo mudar
(versão, comportamento, o que já foi testado na central real).

## Estado atual (2026-12-23)

- **v1.3.0** compilada e assinada (chave debug), **ainda não testada na
  central real**. Novidades v1.3.0:
  **Controle Remoto Web** na rede local (sem app nativo, zero
  dependências externas, rodando dentro da `MainActivity` sem foreground
  service): encoder QR leve em Java puro (`QrCodeEncoder`), servidor
  HTTP + SSE mínimo sobre `ServerSocket` (`RemoteServer`, bind apenas no
  IPv4 do Wi-Fi, portas 8080–8085, token 128 bits em tempo constante,
  rate limit por IP, rotação de QR derrubando clientes, lista de
  dispositivos conectados), página mobile-first offline
  (`assets/remote.html`) e tela `buildRemote()` acessível em
  Configurações → Controle pelo celular (Wi-Fi). Comandos: volume
  (slider/step/mute), mídia (play-pause/next/previous + now playing),
  telas (Home/OBD2/Apps/Config) e tema Claro/Escuro (sobrevive ao
  `recreate()`). Permissões adicionadas: `ACCESS_NETWORK_STATE` e
  `ACCESS_WIFI_STATE`.
- **v1.2.0**:
  scroll horizontal na barra de ações OBD2 + scroll interno nos cards
  Viagem/Motor, ripple em `chipButton`/`settingRow`, GPS iniciado em
  runtime após permissão, marcador visual nas pills fixadas do dock,
  gaveta de apps com busca rápida e ocultar/exibir apps (`hidden_apps`),
  Shift Light EC5 (Eco 2.800 / Esportivo 5.800 rpm), alerta de limite de
  velocidade (60–120 km/h) no cockpit e Modo Rodovia, comparador real
  Etanol vs Gasolina (`TripStore.fuelAdvice`), lembretes de manutenção
  por km (`MaintenanceStore`) e backup/restauração JSON via SAF.
  Novidades v1.1.0:
  ripple nos botões/cards, Play/Pause dinâmico com barra de progresso,
  zero emojis na barra superior (`ic_fuel`, `ic_sun`, `ic_moon`), versão
  dinâmica em Sobre, remoção de código/assets mortos, reconexão OBD2 com
  retry 15s, módulos `TripStore` e `ObdTransport` (Bluetooth SPP, BLE
  GATT e Wi-Fi TCP), fallback de velocidade via GPS, alertas visuais EC5
  (motor >102 °C, bateria <11,8/>14,9 V, tanque <15%, MIL), autonomia
  estimada (55 L), contador "Desde o abastecimento", histórico de
  viagens, fixar apps favoritos no dock (toque longo) e Modo Rodovia
  (toque no relógio ou toque longo no velocímetro). Validar na central:
  visual/escala na tela dela, botões do dock (Zlink/CarPlay e Rádio),
  pareamento e leitura do ELM327.
- Home cockpit (redesign do Gabriel, design system em
  `docs/208_launcher_design_system.md` + protótipo em
  `docs/prototipo-interativo.html`): tema Claro padrão/Escuro, barra
  superior (relógio, clima, data, assinatura, OBD2/tanque, pílula
  Claro/Escuro), conta-giros em arco 0–8 (TachView, varredura
  0→rpm/1000, faixa 6–8 fixa) com velocidade/badge EC5·combustível,
  **modelo 3D do 208** recortado com fundo transparente (sem gradiente,
  piso reflexivo ou anel luminoso ao fundo, pra não misturar com as
  cores de destaque; a carroceria foi gerada em vermelho sólido e é
  repintada em tempo real na cor do menu — prefs `car_color`, prata
  padrão, 10 cores — preservando luz/sombra e com brilho especular pra
  cor escura não virar silhueta), card COMPUTADOR OBD2 + pod CARGA MOTOR à esquerda,
  STATUS DO VEÍCULO (4 sub-cards com barra e fallback de PID) + pod
  COMBUSTÍVEL à direita, faixa viagem/custo-km e **barra inferior em
  duas fileiras** (v1.0.2, substituiu o dock curvado): pills dos 4 apps
  recentes + Música (app padrão `CATEGORY_APP_MUSIC`) + Apps em cima; volume −/mudo/+ (STREAM_MUSIC), pill de
  música, anterior/play/próxima e botões com label Bluetooth/OBD2/Config embaixo.
  Recentes: UsageStats se autorizado (Configurações → Dock), senão
  histórico do próprio launcher (`recent_apps`); atualiza ao voltar pra
  home. Layout absoluto em coordenadas 1280×720
  escaladas por `place()`; fontes embarcadas em assets/fonts (Afacad
  Flux, Radio Canada Big, Source Code Pro, OFL), números com tnum.
  Tema e brilho andam juntos (Claro=diurno, Escuro=noturno; automático
  por horário troca os dois e dá recreate). OBD2/configurações/gaveta
  seguem o mesmo padrão visual (screenHeader, cards radius 24/16,
  metricRow rótulo/valor, tiles na gaveta).
- Ícones de apps: sempre o padrão do próprio app (resolveAppIcon por
  pacote ou nome) — Gabriel explicitamente não quer ícones de app
  modificados. Ícones internos: set próprio em SVG (`docs/icons/`,
  19 ícones) convertido pra vector drawable (`res/drawable/ic_*.xml`),
  tingidos com a cor de destaque; **sem emoji na UI** (pedido dele).
- Cores de destaque: 7 cores, cada uma com paleta própria pros temas
  Claro/Escuro (`ACCENT_PALETTES`); tudo que era roxo fixo segue a
  paleta. Não voltar a hardcodar roxo em elemento novo.
- Emulador: Gabriel usa um AVD **Android Automotive**; a activity declara
  `distractionOptimized` no manifesto pra não ser bloqueada por ele.
  Na Essgoo (Android comum) isso é ignorado. Build Gradle/Android
  Studio validado no emulador dele em 2026-12-20.
- Música tocando: `MediaListenerService` (NotificationListenerService)
  lê as sessões de mídia do sistema — qualquer player — e expõe
  faixa/artista/app/capa em campos estáticos; a pill da home mostra e os
  botões usam o transporte da sessão (fallback: media keys). Requer
  acesso a notificações concedido pelo usuário; sem ele, a pill convida
  a ativar. Não é permissão de runtime comum.
- Tela OBD2: consumo instantâneo + gráfico, viagem (média, distância,
  combustível, tempo, vel. média, custo/km), motor (RPM, temperaturas,
  carga, MAP, bateria, tanque), DTC genérico ler/apagar, modo demo,
  seletor etanol/gasolina, calibração de consumo, reconexão automática.
- Configurações (barra inferior → Config): nome do carro/motor, foto do
  carro pelo seletor de imagens (copiada pra `filesDir/car_custom.jpg`,
  com EXIF e downsample; restaurar padrão apaga), cor do carro (modelo
  3D), cor de destaque (recria a activity), apps recentes no dock,
  combustível, preços etanol/gasolina, calibração, reconexão automática,
  esquecer adaptador, manter tela ligada, relógio 24h/12h, dados do
  veículo, sobre a central (Android/resolução) e atalho pras configurações
  do Android. Preferências em SharedPreferences `p208`.
- OBD2 extra: VIN (0902, salvo em prefs), óleo (015C), ambiente (0146),
  barométrica (0133), avanço (010E), trims (0106/0107), lambda comandado
  (0144), km com MIL (0121) — só quando a ECU suporta.
- CAN interno/CANBUS da central: sem acesso por app comum (protocolo
  proprietário MCU↔adaptador). Investigar só com a plataforma identificada
  (foto de Configurações → Sobre/MCU). Não prometer isso sem evidência.
- Brilho diurno/noturno: botão ☀/☾ na home (toque longo = configurações),
  níveis editáveis por slider (padrão dia 100%, noite 18%), automático
  opcional por horário (6h30–18h30 dia; toque manual desliga o automático).
  Aplica na janela sempre; no sistema (`Settings.System`) só com a
  permissão especial de modificar configurações, que a central pode não
  conceder — degradar pra só-janela sem erro.
- Clima: Open-Meteo sem chave (geocoding + forecast), cidade padrão
  Valinhos editável ou GPS (permissão de localização), cache em prefs,
  refresh 30 min, linha na home + diálogo de previsão (próximas horas de
  3 em 3h e amanhã). Offline mantém cache sem incomodar. Permissões novas:
  INTERNET e localização (só pro clima/GPS).
- Rádio, câmera de ré e Bluetooth de fábrica **não** são substituídos —
  só a tela inicial (activity com categoria HOME).

## Arquitetura / decisões

Documentação técnica completa de todas as classes Java, protocolos,
chaves de `SharedPreferences`, permissões e threads em `docs/architecture.md`.

- **Java puro, zero dependências**, só framework Android, em
  `app/src/main/java/br/gabriel/p208launcher/`:
  `MainActivity.java` (UI programática, sem XML de layout; escala por
  `u = largura/1280`), `MediaListenerService.java`, `ObdTransport.java`,
  `TripStore.java`, `MaintenanceStore.java`, `RemoteServer.java` e
  `QrCodeEncoder.java` (mais `app/src/main/assets/remote.html`).
  Manter leve e sem dependências externas: roda liso na central e
  compila em qualquer lugar.
- `minSdk 26`, `targetSdk 34`, landscape forçado, fullscreen imersivo.
  Package: `br.gabriel.p208launcher`.
- **OBD2**: ELM327 via `ObdTransport` — Bluetooth clássico (SPP, UUID
  1101), BLE GATT (`FFF0`/`FFE0`/`18F0`) e Wi-Fi TCP (`192.168.0.10:35000`),
  init `ATZ/ATE0/ATL0/ATS0/ATH0/ATAT1/ATSP0`, PIDs suportados via
  0100/0120/0140, RPM e velocidade toda volta, resto em rodízio, retry
  automático em 15s se cair.
- **Consumo é estimativa**: EC5 é speed-density (MAP, sem MAF). Fluxo de ar
  por MAP+RPM+1,598 L+VE 0,82; AFR etanol hidratado ~9,0 (789 g/L),
  gasolina C ~12,8 (745 g/L). Se houver MAF (0110), usa MAF. Fator de
  calibração na tela corrige contra a bomba. Não tratar como medição.
- Preços de combustível no custo/km são referência fixa no código
  (`fuelPrice()`), Campinas dez/2026: etanol R$ 4,25, gasolina R$ 6,42.
- Viagem, combustível, calibração e último adaptador ficam em
  SharedPreferences (`p208`).

## Build

- **Gradle (Windows/Android Studio/Antigravity)**: abrir a pasta do projeto
  e rodar, ou `gradlew.bat assembleDebug`. AGP 8.5.2, Gradle 8.7, JDK 17.
  APK sai em `app/build/outputs/apk/debug/`.
- **Manual (Linux, sem Gradle)**: `./build.sh` — aapt2 + javac + d8 +
  zipalign + apksigner usando JDK/SDK em `tools/` (fora do Git).
  APK sai em `dist/`.
- Não commitar: `tools/`, `dist/`, `build/`, APK, keystore, `local.properties`
  (já estão no `.gitignore`).

## Roadmap / ideias

1. Testar na central Essgoo real: foto da tela, versão do Android e
   resolução (Configurações → Sobre); ajustar escala e pacotes do dock;
   validar ELM327 e o Controle Remoto Web com Acesso Pessoal do iPhone
   (incluindo comportamento ao alternar para outro app sem foreground
   service).
2. Fase 2 do Controle Remoto Web (só se houver demanda): `LocalOnlyHotspot`,
   enviar destino pro Waze/Maps (`geo:`), telemetria OBD2 espelhada.
3. Mini-mapa na home e personalização de placa.
4. Se um dia publicar: chave de assinatura própria e ícone adaptativo.

## Cuidados

- Não quebrar o caminho de volta: o usuário precisa conseguir voltar ao
  launcher de fábrica (Apps padrão → App inicial).
- Apagar falhas (modo 04) só com confirmação do usuário na tela.
- Nada de permissão nova sem necessidade real; Bluetooth e localização são as sensíveis.
- Textos da UI em pt-BR.
