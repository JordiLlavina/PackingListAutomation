// Las propuestas de la IA que se aceptan en esta app, tal como las da
// /api/propuestas: lo que alguien reenvió al buzón, soltó en el menú o mandó
// desde Claude, ya leído y casado por el servidor, a la espera de que una
// persona del despacho lo acepte. Tres tipos: PROTOTIPO y MODELO_NUEVO (el
// mismo formulario) y ORDEN_TALLER. Nada se escribe hasta aceptar.
//
// Aquí van los tipos del contrato, las llamadas y lo que se calcula en el
// navegador, en funciones puras para poder probarlas: de dónde vino, qué falta
// para aceptar, dónde va cada aviso y cómo viaja lo tecleado. Las fechas
// llegan en ISO sin zona (hora local del servidor), que es como las lee hace().
import { ErrorApi, api } from './api';
import type { Usuario } from './admin';
import { extensionAudio } from './grabador';
import { puesto } from './modificaciones';

export type EstadoPropuesta = 'PENDIENTE' | 'ACEPTADA' | 'DESCARTADA';
/** Por dónde entró: un fichero soltado en la pantalla del menú, un correo reenviado al buzón o una sesión de Claude (MCP). */
export type Canal = 'FICHERO' | 'CORREO' | 'CLAUDE';

/** Una propuesta en la lista o en la cabecera de su detalle. */
export type Item = {
  id: number;
  /** La clave del tipo (`PROTOTIPO`, `MODELO_NUEVO`, `ORDEN_TALLER`); es texto y no una unión porque el servidor puede estrenar tipos. */
  tipo: string;
  nombreTipo: string;
  titulo: string | null;
  estado: EstadoPropuesta;
  creada: string;
  resueltaEn: string | null;
  resueltaPor: string | null;
  canal: Canal;
  /** Quién la mandó, si se sabe (un fichero soltado en el menú no tiene usuario). */
  solicitante: string | null;
  /** El asunto del correo, si vino por correo. */
  asunto: string | null;
  /** Cuántos avisos piden revisar un dato antes de aceptar. */
  avisosARevisar: number;
  /** La ruta de lo creado al aceptar (`/app/modelos/12`); null si no hay o sigue pendiente. */
  enlace: string | null;
};

export type Lista = { pendientes: Item[]; resueltas: Item[] };
export type Resumen = { pendientes: number };

/** Algo que el servidor quiere decir de la propuesta; con `campo`, va junto a esa casilla. Los de `revisar` se destacan. */
export type Aviso = { campo: string | null; texto: string; revisar: boolean };
export type DocumentoEntrada = { id: number; nombre: string; mime: string; tamano: number };

export type Opcion = { clave: string; texto: string };
export type ClienteOpcion = { clave: string; nombre: string };
/** Una temporada guardada; `cliente` es la clave de su cliente. */
export type TemporadaOpcion = { id: number; cliente: string; temporada: string };
/** Un modelo que ya existe, con el texto con que se enseña («ULL770 · CANDY POUCH BAG · AMI»). */
export type ModeloOpcion = { id: number; texto: string };
/** Una orden abierta de la cola del taller, para elegir delante de cuál va la nueva. */
export type OrdenEnCola = { id: number; puesto: number; titulo: string };

/** Lo leído de la ficha de un prototipo o de un modelo nuevo. `clienteLeido` y `temporadaLeida` son lo que ponía el documento, casara o no. */
export type DatosModelo = {
  /** La clave del cliente del catálogo; vacío si lo leído no casó con ninguno. */
  cliente: string | null;
  referencia: string | null;
  nombrePrototipo: string | null;
  nombre: string | null;
  temporadaId: number | null;
  temporadaLeida: string | null;
  clienteLeido: string | null;
  tipoArticulo: string | null;
  etapa: string | null;
  /** Piel, color y comentarios se enseñan pero no se guardan: el modelo no tiene dónde. */
  piel: string | null;
  color: string | null;
  comentarios: string | null;
  modeloId: number | null;
};

/** El modelo que ya existe, con lo que tiene ahora (las claves de su tipo y su etapa). */
export type ModeloExistente = ModeloOpcion & { nombre?: string | null; tipoArticulo?: string | null; etapa?: string | null };

