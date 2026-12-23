import { describe, expect, it } from 'vitest';
import { ErrorApi } from './api';
import type { Usuario } from './admin';
import {
  CAMPOS_MODELO,
  avisosDeCampo,
  avisosGenerales,
  camposConSitio,
  comandoClaude,
  consultaCandidatas,
  datosDeModelo,
  datosDeOrden,
  esImagen,
  esPdf,
  marcarDelPdf,
  esOrdenTaller,
  esTipoModelo,
  estadoPropuesta,
  estadoToken,
  faltaEnModelo,
  faltaEnOrden,
  formDataAceptar,
  formularioModelo,
  formularioOrden,
  numeroPropuestas,
  opcionesPuesto,
  origenTexto,
  pideRecargar,
  rutaEnApp,
  temporadasDe,
  textoPorRevisar,
  tituloPropuesta,
  usuariosParaToken,
  type Aviso,
  type DatosModelo,
  type DatosOrden,
  type Item,
  type OpcionesOrden,
  type Token,
  botonesEtapa,
  conTemporadasDe,
  formularioConExistente,
  temporadaPorCrear,
} from './propuestas';

function item(cambios: Partial<Item> = {}): Item {
  return {
    id: 7,
    tipo: 'PROTOTIPO',
    nombreTipo: 'Prototipo',
    titulo: 'PROTO A · AMI',
    estado: 'PENDIENTE',
    creada: '2026-11-29T09:00:00',
    resueltaEn: null,
    resueltaPor: null,
    canal: 'CORREO',
    solicitante: 'Marta',
    asunto: 'Fwd: ficha técnica',
    avisosARevisar: 0,
    enlace: null,
    ...cambios,
  };
}

function datosModelo(cambios: Partial<DatosModelo> = {}): DatosModelo {
  return {
    cliente: 'AMI',
    referencia: '',
    nombrePrototipo: 'PROTO A',
    nombre: 'Bolso de prueba',
    temporadaId: 3,
    temporadaLeida: 'FW27',
    clienteLeido: 'AMI PARIS',
    tipoArticulo: 'BOLSO',
    etapa: 'PROTOTIPO',
    piel: 'Vacuno liso',
    color: 'Negro',
    comentarios: null,
    modeloId: null,
    ...cambios,
  };
}

function datosOrden(cambios: Partial<DatosOrden> = {}): DatosOrden {
  return {
    modeloId: 12,
    modeloLeido: 'ULL770',
    clienteLeido: 'AMI',
    titulo: 'Cambiar el forro',
    texto: 'El forro pasa a ser de ante.',
    razones: ['REFUERZOS'],
    urgente: false,
    antesDe: null,
    fechaObjetivo: null,
    ...cambios,
  };
}

const OPCIONES_ORDEN: OpcionesOrden = {
  candidatos: [
    { id: 12, texto: 'ULL770 · CANDY POUCH BAG · AMI' },
    { id: 15, texto: 'ULL771 · CANDY TOTE · AMI' },
  ],
  razones: [{ clave: 'REFUERZOS', texto: 'Refuerzos' }],
  cola: [
    { id: 40, puesto: 1, titulo: 'Asa más corta' },
    { id: 41, puesto: 2, titulo: 'Forro de ante' },
  ],
  modelo: null,
};

describe('origenTexto', () => {
  it('dice por dónde llegó y, si se sabe, quién la mandó', () => {
    expect(origenTexto(item({ canal: 'CORREO', solicitante: 'Marta' }))).toBe('Por correo · Marta');
    expect(origenTexto(item({ canal: 'FICHERO', solicitante: null }))).toBe('Fichero soltado');
    expect(origenTexto(item({ canal: 'CLAUDE', solicitante: 'Marta' }))).toBe('Desde Claude · Marta');
  });

  it('sin nombre (o con uno en blanco) se queda en el canal', () => {
    expect(origenTexto(item({ canal: 'CORREO', solicitante: null }))).toBe('Por correo');
    expect(origenTexto(item({ canal: 'CLAUDE', solicitante: '  ' }))).toBe('Desde Claude');
  });
});

