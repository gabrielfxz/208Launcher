# Plano de Melhorias e Novas Funcionalidades — 208 Launcher v1.1

Ordem de implementação acordada para manter consistência e rastreabilidade.

## Bloco 1 — Melhorias rápidas (código e UX atual)

- [x] **1. Feedback de toque (`RippleDrawable`)**: aplicar efeito ripple/pressionado nos botões do footer, pills de apps, cards clicáveis e controles principais para resposta tátil imediata na tela 10".
- [x] **2. Play/Pause dinâmico + progresso de mídia**: expor estado `isPlaying`, posição e duração no `MediaListenerService`, alternar `ic_play` / `ic_pause` no botão central e exibir barra de progresso fina na pill de música.
- [x] **3. Remover emojis residuais**: substituir `⛽` em `homeIndicatorsTv` e `☀`/`☾` em `brightnessBtnTv` por ícones vetoriais (`ic_fuel`, `ic_sun`, `ic_moon`).
- [x] **4. Versão dinâmica em `showAbout()`**: ler `PackageInfo.versionName` em vez de `"v0.6.1"` hardcoded.
- [x] **5. Limpeza de código e assets mortos**: remover `StageRingView`, `DockBgView`, `LoadPodView`, `hueRotationMatrix` e arquivos órfãos (`car_stage_light.png`, `car_stage_dark.png`, `car.jpg`).
- [x] **6. Reconexão OBD2 resiliente**: retry automático com backoff (15s) em caso de queda de conexão quando `obd_auto` estiver ativo.
- [x] **7. Modularização sem dependências externas**: extrair módulos coesos do `MainActivity.java` (`TripStore`, `ObdTransport`, `WeatherClient`) mantendo Java puro, zero libs externas e build leve.

## Bloco 2 — Novas funcionalidades

- [x] **8. Fallback de velocidade via GPS**: usar `LocationManager` quando OBD2 estiver desconectado para alimentar o velocímetro com velocidade real e tag discreta `GPS`.
- [x] **9. Alertas visuais do motor (EC5)**: destaque âmbar/vermelho nos sub-cards e indicador superior quando arrefecimento > 102 °C, bateria < 11,8 V ou > 14,9 V, tanque < 15% ou DTC ativo.
- [x] **10. Autonomia estimada + "Desde o abastecimento"**: cálculo de km restantes (tanque 55 L × média) e acumulador separado para acompanhar consumo/distância desde o último abastecimento.
- [x] **11. Fixar apps favoritos no footer**: toque longo em uma pill recente para fixar/soltar o app no dock superior (combinando fixados + recentes dinâmicos).
- [x] **12. Histórico de viagens**: salvar resumo automático (data/hora, distância, média km/L, custo R$, tempo) ao finalizar/zerar viagem e exibir lista na tela OBD2.
- [x] **13. Modo Rodovia / Noite Profunda**: overlay minimalista quase preto exibindo apenas velocidade grande e relógio para direção noturna sem fadiga visual (1 toque para entrar/sair).
- [x] **14. OBD2 Wi-Fi e BLE**: suporte a adaptadores ELM327 via Wi-Fi TCP (`192.168.0.10:35000`, configurável) e BLE GATT (`FFF0`/`FFE0`) além do Bluetooth clássico SPP.