export type OpcionesModelo = {
  clientes: ClienteOpcion[];
  temporadas: TemporadaOpcion[];
  tiposArticulo: Opcion[];
  etapas: Opcion[];
  /** El modelo que ya existe con esa identidad: aceptar no da de alta otro; le añade la ficha y las fotos y le guarda nombre, tipo y etapa. */
  existente: ModeloExistente | null;
  /** La referencia que se le asignará al aceptar, si el existente es un prototipo que aún no la tenía. */
  asignaReferencia?: string | null;
};

export type DatosOrden = {
  modeloId: number | null;
  modeloLeido: string | null;
  clienteLeido: string | null;
  titulo: string | null;
  texto: string | null;
  /** Las razones del cambio (claves de `opciones.razones`). */
  razones: string[];
  urgente: boolean;
  /** El id de la orden delante de la que va; null, al final de la cola. */
  antesDe: number | null;
  /** `2026-12-04`; null sin fecha. */
  fechaObjetivo: string | null;
};

export type OpcionesOrden = {
  /** Los modelos que podrían ser, cuando el servidor no ha podido quedarse con uno. */
  candidatos: ModeloOpcion[];
  razones: Opcion[];
  cola: OrdenEnCola[];
  /** El modelo que el servidor ha identificado; null si hay que elegirlo a mano. */
  modelo: ModeloOpcion | null;
};

export type Detalle<D = unknown, O = unknown> = {
  propuesta: Item;
  datos: D;
  avisos: Aviso[];
  documentos: DocumentoEntrada[];
  opciones: O;
  /** Lo que decía el correo (o el texto que llegó con el fichero). */
  texto: string | null;
  /** Lo que escribió quien lo mandó, encima de lo reenviado. */
  instruccion: string | null;
};
export type DetalleModelo = Detalle<DatosModelo, OpcionesModelo>;
export type DetalleOrden = Detalle<DatosOrden, OpcionesOrden>;

/** Una imagen de los documentos que podría ser foto del modelo; la `clave` es lo que vuelve al aceptar. */
export type Candidata = { clave: string; url: string; ancho: number; alto: number; origen: string };

/** El permiso de una sesión de Claude en un PC (MCP): de un usuario, con el nombre del PC. El token en sí solo se ve al crearlo. */
export type Token = {
  id: number;
  usuarioId: number;
  usuario: string | null;
  nombre: string | null;
  creado: string;
  ultimoUso: string | null;
  /** Cuándo se revocó; null si sigue valiendo. */
  revocado: string | null;
};
export type TokenCreado = { id: number; token: string };

/** La nota de voz que el despacho añade a una orden antes de aceptarla. */
export type NotaAceptar = { blob: Blob; duracionSeg: number };
/** Lo que se manda al aceptar: lo tecleado, las fotos marcadas (prototipo y modelo nuevo) y la nota de voz (orden). */
export type EnvioAceptar = { datos: object; fotos?: string[]; nota?: NotaAceptar | null };

// ---------- Llamadas ----------

export const listaPropuestas = () => api<Lista>('/api/propuestas');

export const resumenPropuestas = () => api<Resumen>('/api/propuestas/resumen');

export const detallePropuesta = (id: number) => api<Detalle>(`/api/propuestas/${id}`);

export const aceptarPropuesta = (id: number, envio: EnvioAceptar) =>
  api<{ enlace: string | null } | undefined>(`/api/propuestas/${id}/aceptar`, { method: 'POST', body: formDataAceptar(envio) });

export const descartarPropuesta = (id: number, motivo: string) =>
  api<void>(`/api/propuestas/${id}/descartar`, { method: 'POST', body: JSON.stringify({ motivo }) });

export const buscarModelos = (texto: string) => api<ModeloOpcion[]>(`/api/propuestas/buscar-modelos?texto=${encodeURIComponent(texto)}`);

/** Las temporadas guardadas de un cliente, como las da el alta de modelos. */
export const temporadasDelCliente = (cliente: string) =>
  api<{ id: number; temporada: string }[]>(`/api/temporadas?cliente=${encodeURIComponent(cliente)}`).then((ts) =>
    (ts ?? []).map((t) => ({ id: t.id, cliente, temporada: t.temporada })),
  );

