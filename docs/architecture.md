# Documentação Técnica — 208 Launcher (v1.3.0)

Documentação completa da arquitetura, módulos Java, protocolos internos, persistência, permissões e concorrência do **208 Launcher**.

- **Pacote:** `br.gabriel.p208launcher`
- **Alvo:** Android 8.0+ (`minSdk 26`, `targetSdk 34`, `compileSdk 34`), landscape forçado, fullscreen imersivo
- **Stack:** Java 8 puro, **zero dependências externas** (apenas framework Android)
- **Hardware alvo:** Central multimídia Essgoo 10" (4 GB RAM / 64 GB) — Peugeot 208 Griffe 1.6 16V manual 2013/2014 (motor EC5)

---

## 1. Visão Geral da Arquitetura

```mermaid
flowchart LR
    subgraph App["208 Launcher (Processo Único)"]
        MA["MainActivity\n(UI, OBD2 loop, Clima, GPS, Brilho)"]
        MLS["MediaListenerService\n(NotificationListenerService)"]
        OT["ObdTransport\n(SPP / BLE / Wi-Fi)"]
        TS["TripStore\n(Viagens, Autonomia, Etanol x Gas)"]
        MS["MaintenanceStore\n(Manutenção, Backup JSON)"]
        RS["RemoteServer\n(HTTP + SSE sobre ServerSocket)"]
        QR["QrCodeEncoder\n(QR ISO/IEC 18004 em Java)"]
        HTML["assets/remote.html\n(Web App Mobile Offline)"]
    end

    ELM["Adaptador ELM327\n(BT Clássico / BLE / Wi-Fi)"]
    SYS["Android MediaSession /\nAudioManager / UsageStats / GPS"]
    METEO["Open-Meteo API\n(HTTPS)"]
    PHONE["Navegador do Celular\n(Safari / Chrome na rede Wi-Fi)"]

    MA --> OT --> ELM
    MA <--> MLS --> SYS
    MA --> TS
    MA --> MS
    MA --> METEO
    MA <--> RS
    MA --> QR
    RS --> HTML
    PHONE <-->|HTTP + SSE| RS
```

### Mapa de arquivos do código-fonte

| Arquivo | Papel principal |
|---|---|
| `app/src/main/java/br/gabriel/p208launcher/MainActivity.java` | Activity `HOME` única: constrói todas as 5 telas + overlay programaticamente, gerencia ciclo de vida, loop OBD2, clima, brilho, GPS, apps recentes e integração do controle remoto |
| `app/src/main/java/br/gabriel/p208launcher/ObdTransport.java` | Interface de transporte ELM327 com implementações `SppTransport`, `WifiTransport` e `BleTransport` |
| `app/src/main/java/br/gabriel/p208launcher/MediaListenerService.java` | `NotificationListenerService` que lê metadados, estado de reprodução e controla transporte da sessão de mídia ativa |
| `app/src/main/java/br/gabriel/p208launcher/TripStore.java` | Histórico de viagens (até 20), estimativa de autonomia (tanque 55 L) e comparador real Etanol vs Gasolina |
| `app/src/main/java/br/gabriel/p208launcher/MaintenanceStore.java` | Hodômetro, lembretes de manutenção preventiva do motor EC5 e exportação/importação JSON de preferências |
| `app/src/main/java/br/gabriel/p208launcher/RemoteServer.java` | Servidor HTTP/1.1 + Server-Sent Events (SSE) local com autenticação por token, rate limit e rotação de sessão |
| `app/src/main/java/br/gabriel/p208launcher/QrCodeEncoder.java` | Gerador QR Code mínimo (versões 1–10, EC Level L) sem dependências, renderizando diretamente em `Bitmap` |
| `app/src/main/assets/remote.html` | Interface web mobile-first servida offline pelo `RemoteServer` (HTML/CSS/JS/SVG inline) |
| `app/src/main/AndroidManifest.xml` | Permissões, queries de pacotes, declaração da `MainActivity` (`HOME`, `distractionOptimized`) e `MediaListenerService` |

---

## 2. Documentação por Arquivo Java

### 2.1 `MainActivity.java`

Activity principal (`launchMode="singleTask"`, `screenOrientation="sensorLandscape"`). Não usa layouts XML — toda a interface é montada em Java usando a unidade de escala:

```java
u = Math.max(0.55f, Math.min(w / 1280f, h / 720f));
```