describe('tituloPropuesta', () => {
  it('el título, o el asunto del correo, o el nombre del tipo: nunca vacío', () => {
    expect(tituloPropuesta(item())).toBe('PROTO A · AMI');
    expect(tituloPropuesta(item({ titulo: null }))).toBe('Fwd: ficha técnica');
    expect(tituloPropuesta(item({ titulo: '  ', asunto: null }))).toBe('Prototipo');
  });
});

describe('estadoPropuesta', () => {
  it('da el texto y la pastilla de cada estado', () => {
    expect(estadoPropuesta('PENDIENTE')).toEqual({ texto: 'Pendiente', pill: 'nueva' });
    expect(estadoPropuesta('ACEPTADA')).toEqual({ texto: 'Aceptada', pill: 'hecha' });
    expect(estadoPropuesta('DESCARTADA')).toEqual({ texto: 'Descartada', pill: 'descartada' });
  });
});

describe('textoPorRevisar', () => {
  it('cuenta los avisos que piden revisar', () => {
    expect(textoPorRevisar(1)).toBe('1 dato por revisar');
    expect(textoPorRevisar(3)).toBe('3 datos por revisar');
  });
});

describe('numeroPropuestas', () => {
  it('las pendientes, y cero mientras no se sabe o si el servidor contesta otra cosa', () => {
    expect(numeroPropuestas({ pendientes: 4 })).toBe(4);
    expect(numeroPropuestas({ pendientes: 0 })).toBe(0);
    expect(numeroPropuestas(null)).toBe(0);
    expect(numeroPropuestas({} as { pendientes: number })).toBe(0);
  });
});

describe('qué tipo es', () => {
  it('prototipo y modelo nuevo comparten formulario; la orden tiene el suyo', () => {
    expect(esTipoModelo('PROTOTIPO')).toBe(true);
    expect(esTipoModelo('MODELO_NUEVO')).toBe(true);
    expect(esTipoModelo('ORDEN_TALLER')).toBe(false);
    expect(esOrdenTaller('ORDEN_TALLER')).toBe(true);
    expect(esOrdenTaller('FICHA_PIEL')).toBe(false);
  });
});

describe('faltaEnModelo', () => {
  it('un prototipo necesita cliente, temporada y nombre de prototipo o referencia', () => {
    expect(faltaEnModelo('PROTOTIPO', datosModelo(), false)).toEqual([]);
    expect(faltaEnModelo('PROTOTIPO', datosModelo({ nombrePrototipo: '', referencia: 'ULL900' }), false)).toEqual([]);
    expect(faltaEnModelo('PROTOTIPO', datosModelo({ cliente: '', temporadaId: null, nombrePrototipo: ' ', referencia: null }), false)).toEqual([
      'Falta el cliente',
      'Falta la temporada',
      'Falta el nombre de prototipo o la referencia',
    ]);
  });

  it('un modelo nuevo necesita cliente y referencia; la temporada no', () => {
    expect(faltaEnModelo('MODELO_NUEVO', datosModelo({ referencia: 'ULL900', temporadaId: null, nombrePrototipo: '' }), false)).toEqual([]);
    expect(faltaEnModelo('MODELO_NUEVO', datosModelo({ cliente: null, referencia: '  ' }), false)).toEqual(['Falta el cliente', 'Falta la referencia']);
  });

  it('si el modelo ya existe no falta nada: aceptar solo le añade la ficha y las fotos', () => {
    expect(faltaEnModelo('PROTOTIPO', datosModelo({ cliente: '', temporadaId: null, nombrePrototipo: '' }), true)).toEqual([]);
    expect(faltaEnModelo('MODELO_NUEVO', datosModelo({ referencia: '' }), true)).toEqual([]);
  });
});

