// El estilo de color de la cara de taller: el de siempre o uno de los que
// se eligen en el menú lateral del taller. Se recuerda en el aparato (localStorage), no en
// el usuario. Los colores están en estilos.css (:root[data-estilo="…"]), y
// index.html pone el atributo antes de pintar para que no se vea el cambio.
// En el taller el fondo lleva siempre zonas de color difuminadas de la paleta
// (:root[data-fondo="zonas"]); despacho y la entrada van con el fondo liso.
export type Estilo = 'clasico' | 'soft-p3' | 'good-coffee' | 'espresso' | 'chocolate';

/** `barra` es el color de la barra del sistema con la app instalada. */
export const ESTILOS: { id: Estilo; nombre: string; barra: string }[] = [
  { id: 'clasico', nombre: 'Clásico', barra: '#16213a' },
  { id: 'soft-p3', nombre: 'Soft P3', barra: '#d9620f' },
  { id: 'good-coffee', nombre: 'Good Coffee', barra: '#4a2a1a' },
  { id: 'espresso', nombre: 'Espresso', barra: '#17100c' },
  { id: 'chocolate', nombre: 'Chocolate', barra: '#1f130e' },
];

// La clave está escrita también en el script de index.html.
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

/** `zonas`: si el fondo lleva las zonas de color (el taller, sí). */
export function aplicarEstilo(estilo: Estilo, zonas: boolean) {
  if (estilo === 'clasico') delete document.documentElement.dataset.estilo;
  else document.documentElement.dataset.estilo = estilo;
  if (zonas) document.documentElement.dataset.fondo = 'zonas';
  else delete document.documentElement.dataset.fondo;
  const barra = ESTILOS.find((e) => e.id === estilo)?.barra;
  if (barra) document.querySelector('meta[name="theme-color"]')?.setAttribute('content', barra);
}