/** Una temporada nueva y vacía (sin excels: se adjuntan después en /temporadas, si hacen falta). */
export const crearTemporada = (cliente: string, temporada: string) =>
  api<{ id: number; temporada: string }>('/api/temporadas', { method: 'POST', body: JSON.stringify({ cliente, temporada }) }).then(
    (t): TemporadaOpcion => ({ id: t.id, cliente, temporada: t.temporada }),
  );

/**
 * Las candidatas a foto salen de la ruta del menú (mismo origen, fuera de /api): el servidor las saca de los documentos al
 * pedirlas y las guarda media hora. Con `documento`, solo las de ese documento (el emergente de «Elegir sus fotos» de un
 * PDF); con `adjuntas`, solo las imágenes adjuntas, sin abrir ningún PDF.
 */
export const candidatasDe = (id: number, de: { documento?: number; adjuntas?: boolean } = {}) =>
  api<Candidata[]>(`/propuestas/${id}/candidatas${consultaCandidatas(de)}`);

/** Añade a mano la ficha técnica o fotos a una propuesta pendiente (la misma ruta que el detalle del menú). */
export function subirDocumentos(id: number, ficheros: File[]) {
  const cuerpo = new FormData();
  ficheros.forEach((f) => cuerpo.append('ficheros', f));
  return api<{ ok: boolean; guardados: string[] }>(`/propuestas/${id}/documentos`, { method: 'POST', body: cuerpo });
}

export const tokens = () => api<Token[]>('/api/propuestas/tokens');

export const crearToken = (usuarioId: number, nombre: string) =>
  api<TokenCreado>('/api/propuestas/tokens', { method: 'POST', body: JSON.stringify({ usuarioId, nombre }) });

export const revocarToken = (id: number) => api<void>(`/api/propuestas/tokens/${id}`, { method: 'DELETE' });

/** El documento tal como llegó; se abre en otra pestaña (el servidor prohíbe enmarcarlo: X-Frame-Options: DENY). */
export function documentoUrl(id: number): string {
  return `/propuestas/documento/${id}`;
}

/** Una imagen adjunta en JPEG, reducida y derecha: es lo que pinta la miniatura, porque una HEIC del móvil no la enseña el navegador. */
export function miniaturaUrl(id: number): string {
  return `/propuestas/documento/${id}/jpeg`;
}

// ---------- Funciones puras ----------

const TEXTO_CANAL: Record<Canal, string> = { CORREO: 'Por correo', FICHERO: 'Fichero soltado', CLAUDE: 'Desde Claude' };

/** «Por correo · Marta», «Fichero soltado», «Desde Claude · Marta»: por dónde llegó y, si se sabe, quién la mandó. */
export function origenTexto(p: Pick<Item, 'canal' | 'solicitante'>): string {
  const canal = TEXTO_CANAL[p.canal] ?? 'Recibida';
  const quien = p.solicitante?.trim();
  return quien ? `${canal} · ${quien}` : canal;
}

/** Lo que se enseña como título: el suyo o, sin él, el asunto del correo o el nombre del tipo. Nunca vacío. */
export function tituloPropuesta(p: Pick<Item, 'titulo' | 'asunto' | 'nombreTipo'>): string {
  return p.titulo?.trim() || p.asunto?.trim() || p.nombreTipo;
}

/** La pastilla de estado, con las clases que ya tiene la bandeja. */
export function estadoPropuesta(estado: EstadoPropuesta): { texto: string; pill: string } {
  switch (estado) {
    case 'PENDIENTE':
      return { texto: 'Pendiente', pill: 'nueva' };
    case 'ACEPTADA':
      return { texto: 'Aceptada', pill: 'hecha' };
    default:
      return { texto: 'Descartada', pill: 'descartada' };
  }
}

/** «1 dato por revisar», «3 datos por revisar». */
export function textoPorRevisar(n: number): string {
  return n === 1 ? '1 dato por revisar' : `${n} datos por revisar`;
}

