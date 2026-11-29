// El formulario de una propuesta de ORDEN_TALLER: la IA ha copiado el texto de
// la orden y propone un título; el modelo lo identifica el servidor (uno solo
// que case exacto) y, si no puede, se elige aquí entre sus candidatos o
// buscándolo. El despacho pone lo que solo él sabe —las razones, su puesto en
// la cola del taller, si es urgente, la fecha objetivo y, si quiere, una nota
// de voz— y al aceptar la orden entra en la cola como una hecha a mano en
// «Nueva orden», de la que esta pantalla copia los mandos.
import { useCallback, useEffect, useRef, useState } from 'react';
import Audio from '../comun/Audio';
import { useGrabadora } from '../comun/Grabadora';
import type { Grabacion } from '../comun/grabador';
import { Icono } from '../comun/iconos';
import {
  CAMPOS_ORDEN,
  avisosDeCampo,
  buscarModelos,
  datosDeOrden,
  faltaEnOrden,
  formularioOrden,
  opcionesPuesto,
  type DetalleOrden,
  type EnvioAceptar,
  type FormOrden,
  type ModeloOpcion,
} from '../comun/propuestas';
import { mmss } from '../comun/tiempo';
import { AvisosCampo, BotonesPropuesta, Leido } from './PropuestaPartes';

/** Cuántos modelos se enseñan al buscar: con más, mejor afinar la búsqueda. */
const MAXIMO_RESULTADOS = 12;

type Nota = { blob: Blob; duracionSeg: number; url: string };

type Props = {
  detalle: DetalleOrden;
  /** Ya resuelta: se ve lo que se aceptó o se descartó, sin tocar nada. */
  soloLectura: boolean;
  ocupado: boolean;
  onAceptar: (envio: EnvioAceptar) => void;
  onDescartar: () => void;
};

function ListaModelos({ modelos, onElegir }: { modelos: ModeloOpcion[]; onElegir: (m: ModeloOpcion) => void }) {
  return (
    <ul className="lista-modelos">
      {modelos.map((m) => (
        <li key={m.id} className="fila-modelo">
          <button className="abrir sin-foto" type="button" onClick={() => onElegir(m)}>
            <span className="texto">
              <b>{m.texto}</b>
            </span>
          </button>
        </li>
      ))}
    </ul>
  );
}

