// El marco de la cara de taller (la tablet): la cabecera pegada arriba solo en
// las pantallas con «atrás», con la flecha y el título (o la pregunta) en la
// misma línea; las demás no llevan, para dar espacio; el contenido con scroll;
// la barra inferior con los cuatro destinos, y el botón flotante de
// escanear en las pantallas de consulta. Cada ruta dice en su `handle` cómo
// se pinta el marco (ver Pantalla). El marco también lleva la consulta de la
// bandeja (useBandeja), que comparten la pepita de «Bandeja de Entrada», la losa
// de Inicio y las listas. Deslizando el dedo de lado se pasa de un destino de
// la barra al de al lado, y en Inicio, hacia el otro lado, sale el menú
// lateral, que es secreto: ningún botón lo abre.
import { createContext, useContext, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Outlet, useLocation, useMatches, useNavigate, type Params } from 'react-router';
import { useDeslizar, type Sentido } from '../comun/deslizar';
import { Icono, type NombreIcono } from '../comun/iconos';
import { llegaronNuevas } from '../comun/modificaciones';
import { toast } from '../comun/toast';
import { ProveedorBandeja, useBandeja } from '../comun/useBandeja';
import { tr, useIdioma } from '../comun/idioma';
import MenuLateral from './MenuLateral';

export type Seccion = 'inicio' | 'ordenes' | 'avisos' | 'modelos';

/** Lo que cada ruta del taller le dice al marco. */
export type Pantalla = {
  /** Al lado de la flecha; sin `atras` no hay cabecera y solo lo oye un lector de pantalla. */
  titulo: string;
  /**
   * Destino de «atrás» si no hay historial; sin él no hay botón. Con una
   * función, se calcula con los parámetros de la ruta.
   */
  atras?: string | ((params: Params) => string);
  /** El destino de la barra inferior que queda marcado (el escáner no marca ninguno). */
  seccion?: Seccion;
  /**
   * El escáner flotante, solo en las pantallas de consulta: dentro de un aviso
   * o de una orden taparía el botón de abajo y no hace falta cambiar de modelo.
   */
  fab?: boolean;
};

const DESTINOS: { seccion: Seccion; ruta: string; texto: string; icono: NombreIcono }[] = [
  { seccion: 'inicio', ruta: '/', texto: 'Inicio', icono: 'casa' },
  { seccion: 'ordenes', ruta: '/ordenes', texto: 'Bandeja de Entrada', icono: 'bandeja' },
  { seccion: 'avisos', ruta: '/avisos', texto: 'Mis avisos', icono: 'lista' },
  { seccion: 'modelos', ruta: '/modelos', texto: 'Modelos', icono: 'bolso' },
];

const PANTALLA_POR_DEFECTO: Pantalla = { titulo: 'Inicio', seccion: 'inicio' };

/**
 * El título que una pantalla pone en la cabecera cuando el de su ruta no basta
 * (la ficha de un modelo lleva su referencia; la nota de voz, según se graba). Mientras
 * llega, o con null, se ve el título fijo de la ruta; al salir de la pantalla
 * vuelve el fijo.
 */
const TituloContexto = createContext<(titulo: string | null) => void>(() => {});

export function useTitulo(titulo: string | null) {
  const poner = useContext(TituloContexto);
  useEffect(() => {
    poner(titulo);
    return () => poner(null);
  }, [poner, titulo]);
}

/**
 * Con la app abierta, una orden nueva vibra y lo dice (la maqueta: «sonará y
 * vibrará»). Con la app cerrada lo hará la notificación push (Task 17).
 */
function useAvisoDeOrdenNueva(nuevas: number | undefined) {
  const anterior = useRef<number | null>(null);
  useEffect(() => {
    if (nuevas === undefined) return;
    if (llegaronNuevas(anterior.current, nuevas)) {
      navigator.vibrate?.(200);
      toast(tr('Tienes una orden nueva'));
    }
    anterior.current = nuevas;
  }, [nuevas]);
}

/**
 * El dedo de lado: de un destino de la barra al de al lado, solo en las cuatro
 * pantallas de la barra (dentro de una orden, de una ficha o de «Crear
 * Modificación» se perdería el sitio sin querer). Antes de Inicio está el menú.
 */
