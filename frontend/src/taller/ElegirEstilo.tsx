// «Estilo», al final de Inicio: los colores de la app en este aparato.
import { useState } from 'react';
import { aplicarEstilo, ESTILOS, guardarEstilo, leerEstilo, type Estilo } from '../comun/estilo';
import { tr } from '../comun/idioma';

export default function ElegirEstilo() {
  const [estilo, setEstilo] = useState(leerEstilo);

  const elegir = (nuevo: Estilo) => {
    setEstilo(nuevo);
    guardarEstilo(nuevo);
    aplicarEstilo(nuevo);
  };

  return (
    <div className="elegir-estilo" role="group" aria-label={tr('Estilo de la app')}>
      {ESTILOS.map(({ id, nombre }) => (
        <button key={id} type="button" aria-pressed={estilo === id} onClick={() => elegir(id)}>
          <span className="muestra" data-muestra={id} aria-hidden="true" />
          {tr(nombre)}
        </button>
      ))}
    </div>
  );
}