export default function PropuestaOrden({ detalle, soloLectura, ocupado, onAceptar, onDescartar }: Props) {
  const { datos, opciones } = detalle;
  const avisos = detalle.avisos ?? [];
  const [form, setForm] = useState<FormOrden>(() => formularioOrden(datos, opciones));
  const [busca, setBusca] = useState('');
  const [busqueda, setBusqueda] = useState('');
  const [resultados, setResultados] = useState<ModeloOpcion[] | null>(null);
  const [nota, setNota] = useState<Nota | null>(null);

  const poner = (cambios: Partial<FormOrden>) => setForm((antes) => ({ ...antes, ...cambios }));
  const de = (campos: readonly string[]) => avisosDeCampo(avisos, ...campos);

  // Se busca cuando se deja de teclear, no con cada letra.
  useEffect(() => {
    const espera = setTimeout(() => setBusqueda(busca.trim()), 300);
    return () => clearTimeout(espera);
  }, [busca]);

  useEffect(() => {
    if (!busqueda) {
      setResultados(null);
      return;
    }
    let vigente = true;
    buscarModelos(busqueda)
      .then((l) => vigente && setResultados(l ?? []))
      .catch(() => vigente && setResultados([]));
    return () => {
      vigente = false;
    };
  }, [busqueda]);

  // La URL blob: de la nota se suelta al sustituirla y al salir.
  const notaActual = useRef<Nota | null>(null);
  const ponerNota = useCallback((nueva: Nota | null) => {
    if (notaActual.current) URL.revokeObjectURL(notaActual.current.url);
    notaActual.current = nueva;
    setNota(nueva);
  }, []);
  useEffect(
    () => () => {
      if (notaActual.current) URL.revokeObjectURL(notaActual.current.url);
    },
    [],
  );
  // La grabadora se para sola a los 3 minutos, que es lo más que admite el servidor.
  const grabadora = useGrabadora((g: Grabacion) => ponerNota({ blob: g.blob, duracionSeg: g.duracionSeg, url: URL.createObjectURL(g.blob) }));

  const cola = opciones.cola ?? [];
  // Si la cola ha cambiado desde que se eligió (se vuelve a pedir tras un 409), un «antes de» que ya no está pasa a «al final».
  const antesDe = cola.some((o) => String(o.id) === form.antesDe) ? form.antesDe : '';
  const nuevos = datosDeOrden(datos, { ...form, antesDe });
  const falta = soloLectura ? [] : faltaEnOrden(nuevos);
  const apagado = soloLectura || ocupado;

  /** Urgente la pone la primera (se puede cambiar después en el desplegable), como en «Nueva orden». */
  const marcarUrgente = (marcada: boolean) => {
    const primera = cola[0];
    poner(marcada && primera ? { urgente: true, antesDe: String(primera.id) } : { urgente: marcada });
  };

  const elegir = (m: ModeloOpcion) => {
    poner({ modelo: m });
    setBusca('');
  };

  // Entre los que ofrecer a mano va también el que identificó el servidor, por si se quitó con «Cambiar» sin querer.
  const candidatos = [...(opciones.modelo ? [opciones.modelo] : []), ...(opciones.candidatos ?? [])].filter(
    (m, i, todos) => todos.findIndex((otro) => otro.id === m.id) === i,
  );

  const aceptar = () => {
    if (falta.length > 0 || grabadora.grabando) return;
    onAceptar({ datos: nuevos, nota: nota ? { blob: nota.blob, duracionSeg: nota.duracionSeg } : null });
  };

  return (
    <form className="formulario propuesta" onSubmit={(e) => e.preventDefault()}>
      <div className="campo">
        Modelo
        {form.modelo ? (
          <div className="modelo-elegido">
            <span className="texto">
              <b>{form.modelo.texto}</b>
            </span>
            {!apagado && (
              <button className="chip" type="button" onClick={() => poner({ modelo: null })}>
                Cambiar
              </button>
            )}
          </div>
        ) : soloLectura ? (
          <span className="aviso-campo">Sin modelo elegido</span>
        ) : (
          <div className="buscador-modelos">
            {candidatos.length > 0 && (
              <>
                <span className="aviso-campo">{candidatos.length === 1 ? 'Podría ser este:' : 'Podría ser uno de estos:'}</span>
                <ListaModelos modelos={candidatos} onElegir={elegir} />
              </>
            )}
            <input
              type="search"
              aria-label="Buscar el modelo"
              value={busca}
              placeholder={candidatos.length > 0 ? 'O búscalo: referencia o nombre del modelo' : 'Referencia o nombre del modelo'}
              onChange={(e) => setBusca(e.target.value)}
            />
            {resultados !== null &&
              (resultados.length === 0 ? (
                <span className="aviso-campo">Ningún modelo con «{busqueda}».</span>
              ) : (
                <ListaModelos modelos={resultados.slice(0, MAXIMO_RESULTADOS)} onElegir={elegir} />
              ))}
            {resultados !== null && resultados.length > MAXIMO_RESULTADOS && (
              <span className="aviso-campo">Hay {resultados.length} modelos: escribe algo más para afinar.</span>
            )}
          </div>
        )}
        <Leido texto={[datos.modeloLeido, datos.clienteLeido].filter((t) => t?.trim()).join(' · ')} />
        <AvisosCampo avisos={de(CAMPOS_ORDEN.modelo)} />
      </div>

      <div className="con-avisos">
        <label className="campo">
          Título
          <input
            value={form.titulo}
            maxLength={200}
            disabled={apagado}
            placeholder="Qué hay que cambiar, en pocas palabras"
            onChange={(e) => poner({ titulo: e.target.value })}
          />
        </label>
        <AvisosCampo avisos={de(CAMPOS_ORDEN.titulo)} />
      </div>

      <div className="con-avisos">
        <label className="campo">
          Texto de la orden
          <textarea rows={6} value={form.texto} disabled={apagado} onChange={(e) => poner({ texto: e.target.value })} />
        </label>
        <AvisosCampo avisos={de(CAMPOS_ORDEN.texto)} />
      </div>

      <div className="campo">
        Razón del cambio (opcional; puedes marcar varias)
        <div className="chips razones-chips">
          {(opciones.razones ?? []).map((r) => (
            <button
              key={r.clave}
              className="chip"
              type="button"
              aria-pressed={form.razones.includes(r.clave)}
              disabled={apagado}
              onClick={() => poner({ razones: form.razones.includes(r.clave) ? form.razones.filter((c) => c !== r.clave) : [...form.razones, r.clave] })}
            >
              {r.texto}
            </button>
          ))}
        </div>
        <AvisosCampo avisos={de(CAMPOS_ORDEN.razones)} />
      </div>

      <fieldset className="lugar-cola">
        <legend>Lugar en la cola del taller</legend>
        <select aria-label="Lugar en la cola" value={antesDe} disabled={apagado} onChange={(e) => poner({ antesDe: e.target.value })}>
          {opcionesPuesto(cola).map((o) => (
            <option key={o.valor} value={o.valor}>
              {o.texto}
            </option>
          ))}
        </select>
        <label className="casilla-linea">
          <input type="checkbox" checked={form.urgente} disabled={apagado} onChange={(e) => marcarUrgente(e.target.checked)} />
          Urgente <span className="ayuda">(la pone la primera; puedes cambiarlo arriba)</span>
        </label>
        <AvisosCampo avisos={de(CAMPOS_ORDEN.cola)} />
        <div className="con-avisos">
          <label className="campo fecha-objetivo-campo">
            Fecha objetivo (opcional)
            <input type="date" value={form.fechaObjetivo} disabled={apagado} onChange={(e) => poner({ fechaObjetivo: e.target.value })} />
          </label>
          <AvisosCampo avisos={de(CAMPOS_ORDEN.fecha)} />
        </div>
      </fieldset>

      {!soloLectura && (
        <div className="campo">
          Nota de voz (opcional)
          <div className="voz">
            <button className={grabadora.grabando ? 'boton grabando' : 'boton'} type="button" disabled={grabadora.iniciando || ocupado} onClick={() => void grabadora.alternar()}>
              <Icono nombre={grabadora.grabando ? 'pausa' : 'mic'} />
              {grabadora.grabando ? `Parar · ${mmss(grabadora.seg)}` : nota ? 'Grabar otra nota' : 'Grabar nota de voz'}
            </button>
            {nota && !grabadora.grabando && (
              <>
                <Audio key={nota.url} compacto src={nota.url} duracionSeg={nota.duracionSeg} />
                <button className="chip" type="button" disabled={ocupado} onClick={() => ponerNota(null)}>
                  Quitar la nota
                </button>
              </>
            )}
          </div>
          <span className="aviso-campo">Es lo que el taller escucha: como mucho 3 minutos.</span>
          {grabadora.sinMicro && <span className="aviso-campo">No puedo usar el micrófono: la orden puede ir sin nota.</span>}
        </div>
      )}

      {!soloLectura && (
        <BotonesPropuesta
          falta={falta}
          ocupado={ocupado}
          bloqueo={grabadora.grabando ? 'Para la grabación antes de aceptar' : undefined}
          textoAceptar="Aceptar y enviar al taller"
          onAceptar={aceptar}
          onDescartar={onDescartar}
        />
      )}
    </form>
  );
}
