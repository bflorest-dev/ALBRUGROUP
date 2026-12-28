import { describe, expect, it } from 'vitest';
import { looksLikeIdentificationDocument } from './identification-document';

describe('looksLikeIdentificationDocument', () => {
  it('detecta DNI, CE y RUC aunque traigan separadores o arroba', () => {
    expect(looksLikeIdentificationDocument('12345678')).toBe(true);
    expect(looksLikeIdentificationDocument('@12345678')).toBe(true);
    expect(looksLikeIdentificationDocument('1234.5678')).toBe(true);
    expect(looksLikeIdentificationDocument('123456789')).toBe(true);
    expect(looksLikeIdentificationDocument('20123456789')).toBe(true);
  });

  it('detecta el documento al inicio, al final o dentro del valor', () => {
    expect(looksLikeIdentificationDocument('46852020 Av. Gerardo Unger')).toBe(true);
    expect(looksLikeIdentificationDocument('Av. Gerardo Unger 46852020')).toBe(true);
    expect(looksLikeIdentificationDocument('fdfdfdf46852020')).toBe(true);
    expect(looksLikeIdentificationDocument('46852020fdfdfdf')).toBe(true);
  });

  it('no trata como documento una direccion o un usuario con letras', () => {
    expect(looksLikeIdentificationDocument('')).toBe(false);
    expect(looksLikeIdentificationDocument('Av. 123')).toBe(false);
    expect(looksLikeIdentificationDocument('EfrainBay')).toBe(false);
    expect(looksLikeIdentificationDocument('1234567')).toBe(false);
  });

  it('permite coordenadas decimales y sigue detectando un documento junto a ellas', () => {
    expect(looksLikeIdentificationDocument('-8.094989738406214, -79.005372190936')).toBe(false);
    expect(looksLikeIdentificationDocument('-8,094989738406214, -79,005372190936')).toBe(false);
    expect(looksLikeIdentificationDocument('8.12345678 -79.005372190936')).toBe(false);
    expect(looksLikeIdentificationDocument('Jr. Lima 46852020, -8.094989738406214, -79.005372190936')).toBe(true);
    expect(looksLikeIdentificationDocument('Av. Gerardo Unger, 46852020')).toBe(true);
  });
});
