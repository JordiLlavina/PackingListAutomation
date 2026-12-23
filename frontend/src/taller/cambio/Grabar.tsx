// Paso 4: la nota de voz. El botón rojo de 160 px graba y para; el contador
// y la onda dicen que está escuchando (comun/Grabadora). Se para sola a los 3
// minutos. Sin permiso de micrófono no se bloquea nada: se puede mandar solo
// con fotos.
import { Navigate, useNavigate } from 'react-router';
import Audio from '../../comun/Audio';
import Grabadora, { useGrabadora } from '../../comun/Grabadora';
import { Icono } from '../../comun/iconos';
import { useTitulo } from '../Shell';
import { useBorrador } from './Borrador';
import Pasos from './Pasos';
import { tr } from '../../comun/idioma';

export default function Grabar() {
  const navegar = useNavigate();
  const { modelo, fotos, audio, ponerAudio } = useBorrador();
  const grabadora = useGrabadora((g) => ponerAudio({ blob: g.blob, duracionSeg: g.duracionSeg }));
  const { grabando, sinMicro } = grabadora;

  const listo = !grabando && audio !== null;
  useTitulo(grabando ? tr('Te escucho… toca para parar') : listo ? tr('Grabado. ¿Lo mandamos?') : tr('Toca y explica qué has cambiado'));

  if (!modelo) return <Navigate to="/cambio" replace />;

  return (
    <>
      <Pasos />
      <Grabadora estado={grabadora} grabadaSeg={audio?.duracionSeg ?? null} />
      {listo && audio && <Audio key={audio.url} src={audio.url} duracionSeg={audio.duracionSeg} />}
      <div className="acciones">
        <button className="boton fino" type="button" disabled={!listo} onClick={() => ponerAudio(null)}>
          {tr('Repetir')}
        </button>
        <button className="boton fino ok" type="button" disabled={grabando || (!listo && fotos.length === 0)} onClick={() => navegar('/cambio/revisar')}>
          <Icono nombre="check" /> {tr('Siguiente')}
        </button>
      </div>
      {sinMicro && <p className="ayuda">{tr('No puedo usar el micrófono. Puedes mandar solo fotos')}</p>}
      <p className="ayuda">
        {fotos.length > 0
          ? fotos.length === 1
            ? tr('Llevas 1 foto. Si no quieres grabar, pulsa Siguiente.')
            : tr('Llevas {n} fotos. Si no quieres grabar, pulsa Siguiente.', { n: fotos.length })
          : tr('Hace falta una nota de voz o una foto.')}
      </p>
    </>
  );
}
