// Las propuestas de la IA que se aceptan en esta app (prototipo, modelo nuevo
// y orden al taller), en dos paneles como la bandeja: a la izquierda la lista
// —las pendientes arriba; debajo, plegadas, las ya resueltas con su estado y,
// si crearon algo, un enlace a ello— y a la derecha el detalle de la elegida,
// que va en la dirección (/app/propuestas/7). Se aceptan aquí y no en la
// pantalla del menú porque escriben a nombre de alguien, y el menú no tiene
// login. La lista se vuelve a pedir tras aceptar o descartar y cuando cambia
// el número de pendientes (ha llegado una por correo). Con una elegida, a
// cualquier ancho, solo se ve su detalle, a toda la pantalla (lo que se
// propone necesita el ancho entero), con «Volver a la lista».
import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { ErrorApi } from '../comun/api';
import { Icono } from '../comun/iconos';
import { estadoPropuesta, listaPropuestas, origenTexto, rutaEnApp, textoPorRevisar, tituloPropuesta, type Item, type Lista } from '../comun/propuestas';
import { hace } from '../comun/tiempo';
import { usePropuestas } from '../comun/usePropuestas';
import Propuesta from './Propuesta';

function Fila({ p, elegida, onAbrir }: { p: Item; elegida: boolean; onAbrir: () => void }) {
  const pendiente = p.estado === 'PENDIENTE';
  const estado = estadoPropuesta(p.estado);
  const ruta = rutaEnApp(p.enlace);
  return (
    <li className={p.enlace ? 'con-enlace' : undefined}>
      <button
        className="fila-bandeja sin-foto"
        type="button"
        data-nueva={pendiente ? 'true' : undefined}
        aria-current={elegida ? 'true' : undefined}
        onClick={onAbrir}
      >
        <span className="cuerpo">
          <span className="tit">{tituloPropuesta(p)}</span>
          {/* De una pendiente importa cuándo llegó; de una resuelta, cuándo y quién la resolvió (el estado va en la pastilla). */}
          <span className="meta">
            {pendiente
              ? `${origenTexto(p)} · ${hace(p.creada)}`
              : `${hace(p.resueltaEn ?? p.creada)}${p.resueltaPor ? ` · por ${p.resueltaPor}` : ''} · ${origenTexto(p)}`}
          </span>
          <span className="etiquetas">
            <span className="etiqueta">{p.nombreTipo}</span>
            {pendiente && p.avisosARevisar > 0 && <span className="pill urgente">{textoPorRevisar(p.avisosARevisar)}</span>}
          </span>
        </span>
        {/* En las pendientes el estado ya lo dice la franja azul y el sitio en la lista. */}
        {!pendiente && <span className={`pill ${estado.pill}`}>{estado.texto}</span>}
      </button>
      {p.enlace &&
        // Lo creado suele ser de esta app (un modelo, una orden); si no, se abre como una página cualquiera.
        (ruta ? (
          <Link className="enlace-creado" to={ruta}>
            Ver lo creado
          </Link>
        ) : (
          <a className="enlace-creado" href={p.enlace}>
            Ver lo creado
          </a>
        ))}
    </li>
  );
}

export default function Propuestas() {
  const { id } = useParams();
  const navegar = useNavigate();
  const { pendientes, recargar: recargarContador } = usePropuestas();
  const elegido = id && /^\d+$/.test(id) ? Number(id) : null;

  const [lista, setLista] = useState<Lista | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [version, setVersion] = useState(0);
  const [verResueltas, setVerResueltas] = useState(false);

  // Cuando cambia el número de pendientes hay algo nuevo que enseñar (o alguien ha resuelto una en otro PC).
  useEffect(() => {
    let vigente = true;
    listaPropuestas()
      .then((l) => {
        if (!vigente) return;
        setLista({ pendientes: l.pendientes ?? [], resueltas: l.resueltas ?? [] });
        setError(null);
      })
      .catch((e: unknown) => vigente && setError(e instanceof ErrorApi ? e.message : 'No se han podido cargar las propuestas'));
    return () => {
      vigente = false;
    };
  }, [version, pendientes]);

  /** Tras aceptar o descartar en el detalle: la lista y el contador de la barra. */
  const recargar = useCallback(() => {
    setVersion((v) => v + 1);
    recargarContador();
  }, [recargarContador]);

  // Si la elegida es una resuelta (se llega por un enlace, o se acaba de aceptar), su sección se abre para que se vea marcada.
  const elegidaResuelta = elegido !== null && (lista?.resueltas.some((p) => p.id === elegido) ?? false);
  useEffect(() => {
    if (elegidaResuelta) setVerResueltas(true);
  }, [elegidaResuelta]);

  const abrir = (propuestaId: number) => navegar(`/propuestas/${propuestaId}`);

  return (
    <div className={elegido !== null ? 'paneles paneles-propuestas con-detalle' : 'paneles paneles-propuestas'}>
      <section className="panel-lista" aria-label="Propuestas de la IA">
        <div className="fila-titulo titulo-propuestas">
          <h2>Propuestas de la IA</h2>
        </div>
        <p className="ayuda">Lo que ha llegado por correo, soltando un fichero o desde Claude. Nada se guarda hasta que lo aceptas.</p>

        {error ? (
          <div className="vacio">
            <b>{error}</b>
            <button className="boton" type="button" onClick={recargar}>
              Reintentar
            </button>
          </div>
        ) : lista === null ? null : (
          <>
            {lista.pendientes.length === 0 ? (
              <div className="vacio">
                <Icono nombre="ok" />
                <b>No hay propuestas pendientes</b>
              </div>
            ) : (
              <ul className="lista-bandeja">
                {lista.pendientes.map((p) => (
                  <Fila key={p.id} p={p} elegida={p.id === elegido} onAbrir={() => abrir(p.id)} />
                ))}
              </ul>
            )}

            {lista.resueltas.length > 0 && (
              <details className="resueltas" open={verResueltas} onToggle={(e) => setVerResueltas(e.currentTarget.open)}>
                <summary>Resueltas ({lista.resueltas.length})</summary>
                <ul className="lista-bandeja">
                  {lista.resueltas.map((p) => (
                    <Fila key={p.id} p={p} elegida={p.id === elegido} onAbrir={() => abrir(p.id)} />
                  ))}
                </ul>
              </details>
            )}
          </>
        )}
      </section>

      <section className="panel-detalle" aria-label="Detalle">
        {elegido !== null && (
          <button className="enlace volver-lista" type="button" onClick={() => navegar('/propuestas')}>
            Volver a la lista
          </button>
        )}
        {elegido !== null ? (
          // Con key, cada propuesta monta su propio detalle: nada de lo tecleado en la anterior pasa a la nueva.
          <Propuesta key={elegido} id={elegido} onCambiado={recargar} />
        ) : (
          <div className="vacio">
            <b>Elige una propuesta de la lista</b>
          </div>
        )}
      </section>
    </div>
  );
}
