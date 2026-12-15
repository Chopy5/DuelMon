# DuelMon — Frontend

Cliente web para la API de **DuelMon**, inspirado en los clientes de combate Pokémon de escritorio: barra de pestañas, paneles densos, Teambuilder, Pokédex y combates por turnos con animaciones, gritos y efectos de sonido.

Hecho con **React 19 + TypeScript + Vite** y **TanStack Query**, en CSS propio (sin librerías de componentes).

---

## 1. Requisitos

| Herramienta | Versión |
|---|---|
| Node.js | **20.19 o superior** (recomendado 22 LTS). Compruébalo con `node -v` |
| npm | El que viene con Node |
| API de DuelMon | Arrancada en `http://localhost:8080` (Spring Boot + PostgreSQL) |

## 2. Puesta en marcha (desarrollo)

### 2.1 Arranca la API

En la carpeta del backend:

```bash
docker compose up -d          # PostgreSQL
./gradlew bootRun             # la API en http://localhost:8080
```

Hace falta tu `.env` con `JWT_SECRET` y la contraseña de la base de datos, como siempre.
Comprueba que responde abriendo `http://localhost:8080/swagger-ui.html`.

### 2.2 Arranca el front

En esta carpeta:

```bash
npm install
npm run dev
```

Abre **http://localhost:5173**.

En desarrollo, Vite reenvía `/api/...` y `/static/...` a `http://localhost:8080` (proxy en `vite.config.ts`). Así el navegador nunca habla directamente con la API y **no depende de CORS** ni del puerto que use Vite. Además, el front puede leer los píxeles de los sprites para apoyar cada Pokémon en su plataforma.

### 2.3 Primer uso

1. Pulsa **Crear cuenta**: nombre de 2 a 50 caracteres (letras, números, `-` y `_`), correo y contraseña de 8 a 72 caracteres.
2. Ve a **Equipos → + Nuevo equipo** y crea un equipo (1 a 6 Pokémon con 4 movimientos cada uno).
3. En **Entrenadores**, busca a otra persona y envíale una solicitud de amistad o rétala.
4. Para probar un combate tú solo, usa dos navegadores o una ventana privada con otra cuenta.

## 3. Otras órdenes

```bash
npm run typecheck   # comprobación de tipos (tsc)
npm run build       # versión de producción en dist/
npm run preview     # sirve dist/ en http://localhost:4173 (sin proxy: lee la sección 4)
```

## 4. Configuración

| Variable | Dónde | Para qué | Por defecto |
|---|---|---|---|
| `DUELMON_API_TARGET` | `.env.local` | A dónde reenvía Vite `/api` en `npm run dev` | `http://localhost:8080` |
| `VITE_API_BASE` | `.env.local` | Base de las llamadas a la API desde el navegador | `/api/v1` |

Copia `.env.example` a `.env.local` si necesitas cambiarlas.

**Servir `dist/` sin el proxy de Vite.** Pon `VITE_API_BASE=http://localhost:8080/api/v1` antes de `npm run build`. Las llamadas irán directas a la API y entonces sí se aplica CORS. La API solo acepta los orígenes de `duelmon.cors.allowed-origins` (por defecto `http://localhost:5173`): añade el origen donde sirvas el front.

## 5. Qué hace

### Cuenta
- **Registro**, **inicio de sesión** (con nombre o correo) y **cierre de sesión**, que revoca el refresh token en la API.
- **Perfil**:
  - cambiar el **avatar** (galería de `GET /avatars`) y el **nombre**;
  - cambiar el **correo**, que pide la contraseña actual;
  - cambiar la **contraseña**, que pide la actual. Al cambiarla, la API cierra todas tus sesiones, así que el front vuelve a entrar solo con la nueva;
  - **borrar la cuenta**: pide la contraseña y una confirmación. Si tienes un combate en curso, la API lo impide (409) y se muestra el motivo.
- La sesión **sobrevive al F5** y se renueva sola cuando el token de 15 minutos caduca (ver sección 6).

### Social
- **Buscar entrenadores** por el principio del nombre (máximo 20 resultados) y abrir su **perfil público**: avatar, fecha de alta y estadísticas por modo.
- Desde el perfil, según la relación:
  - **enviar** una solicitud de amistad;
  - **retirar** la que enviaste;
  - **aceptar** o **rechazar** la que te enviaron;
  - **eliminar** de amigos;
  - **retar** a combate.