#### Telas e navegação
Todas as telas residem no `FrameLayout root` e alternam visibilidade via `showHome()`, `showObd()`, `showDrawer()`, `showSettings()` e `showRemote()`, além do overlay `highwayOverlay` (Modo Rodovia):

1. **Home (`buildHome()`)**: coordenadas absolutas 1280×720 posicionadas por `place()`. Contém barra superior (relógio, clima, data, assinatura, OBD2/tanque, botão Claro/Escuro), conta-giros em arco (`TachView`) com modelo 3D do 208 repintado em tempo real (`car_color`) ou foto customizada (`filesDir/car_custom.jpg`), card `COMPUTADOR OBD2` + `MiniChartView`, pod `CARGA MOTOR`, 4 sub-cards de `STATUS DO VEÍCULO` (`BarView`), pod `COMBUSTÍVEL`, faixa viagem/custo-km e barra inferior em duas fileiras (4 apps recentes/fixados + Música + Apps; volume −/mudo/+, pill de mídia, anterior/play-pause/próxima, Bluetooth/OBD2/Config).
2. **OBD2 (`buildObd()`)**: ações com scroll horizontal (Conectar, Modo demo, Desconectar, Etanol/Gasolina, Zerar viagem, Abasteci, Histórico, Etanol × Gas, Manutenção, Ler/Apagar falhas), consumo instantâneo + `GraphView`, e cards roláveis de Viagem (7 métricas) e Motor (11 métricas).
3. **Gaveta de Apps (`buildDrawer()`)**: `GridView` com busca em tempo real, opção de exibir/ocultar apps (`hidden_apps`), toque longo para fixar no dock (`pinned_apps`) ou ocultar.
4. **Configurações (`buildSettings()`)**: seções Carro, Combustível e consumo, OBD2, Clima, Dock, Música, Tela, Direção & Manutenção, Controle Remoto e Sistema (backup/restauração SAF, configurações do Android, Sobre).
5. **Controle Remoto (`buildRemote()`)**: 3 estados — sem Wi-Fi (atalho pra `ACTION_WIFI_SETTINGS`), Wi-Fi pronto/desligado (botão Ligar), e ligado (QR Code em cache, URL em fonte mono, lista de dispositivos conectados, `Gerar novo QR` e `Desligar`).
6. **Modo Rodovia (`buildHighwayOverlay()`)**: tela minimalista de alto contraste com velocidade grande, relógio e alerta de limite de velocidade; abre com toque no relógio ou toque longo no velocímetro.

#### Views customizadas internas
- `TachView`: arco de conta-giros 0–8k RPM com faixa redline fixa (6–8), Shift Light EC5 (Eco 2.800 / Esportivo 5.800 rpm) e alerta de limite de velocidade.
- `MiniChartView`: gráfico compacto de tendência de consumo na home com preenchimento em gradiente.
- `BarView`: barra horizontal de progresso reutilizada nos 4 sub-cards de status e no progresso da faixa de mídia.
- `GraphView`: gráfico de linha detalhado de consumo instantâneo na tela OBD2.

#### Modelos internos de estado
- `Telemetry`: campos `volatile` atualizados pela thread OBD2 (`connected`, `demo`, `rpm`, `speed`, `coolant`, `intake`, `load`, `map`, `maf`, `throttle`, `voltage`, `fuelLevel`, `fuelFlowLh`, `instantKml`, `oilTemp`, `ambient`, `baro`, `timing`, `trimShort`, `trimLong`, `equivRatio`, `catTemp`, `milDistance`, `rpmHz`, `vin`).
- `Trip`: acumula `distanceKm`, `fuelL` e `timeMs`, com instâncias separadas para `realTrip`, `refuelTrip` ("Desde o abastecimento") e `demoTrip`.

#### Loop de atualização (`tickRunnable`)
Roda na main thread a cada **500 ms**:
- Avança simulação se `tel.demo == true`.
- Atualiza relógio, data, brilho automático por horário (6h30–18h30), clima (refresh a cada 30 min via Open-Meteo), faixa tocando (`MediaListenerService`), métricas OBD2, alertas EC5 (motor >102 °C, bateria <11,8/>14,9 V, tanque <15%, MIL) e `pushRemoteStateIfChanged(false)` (no-op quando o servidor remoto está desligado).

#### Estimativa de consumo (motor EC5)
- Se a ECU fornecer **MAF** (`0110`), usa MAF diretamente.
- Caso contrário (padrão do EC5, *speed-density*), calcula fluxo de ar por `MAP + RPM + 1,598 L + VE 0,82` e temperatura de admissão (`010F`), dividindo pelo AFR e densidade do combustível selecionado (Etanol hidratado ~9,0 / 789 g/L; Gasolina C ~12,8 / 745 g/L), multiplicado pelo fator de calibração configurável pelo usuário.