describe('faltaEnOrden', () => {
  it('una orden necesita modelo y título', () => {
    expect(faltaEnOrden(datosOrden())).toEqual([]);
    expect(faltaEnOrden(datosOrden({ modeloId: null }))).toEqual(['Elige el modelo']);
    expect(faltaEnOrden(datosOrden({ modeloId: null, titulo: '   ' }))).toEqual(['Elige el modelo', 'Falta el título']);
  });
});

describe('temporadasDe', () => {
  const temporadas = [
    { id: 1, cliente: 'AMI', temporada: 'FW26' },
    { id: 2, cliente: 'APC', temporada: 'FALL26' },
    { id: 3, cliente: 'AMI', temporada: 'SS27' },
  ];

  it('solo las del cliente elegido, en el orden en que llegan', () => {
    expect(temporadasDe(temporadas, 'AMI').map((t) => t.id)).toEqual([1, 3]);
    expect(temporadasDe(temporadas, 'APC').map((t) => t.id)).toEqual([2]);
  });

  it('sin cliente elegido no se ofrece ninguna', () => {
    expect(temporadasDe(temporadas, '')).toEqual([]);
    expect(temporadasDe(temporadas, 'OTRO')).toEqual([]);
  });
});

describe('formularioModelo y datosDeModelo', () => {
  it('lo nulo se teclea como vacío y la temporada va como texto del desplegable', () => {
    expect(formularioModelo(datosModelo({ referencia: null, temporadaId: 3 }))).toEqual({
      cliente: 'AMI',
      temporadaId: '3',
      referencia: '',
      nombrePrototipo: 'PROTO A',
      nombre: 'Bolso de prueba',
      tipoArticulo: 'BOLSO',
      etapa: 'PROTOTIPO',
    });
    expect(formularioModelo(datosModelo({ temporadaId: null })).temporadaId).toBe('');
  });

  it('de vuelta: textos recortados, la temporada como número o null, y lo que no tiene casilla no se pierde', () => {
    const original = datosModelo({ comentarios: 'Con bandolera' });
    const datos = datosDeModelo(original, { cliente: 'AMI', temporadaId: '', referencia: ' ULL900 ', nombrePrototipo: '', nombre: 'Bolso', tipoArticulo: 'BOLSO', etapa: 'SMS' }, null);
    expect(datos).toEqual({ ...original, cliente: 'AMI', temporadaId: null, referencia: 'ULL900', nombrePrototipo: '', nombre: 'Bolso', tipoArticulo: 'BOLSO', etapa: 'SMS', modeloId: null });
    expect(datos.piel).toBe('Vacuno liso');
    expect(datos.comentarios).toBe('Con bandolera');
  });

  it('si el modelo ya existe, se manda su id: es lo que el despacho ha visto al aceptar', () => {
    const form = formularioModelo(datosModelo());
    expect(datosDeModelo(datosModelo(), form, { id: 12, texto: 'ULL770 · AMI' }).modeloId).toBe(12);
    expect(datosDeModelo(datosModelo({ modeloId: 12 }), form, null).modeloId).toBeNull();
  });
});

