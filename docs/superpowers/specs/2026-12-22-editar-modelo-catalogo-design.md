# Editar un modelo entero desde el catálogo — diseño

Fecha: 2026-12-22. Pedido del usuario: «en el catálogo de modelos del monolito solo se puede borrar
modelo; haz una feature para poder editar todo lo que tiene un modelo. Añade el botón Editar a la
izquierda del botón Borrar, con iconos, el de borrar una basura roja. Que se puedan añadir fotos,
documentos, etc. Que sea tipo la carga de modelos en batería». Aprobó la propuesta del asistente
tal cual («hazlo tal y como propones»).

## Intención

Hoy `/catalogo` edita casilla a casilla el nombre, el tipo y el embalaje y la composición de cada
artículo, pero no deja tocar la etapa, las temporadas, los documentos ni el orden de las fotos, ni
quitar pieles ni colores sin ir a otra pantalla. La carga en batería ya tiene un panel que enseña
un modelo **entero** (obligatorio, fotos y fichas, pieles en pestañas con su embalaje y sus
colores): se reutiliza para editar un modelo que ya está en el catálogo.

## Lo que se decidió (usuario)

- Botón **Editar** (icono de lápiz) a la izquierda de **Borrar** (icono de papelera roja), en cada
  modelo del catálogo.
- La edición es «tipo la carga en batería»: el mismo panel.
- Se pueden **añadir** fotos y documentos (fichas en PDF) y **quitar** fotos, documentos, pieles y
  colores que ya están guardados, con confirmación al guardar.
- La **referencia y el cliente no se cambian** aquí: los packing lists y el pedido del cliente
  cruzan por la referencia (renombrar o juntar es de la app de modelos).

## Enfoques considerados

1. **Reutilizar el panel de la batería con un lote de un solo modelo** (elegido). El motor
   (`ConstructorLote`, `CargadorModelos`, `carga-modelos.js`) ya sabe abrir un modelo del
   catálogo, apuntar lo tocado y escribir solo eso. Falta lo que la batería prohíbe a propósito
   (quitar lo guardado) y las temporadas y documentos guardados.
2. Una pantalla de edición nueva con su propio formulario: duplicaría el panel entero (pieles,
   colores, fotos, fichas) y se separarían con el tiempo.
3. Ampliar la tabla de `/catalogo` con más casillas: ya va justa de ancho y no tiene sitio para
   fotos, documentos ni la matriz de colores de cada piel.

## Cómo funciona

- **Catálogo**: columna nueva a la izquierda del todo (`accionesModelo`), una celda por modelo
  (`rowspan`, como la foto) y **siempre visible** (como la de acciones): la columna «Modelo» se
  esconde en la vista Packaging, que es la de partida. Lápiz → `GET /catalogo/modelos/{id}/editar`;
  papelera roja → el `POST /catalogo/modelo/borrar` de siempre, con su confirmación. La papelera
  solo sale en los modelos con referencia (el borrado va por cliente + código, como hoy); ahora sale
  en **todos** ellos, no solo en los que no tienen artículos. Se quita el botón de texto «Borrar
  modelo».
- **Abrir**: `/editar` monta un lote de origen `EDICION` con ese modelo leído del catálogo
  (`ConstructorLote.paraEditar`) y lo guarda en la sesión, en un mapa por id de modelo
  (`EdicionesModeloEnCurso`: otro hueco que el de la batería, para no pisar una carga a medias, y
  por id para que dos pestañas con dos modelos no se mezclen). Redirige a la página de edición
  `/catalogo/modelos/{id}/edicion`, que al recargar no pierde nada.
- **Página**: la de la batería sin la lista de la izquierda ni los botones de aceptar o cancelar,
  pintada por el mismo `carga-modelos.js` en modo edición (`data-modo="edicion"`). Arriba,
  «Guardar cambios» y «Cancelar».
- **Lo que se puede quitar** (solo en edición; en la batería sigue prohibido):
  - una **foto guardada**: su casilla pasa a «Conservar»; desmarcada, se borra al guardar;
  - un **documento guardado** (`documento_modelo`): lista propia con «Quitar» / «Recuperar»;
  - una **piel guardada** (artículo) y un **color guardado** de una piel: desaparecen del panel y
    se borran al guardar; volver a escribir la referencia de la piel la recupera con lo guardado.
  El panel resume arriba lo que se borrará al guardar.
- **Temporadas**: en edición, en vez del desplegable de una temporada, las temporadas del modelo
  como etiquetas con `×` y un desplegable para añadir otra del cliente. La temporada de alta de un
  prototipo sin referencia es parte de su identidad y no se toca.
- **Guardar** es un envío normal (`POST …/edicion/guardar`), después de vaciar la cola de
  peticiones: con lo que falte (los obligatorios de la batería), vuelve a la página con el error;
  bien, borra el lote y vuelve al catálogo, con el cliente y la temporada de donde se abrió y el
  mensaje «Guardado el modelo X». Todo en **una transacción**: o entra todo o nada.
- **Lo que se escribe** sigue la regla de la batería: un campo se escribe si se ha tocado (o estaba
  vacío). Así, una casilla cambiada en otra pestaña del catálogo mientras se editaba no se pisa si
  aquí no se ha tocado. La etapa se cambia con `Modelos.cambiarEtapa` y el motivo
  «Edición en el catálogo».

## Fuera de esta versión

- Elegir fotos de un documento **ya guardado** (se hace en la app de modelos); sí de uno subido en
  la edición, como en la batería.
- Cambiar la referencia, el cliente, el nombre de prototipo o la temporada de alta.
- Borrar un modelo sin referencia (prototipo) desde el catálogo: como hoy, no.

## Decisiones del asistente (no pedidas)

- Columna nueva a la izquierda para los iconos, por la vista Packaging (ver arriba).
- Endpoints de la edición propios (`/catalogo/modelos/{id}/edicion/…`) con la misma forma que los
  de la batería, para que el script sirva a las dos con solo cambiar la base; la lógica común de
  los dos controladores va en un componente compartido.
- Un documento se borra con `Documentos.borrar`, como en la app de modelos (el despacho ya puede).
