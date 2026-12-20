---
name: "208 Launcher"
description: "Dual-mode (Porsche-inspired bright light mode default & deep automotive dark mode) design system with electric purple accents for the Peugeot 208 Griffe 10-inch Android head unit."
---

> **Implementado na v0.5.0** do app (o redesign foi especificado como
> "v0.4.0", mas a v0.4.0 publicada foi a do clima; os dois foram fundidos
> na v0.5.0). Temperatura da barra superior = clima online (Open-Meteo).

## Overview

**208 Launcher** is a dedicated 10-inch landscape automotive infotainment and OBD2 trip-computer interface for the Peugeot 208 Griffe 1.6 16V (EC5) running on the Essgoo 10" Android head unit. Taking direct inspiration from modern Porsche light-mode digital cockpits, the **v0.4.0 cockpit redesign** pairs crisp alabaster and cool pearl surfaces with electric purple telemetry accents for daytime legibility, while offering a calibrated deep-navy dark mode for night driving. Every control is sized for quick glanceability and confident touch interaction inside a moving vehicle.

## Colors

The color system is anchored by a deep royal purple primary (`#5300B7` in light mode, `#D3BBFF` in dark mode) and a vibrant electric violet secondary (`#712AE2` in light mode, `#D2BBFF` in dark mode), paired with cool neutral surfaces (`#F8F9FF` and `#FFFFFF` in light mode; `#031427` and `#0B1C30` in dark mode). Semantic status colors (`success` for OBD2 connection, `error` for fault codes/disconnect) remain distinct from decorative accents.

Cockpit-specific tokens (`cockpit.*`) extend the base Material-style palette for the tachometer arc, consumption area chart, vehicle studio floor ring, and sculpted bottom dock introduced in v0.4.0.

```yaml
colors:
  swatch-purple: "#7C3AED"
  swatch-blue: "#3B82F6"
  swatch-green: "#22C55E"
  swatch-coral: "#F87171"
  swatch-amber: "#F59E0B"
  swatch-teal: "#14B8A6"
  light:
    primary: "#5300B7"
    on-primary: "#FFFFFF"
    primary-container: "#6D28D9"
    on-primary-container: "#DAC5FF"
    secondary: "#712AE2"
    on-secondary: "#FFFFFF"
    secondary-container: "#8A4CFC"
    on-secondary-container: "#FFFBFF"
    tertiary: "#6B3000"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#8F4200"
    on-tertiary-container: "#FFC19E"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#93000A"
    success: "#15803D"
    on-success: "#FFFFFF"
    background: "#F8F9FF"
    on-background: "#0B1C30"
    surface: "#F8F9FF"
    surface-dim: "#CBDBF5"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#EFF4FF"
    surface-container: "#E5EEFF"
    surface-container-high: "#DCE9FF"
    surface-container-highest: "#D3E4FE"
    on-surface: "#0B1C30"
    surface-variant: "#E9DFF4"
    on-surface-variant: "#4A4455"
    outline: "#7B7486"
    outline-variant: "#CCC3D7"
    inverse-surface: "#213145"
    inverse-on-surface: "#EAF1FF"
    inverse-primary: "#D3BBFF"
    cockpit:
      tach-track: "rgba(204, 195, 215, 0.45)"
      tach-active-start: "#5300B7"
      tach-active-end: "#712AE2"
      tach-high-rpm-zone: "rgba(113, 42, 226, 0.22)"
      tach-inner-halo: "rgba(255, 255, 255, 0.90)"
      chart-stroke: "#712AE2"
      chart-fill-start: "rgba(113, 42, 226, 0.22)"
      chart-fill-end: "rgba(113, 42, 226, 0.00)"
      stage-ring: "rgba(113, 42, 226, 0.28)"
      stage-horizon-glow: "rgba(211, 187, 255, 0.30)"
      stage-contact-shadow: "rgba(11, 28, 48, 0.24)"
      dock-surface: "rgba(255, 255, 255, 0.94)"
      home-fab-start: "#5300B7"
      home-fab-end: "#712AE2"
  dark:
    primary: "#D3BBFF"
    on-primary: "#3F008D"
    primary-container: "#6D28D9"
    on-primary-container: "#DAC5FF"
    secondary: "#D2BBFF"
    on-secondary: "#3F008E"
    secondary-container: "#6001D1"
    on-secondary-container: "#C9AEFF"
    tertiary: "#FFB68B"
    on-tertiary: "#522300"
    tertiary-container: "#8F4200"
    on-tertiary-container: "#FFC19E"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
    success: "#4ADE80"
    on-success: "#052E16"
    background: "#031427"
    on-background: "#D3E4FE"
    surface: "#031427"
    surface-dim: "#031427"
    surface-bright: "#2A3A4F"
    surface-container-lowest: "#000F21"
    surface-container-low: "#0B1C30"
    surface-container: "#102034"
    surface-container-high: "#1B2B3F"
    surface-container-highest: "#26364A"
    on-surface: "#D3E4FE"
    surface-variant: "#4A4455"
    on-surface-variant: "#CCC3D7"
    outline: "#958DA1"
    outline-variant: "#4A4455"
    inverse-surface: "#D3E4FE"
    inverse-on-surface: "#213145"
    inverse-primary: "#7331DF"
    cockpit:
      tach-track: "rgba(149, 141, 161, 0.25)"
      tach-active-start: "#6D28D9"
      tach-active-end: "#D3BBFF"
      tach-high-rpm-zone: "rgba(210, 187, 255, 0.18)"
      tach-inner-halo: "rgba(27, 43, 63, 0.55)"
      chart-stroke: "#D2BBFF"
      chart-fill-start: "rgba(210, 187, 255, 0.26)"
      chart-fill-end: "rgba(210, 187, 255, 0.00)"
      stage-ring: "rgba(211, 187, 255, 0.28)"
      stage-horizon-glow: "rgba(109, 40, 217, 0.24)"
      stage-contact-shadow: "rgba(0, 15, 33, 0.65)"
      dock-surface: "rgba(11, 28, 48, 0.94)"
      home-fab-start: "#6D28D9"
      home-fab-end: "#8A4CFC"
```

