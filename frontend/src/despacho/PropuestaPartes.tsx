// Las piezas que comparten los formularios de una propuesta (el de prototipo
// y modelo nuevo, y el de la orden al taller): los avisos que van junto a una
// casilla, lo que ponía el documento cuando no casó con nada, y los botones
// de aceptar y descartar.
import { Icono } from '../comun/iconos';
import type { Aviso } from '../comun/propuestas';

/**
 * Los avisos de una casilla, debajo de ella. Los que piden revisar se
 * destacan; los demás son informativos (de dónde ha salido el dato, qué
 * cuenta se ha hecho). Van detrás del `<label>` y no dentro (los dos en un
 * `.con-avisos`): dentro, su texto pasaría a ser parte del nombre de la
 * casilla para un lector de pantalla.
 */
export function AvisosCampo({ avisos }: { avisos: Aviso[] }) {
  if (avisos.length === 0) return null;
  return (
    <>
      {avisos.map((a, i) => (
        <span key={i} className="aviso-campo" data-revisar={a.revisar ? 'true' : undefined} role={a.revisar ? 'alert' : undefined}>
          {a.revisar && <b>Revisar: </b>}
          {a.texto}
        </span>
      ))}
    </>
  );
}

/** «El documento dice: «AMI PARIS»»: lo leído tal cual, para elegir a mano cuando el servidor no lo ha casado con nada de lo que existe. */
export function Leido({ texto }: { texto: string | null | undefined }) {
  if (!texto?.trim()) return null;
  return <span className="aviso-campo leido">El documento dice: «{texto.trim()}»</span>;
}

type PropsBotones = {
  /** Lo que falta para poder aceptar, con palabras; vacía = se puede. */
  falta: string[];
  ocupado: boolean;
  /** Otro motivo por el que ahora no se puede aceptar (se está grabando la nota de voz). */
  bloqueo?: string;
  textoAceptar: string;
  onAceptar: () => void;
  onDescartar: () => void;
};

/**
 * «Aceptar» y «Descartar». Aceptar es un botón y no el envío del formulario:
 * un Intro dentro de una casilla no puede crear un modelo ni mandar una orden
 * al taller. Mientras falte algo está apagado y dice qué, en su `title` y a la
 * vista encima (un `title` solo no lo ve quien no pasa el ratón).
 */
export function BotonesPropuesta({ falta, ocupado, bloqueo, textoAceptar, onAceptar, onDescartar }: PropsBotones) {
  const motivo = falta.length > 0 ? falta.join(' · ') : bloqueo;
  return (
    <>
      {falta.length > 0 && <p className="ayuda falta-propuesta">Para poder aceptar: {falta.join(' · ')}.</p>}
      <div className="botones">
        <button className="boton ok" type="button" disabled={ocupado || motivo !== undefined} title={motivo} onClick={onAceptar}>
          <Icono nombre="check" /> {ocupado ? 'Guardando…' : textoAceptar}
        </button>
        <button className="boton peligro" type="button" disabled={ocupado} onClick={onDescartar}>
          Descartar
        </button>
      </div>
    </>
  );
}
