// Una foto a pantalla completa, con un «Cerrar» grande (Esc también la cierra).
// La usan la orden (sus fotos) y la ficha de un modelo.
import { useEffect, useRef } from 'react';
import { tr } from '../comun/idioma';

export default function FotoCompleta({ src, alt, onCerrar }: { src: string; alt: string; onCerrar: () => void }) {
  const dialogo = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const d = dialogo.current;
    if (d && !d.open) d.showModal();
  }, []);
  return (
    <dialog ref={dialogo} className="foto-completa" onClose={onCerrar} aria-label={tr('Foto')}>
      <img src={src} alt={alt} />
      <button className="boton marca" type="button" onClick={() => dialogo.current?.close()}>
        {tr('Cerrar')}
      </button>
    </dialog>
  );
}
