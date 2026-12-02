# Lector propio del excel de SMS de AMI — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** que AMI genere sus hojas de corte de SMS directamente desde su plantilla de excel (sin IA), con «Nuevos en el sistema».

**Architecture:** un lector `AmiSmsExcel` que convierte la cuadrícula (columnas = modelos, filas = tejido + color) en `LineaSms`; un despachador `LectoresSms` que elige el lector por cliente y que usan `CorteSmsService` y `LectorOrigenes`. Lo demás (ficha, descarga, novedades) no cambia.

**Tech Stack:** Java 17, Apache POI, Spring Boot, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-12-02-corte-sms-ami-lector-design.md`

## Global Constraints

- Piel = `ARTICLE REFERENCE` (BARON). Color de la piel principal = el del bolso (ya lo hace `CorteSmsService.conColorDelBolso` en el camino con lector).
- `1+1` = 2 muestras. Hojas cuyo nombre contiene `TAP` se saltan sin aviso.
- Referencia = `MODELO.TEJIDO` (`ULL814.AL0245`). Forro vacío.
- En el repo no entra ninguna imagen real: la copia de test del real va sin imágenes.

## Review Focus

- Columna de totales sin modelo encima (J, L del real): no debe salir ninguna línea de ella — `leeElRealSinLasColumnasDeTotales`.
- Fila de sumas sin color (fila 11): no se lee ni avisa — mismo test.
- Celda de cantidad con texto raro («?», «1 TAP»): aviso y no se corta — `unaCantidadQueNoSeEntiendeSeAvisa`.
- Tejido en celda combinada: las filas 2.ª y 3.ª heredan tejido y piel — `elTejidoYLaPielSeArrastranHaciaAbajo`.
- Un excel de APC subido como AMI: error claro — `unExcelSinLosTitulosSeRechaza`.

---

### Task 1: `AmiSmsExcel`

**Files:**
- Create: `src/main/java/com/puntotres/packinglist/service/corte/AmiSmsExcel.java`
- Create: `src/test/resources/ejemplos/corte/SMS_AMI_AH27.xlsx` (copia del real con valores, sin imágenes)
- Test: `src/test/java/com/puntotres/packinglist/service/corte/AmiSmsExcelTest.java`

**Interfaces:**
- Produces: `public static ApcSmsExcel.Lectura leer(byte[] excel, ClienteCorte cliente) throws IOException`; `static int muestras(String)` (`"1+1"`→2, `""`/`"0"`→0, no entendible → -1).
- Consumes: `ApcSmsExcel.Croquis`, `ApcSmsExcel.recorte`, `ApcSmsExcel.imagen`, `ApcSmsExcel.clave`, `ClienteCorte.partir`.

- [ ] Tests: `leeElRealSinLasColumnasDeTotales` (3 colores × 4 modelos = 12 líneas; `ULL814.AL0245` 001 NOIR = 2 muestras; total 14 muestras, que cuadra con los totales en rojo 10 + 4; nombre `SAC AMI CANDY`; piel BARON; color `001`/`NOIR`), `laHojaTapNoSeLee`, `elTejidoYLaPielSeArrastranHaciaAbajo`, `elCroquisEsLaImagenDeLaColumnaDelModelo` (sintético con PNG), `unaCantidadQueNoSeEntiendeSeAvisa`, `unExcelSinLosTitulosSeRechaza`.
- [ ] Implementar; pasar los tests; commit.

### Task 2: despacho por cliente

**Files:**
- Create: `src/main/java/com/puntotres/packinglist/service/corte/LectoresSms.java` — `static boolean tieneLector(String clave)` (APC, AMI) y `static ApcSmsExcel.Lectura leer(String clave, byte[] excel, ClienteCorte cliente)`.
- Modify: `CorteSmsService` (usa `LectoresSms`), `LectorOrigenes.deSms`, javadoc de `LectorSmsIa` y `CorteSmsController`.
- Modify tests: `CorteSmsControllerTest` (camino IA con KAMI; nuevo test AMI real → descarga con novedades BARON/AL0245), `LectorOrigenesTest` (AMI admite SMS).

- [ ] Tests en rojo, implementar, `mvn test "-Dskip.frontend=true"` en verde, commit.

### Task 3: documentación

- [ ] `.claude/rules/corte.md`: sección del lector de AMI; `carga-modelos.md` si nombra solo APC para SMS. Commit.
