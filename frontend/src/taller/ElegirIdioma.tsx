// El interruptor de idioma, debajo de los estilos: a la izquierda el español,
// a la derecha el árabe. No se gira con la página, para que cada idioma se
// quede en su sitio, y cada nombre va en su propio idioma.
import { elegirIdioma, useIdioma } from '../comun/idioma';

export default function ElegirIdioma() {
  const arabe = useIdioma() === 'ar';
  return (
    <button className="interruptor-estilo elegir-idioma" type="button" role="switch" aria-checked={arabe} aria-label="العربية" dir="ltr" onClick={() => elegirIdioma(arabe ? 'es' : 'ar')}>
      <span lang="es" className={arabe ? undefined : 'puesto-idioma'}>
        Español
      </span>
      <span className="interruptor-pista" />
      <span lang="ar" className={arabe ? 'puesto-idioma' : undefined}>
        العربية
      </span>
    </button>
  );
}