/** El contador rojo de la pestaña: las pendientes; cero (y sin contador) mientras no se sabe o si el servidor no lo dice. */
export function numeroPropuestas(resumen: Resumen | null): number {
  const n = resumen?.pendientes;
  return typeof n === 'number' && Number.isFinite(n) && n > 0 ? n : 0;
}

export type TipoModelo = 'PROTOTIPO' | 'MODELO_NUEVO';

/** Prototipo y modelo nuevo comparten formulario: solo cambia lo que se exige para aceptar. */
export function esTipoModelo(tipo: string): tipo is TipoModelo {
  return tipo === 'PROTOTIPO' || tipo === 'MODELO_NUEVO';
}

export function esOrdenTaller(tipo: string): tipo is 'ORDEN_TALLER' {
  return tipo === 'ORDEN_TALLER';
}

function vacio(texto: string | null | undefined): boolean {
  return !texto || texto.trim() === '';
}

/**
 * Lo que falta para poder aceptar un prototipo o un modelo nuevo, con palabras
 * para enseñarlas; vacía = se puede. Un prototipo necesita cliente, temporada
 * (su nombre solo es único dentro de una) y nombre de prototipo o referencia;
 * un modelo nuevo, cliente y referencia. Si el modelo ya existe no falta nada:
 * aceptar no lo toca, solo le añade la ficha técnica y las fotos elegidas.
 */
export function faltaEnModelo(
  tipo: TipoModelo,
  datos: Pick<DatosModelo, 'cliente' | 'temporadaId' | 'referencia' | 'nombrePrototipo'>,
  yaExiste: boolean,
): string[] {
  if (yaExiste) return [];
  const falta: string[] = [];
  if (vacio(datos.cliente)) falta.push('Falta el cliente');
  if (tipo === 'PROTOTIPO') {
    if (datos.temporadaId === null) falta.push('Falta la temporada');
    if (vacio(datos.nombrePrototipo) && vacio(datos.referencia)) falta.push('Falta el nombre de prototipo o la referencia');
  } else if (vacio(datos.referencia)) {
    falta.push('Falta la referencia');
  }
  return falta;
}

/** Lo que falta para poder aceptar una orden al taller: el modelo y el título (lo mismo que exige una orden hecha a mano). */
export function faltaEnOrden(datos: Pick<DatosOrden, 'modeloId' | 'titulo'>): string[] {
  const falta: string[] = [];
  if (datos.modeloId === null) falta.push('Elige el modelo');
  if (vacio(datos.titulo)) falta.push('Falta el título');
  return falta;
}

/** Las temporadas guardadas del cliente elegido (por su clave); sin cliente, ninguna. */
export function temporadasDe(temporadas: TemporadaOpcion[], cliente: string): TemporadaOpcion[] {
  if (!cliente) return [];
  return temporadas.filter((t) => t.cliente === cliente);
}

/** Sin espacios y en mayúsculas: «fall 26» y «FALL26» son la misma temporada, como las casa el servidor. */
function compacto(texto: string): string {
  return texto.replace(/\s+/g, '').toUpperCase();
}

/**
 * La temporada que dice el documento y que ese cliente todavía no tiene
 * guardada, para ofrecer crearla; null si no dice ninguna, si no hay cliente
 * o si ya existe (entonces se elige en el desplegable).
 */
export function temporadaPorCrear(temporadas: TemporadaOpcion[], cliente: string, leida: string | null | undefined): string | null {
  const nombre = leida?.trim();
  if (!cliente || !nombre) return null;
  const buscada = compacto(nombre);
  return temporadasDe(temporadas, cliente).some((t) => compacto(t.temporada) === buscada) ? null : nombre;
}

/** Las temporadas con las de un cliente sustituidas por las que acaban de llegar (las de los demás no cambian). */
export function conTemporadasDe(temporadas: TemporadaOpcion[], cliente: string, delCliente: TemporadaOpcion[]): TemporadaOpcion[] {
  return [...temporadas.filter((t) => t.cliente !== cliente), ...delCliente];
}

/** Las etapas que se eligen con los tres botones, en su orden de vida. */
export const ETAPAS_DE_BOTON = ['PROTOTIPO', 'SMS', 'PRODUCCION'] as const;

