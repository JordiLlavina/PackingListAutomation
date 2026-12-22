# Packing List Automation

Generador de packing lists en Excel para los clientes de Punto Tres (proveedor de marroquinería). A partir de un **JSON de envío** — pegado a mano o **extraído de fotos/PDFs de las hojas manuscritas del almacén** con la API de Anthropic — asigna palets, infiere los pesos que faltan y genera un `.xlsx` por grupo rellenando la **plantilla real de cada cliente** con Apache POI.

Alrededor de ese flujo central hay tres salidas más:

- **Volcado de albarán para el ERP** (un excel con las líneas del envío).
- **Etiquetas de caja y de palet** (AMI y APC), con códigos de barras EAN-13 y Code 128.
- Dos flujos independientes del envío: **etiquetas de artículo** (desde el excel de pedido del cliente) y **procesado de escandallos ICSUITE** (excels del ERP → un libro con una hoja por escandallo).
- **Hoja de info de embalaje para el taller** (`/info-embalaje`): un A4 en Word por artículo, con caja, destinaciones y pedidos sacados del excel de pedido, reparto y comentarios tecleados y un QR al vídeo de embalaje; se guarda para volver a descargarla o importarla (`/info-embalaje/antiguos`), y los comentarios tipo se mantienen en `/comentarios-embalaje`.

Dentro del mismo jar vive además una **segunda aplicación, la de modelos y modificaciones** (`/app/`): una PWA para tablet y PC con la que el taller avisa con fotos y notas de voz de los cambios que hace en un modelo y recibe órdenes de despacho, con etapas de cada modelo (prototipo, SMS, producción, inactivo), fusión de prototipos con la referencia del pedido, transcripción, avisos push, recordatorios y etiqueta de patrones con QR. Diseño en [docs/superpowers/specs/2026-11-08-modelos-y-modificaciones-design.md](docs/superpowers/specs/2026-11-08-modelos-y-modificaciones-design.md); lo que hay que saber para tocarla, en su sección de [CLAUDE.md](CLAUDE.md).

Todo lo demás se maneja desde un asistente web (Spring Boot + Thymeleaf). Código y documentación en **español** (nombres de clases en inglés; javadoc, comentarios y UI en español).

## Requisitos

- **Java 21** (probado con Temurin 21)
- **Maven 3.9+**
- *(Opcional)* Variable de entorno `ANTHROPIC_API_KEY` — solo para el modo CLAUDE de la pantalla de entrada (extracción desde fotos/PDFs). Sin ella la aplicación arranca igual y el resto de modos funciona.
- **No hace falta Node**: la PWA de modelos (`frontend/`) la construye Maven con `frontend-maven-plugin`, que se baja su propio Node a `frontend/node/` la primera vez (no entra en el repo).

Dependencias clave (las versiones las gestiona el parent de Spring Boot salvo donde se indica, ver [pom.xml](pom.xml)):

| Dependencia | Para qué |
|---|---|
| Spring Boot 3.5 (web, thymeleaf, validation) | Asistente web y formularios |
| Apache POI 5.4 (`poi-ooxml`) | Leer/escribir los `.xlsx` |
| Jackson | Parseo del JSON de envío |
| SDK Java de Anthropic | Extracción desde fotos/PDFs |
| Barcode4J | Códigos de barras de las etiquetas |
| Spring Security | Usuarios, roles y dispositivos de la app de modelos (solo protege `/app`, `/api` y `/m`) |
| `nl.martijndwars:web-push` + BouncyCastle | Avisos push (VAPID) de la app de modelos |
| Apache PDFBox | Sacar las imágenes de los PDF de un modelo |
| React + Vite + TypeScript (`frontend/`) | La PWA de modelos, compilada por Maven y servida en `/app/` |

## Puesta en marcha en local desde cero

```bash
# 1. Clonar
git clone git@github.com:JordiLlavina/PackingListAutomation.git
cd PackingListAutomation

# 2. Comprobar el entorno
java -version    # debe ser 17
mvn -version     # 3.9+

# 3. Compilar y pasar la suite de tests
mvn test

# 4. Levantar el asistente web
mvn spring-boot:run
```

