// El formulario de una propuesta de PROTOTIPO o de MODELO_NUEVO (el mismo:
// solo cambia lo que se exige para aceptar): es «lo que se propone», debajo
// del resumen de lo que llegó, y ocupa todo el ancho. Lo que la IA leyó de la
// ficha llega ya casado por el servidor: el cliente y la temporada solo vienen
// elegidos si casaron exactos con el catálogo; si no, se dice lo que ponía el
// documento y se eligen a mano. Si el documento nombra una temporada que el
// cliente no tiene guardada, se puede crear aquí mismo (vacía: ningún excel es
// obligatorio), y el lápiz abre la pantalla de temporadas en otra pestaña.
//
// Todos los campos del modelo se pueden cambiar, también cuando el modelo ya
// existe: entonces aceptar no da de alta otro, le añade la ficha técnica y las
// fotos elegidas y le guarda el nombre, el tipo y la etapa que se dejen aquí
// (que parten de lo que ya tiene). La etapa se elige con tres botones:
// Prototipo, Muestras y Producción.
//
// Debajo, las fotos del modelo: cada PDF con su enlace y «Elegir sus fotos»,
// que abre sus imágenes (las incrustadas y sus páginas pintadas) en un
// emergente, como en la carga en batería; y las imágenes adjuntas. Solo entran
// las que se marcan, o el catálogo se llenaría de logos y muestras de color.
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { ErrorApi } from '../comun/api';
import { Icono } from '../comun/iconos';
import { alternarEnTira, tamanoTexto } from '../comun/modelos';
import {
  CAMPOS_MODELO,
  avisosDeCampo,
  botonesEtapa,
  candidatasDe,
  conTemporadasDe,
  crearTemporada,
  datosDeModelo,
  documentoUrl,
  esPdf,
  faltaEnModelo,
  formularioConExistente,
  formularioModelo,
  marcarDelPdf,
  temporadaPorCrear,
  temporadasDe,
  temporadasDelCliente,
  type Candidata,
  type DetalleModelo,
  type DocumentoEntrada,
  type EnvioAceptar,
  type FormModelo,
  type Opcion,
  type TemporadaOpcion,
  type TipoModelo,
} from '../comun/propuestas';
import ElegirFotosDePdf from './ElegirFotosDePdf';
import { AvisosCampo, BotonesPropuesta, Leido } from './PropuestaPartes';

type Props = {
  detalle: DetalleModelo;
  tipo: TipoModelo;
  /** Ya resuelta: se ve lo que se aceptó o se descartó, sin tocar nada. */
  soloLectura: boolean;
  ocupado: boolean;
  onAceptar: (envio: EnvioAceptar) => void;
  onDescartar: () => void;
};

/** El valor del desplegable de temporada que abre la casilla para crear una. */
const NUEVA = '__nueva';

/** Las opciones de un desplegable, con la elegida aunque no esté en la lista: un `select` con un valor sin opción enseñaría otra cosa de la que se va a mandar. */
function conElegida(opciones: Opcion[], valor: string): Opcion[] {
  return valor === '' || opciones.some((o) => o.clave === valor) ? opciones : [...opciones, { clave: valor, texto: valor }];
}

