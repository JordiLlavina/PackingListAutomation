// «Elegir sus fotos» de un PDF de una propuesta, como en la carga de modelos
// en batería: un emergente con las imágenes del PDF (las incrustadas y, en un
// modelo, cada página pintada), cada una con su casilla. Ninguna entra sin
// marcarla. El servidor las saca la primera vez que se abre y las guarda media
// hora; las siguientes veces se enseñan las mismas, con lo marcado.
import { useEffect, useRef, useState } from 'react';
import { ErrorApi } from '../comun/api';
import { candidatasDe, type Candidata, type DocumentoEntrada } from '../comun/propuestas';

type Props = {
  propuestaId: number;
  documento: DocumentoEntrada;
  /** Las ya sacadas de este PDF, si se abrió antes. */
  sacadas: Candidata[] | undefined;
  /** Las claves marcadas ahora (de este PDF y de otros). */
  marcadas: string[];
  onSacadas: (candidatas: Candidata[]) => void;
  onUsar: (candidatas: Candidata[], elegidas: string[]) => void;
  onCerrar: () => void;
};

export default function ElegirFotosDePdf({ propuestaId, documento, sacadas, marcadas, onSacadas, onUsar, onCerrar }: Props) {
  const dialogo = useRef<HTMLDialogElement>(null);
  const [candidatas, setCandidatas] = useState<Candidata[] | null>(sacadas ?? null);
  const [error, setError] = useState<string | null>(null);
  const [elegidas, setElegidas] = useState<string[]>(() => marcadas);

  useEffect(() => {
    const d = dialogo.current;
    if (d && !d.open) d.showModal();
  }, []);

  // La primera vez se piden; el padre las guarda para la siguiente.
  const avisar = useRef(onSacadas);
  useEffect(() => {
    avisar.current = onSacadas;
  }, [onSacadas]);
  useEffect(() => {
    if (sacadas) return;
    let vigente = true;
    candidatasDe(propuestaId, { documento: documento.id })
      .then((c) => {
        if (!vigente) return;
        setCandidatas(c ?? []);
        avisar.current(c ?? []);
      })
      .catch((e: unknown) => vigente && setError(e instanceof ErrorApi ? e.message : 'No se han podido sacar las imágenes del PDF'));
    return () => {
      vigente = false;
    };
  }, [propuestaId, documento.id, sacadas]);

  const alternar = (clave: string) =>
    setElegidas((antes) => (antes.includes(clave) ? antes.filter((c) => c !== clave) : [...antes, clave]));

  const usar = () => {
    if (!candidatas) return;
    onUsar(candidatas, elegidas);
    dialogo.current?.close();
  };

  return (
    <dialog ref={dialogo} className="dialogo elegir-imagenes" onClose={onCerrar} aria-labelledby={`titulo-fotos-pdf-${documento.id}`}>
      <div className="formulario">
        <h2 id={`titulo-fotos-pdf-${documento.id}`}>Imágenes de {documento.nombre}</h2>
        <p className="ayuda">Marca las que son fotos. Las demás (logos, muestras de color, páginas de texto) no se guardan.</p>
        {error ? (
          <p className="error">{error}</p>
        ) : candidatas === null ? (
          <p className="ayuda">Sacando las imágenes del PDF…</p>
        ) : candidatas.length === 0 ? (
          <p className="ayuda">Este PDF no tiene ninguna imagen que se pueda usar.</p>
        ) : (
          <div className="candidatas">
            {candidatas.map((c) => {
              const marcada = elegidas.includes(c.clave);
              return (
                <figure key={c.clave} className={marcada ? 'marcada' : undefined}>
                  <img src={c.url} alt={c.origen} loading="lazy" />
                  <figcaption>
                    <span className="meta">
                      {c.origen} · {c.ancho} × {c.alto}
                    </span>
                    <label>
                      <input type="checkbox" checked={marcada} onChange={() => alternar(c.clave)} />
                      Usar
                    </label>
                  </figcaption>
                </figure>
              );
            })}
          </div>
        )}
        <div className="botones">
          <button className="boton ok" type="button" disabled={!candidatas || candidatas.length === 0} onClick={usar}>
            Usar las marcadas
          </button>
          <button className="boton" type="button" onClick={() => dialogo.current?.close()}>
            Cancelar
          </button>
        </div>
      </div>
    </dialog>
  );
}
