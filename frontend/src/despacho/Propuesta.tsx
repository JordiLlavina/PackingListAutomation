// El detalle de una propuesta de la IA, a todo el ancho, en dos áreas una
// debajo de otra (petición del usuario, diciembre de 2026):
//  - arriba, «Lo que llegó», en horizontal: qué es y de dónde vino, los avisos
//    que no son de ninguna casilla, lo que dice la ficha (piel, color y el
//    resumen de por qué llega), lo que escribió quien lo mandó y lo que decía
//    el correo, plegados; y a la derecha los documentos (se abren en otra
//    pestaña: el servidor prohíbe enmarcarlos);
//  - debajo, «Lo que se propone», el formulario de su tipo con «Aceptar» y
//    «Descartar», que ocupa todo el ancho de la pantalla.
//
// Aceptar es lo único que escribe (crea el modelo o manda la orden al taller,
// a nombre de quien ha entrado). Si el servidor contesta que lo que había ha
// cambiado (409 con `recargar`), se enseña su mensaje y se vuelve a pedir el
// detalle sin desmontar el formulario: lo tecleado, las fotos marcadas y la
// nota grabada siguen ahí. Un 400 solo enseña el mensaje.
//
// Una propuesta ya resuelta se ve igual pero no se toca.
import { useCallback, useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { ErrorApi } from '../comun/api';
import { Icono } from '../comun/iconos';
import { tamanoTexto } from '../comun/modelos';
import {
  CAMPOS_MODELO,
  aceptarPropuesta,
  avisosDeCampo,
  avisosGenerales,
  camposConSitio,
  descartarPropuesta,
  detallePropuesta,
  documentoUrl,
  esImagen,
  esOrdenTaller,
  esTipoModelo,
  estadoPropuesta,
  miniaturaUrl,
  origenTexto,
  pideRecargar,
  rutaEnApp,
  subirDocumentos,
  tituloPropuesta,
  type Detalle,
  type DetalleModelo,
  type DetalleOrden,
  type DocumentoEntrada,
  type EnvioAceptar,
  type Item,
} from '../comun/propuestas';
import { hace } from '../comun/tiempo';
import { toast } from '../comun/toast';
import PropuestaModelo from './PropuestaModelo';
import PropuestaOrden from './PropuestaOrden';
import { AvisosCampo } from './PropuestaPartes';

function mensaje(e: unknown, porDefecto: string): string {
  return e instanceof ErrorApi ? e.message : porDefecto;
}

/** Lo creado al aceptar: casi siempre algo de esta app (un modelo, una orden); si no, una página cualquiera. */
function EnlaceCreado({ enlace }: { enlace: string }) {
  const ruta = rutaEnApp(enlace);
  return ruta ? <Link to={ruta}>Ver lo creado</Link> : <a href={enlace}>Ver lo creado</a>;
}

/**
 * Los documentos de la entrada: las imágenes en miniatura y lo demás en una lista; todo se abre en otra pestaña. Con la
 * propuesta pendiente se añaden más a mano (la ficha que no vino, fotos hechas con el móvil), como en el detalle del menú:
 * se suben al elegirlos y se vuelve a pedir el detalle, sin tocar lo tecleado en el formulario.
 */
function Documentos({
  documentos,
  canal,
  propuestaId,
  pendiente,
  onSubidos,
}: {
  documentos: DocumentoEntrada[];
  canal: Item['canal'];
  propuestaId: number;
  pendiente: boolean;
  onSubidos: () => Promise<void>;
}) {
  const imagenes = documentos.filter((d) => esImagen(d.mime));
  const otros = documentos.filter((d) => !esImagen(d.mime));
  const [subiendo, setSubiendo] = useState(false);
  const [errorSubida, setErrorSubida] = useState<string | null>(null);

  const subir = async (e: ChangeEvent<HTMLInputElement>) => {
    const ficheros = [...(e.target.files ?? [])];
    e.target.value = '';
    if (ficheros.length === 0) return;
    setSubiendo(true);
    setErrorSubida(null);
    try {
      await subirDocumentos(propuestaId, ficheros);
      toast(ficheros.length === 1 ? 'Documento añadido' : `${ficheros.length} documentos añadidos`);
      await onSubidos();
    } catch (err) {
      setErrorSubida(mensaje(err, 'No se ha podido subir: vuelve a intentarlo'));
    } finally {
      setSubiendo(false);
    }
  };

  return (
    <section className="bloque-propuesta documentos-llegados" aria-label="Documentos">
      <h3>Documentos</h3>
      {documentos.length === 0 && (
        <p className="ayuda">
          {canal === 'CLAUDE'
            ? 'Claude no ha subido la ficha técnica ni fotos. Pídele en la conversación que las suba (herramienta subir_documentos) o súbelas aquí.'
            : 'No llegó ningún documento.'}
        </p>
      )}
      {pendiente && (
        <div className="botones">
          <label className="boton subir" aria-disabled={subiendo}>
            {subiendo ? 'Subiendo…' : 'Añadir la ficha técnica o fotos'}
            <input type="file" multiple accept=".pdf,image/*,.heic,.heif" disabled={subiendo} onChange={(e) => void subir(e)} />
          </label>
        </div>
      )}
      {errorSubida && (
        <p className="error" role="alert">
          {errorSubida}
        </p>
      )}
      {otros.length > 0 && (
        <div className="docs">
          {otros.map((d) => (
            <a key={d.id} className="doc" href={documentoUrl(d.id)} target="_blank" rel="noopener">
              <Icono nombre="pdf" />
              <span>
                {d.nombre}
                <small>{tamanoTexto(d.tamano)} · se abre en otra pestaña</small>
              </span>
            </a>
          ))}
        </div>
      )}
      {imagenes.length > 0 && (
        <div className="miniaturas">
          {imagenes.map((d) => (
            <figure key={d.id}>
              <a href={documentoUrl(d.id)} target="_blank" rel="noopener" aria-label={`Abrir ${d.nombre} en otra pestaña`}>
                <img
                  src={miniaturaUrl(d.id)}
                  alt=""
                  loading="lazy"
                  // Si el servidor no da la versión en JPEG, se prueba una vez con el original.
                  onError={(e) => {
                    const img = e.currentTarget;
                    if (img.dataset.original) return;
                    img.dataset.original = 'si';
                    img.src = documentoUrl(d.id);
                  }}
                />
              </a>
              <figcaption className="meta">{d.nombre}</figcaption>
            </figure>
          ))}
        </div>
      )}
    </section>
  );
}

/** Lo que la ficha dice y el modelo no guarda: la piel, el color y el resumen de por qué llega el documento. */
function DeLaFicha({ detalle }: { detalle: DetalleModelo }) {
  const { datos } = detalle;
  const filas: [string, string | null][] = [
    ['Por qué llega', datos.comentarios],
    ['Piel', datos.piel],
    ['Color', datos.color],
  ];
  const avisos = avisosDeCampo(detalle.avisos ?? [], ...CAMPOS_MODELO.deLaFicha);
  if (!filas.some(([, valor]) => valor?.trim()) && avisos.length === 0) return null;
  return (
    <section className="de-la-ficha" aria-label="Lo que dice la ficha">
      <dl>
        {filas.map(
          ([rotulo, valor]) =>
            valor?.trim() && (
              <div key={rotulo}>
                <dt>{rotulo}</dt>
                <dd>{valor}</dd>
              </div>
            ),
        )}
      </dl>
      <AvisosCampo avisos={avisos} />
      <p className="ayuda">Lo dice la ficha; no se guarda en el modelo.</p>
    </section>
  );
}

function Cabecera({ p }: { p: Item }) {
  const estado = estadoPropuesta(p.estado);
  return (
    <div className="ficha cabecera-modificacion">
      <div className="texto">
        <h2>{tituloPropuesta(p)}</h2>
        <span className="meta">
          <span className="etiqueta">{p.nombreTipo}</span>
          <span className={`pill ${estado.pill}`}>{estado.texto}</span>
          <span>
            {origenTexto(p)} · {hace(p.creada)}
          </span>
        </span>
        {p.asunto?.trim() && p.asunto.trim() !== tituloPropuesta(p) && <span className="meta">Asunto: {p.asunto}</span>}
      </div>
    </div>
  );
}

export default function Propuesta({ id, onCambiado }: { id: number; onCambiado: () => void }) {
  const navegar = useNavigate();
  const [detalle, setDetalle] = useState<Detalle | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [errorAccion, setErrorAccion] = useState<string | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const dialogo = useRef<HTMLDialogElement>(null);
  const [motivo, setMotivo] = useState('');
  const [errorDescarte, setErrorDescarte] = useState<string | null>(null);

  // La última versión del aviso a la lista, sin que cada pintado del padre vuelva a pedir el detalle.
  const avisar = useRef(onCambiado);
  useEffect(() => {
    avisar.current = onCambiado;
  }, [onCambiado]);

  // Solo vale la respuesta de la última petición: una recarga vieja que llega tarde se tira.
  const peticion = useRef(0);
  const cargar = useCallback(() => {
    const esta = ++peticion.current;
    setError(null);
    return detallePropuesta(id)
      .then((d) => {
        if (esta === peticion.current) setDetalle(d);
      })
      .catch((e: unknown) => {
        if (esta === peticion.current) setError(mensaje(e, 'No se ha podido cargar la propuesta'));
      });
  }, [id]);

  useEffect(() => {
    void cargar();
    return () => {
      peticion.current++;
    };
  }, [cargar]);

  // Si falla la primera carga no hay nada que enseñar; si falla una recarga, se queda lo que había con el error debajo.
  if (!detalle) {
    return error ? (
      <div className="vacio">
        <b>{error}</b>
        <button className="boton" type="button" onClick={() => void cargar()}>
          Reintentar
        </button>
      </div>
    ) : null;
  }

  const p = detalle.propuesta;
  const pendiente = p.estado === 'PENDIENTE';
  const avisos = detalle.avisos ?? [];
  const documentos = detalle.documentos ?? [];

  const aceptar = async (envio: EnvioAceptar) => {
    if (ocupado) return;
    setOcupado(true);
    setErrorAccion(null);
    try {
      const respuesta = await aceptarPropuesta(id, envio);
      toast('Propuesta aceptada');
      avisar.current();
      const enlace = respuesta?.enlace ?? null;
      const ruta = rutaEnApp(enlace);
      // Lo creado se abre al momento; sin enlace, la propuesta se queda a la vista, ya aceptada.
      if (ruta) navegar(ruta);
      else if (enlace) window.location.assign(enlace);
      else await cargar();
    } catch (e) {
      setErrorAccion(mensaje(e, 'No se ha podido aceptar la propuesta'));
      // Lo que había ha cambiado (el modelo ya existe, otro la ha resuelto, la cola es otra): se vuelve a pedir.
      if (pideRecargar(e)) {
        await cargar();
        avisar.current();
      }
    } finally {
      setOcupado(false);
    }
  };

  const abrirDescarte = () => {
    setMotivo('');
    setErrorDescarte(null);
    dialogo.current?.showModal();
  };

  const descartar = async (e: FormEvent) => {
    e.preventDefault();
    setOcupado(true);
    setErrorDescarte(null);
    try {
      await descartarPropuesta(id, motivo.trim());
      dialogo.current?.close();
      toast('Propuesta descartada');
      setErrorAccion(null);
      await cargar();
      avisar.current();
    } catch (err) {
      setErrorDescarte(mensaje(err, 'No se ha podido descartar la propuesta'));
    } finally {
      setOcupado(false);
    }
  };

  const generales = avisosGenerales(avisos, camposConSitio(p.tipo));

  return (
    <div className="detalle propuesta-detalle">
      <section className="llegado" aria-label="Lo que llegó">
        <div className="llegado-texto">
          <Cabecera p={p} />

          {!pendiente && (
            <div className="estado-cerrada">
              <b>
                {p.estado === 'ACEPTADA' && <Icono nombre="ok" />} {estadoPropuesta(p.estado).texto}
              </b>
              {(p.resueltaPor || p.resueltaEn) && (
                <span className="meta">
                  {p.resueltaPor ? `por ${p.resueltaPor}` : ''}
                  {p.resueltaPor && p.resueltaEn ? ' · ' : ''}
                  {p.resueltaEn ? hace(p.resueltaEn) : ''}
                </span>
              )}
              {p.enlace && <EnlaceCreado enlace={p.enlace} />}
            </div>
          )}
    
          {generales.length > 0 && (
            <div className="avisos-propuesta">
              <AvisosCampo avisos={generales} />
            </div>
          )}
    
          {esTipoModelo(p.tipo) && <DeLaFicha detalle={detalle as DetalleModelo} />}
    
          {detalle.instruccion?.trim() && (
            <details className="plegado">
              <summary>Lo que escribió quien lo mandó</summary>
              <p>{detalle.instruccion.trim()}</p>
            </details>
          )}
          {detalle.texto?.trim() && (
            <details className="plegado">
              <summary>{p.canal === 'CORREO' ? 'Lo que decía el correo' : 'El texto que llegó'}</summary>
              <p>{detalle.texto.trim()}</p>
            </details>
          )}
        </div>
        <Documentos documentos={documentos} canal={p.canal} propuestaId={p.id} pendiente={pendiente} onSubidos={cargar} />
      </section>

      <section className="propuesto" aria-label="Lo que se propone">
        <h3>Lo que se propone</h3>
        {/* Con key por estado: al resolverse, el formulario se monta de nuevo con lo que quedó guardado, ya en solo lectura. */}
        {esTipoModelo(p.tipo) ? (
          <PropuestaModelo
            key={p.estado}
            detalle={detalle as DetalleModelo}
            tipo={p.tipo}
            soloLectura={!pendiente}
            ocupado={ocupado}
            onAceptar={(envio) => void aceptar(envio)}
            onDescartar={abrirDescarte}
          />
        ) : esOrdenTaller(p.tipo) ? (
          <PropuestaOrden
            key={p.estado}
            detalle={detalle as DetalleOrden}
            soloLectura={!pendiente}
            ocupado={ocupado}
            onAceptar={(envio) => void aceptar(envio)}
            onDescartar={abrirDescarte}
          />
        ) : (
          <p className="aviso-fijo">
            Las propuestas de tipo «{p.nombreTipo}» no se aceptan en esta pantalla. <a href={`/propuestas/${p.id}`}>Abrirla en la pantalla de propuestas del menú</a>
          </p>
        )}
  
        {(errorAccion || error) && (
          <p className="error" role="alert">
            {errorAccion ?? error}
          </p>
        )}
      </section>

      <dialog ref={dialogo} className="dialogo" aria-labelledby={`titulo-descartar-propuesta-${id}`}>
        <form onSubmit={(e) => void descartar(e)}>
          <h2 id={`titulo-descartar-propuesta-${id}`}>Descartar «{tituloPropuesta(p)}»</h2>
          <p className="ayuda">No se crea nada. La propuesta queda entre las resueltas, con sus documentos.</p>
          <label className="campo">
            Motivo (opcional)
            <textarea rows={3} value={motivo} onChange={(e) => setMotivo(e.target.value)} />
          </label>
          {errorDescarte && <p className="error">{errorDescarte}</p>}
          <div className="botones">
            <button className="boton peligro" type="submit" disabled={ocupado}>
              Descartar
            </button>
            <button className="boton" type="button" onClick={() => dialogo.current?.close()}>
              Cancelar
            </button>
          </div>
        </form>
      </dialog>
    </div>
  );
}