export default function PropuestaModelo({ detalle, tipo, soloLectura, ocupado, onAceptar, onDescartar }: Props) {
  const { propuesta, datos, opciones } = detalle;
  const avisos = detalle.avisos ?? [];
  const [form, setForm] = useState<FormModelo>(() => formularioModelo(datos));
  /** Las imágenes adjuntas que pueden ser foto; null mientras se piden. */
  const [adjuntas, setAdjuntas] = useState<Candidata[] | null>(null);
  const [errorCandidatas, setErrorCandidatas] = useState(false);
  const [intento, setIntento] = useState(0);
  /** Por PDF, las imágenes ya sacadas (valen media hora) y las elegidas en su emergente. */
  const [sacadasPdf, setSacadasPdf] = useState<Record<number, Candidata[]>>({});
  const [elegidasPdf, setElegidasPdf] = useState<Record<number, Candidata[]>>({});
  const [pdfAbierto, setPdfAbierto] = useState<DocumentoEntrada | null>(null);
  /** Las claves de las candidatas tocadas; de partida, ninguna. */
  const [marcadas, setMarcadas] = useState<string[]>([]);
  const documentos = detalle.documentos ?? [];
  const pdfs = documentos.filter(esPdf);
  // Al subir un documento nuevo, las adjuntas se vuelven a pedir.
  const idsDocumentos = documentos.map((d) => d.id).join(',');
  /** Las temporadas que se pueden elegir: las que vinieron, más las creadas aquí o en la otra pestaña. */
  const [todasTemporadas, setTodasTemporadas] = useState<TemporadaOpcion[]>(() => opciones.temporadas ?? []);
  const [eligeTemporada, setEligeTemporada] = useState('');
  const [nombreNueva, setNombreNueva] = useState('');
  const [creando, setCreando] = useState(false);
  const [errorTemporada, setErrorTemporada] = useState<string | null>(null);

  // Las adjuntas se piden aparte y al abrir, sin abrir ningún PDF: las de un PDF se sacan en su emergente.
  useEffect(() => {
    if (soloLectura) return;
    let vigente = true;
    setErrorCandidatas(false);
    candidatasDe(propuesta.id, { adjuntas: true })
      .then((c) => vigente && setAdjuntas(c ?? []))
      .catch(() => vigente && setErrorCandidatas(true));
    return () => {
      vigente = false;
    };
  }, [propuesta.id, soloLectura, intento, idsDocumentos]);

  /** Las que se enseñan entre las fotos: las adjuntas y las elegidas de cada PDF, en el orden de los documentos. */
  const fotos = [...(adjuntas ?? []), ...pdfs.flatMap((d) => elegidasPdf[d.id] ?? [])];
  const marcadasDe = (documento: DocumentoEntrada) =>
    (elegidasPdf[documento.id] ?? []).filter((c) => marcadas.includes(c.clave)).length;
  const usarDelPdf = (documento: DocumentoEntrada, delPdf: Candidata[], elegidas: string[]) => {
    setMarcadas((antes) => marcarDelPdf(antes, delPdf, elegidas));
    setElegidasPdf((antes) => ({ ...antes, [documento.id]: delPdf.filter((c) => elegidas.includes(c.clave)) }));
  };

  const existente = opciones.existente ?? null;

  // Si tras corregir la identidad el servidor da con OTRO modelo que ya existe, el formulario pasa a tener su
  // etapa, su nombre y su tipo: al aceptar se guardan, y no pueden quedarse los del anterior sin que se vea.
  const existenteVisto = useRef(existente?.id ?? null);
  useEffect(() => {
    const id = existente?.id ?? null;
    if (id === existenteVisto.current) return;
    existenteVisto.current = id;
    if (existente) setForm((antes) => formularioConExistente(antes, existente));
  }, [existente]);

  // Las temporadas del cliente se vuelven a pedir al elegirlo y al volver a esta pestaña: quien la crea en
  // /temporadas (el lápiz la abre en otra) la ve aquí sin recargar.
  const refrescarTemporadas = useCallback((cliente: string) => {
    if (!cliente) return;
    temporadasDelCliente(cliente)
      .then((delCliente) => setTodasTemporadas((antes) => conTemporadasDe(antes, cliente, delCliente)))
      .catch(() => undefined);
  }, []);
  useEffect(() => {
    if (soloLectura || !form.cliente) return;
    refrescarTemporadas(form.cliente);
    const alVolver = () => refrescarTemporadas(form.cliente);
    window.addEventListener('focus', alVolver);
    return () => window.removeEventListener('focus', alVolver);
  }, [form.cliente, soloLectura, refrescarTemporadas]);

  const apagado = soloLectura || ocupado;
  const clientes = opciones.clientes ?? [];
  const temporadas = temporadasDe(todasTemporadas, form.cliente);
  // Una temporada que no es del cliente elegido no se manda: el desplegable no la enseñaría.
  const temporadaId = temporadas.some((t) => String(t.id) === form.temporadaId) ? form.temporadaId : '';
  const porCrear = temporadaId === '' ? temporadaPorCrear(todasTemporadas, form.cliente, datos.temporadaLeida) : null;
  const nuevos = datosDeModelo(datos, { ...form, temporadaId }, existente);
  const falta = soloLectura ? [] : faltaEnModelo(tipo, nuevos, existente !== null);
  const de = (campos: readonly string[]) => avisosDeCampo(avisos, ...campos);
  const nombreCliente = clientes.find((c) => c.clave === form.cliente)?.nombre ?? form.cliente;

  const poner = (cambios: Partial<FormModelo>) => setForm((antes) => ({ ...antes, ...cambios }));
  // Las temporadas son de un cliente: al cambiarlo, la elegida deja de valer.
  const ponerCliente = (cliente: string) => {
    poner({ cliente, temporadaId: '' });
    setEligeTemporada('');
    setErrorTemporada(null);
  };
  const elegirTemporada = (valor: string) => {
    setErrorTemporada(null);
    setEligeTemporada(valor === NUEVA ? NUEVA : '');
    if (valor === NUEVA) {
      setNombreNueva(datos.temporadaLeida?.trim() ?? '');
      return;
    }
    poner({ temporadaId: valor });
  };

  /** Crea la temporada vacía y la deja elegida. Si ya existía (creada en otra pestaña), se recargan y se elige esa. */
  const crear = async (nombre: string) => {
    const limpio = nombre.trim();
    if (!limpio || !form.cliente || creando) return;
    setCreando(true);
    setErrorTemporada(null);
    try {
      const creada = await crearTemporada(form.cliente, limpio);
      setTodasTemporadas((antes) => [...antes, creada]);
      poner({ temporadaId: String(creada.id) });
      setEligeTemporada('');
    } catch (e) {
      setErrorTemporada(e instanceof ErrorApi ? e.message : 'No se ha podido crear la temporada');
      refrescarTemporadas(form.cliente);
    } finally {
      setCreando(false);
    }
  };

  const aceptar = () => {
    if (falta.length > 0) return;
    // Solo las que siguen entre las fotos (tras un «Reintentar» pueden ser otras).
    onAceptar({ datos: nuevos, fotos: marcadas.filter((clave) => fotos.some((c) => c.clave === clave)) });
  };

  const etapas = botonesEtapa(opciones.etapas ?? [], form.etapa);

  return (
    <form className="formulario propuesta propuesta-modelo" onSubmit={(e) => e.preventDefault()}>
      {/* Solo mientras se puede aceptar: en una ya resuelta hablaría en futuro de algo que ya pasó. */}
      {existente && !soloLectura && (
        <p className="aviso-fijo" role="status">
          <b>Este modelo ya existe ({existente.texto})</b>:{' '}
          {opciones.asignaReferencia ? `es el prototipo que todavía no tenía referencia; al aceptar se le asigna ${opciones.asignaReferencia}, ` : 'al aceptar '}
          se le añaden la ficha técnica y las fotos elegidas, y se guardan el nombre, el tipo y la etapa que dejes aquí.{' '}
          <Link to={`/modelos/${existente.id}`}>Ver el modelo</Link>
          <br />
          Si no es ese, corrige el cliente, la referencia o el nombre de prototipo y acepta: se vuelve a mirar.
        </p>
      )}
      <AvisosCampo avisos={de(CAMPOS_MODELO.existente)} />

      <div className="con-avisos etapa-propuesta">
        <span className="rotulo" id={`etapa-${propuesta.id}`}>
          Etapa
        </span>
        <div className="segmentado" role="radiogroup" aria-labelledby={`etapa-${propuesta.id}`}>
          {etapas.map((e) => (
            <button
              key={e.clave}
              type="button"
              role="radio"
              aria-checked={form.etapa === e.clave}
              disabled={apagado}
              onClick={() => poner({ etapa: e.clave })}
            >
              {e.texto}
            </button>
          ))}
        </div>
        <AvisosCampo avisos={de(CAMPOS_MODELO.etapa)} />
      </div>

      <div className="rejilla-propuesta">
        <div className="con-avisos">
          <label className="campo">
            Cliente
            <select value={form.cliente} disabled={apagado} onChange={(e) => ponerCliente(e.target.value)}>
              <option value="">Elige el cliente</option>
              {conElegida(
                clientes.map((c) => ({ clave: c.clave, texto: c.nombre })),
                form.cliente,
              ).map((c) => (
                <option key={c.clave} value={c.clave}>
                  {c.texto}
                </option>
              ))}
            </select>
          </label>
          {form.cliente === '' && <Leido texto={datos.clienteLeido} />}
          <AvisosCampo avisos={de(CAMPOS_MODELO.cliente)} />
        </div>

        <div className="con-avisos">
          <label className="campo">
            <span className="etiqueta-con-accion">
              <span>Temporada{tipo === 'MODELO_NUEVO' && ' (opcional)'}</span>
              <a
                className="lapiz"
                href="/temporadas"
                target="_blank"
                rel="noopener"
                title="Añadir, editar o borrar temporadas guardadas (se abre en otra pestaña)"
                aria-label="Editar las temporadas guardadas (se abre en otra pestaña)"
              >
                <Icono nombre="lapiz" />
              </a>
            </span>
            <select
              value={eligeTemporada === NUEVA ? NUEVA : temporadaId}
              disabled={apagado || form.cliente === ''}
              onChange={(e) => elegirTemporada(e.target.value)}
            >
              <option value="">
                {form.cliente === '' ? 'Elige antes el cliente' : temporadas.length === 0 ? 'Este cliente no tiene temporadas guardadas' : 'Elige la temporada'}
              </option>
              {temporadas.map((t) => (
                <option key={t.id} value={String(t.id)}>
                  {t.temporada}
                </option>
              ))}
              {form.cliente !== '' && <option value={NUEVA}>Nueva temporada…</option>}
            </select>
          </label>
          {eligeTemporada === NUEVA && (
            <div className="nueva-temporada">
              <input
                aria-label="Nombre de la temporada nueva"
                value={nombreNueva}
                maxLength={60}
                placeholder="SS27"
                autoComplete="off"
                disabled={apagado || creando}
                onChange={(e) => setNombreNueva(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    void crear(nombreNueva);
                  }
                }}
              />
              <button className="boton pequeno" type="button" disabled={apagado || creando || !nombreNueva.trim()} onClick={() => void crear(nombreNueva)}>
                {creando ? 'Creando…' : 'Crear'}
              </button>
            </div>
          )}
          {porCrear && eligeTemporada !== NUEVA && !soloLectura && (
            <button className="boton pequeno crear-temporada" type="button" disabled={apagado || creando} onClick={() => void crear(porCrear)}>
              <Icono nombre="mas" /> {creando ? 'Creando…' : `Crear la temporada «${porCrear}» de ${nombreCliente}`}
            </button>
          )}
          {temporadaId === '' && <Leido texto={datos.temporadaLeida} />}
          {errorTemporada && (
            <span className="aviso-campo" data-revisar="true" role="alert">
              {errorTemporada}
            </span>
          )}
          <AvisosCampo avisos={de(CAMPOS_MODELO.temporada)} />
        </div>

        <div className="con-avisos">
          <label className="campo">
            Referencia{tipo === 'PROTOTIPO' && ' (si el cliente ya la ha dado)'}
            <input value={form.referencia} maxLength={80} disabled={apagado} autoComplete="off" onChange={(e) => poner({ referencia: e.target.value })} />
          </label>
          <AvisosCampo avisos={de(CAMPOS_MODELO.referencia)} />
        </div>

        <div className="con-avisos">
          <label className="campo">
            Nombre de prototipo
            <input
              value={form.nombrePrototipo}
              maxLength={80}
              disabled={apagado}
              autoComplete="off"
              placeholder="PROTO A"
              onChange={(e) => poner({ nombrePrototipo: e.target.value })}
            />
          </label>
          <AvisosCampo avisos={de(CAMPOS_MODELO.nombrePrototipo)} />
        </div>

        <div className="con-avisos">
          <label className="campo">
            Nombre
            <input value={form.nombre} maxLength={200} disabled={apagado} autoComplete="off" onChange={(e) => poner({ nombre: e.target.value })} />
          </label>
          <AvisosCampo avisos={de(CAMPOS_MODELO.nombre)} />
        </div>

        <div className="con-avisos">
          <label className="campo">
            Tipo de artículo
            <select value={form.tipoArticulo} disabled={apagado} onChange={(e) => poner({ tipoArticulo: e.target.value })}>
              {form.tipoArticulo === '' && <option value="">Elige el tipo</option>}
              {conElegida(opciones.tiposArticulo ?? [], form.tipoArticulo).map((t) => (
                <option key={t.clave} value={t.clave}>
                  {t.texto}
                </option>
              ))}
            </select>
          </label>
          <AvisosCampo avisos={de(CAMPOS_MODELO.tipoArticulo)} />
        </div>
      </div>

      {!soloLectura && (
        <section className="fotos-propuesta" aria-label="Fotos del modelo">
          <h3>Fotos del modelo</h3>
          {pdfs.length > 0 && (
            <ul className="fichas-pdf">
              {pdfs.map((d) => {
                const cuantas = marcadasDe(d);
                return (
                  <li key={d.id}>
                    <Icono nombre="pdf" />
                    <a href={documentoUrl(d.id)} target="_blank" rel="noopener">
                      {d.nombre}
                    </a>
                    <span className="meta">{tamanoTexto(d.tamano)}</span>
                    <button className="boton pequeno" type="button" disabled={ocupado} onClick={() => setPdfAbierto(d)}>
                      {cuantas > 0 ? `Cambiar sus fotos (${cuantas})` : 'Elegir sus fotos'}
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
          {errorCandidatas && (
            <p className="ayuda">
              No se han podido cargar las imágenes adjuntas; la propuesta se puede aceptar igual.{' '}
              <button className="enlace" type="button" onClick={() => setIntento((n) => n + 1)}>
                Reintentar
              </button>
            </p>
          )}
          {adjuntas === null && !errorCandidatas ? (
            <p className="ayuda">Cargando las imágenes…</p>
          ) : fotos.length === 0 ? (
            <p className="ayuda">
              {pdfs.length > 0
                ? 'Elige las fotos de cada PDF con «Elegir sus fotos»: ninguna se guarda sin marcarla.'
                : propuesta.canal === 'CLAUDE'
                  ? 'Claude no ha subido ninguna imagen ni ficha. Pídele que las suba (herramienta subir_documentos) o añádelas arriba, en Documentos.'
                  : 'No ha llegado ninguna imagen ni PDF. Puedes añadirlos arriba, en Documentos.'}
            </p>
          ) : (
            <>
              <p className="ayuda">
                Toca las que son del modelo: las que no marques no se guardan.
                {marcadas.length > 0 && <b> {marcadas.length === 1 ? '1 elegida.' : `${marcadas.length} elegidas.`}</b>}
              </p>
              <div className="candidatas">
                {fotos.map((c) => {
                  const marcada = marcadas.includes(c.clave);
                  return (
                    <figure key={c.clave} className={marcada ? 'marcada' : undefined}>
                      <button
                        className="tocar"
                        type="button"
                        aria-pressed={marcada}
                        aria-label={`${c.origen}: ${marcada ? 'es del modelo, tocar para quitarla' : 'tocar para elegirla'}`}
                        disabled={ocupado}
                        onClick={() => setMarcadas((antes) => alternarEnTira(antes, c.clave))}
                      >
                        <img src={c.url} alt="" loading="lazy" />
                      </button>
                      <figcaption>
                        <span className="meta">
                          {c.origen} · {c.ancho} × {c.alto}
                        </span>
                        <span className={marcada ? 'elegida' : 'meta'}>{marcada ? '✓ Es del modelo' : 'Sin elegir'}</span>
                      </figcaption>
                    </figure>
                  );
                })}
              </div>
            </>
          )}
          {pdfAbierto && (
            <ElegirFotosDePdf
              key={pdfAbierto.id}
              propuestaId={propuesta.id}
              documento={pdfAbierto}
              sacadas={sacadasPdf[pdfAbierto.id]}
              marcadas={marcadas}
              onSacadas={(c) => setSacadasPdf((antes) => ({ ...antes, [pdfAbierto.id]: c }))}
              onUsar={(delPdf, elegidas) => usarDelPdf(pdfAbierto, delPdf, elegidas)}
              onCerrar={() => setPdfAbierto(null)}
            />
          )}
        </section>
      )}

      {!soloLectura && propuesta.canal !== 'CLAUDE' && (
        <p className="ayuda">
          ¿No es de este tipo? Se cambia en <a href={`/propuestas/${propuesta.id}`}>la pantalla de propuestas</a>, que la vuelve a leer.
        </p>
      )}
      {!soloLectura && (
        <BotonesPropuesta
          falta={falta}
          ocupado={ocupado}
          textoAceptar={existente ? 'Aceptar y guardar en el modelo' : tipo === 'PROTOTIPO' ? 'Aceptar y crear el prototipo' : 'Aceptar y crear el modelo'}
          onAceptar={aceptar}
          onDescartar={onDescartar}
        />
      )}
    </form>
  );
}
