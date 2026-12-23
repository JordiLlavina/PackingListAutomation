// El estilo de color de la cara de taller: el de siempre o uno de los que
// se eligen al final de Inicio. Se recuerda en el aparato (localStorage), no en
// el usuario. Los colores están en estilos.css (:root[data-estilo="…"]), y
// index.html pone el atributo antes de pintar para que no se vea el cambio.
// Cada estilo puede ir además con zonas de color difuminadas en el fondo
// (:root[data-fondo="zonas"]): es otra opción aparte, con la misma paleta.
export type Estilo = 'clasico' | 'soft-p3' | 'good-coffee' | 'espresso' | 'chocolate';

/** `barra` es el color de la barra del sistema con la app instalada. */
export const ESTILOS: { id: Estilo; nombre: string; barra: string }[] = [
  { id: 'clasico', nombre: 'Clásico', barra: '#16213a' },
  { id: 'soft-p3', nombre: 'Soft P3', barra: '#d9620f' },
  { id: 'good-coffee', nombre: 'Good Coffee', barra: '#4a2a1a' },
  { id: 'espresso', nombre: 'Espresso', barra: '#17100c' },
  { id: 'chocolate', nombre: 'Chocolate', barra: '#1f130e' },
];

// Las dos claves están escritas también en el script de index.html.
const CLAVE = 'modelos.estilo';
const CLAVE_FONDO = 'modelos.fondo';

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

/** Si el fondo lleva las zonas de color. */
export function leerZonas(): boolean {
  try {
    return localStorage.getItem(CLAVE_FONDO) === 'zonas';
  } catch {
    return false;
  }
}

export function guardarEstilo(estilo: Estilo, zonas: boolean) {
  try {
    localStorage.setItem(CLAVE, estilo);
    if (zonas) localStorage.setItem(CLAVE_FONDO, 'zonas');
    else localStorage.removeItem(CLAVE_FONDO);
  } catch {
    // Sin almacenamiento (ventana privada) vale hasta que se recargue.
  }
}

export function aplicarEstilo(estilo: Estilo, zonas: boolean) {
  if (estilo === 'clasico') delete document.documentElement.dataset.estilo;
  else document.documentElement.dataset.estilo = estilo;
  if (zonas) document.documentElement.dataset.fondo = 'zonas';
  else delete document.documentElement.dataset.fondo;
  const barra = ESTILOS.find((e) => e.id === estilo)?.barra;
  if (barra) document.querySelector('meta[name="theme-color"]')?.setAttribute('content', barra);
}
