// El idioma de la cara de taller: español (el de siempre) o árabe, que se elige
// en el menú lateral y se recuerda en el aparato (localStorage). Despacho va
// siempre en español: el Router fija el idioma según quién ha entrado, antes de
// pintar nada. tr() recibe el texto español y lo devuelve en el idioma puesto,
// así que las piezas comunes a las dos caras no tienen que saber cuál es.
import { useSyncExternalStore } from 'react';
import { ARABE } from './arabe';

export type Idioma = 'es' | 'ar';

const CLAVE = 'modelos.idioma';

let actual: Idioma = 'es';
const oyentes = new Set<() => void>();

export function idiomaActual(): Idioma {
  return actual;
}

export function leerIdioma(): Idioma {
  try {
    return localStorage.getItem(CLAVE) === 'ar' ? 'ar' : 'es';
  } catch {
    return 'es';
  }
}

/** Lo pone sin avisar a nadie: para antes de pintar. */
export function fijarIdioma(idioma: Idioma) {
  actual = idioma;
}

/** El idioma y el sentido de la página entera: el árabe se lee de derecha a izquierda. */
export function aplicarSentido(idioma: Idioma) {
  document.documentElement.lang = idioma;
  document.documentElement.dir = idioma === 'ar' ? 'rtl' : 'ltr';
}

/** Lo elige quien mira: se guarda y se repinta lo que usa useIdioma(). */
export function elegirIdioma(idioma: Idioma) {
  fijarIdioma(idioma);
  aplicarSentido(idioma);
  try {
    localStorage.setItem(CLAVE, idioma);
  } catch {
    // Sin almacenamiento (ventana privada) vale hasta que se recargue.
  }
  oyentes.forEach((avisar) => avisar());
}

function suscribir(avisar: () => void) {
  oyentes.add(avisar);
  return () => {
    oyentes.delete(avisar);
  };
}

/** Solo hace falta en lo que está a la vista al cambiar de idioma (el marco, con su menú, e Inicio); lo demás se pinta después. */
export function useIdioma(): Idioma {
  return useSyncExternalStore(suscribir, idiomaActual);
}

/** El texto en el idioma puesto; `{n}` se cambia por su valor. Sin traducción, en español. */
export function tr(texto: string, valores: Record<string, string | number> = {}): string {
  const plantilla = actual === 'ar' ? (ARABE[texto] ?? texto) : texto;
  return plantilla.replace(/\{(\w+)\}/g, (hueco, clave: string) => String(valores[clave] ?? hueco));
}

/** Los textos del servidor que llevan algo dentro. */
const CON_ALGO: [RegExp, string][] = [
  [/^Pasa a (.+)$/s, 'Pasa a {x}'],
  [/^Aviso: (.+)$/s, 'Aviso: {x}'],
  [/^Orden: (.+)$/s, 'Orden: {x}'],
  [/^Prototipo (.+)$/s, 'Prototipo {x}'],
  [/^Referencia (.+)$/s, 'Referencia {x}'],
  [/^(.+) \(taller\)$/s, '{x} (taller)'],
  [/^(.+) \(despacho\)$/s, '{x} (despacho)'],
  [/^Error (\d+) del servidor$/, 'Error {x} del servidor'],
  [/^No hay ningún modelo con id (.+)$/, 'No hay ningún modelo con id {x}'],
  [/^No hay ninguna modificación con id (.+)$/, 'No hay ninguna modificación con id {x}'],
];

/**
 * Un texto que llega hecho del servidor (las razones de un cambio unidas con
 * « · », el historial, un error), en el idioma puesto. Lo que ha escrito una
 * persona se queda como está.
 */
export function delServidor(texto: string): string {
  if (actual === 'es') return texto;
  if (texto in ARABE) return tr(texto);
  for (const [patron, plantilla] of CON_ALGO) {
    const dentro = patron.exec(texto)?.[1];
    if (dentro !== undefined) return tr(plantilla, { x: delServidor(dentro) });
  }
  return texto.includes(' · ') ? texto.split(' · ').map((parte) => (parte in ARABE ? tr(parte) : parte)).join(' · ') : texto;
}
