import { describe, expect, it } from 'vitest';
import { ESTILOS, estiloValido } from './estilo';

describe('estiloValido', () => {
  it('respeta los estilos que existen', () => {
    for (const { id } of ESTILOS) expect(estiloValido(id)).toBe(id);
  });

  it('sin nada guardado, o con un estilo que ya no existe, es el clásico', () => {
    expect(estiloValido(null)).toBe('clasico');
    expect(estiloValido('')).toBe('clasico');
    expect(estiloValido('otro')).toBe('clasico');
  });
});
