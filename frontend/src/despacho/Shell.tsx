// El marco de la cara de despacho (PC): una barra arriba con la marca, las
// pestañas, quién ha entrado y «Salir»; debajo, la pantalla. La pestaña
// «Usuarios» (/admin) solo la ve el rol ADMIN. El marco lleva también la consulta de la bandeja
// (useBandeja, la misma del taller): la pepita de «Bandeja de Modificaciones» y los contadores
// de la bandeja leen de ella, y las acciones la vuelven a pedir. Lo mismo con
// las propuestas de la IA que esperan a que alguien las acepte (usePropuestas):
// su pestaña lleva su propia pepita. Encima de la
// pantalla, mientras no se hayan activado, la barra para activar los avisos.
import { Link, Outlet, useLocation } from 'react-router';
import ActivarAvisos from '../comun/ActivarAvisos';
import { Icono } from '../comun/iconos';
import { LogoPuntotres } from '../comun/LogoPuntotres';
import { numeroBandejaDespacho } from '../comun/modificaciones';
import { useSesion } from '../comun/sesion';
import { ProveedorBandeja, useBandeja } from '../comun/useBandeja';
import { ProveedorPropuestas, usePropuestas } from '../comun/usePropuestas';

/** Qué número lleva la pepita de una pestaña: los avisos nuevos del taller o las propuestas de la IA pendientes. */
type Pepita = 'bandeja' | 'propuestas';

type Pestana = { ruta: string; texto: string; activa: (camino: string) => boolean; soloAdmin?: boolean; pepita?: Pepita };

const PESTANAS: Pestana[] = [
  // La bandeja es el inicio de despacho: también queda marcada en «/».
  { ruta: '/bandeja', texto: 'Bandeja de Modificaciones', activa: (c) => c === '/' || c.startsWith('/bandeja'), pepita: 'bandeja' },
  // Una modificación de solo lectura se abre desde la ficha de un modelo: sigue marcada «Modelos».
  { ruta: '/modelos', texto: 'Modelos', activa: (c) => c.startsWith('/modelos') || c.startsWith('/modificaciones') },
  // La cola del taller: el orden en que hará las órdenes.
  { ruta: '/cola', texto: 'Lista de Prioridades', activa: (c) => c.startsWith('/cola') },
  // Cuánto lleva cada cosa sin hacerse: información, no alertas.
  { ruta: '/reportes', texto: 'Reportes', activa: (c) => c.startsWith('/reportes') },
  // Lo que la IA ha leído de un correo, un fichero o una sesión de Claude y espera a que alguien lo acepte.
  { ruta: '/propuestas', texto: 'Propuestas', activa: (c) => c.startsWith('/propuestas'), pepita: 'propuestas' },
  // Usuarios y tablets: solo la ve el rol ADMIN (y el servidor lo vuelve a exigir).
  { ruta: '/admin', texto: 'Usuarios', activa: (c) => c.startsWith('/admin'), soloAdmin: true },
];

function Marco() {
  const { sesion, salir } = useSesion();
  const { pathname } = useLocation();
  const { resumen } = useBandeja();
  const { pendientes: propuestas } = usePropuestas();
  const esAdmin = sesion?.rol === 'ADMIN';
  const pepitas: Record<Pepita, { numero: number; texto: string }> = {
    // Lo que hay que mirar ya: avisos nuevos del taller y órdenes con una duda por contestar.
    bandeja: { numero: numeroBandejaDespacho(resumen), texto: 'por mirar' },
    // Las propuestas de la IA sin resolver. Null mientras no se sabe (o con un servidor sin esta API): sin pepita.
    propuestas: { numero: propuestas ?? 0, texto: 'por aceptar' },
  };

  return (
    <div className="despacho">
      <header className="despacho-barra">
        <span className="marca">
          <LogoPuntotres className="logo" />
          Modelos · Puntotres
        </span>
        <nav className="pestanas" aria-label="Secciones">
          {PESTANAS.filter((p) => !p.soloAdmin || esAdmin).map((p) => {
            const pepita = p.pepita ? pepitas[p.pepita] : null;
            return (
              <Link key={p.ruta} to={p.ruta} aria-current={p.activa(pathname) ? 'page' : undefined}>
                {p.texto}
                {pepita && pepita.numero > 0 && (
                  <span className="pepita" aria-label={`${pepita.numero} ${pepita.texto}`}>
                    {pepita.numero}
                  </span>
                )}
              </Link>
            );
          })}
        </nav>
        <div className="usuario">
          <span>{sesion?.nombre}</span>
          <button type="button" onClick={() => void salir()}>
            <Icono nombre="salir" /> Salir
          </button>
        </div>
      </header>
      <main>
        <ActivarAvisos compacta motivo="Para enterarte cuando el taller avise de un cambio" />
        <Outlet />
      </main>
    </div>
  );
}

export default function Shell() {
  return (
    <ProveedorBandeja>
      <ProveedorPropuestas>
        <Marco />
      </ProveedorPropuestas>
    </ProveedorBandeja>
  );
}