describe('formularioOrden y datosDeOrden', () => {
  it('el modelo es el que identificó el servidor; si no, el de los datos entre los candidatos', () => {
    const identificado = { id: 15, texto: 'ULL771 · CANDY TOTE · AMI' };
    expect(formularioOrden(datosOrden(), { ...OPCIONES_ORDEN, modelo: identificado }).modelo).toEqual(identificado);
    expect(formularioOrden(datosOrden({ modeloId: 12 }), OPCIONES_ORDEN).modelo).toEqual(OPCIONES_ORDEN.candidatos[0]);
    expect(formularioOrden(datosOrden({ modeloId: 99 }), OPCIONES_ORDEN).modelo).toBeNull();
    expect(formularioOrden(datosOrden({ modeloId: null }), OPCIONES_ORDEN).modelo).toBeNull();
  });

  it('lo nulo se teclea como vacío; un «antes de» que ya no está en la cola pasa a «al final»', () => {
    const form = formularioOrden(datosOrden({ titulo: null, texto: null, razones: null as unknown as string[], antesDe: 41, fechaObjetivo: '2026-12-04' }), OPCIONES_ORDEN);
    expect(form).toMatchObject({ titulo: '', texto: '', razones: [], urgente: false, antesDe: '41', fechaObjetivo: '2026-12-04' });
    // Una propuesta de antes de quitar «Construcción»: esa razón no se manda, o aceptar daría un 400.
    expect(formularioOrden(datosOrden({ razones: ['CONSTRUCCION', 'REFUERZOS'] }), OPCIONES_ORDEN).razones).toEqual(['REFUERZOS']);
    expect(formularioOrden(datosOrden({ antesDe: 77 }), OPCIONES_ORDEN).antesDe).toBe('');
  });

  it('de vuelta: ids como número o null, la fecha vacía como null y lo leído sin tocar', () => {
    const original = datosOrden();
    const datos = datosDeOrden(original, {
      modelo: { id: 15, texto: 'ULL771' },
      titulo: ' Forro nuevo ',
      texto: ' De ante. ',
      razones: ['REFUERZOS', 'OTROS'],
      urgente: true,
      antesDe: '40',
      fechaObjetivo: '',
    });
    expect(datos).toEqual({ ...original, modeloId: 15, titulo: 'Forro nuevo', texto: 'De ante.', razones: ['REFUERZOS', 'OTROS'], urgente: true, antesDe: 40, fechaObjetivo: null });
    expect(datos.modeloLeido).toBe('ULL770');
    expect(datosDeOrden(original, { ...formularioOrden(original, OPCIONES_ORDEN), modelo: null }).modeloId).toBeNull();
  });
});

describe('opcionesPuesto', () => {
  it('al final por defecto, la primera, o delante de cualquiera de la cola', () => {
    expect(opcionesPuesto(OPCIONES_ORDEN.cola)).toEqual([
      { valor: '', texto: 'Al final (3ª)' },
      { valor: '40', texto: 'La primera, antes de Asa más corta' },
      { valor: '41', texto: 'Antes de la 2ª · Forro de ante' },
    ]);
  });

  it('con la cola vacía solo puede ser la primera', () => {
    expect(opcionesPuesto([])).toEqual([{ valor: '', texto: 'La primera (la cola está vacía)' }]);
  });
});

describe('avisos', () => {
  const avisos: Aviso[] = [
    { campo: null, texto: 'El PDF trae dos modelos', revisar: true },
    { campo: 'cliente', texto: 'No hay ningún cliente «AMI PARIS»', revisar: true },
    { campo: 'temporadaId', texto: 'La temporada se ha tomado del asunto', revisar: false },
    { campo: 'otraCosa', texto: 'Un aviso de un campo que la pantalla no pinta', revisar: false },
  ];

  it('los de un campo van junto a él, se llame como se llame en los datos', () => {
    expect(avisosDeCampo(avisos, 'cliente').map((a) => a.texto)).toEqual(['No hay ningún cliente «AMI PARIS»']);
    expect(avisosDeCampo(avisos, 'temporada', 'temporadaId').map((a) => a.texto)).toEqual(['La temporada se ha tomado del asunto']);
    expect(avisosDeCampo(avisos, 'referencia')).toEqual([]);
  });

  it('arriba van los que no tienen campo y los de un campo que no tiene sitio: ninguno se pierde', () => {
    expect(avisosGenerales(avisos, ['cliente', 'temporada', 'temporadaId']).map((a) => a.texto)).toEqual([
      'El PDF trae dos modelos',
      'Un aviso de un campo que la pantalla no pinta',
    ]);
    expect(avisosGenerales([{ campo: '', texto: 'Campo vacío', revisar: false }], ['cliente'])).toHaveLength(1);
  });

  it('cada tipo sabe qué campos tienen casilla; de un tipo que no se conoce, ninguno (todo va arriba)', () => {
    expect(camposConSitio('PROTOTIPO')).toEqual(camposConSitio('MODELO_NUEVO'));
    expect(camposConSitio('PROTOTIPO')).toEqual(expect.arrayContaining(['cliente', 'temporadaId', 'referencia', 'nombrePrototipo', 'piel', 'modeloId']));
    expect(camposConSitio('ORDEN_TALLER')).toEqual(expect.arrayContaining(['modeloId', 'titulo', 'texto', 'razones', 'antesDe', 'fechaObjetivo']));
    expect(camposConSitio('ORDEN_TALLER')).not.toContain('cliente');
    expect(camposConSitio('FICHA_PIEL')).toEqual([]);
    // Ningún aviso sale dos veces: lo que va junto a una casilla no va arriba.
    const deCliente = avisosDeCampo(avisos, ...CAMPOS_MODELO.cliente);
    const arriba = avisosGenerales(avisos, camposConSitio('PROTOTIPO'));
    expect(deCliente.filter((a) => arriba.includes(a))).toEqual([]);
  });
});