#### OBD2, GPS e ciclo de vida do Controle Remoto
- **OBD2**: inicializa adaptador com `ATZ/ATE0/ATL0/ATS0/ATH0/ATAT1/ATSP0`, consulta PIDs suportados (`0100`/`0120`/`0140`), lê RPM e velocidade a cada ciclo e alterna os demais PIDs em rodízio. Em caso de queda, agenda reconexão automática após 15 s.
- **GPS fallback**: quando OBD2 está desconectado, usa `LocationManager` (`GPS_PROVIDER` / `NETWORK_PROVIDER`) para exibir velocidade na home e no Modo Rodovia.
- **Controle Remoto sem foreground service**: mantido em `static RemoteServer activeRemoteServer`. Ao trocar tema (`recreateKeepingRemote()`), marca `keepRemoteAcrossRecreate = true` para que `onDestroy()` apenas desconecte o callback sem encerrar o socket; no `onCreate()` da nova instância, o callback é reatribuído mantendo a sessão e o token vivos. Em destruição definitiva, `activeRemoteServer.stop()` fecha a porta.
- **Monitoramento de Wi-Fi**: `ConnectivityManager.NetworkCallback` observa `TRANSPORT_WIFI`, extrai o IPv4 de `LinkProperties` e reinicia/desliga o servidor automaticamente caso o IP mude ou a rede caia.

---

### 2.2 `ObdTransport.java`

Interface única (`getInputStream()`, `getOutputStream()`, `close()`) que abstrai os 3 tipos de adaptador ELM327:

- **`SppTransport`** (Bluetooth clássico, UUID `00001101-0000-1000-8000-00805F9B34FB`): suporta 4 variantes de conexão (`spp`, `spp_insecure`, `spp_ch1`, `spp_insecure_ch1`) com fallback via reflection para canal RFCOMM 1, contornando restrições comuns de ROMs de centrais chinesas.
- **`WifiTransport`**: socket TCP com timeout de conexão de 5 s e timeout de leitura de 4 s (padrão ELM327 Wi-Fi: `192.168.0.10:35000`).
- **`BleTransport`**: conecta via `BluetoothGatt` (`TRANSPORT_LE`), procura serviços ELM327 conhecidos (`FFF0`, `FFE0`, `18F0`), ativa notificações no descritor CCCD (`00002902-...`) e faz ponte dos pacotes recebidos para um `PipedInputStream` (4 KB) e escritas via `OutputStream` na característica de TX. Timeout de descoberta: 8 s.

---

### 2.3 `MediaListenerService.java`

Estende `NotificationListenerService` e requer permissão especial de **Acesso a notificações** concedida pelo usuário.

- Escuta sessões ativas do `MediaSessionManager`, priorizando a sessão em `STATE_PLAYING` (ou a primeira com metadados).
- Expõe o estado em campos `public static volatile`: `title`, `artist`, `appName`, `packageName`, `playing`, `durationMs`, `positionMs`, `positionUpdatedMs`, `art` e `listenerConnected`.
- `progress()`: calcula fração `0..1` da faixa atual extrapolando o tempo decorrido desde `positionUpdatedMs` (retorna `-1` se duração desconhecida).
- `transport(int keyCode)`: envia `play()`, `pause()`, `skipToNext()` ou `skipToPrevious()` diretamente ao `MediaController` ativo; se não houver sessão ativa, a `MainActivity` usa fallback via `AudioManager.dispatchMediaKeyEvent(...)`.

---

### 2.4 `TripStore.java`

Gerencia o histórico de viagens e inteligência de combustível em `SharedPreferences("p208")`:

- `TANK_CAPACITY_L = 55.0` (tanque do Peugeot 208) e `MAX_HISTORY = 20`.
- `estimateRangeKm(fuelLevelPct, avgKml)`: calcula autonomia restante em km.
- `archiveTrip(...)`: grava viagem no array JSON `trip_history` se `distanceKm >= 0.2`.
- `loadHistory(prefs)` / `clearHistory(prefs)`: lê (mais recente primeiro) e limpa o histórico.
- `fuelAdvice(prefs, priceEthanol, priceGasoline)`: compara custo/km real usando viagens acumuladas (>0,5 L em cada combustível) ou cai para a regra dos 70% quando ainda não há histórico nos dois.

---

