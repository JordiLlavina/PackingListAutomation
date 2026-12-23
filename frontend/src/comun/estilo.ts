// El estilo de color de la cara de taller: el de siempre o uno de los que
// se eligen al final de Inicio. Se recuerda en el aparato (localStorage), no en
// el usuario. Los colores están en estilos.css (:root[data-estilo="…"]), y
// index.html pone el atributo antes de pintar para que no se vea el cambio.
export type Estilo = 'clasico' | 'soft-p3' | 'good-coffee' | 'espresso' | 'chocolate';

/** `barra` es el color de la barra del sistema con la app instalada. */
export const ESTILOS: { id: Estilo; nombre: string; barra: string }[] = [
  { id: 'clasico', nombre: 'Clásico', barra: '#16213a' },
  { id: 'soft-p3', nombre: 'Soft P3', barra: '#d9620f' },
  { id: 'good-coffee', nombre: 'Good Coffee', barra: '#4a2a1a' },
  { id: 'espresso', nombre: 'Espresso', barra: '#17100c' },
  { id: 'chocolate', nombre: 'Chocolate', barra: '#1f130e' },
];

// La misma clave está escrita en el script de index.html.
const CLAVE = 'modelos.estilo';

/** Lo guardado, o el clásico si no hay nada o es un estilo que ya no existe. */
export function estiloValido(guardado: string | null): Estilo {
  return ESTILOS.find((e) => e.id === guardado)?.id ?? 'clasico';
}

export function leerEstilo(): Estilo {
  try {
    return estiloValido(localStorage.getItem(CLAVE));
  } catch {
    return 'clasico';
  }
}

export function guardarEstilo(estilo: Estilo) {
  try {
    localStorage.setItem(CLAVE, estilo);
  } catch {
    // Sin almacenamiento (ventana privada) vale hasta que se recargue.
  }
}

export function aplicarEstilo(estilo: Estilo) {
  if (estilo === 'clasico') delete document.documentElement.dataset.estilo;
  else document.documentElement.dataset.estilo = estilo;
  const barra = ESTILOS.find((e) => e.id === estilo)?.barra;
  if (barra) document.querySelector('meta[name="theme-color"]')?.setAttribute('content', barra);
}