/**
 * Los botones de la etapa: Prototipo, Muestras y Producción, con el texto que
 * da el servidor. Si la etapa actual es otra (un modelo que ya existe y está
 * inactivo), va también, al final: si no, no se vería cuál tiene.
 */
export function botonesEtapa(etapas: Opcion[], actual: string): Opcion[] {
  const texto = (clave: string) => etapas.find((e) => e.clave === clave)?.texto ?? clave;
  const botones: Opcion[] = ETAPAS_DE_BOTON.map((clave) => ({ clave, texto: texto(clave) }));
  if (actual && !botones.some((b) => b.clave === actual)) botones.push({ clave: actual, texto: texto(actual) });
  return botones;
}

/** Lo que se teclea de un prototipo o de un modelo nuevo; la temporada va como el valor de su desplegable. */
export type FormModelo = {
  cliente: string;
  temporadaId: string;
  referencia: string;
  nombrePrototipo: string;
  nombre: string;
  tipoArticulo: string;
  etapa: string;
};

/** Los datos leídos, como se teclean: lo nulo es una casilla vacía. */
export function formularioModelo(datos: DatosModelo): FormModelo {
  return {
    cliente: datos.cliente ?? '',
    temporadaId: datos.temporadaId === null || datos.temporadaId === undefined ? '' : String(datos.temporadaId),
    referencia: datos.referencia ?? '',
    nombrePrototipo: datos.nombrePrototipo ?? '',
    nombre: datos.nombre ?? '',
    tipoArticulo: datos.tipoArticulo ?? '',
    etapa: datos.etapa ?? '',
  };
}

/**
 * Lo tecleado, sobre los datos que llegaron (lo que no tiene casilla —piel,
 * color, lo leído— no se pierde): textos recortados y la temporada como número
 * o null. `modeloId` es el modelo que la pantalla enseña como ya existente (o
 * null): así el servidor sabe qué ha visto el despacho al aceptar.
 */
export function datosDeModelo(original: DatosModelo, form: FormModelo, existente: ModeloOpcion | null): DatosModelo {
  return {
    ...original,
    cliente: form.cliente.trim(),
    temporadaId: form.temporadaId === '' ? null : Number(form.temporadaId),
    referencia: form.referencia.trim(),
    nombrePrototipo: form.nombrePrototipo.trim(),
    nombre: form.nombre.trim(),
    tipoArticulo: form.tipoArticulo,
    etapa: form.etapa,
    modeloId: existente?.id ?? null,
  };
}

/** Lo que se teclea de una orden al taller; `antesDe` es el valor del desplegable de la cola (vacío, al final). */
export type FormOrden = {
  modelo: ModeloOpcion | null;
  titulo: string;
  texto: string;
  razones: string[];
  urgente: boolean;
  antesDe: string;
  fechaObjetivo: string;
};

/**
 * La orden leída, como se teclea. El modelo es el que identificó el servidor
 * o, si no, el de los datos cuando está entre los candidatos (de otro modo no
 * se sabría cómo enseñarlo: se elige a mano). Un «antes de» que ya no está en
 * la cola pasa a «al final», y una razón que ya no se ofrece se quita: mandarlos
 * sería un 400.
 */
export function formularioOrden(datos: DatosOrden, opciones: OpcionesOrden): FormOrden {
  const candidatos = opciones.candidatos ?? [];
  const cola = opciones.cola ?? [];
  const admitidas = new Set((opciones.razones ?? []).map((r) => r.clave));
  const enCola = datos.antesDe !== null && datos.antesDe !== undefined && cola.some((o) => o.id === datos.antesDe);
  return {
    modelo: opciones.modelo ?? candidatos.find((m) => m.id === datos.modeloId) ?? null,
    titulo: datos.titulo ?? '',
    texto: datos.texto ?? '',
    razones: (datos.razones ?? []).filter((r) => admitidas.has(r)),
    urgente: datos.urgente === true,
    antesDe: enCola ? String(datos.antesDe) : '',
    fechaObjetivo: datos.fechaObjetivo ?? '',
  };
}