### 2.5 `MaintenanceStore.java`

Controla o hodômetro estimado, lembretes de manutenção preventiva e backup de configurações:

- Hodômetro em `odometer_km` (`currentOdometerKm`, `setOdometerKm`, `addOdometerKm` — incrementado automaticamente conforme o carro roda).
- 4 itens pré-configurados pro motor EC5:
  - `maint_oil`: Óleo + filtro — 10.000 km
  - `maint_air`: Filtros ar / cabine / combustível — 15.000 km
  - `maint_belt`: Correia dentada / velas — 50.000 km
  - `maint_brakes`: Revisão freios / fluido — 30.000 km
- `urgentAlert(prefs)`: retorna `"REVISÃO VENCIDA"` ou `"REVISÃO EM X km"` quando faltam ≤ 500 km.
- `exportPrefsJson(prefs)` / `importPrefsJson(prefs, json)`: serializa e restaura todas as chaves de `SharedPreferences` preservando os tipos (`b`, `i`, `l`, `f`, `s`) em formato JSON versionado (`schema: 1`).

---

### 2.6 `RemoteServer.java`

Servidor HTTP/1.1 + SSE minimalista sobre `ServerSocket`, sem bibliotecas externas.

#### Rede e segurança
- **Bind restrito:** escuta exclusivamente no `InetAddress` IPv4 da interface Wi-Fi (nunca `0.0.0.0`), tentando portas `8080` a `8085`.
- **Autenticação:** gera token aleatório de 128 bits (`SecureRandom`, Base64 URL-safe sem padding). Validação em tempo constante com `MessageDigest.isEqual`. O token nunca é gravado em log.
- **Proteções:** whitelist estrita de rotas, sem cabeçalhos CORS, limite de 8 KB para headers e 8 KB para corpo, `SO_TIMEOUT = 5000 ms` para requisições HTTP, limite de 12 clientes SSE simultâneos e rate limit por IP (30 comandos a cada 2 s).
- **Rotação de sessão:** `rotateToken()` gera novo token, fecha todos os sockets SSE ativos e limpa a lista de clientes conectados.

#### Endpoints

| Método e Rota | Autenticação | Comportamento |
|---|---|---|
| `GET /` | Pública | Serve `assets/remote.html` (`Cache-Control: no-store`) |
| `GET /api/state` | Header `X-Remote-Token` | Retorna estado atual em JSON (`401` sem token válido) |
| `GET /api/events` | Header `X-Remote-Token` ou `?t=TOKEN` | Abre stream SSE (`text/event-stream`), envia estado inicial e push a cada mudança + `: keepalive` a cada 15 s |
| `POST /api/command` | Header `X-Remote-Token` | Executa comando JSON `{ "cmd": "...", "value": ... }` (`429` se exceder rate limit, `413` se > 8 KB) |
| Qualquer outra | — | `404 Not Found` |

#### Contrato de comandos (`POST /api/command`)
- `volume.set` (`value`: `0..maxVolume`)
- `volume.step` (`value`: `+1` ou `-1`)
- `volume.mute`
- `media.playPause`, `media.next`, `media.previous`
- `screen.show` (`value`: `"home" | "obd" | "apps" | "settings"`)
- `theme.set` (`value`: `"light" | "dark"`)

#### Contrato de estado JSON (`GET /api/state` e evento SSE `state`)
```json
{
  "volume": 10,
  "maxVolume": 15,
  "muted": false,
  "media": { "title": "...", "artist": "...", "app": "...", "playing": true },
  "theme": "light",
  "screen": "home",
  "accent": "#6D28D9",
  "version": "1.3.0"
}
```

---

### 2.7 `QrCodeEncoder.java`

Implementação própria e autocontida de QR Code conforme ISO/IEC 18004:

- **Capacidade:** versões 1 a 10 (até 271 bytes em modo Byte, EC Level L — URLs do controle remoto têm ~50–55 bytes e geram matriz 29×29 ou 33×33).
- **Pipeline:** escolha automática da menor versão → codificação de bits em modo Byte (`0100`) com padding `0xEC`/`0x11` → correção de erro Reed-Solomon sobre GF(256) (polinômio `0x11D`) com intercalação de blocos → desenho dos padrões de função (finder, timing, alignment, dark module, version info ≥ 7) → posicionamento dos codewords em zigue-zague → avaliação das 8 máscaras por penalidade → gravação do format info BCH(15,5) → renderização em `Bitmap.Config.RGB_565` com quiet zone de 4 módulos.

---