- **Inicio**:
  - lista de amigos paginada;
  - solicitudes recibidas y enviadas con su caducidad;
  - retos recibidos (aceptas eligiendo equipo) y enviados (con cuenta atrás de 5 minutos y opción de cancelar);
  - panel **Combatir** para retar a un amigo con un equipo.
- **Avisos en tiempo real** por sondeo (la API no tiene WebSocket):
  - retos nuevos cada 4 s, solicitudes nuevas cada 10 s;
  - globo con el número de pendientes en la pestaña Inicio;
  - si aceptan tu reto, se abre solo el combate (se comprueba `GET /battles/active` cada 4 s).

### Teambuilder
- Lista de equipos con sus Pokémon en rejilla de 3 columnas (6 Pokémon = 2 filas de 3) y **buscador** (por nombre del equipo o de sus Pokémon). Puedes crear (máximo 30), editar, **duplicar** y borrar (con confirmación).
- Al abrir un equipo se ve la **vista de equipo**: todas las fichas apiladas (sprite, tipos, 4 movimientos y estadísticas) y «+ Añadir Pokémon». Pulsando una ficha se entra a editarla.
- Buscadores al estilo de los teambuilders, iguales en la Pokédex y en el editor:
  - una fila por resultado con icono, nombre (lo que escribes sale resaltado), tipos y cada valor con su etiqueta encima (PS, Atq, Def, AtE, DfE, Vel y Total; o Potencia, Precisión y PP);
  - iconos de categoría: explosión (físico), ondas (especial) y espiral (estado);
  - barra «Ordenar» para ordenar por cualquier columna, ascendente o descendente;
  - descripción de todos los efectos de cada movimiento, y la prioridad si no es 0.
- Editor de equipo, como los teambuilders de los simuladores:
  - una **pestaña por Pokémon** del equipo y «+» para añadir (máximo 6);
  - una **ficha** con la casilla «Pokémon», las **4 casillas de movimiento** y las estadísticas;
  - **se busca desde la casilla**: al escribir en «Pokémon» la lista de abajo muestra especies; al escribir en una casilla de movimiento muestra el learnset de esa especie (`GET /dex/species/{id}/moves`) filtrado por lo escrito, con selectores de tipo y categoría;
  - al pulsar un resultado se coloca en esa casilla y el cursor salta a la siguiente casilla vacía;
  - si cambias de especie, se conservan los movimientos que también pueda aprender la nueva;
  - las casillas de movimiento rellenas muestran solo el nombre, con una × roja para quitarlo.
- **Guardar nunca hace perder nada**: valida antes de enviar con las mismas reglas que la API (1 a 6 Pokémon, sin especies repetidas, 4 movimientos distintos cada uno). Si algo no cumple, o la API lo rechaza (422 `invalid-pokemon-team`), no se guarda y te quedas en la misma pantalla con todos tus cambios; cada aviso lleva con un clic al Pokémon que tiene el problema. Al guardar un equipo nuevo sigues en la misma ficha en la que estabas.
- En las listas de resultados, el movimiento actual de la casilla aparece arriba en azul, separado del resto y sin repetirse en la lista; los ya elegidos en otras casillas salen sombreados en gris azulado, y los Pokémon que ya están en el equipo, recuadrados. Se ordena pulsando la cabecera de cada columna.
- Tras guardar, enseña las **estadísticas finales** que calcula la API.
- Avisa si sales con cambios sin guardar.

### Pokédex (pública, también sin cuenta)
- **Pokémon**: buscador por nombre y selector de tipo, con tabla de estadísticas base.
- **Movimientos**: buscador por nombre, selector de tipo y selector de categoría. Pulsando una fila se ven todos sus efectos explicados.
- **Ficha de cada Pokémon**: sprites animados de frente y de espaldas, su grito, barras de estadísticas y la lista filtrable de movimientos que aprende.
- Los filtros se guardan en la URL, así que se pueden compartir y el botón Atrás funciona.