## Typography

**Afacad Flux** drives all display numerals (speed, consumption, clock) and section titles with crisp geometric precision. **Radio Canada Big** handles labels, settings rows, and status descriptions for rapid legibility at arm's length. **Source Code Pro** is reserved for technical ECU/VIN identifiers and tabular telemetry.

**Tabular numerals:** Apply `font-variant-numeric: tabular-nums` in HTML prototypes and `setFontFeatureSettings("tnum")` on Android `TextView`/`Paint` instances for every live numeric readout (speed, RPM, consumption, trip distance, cost, temperature, voltage, clock) so values do not jitter horizontally during polling updates.

**Android font bundling:** Because the launcher is pure Java without external dependencies, bundle `.ttf`/`.otf` files for **Afacad Flux**, **Radio Canada Big**, and **Source Code Pro** under `app/src/main/res/font/` (or `assets/fonts/`) and cache `Typeface` instances at startup rather than relying on system fonts or runtime font downloads.

```yaml
typography:
  display-lg:
    fontFamily: "Afacad Flux"
    fontSize: 64px
    fontWeight: 700
    lineHeight: 68px
    letterSpacing: -1.5px
    fontFeatureSettings: "tnum"
  display-lg-mobile:
    fontFamily: "Afacad Flux"
    fontSize: 32px
    fontWeight: 700
    lineHeight: 36px
    letterSpacing: -0.5px
    fontFeatureSettings: "tnum"
  display-md:
    fontFamily: "Afacad Flux"
    fontSize: 44px
    fontWeight: 700
    lineHeight: 48px
    letterSpacing: -0.75px
    fontFeatureSettings: "tnum"
  display-md-mobile:
    fontFamily: "Afacad Flux"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 32px
    letterSpacing: -0.25px
    fontFeatureSettings: "tnum"
  headline-lg:
    fontFamily: "Afacad Flux"
    fontSize: 32px
    fontWeight: 600
    lineHeight: 38px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Afacad Flux"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 30px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Radio Canada Big"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 26px
    letterSpacing: 0px
  title-md:
    fontFamily: "Radio Canada Big"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0.1px
  body-lg:
    fontFamily: "Radio Canada Big"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Radio Canada Big"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Radio Canada Big"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 18px
    letterSpacing: 0.2px
  label-sm:
    fontFamily: "Radio Canada Big"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 14px
    letterSpacing: 0.6px
  mono-sm:
    fontFamily: "Source Code Pro"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0px
    fontFeatureSettings: "tnum"
```

## Layout & Spacing

Designed for a 10-inch landscape Android head unit (`1280×720` primary `16:9` aspect ratio; scale cleanly up to `1280×800`). Secondary UI controls keep a minimum `44px` (`44dp`) touch height, while primary driving actions in the bottom dock and fuel selector target at least `48px` (`48dp`) height.

### Home Cockpit Architecture (v0.4.0)

