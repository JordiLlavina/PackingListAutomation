// El formulario de una propuesta de PROTOTIPO o de MODELO_NUEVO (el mismo:
// solo cambia lo que se exige para aceptar). Lo que la IA leyó de la ficha
// llega ya casado por el servidor: el cliente y la temporada solo vienen
// elegidos si casaron exactos con el catálogo; si no, se dice lo que ponía el
// documento y se eligen a mano. La piel, el color y los comentarios se enseñan
// pero no se guardan: el modelo no tiene dónde.
//
// Si el modelo ya existe, aceptar no lo toca: solo le añade la ficha técnica
// y las fotos elegidas, y por eso sus casillas quedan apagadas (lo que se
// tecleara no iría a ningún sitio).
//
// Debajo, las imágenes de los documentos que podrían ser foto del modelo
// (las adjuntas, las incrustadas en el PDF y sus páginas pintadas), todas sin
// marcar: solo entran las que se tocan, o el catálogo se llenaría de logos y
// muestras de color.
import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { alternarEnTira } from '../comun/modelos';
import {
  CAMPOS_MODELO,
  avisosDeCampo,
  candidatasDe,
  datosDeModelo,
  faltaEnModelo,
  formularioModelo,
  queSeApaga,
  temporadasDe,
  type Candidata,
  type DetalleModelo,
  type EnvioAceptar,
  type FormModelo,
  type Opcion,
  type TipoModelo,
} from '../comun/propuestas';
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

/** Las opciones de un desplegable, con la elegida aunque no esté en la lista: un `select` con un valor sin opción enseñaría otra cosa de la que se va a mandar. */
function conElegida(opciones: Opcion[], valor: string): Opcion[] {
  return valor === '' || opciones.some((o) => o.clave === valor) ? opciones : [...opciones, { clave: valor, texto: valor }];
}