Con el servidor levantado, abrir **http://localhost:8080** (redirige al menú `/menu`). Desde ahí:

- `/packing-list` — asistente de packing lists en 3 pantallas: **entrada** (pegar JSON o subir fotos/PDFs) → **revisión** (avisos y tabla editable) → **resultados** (descarga individual, ZIP, volcado ERP y etiquetas de caja).
- `/etiquetas-articulo` — menú de etiquetas de artículo: `/etiquetas-articulo-produccion` (a partir del excel de pedido, sin envío), SMS y prototipos todavía en desarrollo.
- `/clickup` — escandallos ICSUITE para ClickUp (sin envío ni cliente).
- `/app/` — la app de modelos y modificaciones. Pide entrar: el primer arranque con la base vacía crea el usuario `admin` con la contraseña de `MODELOS_ADMIN_PASSWORD` (en PowerShell, `$env:MODELOS_ADMIN_PASSWORD = "..."` antes de `mvn spring-boot:run`); sin ella nadie puede entrar en `/app/`, y el resto del programa sigue igual. Todos entran con usuario y contraseña; el del taller se queda dentro de cada aparato (tablet y móvil) un año. Los usuarios y esos aparatos se gestionan en la pestaña «Usuarios», que solo ve el rol ADMIN. La cámara, el micrófono y el push solo funcionan en HTTPS o en `localhost`: para probarlos desde una tablet de la red, en su Chrome `chrome://flags/#unsafely-treat-insecure-origin-as-secure` con `http://<ip-del-pc>:8080`.

Para usar el **modo CLAUDE** (fotos/PDFs → JSON) hay que exportar la clave antes de arrancar. En PowerShell:

```powershell
$env:ANTHROPIC_API_KEY = "sk-ant-..."   # solo esta sesión de terminal
mvn spring-boot:run
```

(`setx ANTHROPIC_API_KEY "sk-ant-..."` la deja persistente para terminales nuevos.)

> ⚠️ **Windows**: matar `mvn spring-boot:run` con Ctrl+C no siempre mata el proceso `java` hijo y el puerto 8080 queda ocupado. Liberarlo: `netstat -ano | findstr :8080` y `taskkill /F /PID <pid>`.

### Prueba manual sin web

```bash
mvn -q compile exec:java
```

Ejecuta [Main.java](src/main/java/com/puntotres/packinglist/Main.java) con el JSON de prueba [packing_list_ami_test.json](src/main/resources/client-packinglist/packing_list_ami_test.json) y deja los excels en `target/`. Se mantiene a propósito como prueba manual rápida del pipeline.

### Tests

```bash
mvn test                                          # toda la suite (Java y Vitest de la PWA)
mvn test -Dtest=PackingListGenerationServiceTest  # una clase
mvn test -Dskip.frontend=true                     # solo Java: sin Node, npm ci ni build de la PWA (~30 s menos)
mvn verify -Pe2e                                  # recorrido de humo de la PWA con Playwright (la 1ª vez se baja Chromium)
```

En **PowerShell**, una opción `-D` con un punto va entre comillas (`mvn test "-Dskip.frontend=true"`): sin ellas PowerShell la parte por el punto y Maven contesta `Unknown lifecycle phase ".frontend=true"`.

El test end-to-end `flujoCompletoGeneraExcelsAbribles` deja excels reales en `target/` para inspección manual, y `EscandallosFlujoRealTest` deja `target/Escandallos ICSUITE.xlsx`.

## Distribuir la aplicación: un `.jar` para otro ordenador

> Para instalarlo **como servicio en el servidor Linux** de Puntotres (systemd, variables de entorno, claves, actualizaciones y copias), ver [INSTALACION-SERVIDOR.md](INSTALACION-SERVIDOR.md).

El proyecto empaqueta un **jar ejecutable** con el servidor web embebido, todas las dependencias y todos los recursos dentro (plantillas Excel de packing list y de etiquetas, vistas Thymeleaf, CSS y el propio `application.yml`). En el ordenador de destino **no hace falta Maven, ni el código fuente, ni copiar las plantillas aparte**: solo Java y ese fichero.

### 1. Construirlo (en el ordenador de desarrollo)

