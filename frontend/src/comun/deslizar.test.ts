import { describe, expect, it } from 'vitest';
import { sentidoDelGesto } from './deslizar';

describe('sentidoDelGesto', () => {
  it('el dedo hacia la izquierda trae lo siguiente; hacia la derecha, lo anterior', () => {
    expect(sentidoDelGesto(-120, 10, 200, false)).toBe('siguiente');
    expect(sentidoDelGesto(120, -10, 200, false)).toBe('anterior');
  });

  it('en árabe va al revés, como la barra de abajo', () => {
    expect(sentidoDelGesto(120, 0, 200, true)).toBe('siguiente');
    expect(sentidoDelGesto(-120, 0, 200, true)).toBe('anterior');
  });

  it('no cuenta si es corto, lento o más bien un scroll', () => {
    expect(sentidoDelGesto(-40, 0, 200, false)).toBeNull();
    expect(sentidoDelGesto(-120, 0, 1500, false)).toBeNull();
    expect(sentidoDelGesto(-120, 90, 200, false)).toBeNull();
    expect(sentidoDelGesto(0, 300, 200, false)).toBeNull();
  });
});