export default function PropuestaModelo({ detalle, tipo, soloLectura, ocupado, onAceptar, onDescartar }: Props) {
  const { propuesta, datos, opciones } = detalle;
  const avisos = detalle.avisos ?? [];
  const [form, setForm] = useState<FormModelo>(() => formularioModelo(datos));
  const [candidatas, setCandidatas] = useState<Candidata[] | null>(null);
  const [errorCandidatas, setErrorCandidatas] = useState(false);
  const [intento, setIntento] = useState(0);
  /** Las claves de las candidatas tocadas; de partida, ninguna. */
  const [marcadas, setMarcadas] = useState<string[]>([]);

  // Las candidatas se piden aparte y al abrir: el servidor las saca de los PDF en ese momento y las guarda media hora.
  useEffect(() => {
    if (soloLectura) return;
    let vigente = true;
    setErrorCandidatas(false);
    candidatasDe(propuesta.id)
      .then((c) => vigente && setCandidatas(c ?? []))
      .catch(() => vigente && setErrorCandidatas(true));
    return () => {
      vigente = false;
    };
  }, [propuesta.id, soloLectura, intento]);

  const existente = opciones.existente ?? null;
  const { identidad: apagado, loQueNoSeGuarda: sinEfecto } = queSeApaga(existente !== null, soloLectura || ocupado);
  const clientes = opciones.clientes ?? [];
  const temporadas = temporadasDe(opciones.temporadas ?? [], form.cliente);
  // Una temporada que no es del cliente elegido no se manda: el desplegable no la enseñaría.
  const temporadaId = temporadas.some((t) => String(t.id) === form.temporadaId) ? form.temporadaId : '';
  const nuevos = datosDeModelo(datos, { ...form, temporadaId }, existente);
  const falta = soloLectura ? [] : faltaEnModelo(tipo, nuevos, existente !== null);
  const de = (campos: readonly string[]) => avisosDeCampo(avisos, ...campos);

  const poner = (cambios: Partial<FormModelo>) => setForm((antes) => ({ ...antes, ...cambios }));
  // Las temporadas son de un cliente: al cambiarlo, la elegida deja de valer.
  const ponerCliente = (cliente: string) => poner({ cliente, temporadaId: '' });

  const aceptar = () => {
    if (falta.length > 0) return;
    // Solo las que siguen entre las candidatas (tras un «Reintentar» pueden ser otras).
    const fotos = marcadas.filter((clave) => candidatas?.some((c) => c.clave === clave));
    onAceptar({ datos: nuevos, fotos });
  };

  const deLaFicha: [string, string | null][] = [
    ['Piel', datos.piel],
    ['Color', datos.color],
    ['Comentarios', datos.comentarios],
  ];
  const hayDeLaFicha = deLaFicha.some(([, valor]) => valor?.trim()) || de(CAMPOS_MODELO.deLaFicha).length > 0;

  return (
    <form className="formulario propuesta" onSubmit={(e) => e.preventDefault()}>
      {/* Solo mientras se puede aceptar: en una ya resuelta hablaría en futuro de algo que ya pasó. */}
      {existente && !soloLectura && (
        <p className="aviso-fijo" role="status">
          <b>Este modelo ya existe ({existente.texto})</b>:{' '}
          {opciones.asignaReferencia
            ? `es el prototipo que todavía no tenía referencia. Al aceptar se le asigna  y se le añaden la ficha técnica y las fotos elegidas; lo demás no cambia.`
            : 'al aceptar solo se le añaden la ficha técnica y las fotos elegidas.'}{' '}
          <Link to={`/modelos/${existente.id}`}>Ver el modelo</Link>
          <br />
          Si no es ese, corrige el cliente, la referencia o el nombre de prototipo y acepta: se vuelve a mirar.
        </p>
      )}
      <AvisosCampo avisos={de(CAMPOS_MODELO.existente)} />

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
          Temporada{tipo === 'MODELO_NUEVO' && ' (opcional)'}
          <select value={temporadaId} disabled={apagado || form.cliente === ''} onChange={(e) => poner({ temporadaId: e.target.value })}>
            <option value="">{form.cliente === '' ? 'Elige antes el cliente' : temporadas.length === 0 ? 'Este cliente no tiene temporadas guardadas' : 'Elige la temporada'}</option>
            {temporadas.map((t) => (
              <option key={t.id} value={String(t.id)}>
                {t.temporada}
              </option>
            ))}
          </select>
        </label>
        {temporadaId === '' && <Leido texto={datos.temporadaLeida} />}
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
          <input value={form.nombre} maxLength={200} disabled={sinEfecto} autoComplete="off" onChange={(e) => poner({ nombre: e.target.value })} />
        </label>
        <AvisosCampo avisos={de(CAMPOS_MODELO.nombre)} />
      </div>

      <div className="filtros">
        <div className="con-avisos">
          <label className="campo">
            Tipo de artículo
            <select value={form.tipoArticulo} disabled={sinEfecto} onChange={(e) => poner({ tipoArticulo: e.target.value })}>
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
        <div className="con-avisos">
          <label className="campo">
            Etapa
            <select value={form.etapa} disabled={sinEfecto} onChange={(e) => poner({ etapa: e.target.value })}>
              {form.etapa === '' && <option value="">Elige la etapa</option>}
              {conElegida(opciones.etapas ?? [], form.etapa).map((t) => (
                <option key={t.clave} value={t.clave}>
                  {t.texto}
                </option>
              ))}
            </select>
          </label>
          <AvisosCampo avisos={de(CAMPOS_MODELO.etapa)} />
        </div>
      </div>

      {hayDeLaFicha && (
        <section className="de-la-ficha" aria-label="Piel, color y comentarios de la ficha">
          <p className="ayuda">Lo dice la ficha; no se guarda en el modelo.</p>
          <dl>
            {deLaFicha.map(
              ([rotulo, valor]) =>
                valor?.trim() && (
                  <div key={rotulo}>
                    <dt>{rotulo}</dt>
                    <dd>{valor}</dd>
                  </div>
                ),
            )}
          </dl>
          <AvisosCampo avisos={de(CAMPOS_MODELO.deLaFicha)} />
        </section>
      )}

      {!soloLectura && (
        <section className="fotos-propuesta" aria-label="Fotos del modelo">
          <h3>Fotos del modelo</h3>
          {candidatas === null ? (
            errorCandidatas ? (
              <p className="ayuda">
                No se han podido sacar las imágenes de los documentos; la propuesta se puede aceptar igual, sin fotos.{' '}
                <button className="enlace" type="button" onClick={() => setIntento((n) => n + 1)}>
                  Reintentar
                </button>
              </p>
            ) : (
              <p className="ayuda">Sacando las imágenes de los documentos…</p>
            )
          ) : candidatas.length === 0 ? (
            <p className="ayuda">Los documentos no traen ninguna imagen que pueda ser foto del modelo.</p>
          ) : (
            <>
              <p className="ayuda">
                Toca las que son del modelo: las que no marques no se guardan.
                {marcadas.length > 0 && <b> {marcadas.length === 1 ? '1 elegida.' : `${marcadas.length} elegidas.`}</b>}
              </p>
              <div className="candidatas">
                {candidatas.map((c) => {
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
        </section>
      )}

      {!soloLectura && (
        <p className="ayuda">
          ¿No es de este tipo? Se cambia en <a href={`/propuestas/${propuesta.id}`}>la pantalla de propuestas</a>, que la vuelve a leer.
        </p>
      )}
      {!soloLectura && (
        <BotonesPropuesta
          falta={falta}
          ocupado={ocupado}
          textoAceptar={existente ? 'Aceptar y añadir al modelo' : tipo === 'PROTOTIPO' ? 'Aceptar y crear el prototipo' : 'Aceptar y crear el modelo'}
          onAceptar={aceptar}
          onDescartar={onDescartar}
        />
      )}
    </form>
  );
}
