# Guía de Migración y Composición: Nuevo Repositorio de RetroTunes (Estilo `martinraj`)

Este documento compara el estado actual de **[Gabolito666/RetroTunes](https://github.com/Gabolito666/RetroTunes)** frente al repositorio de referencia **[martinraj/Food-ordering-app-like-swiggy-uber-eats-MVVM-and-Room-database-](https://github.com/martinraj/Food-ordering-app-like-swiggy-uber-eats-MVVM-and-Room-database-)** y detalla todos los cambios necesarios —a nivel de Git, seguridad, estructura de carpetas, refactorización de paquetes Java, capturas de pantalla y `README.md`— para **crear un repositorio nuevo, limpio y con una composición equivalente**.

> [!IMPORTANT]
> **¿Por qué crear un repositorio nuevo en lugar de solo editar el actual?**
> El repositorio actual `Gabolito666/RetroTunes` acumula **~154.8 MB** en GitHub (`401.10 MiB` en objetos locales `.git`), rastrea **más de 1,000 archivos** ajenos al código (`target/`, `node_modules/`, `graphify-out/`, `.agent/`, `.agents/`) y contiene **credenciales reales en el historial de commits** (`application.properties`, `render.yaml`, `README.md`, `TECNOLOGIAS_REQUERIDAS.md`, `credenciales_discograficas.txt`). Crear un repositorio limpio desde cero evita arrastrar ese peso muerto y elimina los secretos de la historia de Git.

---

## 1. Comparativa General: Repositorio Actual vs. Referencia

| Dimensión | Referencia (`martinraj/...`) | Tu Repo Actual (`Gabolito666/RetroTunes`) | Qué debe cambiar en el nuevo repo |
| :--- | :--- | :--- | :--- |
| **Tamaño en GitHub** | **702 KB** (`0.7 MB`) | **158,475 KB** (`~154.8 MB`) | Bajar a **< 3 MB** excluyendo `target/`, `node_modules/`, `graphify-out/` y cachés. |
| **Lenguajes en GitHub** | **Java 100%** (`55,484 B`) | **HTML 89.7%** (`4.45 MB`), **Java 7.2%** (`359.7 KB`), JS, CSS, Python, **Standard ML**, Shell, Dockerfile | Eliminar `graphify-out/*.html` (`3.7 MB` de HTML falso) y `.graphify_labels.json.sig` (detectado como Standard ML), `node_modules/` y `.agent/`. |
| **`.gitignore`** | Presente desde el inicio (`*.iml`, `.gradle`, `/build`, `/local.properties`, etc.) | **No existe** | Crear un `.gitignore` estricto para Maven, Java, Node/Playwright, IDEs, `uploads/`, `.env` y herramientas de IA. |
| **Metadatos GitHub** | `description` clara + **15 topics** técnicos | `description: null`, **`topics: []`**, `homepage: null` | Configurar descripción técnica, enlace de demo (`homepage`) y 10–15 `topics` relevantes. |
| **Archivos en raíz** | **11 entradas limpias** (build wrapper, configs Gradle, `.gitignore`, `README.md`, `app/`, `screenshots and demo/`) | **25+ entradas** con archivos temporales, auditorías, txt de contraseñas y carpetas de agentes | Mantener raíz minimalista y mover documentación auxiliar a `docs/`. |
| **Paquete raíz Java** | Único y propio: `com.marty.yummy` | **Dividido y genérico**: `com.example.app` + `com.crud_relacional.com` (y `artifactId=CRUDBASICOVIERNES`) | Unificar todo bajo **`com.retrotunes`** y actualizar `pom.xml` a `com.retrotunes` / `retrotunes`. |
| **Capas internas** | Paquetes por responsabilidad: `model/`, `dbutilities/`, `services/repository/`, `viewmodel/`, `ui/adapters/`, `worker/`, `utility/` | Mezcla en `controlador/` (8 `@Controller` + 6 `*Helper`), sin capa `service/` ni `dto/` separadas (`AdminController` tiene 1,013 líneas) | Separar en `config/`, `model/`, `repository/`, `dto/`, `client/`, `service/` y `controller/`. |
| **Enfoque del `README.md`** | Visual y técnico: resumen + **3 capturas UI arriba** + **5–6 bloques de código explicado** + **captura del árbol del IDE** | Manual largo de instalación duplicado con `TECNOLOGIAS_REQUERIDAS.md`, **0 capturas**, sin fragmentos de código real del proyecto y con datos desactualizados (`puerto 8097`) | Reescribir `README.md` al estilo `martinraj`: impacto visual arriba, arquitectura con fragmentos reales y captura de estructura del IDE al final. |
| **Capturas (`screenshots`)** | Carpeta `screenshots and demo/` con **5 capturas del flujo de app** + **1 del IDE (`Screenshot (114).png`)** | `docs/screenshots/` con **16 capturas de pruebas de paletas** (`landing_*`, `catalogo_*`) que no reflejan las vistas completas actuales | Crear carpeta `screenshots/` con **6–8 capturas del flujo completo real** + **1 captura del árbol de paquetes en el IDE**. |
| **Seguridad** | Placeholder genérico: `"YOUR_SERVER_BASE_URL"` | Contraseñas de Supabase, `SPOTIFY_CLIENT_ID`/`SECRET` y 32 contraseñas de usuarios expuestas en texto plano | **Rotar credenciales** y reemplazarlas por variables de entorno + `.env.example`. |

---

## 2. Auditoría Crítica de Tu Repositorio Actual (`Gabolito666/RetroTunes`)

Antes de crear el repositorio nuevo, estos son los problemas concretos detectados al inspeccionar el repositorio remoto y local:

### 2.1 Por qué GitHub muestra 154.8 MB y 89.7% HTML + Standard ML
Al no existir `.gitignore`, se versionaron directorios generados y de herramientas locales:
1. **`target/` (96 archivos rastreados)**: incluye `target/CRUDBASICOVIERNES-0.0.1-SNAPSHOT.jar` de **83.3 MB** (`83,339,661` bytes) y decenas de `.class` que cambian en cada commit.
2. **`graphify-out/` (366 archivos rastreados)**: incluye `graph.html` (`3.42 MB`), `graph.json` (`3.36 MB`), `callflow.html` (`272 KB`), cachés AST y `.graphify_labels.json.sig` (que GitHub Linguist clasifica erróneamente como **Standard ML**).
3. **`node_modules/` (183 archivos rastreados)**: binarios y bundles de Playwright (`coreBundle.js`, `utilsBundle.js`, `babelBundle.js`, etc.).
4. **`.agent/` (244 archivos) y `.agents/` (83 archivos) + `skills-lock.json`**: habilidades y scripts auxiliares locales del asistente (incluye scripts Python, archivos webp y documentación externa que distorsionan las métricas del repositorio).
5. **`.vscode/`**: configuración local del editor.

> **Dato real medido en `src/`:** Tu código fuente real en `src/` ocupa apenas **~1.27 MB** en total:
> - `src/main/java` + `src/test/java`: **37 archivos `.java`** (**365,501 bytes**)
> - `src/main/resources/templates`: **27 archivos `.html`** (**382,923 bytes**)
> - `src/main/resources/static/css`: **1 archivo `.css`** (`28,554 bytes`)
> - `src/main/resources/static/js`: **1 archivo `.js`** (`10,417 bytes`)
> - `src/main/resources/static/audio/sample-preview.mp3`: **481,114 bytes**
> - `src/main/resources/application.properties`: **1,588 bytes**

### 2.2 Secretos y credenciales expuestos (Acción Obligatoria)
Se encontraron credenciales reales publicadas en el repositorio público `Gabolito666/RetroTunes`:
- [`src/main/resources/application.properties`](src/main/resources/application.properties): tiene valores por defecto hardcodeados (`${SPRING_DATASOURCE_PASSWORD:...}`, `${SPOTIFY_CLIENT_ID:...}`, `${SPOTIFY_CLIENT_SECRET:...}`).
- [`render.yaml`](render.yaml): declara en `envVars` los valores reales de `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `SPOTIFY_CLIENT_ID` y `SPOTIFY_CLIENT_SECRET`.
- [`README.md`](README.md) y [`TECNOLOGIAS_REQUERIDAS.md`](TECNOLOGIAS_REQUERIDAS.md): muestran el host, usuario y contraseña reales de PostgreSQL en Supabase dentro de bloques de ejemplo.
- [`credenciales_discograficas.txt`](credenciales_discograficas.txt): contiene 398 líneas con correos y contraseñas en texto plano de 32 cuentas de discográficas.

**Acción requerida antes de publicar el nuevo repo:**
1. **Rotar** la contraseña de la base de datos en Supabase y regenerar el `Client Secret` en Spotify Developer Dashboard.
2. **No copiar** `credenciales_discograficas.txt` al nuevo repositorio.
3. Usar variables de entorno sin secretos por defecto en `application.properties`, usar `sync: false` en `render.yaml` y crear un archivo `.env.example` con valores ficticios.

### 2.3 Inconsistencias en documentación y nombres heredados
- `README.md` y `TECNOLOGIAS_REQUERIDAS.md` están prácticamente duplicados en la raíz.
- Ambos siguen documentando `server.port=8097` y solo 4 entidades / 2 controladores, aunque el proyecto ya usa `${PORT:8080}` y cuenta con 8 controladores, 9 entidades, 8 repositorios, exportación PDF/Excel/Word, Spotify Web API, alquiler de equipos, portal de artista, discográfica y panel administrativo.
- `package.json` tiene en `"description"` el primer párrafo copiado de `README.md`.
- `pom.xml` mantiene `<groupId>crudbasicoviernes</groupId>`, `<artifactId>CRUDBASICOVIERNES</artifactId>`, `<name>demo</name>` y `<description>Proyecto RetroTunes - Sprint 1</description>`.

---

## 3. Composición Objetivo del Nuevo Repositorio

### 3.1 Árbol de la raíz (comparado con `martinraj`)

En `martinraj`, la raíz contiene únicamente el código, el wrapper de compilación, configuración mínima, `.gitignore`, `README.md` y la carpeta de capturas. Para **RetroTunes**, la raíz equivalente debe quedar así:

```text
retrotunes/
├── .mvn/
│   └── wrapper/
│       └── maven-wrapper.properties
├── docs/
│   ├── TECNOLOGIAS_REQUERIDAS.md          # Movido desde raíz (guía extendida de entorno)
│   └── OPTIMIZACION_RENDER.md             # Opcional (renombrado desde propuestas_optimizacion_render.md)
├── screenshots/                           # Equivalente a "screenshots and demo/" (sin espacios)
│   ├── 01-landing.png
│   ├── 02-catalogo-portadas.png
│   ├── 03-detalle-spotify.png
│   ├── 04-carrito-checkout.png
│   ├── 05-alquiler-equipos.png
│   ├── 06-admin-reportes.png
│   ├── 07-mobile-responsive.png
│   └── project-structure.png              # Equivalente a "Screenshot (114).png" del IDE
├── scripts/                               # Opcional: solo si mantienes pruebas E2E Playwright
│   ├── capture_showcase_screenshots.mjs
│   └── test_e2e_*.mjs
├── sql/
│   └── supabase_init.sql                  # Movido desde raíz (o mantener en raíz si prefieres)
├── src/
│   ├── main/
│   │   ├── java/com/retrotunes/...
│   │   └── resources/
│   │       ├── static/
│   │       ├── templates/
│   │       ├── application.properties     # Sin credenciales reales
│   │       └── application-dev.properties # Opcional: perfil local H2 para probar sin Supabase
│   └── test/
│       └── java/com/retrotunes/...
├── .dockerignore
├── .env.example                           # Plantilla segura de variables de entorno
├── .gitattributes                         # Opcional: para que GitHub priorice Java en estadísticas
├── .gitignore
├── Dockerfile
├── LICENSE                                # Recomendado (p. ej. MIT)
├── mvnw
├── mvnw.cmd
├── package.json                           # Solo si conservas scripts/ (limpiar "description")
├── pom.xml                                # Actualizado a com.retrotunes / retrotunes
├── README.md                              # Reescrito con composición visual estilo martinraj
└── render.yaml                            # Sanitizado con sync: false para secretos
```

### 3.2 Inventario: qué copiar, qué mover/modificar y qué excluir

| Elemento actual en `RetroTunes` | Acción en el nuevo repo | Justificación |
| :--- | :--- | :--- |
| `src/` (código Java, templates, static, tests) | **Migrar y reorganizar paquetes** | Núcleo real de la aplicación. |
| `mvnw`, `mvnw.cmd`, `.mvn/` | **Copiar igual** | Equivalente Maven a `gradlew` + `gradle/` de `martinraj`. |
| `pom.xml` | **Migrar y actualizar coordenadas** | Cambiar `CRUDBASICOVIERNES`/`demo` a `com.retrotunes` / `retrotunes`. |
| `Dockerfile`, `.dockerignore` | **Copiar** (actualizar `.dockerignore` si cambia estructura) | Despliegue reproducible en contenedor. |
| `render.yaml` | **Copiar sanitizado** | Quitar contraseñas/IDs reales y usar `sync: false`. |
| `src/main/resources/application.properties` | **Copiar sanitizado** | Eliminar fallbacks con contraseñas reales; usar `${VAR:}` o perfil H2 por defecto para clones rápidos. |
| `README.md` | **Reescribir por completo** | Adoptar estructura visual + código + arquitectura de `martinraj`. |
| `TECNOLOGIAS_REQUERIDAS.md` | **Mover a `docs/` y sanitizar** | Evita redundancia en raíz y elimina credenciales de Supabase escritas en texto. |
| `propuestas_optimizacion_render.md` | **Opcional: mover a `docs/` o excluir** | Documento técnico interno; en `docs/` no ensucia la raíz. |
| `supabase_init.sql` | **Mover a `sql/` (o dejar en raíz)** | Script SQL limpio de referencia para recrear BD. |
| `docs/screenshots/*` (16 PNGs) + `docs/paletas_comparativa.html` | **Excluir** | Eran capturas de prueba de paletas de Sprint 1; reemplazar por `screenshots/` definitivas. |
| `scripts/` + `package.json` + `package-lock.json` | **Opcional** (corregir `description` de `package.json`) | Si solo quieres Java/Spring en el repo, exclúyelos o déjalos como suite E2E sin subir `node_modules/`. |
| `target/` | **Excluir (`.gitignore`)** | Libera > 83 MB y 96 archivos compilados. |
| `node_modules/` | **Excluir (`.gitignore`)** | Libera 183 archivos de dependencias npm. |
| `graphify-out/` | **Excluir (`.gitignore`)** | Libera 366 archivos y quita el `89% HTML` + `Standard ML` falso en GitHub. |
| `.agent/`, `.agents/`, `skills-lock.json` | **Excluir (`.gitignore`)** | Libera 327 archivos de herramientas locales del agente. |
| `.vscode/` | **Excluir (`.gitignore`)** | Configuración personal de editor. |
| `uploads/` | **Excluir (`.gitignore`)** | Archivos subidos en runtime por usuarios. |
| `credenciales_discograficas.txt` | **ELIMINAR / NO MIGRAR** | Expone 32 contraseñas reales en repositorio público. |

### 3.3 Archivo `.gitignore` recomendado

Crea este `.gitignore` en la raíz del nuevo repositorio **antes** del primer `git add`:

```gitignore
# Compiled Java & Maven
target/
pom.xml.tag
pom.xml.releaseBackup
pom.xml.versionsBackup
pom.xml.next
release.properties
dependency-reduced-pom.xml
buildNumber.properties
.mvn/timing.properties
!/.mvn/wrapper/maven-wrapper.jar

# IDEs & Editors
.idea/
*.iml
*.ipr
*.iws
.vscode/
.settings/
.classpath
.project
*.swp
*~

# OS files
.DS_Store
Thumbs.db
Desktop.ini

# Node / Playwright E2E
node_modules/
playwright-report/
test-results/

# Secrets & Environment
.env
.env.*
!.env.example
*credenciales*.txt

# Runtime uploads & local databases
uploads/
data/
*.h2.db
*.mv.db
*.trace.db
*.log

# Local AI / Graph tools
graphify-out/
.agent/
.agents/
.gemini/
skills-lock.json
```

### 3.4 Opcional: `.gitattributes` para estadísticas de lenguaje en GitHub
En una app Spring Boot con Thymeleaf, las plantillas HTML (`382 KB`) pesan casi igual que las clases Java (`365 KB`). Si deseas que la barra de lenguajes de GitHub muestre **Java** como lenguaje principal (como ocurre en `martinraj`), puedes añadir `.gitattributes` para marcar recursos/scripts auxiliares como vendored o no detectables:

```gitattributes
# Opcional: priorizar el backend Java en las estadísticas de GitHub Linguist
src/main/resources/templates/** linguist-detectable=false
scripts/** linguist-documentation
```
*(Si prefieres transparencia total en la barra de lenguajes mostrando Java + HTML + CSS + JS, omite el `.gitattributes`; aun sin él, al quitar `graphify-out/` desaparecerán los 4 MB de HTML falso y Standard ML).*

### 3.5 Metadatos del Repositorio en GitHub (`About` y `Topics`)
En `martinraj`, la barra lateral derecha de GitHub (`About`) comunica al instante de qué trata el proyecto gracias a su descripción y sus **15 topics**. Configura lo equivalente en el nuevo repo:

- **Description:**
  > `Full-stack physical music store, equipment rental & label portal built with Spring Boot 4, Spring Data JPA, Thymeleaf, PostgreSQL (Supabase), Spotify Web API, OpenPDF & Apache POI.`
- **Website:** URL de tu despliegue activo (por ejemplo `https://retrotunes.onrender.com`, si está operativo)
- **Topics sugeridos (12–15):**
  `java`, `java21`, `spring-boot`, `spring-mvc`, `spring-data-jpa`, `thymeleaf`, `postgresql`, `supabase`, `spotify-api`, `ecommerce`, `openpdf`, `apache-poi`, `docker`, `retrotunes`

---

## 4. Refactorización de Paquetes Java (Para Replicar la Estructura de `martinraj`)

En el README de `martinraj`, el cierre visual es `## Project Structure`, que muestra una captura del explorador de paquetes en el IDE (`Screenshot (114).png`) con **un único paquete raíz** (`com.marty.yummy`) dividido limpiamente por rol arquitectónico.

Actualmente, en `RetroTunes`:
1. Existen **dos paquetes raíz** (`com.example.app` y `com.crud_relacional.com`), obligando a `DemoApplication` a usar `@SpringBootApplication(scanBasePackages = ...)`, `@EntityScan(...)` y `@EnableJpaRepositories(...)`.
2. El paquete `controlador/` mezcla **8 controladores web** con **6 clases `*Helper`** (clientes HTTP, generadores PDF/Excel/Word, agregadores de reportes).
3. Varios controladores son monolíticos (`AdminController` tiene **1,013 líneas** y **8 `record` DTOs internos**; `VentaController` **574 líneas**; `CatalogoController` **569 líneas** incluyendo escritura directa de archivos en `uploads/`).

### 4.1 Equivalencia de Arquitectura (`martinraj` Android MVVM ↔ `RetroTunes` Spring Boot MVC)

| Capa en `martinraj` (`com.marty.yummy`) | Capa equivalente en `RetroTunes` (`com.retrotunes`) | Responsabilidad |
| :--- | :--- | :--- |
| `model/` (`FoodDetails`, `CartItem`) | **`model/`** (`ProductoMusica`, `Venta`, `DetalleVenta`, `AlquilerEquipo`, `ReservaEspacio`, `Usuario`, `Rol`, `ArtistaEmpresa`, `ItemCarrito`) | Entidades JPA y objetos de dominio. |
| `dbutilities/` (`AppDatabase`, `*Dao`) | **`repository/`** (`ProductoMusicaRepository`, `VentaRepository`, etc.) | Interfaces `JpaRepository` y consultas JPQL/SQL optimizadas. |
| `services/` (`APIClient`, `YummyAPIServices`) | **`client/`** (`SpotifyClient`) | Integración HTTP externa con Spotify Web API y scraper de metadatos. |
| `services/repository/` + `viewmodel/` + `worker/` | **`service/`** (`CatalogoService`, `VentaService`, `AlquilerService`, `AdminReportService`, `FacturaPdfService`, `ReporteExportService`, `StorageService`) | Lógica de negocio, transacciones, exportación PDF/Excel/Word y almacenamiento de imágenes. |
| *(DTOs internos o POJOs compartidos)* | **`dto/`** (`VentaPorTipoDto`, `TopClienteReporteDto`, `TrackDto`, `AlbumDto`, etc.) | `record` DTOs desacoplados de los controladores. |
| `ui/` + `ui/adapters/` (`*Activity`, `*Adapter`) | **`controller/`** + **`resources/templates/`** | Controladores `@Controller` finos que solo validan sesión/parámetros y devuelven vistas Thymeleaf. |
| `utility/` (`MyAppGlideModule`, `ObservableObject`) | **`config/`** (`RetroTunesApplication`, `WebConfig`, `DataInitializer`) | Arranque de Spring Boot, configuración de beans/recursos y seed inicial. |

### 4.2 Mapa de migración clase por clase

1. **Actualizar `pom.xml`:**
   - `<groupId>com.retrotunes</groupId>`
   - `<artifactId>retrotunes</artifactId>`
   - `<name>retrotunes</name>`
   - `<description>Plataforma web de tienda musical analógica, alquiler de equipos y gestión discográfica con Spring Boot y PostgreSQL</description>`

2. **Reorganizar `src/main/java/com/retrotunes/`:**
   ```text
   src/main/java/com/retrotunes/
   ├── RetroTunesApplication.java         # Antes com.example.app.DemoApplication (ya sin scanBasePackages manual!)
   ├── config/
   │   ├── DataInitializer.java           # Antes com.example.app.DataInitializer
   │   └── WebConfig.java                 # Antes com.example.app.WebConfig
   ├── model/                             # Antes com.crud_relacional.com.entidades
   │   ├── AlquilerEquipo.java
   │   ├── ArtistaEmpresa.java
   │   ├── DetalleVenta.java
   │   ├── ItemCarrito.java
   │   ├── ProductoMusica.java
   │   ├── ReservaEspacio.java
   │   ├── Rol.java
   │   ├── Usuario.java
   │   └── Venta.java
   ├── repository/                        # Antes com.crud_relacional.com.repositorio
   │   ├── AlquilerEquipoRepository.java
   │   ├── ArtistaEmpresaRepository.java
   │   ├── DetalleVentaRepository.java
   │   ├── ProductoMusicaRepository.java
   │   ├── ReservaEspacioRepository.java
   │   ├── RolRepository.java
   │   ├── UsuarioRepository.java
   │   └── VentaRepository.java
   ├── dto/                               # Extraídos de AdminController, DiscograficaController, ReporteVentasHelper y SpotifyClientHelper
   │   ├── AdminReportDtos.java           # (o archivos individuales por dominio)
   │   ├── DiscograficaDtos.java
   │   ├── ReporteVentasDtos.java
   │   └── SpotifyDtos.java
   ├── client/
   │   └── SpotifyClient.java             # Antes SpotifyClientHelper (añadir timeouts a RestTemplate)
   ├── service/
   │   ├── AdminReportService.java        # Lógica extraída de AdminController (que hoy tiene 1,013 líneas)
   │   ├── DocumentoWordService.java      # Antes DocumentoWordHelper
   │   ├── FacturaPdfService.java         # Antes FacturaPdfHelper
   │   ├── ReporteExcelService.java       # Antes ReporteExcelHelper
   │   ├── ReportePdfService.java         # Antes ReportePdfHelper
   │   ├── ReporteVentasService.java      # Antes ReporteVentasHelper
   │   └── FileStorageService.java        # Lógica de guardado de uploads extraída de CatalogoController
   └── controller/                        # Antes com.crud_relacional.com.controlador (solo @Controller web)
       ├── AdminController.java
       ├── AlquilerController.java
       ├── ArtistaController.java
       ├── AuthController.java
       ├── CatalogoController.java
       ├── DiscograficaController.java
       ├── OperacionesController.java
       └── VentaController.java
   ```
   Y mover los tests de `src/test/java/com/example/app/` a **`src/test/java/com/retrotunes/`**:
   - `DemoApplicationTests.java` → `RetroTunesApplicationTests.java`
   - `ArtistaFlowTests.java`
   - `DiscograficaFlowTests.java`

> [!TIP]
> **¿Quieres hacerlo en 2 fases?**
> - **Fase 1 (Rápida — Composición externa):** Crear el nuevo repo limpio con `.gitignore`, sanitizar credenciales, generar las nuevas capturas en `screenshots/` y publicar el nuevo `README.md` estilo `martinraj`.
> - **Fase 2 (Recomendada — Composición interna):** Refactorizar a `com.retrotunes` y separar `service/` + `dto/` + `client/` + `config/` antes de tomar `screenshots/project-structure.png` en el IDE. Así, la captura del árbol del proyecto se verá igual de ordenada que la de `martinraj`.

---

## 5. Estrategia de Capturas de Pantalla (`screenshots/`)

Las capturas actuales en `docs/screenshots/` solo muestran pruebas de 6 paletas de color sobre 4 ítems de prueba. Para igualar la presentación de `martinraj/Food-ordering-app-like-swiggy-uber-eats-MVVM-and-Room-database-`, necesitas una carpeta **`screenshots/`** (sin espacios en el nombre, evitando los `%20` que tuvo que usar `martinraj`) con capturas del **flujo completo real** y de la **estructura del proyecto en el IDE**.

### 5.1 Checklist de capturas a producir

| Archivo en `screenshots/` | Vista / Contenido que debe mostrar | Viewport recomendado | Equivalente en `martinraj` |
| :--- | :--- | :--- | :--- |
| `01-landing.png` | Portada principal `/` con hero, navegación y tarjetas de formatos | Desktop `1440×900` | Pantalla inicial |
| `02-catalogo-portadas.png` | `/catalogo` con catálogo real poblado, filtros por formato/artista/precio y portadas | Desktop `1440×900` | `Screenshot_20181205-024745.png` (Home / Listado) |
| `03-detalle-spotify.png` | `/catalogo/detalle/{id}` con portada animada, precio venta/alquiler y tracklist de Spotify + preview | Desktop `1440×900` | `Screenshot_20181205-024753.png` (Detalle del ítem) |
| `04-carrito-checkout.png` | `/compras/carrito` o `/compras/checkout` con ítems, cálculo de totales y botón de factura PDF | Desktop `1440×900` | `Screenshot_20181205-024829.png` / `024851.png` (Carrito y totales) |
| `05-alquiler-equipos.png` | `/alquileres/reserva` mostrando equipos de sonido físicos y reserva por fechas | Desktop `1440×900` | Flujo complementario clave |
| `06-admin-reportes.png` | `/admin/dashboard` o `/admin/reportes` con métricas gerenciales y botones Excel/PDF | Desktop `1440×900` | Vista de gestión |
| `07-mobile-catalogo.png` | Vista móvil de `/catalogo` o `/compras/carrito` (para fila de 3 capturas compactas si deseas replicar el formato vertical de `martinraj`) | Móvil `390×844` | Captura vertical móvil |
| `project-structure.png` | Captura del explorador de archivos/paquetes en **VS Code** o **IntelliJ IDEA** mostrando `src/main/java/com/retrotunes/` expandido (`config`, `controller`, `dto`, `model`, `repository`, `service`, `client`) | Ventana IDE limpia | `Screenshot (114).png` |

### 5.2 Buenas prácticas respecto a `martinraj`
1. **Usa rutas relativas en el `README.md`:** `martinraj` usó URLs absolutas apuntando a un nombre anterior de su propio repositorio (`https://github.com/martinraj/MVVM-architecture-lifecycle-components-and-Room-database-project/blob/master/...`). En tu nuevo repositorio usa siempre rutas relativas como `![Catálogo](screenshots/02-catalogo-portadas.png)` para que funcionen en cualquier rama, fork o vista local.
2. **Capturas web en cuadrícula HTML dentro de Markdown:** Como `martinraj` es app móvil vertical, 3 imágenes en una sola línea caben sin encogerse demasiado. En una app web desktop (`1440×900`), usar una tabla HTML de 2 o 3 columnas (`<table><tr><td>...</td></tr></table>`) o combinar 3 capturas móviles lado a lado mantiene la misma estética compacta y alineada en GitHub.
3. **Recorta datos sensibles en `project-structure.png`:** Asegúrate de no mostrar terminales abiertas con contraseñas ni archivos `.env` al tomar la captura del IDE.

### 5.3 Plantilla de script Playwright para generar automáticamente las capturas UI
Puedes adaptar tu script existente [`scripts/capture_palette_screenshots.mjs`](scripts/capture_palette_screenshots.mjs) a un script `scripts/capture_showcase_screenshots.mjs` ejecutado contra la app levantada localmente (`http://localhost:8080`) o en producción (`https://retrotunes.onrender.com`):

```javascript
import { chromium } from "playwright";
import fs from "fs";
import path from "path";

const BASE_URL = process.env.BASE_URL || "http://localhost:8080";
const OUT_DIR = path.resolve("screenshots");

async function run() {
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const browser = await chromium.launch({ headless: true });

  // Contexto Desktop
  const desktop = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await desktop.newPage();

  await page.goto(`${BASE_URL}/`, { waitUntil: "networkidle" });
  await page.screenshot({ path: path.join(OUT_DIR, "01-landing.png") });

  await page.goto(`${BASE_URL}/catalogo`, { waitUntil: "networkidle" });
  await page.waitForTimeout(800);
  await page.screenshot({ path: path.join(OUT_DIR, "02-catalogo-portadas.png") });

  // Ir al primer detalle disponible en el catálogo
  const firstDetail = page.locator('a[href*="/catalogo/detalle/"]').first();
  if (await firstDetail.count()) {
    await firstDetail.click();
    await page.waitForLoadState("networkidle");
    await page.waitForTimeout(800);
    await page.screenshot({ path: path.join(OUT_DIR, "03-detalle-spotify.png") });
  }

  // Login Admin para vistas autenticadas (dashboard y carrito)
  await page.goto(`${BASE_URL}/login`, { waitUntil: "networkidle" });
  await page.fill('input[name="correo"]', "admin@retrotunes.com");
  await page.fill('input[name="clave"]', process.env.DEMO_ADMIN_PASS || "admin123");
  await Promise.all([page.waitForNavigation(), page.click('button[type="submit"]')]);

  await page.goto(`${BASE_URL}/admin/dashboard`, { waitUntil: "networkidle" });
  await page.screenshot({ path: path.join(OUT_DIR, "06-admin-reportes.png") });

  await page.goto(`${BASE_URL}/alquileres/reserva`, { waitUntil: "networkidle" });
  await page.screenshot({ path: path.join(OUT_DIR, "05-alquiler-equipos.png") });

  // Contexto Móvil (estilo vertical como martinraj)
  const mobile = await browser.newContext({ viewport: { width: 390, height: 844 } });
  const mPage = await mobile.newPage();
  await mPage.goto(`${BASE_URL}/catalogo`, { waitUntil: "networkidle" });
  await mPage.waitForTimeout(600);
  await mPage.screenshot({ path: path.join(OUT_DIR, "07-mobile-catalogo.png") });

  await browser.close();
}

run().catch((err) => { console.error(err); process.exit(1); });
```

*(Para `04-carrito-checkout.png`, agrega un producto al carrito antes de la captura en `/compras/carrito` o `/compras/checkout` para que se vean los ítems, cantidades y desglose de totales, igual que en `Screenshot_20181205-024829.png` de `martinraj`.)*

---

## 6. Nuevo `README.md` Propuesto (Composición Espejo de `martinraj`)

El `README.md` de `martinraj` sigue una fórmula muy efectiva en portafolios técnicos:
1. **Título + 2 líneas de contexto + línea en negrita con conceptos clave**.
2. **`## APP UI`** justo debajo (3–4 capturas visuales de inmediato).
3. **Secciones técnicas cortas ("cómo funciona por dentro")**: 1–2 frases explicativas + fragmento de código real del repositorio (entidad, queries, vista/controlador, cliente HTTP).
4. **`## Project Structure`**: captura real del árbol del proyecto en el IDE.
5. **Quick Start conciso**: cómo correrlo en 3 comandos, enviando el detalle extendido a `docs/TECNOLOGIAS_REQUERIDAS.md`.

A continuación tienes una plantilla lista para usar en el nuevo `README.md` (puedes dejar los encabezados en inglés como `martinraj` o adaptarlos al español según tu público objetivo):

```markdown
# RetroTunes — Analog Music Store, Equipment Rental & Label Portal

Web application built with **Spring Boot 4, Spring Data JPA, Thymeleaf, PostgreSQL (Supabase), Spotify Web API, OpenPDF, and Apache POI**.

In this project, I have implemented **relational JPA modeling, dynamic JPQL filtering, Spotify OAuth2 metadata & animated artwork integration, multi-role workflows (Customer, Artist, Record Label, Operations, Admin), and PDF/Excel/Word document generation.**

## APP UI

<table>
  <tr>
    <td><img src="screenshots/01-landing.png" alt="Landing Page" width="100%"/></td>
    <td><img src="screenshots/02-catalogo-portadas.png" alt="Music Catalog" width="100%"/></td>
    <td><img src="screenshots/03-detalle-spotify.png" alt="Album Detail & Spotify" width="100%"/></td>
  </tr>
  <tr>
    <td align="center"><sub>Landing & Theme Showcase</sub></td>
    <td align="center"><sub>Catalog & Dynamic Filters</sub></td>
    <td align="center"><sub>Animated Artwork & Tracklist</sub></td>
  </tr>
  <tr>
    <td><img src="screenshots/04-carrito-checkout.png" alt="Cart & Checkout" width="100%"/></td>
    <td><img src="screenshots/05-alquiler-equipos.png" alt="Equipment Rental" width="100%"/></td>
    <td><img src="screenshots/06-admin-reportes.png" alt="Admin Reports" width="100%"/></td>
  </tr>
  <tr>
    <td align="center"><sub>Cart, Checkout & Invoice</sub></td>
    <td align="center"><sub>Audio Equipment Rental</sub></td>
    <td align="center"><sub>Executive Dashboard & Exports</sub></td>
  </tr>
</table>

## Unified Domain Entity with JPA Validation & Media Metadata

Every physical music release (`VINILO`, `CASSETTE`, `CD`) and audio equipment item shares a validated `@Entity` mapping in PostgreSQL along with Spotify and animated cover fields:

```java
@Entity
@Table(name = "productos_musica")
public class ProductoMusica implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_producto")
    private Long id_producto;

    @Column(name = "sku", unique = true, nullable = false, length = 50)
    private String sku;

    @NotBlank(message = "El título es obligatorio")
    @Column(name = "titulo", nullable = false)
    private String titulo;

    @NotBlank(message = "El formato es obligatorio")
    @Column(name = "formato", nullable = false, length = 50)
    private String formato; // VINILO, CASSETTE, CD, EQUIPO_SONIDO

    @NotNull
    @DecimalMin(value = "0.0", inclusive = true)
    @Column(name = "precio_venta", precision = 10, scale = 2, nullable = false)
    private BigDecimal precio_venta;

    @Column(name = "spotify_album_id")
    private String spotify_album_id;

    @Column(name = "imagen_url", length = 500)
    private String imagen_url;

    @Column(name = "animated_artwork_url", length = 500)
    private String animated_artwork_url;
}
```

## Dynamic Catalog Filtering & Music/Equipment Separation

The catalog strictly separates physical music formats from audio rental equipment while supporting multi-criteria filtering by format, title/artist, and price range:

```java
@Repository
public interface ProductoMusicaRepository extends JpaRepository<ProductoMusica, Long> {

    @Query("SELECT p FROM ProductoMusica p WHERE " +
           "((:formato IS NULL OR :formato = '' OR :formato = 'TODOS') AND p.formato IN ('VINILO', 'CASSETTE', 'CD') OR p.formato = :formato) AND " +
           "(:artista IS NULL OR :artista = '' OR LOWER(p.titulo) LIKE LOWER(CONCAT('%', :artista, '%'))) AND " +
           "(:precioMin IS NULL OR p.precio_venta >= :precioMin) AND " +
           "(:precioMax IS NULL OR p.precio_venta <= :precioMax) " +
           "ORDER BY p.id_producto ASC")
    List<ProductoMusica> buscarDinamico(
            @Param("formato") String formato,
            @Param("artista") String artista,
            @Param("precioMin") BigDecimal precioMin,
            @Param("precioMax") BigDecimal precioMax
    );

    @Query("SELECT p FROM ProductoMusica p WHERE p.formato IN ('VINILO', 'CASSETTE', 'CD') ORDER BY p.id_producto ASC")
    List<ProductoMusica> findSoloMusica();
}
```

## Spotify Web API Client with Token & Metadata Caching

Album covers, release dates, and tracklists are retrieved using Client Credentials OAuth2 and cached in thread-safe `ConcurrentHashMap` stores to avoid redundant HTTP calls:

```java
@Component
public class SpotifyClient {

    public record TrackDto(int numero, String nombre, String duracion, String previewUrl) {}
    public record AlbumDto(String id, String nombre, String artista,
                           String fechaLanzamiento, String imagenUrl, List<TrackDto> tracks) {}

    private final RestTemplate restTemplate = new RestTemplate();
    private final Map<String, String> cacheCaratulas = new ConcurrentHashMap<>();
    private final Map<String, AlbumDto> cacheAlbumes = new ConcurrentHashMap<>();

    // OAuth2 token refresh + album lookup + release date extraction
}
```

## Transactional Checkout, Rental & Multi-Format Exports

Purchases and equipment rentals run inside Spring `@Transactional` boundaries, updating stock atomically and generating downloadable invoices and management reports:
- **Official PDF Invoices & Sales Reports:** OpenPDF (`com.github.librepdf:openpdf`)
- **Accounting Spreadsheets (`.xlsx`) & Artist Statements (`.docx`):** Apache POI (`org.apache.poi:poi-ooxml`)
- **Authentication & Role Access:** BCrypt (`spring-security-crypto`) + session-scoped RBAC (`ADMIN`, `CLIENTE`, `ARTISTA`, `DISCOGRAFICA`, `TECNICO_OPERACIONES`)

## Project Structure

This is the overall project structure of this project.

![Project Structure](screenshots/project-structure.png)

## Quick Start

1. Configure environment variables from `.env.example` (or run with local H2 profile).
2. Build and run with Maven Wrapper:
   ```bash
   ./mvnw spring-boot:run
   ```
3. Open `http://localhost:8080`. For full environment & Supabase setup, see [docs/TECNOLOGIAS_REQUERIDAS.md](docs/TECNOLOGIAS_REQUERIDAS.md).
```

---

## 7. Guía Paso a Paso para Crear el Nuevo Repositorio Limpio

Sigue estos pasos para construir el nuevo repositorio desde cero **sin arrastrar el historial de 401 MiB ni las credenciales antiguas**:

### Paso 1: Rotar credenciales comprometidas (Antes de subir nada)
1. En **Supabase Dashboard** → *Database Settings*: cambia la contraseña de PostgreSQL (`postgres`).
2. En **Spotify Developer Dashboard**: rota el `Client Secret` de tu app.
3. Si tienes el servicio en **Render**, actualiza `SPRING_DATASOURCE_PASSWORD` y `SPOTIFY_CLIENT_SECRET` directamente en el panel de *Environment* de Render.

### Paso 2: Crear la carpeta del nuevo repositorio limpio en local
Desde PowerShell (fuera de `C:\Spring_Projects\RetroTunes`, por ejemplo en `C:\Spring_Projects\RetroTunes-Clean`):

```powershell
$origen = "C:\Spring_Projects\RetroTunes"
$destino = "C:\Spring_Projects\RetroTunes-Clean"

New-Item -ItemType Directory -Force -Path $destino | Out-Null

# Copiar únicamente archivos legítimos del proyecto (sin .git, target, node_modules, graphify-out, .agent, .agents, .vscode, uploads)
robocopy $origen $destino /E `
  /XD .git target node_modules graphify-out .agent .agents .vscode uploads docs `
  /XF credenciales_discograficas.txt skills-lock.json
```

### Paso 3: Aplicar organización, sanitización y `.gitignore` en `$destino`
1. Crea `.gitignore` con el contenido de la **Sección 3.3**.
2. Crea `.env.example`:
   ```env
   PORT=8080
   SPRING_DATASOURCE_URL=jdbc:postgresql://aws-0-us-east-1.pooler.supabase.com:5432/postgres
   SPRING_DATASOURCE_USERNAME=postgres.<tu_project_ref>
   SPRING_DATASOURCE_PASSWORD=<tu_password_supabase>
   SPOTIFY_CLIENT_ID=<tu_spotify_client_id>
   SPOTIFY_CLIENT_SECRET=<tu_spotify_client_secret>
   ```
3. Sanitiza `src/main/resources/application.properties` (sin contraseñas literales en los fallbacks `${VAR:}`), `render.yaml` (`sync: false` para variables sensibles) y `docs/TECNOLOGIAS_REQUERIDAS.md`.
4. (Recomendado) Ejecuta la refactorización de paquetes de `com.example.app` + `com.crud_relacional.com` hacia `com.retrotunes` (Sección 4) y actualiza `pom.xml`.
5. Verifica que todo compila y pasan los tests tras refactorizar:
   ```powershell
   cd C:\Spring_Projects\RetroTunes-Clean
   .\mvnw.cmd clean test
   ```

### Paso 4: Generar las capturas en `screenshots/`
1. Levanta la app (`.\mvnw.cmd spring-boot:run`).
2. Toma las capturas `01-landing.png` a `07-mobile-catalogo.png` (manual o con Playwright) y guárdalas en `screenshots/`.
3. Abre el proyecto limpio en **VS Code** o **IntelliJ IDEA**, expande `src/main/java/com/retrotunes/` y toma `screenshots/project-structure.png` (como `Screenshot (114).png` de `martinraj`).
4. Actualiza `README.md` con la plantilla de la **Sección 6**.

### Paso 5: Inicializar Git limpio y subir al nuevo repositorio en GitHub
1. Crea el nuevo repositorio vacío en GitHub (por ejemplo `Gabolito666/retrotunes-springboot` o `Gabolito666/RetroTunes-v2`) **sin** inicializar README ni `.gitignore` en la web de GitHub.
2. Ejecuta en `C:\Spring_Projects\RetroTunes-Clean`:
   ```powershell
   git init -b main
   git status          # Verifica que NO aparezcan target/, node_modules/, .env, graphify-out/, .agent/ ni credenciales
   git add .
   git commit -m "chore: initial clean repository with layered architecture, screenshots and README"
   git remote add origin https://github.com/Gabolito666/<NUEVO_REPO>.git
   git push -u origin main
   ```
3. Verifica tamaño e higiene del repo local:
   ```powershell
   git count-objects -vH
   git ls-files | Measure-Object -Line
   ```
   *(Deberías pasar de **1,020+ archivos / 154.8 MB** a **~80–90 archivos / ~1.5–2.5 MB**).*
4. En GitHub, entra a **Settings / About (⚙️)** y completa **Description**, **Website** y **Topics** (Sección 3.5).

---

## 8. Checklist Final de Verificación

- [ ] `.gitignore` creado antes del primer commit; `target/`, `node_modules/`, `graphify-out/`, `.agent/`, `.agents/`, `.vscode/` y `uploads/` no aparecen en `git ls-files`.
- [ ] Ninguna contraseña real ni secreto de Supabase / Spotify / usuarios aparece en `git grep` ni en el historial del nuevo repo.
- [ ] Credenciales antiguas de Supabase y Spotify rotadas.
- [ ] `pom.xml` y paquete raíz unificados en `com.retrotunes` (eliminado `CRUDBASICOVIERNES` y `com.crud_relacional.com`).
- [ ] Carpeta `screenshots/` contiene capturas reales de las pantallas actuales + `project-structure.png` del IDE.
- [ ] `README.md` abre con resumen directo + galería `## APP UI` + secciones técnicas con código real + `## Project Structure` con imagen del IDE.
- [ ] Descripción, link y `topics` configurados en la página principal del repositorio en GitHub.
