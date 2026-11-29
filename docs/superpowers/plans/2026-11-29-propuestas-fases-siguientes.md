# Centro de propuestas de la IA — fases siguientes (§12 del diseño)

> Plan y decisiones de diseño de lo que el spec dejó para después. Se ejecuta en línea
> (executing-plans), con TDD, en `main` y **sin commits** (el usuario los pide).

**Goal:** terminar las fases de §12 del diseño: los tipos **prototipo** y **modelo nuevo**
con la vista de propuestas en `/app`, la **orden a Bachir** (propuesta y directa) y el
**MCP** para sesiones de Claude. Y dos cambios de pantalla pedidos el 2026-11-29.

**Spec:** `docs/superpowers/specs/2026-11-27-centro-de-propuestas-ia-design.md` (§12, §6.3, §8).

**Tech:** lo que ya hay (Spring Boot 3.5, JPA, Flyway, PWA React en `frontend/`). El MCP se
escribe a mano sobre Spring MVC (JSON-RPC por HTTP), sin dependencia nueva.

## Global Constraints

- Código, comentarios y pantallas en español. Sin commits.
- **Nada se escribe sin que una persona lo acepte**, con UNA excepción que decidió el
  usuario (§12.2): la **orden directa** a Bachir, con las cuatro condiciones de abajo.
- `modelos.*` no importa nada de `propuestas`: lo nuevo vive en `propuestas/**` y llama a
  `Modelos`, `Modificaciones`, `Documentos` y `Usuarios`.
- Migración nueva (`V20`), SQL del subconjunto común a H2 y PostgreSQL.
- Ningún test sale de la máquina ni fija un valor del yml.

## Decisiones de diseño (del asistente salvo donde dice «usuario»)

1. **Los tipos de la app de modelos se aceptan en `/app`, con usuario** (`TipoPropuesta.exigeUsuario()`).
   Prototipo, modelo nuevo y orden al taller escriben a nombre de alguien (`cambio_etapa`,
   `modificacion.creada_por`), y la pantalla del menú no tiene login. En `/propuestas`
   salen en la lista y su detalle enseña lo leído y un enlace a `/app/propuestas/{id}`;
   no se aceptan allí. `resuelta_por` se rellena desde ahora en `/app` y en el MCP.
2. **Prototipo y modelo nuevo son dos tipos con una base común** (`TipoModelo`): cada uno
   estrena su fila en los ajustes de la IA (el usuario pidió elegir modelo por tipo).
   `PROTOTIPO` nace en etapa Prototipo; `MODELO_NUEVO`, en Muestras; la etapa se puede
   cambiar en el formulario.
3. **Java decide** (el modelo solo copia texto): qué **cliente** es (solo la clave o el
   nombre exactos del catálogo), qué **temporada** (solo una guardada de ese cliente, por
   su nombre exacto) y si el **modelo ya existe** (cliente + referencia, o cliente +
   nombre de prototipo + temporada). Si existe, aceptar **no lo toca**: solo le añade la
   ficha técnica y las fotos elegidas.
4. **La piel y el color que diga la ficha se enseñan pero no se guardan**: `modelo` no
   tiene dónde. Quedan en la propuesta y en el PDF.
5. **Las candidatas a foto de un modelo incluyen las páginas pintadas** del PDF
   (`fotosDePaginas()`): muchas fichas técnicas son dibujo vectorial.
6. **Orden a Bachir, propuesta**: el modelo copia el texto de la orden y propone un
   título; Java identifica el modelo (uno solo que case exacto por referencia o nombre
   de prototipo; si hay varios o ninguno, se elige a mano). En `/app` el despacho añade
   la **nota de voz**, elige el **puesto en la cola** y acepta (usuario).
7. **Orden directa** (usuario; condiciones del spec): solo con su frase clave explícita
   como primera línea de lo que escribe la persona (`orden directa`, `orden directa a
   bachir`, `directa a bachir`, `directo a bachir`), solo por correo de un usuario
   validado, **sin IA**: el texto es literal, el título es su primera línea, el modelo
   lo identifica Java buscando en el texto la referencia de un modelo existente (uno y
   solo uno), entra **al final de la cola y nunca urgente**. Si falla cualquier
   condición no se pierde: queda como propuesta normal con el motivo a la vista.
   Queda en el historial como propuesta ya aceptada, a nombre de quien la mandó.
8. **MCP**: un punto `POST /mcp` dentro del mismo jar (JSON-RPC, respuestas JSON, sin
   estado), solo alcanzable desde la red local. Se entra con un **token por usuario y
   PC** que genera el admin en la pestaña «Usuarios» (se enseña una vez; en la base solo
   su SHA-256). Herramientas: `buscar_modelos`, `buscar_pieles`, una `proponer_<tipo>`
   por tipo registrado (su esquema es el del tipo), `ver_propuesta`, `aceptar_propuesta`
   y `descartar_propuesta`. **Proponer no gasta API**: quien lee es la sesión de Claude;
   Java casa igual que siempre. `aceptar_propuesta` solo acepta propuestas creadas por
   ese mismo usuario desde Claude (canal `CLAUDE`), nunca las del correo. Sin
   documentos en esta fase: el PDF se añade después desde la ficha.
9. **El login de Microsoft (§12.4) no se hace aquí**: es otro proyecto (rama
   `login-microsoft`), depende de Entra y del servidor.

## Contrato servidor ↔ PWA (lo que consume `frontend/`)