```bash
mvn clean package               # compila, pasa la suite de tests y empaqueta
mvn clean package -DskipTests   # solo empaquetar, si los tests ya están pasados
```

Deja dos ficheros en `target/`:

| Fichero | Qué es |
|---|---|
| `packing-list-ami-1.0.0-SNAPSHOT.jar` (~69 MB) | **El que hay que copiar**: ejecutable, con las dependencias dentro |
| `packing-list-ami-1.0.0-SNAPSHOT.jar.original` (~0,6 MB) | El jar "fino" anterior al *repackage* de Spring Boot; **no arranca solo** |

El nombre sale del `artifactId` + `version` del [pom.xml](pom.xml): al cambiar la versión ahí cambia el nombre del fichero.

### 2. Preparar el ordenador de destino

- Instalar **Java 21 o superior** — basta un JRE, no hace falta el JDK ni Maven (probado con Temurin 21). Comprobar con `java -version`.
- Copiar el `.jar` a una carpeta cualquiera, por ejemplo `C:\PackingList\`.

### 3. Arrancarlo

```powershell
java -jar packing-list-ami-1.0.0-SNAPSHOT.jar
```

y abrir **http://localhost:8080**. Variantes habituales:

```powershell
java -jar packing-list-ami-1.0.0-SNAPSHOT.jar --server.port=8081   # si el 8080 está ocupado
$env:ANTHROPIC_API_KEY = "sk-ant-..."                              # antes de arrancar, para el modo CLAUDE
```

Sin `ANTHROPIC_API_KEY` la aplicación arranca igual y todo funciona menos la extracción desde fotos/PDFs.

La ventana de consola tiene que quedarse abierta: cerrarla para el servidor (Ctrl+C también). Para el ordenador del almacén, un `.bat` al lado del jar ahorra teclear:

```bat
@echo off
cd /d "%~dp0"
java -jar packing-list-ami-1.0.0-SNAPSHOT.jar
pause
```

Los excels generados se sirven al navegador y se descargan a la carpeta de descargas del usuario. Lo único que la aplicación escribe en disco es su base de datos, en la carpeta `datos/` junto al jar: las taras, las temporadas con sus excels y el catálogo de modelos (cartones, unidades por caja, pieles, colores y fotos). Copiar esa carpeta es llevarse todo lo aprendido a otro ordenador. El esquema lo crea Flyway al arrancar; una base de una versión anterior a Flyway no arranca y hay que apartarla.

**Antes de arrancar por primera vez la versión con la app de modelos, copiar la carpeta `datos/`**: su migración (la V4) rehace la tabla `modelo` y recoloca sus hijos, y H2 confirma cada cambio de esquema según lo hace, así que un fallo a medias no se deshace solo.

### 4. Cambiar la configuración sin recompilar

El `application.yml` **sigue estando dentro del jar** y sigue siendo el que manda por defecto: el jar arranca solo, sin ningún fichero al lado. Lo que hace Spring Boot es leer *además* un `application.yml` que esté **junto al jar** (o en una subcarpeta `config/`) y **fusionar los dos, propiedad a propiedad**, ganando el de fuera. No es "o uno u otro": el de fuera no sustituye al de dentro, solo añade lo que no está y pisa lo que repite.

**Los clientes de plantilla genérica ya no van aquí**: se dan de alta, se corrigen y se eliminan en la pantalla **Clientes** del menú (`/clientes`), y viven en la base de datos. En el yml solo quedan AMI y APC, que tienen su packing list programado. Las taras también se pesan en su pantalla (`/taras`); el yml solo las siembra la primera vez.

Lo que sí sigue en el yml se cambia sin volver a compilar con un fichero que solo tenga lo nuevo, por ejemplo los separadores de cartón:

```yaml
# application.yml junto al jar: solo lo que se añade o se cambia
packing-list:
  separadores-carton:
    peso-kg: 0.09
```

Y para **cambiar** algo que ya existe basta con nombrar el campo concreto: un fichero externo con solo

```yaml
packing-list:
  clientes:
    "[APC]":
      nombre: A.P.C. (nombre nuevo)
