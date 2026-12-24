// La ficha de un modelo en el taller: la referencia en la cabecera, el nombre
// en grande con su cliente, y la foto principal, que nace fundida debajo del
// cliente y se queda quieta mientras las áreas (avisar de un cambio, documentos,
// historial y las demás fotos) suben por encima. Al subir, la foto nítida se
// disuelve y queda solo su copia muy borrosa: son dos capas y no un desenfoque
// que cambia, porque recalcularlo en cada fotograma se atasca en una tablet.
import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { ErrorApi, api } from '../comun/api';
import Etapa from '../comun/Etapa';
import FotoModelo from '../comun/FotoModelo';
import Historial from '../comun/Historial';
import { Icono } from '../comun/iconos';
import { documentoUrl, fotoUrl, rutaTallerDeEvento, type ModeloFicha } from '../comun/modelos';
import FotoCompleta from './FotoCompleta';
import { useTitulo } from './Shell';
import { tr } from '../comun/idioma';

/** Cuánto hay que subir, en altos de pantalla, para que de la foto quede solo lo borroso. */
const SUBIDA_BORROSA = 0.35;

export default function FichaModelo() {
  const { id } = useParams();
  const navegar = useNavigate();
  const [ficha, setFicha] = useState<ModeloFicha | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [fotoAbierta, setFotoAbierta] = useState<number | null>(null);
  const nitida = useRef<HTMLDivElement>(null);

  // Solo vale la respuesta de la última petición: al saltar de ficha en ficha
  // (el escáner), una respuesta lenta del modelo anterior no debe pisar la buena.
  const peticion = useRef(0);
  const cargar = useCallback(() => {
    const esta = ++peticion.current;
    setError(null);
    setFicha(null);
    api<ModeloFicha>(`/api/modelos/${id}`)
      .then((f) => esta === peticion.current && setFicha(f))
      .catch((e: unknown) => esta === peticion.current && setError(e instanceof ErrorApi ? e.message : tr('No se ha podido cargar el modelo')));
  }, [id]);

  useEffect(cargar, [cargar]);
  useTitulo(ficha?.modelo.referencia ?? null);

  // Directo al estilo y no por estado: con cada scroll se repintaría la ficha entera.
  useEffect(() => {
    if (!ficha) return;
    const disolver = () => {
      const capa = nitida.current;
      if (!capa) return;
      const queda = Math.min(1, Math.max(0, 1 - window.scrollY / (window.innerHeight * SUBIDA_BORROSA)));
      capa.style.opacity = String(queda);
      // Disuelta no se puede tocar por los huecos entre las áreas.
      capa.style.visibility = queda === 0 ? 'hidden' : 'visible';
    };
    disolver();
    window.addEventListener('scroll', disolver, { passive: true });
    window.addEventListener('resize', disolver);
    return () => {
      window.removeEventListener('scroll', disolver);
      window.removeEventListener('resize', disolver);
    };
  }, [ficha]);

  if (error) {
    return (
      <div className="vacio">
        <b>{error}</b>
        <button className="boton" type="button" onClick={cargar}>
          {tr('Reintentar')}
        </button>
      </div>
    );
  }
  if (!ficha) return null;
  const m = ficha.modelo;
  const principal = m.fotoPrincipalId;
  const secundarias = ficha.fotos.filter((f) => f.id !== principal);

  return (
    <div className="ficha-modelo">
      <div className="foto-borrosa" aria-hidden="true">
        <FotoModelo modelo={m} />
      </div>
      <div className="titular">
        <h2>{m.nombre || m.referencia}</h2>
        <p>
          <span>{m.cliente}</span>
          <Etapa etapa={m.etapa} />
        </p>
      </div>
      <div className="foto-nitida" ref={nitida}>
        {principal === null ? (
          <FotoModelo modelo={m} />
        ) : (
          <button type="button" aria-label={tr('Ver la foto principal en grande')} onClick={() => setFotoAbierta(principal)}>
            <FotoModelo modelo={m} />
          </button>
        )}
      </div>
      <div className="areas">
        <button className="boton marca" type="button" onClick={() => navegar(`/cambio?modelo=${m.id}`)}>
          <Icono nombre="mic" /> {tr('Crear Modificación de este modelo')}
        </button>
        {ficha.documentos.length > 0 && (
          <section className="area">
            <h3>{tr('Documentos')}</h3>
            <ul className="enlaces-doc">
              {ficha.documentos.map((d) => (
                <li key={d.id}>
                  <a href={documentoUrl(d.id)} target="_blank" rel="noopener">
                    <Icono nombre="pdf" />
                    <bdi>{d.nombre}</bdi>
                  </a>
                </li>
              ))}
            </ul>
          </section>
        )}
        <section className="area">
          <h3>{tr('Historial')}</h3>
          <Historial eventos={ficha.lineaTiempo} enlace={rutaTallerDeEvento} />
        </section>
        {secundarias.length > 0 && (
          <section className="area">
            <h3>{tr('Más fotos')}</h3>
            <div className="carrusel">
              {secundarias.map((f, i) => (
                <button key={f.id} type="button" aria-label={tr('Ver la foto {n} en grande', { n: i + 1 })} onClick={() => setFotoAbierta(f.id)}>
                  <img src={fotoUrl(f.id)} alt="" loading="lazy" />
                </button>
              ))}
            </div>
          </section>
        )}
      </div>
      {fotoAbierta !== null && (
        <FotoCompleta src={fotoUrl(fotoAbierta)} alt={tr('Foto de {r}', { r: m.referencia })} onCerrar={() => setFotoAbierta(null)} />
      )}
    </div>
  );
}
