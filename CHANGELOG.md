# Changelog

Todas as mudanças relevantes deste projeto são documentadas aqui.
Formato baseado em [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/).

## [Unreleased]

## [1.3.0] - 2026-12-23

### Added
- **Controle Remoto Web** na rede local (Configurações → Controle pelo celular (Wi-Fi)):
  - Servidor HTTP + SSE leve em `RemoteServer.java` rodando dentro da `MainActivity` (sem foreground service e sem dependências externas), com bind restrito ao IPv4 do Wi-Fi nas portas `8080–8085`.
  - Encoder QR leve em Java puro (`QrCodeEncoder.java`) com cache em memória para pareamento instantâneo sem travar a UI.
  - Página web mobile-first offline (`assets/remote.html`) com controle de volume (slider com debounce, −/mudo/+), mídia (anterior/play-pause/próxima e faixa tocando), troca de telas (Home, OBD2, Apps, Configurações) e tema Claro/Escuro em tempo real via SSE.
  - Segurança de sessão: token aleatório de 128 bits comparado em tempo constante, validação obrigatória em `/api/*`, rotação de QR derrubando clientes antigos, limite de 8 KB por requisição, timeout de leitura, rate limit por IP e lista de dispositivos conectados.
  - Monitoramento de Wi-Fi via `ConnectivityManager.NetworkCallback` para atualizar estado e regenerar o QR automaticamente se o IP mudar.
  - Permissões `ACCESS_NETWORK_STATE` e `ACCESS_WIFI_STATE`.

### Changed
- Troca de tema (`recreate()`) preserva o servidor de controle remoto ativo e os clientes conectados.

## [1.2.0] - 2026-12-20

### Added
- Gaveta de apps com busca rápida e opção de ocultar/exibir apps.
- Shift Light EC5 (Eco 2.800 rpm / Esportivo 5.800 rpm) e alerta de limite de velocidade (60–120 km/h) no cockpit e Modo Rodovia.
- Comparador real Etanol vs Gasolina, lembretes de manutenção por km e backup/restauração em JSON via SAF.

### Changed
- Barra de ações OBD2 com scroll horizontal e cards Viagem/Motor com scroll interno; feedback ripple em chips e linhas de configuração; marcador visual nos apps fixados no dock.

## [1.1.0] - 2026-12-20

### Added
- Suporte OBD2 expandido via `ObdTransport` (Bluetooth SPP, BLE GATT e Wi-Fi TCP) com reconexão automática a cada 15 s e fallback de velocidade por GPS.
- Alertas visuais EC5 (motor >102 °C, bateria <11,8/>14,9 V, tanque <15%, MIL), autonomia estimada (55 L), contador "Desde o abastecimento", histórico de viagens, fixar apps favoritos no dock e Modo Rodovia.
- Play/Pause dinâmico com barra de progresso da faixa e ícones vetoriais sem emojis na barra superior.