/** Lo tecleado de la orden, sobre los datos que llegaron: ids como número o null, la fecha vacía como null. */
export function datosDeOrden(original: DatosOrden, form: FormOrden): DatosOrden {
  return {
    ...original,
    modeloId: form.modelo?.id ?? null,
    titulo: form.titulo.trim(),
    texto: form.texto.trim(),
    razones: form.razones,
    urgente: form.urgente,
    antesDe: form.antesDe === '' ? null : Number(form.antesDe),
    fechaObjetivo: form.fechaObjetivo || null,
  };
}

/** Dónde puede ir la orden en la cola del taller: «Al final» (sin antesDe), «La primera» o delante de cualquiera. Como opcionesPosicion, con lo que da este contrato. */
export function opcionesPuesto(cola: OrdenEnCola[]): { valor: string; texto: string }[] {
  if (cola.length === 0) return [{ valor: '', texto: 'La primera (la cola está vacía)' }];
  return [
    { valor: '', texto: `Al final (${puesto(cola.length + 1)})` },
    ...cola.map((o, i) => ({
      valor: String(o.id),
      texto: i === 0 ? `La primera, antes de ${o.titulo}` : `Antes de la ${puesto(o.puesto)} · ${o.titulo}`,
    })),
  ];
}

/**
 * Qué claves de `datos` puede nombrar un aviso para ir junto a cada casilla
 * del formulario de prototipo y modelo nuevo. Van varias por casilla porque lo
 * que se enseña junto (el cliente elegido y lo que ponía el documento) son
 * claves distintas en los datos.
 */
export const CAMPOS_MODELO = {
  existente: ['modeloId', 'modelo'],
  cliente: ['cliente', 'clienteLeido'],
  temporada: ['temporadaId', 'temporada', 'temporadaLeida'],
  referencia: ['referencia'],
  nombrePrototipo: ['nombrePrototipo'],
  nombre: ['nombre'],
  tipoArticulo: ['tipoArticulo'],
  etapa: ['etapa'],
  deLaFicha: ['piel', 'color', 'comentarios'],
} as const;

/** Lo mismo para la orden al taller. */
export const CAMPOS_ORDEN = {
  modelo: ['modeloId', 'modelo', 'modeloLeido', 'clienteLeido'],
  titulo: ['titulo'],
  texto: ['texto'],
  razones: ['razones'],
  cola: ['antesDe', 'urgente'],
  fecha: ['fechaObjetivo'],
} as const;

/** Los campos que tienen casilla en el formulario de ese tipo; de un tipo que esta pantalla no conoce, ninguno. */
export function camposConSitio(tipo: string): string[] {
  if (esTipoModelo(tipo)) return Object.values(CAMPOS_MODELO).flat();
  if (esOrdenTaller(tipo)) return Object.values(CAMPOS_ORDEN).flat();
  return [];
}

/** Los avisos que van junto a una casilla: los que nombran alguno de esos campos (la clave de los datos). */
export function avisosDeCampo(avisos: Aviso[], ...campos: string[]): Aviso[] {
  return avisos.filter((a) => a.campo !== null && campos.includes(a.campo));
}

/** Los avisos de arriba: los que no tienen campo y los de un campo que el formulario no pinta, para que ninguno se pierda. */
export function avisosGenerales(avisos: Aviso[], camposConSitio: readonly string[]): Aviso[] {
  return avisos.filter((a) => !a.campo || !camposConSitio.includes(a.campo));
}

/**
 * La ruta dentro del router de lo creado: el servidor da `/app/modelos/12` y
 * el router ya cuelga de `/app`. Null si el enlace no es de esta app (se abre
 * entonces como una página cualquiera).
 */
export function rutaEnApp(enlace: string | null): string | null {
  if (!enlace) return null;
  if (enlace === '/app' || enlace === '/app/') return '/';
  return enlace.startsWith('/app/') ? enlace.slice('/app'.length) : null;
}

export function esImagen(mime: string | null): boolean {
  return (mime ?? '').toLowerCase().startsWith('image/');
}

/** Un PDF por su tipo o, si quien lo subió no lo dijo (`curl` manda `application/octet-stream`), por su nombre. */
export function esPdf(documento: Pick<DocumentoEntrada, 'nombre' | 'mime'>): boolean {
  return (documento.mime ?? '').toLowerCase() === 'application/pdf' || documento.nombre.toLowerCase().endsWith('.pdf');
}

