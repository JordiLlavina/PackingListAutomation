# Hojas de corte de SMS de AMI con lector propio

Diseño corto (cambio pequeño), aprobado por el usuario el 2026-12-02.

## Qué y por qué

AMI pasaba por la lectura con IA y la pantalla de revisión. El usuario aporta
la plantilla real de su pedido de SMS
(`docs/Documentos de Corte/AMI SMS/AMI x PUNTOTRES LLG SLG SMS et TAP ORDER 13-NOVEMBRE.xlsx`)
para que se genere directamente, como APC: entrada → descarga, con «Nuevos en
el sistema» al pie para dar de alta modelos, pieles y colores que falten.

## Enfoques

- **Lector propio `AmiSmsExcel` que produce `LineaSms`** (elegido): todo lo de
  después (ficha, descarga, novedades) ya existe y no cambia.
- Mejorar la lectura con IA: sigue costando una llamada y una revisión para un
  formato conocido. Descartado.

## Formato (cuadrícula, no una fila por referencia)

- Fila de títulos con `AMI FABRIC CODE` y `AMI COLOR` (obligatorios) y
  `ARTICLE REFERENCE`; se lee por título.
- **Columnas = modelos**: por encima de la fila de títulos, una celda
  `ULL814 / SAC AMI CANDY` hace de esa columna un modelo con su nombre de
  bolso; el croquis es la imagen anclada en esa columna por encima de los
  títulos, con el recorte de Excel. Columnas sin modelo (totales) no cuentan.
- **Filas = tejido + color**: código de tejido y piel se arrastran hacia abajo
  (celdas combinadas); color `001 – NOIR` = código `001` + descripción `NOIR`.
  Una fila sin color (la de sumas) no se lee.
- **Cruce = muestras**: `1` = 1; `1+1` = 2 (una SMS y un TAP, decisión del
  usuario: se corta la suma). Vacío o 0, no se corta; otro texto, aviso.
- Referencia `MODELO.TEJIDO` (`ULL814.AL0245`).

## Decisiones del usuario

- Piel = `ARTICLE REFERENCE` (`BARON`), no `MATERIAL DESCRIPTION`.
- Solo la hoja de SMS: las hojas «TAP» se saltan sin aviso, porque el TAP ya
  va en el `+1` de la de SMS.
- Color de la piel principal = el del bolso, como en APC.

## Decisiones del asistente

- Forro vacío (el excel no lo trae).
- Un fichero que no es la plantilla da error claro; no se cae a la IA.
- La elección de lector (APC o AMI) vive en un solo sitio, que usan el corte
  de SMS y la carga de modelos con origen SMS (que así también lee AMI). Las
  etiquetas de SMS no cambian.
- Tests con un excel sintético (croquis de relleno) y una copia del real sin
  imágenes.
