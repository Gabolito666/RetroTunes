# Propuestas de Optimización de Rendimiento y Portadas Animadas — RetroTunes

**URL analizada:** `https://retrotunes.onrender.com/`  
**Fecha del análisis:** 2026-12-02  
**Objetivos:**
1. Reducir el tiempo de carga del sitio en Render a **menos de 7 segundos**.
2. Lograr que las portadas dinámicas se reproduzcan con fluidez (**>= 30 FPS reales** y sin tirones ni incompatibilidades de navegador).

---

## 1. Diagnóstico medido en producción

Las mediciones se realizaron directamente contra `https://retrotunes.onrender.com/` mediante Playwright (Chromium headless y Google Chrome real con decodificación HEVC), inspección HTTP (`HEAD`/`GET`) de cabeceras/pesos y análisis de streams de vídeo con `ffprobe`.

### 1.1 Tiempos de carga y métricas de red observadas

| Ruta / Escenario | Carga total (`load`) | TTFB | FCP | `DOMContentLoaded` | Peticiones / Detalles clave |
|---|---:|---:|---:|---:|---|
| **`/` (Home)** | **4,198 ms** | 339 ms | **3,892 ms** | 3,870 ms | 9 respuestas (`HTML`: 3,566 B transferidos / 15,379 B sin comprimir). CSS/fuentes de CDN bloquean el primer pintado ~3.5 s. |
| **`/catalogo` (1.ª carga, Chromium)** | **13,913 ms** | 410 ms | 764 ms | 936 ms | **1,242 respuestas** (**933 de Spotify**, **216 rangos `206` de vídeo**). HTML: 14,341 B transferidos / 355,338 B decodificados; 2,351 nodos DOM; 28 `<video>`; 65 `<iframe>`; 37 `<img>`. |
| **`/catalogo` (Recarga cálida, Chromium)** | **11,087 ms** | 413 ms | 560 ms | 680 ms | **1,257 respuestas** (**961 de Spotify**, **203 rangos `206` de vídeo**). |
| **`/catalogo` (Google Chrome real)** | **19,538 ms** | — | — | — | **28 de 28 `<video>`** iniciaron carga (`loadedCount: 28`) pese a haber solo **2 visibles**. Portadas visibles: **0 FPS y 11.3 FPS** con **17–18 frames perdidos**. |
| **`/catalogo/detalle/7`** | **2,024 ms** (cálido) | **3,620 ms** (`HEAD` inicial) / 682 ms (navegación) | — | — | 1 solo `<video>` (`2160×2160`, `readyState: 4`, 0 frames perdidos): **23.7 FPS**. |

### 1.2 Auditoría de los vídeos de portadas animadas

- **Inventario en BD (`public.productos_musica`):** 76 registros totales (65 ítems de música visibles en `/catalogo`), **28** con `animated_artwork_url`, **65** con `spotify_album_id` y **76** con `imagen_url`.
- **Peso acumulado en `/catalogo`:** los **28 archivos `.mp4`** únicos en `mvod.itunes.apple.com` suman **1,043.64 MB** (`1,094,331,751` bytes), con tamaños individuales medidos entre **21.90 MB** (`22,967,141` B) y **76.31 MB** (`76,314,058` B).
- **Análisis con `ffprobe` de los archivos origen:**
  - Muestra 1 (`P630205500_..._2160x2160-.mp4`): **`hevc` (H.265 `Main 10`)**, `yuv420p10le` (10 bits), **`2160×2160` (4K cuadrado)**, `r_frame_rate: 24000/1001` (**~23.98 FPS**), `bit_rate: 12.53 Mbps`, duración `30.02 s`, `31.37 MB`.
  - Muestra 2 (`P1388711696_..._2160x2160-.mp4`): **`hevc` (H.265 `Main 10`)**, `yuv420p10le`, **`2160×2160`**, `r_frame_rate: 30/1` (**30 FPS**), `bit_rate: 14.07 Mbps`.
- **Variantes de URL en CDN de Apple:** sustituir `2160x2160` por `1080x1080`, `720x720`, `540x540`, `480x480` o `360x360` en la URL actual devuelve **HTTP 404** (no existen variantes MP4 más pequeñas directamente por cambio de nombre en esa ruta).
- **Compatibilidad de navegadores:** en Chromium sin codecs propietarios (o navegadores como Firefox / entornos sin decodificador HEVC Main 10), los 28 vídeos quedaron en `readyState: 0` sin poder reproducirse.

### 1.3 Cuellos de botella encontrados en el código y despliegue

