// Llamadas a la API de modelos. Lo que hace cada una por su cuenta, para que
// ninguna pantalla tenga que acordarse:
// - manda la cookie de sesión (y la del dispositivo) del mismo origen;
// - en lo que no es GET, devuelve el token CSRF de la cookie XSRF-TOKEN en la
//   cabecera X-XSRF-TOKEN, que es lo que pide Spring Security;
// - un error del servidor llega como ErrorApi con su "mensaje", que está
//   escrito para enseñarlo tal cual;
// - un 401 avisa con el evento "sesion-caducada" para que la app vuelva a la
//   entrada (la sesión de despacho caduca a las 8 horas).
import { delServidor, tr } from './idioma';

export class ErrorApi extends Error {
  estado: number;
  /**
   * El JSON del error entero, por si dice algo más que el mensaje (el 409 de
   * aceptar una propuesta trae `recargar: true`); null si no venía JSON.
   */
  cuerpo: unknown;

  constructor(estado: number, mensaje: string, cuerpo: unknown = null) {
    super(mensaje);
    this.name = 'ErrorApi';
    this.estado = estado;
    this.cuerpo = cuerpo;
  }
}

export const SESION_CADUCADA = 'sesion-caducada';

function cookie(nombre: string): string | null {
  for (const trozo of document.cookie.split(';')) {
    const [clave, ...valor] = trozo.trim().split('=');
    if (clave === nombre) return decodeURIComponent(valor.join('='));
  }
  return null;
}

/** El mensaje del error y, si vino en JSON, el cuerpo entero. */
async function errorDe(respuesta: Response): Promise<{ mensaje: string; cuerpo: unknown }> {
  let cuerpo: unknown = null;
  try {
    cuerpo = await respuesta.json();
    if (cuerpo && typeof cuerpo === 'object' && 'mensaje' in cuerpo && typeof cuerpo.mensaje === 'string') {
      return { mensaje: delServidor(cuerpo.mensaje), cuerpo };
    }
  } catch {
    // Sin JSON (un proxy, un 502): se dice lo que se sabe.
  }
  return { mensaje: delServidor(`Error ${respuesta.status} del servidor`), cuerpo };
}

export async function api<T>(ruta: string, init: RequestInit = {}): Promise<T> {
  const cabeceras = new Headers(init.headers);
  const metodo = (init.method ?? 'GET').toUpperCase();
  if (metodo !== 'GET' && metodo !== 'HEAD') {
    const token = cookie('XSRF-TOKEN');
    if (token) cabeceras.set('X-XSRF-TOKEN', token);
  }
  if (typeof init.body === 'string' && !cabeceras.has('Content-Type')) {
    cabeceras.set('Content-Type', 'application/json');
  }
  cabeceras.set('Accept', 'application/json');

  let respuesta: Response;
  try {
    respuesta = await fetch(ruta, { ...init, headers: cabeceras, credentials: 'same-origin' });
  } catch {
    throw new ErrorApi(0, tr('No hay conexión con el servidor'));
  }

  if (!respuesta.ok) {
    const { mensaje, cuerpo } = await errorDe(respuesta);
    if (respuesta.status === 401) window.dispatchEvent(new Event(SESION_CADUCADA));
    throw new ErrorApi(respuesta.status, mensaje, cuerpo);
  }
  if (respuesta.status === 204) return undefined as T;
  const tipo = respuesta.headers.get('Content-Type') ?? '';
  return (tipo.includes('json') ? await respuesta.json() : await respuesta.text()) as T;
}
