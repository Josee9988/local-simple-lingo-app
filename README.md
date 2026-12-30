<p align="center">
  <img src="documentation/logo.svg" alt="SimpleLingo: las letras S y L" width="128">
</p>

<h1 align="center">SimpleLingo</h1>

<p align="center">
  <strong>Aprende los idiomas que quieras con tus propios apuntes: palabras, frases, textos largos y fotos de tu pizarra.</strong><br>
  Un quiz diario de un par de minutos con repetición espaciada, y seguir practicando hasta que te aburras.
</p>

<p align="center">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-orange">
  <img alt="Spring Boot 4.2" src="https://img.shields.io/badge/Spring%20Boot-4.2-6db33f">
  <img alt="PostgreSQL 16" src="https://img.shields.io/badge/PostgreSQL-16-336791">
  <img alt="FSRS-5" src="https://img.shields.io/badge/algoritmo-FSRS--5-blue">
  <img alt="React 19 + TypeScript" src="https://img.shields.io/badge/React%2019-TypeScript-61dafb">
  <img alt="PWA instalable" src="https://img.shields.io/badge/PWA-instalable-5a0fc8">
  <img alt="WCAG 2.1 AA" src="https://img.shields.io/badge/WCAG-2.1%20AA-005a9c">
  <img alt="Lighthouse 100" src="https://img.shields.io/badge/Lighthouse-100%C2%B7100%C2%B7100%C2%B7100-brightgreen">
  <img alt="Tests" src="https://img.shields.io/badge/tests-1004-brightgreen">
  <a href="LICENSE"><img alt="Licencia MIT" src="https://img.shields.io/badge/licencia-MIT-blue"></a>
  <a href="https://github.com/Josee9988/local-simple-lingo-app/issues"><img alt="Incidencias abiertas" src="https://img.shields.io/github/issues/Josee9988/local-simple-lingo-app?color=0088ff&logo=github&label=incidencias"></a>
  <a href="https://github.com/Josee9988/local-simple-lingo-app/pulls"><img alt="Pull requests abiertos" src="https://img.shields.io/github/issues-pr/Josee9988/local-simple-lingo-app?color=0088ff&logo=github&label=pull%20requests"></a>
</p>

<p align="center">
  <img src="documentation/screenshots/home.jpg" alt="Pantalla de inicio: lo que queda por repasar hoy y un botón para empezar" width="92%">
</p>

> Las capturas usan **datos de demostración escritos para ellas** (una persona hispanohablante que estudia italiano y francés).
> La aplicación **no incluye ningún contenido propio**: se llena con lo que tú estudias (y, si quieres, con paquetes de ejemplo).

## Índice