```

cambia el nombre de APC en el desplegable y le deja intactos su `plantilla`, su `pedido-cliente`, sus destinaciones y sus destinos hijo, que se siguen leyendo de dentro del jar.

> ⚠️ La única excepción son las **listas**: si el fichero externo define una (`destinos-hijo`, las destinaciones de APC...), sustituye a la de dentro **entera**, no se suman los elementos. Si tocas una lista, cópiala completa desde el [application.yml interno](src/main/resources/application.yml).

### Alternativa: no copiar el jar, compartir el que ya está corriendo

El servidor escucha en todas las interfaces de red, así que desde otro ordenador de la misma red se entra en `http://<IP-del-ordenador>:8080` (abriendo antes el puerto 8080 en el firewall de Windows). Ojo: **la aplicación no tiene usuarios ni contraseña**, así que solo dentro de la red de la empresa.

## Estructura del proyecto

```
src/main/java/com/puntotres/packinglist/
    Main.java                        Prueba manual: JSON de envío → excels en target/
    PackingListApplication.java      Arranque Spring Boot
    PackingListData.java             Vocabulario de la plantilla Excel de un cliente
    AmiExcelBuilder.java, AmiLayout.java   Builder de la plantilla AMI (formato propio del cliente)
    model/                           Dominio: EnvioInput (calco del JSON), CajaData/CajaFisica,
                                     DestinoData, PaletData, DatosEnvio, VolcadoErpData...
    service/                         Pipeline del envío: importación, destinos padre de APC,
                                     asignación de palets, completado de pedido APC, inferencia
                                     de pesos, generación de excels (AMI/APC/genérico), Livraison
                                     code, volcado ERP, extracción con Claude y su validación
    service/etiquetas/               Etiquetas de caja y de palet (AMI y APC) + códigos de barras
                                     y piezas compartidas con las etiquetas de artículo
    service/etiquetasarticulo/       Etiquetas de artículo (flujo independiente; solo AMI)
    service/escandallos/             Escandallos ICSUITE (flujo totalmente independiente)
    web/                             Asistente de 3 pantallas; estado del envío en sesión HTTP
                                     (EnvioEnCurso), tabla de revisión compactada
    config/                          Taras, catálogo de clientes (ClientesProperties),
                                     TipoPlantilla (AMI, APC, GENERIC)
    modelos/                         La app de modelos y modificaciones: persistence, service
                                     (+ transcripcion), api (JSON bajo /api, /m/{id}, la PWA en
                                     /app) y seguridad (Spring Security solo para lo suyo)

frontend/                            La PWA de modelos (React + Vite + TypeScript): src/taller,
                                     src/despacho, src/entrada, src/comun, sw.ts; e2e/ con el
                                     recorrido de humo de Playwright (mvn verify -Pe2e)

src/main/resources/
    application.yml                  Taras por tamaño de caja + catálogo de clientes + límites
                                     de subida + hash de estáticos
    client-packinglist/              Plantillas Excel de packing list (AMI bags/belts, APC, genérica)
    client-labels/                   Plantillas de etiquetas de caja (AMI y las 5 de APC)
    templates/, static/              Vistas Thymeleaf y CSS
```

**Multi-cliente**: `GeneradorPackingListCliente` es la interfaz; `AmiExcelBuilder`, `ApcExcelBuilder` y `GenericoExcelBuilder` la implementan y `PackingListGenerationService` despacha según la plantilla del cliente. **Añadir un cliente de plantilla GENERIC se hace en la pantalla `/clientes`** (nombre legal + dirección de entrega), sin tocar Java ni el yml.

## Formato del JSON de envío

```json
{
  "cliente": "AMI",
  "destinos": [
    {
      "destino": "PARIS",
      "palets": [ { "palet": 1, "cajaInicio": 1, "cajaFin": 12 } ],
      "referencias": [
        {
          "referencia": "USL728.AL217.001", "color": "NOIR",
          "medidaCaja": "60x40x40", "pedido": "07685", "cantidadTotal": 1597,
          "cajas": [
            { "cajaInicio": 1, "cajaFin": 30, "unidadesPorCaja": 50 },
            { "caja": 31, "unidades": 50 }
          ]
        }
      ]
    }
  ]
}
```

