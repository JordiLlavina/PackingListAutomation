import { describe, expect, it } from 'vitest';
import { estadoDispositivo, pareceCorreo, type Dispositivo } from './admin';

function dispositivo(cambios: Partial<Dispositivo>): Dispositivo {
  return {
    id: 1,
    usuarioId: 2,
    usuario: 'Bachir',
    nombre: 'Chrome en Android',
    alta: '2026-11-01T09:00:00',
    ultimoUso: '2026-11-09T11:00:00',
    revocado: false,
    ...cambios,
  };
}

describe('estadoDispositivo', () => {
  it('revocado manda sobre todo lo demás', () => {
    expect(estadoDispositivo(dispositivo({ revocado: true }))).toBe('revocado');
    expect(estadoDispositivo(dispositivo({ revocado: true, ultimoUso: null }))).toBe('revocado');
  });

  it('sin último uso es «sin usar»', () => {
    expect(estadoDispositivo(dispositivo({ ultimoUso: null }))).toBe('sin usar');
  });

  it('usado y sin revocar es «activo»', () => {
    expect(estadoDispositivo(dispositivo({}))).toBe('activo');
  });
});

describe('pareceCorreo', () => {
  it('pide algo delante y detrás de la arroba, con su punto', () => {
    expect(pareceCorreo('marta@puntotres.com')).toBe(true);
    expect(pareceCorreo('  Marta@Puntotres.Com ')).toBe(true);
    expect(pareceCorreo('marta@puntotres')).toBe(false);
    expect(pareceCorreo('marta puntotres.com')).toBe(false);
    expect(pareceCorreo('marta@@puntotres.com')).toBe(false);
  });

  it('vacío no es un correo (es quitarlo, que se decide aparte)', () => {
    expect(pareceCorreo('')).toBe(false);
    expect(pareceCorreo('   ')).toBe(false);
  });
});