describe('rutaEnApp', () => {
  it('quita el /app del enlace que da el servidor, que es la base del router', () => {
    expect(rutaEnApp('/app/modelos/12')).toBe('/modelos/12');
    expect(rutaEnApp('/app/bandeja/34?pestana=despacho')).toBe('/bandeja/34?pestana=despacho');
    expect(rutaEnApp('/app')).toBe('/');
    expect(rutaEnApp('/app/')).toBe('/');
  });

  it('lo que no es de la app no es una ruta suya', () => {
    expect(rutaEnApp('/biblioteca-pieles/3')).toBeNull();
    expect(rutaEnApp('/application/x')).toBeNull();
    expect(rutaEnApp(null)).toBeNull();
    expect(rutaEnApp('')).toBeNull();
  });
});

describe('esPdf', () => {
  it('por su tipo o, si no lo dice, por el nombre', () => {
    expect(esPdf({ nombre: 'ficha', mime: 'application/pdf' })).toBe(true);
    expect(esPdf({ nombre: 'Ficha.PDF', mime: 'application/octet-stream' })).toBe(true);
    expect(esPdf({ nombre: 'foto.jpg', mime: 'image/jpeg' })).toBe(false);
  });
});

describe('consultaCandidatas', () => {
  it('de un documento, solo las adjuntas o todas', () => {
    expect(consultaCandidatas({ documento: 7 })).toBe('?documento=7');
    expect(consultaCandidatas({ adjuntas: true })).toBe('?adjuntas=true');
    expect(consultaCandidatas({})).toBe('');
  });
});

describe('marcarDelPdf', () => {
  const candidata = (clave: string) => ({ clave, url: '', ancho: 400, alto: 400, origen: 'imagen' });
  const delPdf = [candidata('pdf:a:imagen-1'), candidata('pdf:a:pagina-1'), candidata('pdf:a:pagina-2')];

  it('entran las marcadas del PDF, en su orden, detrás de lo que ya había de otros documentos', () => {
    expect(marcarDelPdf(['doc:3'], delPdf, ['pdf:a:pagina-2', 'pdf:a:imagen-1'])).toEqual(['doc:3', 'pdf:a:imagen-1', 'pdf:a:pagina-2']);
  });

  it('las del PDF que se desmarcan salen y lo de otros documentos se queda', () => {
    expect(marcarDelPdf(['pdf:a:imagen-1', 'doc:3', 'pdf:a:pagina-1'], delPdf, ['pdf:a:pagina-1'])).toEqual(['doc:3', 'pdf:a:pagina-1']);
  });
});

describe('esImagen', () => {
  it('las imágenes se enseñan en miniatura; un PDF o un excel, no', () => {
    expect(esImagen('image/jpeg')).toBe(true);
    expect(esImagen('IMAGE/HEIC')).toBe(true);
    expect(esImagen('application/pdf')).toBe(false);
    expect(esImagen(null)).toBe(false);
  });
});