- Las cajas admiten dos formas: rango (`cajaInicio`/`cajaFin`/`unidadesPorCaja`) o caja suelta (`caja`/`unidades`).
- `medidaCaja` en formato `LxWxH` en **centímetros**. Puede faltar (no bloquea: la caja no suma volumen y el desglose la rotula `?`).
- Los pesos normalmente **no vienen en el JSON** y se infieren con las taras de `application.yml`. Una caja puede traer `pesoBruto` (kg) opcional cuando la hoja lo indica; el neto nunca viene.
- El JSON extraído por Claude añade dos campos que el pegado a mano no suele traer: `avisos` (dudas de lectura) y `resumenPalets` (recuentos declarados en la hoja, que se contrastan con lo extraído).

El detalle de qué campos usa cada cliente está en [docs/Packing Lists/campos-json-por-cliente.md](docs/Packing%20Lists/campos-json-por-cliente.md).

## Configuración (`application.yml`)

- **Taras por tamaño de caja** (`packing-list.taras`): kg del embalaje vacío por clave `LxWxH`. **Un tamaño de caja nuevo es una línea aquí**, sin tocar código. Las claves se normalizan (`"60X40X40 "` casa con `"60x40x40"`). Es un dato del almacén, no una constante: los tamaños aún sin pesar están puestos a `0.01`.
- **Catálogo de clientes** (`packing-list.clientes`): nombre, plantilla (AMI/APC/GENERIC), y por cliente lo suyo — si sube excel de pedido (`pedido-cliente`), las destinaciones de APC con sus direcciones, abreviaturas del Livraison code y destinos hijo.
- Límites de subida multipart (las fotos del móvil superan el 1MB por defecto de Spring) y hash del contenido en los nombres de los estáticos (sin él, el navegador reutiliza el CSS viejo tras cada cambio).

La única variable de entorno del packing list es `ANTHROPIC_API_KEY` (opcional, ver arriba).

La app de modelos y modificaciones (bloque `modelos` del yml: tipos de cambio, destinos de aplicación y plazos de los recordatorios) lee las suyas, todas opcionales; sin ellas la función correspondiente queda apagada y la aplicación lo dice. **Despliegue**: nginx con certificado en `https://modelos.puntotres.com` reenvía todo a `127.0.0.1:8080` y manda `/` a `/app/` (la app vieja sigue en `/menu`); el detalle —DNS, certificado, `nginx.conf`, cortafuegos, tablet y las dos líneas `server.*` comentadas del yml que se activan cuando nginx esté delante— está en [la guía para el informático](docs/Modelos/modelos.puntotres.com%20-%20guia%20para%20el%20informatico.md).

- `MODELOS_URL_PUBLICA` — dirección pública con la que se llega a la app (la del QR de cada modelo; por defecto `http://localhost:8080`, así que en producción es obligatoria: un QR impreso con la de desarrollo no lleva a ningún sitio).
- `MODELOS_ADMIN_PASSWORD` — contraseña del usuario `admin`, que se crea solo en el primer arranque sin ningún usuario; después la variable sobra (la contraseña se cambia en la pestaña «Usuarios» de `/app/`, que es también donde se dan de alta los usuarios y se revocan los aparatos del taller).
- `MODELOS_VAPID_PUBLIC` / `MODELOS_VAPID_PRIVATE` — claves VAPID del Web Push; sin las dos no hay avisos al móvil. Se generan una vez por instalación (cambiarlas deja sin avisos a todos los navegadores suscritos hasta que los vuelvan a activar) con `mvn -q test-compile exec:java "-Dskip.frontend=true" "-Dexec.classpathScope=test" "-Dexec.mainClass=com.puntotres.packinglist.modelos.GenerarClavesVapid"` (las comillas hacen falta en PowerShell), que escribe las dos líneas listas para copiar.
- `MODELOS_VAPID_ASUNTO` — el `mailto:` que acompaña a las claves VAPID.
- `AZURE_SPEECH_KEY` / `AZURE_SPEECH_REGION` — transcripción de las notas de voz (la región por defecto es `westeurope`).