## 3. Interface Web (`assets/remote.html`)

- Arquivo único offline (zero fontes, scripts ou imagens externas).
- Na abertura via QR (`http://IP:PORTA/?t=TOKEN`), salva o token em `sessionStorage` e remove `?t=` da barra de endereço com `history.replaceState`.
- Sincroniza estado via `EventSource('/api/events?t=...')` e adapta a variável CSS `--accent` à cor de destaque ativa do launcher.
- Se receber `401` (token ausente ou rotacionado na central), encerra o SSE, limpa o `sessionStorage` e exibe tela pedindo novo escaneamento do QR.
- O slider de volume usa debounce de 150 ms para evitar rajadas de requisições.

---

## 4. Persistência (`SharedPreferences "p208"`)

| Grupo | Chaves principais |
|---|---|
| Carro e visual | `car_name`, `engine_name`, `car_color`, `accent_color`, `theme_light`, `keep_screen_on`, `clock_24h` |
| Brilho | `brightness_night_mode`, `brightness_day`, `brightness_night`, `brightness_auto` |
| Combustível e viagens | `fuel_ethanol`, `price_ethanol`, `price_gasoline`, `fuel_calib`, `trip_km`, `trip_fuel`, `trip_ms`, `refuel_km`, `refuel_fuel`, `refuel_ms`, `trip_history` |
| OBD2 | `obd_mac`, `obd_name`, `obd_mode`, `obd_auto`, `vehicle_vin` |
| Direção e manutenção | `shift_light_mode`, `speed_limit_kmh`, `odometer_km`, `maint_oil`, `maint_air`, `maint_belt`, `maint_brakes` |
| Dock e apps | `recent_apps`, `pinned_apps`, `hidden_apps` |
| Clima | `weather_enabled`, `weather_city`, `weather_use_gps`, `weather_temp`, `weather_max`, `weather_min`, `weather_rain`, `weather_label`, `weather_hours`, `weather_tomorrow`, `weather_updated` |

Arquivo extra em armazenamento interno: `filesDir/car_custom.jpg` (foto personalizada do carro redimensionada e com orientação EXIF corrigida).

---

## 5. Permissões (`AndroidManifest.xml`)

| Permissão | Uso | Comportamento sem ela |
|---|---|---|
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (≤ API 30), `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` | Pareamento e conexão com ELM327 (SPP e BLE) | OBD2 fica indisponível; modo demo e demais telas funcionam |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Clima por GPS (opcional) e velocidade fallback via GPS | Clima usa cidade manual (`Valinhos`); velocidade vem só do OBD2 |
| `INTERNET` | Open-Meteo (clima), ELM327 Wi-Fi e `ServerSocket` local | Clima mantém último cache; controle remoto/OBD2 Wi-Fi indisponíveis |
| `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Detectar rede Wi-Fi ativa e IPv4 local no Controle Remoto | Tela de controle remoto informa sem rede |
| `PACKAGE_USAGE_STATS` (especial) | Ler apps recentes do sistema no dock | Usa histórico de apps abertos pelo próprio launcher |
| `BIND_NOTIFICATION_LISTENER_SERVICE` (especial) | `MediaListenerService` ler música tocando e controlar sessão | Pill convida a ativar; botões usam fallback de media keys |
| `WRITE_SETTINGS` (especial, em runtime) | Aplicar brilho diurno/noturno ao sistema inteiro | Degrada silenciosamente para brilho apenas na janela do launcher |

---

## 6. Modelo de Threads e Concorrência

| Thread / Executor | Responsável | O que faz |
|---|---|---|
| `main` (UI Thread) | `MainActivity` + `Handler ui` | Construção/atualização de views, `tickRunnable` (500 ms), execução de comandos remotos (`ui.post`) |
| `obdThread` | `MainActivity` | I/O bloqueante com `ObdTransport`, parsing de PIDs e escrita nos campos `volatile` de `Telemetry` |
| `weather` (sob demanda) | `MainActivity` | Requisição HTTPS ao Open-Meteo e gravação em cache nas `SharedPreferences` |
| `p208-remote-accept` | `RemoteServer` | Loop `ServerSocket.accept()` enquanto o controle remoto está ligado |
| `requestPool` (`CachedThreadPool`) | `RemoteServer` | Parsing HTTP, validação de token, dispatch de comandos e abertura de streams SSE |
| `keepAliveScheduler` | `RemoteServer` | Envia `: keepalive` a cada 15 s para manter conexões SSE vivas no Safari/Chrome |