[Instalar](#instalar) · [Demo](#demo-en-github-pages-make-docs) · [Así se ve](#así-se-ve) · [La idea](#la-idea) · [Qué hace](#qué-hace) · [Material de ejemplo](#material-de-ejemplo-opcional-pero-abundante) ·
[Cómo decide qué repasar](#cómo-decide-qué-repasar) · [Estadísticas](#estadísticas) · [Arranque](#arranque) · [Tus datos](#tus-datos) ·
[Apoyar](#apoya-el-proyecto) · [Accesibilidad y rendimiento](#accesibilidad-seo-y-rendimiento) · [Tecnología](#tecnología) · [API](#api) · [Pruebas](#pruebas) · [Atajos](#atajos-de-teclado) · [Contribuir](#contribuir) · [Licencia](#licencia)

---

## Instalar

Dos caminos: **sin Docker** (un instalador, lo más sencillo) o **con Docker**. En los dos acabas en <http://localhost:65517>.

### A · Sin Docker: un instalador

Cada instalador lleva **su propio Java y su propia base de datos PostgreSQL**: no necesitas nada más.

| Sistema | Descarga de la [última versión](https://github.com/josee9988/local-simple-lingo-app/releases/latest) | O con una línea |
|---|---|---|
| **Linux** | `SimpleLingo-linux-x64.deb` (o `-arm64`) | `curl -fsSL https://raw.githubusercontent.com/josee9988/local-simple-lingo-app/master/scripts/install.sh \| sh` |
| **Windows** | `SimpleLingo-windows-x64.msi` | `irm https://raw.githubusercontent.com/josee9988/local-simple-lingo-app/master/scripts/install.ps1 \| iex` |
| **macOS** | `SimpleLingo-macos-arm64.dmg` (Apple) o `-x64` (Intel) | la misma línea que Linux |

- Al abrirlo se muestra en el navegador y deja **un icono en la bandeja** para volver a abrirlo o salir. Abrirlo dos veces solo vuelve a mostrar la ventana.
- **Tus datos** viven en `~/.simplelingo` (cámbialo con `SIMPLELINGO_HOME`), con una **copia automática diaria** en `~/.simplelingo/backups`. La base de datos propia escribe con `fsync` activado: un corte de luz no la estropea. Si el programa se cierra a la fuerza, el siguiente arranque recoge lo que quedó.
- ¿Ya tienes Java 25? `java -jar simplelingo.jar` (un solo jar sirve para todos los sistemas).
- Desde el código: `make run` (sin Docker) · `make installer` (crea el instalador de tu sistema) · `make jar`.
- Gestores de paquetes: plantillas de Homebrew, Scoop y winget en [`packaging/`](packaging). Cada versión se publica sola al subir una etiqueta (`git tag v1.0.0 && git push --tags`, ver [`release.yml`](.github/workflows/release.yml)).
- **¿Y si no sabes de comandos?** La landing de la app (y la demo de GitHub Pages) explica la instalación **paso a paso sin ningún comando**: la página de *Releases* de GitHub, el archivo de tu sistema, abrirlo y listo.
- **Se prueba de verdad:** `make test-install-script` (el script de instalación contra fakes: cada sistema, descarga corrupta, sistema no soportado) y `make test-installer` (desempaqueta el `.deb` y lo usa como una persona: arranca, guarda datos, lo abres otra vez, lo cierras, lo reabres y lo matas a la fuerza). Los dos corren en CI y el flujo de publicación **instala cada instalador** (`.deb`, `.dmg`, `.msi`) y lo prueba antes de publicar nada.
- **Probarlos en máquinas reales sin publicar nada:** en GitHub, *Actions → Installers → Run workflow*. Construye el instalador en una máquina con **Windows**, otra con **macOS (Intel)**, otra con **macOS (Apple)** y dos con **Linux**, lo instala como lo haría una persona y lo usa; al terminar, los instaladores salen en *Artifacts* de esa ejecución para bajarlos y probarlos en otro ordenador.
- Los instaladores no están firmados: la primera vez macOS bloquea la aplicación (en versiones recientes: intenta abrirla y ve a *Ajustes del Sistema → Privacidad y seguridad → Abrir igualmente*; en las antiguas basta «clic derecho → Abrir») y Windows pide «Más información → Ejecutar de todas formas».

### B · Con Docker

Necesitas **Git** y **Docker** (Ubuntu/Debian: `sudo apt install -y git make docker.io docker-compose-v2`). Después, copia y pega.

**1 · Descárgalo** de [josee9988/local-simple-lingo-app](https://github.com/josee9988/local-simple-lingo-app):

```bash
git clone https://github.com/josee9988/local-simple-lingo-app.git
cd local-simple-lingo-app
```

**2 · Arráncalo y añádelo al inicio de Docker** (se levanta solo cada vez que enciendes el equipo):

```bash
sudo systemctl enable --now docker containerd   # Docker arranca con el equipo (en Ubuntu suele venir ya así)
make up                                         # construye y arranca app + base de datos (la 1.ª vez tarda unos minutos)
make autostart-install                          # opcional: red de seguridad con systemd (pide tu contraseña)
make autostart                                  # comprueba que todo arranca solo: debe acabar en «Todo en orden»
```

- Los contenedores llevan `restart: unless-stopped`; la unidad de systemd cubre el caso de haberlos borrado con `docker compose down`.
- La app solo escucha en `127.0.0.1` (puerto 65517, cambia con `SIMPLELINGO_PORT`).
- Si la sirves tras un dominio tuyo, indica los nombres a los que debe responder además de `localhost` en `SIMPLELINGO_ALLOWED_HOSTS` (con Docker, añádela al `environment` del servicio `app` en `compose.yaml`).
- Si Docker dice «permission denied»: `sudo usermod -aG docker $USER` y vuelve a iniciar sesión.

### Instálala como aplicación (PWA)

Abre <http://localhost:65517> en Chrome, Edge o Brave y pulsa **Instalar la app** (en *Ajustes*, en la paleta `Ctrl K` o con el icono de la barra de direcciones). En iPhone: Compartir → «Añadir a pantalla de inicio».

| Después… | Comando |
|---|---|
| Actualizar (Docker) | `git pull && make up` |
| Parar (los datos se conservan) | `make down` |
| Copia de seguridad | automática cada día; también en *Ajustes → Copias de seguridad* o `make backup` (Docker) |
| Ver los registros | `make logs` |

---

## Demo en GitHub Pages (`make docs`)

**<https://simplelingo.jgracia.es>**: la landing y **la aplicación entera para pasear por ella**, sin instalar nada y sin servidor.

```bash
make docs        # genera la demo en docs/
git add docs && git commit -m "Actualiza la demo" && git push
```

- **Las mismas pantallas que la app** (mismo código, con `VITE_SHOWCASE=true`): Hoy, Repasar, Entradas, Estadísticas, Importar y Ajustes, con la visita guiada. *Hoy* vive en `/today`, porque la portada es siempre la landing.
- **Con una persona inventada**: 76 entradas y unos cinco meses de repasos, traducidos al idioma de quien la visita. Un servidor de mentira dentro de la página ([`showcase/server.ts`](frontend/showcase/server.ts)) contesta a la API: repasar, buscar, filtrar y ver estadísticas funciona; al recargar, todo vuelve a empezar.
- **Lo que guardaría, borraría o descargaría algo** no se hace: un mensaje breve abajo lo dice y lleva a *Cómo instalarla*. Arriba del todo, la franja **Versión demo** enlaza con este repositorio.
- **Nada sale de la página** y no registra service worker. Cada sección tiene su propio archivo (`stats.html`…), así que se puede abrir, recargar y compartir su dirección.
- Incluye `CNAME`, `404.html`, `robots.txt`, `sitemap.xml`, `canonical`, Open Graph y datos estructurados. Textos en 6 idiomas (el del navegador, o `?lang=fr`).

**Publicarla:** en GitHub, *Settings → Pages → Deploy from a branch → `master` / `/docs`*, y en el DNS del dominio un registro `CNAME` de `simplelingo` a `josee9988.github.io`.
Para otra dirección: `SHOWCASE_BASE=/mi-ruta/ SHOWCASE_URL=https://… make docs`. La documentación del proyecto está en [`documentation/`](documentation).

---

## Así se ve

### 1. Una landing de verdad, y una bienvenida de una sola pantalla

`/` es una **landing** para quien aún no ha empezado (tarjeta de prueba para tocar, funciones, imágenes de ejemplo, niveles A1–C2,
mascotas y el botón *Empezar*); en cuanto estás aprendiendo, `/` te lleva a **Hoy**. *Ajustes → Ver la página de presentación* la abre cuando quieras.
La bienvenida pide tu idioma, los que estudias y tu nivel en cada uno; sin cuentas.

<table>
  <tr>
    <td width="50%"><img src="documentation/screenshots/landing.jpg" alt="La landing: título, tarjeta de prueba y funciones"></td>
    <td width="50%"><img src="documentation/screenshots/welcome.jpg" alt="Bienvenida: idioma que hablas, idiomas que estudias y nivel"></td>
  </tr>
</table>

### 2. Repasas con lo mínimo: espacio, una flecha, y a otra

Cada botón te dice **cuándo volverá** la tarjeta. Si la fallas, vuelve unas tarjetas después, ya por el otro lado. Cuando una palabra
está consolidada, te pide **escribirla** (tolera mayúsculas, tildes y erratas).

<table>
  <tr>
    <td width="33%"><img src="documentation/screenshots/session-card.jpg" alt="Una tarjeta con el prompt y el botón de revelar"></td>
    <td width="33%"><img src="documentation/screenshots/session-revealed.jpg" alt="La tarjeta revelada con cuatro botones y cuándo volverá cada una"></td>
    <td width="33%"><img src="documentation/screenshots/session-typing.jpg" alt="Ejercicio de escribir la respuesta"></td>
  </tr>
  <tr>
    <td align="center"><sub>Pregunta</sub></td>
    <td align="center"><sub>Respuesta y «cuándo vuelve»</sub></td>
    <td align="center"><sub>Escribir la respuesta</sub></td>
  </tr>
</table>

### 3. Imágenes: tus fotos de apuntes y las del material de ejemplo

- **Tus fotos** (pizarra, cuaderno) se estudian como un texto largo: marcas si la **entiendes, a medias o no**.
- **Las del material de ejemplo** son esquemas dibujados para el proyecto: **conjugaciones completas**, fichas de verbos, vocabulario ilustrado, modismos y gramática. Ves el esquema y, al revelar, la explicación.

<table>
  <tr>
    <td width="33%"><img src="documentation/screenshots/pack-image.jpg" alt="Tarjeta de imagen del paquete de italiano: la conjugación completa de un verbo"></td>
    <td width="33%"><img src="documentation/screenshots/pack-image-revealed.jpg" alt="La misma tarjeta revelada, con su explicación y las notas"></td>
    <td width="33%"><img src="documentation/screenshots/photo-grades.jpg" alt="Una foto de apuntes con tres notas: no entendido, a medias, entendido"></td>
  </tr>
  <tr>
    <td align="center"><sub>Conjugación (ejemplo)</sub></td>
    <td align="center"><sub>Al revelar</sub></td>
    <td align="center"><sub>Tu foto de apuntes</sub></td>
  </tr>
</table>

### 4. Estadísticas: tu perfil de estudiante y más de diez gráficas

Uno de **91 perfiles** (aquí «El imparable»), periodo de 30 días, 90 días o un año con **comparación** con el anterior, calendario, tiempo de estudio, aciertos, respuestas, memoria, vocabulario, horas y días en que mejor estudias, y dónde fallas más. [Detalle](#estadísticas).

<table>
  <tr>
    <td width="50%"><img src="documentation/screenshots/stats.jpg" alt="Estadísticas: perfil de estudiante, comparación con el periodo anterior, calendario, repasos por día, tiempo de estudio y respuestas"></td>
    <td width="50%"><img src="documentation/screenshots/stats-more.jpg" alt="Estadísticas: memoria, crecimiento del vocabulario, horas, semana y dónde te va mejor"></td>
  </tr>
</table>

### 5. Tu lista, varios idiomas y la barra de colores

Filtros con contadores, búsqueda en vivo, orden manual arrastrando y la **paleta de comandos** (`Ctrl K`). Elige el **idioma en foco** y la barra superior se viste con su bandera.

<table>
  <tr>
    <td width="50%"><img src="documentation/screenshots/entries.jpg" alt="Lista de entradas de varios idiomas con filtros, miniaturas y estado"></td>
    <td width="50%"><img src="documentation/screenshots/palette.jpg" alt="Paleta de comandos buscando entradas"></td>
  </tr>
</table>

<p align="center">
  <img src="documentation/screenshots/flags.jpg" alt="La barra superior con los colores de los idiomas, de Italia y de Francia" width="92%">
</p>

### 6. Móvil, tema oscuro, idioma de la interfaz, importar y ajustes

<p align="center">
  <img src="documentation/screenshots/mobile.jpg" alt="Inicio, repaso escribiendo y lista de entradas en el móvil" width="92%">
</p>

<table>
  <tr>
    <td width="33%"><img src="documentation/screenshots/home-dark.jpg" alt="Inicio en tema oscuro"></td>
    <td width="33%"><img src="documentation/screenshots/session-dark.jpg" alt="Repaso en tema oscuro"></td>
    <td width="33%"><img src="documentation/screenshots/home-en.jpg" alt="La interfaz en inglés"></td>
  </tr>
  <tr>
    <td align="center"><sub>Inicio</sub></td>
    <td align="center"><sub>Repaso</sub></td>
    <td align="center"><sub>Interfaz en inglés</sub></td>
  </tr>
  <tr>
    <td width="33%"><img src="documentation/screenshots/import.jpg" alt="Importar CSV, tablas Markdown o líneas «palabra | traducción»"></td>
    <td width="33%"><img src="documentation/screenshots/settings.jpg" alt="Ajustes: idiomas, objetivos, aspecto, copias de seguridad, datos y zona de peligro"></td>
    <td width="33%" valign="top"><img src="documentation/screenshots/erase-dialog.jpg" alt="Confirmación para borrar todos los datos"></td>
  </tr>
  <tr>
    <td align="center"><sub>Importar</sub></td>
    <td align="center"><sub>Ajustes</sub></td>
    <td align="center"><sub>Borrar exige escribir una palabra</sub></td>
  </tr>
</table>

### 7. Objetivo diario, huecos, etiquetas y copias de seguridad

<table>
  <tr>
    <td width="50%"><img src="documentation/screenshots/session-cloze.jpg" alt="Un hueco: «Il gatto […] il pesce» con la palabra tecleada y el botón de escuchar"></td>
    <td width="50%"><img src="documentation/screenshots/stats-time.jpg" alt="Comparación con el periodo anterior y tiempo de estudio por día"></td>
  </tr>
  <tr>
    <td align="center"><sub>Huecos, escribir la respuesta y escuchar</sub></td>
    <td align="center"><sub>Comparación y tiempo de estudio</sub></td>
  </tr>
</table>

El objetivo diario y las congelaciones de racha (en **Inicio**), las etiquetas (en **Entradas**) y los colores, la copia de seguridad y el objetivo de memoria (en **Ajustes**, captura de arriba) se ven en las demás imágenes.

---

## La idea

- **Tus apuntes son lo principal.** Escribes palabras o frases, pegas una lista, importas CSV o tabla Markdown, o subes una **foto**; de ahí sale el quiz.
- **Cualquier idioma, y varios a la vez**, con tu nivel (A1–C2) en cada uno.
- **La interfaz habla tu idioma:** español, inglés, italiano, alemán, portugués y francés (inglés de reserva). Añadir otro es copiar **un JSON** ([cómo](documentation/i18n.md)).
- **El nivel importa:** ajusta consejos y paquetes opcionales.
- **Sin fricción:** un clic en la notificación y estás con la primera tarjeta; teclado, gestos o botones; **todo se guarda al instante**.

## Qué hace

**Contenido propio, de tres tipos**

| Tipo | Qué es | Cómo se califica |
|---|---|---|
| **Tarjeta** | palabra o frase de menos de 5 palabras | «me ha costado» / «recordado» (y «fácil»); al consolidarse, **se escribe**. También puedes teclear la respuesta en vez de revelarla |
| **Apunte** | frase o párrafo de 5 palabras o más | «no entendido» / «a medias» / «entendido» |
| **Imagen** | foto o captura, con título y notas opcionales | igual que un apunte |

- El tipo se calcula solo (se puede fijar a mano). Las fotos se suben, **arrastran** o **pegan**; el navegador las reduce y el servidor las valida por sus bytes.

**Un flujo sin pasos de más**

- La notificación abre `/session` con la **primera tarjeta ya dentro de la página** (sin petición ni *spinner*).
- `Espacio` revela; `←` `→` `↑` `↓` califican (o desliza, o toca). **`Enter` revela y, con la respuesta a la vista, pasa como fácil; `Esc` sale** (todo lo contestado ya está guardado).
- **Quiz diario de 1–2 minutos**; después, `Enter` y **sigues practicando** cuanto quieras. Si no queda nada, te dice **cuándo vuelve la próxima tarjeta**.
- **Cada respuesta se guarda al darla** (también si cierras la pestaña); sin conexión se guarda en el navegador y se envía sola.

**Más formas de estudiar**

- **Huecos:** escribe `Il gatto {{mangia}} il pesce` y la tarjeta muestra `Il gatto […] il pesce`; tecleas la palabra (con tolerancia a erratas) o la revelas.
- **Etiquetas:** agrupa entradas (`viaje`, `trabajo`…), filtra por ellas y **estudia solo una etiqueta**.
- **Pronunciación:** botón 🔊 en cada tarjeta y lectura automática opcional, con las voces de tu equipo (nada sale a Internet).
- **Objetivo diario** con barra en Inicio, **cuánto tardarás** en el repaso de hoy y **congelaciones de racha**: cada 7 días seguidos ganas una (hasta dos) que cubre un día fallado.
- **Tu objetivo de memoria** (80–95 %): más alto, menos olvidos y más repasos.
- Al terminar una ronda: **tiempo estudiado** y **celebración** de hitos (racha de 3, 7, 30, 100 días… y 100, 1.000, 10.000 repasos).
- **Copias de seguridad:** una copia automática al día (las de los últimos 14 días y además las 5 últimas), y en *Ajustes* haces una, la descargas o **recuperas todo** desde un archivo.
- **Aspecto:** seis colores de acento, letra más fácil de leer (Atkinson Hyperlegible) y **recorrido guiado** la primera vez (se repite desde *Ajustes*).

**Varios idiomas**

- Cada entrada pertenece a un idioma (se puede mover); un idioma con entradas no se quita por accidente.
- **Borrar todo y empezar de nuevo** (Ajustes → zona de peligro), con confirmación escrita.

**Traducción al escribir** (palabras sueltas)

- Escribes la palabra y, al pasar a la otra caja, **ya está su traducción, seleccionada**: escribes encima o pulsas `Enter`.
- **Rápido:** el navegador carga una vez el diccionario del par y lo guarda en un mapa (consulta **O(1)**).
- **Prudente:** solo sugiere si el diccionario la confirma en sentido contrario o la palabra tiene pocos sentidos; ante la duda, no dice nada.
- **Diccionarios libres** de [FreeDict](https://freedict.org) (Wiktionary, CC BY-SA): se descargan la primera vez que escribes en un par (≈2 s, <1 MB) y se guardan en tu equipo. Es lo único que contacta con el exterior (solo los dos códigos de idioma). Desactívalo en *Ajustes* o con `SIMPLELINGO_DICTIONARY_DOWNLOAD=false`.

**Una lista que se puede manejar**

- Búsqueda en vivo (sin tildes) y filtros con contadores: vencidas, nuevas, aprendiendo, consolidadas, **falladas**, difíciles, **sanguijuelas**, pausadas.
- Ordenación, edición en línea, **orden manual** (arrastrando o con teclado) y la columna de cada idioma a izquierda o derecha.
- Listas largas pintadas por tandas (3.000 entradas cargan como 30). Paleta `Ctrl K`, atajos, tema claro/oscuro y **PWA**.

**Pequeños detalles que dan vida** (se apagan con *reducir movimiento*)

- **Una mascota por sección**, dibujadas aquí: sol (Hoy), búho (repaso), libro (Entradas), buzón (Importar), barritas (Estadísticas), tuerca (Ajustes) y globo (bienvenida). Siguen el puntero, parpadean, **se acarician**, **se cogen y sueltan**, se duermen, y cada una hace algo distinto al pulsarla. El búho reacciona a cada respuesta y celebra cinco aciertos seguidos.
- **Una escena tras cada página** (símbolos flotantes con paralaje que se apartan del ratón); **diez clics rápidos** en una zona tranquila hacen llover los símbolos.
- **Brote**, la plantita de las pantallas vacías: sus ojos siguen el puntero y, con cinco clics, florece.
- Botones magnéticos con destello y onda; hojas, estrellas o nubecilla al calificar; logo que se balancea; barra de colores que crece bajo el puntero; el tema cambia en círculo desde el botón. Y hay un código secreto…

### Material de ejemplo: opcional, pero abundante

Tus apuntes siguen siendo lo principal. Para no empezar de cero, **Importar** ofrece **117 paquetes y más de 4.200 entradas** (CC0, hechas para este proyecto) por **idioma, nivel CEFR y tema**:

| Idioma | Paquetes | Contenido |
|---|---|---|
| **Italiano** (A1–C2) | 85 · 3.000 entradas, 319 **imágenes** (50 o más por nivel) | vocabulario por temas (A1–B2) y, de A1 a C2, **más de 300 ejemplos por nivel**: frases, gramática, conjugaciones (presente, passato prossimo, imperfetto, futuro, condizionale, congiuntivo, remoto…), modismos, proverbios y registro formal |
| Inglés, francés, alemán, portugués | 8 cada uno · ~320 entradas | vocabulario y frases de A1 a B1 (traducidos al español; los de inglés, solo al español) |

- **Se añade solo** el material de **tu idioma y tu nivel** (sin nivel, A1; un A2 no ve A1).
- **Subir de nivel** (Ajustes → *Material de ejemplo y nivel*) ofrece el siguiente; lo anterior **se queda en tu lista**.
- **Se puede ocultar:** se pausa, no se borra. Lo que borres no vuelve. Tus entradas **siempre van antes** que las de ejemplo.
- **Imágenes** (dibujadas para el proyecto): conjugaciones completas de 6 verbos clave por nivel (irregulares en rojo), fichas de verbos, vocabulario con emojis (Noto Color Emoji, SIL OFL), modismos ilustrados (C1), proverbios (C2) y esquemas de gramática.
- Los glosarios no están revisados por un hablante nativo: corrige lo que veas en la propia entrada. Formato en [documentation/packs.md](documentation/packs.md).

## Cómo decide qué repasar

**Tarjetas nuevas, variadas y a tu medida**

- Lo que escribes tú sale primero; el material de ejemplo se reparte en **45 % palabras · 35 % frases · 20 % imágenes**.
- **Al menos una imagen en cada tanda** de tres o más (si queda alguna), y nunca más de dos seguidas del mismo tipo.
- Se adapta a ti: tus **últimas 30 respuestas** estiman cómo vas (*fácil* pesa más, *me ha costado* resta). Si vas sobrado, más largas y de más nivel; si te cuesta, más sencillas. Es una preferencia, no un muro.
- «Seguir practicando» trae lotes pequeños (6) para que lo siguiente refleje cómo acabas de contestar.

**Las nuevas nunca se quedan sin sitio**

- Recordar una tarjeta no la trae «mañana»: la primera vez vuelve a los pocos días y cada acierto alarga el intervalo.
- Aunque se acumulen pendientes, **3 plazas del quiz diario están reservadas para nuevas** (y su tiempo).

**Lo que fallas vuelve, pero repartido y con azar**

- En la misma sesión vuelve **4–7 tarjetas después** (y **8–12** si la fallas otra vez), no enseguida.
- Entre sesiones, **como mucho un tercio del quiz** son recién falladas; entre las igual de urgentes se elige con algo de azar.

```mermaid
flowchart LR
    N[Nueva] -->|recordado| R[Consolidada]
    N -->|me ha costado| L[Aprendiendo<br/>vuelve en 10 min<br/>y en la misma sesión]
    L -->|recordado| R
    R -->|recordado: el intervalo crece| R
    R -->|me ha costado| X[Reaprendiendo]
    X -->|recordado| R
```

**FSRS-5, sin SM-2.** FSRS guarda *estabilidad* y *dificultad* por tarjeta y calcula la **probabilidad de recordar ahora**, que ordena la sesión y alimenta las estadísticas. Implementado a mano ([`Fsrs`](src/main/java/com/simplelingo/review/domain/Fsrs.java)), clase pura sin dependencias.

| Pieza | Qué resuelve |
|---|---|
| **Planificador por tiempo** ([`SessionPlanner`](src/main/java/com/simplelingo/session/domain/SessionPlanner.java)) | Cada tarjeta tiene coste (palabra 7 s, escribir 12 s, apunte/foto 15 s) y valor (riesgo de olvido × dificultad × fallos). Gasta ≈ 90 s por **valor por segundo**: vencidas, nuevas, puntos débiles; las nuevas se **intercalan** |
| **Práctica continua** | Tras el quiz, `PRACTICE` ofrece vencidas, nuevas, puntos débiles y tarjetas a punto de vencer, sin repetir lo visto |
| **Calificación al escribir** | Limpia → *Good*; con errata → *Hard*; incorrecta → *Again* |
| **Tres niveles en apuntes e imágenes** | «A medias» usa *Hard*: vuelve antes que «entendido» y después que «no entendido» |
| **Reparto de carga** | Un vencimiento se mueve ±1–7 días al día menos cargado |
| **Escritura tolerante** | Ignora mayúsculas, tildes y puntuación; admite erratas y varias respuestas (`casa / hogar`) |
| **Sanguijuelas** | Entradas olvidadas ≥ 8 veces se marcan: quizá haya que reformularlas |

## Estadísticas

Gráficas hechas a mano en SVG, con colores validados, **tooltip con ratón o teclado** y una **vista en tabla** para cada una (nada depende solo del color).

- **Tu perfil de estudiante:** uno de **91** (el constante, el estudioso, el búho…), calculado con tus datos, con las cifras que lo explican y los demás perfiles que también te encajan. **Se comparte como imagen** y se guarda la **colección** de los que has conseguido, con su fecha.
- **Periodo:** 30 días, 90 días o 1 año, y **comparación con el periodo anterior** (repasos, aciertos, días y tiempo).
- **Resumen:** racha, retención del periodo frente a tu objetivo, recordadas hoy y entradas; y **récords**: repasos totales, racha más larga, día más intenso y días estudiados.
- **Calendario de estudio:** 26 semanas, un cuadrado por día, más oscuro cuanto más repasas.
- **Repasos por día** (por semanas en un año), **tiempo de estudio** y **aciertos**: línea con la media de los 7 días anteriores.
- **Cómo van tus respuestas:** anillo con *fácil*, *recordada*, *con dudas* y *me ha costado*.
- **Previsión de 14 días** y **estado de tus entradas** (nuevas, aprendiendo, consolidadas).
- **Cuánto tiempo lo recordarás:** entradas por estabilidad FSRS (de menos de un día a más de tres meses).
- **Crecimiento del vocabulario:** entradas estudiadas en 60 días.
- **Cuándo estudias:** repasos por hora y por día de la semana, con la hora en que más recuerdas.
- **Dónde te va mejor:** porcentaje recordado por tipo (palabras, notas, imágenes) y por idioma.
- **Lo que más fallas**, con consejos (reescribirlas, hacer un hueco o **pausarlas** con un clic) y un botón para practicarlas.
- Cada gráfica se **descarga como imagen**.
- Las estadísticas se pueden **filtrar por idioma** (la racha siempre cuenta todos).

## Arranque

```bash
make run         # sin Docker: construye y arranca con su propia base de datos (Java 25)
make installer   # el instalador de tu sistema (.deb, .msi o .dmg), con su propio Java
make up          # con Docker: construye y arranca app + base de datos
make dev         # base de datos propia (proyecto simplelingo-dev, localhost:5433) + ./mvnw spring-boot:run en :8080
make test        # Java (unitarias, integración, navegador, accesibilidad) + JavaScript
```

- **Sin Docker:** si no configuras ninguna base de datos (`SPRING_DATASOURCE_URL`), arranca un **PostgreSQL 16 propio** con [zonky embedded-postgres](https://github.com/zonkyio/embedded-postgres) y guarda sus ficheros en `~/.simplelingo/data`; abre el navegador y deja un icono en la bandeja. Con Docker y en desarrollo se configura la base de datos y esto no se usa.
- **PWA:** ventana propia con accesos directos a *Repasar ahora*, *Practicar lo que fallo* y *Añadir apuntes*; manifiesto en tu idioma, iconos *maskable* y página clara sin conexión. Los navegadores solo instalan desde `localhost` o con HTTPS.
- **Autoarranque** (`make autostart` lo comprueba): `docker` y `containerd` habilitados → contenedores con `restart: unless-stopped` y *healthcheck* → opcionalmente `make autostart-install` (unidad systemd).
- **Aviso diario** (Ubuntu / GNOME): `make install-desktop` muestra **una** notificación en tu idioma al iniciar sesión si hay algo pendiente; al pulsarla se abre la sesión. `SIMPLELINGO_OPEN_CMD='google-chrome --app={url}'` la abre sin barras.

**Una sola página (SPA):** el servidor entrega un único documento (con tu contexto y los textos ya dentro) y React dibuja cada pantalla con la API REST.

- Direcciones reales (`/entries?q=…`, `/session?mode=failed`) que funcionan al recargar, guardar o abrir desde la notificación.
- Código en [`frontend/`](frontend); la lógica del repaso, en [`session-engine.ts`](frontend/src/lib/session-engine.ts), se prueba sin pantalla.
- Maven compila la SPA (`npm ci` + `vite build`), pasa sus pruebas y la empaqueta en el mismo jar. Para desarrollar: `make dev` (backend en el puerto 8080, con su base de datos `simplelingo-dev`, separada de la de la app instalada) y, en otra terminal, `npm --prefix frontend run dev` (puerto 5173): las páginas y la API salen del backend y el código de la SPA, de Vite con recarga en caliente. Otro backend: `SIMPLELINGO_BACKEND=http://…`.

## Tus datos

Todo (entradas, fotos, calendarios e historial) vive en **PostgreSQL**: en `~/.simplelingo/data` si instalaste sin Docker, o en el volumen `simplelingo_pgdata` con Docker.

| | Qué pasa con tus datos |
|---|---|
| Reiniciar, `make down`, reconstruir con `--build`, actualizar | **Se conservan** |
| `docker compose down -v`, `docker volume rm simplelingo_pgdata`, `docker system prune --volumes` | **Se borran** |
| Ajustes → *Borrar todos mis datos…* | Se borran, tras escribir una palabra de confirmación |

Hay una **copia automática diaria** (se guardan las de los últimos 14 días y además las 5 últimas; en `~/.simplelingo/backups` o en el volumen `backups`), y en *Ajustes → Copias de seguridad* haces una, la descargas o la recuperas: un archivo `.json.gz` con entradas, fotos, calendarios, historial y ajustes, independiente de la base de datos (sirve para cambiar de ordenador; se pueden subir archivos de hasta 2 GB). Antes de recuperar una copia o de borrarlo todo se hace una copia de seguridad del estado actual. `make backup` (Docker) vuelca la base de datos entera; *Exportar a CSV* baja solo las entradas, con su idioma y sus etiquetas, y el archivo se puede volver a importar.

## Apoya el proyecto

SimpleLingo es gratis y de código abierto. Si te ayuda a aprender y quieres que siga mejorando:

- 💛 **Patrocínalo en GitHub:** <https://github.com/sponsors/Josee9988>
- ☕ **Dona con PayPal:** <https://www.paypal.me/josee9988>
- ⭐ **Gratis:** dale una estrella al repositorio, [cuenta un fallo o una idea](https://github.com/josee9988/local-simple-lingo-app/issues/new), [traduce la interfaz a tu idioma](src/main/resources/static/i18n) (`scripts/new-locale.sh`) o habla de ella a quien estudie idiomas.

La landing de la app tiene esta misma sección, y *Ajustes → Acerca de SimpleLingo* muestra la versión, la fecha y el id de la compilación, la base de datos, Java, el sistema y las carpetas, con un botón para **copiar esa información** al contar un problema.

## Accesibilidad, SEO y rendimiento

- **Accesibilidad:** una auditoría **axe-core** recorre cada pantalla en **claro, oscuro y móvil** (más menús, diálogos y cada paso del repaso) y la compilación falla con cualquier violación de WCAG 2.1 A/AA. Además: enlace para saltar al contenido, foco visible, objetivos táctiles ≥ 36 px, texto al 200 %, `aria-live`, `prefers-reduced-motion` y el color nunca como única señal.
- **Rendimiento** (Lighthouse móvil, 3.003 entradas): **96–98** · accesibilidad **100** · buenas prácticas **100** · SEO **100** con `simplelingo.seo.index=true` (CLS 0, FCP 1,7 s con red simulada).
- **SEO:** queda en 66 por defecto **a propósito** (herramienta privada, `noindex`). Para una demo pública, `simplelingo.seo.index=true` publica `robots.txt` y metaetiquetas; cada página tiene `title`, descripción, `lang`, Open Graph y un solo `h1`.
- **Qué se hizo:** compresión, un paquete JS/CSS minificado con `ETag` (304), contexto y textos incrustados (ninguna petición para empezar), listas por tandas, espacio reservado contra saltos de diseño y primer lote de tarjetas incrustado. ≈128 KB comprimido, React incluido.

## Internacionalización

- **Idiomas que estudias:** cualquiera de los ~180 códigos ISO 639-1; sus nombres los pone el navegador (`Intl.DisplayNames`).
- **Idioma de la interfaz:** un fichero [`static/i18n/<código>.json`](src/main/resources/static/i18n) (≈1070 textos con plurales CLDR). `scripts/new-locale.sh nl` crea el esqueleto y una prueba comprueba que no falte ninguna clave.
- Errores de la API (RFC 9457), notificación, manifiesto de la PWA y títulos salen de los mismos ficheros; sin traducción, se muestra inglés.

## Seguridad

- **Solo local:** escucha en `127.0.0.1` y responde a `localhost`, direcciones numéricas y los nombres de `SIMPLELINGO_ALLOWED_HOSTS`.
- **Rechaza escrituras desde otras webs** (el origen de la petición debe coincidir).
- **CSP:** las páginas no envían nada a ningún otro sitio.

## Tecnología

| | |
|---|---|
| **Backend** | Java 25 · Spring Boot 4.2 (Web MVC, Data JPA, Validation, Actuator) · **hilos virtuales** · Flyway · PostgreSQL |
| **Contrato** | springdoc / OpenAPI 3 · RFC 9457 · Micrometer + Prometheus |
| **Frontend** | **React 19 + TypeScript** (Vite, React Router, *View Transitions*), sin librerías de estado ni de UI: contextos y CSS propio |
| **CSS moderno** | `light-dark()`, View Transitions, `@starting-style`, Popover API, `:has()`, `color-mix()`, animaciones por scroll |
| **Web platform** | **PWA** (manifiesto localizado, service worker, modo sin conexión) · Pointer Events · `fetch keepalive` · `Intl` |
| **Despliegue** | Dockerfile multietapa · Compose con *healthchecks* · systemd · `notify-send` |
| **Calidad** | JUnit 5 · AssertJ · **Testcontainers** · **Playwright** · **axe-core** · **ArchUnit** · **JaCoCo** · **Vitest** · GitHub Actions |

**Arquitectura.** Paquetes por funcionalidad; la lógica de aprendizaje es **Java puro** y ArchUnit lo hace cumplir (`..domain..` solo depende de `..domain..` y del JDK).

```
com.simplelingo
├─ profile/      idioma que hablas, idiomas que estudias, niveles, colores de la barra
├─ entry/        entradas (tarjeta · apunte · imagen), búsqueda, filtros
├─ review/       calendario por entrada, repasos idempotentes   · domain/: Fsrs, ReviewScheduler, LoadBalancer, AnswerMatcher
├─ session/      quiz, práctica, falladas, notificación          · domain/: SessionPlanner, NewCardPicker
├─ backup/       copias de seguridad (automáticas y a mano) y su restauración
├─ desktop/      arranque sin Docker: PostgreSQL propio, navegador e icono de bandeja
├─ stats/        estadísticas por periodo, racha con congelaciones (domain/Streaks), perfiles conseguidos
├─ packs/ · i18n/ · importer/ · common/ · config/
└─ web/          documento de la SPA, /api/overview, /api/ui/*, manifiesto de la PWA

frontend/src     pages/ (Home, Session, Entries, Stats + stats-charts, Import, Settings, Welcome, Landing)
                 context/ · lib/ (motor del repaso, perfiles de estudiante, voz, hitos, imágenes) · components/ · fun/ (mascotas y escenas)

scripts/ (instaladores, scripts de instalación)  ·  packaging/ (Homebrew, Scoop, winget)  ·  .github/workflows/ (CI y publicación de instaladores)
```

## API

**Swagger UI:** <http://localhost:65517/swagger-ui.html> · OpenAPI en `/v3/api-docs` · métricas en `/actuator/prometheus`.
Errores como `application/problem+json` en tu idioma; las respuestas del repaso llevan un `clientRef` (reenviar no duplica).

| Método | Ruta | Para qué |
|---|---|---|
| GET / PUT | `/api/profile` | tu idioma, idiomas que estudias, bienvenida hecha, objetivo diario y de memoria |
| DELETE | `/api/data?confirm=true` | **borra todos tus datos** (sin `confirm=true`, rechazado) |
| GET / POST / PATCH / DELETE | `/api/languages` | idiomas que estudias y tu nivel |
| GET / POST | `/api/entries` | buscar (`q`, `language`, `type`, `filter`, `sort`, `tag`) / crear |
| GET | `/api/entries/tags` | tus etiquetas y cuántas entradas tiene cada una |
| POST | `/api/entries/image` | subir una foto (multipart, con miniatura) |
| PATCH / DELETE / POST | `/api/entries/{id}` · `/move` · `/reset` | editar, mover de idioma, reordenar, reiniciar |
| GET | `/api/session?mode=SMART\|PRACTICE\|FAILED&language&tag&exclude` | siguiente lote |
| GET | `/api/session/summary` · `/notification` | pendientes y próxima tarjeta · texto del aviso diario |
| POST | `/api/reviews` | registrar una respuesta; devuelve la **siguiente tarjeta** |
| GET / POST | `/api/packs` · `/api/packs/{id}/install` | paquetes opcionales que te encajan |
| POST / GET | `/api/import/*` · `/api/export.csv` | importar / exportar |
| GET | `/api/stats?range=30\|90\|365&language=` · `/api/overview` | estadísticas del periodo y del anterior · lo de hoy de un vistazo |
| GET | `/api/about` | versión, fecha e id de la compilación, base de datos, Java, sistema y carpetas |
| GET / POST | `/api/profiles` | perfiles de estudiante conseguidos y su fecha |
| GET / POST / DELETE | `/api/backups` · `/live` · `/{name}` · `/{name}/restore` · `/restore` | copias de seguridad: listar, hacer, descargar, borrar y recuperar |
| GET | `/api/ui/bundle` · `/api/ui/flag` | textos de la interfaz · colores de la barra superior |

## Pruebas

**1004 pruebas** (651 de Java, con las de navegador, y 353 de la SPA y su demo con Vitest) y **96 % de líneas** (88 % de ramas) en el servidor.
En paralelo: `./mvnw verify -Dtest.forks=3` (cada proceso con su base de datos y sus carpetas).
La compilación falla por debajo del 95 % de instrucciones / 85 % de ramas, y del 98 % de líneas en las clases de dominio.

| Capa | Qué comprueba |
|---|---|
| **Propiedades y simulación** | Miles de historiales aleatorios de FSRS; un alumno virtual estudia un año y la **retención medida** cae en torno al 90 % objetivo |
| **SPA (Vitest)** | Motor del repaso (cola de fallos, reintentos, tecleo, envío sin conexión), formularios, formato, traductor |
| **Unitarias** | Planificador, selector de nuevas, comparador de respuestas, reparto de carga, parsers, formatos de imagen, plurales |
| **Integración** | La app completa contra **PostgreSQL real** con reloj controlable: idiomas, imágenes, idempotencia, filtros, estadísticas, OpenAPI, SEO, manifiesto, borrado total |
| **Traducciones** | Mismas claves y marcadores en todos los idiomas; toda clave usada existe; sin texto fijo en plantillas |
| **Navegador** | **Chrome real**: navegar sin recargar, primer uso, idiomas, solo teclado, deslizar, fotos, **service worker y sin conexión**, instalación, borrado, listas largas, arrastrar, móvil, estadísticas |
| **Accesibilidad** | **axe-core** en cada pantalla (claro, oscuro, móvil, menús, diálogos) + teclado, foco y tamaños |
| **Arquitectura** | ArchUnit: dominio sin frameworks ni capas superiores |

**Decisiones de diseño**

- **Tus apuntes primero:** el material de ejemplo es opcional y filtrado por idioma y nivel.
- **El servidor decide dirección y ejercicio;** el cliente solo informa de lo que vio. Cada respuesta se guarda al instante y de forma idempotente, con cola local si falla la red.
- **Respuesta fluida:** revelar es local y el siguiente lote se precarga.
- **SPA con un único documento servido por Spring** (contexto, textos y primera tarjeta incrustados); sin Node en producción.
- **Imágenes en la base de datos:** una sola copia de seguridad lo contiene todo.
- **Sin autenticación** (aplicación local de un solo usuario, puerto solo en `127.0.0.1`) y **sin IA**.

## Atajos de teclado

| Situación | Tecla |
|---|---|
| Revelar | `espacio` (o `Enter`) |
| Pasar como fácil | `Enter` con la respuesta a la vista (o `↑`) |
| Salir del repaso | `Esc`, en cualquier momento |
| Palabras | `←` me ha costado · `→` recordado · `↑` fácil |
| Apuntes e imágenes | `←` no entendido · `↓` a medias · `→` entendido |
| Escribir la respuesta | `Enter` comprueba; `Enter` continúa |
| Tras el quiz | `Enter` sigue practicando · `Esc` termina |
| Cualquier página | `Ctrl K` paleta · `/` buscar · `g` + `h` `r` `e` `s` `i` navegar · `?` ayuda |

## Contribuir

Las aportaciones son bienvenidas: lee la [guía para contribuir](.github/CONTRIBUTING.md) y el [código de conducta](.github/CODE_OF_CONDUCT.md).

- 🐞 [Cuenta un fallo, propón una idea o pregunta](https://github.com/Josee9988/local-simple-lingo-app/issues/new/choose): hay una plantilla para cada caso.
- 🔒 Los problemas de seguridad, mejor [en privado](.github/SECURITY.md).
- 📜 Los cambios de cada versión están en el [CHANGELOG](CHANGELOG.md).

## Licencia

[MIT](LICENSE): puedes usar, copiar, modificar y distribuir SimpleLingo, también con fines comerciales, si conservas el aviso de copyright. Se ofrece sin garantía.

Las bibliotecas que usa conservan sus propias licencias. Los diccionarios opcionales de sugerencias se descargan aparte: son datos de FreeDict (WikDict), obtenidos de Wiktionary con licencia CC BY-SA.

---

## 🎉 ¿Te ha servido? Ayuda a que crezca

[![Seguidores en GitHub](https://img.shields.io/github/followers/Josee9988.svg?style=social)](https://github.com/Josee9988)
[![Estrellas](https://img.shields.io/github/stars/Josee9988/local-simple-lingo-app.svg?style=social)](https://github.com/Josee9988/local-simple-lingo-app/stargazers)
[![Copias (forks)](https://img.shields.io/github/forks/Josee9988/local-simple-lingo-app.svg?style=social)](https://github.com/Josee9988/local-simple-lingo-app/network/members)
[![Patrocinar](https://img.shields.io/static/v1?label=Sponsor&message=%E2%9D%A4&logo=github-sponsors&color=red&style=social)](https://github.com/sponsors/Josee9988)

Repositorio generado a partir de *[Josee9988/project-template](https://github.com/Josee9988/project-template)* 📚

_Hecho con mucho ❤️ por **[@Josee9988](https://github.com/Josee9988)**_