The home screen uses a fixed 3-zone vertical stack over a full-bleed canvas (no outer tablet bezel or frame):

1. **Top status bar (slim):**
   - *Left:* clock (`10:54`), ambient/weather temperature (see PID/source note in *Components*), short date (`Dom, 20 dez`).
   - *Center:* wide-tracked minimalist wordmark (`PEUGEOT 208`).
   - *Right:* OBD2 connection indicator, Bluetooth icon, fuel/tank `%` indicator, and the rounded `Claro`/`Escuro` toggle pill.
2. **Main 3-column cockpit body:**
   - *Left column (~23%):* **`COMPUTADOR OBD2`** card (status tag, average consumption readout, smooth trend area chart, instantaneous readout footer with chevron) stacked above the circular **`CARGA MOTOR`** dial pod (concentric rings, crosshair dot/arc, `%`, and formatted RPM readout).
   - *Center hero column (~54%):* large semicircular **RPM tachometer arc** (`0`–`8`, `1/MIN x 1000`) framing speed (`km/h`), `EC5 · ETANOL`/`GASOLINA` pill, and `OBD2 ATIVO` status dot; below it, the **silver Peugeot 208 studio stage** overlapping the lower opening of the arc above a luminous elliptical ring. Beneath the vehicle sits the horizontal **floating trip & media strip**: `VIAGEM` card | compact Spotify media pill | `CUSTO/KM` card.
   - *Right column (~23%):* **`STATUS DO VEÍCULO`** container with 4 nested telemetry sub-cards (icon badge, label, horizontal progress bar, right-aligned tabular value) stacked above the circular **`COMBUSTÍVEL`** mode pod (`ETANOL` / `GASOLINA` pill selector + `Calib.`).
3. **Bottom sculpted dock bar:**
   - Recessed horizontal bar with a concave curved center cradle housing the raised circular **Home** button (car silhouette).
   - Symmetrical shortcut allocation for driving legibility: **4 shortcuts on the left** (`Maps`, `Waze`, `Spotify`, `CarPlay`) and **4 shortcuts on the right** (`Rádio`, `OBD2`, `Apps`, `Config`). `Bluetooth` and `YouTube` reside inside the `Apps` drawer (with customizable dock slots as a future enhancement).
4. **System inset / height safety (`1280×720` vs `1280×800`):**
   - Prefer immersive sticky mode on Android. When system status or navigation bars remain visible, derive bottom dock padding and vertical card compression from `DisplayMetrics` / `WindowInsets` so dock labels and the curved cradle are never clipped.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  section: 40px
  page-margin: 24px
```

## Elevation & Depth

Hierarchy relies on tonal layering (`surface` → `surface-container-low` → `surface-container-lowest`) paired with subtle hairline borders (`outline-variant`) and soft diffused ambient shadows in light mode. Avoid heavy drop shadows or pure `#000000` backgrounds in dark mode.

**Head-unit GPU performance budget:** On Android head units such as the Essgoo 10" (4 GB RAM), avoid real-time backdrop blurs (`RenderEffect`/heavy software blur) and per-frame shadow recalculations inside `Canvas.onDraw()`. Build depth with tonal fills, hairline strokes, cached `RadialGradient` / `LinearGradient` shaders, and pre-baked static layer bitmaps whenever possible.

## Shapes

Modern automotive squircles, pills, and sculpted circular cockpit pods define the shape language: `24px` (`xl`) for primary dashboard cards (`COMPUTADOR OBD2`, `STATUS DO VEÍCULO`), `16px` (`lg`) for nested telemetry rows, app icon tiles, and trip/media strip cards, `12px` (`md`) for buttons and settings rows, and `full` (`9999px`) for status pills, progress bars, and circular pods.

- **Circular Dial Pods (`CARGA MOTOR`, `COMBUSTÍVEL`):** Concentric circular recessed surfaces matching the lower corner anchor geometry of the cockpit.
- **Sculpted Dock Cradle:** Full-width bottom surface featuring a concave central dip (`Path` + symmetric `cubicTo()` Bezier curve in custom Android `View`) wrapping the raised circular Home button.

```yaml
rounded:
  sm: 6px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Touch feedback is immediate (`100ms` ease-out) for dock icons, toggles, and buttons, while theme transitions and panel switches settle smoothly (`220ms`) without layout shift. Live telemetry gauges (`rpm`, engine load dot) should interpolate between ELM327 polling samples so arcs move fluidly instead of stepping abruptly.

```yaml
motion:
  state-change:
    duration: 100ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  telemetry-smooth:
    duration: 180ms
    delay: 0ms
    timingFunction: cubic-bezier(0.22, 1, 0.36, 1)
