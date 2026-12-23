import { afterEach, describe, expect, it } from 'vitest';
import { ARABE } from './arabe';
import { delServidor, fijarIdioma, tr } from './idioma';
import { estiloFechaObjetivo, textoCambioPuesto } from './modificaciones';
import { conNombre, DE_FRANJA, DIVERTIDAS, HOLA } from './saludo';
import { hace } from './tiempo';

const fuentes = import.meta.glob<string>(['../**/*.ts', '../**/*.tsx', '!../**/*.test.ts'], { query: '?raw', import: 'default', eager: true });

afterEach(() => fijarIdioma('es'));

describe('el diccionario árabe', () => {
  it('tiene todos los textos que se piden con tr()', () => {
    const pedidos = Object.values(fuentes).flatMap((f) => [...f.matchAll(/\btr\(\s*'([^']+)'/g)].map((m) => m[1]!));
    expect(pedidos.length).toBeGreaterThan(100);
    expect([...new Set(pedidos)].filter((texto) => !(texto in ARABE))).toEqual([]);
  });

  it('tiene los títulos de las pantallas del taller y los saludos', () => {
    const titulos = [...fuentes['../App.tsx']!.matchAll(/titulo: '([^']+)'/g)].map((m) => m[1]!);
    const saludos = [HOLA, ...DE_FRANJA.map((f) => f.texto), ...DIVERTIDAS.map((f) => f.texto)];
    expect(titulos.length).toBeGreaterThan(10);
    expect([...titulos, ...saludos].filter((texto) => !(texto in ARABE))).toEqual([]);
  });

  it('conserva los huecos de cada texto', () => {
    const huecos = (texto: string) => (texto.match(/\{\w+\}/g) ?? []).sort();
    expect(Object.entries(ARABE).filter(([es, ar]) => huecos(es).join() !== huecos(ar).join())).toEqual([]);
  });
});

describe('tr y delServidor', () => {
  it('en español no tocan nada, salvo poner los valores', () => {
    expect(tr('Siguiente ({n})', { n: 2 })).toBe('Siguiente (2)');
    expect(delServidor('Refuerzos · Otros')).toBe('Refuerzos · Otros');
  });

  it('lo que no está traducido sale en español', () => {
    fijarIdioma('ar');
    expect(tr('Algo que no existe')).toBe('Algo que no existe');
  });

  it('traduce lo que arma el servidor y deja lo que ha escrito una persona', () => {
    fijarIdioma('ar');
    expect(delServidor('Refuerzos · Otros')).toBe(`${ARABE.Refuerzos} · ${ARABE.Otros}`);
    expect(delServidor('Aviso: Refuerzos')).toBe(`تبليغ: ${ARABE.Refuerzos}`);
    expect(delServidor('Orden: Cambiar el asa')).toBe('مهمة: Cambiar el asa');
    expect(delServidor('Jordi (despacho)')).toBe('Jordi (المكتب)');
    expect(delServidor('Error 502 del servidor')).toContain('502');
  });

  it('fechas, puestos y saludos', () => {
    fijarIdioma('ar');
    const ahora = new Date(2026, 11, 23, 12, 0);
    expect(hace('2026-12-23T11:59:50', ahora)).toBe('الآن');
    expect(hace('2026-12-20T11:00:00', ahora)).toContain('3');
    expect(estiloFechaObjetivo('2026-12-31', ahora).texto).toBe('التاريخ: 31 ديسمبر');
    expect(textoCambioPuesto(2)).toBe('تغيّرت الأولوية إلى رقم 2');
    expect(conNombre(tr(HOLA), null)).toBe('مرحبًا');
  });
});