Todo bajo `/api/propuestas`, rol DESPACHO o ADMIN, errores `{mensaje}` con 400/409.

- `GET /api/propuestas` → `{pendientes: Item[], resueltas: Item[]}` (solo tipos de la app).
  `Item = {id, tipo, nombreTipo, titulo, estado: 'PENDIENTE'|'ACEPTADA'|'DESCARTADA', creada,
  resueltaEn, resueltaPor, canal: 'FICHERO'|'CORREO'|'CLAUDE', solicitante, asunto,
  avisosARevisar, enlace}`. `enlace` es la ruta de lo creado (`/app/modelos/12`) o null.
- `GET /api/propuestas/resumen` → `{pendientes: number}`.
- `GET /api/propuestas/{id}` → `{propuesta: Item, datos: object, avisos: [{campo, texto,
  revisar}], documentos: [{id, nombre, mime, tamano}], opciones: object, texto, instruccion}`.
  - `PROTOTIPO` / `MODELO_NUEVO`: `datos = {cliente, referencia, nombrePrototipo, nombre,
    temporadaId, temporadaLeida, clienteLeido, tipoArticulo, etapa, piel, color,
    comentarios, modeloId}`; `opciones = {clientes: [{clave, nombre}], temporadas:
    [{id, cliente, temporada}], tiposArticulo: [{clave, texto}], etapas: [{clave, texto}],
    existente: {id, texto} | null}`.
  - `ORDEN_TALLER`: `datos = {modeloId, modeloLeido, clienteLeido, titulo, texto,
    razones: string[], urgente, antesDe, fechaObjetivo}`; `opciones = {candidatos: [{id,
    texto}], razones: [{clave, texto}], cola: [{id, puesto, titulo}], modelo: {id, texto} | null}`.
- `POST /api/propuestas/{id}/aceptar` (multipart): `datos` (JSON, texto), `fotos` (claves
  de candidatas, repetido), `nota` (fichero de audio, opcional), `duracionSeg`. → `{enlace}`.
  409 con `{mensaje, recargar: true}` si lo que hay ha cambiado (se guarda lo tecleado).
- `POST /api/propuestas/{id}/descartar` JSON `{motivo}` → 204.
- `GET /api/propuestas/buscar-modelos?texto=` → `[{id, texto}]` (para elegir modelo a mano).
- Documentos y candidatas a foto: se reutilizan las rutas abiertas del menú, mismo origen:
  `GET /propuestas/documento/{id}`, `GET /propuestas/{id}/candidatas` →
  `[{clave, url, ancho, alto, origen}]`.
- Tokens de Claude (solo ADMIN): `GET /api/propuestas/tokens` → `[{id, usuarioId,
  usuario, nombre, creado, ultimoUso, revocado}]`; `POST` JSON `{usuarioId, nombre}` →
  `{id, token}` (el token solo sale aquí); `DELETE /api/propuestas/tokens/{id}` → 204.

## Review Focus

- Una orden directa cuyo texto nombra dos modelos, o ninguno → no se envía; queda propuesta.
- La frase de orden directa dentro del material reenviado (no escrita por la persona) → no cuenta.
- Aceptar un tipo de la app sin usuario (desde `/propuestas`) → se rechaza.
- `aceptar_propuesta` por MCP sobre una propuesta que no creó ese usuario → se rechaza.
- Un token revocado o de un usuario desactivado → 401 en la petición siguiente.

## Tareas

1. **Pantallas pedidas** — estrella de siete puntas en la cabecera del menú con contador
   rojo; ajustes de la IA como enlace con rueda. Tests: `PropuestasControllerTest`, `RutasTest`.
2. **V20 y contrato** — `V20__propuestas_fases_siguientes.sql` (`entrada_propuesta.solicitante_id`,
   `.directa`; tabla `token_claude`); `tipo/QuienAcepta`, `Extra`, `ContextoAceptar`,
   `Directo`; métodos por defecto en `TipoPropuesta`; `Propuestas.aceptar/descartar` con
   quién; `NuevaEntrada` con `solicitanteId` y `directa`. Tests: `MigracionPropuestasV20Test`,
   `PropuestasTest`.
3. **Prototipo y modelo nuevo** — `propuestas/modelos/TipoModelo`, `TipoPrototipo`,
   `TipoModeloNuevo`; candidatas con páginas. Tests: `TipoModeloTest`, `TiposRegistradosTest`.
4. **Orden a Bachir** — `propuestas/modelos/TipoOrdenTaller` (propuesta y `directo`);
   `ProcesadorEntradas` y `CanalCorreo` con la frase directa; respuesta del correo.
   Tests: `TipoOrdenTallerTest`, `ProcesadorEntradasTest`, `CanalCorreoTest`.
5. **API de `/app`** — `propuestas/api/PropuestasApiController`; el detalle del menú para
   tipos de la app. Tests: `PropuestasApiControllerTest` (incluye 401 sin sesión).
6. **MCP** — `propuestas/mcp/TokenClaude`, `TokensClaude`, `ServidorMcp`, `HerramientasMcp`;
   tokens en la API. Tests: `ServidorMcpTest`, `TokensClaudeTest`.
7. **PWA** — pestaña «Propuestas» del despacho con contador, lista y detalle por tipo;
   tokens de Claude en «Usuarios». Tests: Vitest de funciones puras (`comun/propuestas.test.ts`).
8. **Cierre** — reglas, README (cómo conectar Claude), spec §0 y §12; suite completa;
   recorrido con navegador; revisión independiente y su pase de arreglos.