```

## Voice & Content Strategy

All UI copy is in **Brazilian Portuguese (pt-BR)**, concise, scannable, and free of filler words. Use `tabular-nums` for all telemetry values (`km/h`, `km/L`, `rpm`, `°C`, `V`, `R$`, `%`) and explicit action verbs for controls (`Conectar OBD2`, `Zerar viagem`, `Ler falhas`).

- **Uppercase with tracking (`letter-spacing: 0.6px–1px`):** Reserved strictly for micro-section headers (`COMPUTADOR OBD2`, `STATUS DO VEÍCULO`), circular pod titles (`CARGA MOTOR`, `COMBUSTÍVEL`), mini-card metric labels (`VIAGEM`, `CUSTO/KM`), status row keys (`TANQUE`, `BATERIA`, `MOTOR`, `TEMP. ÓLEO`), and active fuel/powertrain pills (`EC5 · ETANOL`, `ETANOL`, `GASOLINA`, `OBD2 ATIVO`).
- **Sentence case:** Used for primary metric labels (`Consumo médio`, `Instantâneo`), navigation/dock labels (`Maps`, `Rádio`, `Apps`, `Config`), theme pill (`Claro`, `Escuro`), buttons, settings rows, and descriptions.
- **Number formatting (pt-BR):** Decimal comma (`8,7 km/L`, `14,1 V`, `R$ 0,49`) and tight thousands separator without extra spaces (`2.100 rpm`).

## Components

### Canonical Cockpit Components (v0.4.0)

- **Top Status Bar:** Clock, date, optional ambient temperature (from OBD2 ambient air temperature PID when exposed, optional online weather source, or hidden when unavailable), centered `PEUGEOT 208` wordmark, OBD2/BT/fuel quick indicators, and `Claro`/`Escuro` pill.
- **Tachometer Arc Gauge (custom `View`):** Semicircular `0`–`8` scale. Dynamic active purple gradient sweep must strictly run from **`0` to `rpm / 1000`**, never floating mid-scale. Maintain the `6`–`8` segment as a static subtle highlight band (`tach-high-rpm-zone`). Displays center speed numeral, `km/h`, fuel/engine badge, and live OBD2 status dot.
- **Vehicle Studio Stage:** Cutout PNG of the silver Peugeot 208 (or user-selected custom photo from device picker) anchored with soft contact shadow over a `RadialGradient` elliptical glow ring.
- **OBD2 Consumption Card:** Header + status indicator, average consumption (`display-md`), smooth `Path` trend line with vertical gradient fill and circular endpoint dot, and instantaneous consumption footer (`>` opens detailed OBD2 view).
- **Vehicle Status Card & EC5 PID Fallbacks:** Four nested telemetry rows with icon badge, label, slim progress bar, and right-aligned tabular value. Default layout shows `TANQUE`, `BATERIA`, `MOTOR`, and `TEMP. ÓLEO`; when the EC5 ECU does not expose fuel level or oil temperature PIDs, slots fall back automatically (or via Settings) to commonly available metrics such as intake air temperature (`ADMISSÃO`), `MAP`, ignition advance (`IGNIÇÃO`), or trip time (`TEMPO`).
- **Engine Load Pod (`CARGA MOTOR`):** Concentric circular dial with subtle crosshair grid, dynamic dot/arc reflecting ECU load `%`, and formatted RPM caption.
- **Fuel Mode Pod (`COMBUSTÍVEL`):** Circular selector switching `ETANOL` / `GASOLINA` AFR estimation and displaying current calibration multiplier (`Calib. XX%`). Tapping calibration opens the OBD2 adjustment screen.
- **Floating Trip & Media Strip:** `VIAGEM` card (`km`), Spotify player pill (album art, title, artist, prev/play-pause/next), and `CUSTO/KM` card (`R$`).
- **Sculpted Curved Dock:** Concave center cradle `View` with elevated circular Home button and 4+4 app shortcut slots. Populate shortcuts using real installed app icons via Android `PackageManager` with clean vector fallbacks.

### Shared HTML Sticker Sheet Primitives

If still maintained in the repository, base primitive templates live under `components/` (`<!-- COMPONENT: name -->` markers):

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Tabs** → `@components/tabs.html` — `tabs-horizontal`, `tabs-with-icon`
- **Toggle** → `@components/toggle.html` — `toggle-standard`, `toggle-label`, `toggle-description`