1. **65 `<iframe>` de Spotify en una sola vista** ([`src/main/resources/templates/catalogo/listar.html`](src/main/resources/templates/catalogo/listar.html#L142-L149)) sin paginación en [`CatalogoController.java`](src/main/java/com/crud_relacional/com/controlador/CatalogoController.java): entre `DOMContentLoaded` (936 ms) y `load` (13.9–19.5 s), Spotify genera >930 peticiones de scripts, fetch, XHR, estilos e imágenes.
2. **Pre-carga masiva de 28 vídeos 4K HEVC** ([`listar.html`](src/main/resources/templates/catalogo/listar.html#L116-L120) y [`src/main/resources/static/js/main.js`](src/main/resources/static/js/main.js#L171-L270)): `initAnimatedCovers()` aplica `preload="auto"` a todos los `<video>` al cargar el DOM y registra `loadedmetadata`/`canplay` antes de que `IntersectionObserver` pause los que están fuera de pantalla. Además, los vídeos carecen de atributo `poster` con la imagen estática.
3. **Configuración de caché, sesiones y bloqueo de renderizado:**
   - [`src/main/resources/application.properties`](src/main/resources/application.properties#L16-L19) mantiene `spring.thymeleaf.cache=false`, `spring.jpa.show-sql=true`, `format_sql=true` y `ddl-auto=update`.
   - En la primera respuesta HTML aparecen URLs con `;jsessionid=...` (`/css/retrotunes.css;jsessionid=...` y `/js/main.js;jsessionid=...`) y los recursos estáticos responden con `Cache-Control: null` y `ETag: null`.
   - [`src/main/resources/templates/fragments/layout.html`](src/main/resources/templates/fragments/layout.html) carga Bootstrap CSS, Bootstrap Icons y Google Fonts de forma bloqueante y `<script>` sin `defer`.
   - [`src/main/resources/static/css/retrotunes.css`](src/main/resources/static/css/retrotunes.css#L411-L425) aplica `box-shadow` complejo y `transition` de `transform`/`scale` directamente sobre el elemento `<video class="animated-cover-media">`.
4. **Latencia Backend / Render / Spotify:**
   - [`render.yaml`](render.yaml#L2-L11) ejecuta en `plan: free`, región `oregon` (US-West), mientras el pooler de PostgreSQL en Supabase está en `aws-0-us-east-1` (US-East), con `healthCheckPath: /catalogo`.
   - [`SpotifyClientHelper.java`](src/main/java/com/crud_relacional/com/controlador/SpotifyClientHelper.java) usa `RestTemplate` síncrono sin timeouts explícitos, llamado tanto en [`DataInitializer.java`](src/main/java/com/example/app/DataInitializer.java) durante el arranque como síncronamente en `verDetalle(...)` dentro de `CatalogoController.java` (explicando picos de **3.62 s** de TTFB en `/catalogo/detalle/7`).

---

## 2. Propuestas para reducir el tiempo de carga por debajo de 7 segundos

### Propuesta A1 — Paginación real en `/catalogo` (Impacto: Muy Alto)
- **Qué cambiar:** Añadir paginación con Spring Data `Pageable` en `CatalogoController.java` y el repositorio de productos (por ejemplo, **12 o 16 productos por página** en lugar de renderizar todos los discos de música a la vez).
- **Beneficio:** Reduce ~75% el tamaño del HTML (de ~355 KB a <90 KB), baja los nodos DOM de ~2,350 a ~550–650 y limita drásticamente el número de portadas y reproductores por pantalla.

### Propuesta A2 — Patrón *Facade* (carga bajo demanda) para embeds de Spotify (Impacto: Crítico)
- **Qué cambiar:** En `listar.html`, no insertar los `<iframe src="https://open.spotify.com/embed/album/...">` al cargar la página. En su lugar, renderizar un botón/tarjeta ligera (con estilo nativo del tema RetroTunes, p. ej. *"Escuchar preview en Spotify"*).
- **Comportamiento al clic:** Inyectar el `<iframe>` únicamente para el álbum seleccionado (o incluso mejor: usar un **único mini-reproductor flotante global** compartido para toda la vista de catálogo).
- **Beneficio:** Elimina **~933 peticiones HTTP** y **~1.6 MB de JS/CSS de Spotify** en la carga inicial, recortando más de **10 segundos** el evento `load` de `/catalogo`.

### Propuesta A3 — Carga diferida real de portadas `<video>` + `poster` estático (Impacto: Crítico)
- **Qué cambiar:**
  - En `listar.html`, sustituir `src` directo y `preload="auto"` por `preload="none"`, `poster="${prod.imagenUrl}"` (ya existente en los 76 productos) y `data-src="${prod.animatedArtworkUrl}"`.
  - Modificar `initAnimatedCovers()` en `main.js` para que no fuerce `preload="auto"` ni llame a `play()` globalmente en los 28 elementos al inicio; el `IntersectionObserver` debe inyectar `src` desde `data-src` solo cuando la tarjeta entre en el viewport (o al hacer hover/focus).
- **Beneficio:** El catálogo deja de abrir 28 descargas 4K simultáneas (`>1 GB` referenciado) y arranca mostrando al instante las portadas estáticas mientras descarga únicamente 2–4 vídeos visibles.

### Propuesta A4 — Caché HTTP, eliminación de `;jsessionid` y carga no bloqueante (Impacto: Medio-Alto)
- **Qué cambiar:**
  - En `application.properties`: añadir `server.servlet.session.tracking-modes=cookie` para que Spring/Tomcat no añada `;jsessionid=...` en URLs de CSS/JS en la primera visita.
  - Crear configuración por perfil (`application-prod.properties` o variables en `render.yaml`) con:
    - `spring.thymeleaf.cache=true`
    - `spring.jpa.show-sql=false` y `spring.jpa.properties.hibernate.format_sql=false`
    - `spring.jpa.hibernate.ddl-auto=validate` (o `none`) para evitar inspecciones de esquema lentas en arranque frío
    - `spring.web.resources.cache.cachecontrol.max-age=30d` y `cache-public=true` para `/css/**` y `/js/**`
  - En `fragments/layout.html`: añadir `defer` a Bootstrap Bundle y `/js/main.js`, y aplicar carga asíncrona no bloqueante para Google Fonts y Bootstrap Icons (`rel="preload"` o `media="print" onload="this.media='all'"`).
- **Beneficio:** Baja el **FCP de `/` de 3.89 s a ~0.8–1.3 s** y habilita caché real en Cloudflare/navegador en visitas subsecuentes.

### Propuesta A5 — Desacoplar Spotify del hilo HTTP y optimizar Render ↔ Supabase (Impacto: Alto en TTFB y arranque)
- **Qué cambiar:**
  - Configurar `connectTimeout` (p. ej. 2,000 ms) y `readTimeout` (p. ej. 3,000 ms) en el `RestTemplate` de `SpotifyClientHelper.java`.
  - En `/catalogo/detalle/{id}` (`verDetalle`), servir de inmediato los datos existentes en BD y solo consultar/actualizar Spotify de forma asíncrona (`@Async`) o con caché en memoria si faltan datos críticos, evitando bloqueos de >3 s en el TTFB.
  - Evitar que `DataInitializer.sincronizarCatalogoCorregido()` haga llamadas de red síncronas bloqueantes en el arranque de producción.
  - En [`Dockerfile`](Dockerfile), ajustar flags JVM al límite de 512 MB de Render Free (`-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC` o `UseSerialGC`).
  - En `render.yaml`: cambiar `healthCheckPath: /catalogo` por un endpoint ligero sin carga pesada (p. ej. `/health` o `/actuator/health`) y, si se redespliega el servicio en Render, ubicarlo en **`ohio` o `virginia` (US-East)** para quedar junto al pooler de Supabase (`us-east-1`).
  - *(Consideración de infraestructura)*: En `plan: free`, Render suspende la instancia tras 15 minutos sin tráfico; si la app está dormida, el *cold start* del contenedor supera los 7 s. Para evitarlo en demos o uso real, se requiere un ping periódico (*keep-alive* cada 10–14 min) o un plan pago sin suspensión (`Starter`).

---

## 3. Propuestas para portadas animadas fluidas (>= 30 FPS garantizados)

El problema de fluidez (`0–11.3 FPS` en catálogo y `23.7 FPS` en detalle) tiene dos causas combinadas: **el archivo origen** (4K HEVC 10-bit, hasta 76 MB y con clips codificados de origen a 23.976 FPS) y **la forma en que el navegador decodifica y compone múltiples `<video>` simultáneos**.

### Propuesta V1 — Pre-transcodificación a MP4 optimizado a 30 FPS (o 60 FPS) en Object Storage + CDN (Solución definitiva)
- **Por qué es necesaria:** Como se verificó con `ffprobe` y en `/catalogo/detalle/7`, algunos clips de Apple vienen originalmente a `24000/1001` (**23.98 FPS**); además, **2160×2160 HEVC Main 10** pesa 22–76 MB y falla en navegadores sin soporte H.265. Ningún ajuste CSS/JS puede subir a 30 FPS un vídeo cuya pista de origen solo tiene 24 frames por segundo.
- **Cómo implementarlo:**
  1. Procesar en lote con **FFmpeg** los 28 vídeos existentes (y opcionalmente recortarlos a un loop limpio de **8–12 segundos** si no se necesitan los 30 s completos):
     - **Resolución:** **`480×480`** o **`512×512`** (nítido incluso en pantallas Retina 2x para contenedores de `200–274 px`, reduciendo **~18–20×** el coste de píxeles por frame frente a `2160×2160`).
     - **FPS normalizado a `30 FPS` (o `60 FPS`):** aplicar filtro FFmpeg `fps=30` (o interpolación de movimiento `minterpolate=fps=30` en los clips de 23.976 FPS para suavidad real sin duplicados bruscos).
     - **Códec universal y arranque rápido:** **H.264 (`libx264`, `-profile:v main -pix_fmt yuv420p`, CRF 23–24)** con **`-movflags +faststart`** (mueve el átomo `moov` al inicio para que empiece a reproducir tras descargar unos pocos KB) y bitrate promedio ~**400–750 kbps**.
     - *(Opcional secundario)*: generar también una versión `WebM (VP9)` más liviana y servir `<source type="video/webm">` + `<source type="video/mp4">`.
  2. Subir los 28 archivos optimizados a un bucket público con CDN (por ejemplo **Supabase Storage**, en el mismo proyecto que ya utiliza la app, o **Cloudflare R2**) y actualizar `animated_artwork_url` en `public.productos_musica`.
- **Resultado esperado:** Cada portada pasa de **22–76 MB (~37 MB media)** a **~0.5–1.5 MB** (reducción **>95%**), es compatible con el 100% de navegadores (Chrome, Edge, Firefox, Safari) y mantiene **>= 30 FPS reales** tanto en catálogo como en detalle.

### Propuesta V2 — Límite estricto de vídeos activos simultáneos en `main.js` (Impacto: Muy Alto)
- **Qué cambiar:**
  - Rediseñar `initAnimatedCovers()` en `main.js` para mantener **como máximo 2 a 4 `<video>` reproduciéndose simultáneamente** dentro del viewport (priorizando los más centrados en pantalla).
  - En desktop o móvil, al salir del viewport: pausar inmediatamente (`video.pause()`) y, cuando el usuario hace scroll lejos, liberar decodificadores antiguos (`video.removeAttribute('src'); video.load()`) volviendo a mostrar el `poster` estático.
  - Opcional UX adicional: en `/catalogo` (rejilla), reproducir automáticamente solo las tarjetas visibles dentro de ese tope (2–4) o activar la reproducción al hacer *hover* / enfoque en móviles, dejando la reproducción continua a full en `/catalogo/detalle/{id}`.
- **Beneficio:** Evita agotar los slots de decodificación por hardware de la GPU (`droppedVideoFrames: 17–18` observados en Chrome).

### Propuesta V3 — Aislamiento de capas GPU y limpieza de efectos CSS en `retrotunes.css` (Impacto: Medio)
- **Qué cambiar:**
  - Mover `box-shadow` y las transiciones hover (`transform`, `box-shadow`) fuera del propio `<video class="animated-cover-media">` hacia el contenedor estático `.card-cover-container` (con `contain: layout paint; overflow: hidden`).
  - Aplicar `transform: translateZ(0);` y activar `will-change: transform;` únicamente en los vídeos activos en reproducción.
  - Respetar `@media (prefers-reduced-motion: reduce)` y `navigator.connection?.saveData` para mostrar solo las imágenes estáticas en modo ahorro de datos o accesibilidad.
- **Beneficio:** Reduce recomposiciones costosas del compositor del navegador durante el scroll y las animaciones de tarjeta.

---

## 4. Plan de ejecución recomendado

| Fase | Alcance | Impacto estimado |
|---|---|---|
| **Fase 1 (Solo código en el repo)** | Paginación `/catalogo` (A1) + Facade Spotify (A2) + `preload="none"`/`poster` (A3) + límite de concurrencia en `main.js` (V2) + capa CSS GPU (V3) + caché/`;jsessionid`/`defer`/timeouts (A4, A5). | Carga de `/catalogo` baja de **13.9–19.5 s** a **~1.5–3.0 s**; elimina las **933 peticiones** de Spotify y evita congelar la red/GPU con 28 streams al abrir la página. |
| **Fase 2 (Media pipeline FFmpeg + Storage)** | Transcodificación batch de los 28 MP4 a **`480×480`, `H.264 8-bit`, `30 FPS`, `+faststart`** (~1 MB c/u), subida a Supabase Storage y actualización de `animated_artwork_url` (V1). | Garantiza **>= 30 FPS reales** en todos los álbumes (incluidos los que hoy vienen a 23.98 FPS) y compatibilidad total en todos los navegadores. |
| **Fase 3 (Infraestructura Render)** | Ajuste de `healthCheckPath`, flags JVM en `Dockerfile`, ubicación US-East para acercar Render a Supabase y estrategia anti-*cold start* (A5). | Estabiliza TTFB y elimina esperas de arranque en frío o reinicios. |