describe('formDataAceptar', () => {
  it('los datos van como texto JSON y cada foto elegida en su propio «fotos»', () => {
    const datos = formDataAceptar({ datos: { cliente: 'AMI', temporadaId: 3 }, fotos: ['adjunta:4', 'pdf:lote/1'] });
    expect(JSON.parse(datos.get('datos') as string)).toEqual({ cliente: 'AMI', temporadaId: 3 });
    expect(datos.getAll('fotos')).toEqual(['adjunta:4', 'pdf:lote/1']);
    expect(datos.has('nota')).toBe(false);
    expect(datos.has('duracionSeg')).toBe(false);
  });

  it('sin fotos no va ningún «fotos»', () => {
    expect(formDataAceptar({ datos: {} }).getAll('fotos')).toEqual([]);
    expect(formDataAceptar({ datos: {}, fotos: [], nota: null }).has('nota')).toBe(false);
  });

  it('la nota de voz va como fichero, con su duración y la extensión de lo grabado', () => {
    const blob = new Blob(['audio'], { type: 'audio/webm;codecs=opus' });
    const datos = formDataAceptar({ datos: { titulo: 'Forro' }, nota: { blob, duracionSeg: 42 } });
    const nota = datos.get('nota') as File;
    expect(nota.name).toBe('nota-de-voz.webm');
    expect(nota.size).toBe(5);
    expect(datos.get('duracionSeg')).toBe('42');
    expect(formDataAceptar({ datos: {}, nota: { blob: new Blob(['a'], { type: 'audio/mp4' }), duracionSeg: 1 } }).get('nota')).toMatchObject({ name: 'nota-de-voz.m4a' });
  });
});

describe('pideRecargar', () => {
  it('solo un 409 que lo dice: lo que había ha cambiado y hay que volver a pedir el detalle', () => {
    expect(pideRecargar(new ErrorApi(409, 'Ese modelo ya existe', { mensaje: 'Ese modelo ya existe', recargar: true }))).toBe(true);
    expect(pideRecargar(new ErrorApi(409, 'Choque', { mensaje: 'Choque' }))).toBe(false);
    expect(pideRecargar(new ErrorApi(400, 'Falta el cliente', { mensaje: 'Falta el cliente', recargar: true }))).toBe(false);
    expect(pideRecargar(new ErrorApi(409, 'Sin cuerpo'))).toBe(false);
    expect(pideRecargar(new Error('otra cosa'))).toBe(false);
  });
});

describe('tokens de Claude', () => {
  const token = (cambios: Partial<Token> = {}): Token => ({
    id: 1,
    usuarioId: 2,
    usuario: 'Marta',
    nombre: 'PC de Marta',
    creado: '2026-11-29T09:00:00',
    ultimoUso: '2026-11-29T10:00:00',
    revocado: null,
    ...cambios,
  });

  it('el estado: revocado manda; sin uso, «sin usar»; si no, activo', () => {
    expect(estadoToken(token({ revocado: '2026-11-29T10:00:00', ultimoUso: null }))).toBe('revocado');
    expect(estadoToken(token({ ultimoUso: null }))).toBe('sin usar');
    expect(estadoToken(token())).toBe('activo');
  });

  it('el comando para conectar Claude lleva el origen de esta app y el token', () => {
    expect(comandoClaude('http://192.168.1.20:8080', 'abc123')).toBe(
      'claude mcp add --transport http --scope user puntotres http://192.168.1.20:8080/mcp --header "Authorization: Bearer abc123"',
    );
    expect(comandoClaude('https://modelos.puntotres.com/', 'abc123')).toContain(' https://modelos.puntotres.com/mcp ');
  });

  it('solo se le da token a un usuario activo de despacho o admin', () => {
    const usuario = (cambios: Partial<Usuario>): Usuario => ({
      id: 1,
      nombre: 'Marta',
      login: 'marta',
      rol: 'DESPACHO',
      activo: true,
      ultimoAcceso: null,
      conPassword: true,
      correo: null,
      ...cambios,
    });
    const lista = [usuario({ id: 1 }), usuario({ id: 2, rol: 'TALLER' }), usuario({ id: 3, rol: 'ADMIN' }), usuario({ id: 4, activo: false })];
    expect(usuariosParaToken(lista).map((u) => u.id)).toEqual([1, 3]);
  });
});