**Propuestas de la IA** (`/propuestas`, bloque `propuestas` del yml): se reenvía un correo a un buzón reservado o se suelta un PDF en la pantalla, la IA propone y una persona acepta. Lee con `ANTHROPIC_API_KEY`, la misma clave del packing list; sin ella todo se guarda igual y se rellena a mano. El canal de correo necesita un buzón compartido de Microsoft 365 y cuatro variables, que entrega el informático siguiendo [su guía](docs/Propuestas%20IA/buzon%20de%20propuestas%20y%20Microsoft%20-%20guia%20para%20el%20informatico.md); sin las cuatro, la entrada por correo arranca apagada y la bandeja lo dice:

- `BUZON_TENANT_ID` — id del directorio de Microsoft Entra.
- `BUZON_CLIENT_ID` / `BUZON_CLIENT_SECRET` — la aplicación registrada con permiso sobre ese buzón y su secreto. **El secreto caduca**: cuando pase, la bandeja de propuestas lo dice en rojo («La entrada por correo está fallando…»); nadie recibe un correo avisando.
- `BUZON_DIRECCION` — la dirección del buzón (la que decida la empresa).

Solo se acepta el correo de un usuario **activo de despacho o admin** de la app de modelos, y por la dirección que tenga puesta en la pestaña «Usuarios» de `/app/`: quien vaya a reenviar tiene que estar dado de alta allí con su correo.

**Qué se puede proponer.** Cuatro cosas: una **ficha de piel** (se acepta en `/propuestas`), y un **prototipo**, un **modelo nuevo** y una **orden a Bachir**, que se aceptan en la pestaña «Propuestas» de la app de modelos (`/app`), con usuario, porque quedan a nombre de alguien. Al reenviar un correo, la primera línea de lo que escribas encima fija el tipo sin preguntar a la IA: `piel`, `prototipo`, `modelo nuevo`, `orden a bachir`. La bandeja se abre desde la estrella de arriba a la derecha del menú, que lleva en rojo cuántas esperan.

**Orden directa a Bachir.** Si la primera línea de un correo nuevo, o de lo que escribas encima de un reenvío, es `orden directa` (o `orden directa a bachir`, `directa a bachir`, `directo a bachir`), la orden **se envía sin pasar por la bandeja**: sin IA, con tu texto tal cual, al final de la cola del taller y nunca como urgente. Solo vale por correo de un usuario de despacho, y solo si en el texto aparece la **referencia** de **un modelo y solo uno** (`Cambiar la cremallera del ULL027 por una dorada`; vale también `ULL027.AL0103`). Un prototipo que solo tiene nombre (`PROTO A`) no se identifica así: su orden queda como propuesta. Si no se puede (no nombra ningún modelo, nombra dos…), no se pierde: queda como propuesta y el correo de respuesta dice por qué.

**Claude en un PC (MCP).** Una sesión de Claude Code de un PC de la oficina puede buscar modelos y pieles y **proponer** altas hablando con el programa; al confirmarlo tú en la conversación, la propuesta se acepta a tu nombre. El admin crea un token por persona y PC en `/app` → «Usuarios» → «Claude en un PC» (se enseña una sola vez) y en ese PC se ejecuta el comando que da la pantalla:

```bash
claude mcp add --transport http --scope user puntotres http://<servidor>:8080/mcp --header "Authorization: Bearer <token>"
```

**`--scope user` es imprescindible**: sin él el servidor queda solo para la carpeta donde se ejecutó el comando y no aparece en los chats abiertos desde otra. `claude mcp list` debe dar `puntotres … √ Connected`. Si `claude` no se reconoce tras instalarlo en Windows, falta `%USERPROFILE%\.local\bin` en el PATH del usuario (y abrir una terminal nueva).

Se usa desde **Claude Code** (terminal, VS Code o la pestaña «Code» de la app de escritorio). El chat normal de la app de escritorio y claude.ai **no**: conectan desde los servidores de Anthropic, que no llegan a la red local.

Solo funciona desde la red local y no gasta API (quien lee es la propia sesión de Claude). Los ficheros no viajan por el MCP: `proponer_*` devuelve una dirección de subida con el comando `curl` para mandar la ficha técnica y las fotos desde el PC (`subir_documentos` da otra; caduca a las 2 horas). Se apaga con `propuestas.mcp.activo: false`. Probado con un Claude Code de verdad en diciembre de 2026: conexión y `buscar_modelos`; las herramientas que proponen y aceptan aún no se han estrenado con datos reales.

