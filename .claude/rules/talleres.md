---
paths:
  - "src/**/packinglist/persistence/Taller*"
  - "src/**/packinglist/web/TalleresController*"
  - "src/main/resources/templates/talleres.html"
  - "src/main/resources/db/migration/V24__talleres_y_packing.sql"
---

# Talleres

> Se cruza con `embalaje.md` (la hoja que enlaza cada modelo con su taller) y `catalogo.md` (el modelo).

**Qué es** (`/talleres`, `TalleresController`, `persistence/Talleres`; panel del menú debajo de Clientes; diciembre de 2026, petición del usuario): la lista de talleres. Un taller **no tiene más que el nombre**; se añade, se inactiva y se borra. La V24 trae los cuatro del usuario: Sweet Bag, C&C Leather, Antonio Muñiz P&G y Adrián. **C&C Leather es el taller de Tánger y Sweet Bag el de Fez** (dato del usuario): son los mismos, no se dan de alta por la ciudad. La V24 pasó a esos nombres la columna `hoja_embalaje.taller` de las hojas antiguas; el snapshot conserva la ciudad, que es lo que se imprimió, y por eso `importar` coge el taller de la columna.

- **`modelo.taller_id` es dónde se hizo el modelo la última vez**, no una asignación que se edite: lo escribe `POST /info-embalaje/generar` (`Talleres.enlazar`) y el último gana. No se ve en `/catalogo`; `/talleres` solo dice cuántos modelos tiene cada uno.
- **Un taller con modelos no se borra** (decisión del asistente, el mismo criterio que `/clientes`): se inactiva. Sin modelos se borra con un confirmar, sin contraseña, porque no se pierde nada.
- **Un inactivo no sale en los desplegables** y conserva sus modelos. Si un modelo tenía ese taller, la info de embalaje deja el desplegable sin elegir y enseña el aviso de «anteriormente».
- **Los nombres se comparan con `ArchivoHojasEmbalaje.claveTaller`** (recortados, sin mayúsculas, con acentos). No hay renombrar: no se pidió.
- Las **Hojas de Producción** siguen con su propia lista de talleres (`OpcionesHojaProduccion`), que decide el marcado interior; no lee esta tabla.