describe('temporadaPorCrear', () => {
  const temporadas = [
    { id: 1, cliente: 'AMI', temporada: 'FALL 26' },
    { id: 2, cliente: 'APC', temporada: 'SS27' },
  ];
  it('ofrece crear la que dice el documento si ese cliente no la tiene', () => {
    expect(temporadaPorCrear(temporadas, 'AMI', ' SS27 ')).toBe('SS27');
  });
  it('no la ofrece si ya existe, sin mirar mayúsculas ni espacios', () => {
    expect(temporadaPorCrear(temporadas, 'AMI', 'fall26')).toBeNull();
  });
  it('sin cliente o sin temporada leída no hay nada que crear', () => {
    expect(temporadaPorCrear(temporadas, '', 'SS27')).toBeNull();
    expect(temporadaPorCrear(temporadas, 'AMI', '  ')).toBeNull();
    expect(temporadaPorCrear(temporadas, 'AMI', null)).toBeNull();
  });
});

describe('conTemporadasDe', () => {
  it('sustituye solo las del cliente que se ha vuelto a pedir', () => {
    const antes = [
      { id: 1, cliente: 'AMI', temporada: 'FALL 26' },
      { id: 2, cliente: 'APC', temporada: 'SS27' },
    ];
    const nuevas = [
      { id: 1, cliente: 'AMI', temporada: 'FALL 26' },
      { id: 3, cliente: 'AMI', temporada: 'SS27' },
    ];
    expect(conTemporadasDe(antes, 'AMI', nuevas).map((t) => t.id)).toEqual([2, 1, 3]);
  });
});

describe('botonesEtapa', () => {
  const etapas = [
    { clave: 'PROTOTIPO', texto: 'Prototipo' },
    { clave: 'SMS', texto: 'Muestras' },
    { clave: 'PRODUCCION', texto: 'Producción' },
    { clave: 'INACTIVO', texto: 'Inactivo' },
  ];
  it('son tres: prototipo, muestras y producción, en ese orden', () => {
    expect(botonesEtapa(etapas, 'SMS').map((b) => b.texto)).toEqual(['Prototipo', 'Muestras', 'Producción']);
  });
  it('si la etapa actual es otra (un modelo inactivo), sale también para que se vea', () => {
    expect(botonesEtapa(etapas, 'INACTIVO').map((b) => b.clave)).toEqual(['PROTOTIPO', 'SMS', 'PRODUCCION', 'INACTIVO']);
  });
  it('sin textos del servidor, la clave', () => {
    expect(botonesEtapa([], '').map((b) => b.texto)).toEqual(['PROTOTIPO', 'SMS', 'PRODUCCION']);
  });
});

describe('formularioConExistente', () => {
  const form = { cliente: 'AMI', temporadaId: '', referencia: 'ULL770', nombrePrototipo: '', nombre: 'Leído', tipoArticulo: '', etapa: 'PROTOTIPO' };
  it('pone la etapa, el nombre y el tipo del modelo que ya existe', () => {
    expect(formularioConExistente(form, { id: 4, texto: 'x', nombre: 'Candy', tipoArticulo: 'BOLSO', etapa: 'PRODUCCION' })).toEqual({
      ...form,
      nombre: 'Candy',
      tipoArticulo: 'BOLSO',
      etapa: 'PRODUCCION',
    });
  });
  it('lo que el existente no tiene no borra lo tecleado', () => {
    expect(formularioConExistente(form, { id: 4, texto: 'x', nombre: null, tipoArticulo: null, etapa: null })).toEqual(form);
  });
});