### Combate
- **Presentación** al empezar, como en las consolas: el entrenador rival entra en su plataforma, aparecen las barras con las Poké Balls de cada equipo y el aviso «¡X quiere combatir!»; después el rival se retira y salen los Pokémon.
- **7 escenarios** (pradera, playa, cueva, nieve, atardecer, estadio y noche): cada combate usa uno al azar, siempre el mismo para ese combate aunque recargues.
- **Paneles laterales** como en los simuladores: a la izquierda tú (nombre, avatar, los iconos de tu equipo y tus Poké Balls) y a la derecha el rival (sus Pokémon ya vistos y sus Poké Balls). El equipo va en una cuadrícula de 3 columnas, una casilla por Pokémon: los ya vistos con su icono a tamaño real (resaltado el que está en combate, en blanco y negro si está debilitado) y los del rival que aún no han salido como una Poké Ball.
- Campo de batalla con el rival arriba (de frente) y tu Pokémon abajo (de espaldas, más grande y cortado por el borde inferior). Cada Pokémon se apoya en su plataforma: el front mide el aire transparente de cada sprite para que ninguno parezca flotar.
- Justo sobre la cabeza de cada Pokémon (se mide el sprite para colocarla), su nombre y su barra de vida; debajo de la barra, si los hay, su estado (QUE, PAR, DOR…), estados volátiles (Confusión, Drenadoras) y modificadores de estadísticas («×1,5 Def», «×0,67 Atq»). La placa está anclada sobre la cabeza: si aparecen estados crece hacia arriba y nunca tapa al Pokémon.
- Mientras se resuelve el turno, la última frase aparece en una barra de mensajes sobre el campo.
- **Animaciones** por evento, reproducidas en orden y en cola:
  - salida desde la Poké Ball, embestida al atacar y proyectil o aura del **color del tipo** del movimiento;
  - rótulo con el nombre del movimiento, parpadeo al recibir daño y «−35 %» flotante;
  - flechas al subir o bajar estadísticas, sacudida de pantalla en los golpes súper eficaces y caída al debilitarse;
  - los sprites alternan sus dos fotogramas, como animación en reposo.
- **Sonido**:
  - el **grito** de cada Pokémon al salir y al debilitarse, este más grave;
  - efectos de golpe (normal, súper eficaz y poco eficaz), fallo, subida y bajada de estadísticas, curación, crítico y estados;
  - fanfarria corta de victoria o derrota (no hay música de fondo).

  Los efectos se sintetizan en el navegador (Web Audio). Hay botón de sonido, control de volumen y velocidad de animación (normal, rápida o sin animación). Todo se recuerda entre visitas.
- **Registro del combate** a la derecha, con cabecera por turno y frases en español («¡Starmie rival usó **Blizzard**!», «¡Es súper eficaz!», «(Charizard ha perdido un 41 % de su vida)»…). La vida y el daño se muestran siempre en porcentaje, también los de tu Pokémon.
- **Fichas al pasar el ratón**: sobre un movimiento (tipo, categoría, potencia, precisión, PP, prioridad, objetivo y efectos), sobre un Pokémon de tu equipo (tipos, vida, estado y movimientos) y sobre los Pokémon del campo (tipos, vida, estado y modificadores).
- Tras elegir, los botones se sustituyen por la acción elegida y la espera («Charizard usará Body Slam.» / «Esperando a misty…»). La API no permite deshacer una acción enviada, así que no hay botón de cancelar. Al cambiar de Pokémon, el anterior vuelve a su Poké Ball («¡Charizard, vuelve!») antes de que salga el nuevo.
- **Decisiones**: bajo «Atacar», los 4 movimientos en una fila (nombre, tipo con su color y PP); bajo «Cambiar», tus Pokémon con icono, estado y barra de PS. Si no queda PP en ningún movimiento aparece **Forcejeo**. Hay botón para rendirse (con confirmación) y pantalla final de victoria, derrota o empate
- **Recarga segura**: tras un F5 se pide todo el historial (`events?after=0`) y se sigue donde estaba.

## 6. Cómo habla con la API

- **Base**: `/api/v1`. Todas las rutas están en `src/api/endpoints.ts`: una función por endpoint, 44 en total. Los tipos de `src/api/types.ts` se han escrito a partir de los DTO del backend.
- **Tokens**:
  - el access token (`accessToken`, 15 min) se guarda **solo en memoria**;
  - el `refreshToken` (7 días) se guarda en `localStorage` para sobrevivir a recargas.
