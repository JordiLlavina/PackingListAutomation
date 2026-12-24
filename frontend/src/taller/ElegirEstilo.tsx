// «Colores», en el menú lateral: los colores de la app en este aparato.
import { useState } from 'react';
import { aplicarEstilo, ESTILOS, guardarEstilo, leerEstilo, type Estilo } from '../comun/estilo';
import { tr } from '../comun/idioma';

export default function ElegirEstilo() {
  const [elegido, setElegido] = useState(leerEstilo);

  const elegir = (estilo: Estilo) => {
    setElegido(estilo);
    guardarEstilo(estilo);
    aplicarEstilo(estilo, true);
  };

  return (
    <div className="elegir-estilo" role="group" aria-label={tr('Estilo de la app')}>
      {ESTILOS.map(({ id, nombre }) => (
        <button key={id} type="button" aria-pressed={elegido === id} onClick={() => elegir(id)}>
          <span className="muestra" data-muestra={id} aria-hidden="true" />
          {tr(nombre)}
        </button>
      ))}
    </div>
  );
}