/** La consulta de las candidatas: de un documento, solo las adjuntas, o todas sin nada. */
export function consultaCandidatas(de: { documento?: number; adjuntas?: boolean }): string {
  if (de.documento !== undefined) return `?documento=${de.documento}`;
  return de.adjuntas ? '?adjuntas=true' : '';
}

/**
 * Lo elegido en el emergente de un PDF, sobre lo que había marcado: las suyas que se marcaron entran, las que no se
 * quitan, y lo marcado de otros documentos se queda como estaba (en su orden).
 */
export function marcarDelPdf(marcadas: string[], delPdf: Candidata[], elegidas: string[]): string[] {
  const suyas = new Set(delPdf.map((c) => c.clave));
  const quedan = marcadas.filter((clave) => !suyas.has(clave));
  return [...quedan, ...delPdf.filter((c) => elegidas.includes(c.clave)).map((c) => c.clave)];
}

/**
 * El cuerpo de aceptar (multipart): `datos` como texto JSON, un `fotos` por
 * cada candidata marcada y, si se grabó, la nota de voz en `nota` con su
 * `duracionSeg`. Sin Content-Type propio: el navegador pone el del multipart.
 */
export function formDataAceptar(envio: EnvioAceptar): FormData {
  const cuerpo = new FormData();
  cuerpo.append('datos', JSON.stringify(envio.datos));
  for (const clave of envio.fotos ?? []) cuerpo.append('fotos', clave);
  if (envio.nota) {
    cuerpo.append('nota', envio.nota.blob, `nota-de-voz.${extensionAudio(envio.nota.blob.type)}`);
    cuerpo.append('duracionSeg', String(envio.nota.duracionSeg));
  }
  return cuerpo;
}

/** Si el error de aceptar es el 409 que pide volver a cargar: lo que había ha cambiado desde que se abrió la propuesta. */
export function pideRecargar(e: unknown): boolean {
  if (!(e instanceof ErrorApi) || e.estado !== 409) return false;
  const cuerpo = e.cuerpo;
  return typeof cuerpo === 'object' && cuerpo !== null && 'recargar' in cuerpo && cuerpo.recargar === true;
}

/** «revocado» manda; si no, un token que nunca se ha usado está «sin usar», y si no, «activo». Como los dispositivos. */
export function estadoToken(t: Pick<Token, 'revocado' | 'ultimoUso'>): 'activo' | 'revocado' | 'sin usar' {
  if (t.revocado) return 'revocado';
  if (!t.ultimoUso) return 'sin usar';
  return 'activo';
}

/**
 * El comando que conecta Claude Code de un PC con esta app, listo para pegar en su terminal.
 * Lleva `--scope user`: sin él el servidor queda solo para la carpeta donde se ejecuta y no
 * aparece en los chats abiertos desde otra (pasó en la primera conexión real, 2026-12).
 */
export function comandoClaude(origen: string, token: string): string {
  return `claude mcp add --transport http --scope user puntotres ${origen.replace(/\/+$/, '')}/mcp --header "Authorization: Bearer ${token}"`;
}

/** A quién se le puede dar un token: usuarios activos de despacho o admin (las propuestas se aceptan a su nombre). */
export function usuariosParaToken(usuarios: Usuario[]): Usuario[] {
  return usuarios.filter((u) => u.activo && (u.rol === 'DESPACHO' || u.rol === 'ADMIN'));
}

/**
 * Lo que pasa a poner el formulario cuando la identidad tecleada da con OTRO
 * modelo que ya existe (tras corregir la referencia y recargar): su etapa,
 * siempre, y su nombre y su tipo. Al aceptar se guardan, así que lo que hubiera
 * del modelo anterior no puede quedarse puesto sin que se vea.
 */
export function formularioConExistente(form: FormModelo, existente: ModeloExistente): FormModelo {
  return {
    ...form,
    nombre: existente.nombre?.trim() || form.nombre,
    tipoArticulo: existente.tipoArticulo || form.tipoArticulo,
    etapa: existente.etapa || form.etapa,
  };
}