- **Renovación (refresh de un solo vuelo)**. Si una petición devuelve 401, el cliente llama una vez a `POST /auth/refresh` y repite la petición. Si varias peticiones fallan a la vez, todas esperan al mismo refresh. Esto importa porque la API **rota** el refresh token: un segundo refresh con el token viejo cerraría la sesión. Si el refresh también falla, vuelve al login con el aviso «Tu sesión ha caducado».
- **Errores**: se leen como `ProblemDetail`:
  - `detail` como mensaje;
  - `invalidFields` / `invalidParams` bajo cada campo;
  - `errors` en los equipos;
  - `Retry-After` en 429 y 503.

  Aceptar o rechazar algo ya resuelto (404 o 409) se trata como «ya estaba resuelta» y se refresca la lista, sin mostrarlo como error.
- **Caché**: la Pokédex y los avatares son públicos y llevan `ETag`. El navegador los revalida solo (304), sin código adicional.
- **Combate**: se piden eventos cada 1 s (en pausa con la pestaña en segundo plano; si la API responde 429 o 503 se espera lo que diga `Retry-After`) con `GET /battles/{id}/events?after=<último seq>`. Al acabar cada tanda de animaciones se vuelve a leer `GET /battles/{id}`, que es la vista oficial: PS exactos, PP y si te toca actuar. La acción se envía con el `turn` actual (`POST /battles/{id}/actions` → 202).

## 7. Estructura

```
src/
  api/          client.ts (fetch, tokens, refresh, errores) · endpoints.ts · types.ts
  auth/         AuthContext.tsx (sesión: login, registro, logout, restaurar tras F5)
  components/   Layout (cabecera y avisos), tablas de la dex, modales, avisos, selector de equipo…
  pages/        Login, Inicio, Perfil, Entrenadores, Perfil público, Equipos, Editor, Pokédex, Ficha
  battle/       BattlePage (motor de reproducción y sondeo) · BattleField (campo y efectos)
                BattleControls · BattleLog · scene.ts (estado y textos) · audio.ts (efectos) · useEloChange.ts
                SoundSettings
  lib/          format.ts (nombres en español, colores de tipo, fechas, errores) · validation.ts
                sound.ts (gritos y volumen) · species.ts · hooks.ts
  styles.css    todos los estilos
```

## 8. Problemas frecuentes

| Síntoma | Causa y solución |
|---|---|
| «No se puede conectar con la API de DuelMon» | La API no está arrancada en `:8080` o PostgreSQL está parado. Arranca `docker compose up -d` y `./gradlew bootRun`. |
| No se ven sprites ni avatares | Las imágenes salen de `http://localhost:8080/static/...` (URL que devuelve la API). Comprueba que la API está en marcha y que `duelmon.app.base-url` es `http://localhost:8080`. |
| «Has hecho demasiadas peticiones» | Límite de la API: 5 logins o registros por minuto, 5 cambios de perfil por minuto y 20 búsquedas de entrenadores por minuto. Espera los segundos que indica. |
| No suena nada en el combate | Los navegadores bloquean el audio hasta el primer clic en la página. Pulsa cualquier botón del combate. Comprueba también que «Sonido: sí» está activo. |
| Errores de CORS en la consola | Solo pasan si sirves el front sin el proxy de Vite (sección 4). Añade el origen a `duelmon.cors.allowed-origins`. |
| `npm run dev` falla al arrancar | Versión de Node antigua. Hace falta 20.19 o superior. |

## 9. Créditos y límites

- El logo (`src/components/Logo.tsx`) es una versión simplificada en SVG del diseño de DuelMon: «Duel» en azul, «Mon» en morado y dos colas enfrentadas. Usa la fuente Arial Black si el sistema la tiene (Windows y macOS); si no, otra negrita.

- Los sprites, gritos y avatares los sirve la API desde su carpeta `static/`. Son arte de Nintendo / Game Freak: úsalo solo en la práctica, sin publicarlo.
- La interfaz está **inspirada** en los clientes de combate de escritorio, pero no usa su código, sus imágenes ni sus sonidos. Los efectos son originales y se generan en el navegador.
