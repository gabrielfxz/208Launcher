# Plano de Melhorias e Novas Funcionalidades — 208 Launcher v1.2

Ordem de implementação acordada.

## Bloco 1 — Melhorias e correções no que já existe

- [x] **1. Overflow na tela OBD2**: envolver a barra `actions` em `HorizontalScrollView` (sem barra de rolagem) e adicionar `ScrollView` interno nos cards `VIAGEM ATUAL` e `MOTOR` para evitar cortes em 1280×720.
- [x] **2. Ripple em `chipButton()` e `settingRow()`**: aplicar `rippleBg` para feedback visual de toque consistente em todas as telas.
- [x] **3. GPS em runtime**: acionar `startGpsSpeed()` dentro de `onRequestPermissionsResult` assim que `ACCESS_FINE_LOCATION` for concedida.
- [x] **4. Indicador de app fixado no footer**: destacar visualmente as pills fixadas (`pinned_apps`) com borda na cor primária e marcador discreto.
- [x] **5. Gaveta de apps aprimorada**: adicionar campo de busca rápida e opção (toque longo) para ocultar/mostrar apps indesejados da central (`hidden_apps`).

## Bloco 2 — Novas funcionalidades

- [x] **6. Shift Light (câmbio manual EC5)**: indicador visual discreto de troca de marcha no `TachView` com modos configuráveis (Desligado / Eco 2.800 rpm / Esportivo 5.800 rpm).
- [x] **7. Alerta de velocidade**: limite configurável (Desligado / 60 / 80 / 100 / 110 / 120 km/h) com destaque visual em âmbar/vermelho no `TachView` e no Modo Rodovia quando excedido.
- [x] **8. Calculadora Etanol vs Gasolina real**: comparar custo/km usando os preços configurados e a média real salva no histórico de viagens (fallback para regra dos 70% se ainda não houver histórico de ambos).
- [x] **9. Lembretes de manutenção por km**: cadastro e acompanhamento de itens (óleo, filtros, correia/velas, freios) com alerta visual quando faltar ≤ 500 km ou estiver vencido.
- [x] **10. Backup e restauração JSON**: exportar/importar configurações, calibração, preços, apps fixados/ocultos, manutenção e histórico via Storage Access Framework (sem permissões extras).