function useSecciones() {
  const navegar = useNavigate();
  const { pathname } = useLocation();
  const main = useRef<HTMLElement>(null);
  const llegaPor = useRef<Sentido | null>(null);
  const [menu, setMenu] = useState(false);
  const aqui = DESTINOS.findIndex((d) => d.ruta === pathname);

  const deslizar = (sentido: Sentido) => {
    if (menu) {
      if (sentido === 'siguiente') setMenu(false);
      return;
    }
    if (aqui === 0 && sentido === 'anterior') {
      setMenu(true);
      return;
    }
    const destino = DESTINOS[aqui + (sentido === 'siguiente' ? 1 : -1)];
    if (!destino) return;
    llegaPor.current = sentido;
    navegar(destino.ruta);
  };
  useDeslizar(aqui >= 0 ? deslizar : null);

  // La pantalla nueva entra desde el lado hacia el que se ha ido, y desde arriba.
  useLayoutEffect(() => {
    const sentido = llegaPor.current;
    llegaPor.current = null;
    if (!sentido) return;
    window.scrollTo(0, 0);
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const desdeLaDerecha = (sentido === 'siguiente') !== (document.documentElement.dir === 'rtl');
    main.current?.animate([{ transform: `translateX(${desdeLaDerecha ? 72 : -72}px)`, opacity: 0 }, { transform: 'none', opacity: 1 }], {
      duration: 200,
      easing: 'ease-out',
    });
  }, [pathname]);

  return { main, enInicio: aqui === 0, menu, setMenu };
}

function Marco() {
  const idioma = useIdioma();
  const navegar = useNavigate();
  const { main, enInicio, menu, setMenu } = useSecciones();
  const matches = useMatches();
  const ultima = matches.at(-1);
  const pantalla = (ultima?.handle as Pantalla | undefined) ?? PANTALLA_POR_DEFECTO;
  const [tituloPropio, setTituloPropio] = useState<string | null>(null);
  const { resumen } = useBandeja();
  useAvisoDeOrdenNueva(resumen?.nuevas);
  const pendientes: Partial<Record<Seccion, number>> = { ordenes: resumen?.nuevas ?? 0 };
  const destinoAtras = typeof pantalla.atras === 'function' ? pantalla.atras(ultima?.params ?? {}) : pantalla.atras;

  const atras = () => {
    if (window.history.length > 1) navegar(-1);
    else navegar(destinoAtras ?? '/');
  };

  return (
    <>
      {destinoAtras ? (
        <header className="cabecera con-atras">
          <button className="atras" type="button" aria-label={tr('Volver')} onClick={atras}>
            <Icono nombre="atras" />
          </button>
          <h1>{tituloPropio ?? tr(pantalla.titulo)}</h1>
        </header>
      ) : (
        <h1 className="solo-lector">{tr(pantalla.titulo)}</h1>
      )}
      <main ref={main}>
        <TituloContexto.Provider value={setTituloPropio}>
          <Outlet />
        </TituloContexto.Provider>
      </main>
      {pantalla.fab && (
        <button className="fab" type="button" aria-label={tr('Escanear etiqueta')} title={tr('Escanear etiqueta')} onClick={() => navegar('/escanear')}>
          <Icono nombre="qr" />
        </button>
      )}
      <nav className="nav" aria-label={tr('Secciones')}>
        {DESTINOS.map((d) => {
          const numero = pendientes[d.seccion] ?? 0;
          return (
            <button
              key={d.seccion}
              type="button"
              aria-current={pantalla.seccion === d.seccion ? 'page' : undefined}
              onClick={() => navegar(d.ruta)}
            >
              <Icono nombre={d.icono} />
              <span>{tr(d.texto)}</span>
              {numero > 0 && (
                <span className="pepita" aria-label={numero === 1 && idioma === 'es' ? '1 nueva' : tr('{n} nuevas', { n: numero })}>
                  {numero}
                </span>
              )}
            </button>
          );
        })}
      </nav>
      {enInicio && <MenuLateral abierto={menu} alCerrar={() => setMenu(false)} />}
    </>
  );
}

export default function Shell() {
  return (
    <ProveedorBandeja>
      <Marco />
    </ProveedorBandeja>
  );
}
