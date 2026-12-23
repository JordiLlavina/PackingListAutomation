// «Estilo», al final de Inicio: los colores de la app en este aparato. Dos
// filas con las mismas paletas: la primera con el fondo liso y la segunda con
// zonas de color difuminadas en el fondo.
import { useState } from 'react';
import { aplicarEstilo, ESTILOS, guardarEstilo, leerEstilo, leerZonas, type Estilo } from '../comun/estilo';
import { tr } from '../comun/idioma';

export default function ElegirEstilo() {
  const [elegido, setElegido] = useState(() => ({ estilo: leerEstilo(), zonas: leerZonas() }));

  const elegir = (estilo: Estilo, zonas: boolean) => {
    setElegido({ estilo, zonas });
    guardarEstilo(estilo, zonas);
    aplicarEstilo(estilo, zonas);
  };

  const fila = (zonas: boolean, etiqueta: string) => (
    <div className="elegir-estilo" role="group" aria-label={etiqueta}>
      {ESTILOS.map(({ id, nombre }) => (
        <button key={id} type="button" aria-pressed={elegido.estilo === id && elegido.zonas === zonas} onClick={() => elegir(id, zonas)}>
          <span className="muestra" data-muestra={id} data-zonas={zonas || undefined} aria-hidden="true" />
          {tr(nombre)}
        </button>
      ))}
    </div>
  );

  return (
    <>
      {fila(false, tr('Estilo de la app'))}
      {fila(true, tr('Estilo de la app, con zonas de color en el fondo'))}
    </>
  );
}
