// Deslizar el dedo de lado en la cara de taller: pasar de una sección a otra y
// abrir o cerrar el menú lateral (ver taller/Shell.tsx). Se mira solo al levantar
// el dedo y nunca se frena el scroll: un gesto que no es claramente de lado, no cuenta.
import { useEffect, useRef } from 'react';

/** Hacia dónde se va, en el orden de lectura: en árabe «siguiente» queda a la izquierda. */
export type Sentido = 'siguiente' | 'anterior';

/** Lo mínimo que recorre el dedo, en píxeles de CSS, y lo máximo que tarda. */
const RECORRIDO = 60;
const TIEMPO_MS = 700;
/** Desde el mismo borde de la pantalla, el gesto es del sistema (el «atrás» de Android y del iPhone). */
const BORDE = 20;

/** `dx` positivo es hacia la derecha. */
export function sentidoDelGesto(dx: number, dy: number, ms: number, rtl: boolean): Sentido | null {
  if (ms > TIEMPO_MS || Math.abs(dx) < RECORRIDO || Math.abs(dx) < Math.abs(dy) * 2) return null;
  return dx < 0 !== rtl ? 'siguiente' : 'anterior';
}

/** Avisa de cada gesto de lado en toda la pantalla; con null no escucha. */
export function useDeslizar(alDeslizar: ((sentido: Sentido) => void) | null) {
  const ultimo = useRef(alDeslizar);
  useEffect(() => {
    ultimo.current = alDeslizar;
  });
  const activo = alDeslizar !== null;
  useEffect(() => {
    if (!activo) return;
    let inicio: { x: number; y: number; t: number } | null = null;
    const empieza = (e: TouchEvent) => {
      const dedo = e.touches[0];
      inicio = null;
      // Ni con dos dedos o con la página ampliada (se está mirando de cerca), ni al mover el cursor por un texto.
      if (!dedo || e.touches.length > 1 || (window.visualViewport?.scale ?? 1) > 1.05) return;
      if (e.target instanceof Element && e.target.closest('input, textarea, select')) return;
      if (dedo.clientX < BORDE || dedo.clientX > window.innerWidth - BORDE) return;
      inicio = { x: dedo.clientX, y: dedo.clientY, t: e.timeStamp };
    };
    const acaba = (e: TouchEvent) => {
      const dedo = e.changedTouches[0];
      if (!inicio || !dedo) return;
      const sentido = sentidoDelGesto(dedo.clientX - inicio.x, dedo.clientY - inicio.y, e.timeStamp - inicio.t, document.documentElement.dir === 'rtl');
      inicio = null;
      if (sentido) ultimo.current?.(sentido);
    };
    const seCorta = () => {
      inicio = null;
    };
    document.addEventListener('touchstart', empieza, { passive: true });
    document.addEventListener('touchend', acaba, { passive: true });
    document.addEventListener('touchcancel', seCorta, { passive: true });
    return () => {
      document.removeEventListener('touchstart', empieza);
      document.removeEventListener('touchend', acaba);
      document.removeEventListener('touchcancel', seCorta);
    };
  }, [activo]);
}
