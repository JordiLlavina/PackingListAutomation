// Cuántas propuestas de la IA esperan a que el despacho las acepte
// (GET /api/propuestas/resumen): una sola consulta compartida por el contador
// rojo de la pestaña «Propuestas» y por su pantalla, que vuelve a pedir la
// lista cuando el número cambia. Se pregunta con el mismo sondeo que la
// bandeja (useSondeo: cada 20 s con la app a la vista).
//
// Si la llamada falla no se dice nada: con un servidor que todavía no tiene
// esta API (404) el contador simplemente no sale, y sin red se queda lo
// último que se sabía.
import { createContext, createElement, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react';
import { numeroPropuestas, resumenPropuestas } from './propuestas';
import { useSondeo } from './useBandeja';

type ContextoPropuestas = {
  /** Las pendientes; null hasta la primera respuesta (o si el servidor no la da). */
  pendientes: number | null;
  /** Vuelve a preguntar ya (tras aceptar o descartar una). */
  recargar: () => void;
};

const Contexto = createContext<ContextoPropuestas>({ pendientes: null, recargar: () => {} });

export function ProveedorPropuestas({ children }: { children: ReactNode }) {
  const [pendientes, setPendientes] = useState<number | null>(null);
  // Solo vale la respuesta de la última pregunta: una lenta no pisa a una más nueva.
  const peticion = useRef(0);

  const recargar = useCallback(() => {
    const esta = ++peticion.current;
    resumenPropuestas()
      .then((r) => {
        if (esta === peticion.current) setPendientes(numeroPropuestas(r));
      })
      .catch(() => {
        // Servidor sin esta API o sin red: sin contador, y la próxima vuelta lo reintenta.
      });
  }, []);

  useSondeo(recargar);

  const valor = useMemo(() => ({ pendientes, recargar }), [pendientes, recargar]);
  return createElement(Contexto.Provider, { value: valor }, children);
}

export function usePropuestas(): ContextoPropuestas {
  return useContext(Contexto);
}
