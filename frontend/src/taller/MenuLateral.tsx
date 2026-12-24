// El menú lateral del taller: los colores de la app y el idioma. Es un menú
// secreto (lo pidió el usuario): se abre solo en Inicio, deslizando hacia lo que
// queda antes, y ningún botón lo anuncia. Se cierra con
// el gesto contrario, tocando fuera, con la X o con el «atrás» del aparato
// (lo da el <dialog>). Sale por el lado donde empieza la lectura.
import { useEffect, useRef } from 'react';
import { Icono } from '../comun/iconos';
import { tr } from '../comun/idioma';
import ElegirEstilo from './ElegirEstilo';
import ElegirIdioma from './ElegirIdioma';

export default function MenuLateral({ abierto, alCerrar }: { abierto: boolean; alCerrar: () => void }) {
  const dialogo = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const d = dialogo.current;
    if (abierto && !d?.open) d?.showModal();
    else if (!abierto && d?.open) d.close();
  }, [abierto]);

  return (
    <dialog
      ref={dialogo}
      className="menu-lateral"
      aria-labelledby="titulo-menu-lateral"
      onClose={alCerrar}
      // El contenido llena el diálogo: un toque en el propio <dialog> es en el fondo oscuro.
      onClick={(e) => e.target === e.currentTarget && alCerrar()}
    >
      <div className="menu-lateral-dentro">
        <div className="menu-lateral-titulo">
          <h2 id="titulo-menu-lateral">{tr('Menú')}</h2>
          <button className="atras" type="button" aria-label={tr('Cerrar')} onClick={alCerrar}>
            <Icono nombre="cerrar" />
          </button>
        </div>
        <h3>{tr('Colores')}</h3>
        <ElegirEstilo />
        <h3>{tr('Idioma')}</h3>
        <ElegirIdioma />
      </div>
    </dialog>
  );
}