**Añadir un modelo de IA** a los que se pueden elegir en `/propuestas/ajustes` es una entrada más en `propuestas.modelos` (id de la API, nombre y precio en dólares por millón de tokens de entrada y de salida) y reiniciar; antes de elegirlo conviene pasarlo por «Probar modelos» en esa misma pantalla, porque un modelo nuevo puede no aceptar la petición que hace el programa. Los precios de ese bloque son los de noviembre de 2026 y hay que actualizarlos cuando cambien: de ellos sale el coste que enseña la pantalla.

Si la aplicación corre desde un `.jar` en otro ordenador, estos ajustes se pueden cambiar sin recompilar con un `application.yml` junto al jar: ver [Distribuir la aplicación](#distribuir-la-aplicación-un-jar-para-otro-ordenador).

## Los JSON de ejemplo son inventados

Los `envio-*.json` de [src/test/resources/ejemplos/](src/test/resources/ejemplos/README.md), el `packing_list_ami_test.json` del `Main` y los JSON recortados en los documentos de `docs/` son **fixtures generados por IA**: envíos escritos a ojo, sin conocer la realidad del almacén, para ejercitar el flujo y hacer pruebas visuales. **No son datos de ningún cliente** y no hay que deducir de ellos cómo son los datos reales.

Los únicos **datos reales** de cliente son los dos excels de pedido: `docs/Etiquetas cajas/AMI documentos test/EAN PUNTOTRES H26.xlsx` (AMI) y `docs/Etiquetas cajas/APC documentos test/APC_PEDIDO_FALL26.xlsx` (APC), ambos copiados a `src/test/resources/ejemplos/`. De los demás `.xlsx` de [docs/](docs/) lo real es la **maquetación**, no el contenido.

## Plantillas de cliente

Las plantillas de packing list viven en `src/main/resources/client-packinglist/` y las de etiquetas en `src/main/resources/client-labels/`. Todas tienen filas modelo y coordenadas de las que dependen sus builders:

> ⚠️ **No editar la fila modelo ni los encabezados de una plantilla sin revisar su builder** (`AmiExcelBuilder`/`AmiLayout`, `ApcExcelBuilder`, `GenericoExcelBuilder`; para etiquetas `AmiEtiquetaLayout` y `ApcEtiquetaLayout`, con tests que anclan las coordenadas).

## Documentación relacionada

- [CLAUDE.md](CLAUDE.md) — **la referencia más completa y al día** del proyecto: arquitectura, decisiones y trampas conocidas.
- [ARCHITECTURE.md](ARCHITECTURE.md) — recorrido interno del pipeline de dominio. ⚠️ Parcialmente desactualizado (no cuenta la web, la extracción ni los builders nuevos; lo que cuenta del pipeline sigue siendo válido).
- [ESTADO_ANTES_VACACIONES.md](ESTADO_ANTES_VACACIONES.md) — foto del estado del proyecto a 2026-08-08.
- [docs/superpowers/specs/2026-11-01-catalogo-modelos-design.md](docs/superpowers/specs/2026-11-01-catalogo-modelos-design.md) — el catálogo de modelos (pantalla `/catalogo`), la memoria única de la que leen el taller y el corte.
- [docs/superpowers/specs/2026-11-08-modelos-y-modificaciones-design.md](docs/superpowers/specs/2026-11-08-modelos-y-modificaciones-design.md) — la app de modelos y modificaciones (`/app/`); su maqueta clicable está en `docs/Modelos/maqueta-tablet.html` y lo que hay que pedir a informática, en [la guía para el informático](docs/Modelos/modelos.puntotres.com%20-%20guia%20para%20el%20informatico.md).
- [INSTALACION-SERVIDOR.md](INSTALACION-SERVIDOR.md) — instalación en el servidor Linux como servicio de systemd, variables de entorno y actualizaciones.
- [TODO](TODO) — pendientes (lo mantiene Jordi).
- [docs/](docs/) — ejemplos de plantillas por cliente, análisis de las hojas manuscritas y prompts de extracción.
