import { describe, expect, it } from 'vitest';
import { isValidEmail, normalizeEmailInput } from './email';

describe('email utils', () => {
  it('acepta vacio y correos con formato valido', () => {
    expect(isValidEmail('')).toBe(true);
    expect(isValidEmail(null)).toBe(true);
    expect(isValidEmail('juan.perez+claro@mail.com')).toBe(true);
    expect(isValidEmail('ventas@albru.com.pe')).toBe(true);
  });

  it('rechaza correos incompletos o con caracteres invalidos', () => {
    expect(isValidEmail('juan')).toBe(false);
    expect(isValidEmail('juan@')).toBe(false);
    expect(isValidEmail('juan@mail')).toBe(false);
    expect(isValidEmail('juan@mail.c')).toBe(false);
    expect(isValidEmail('juan perez@mail.com')).toBe(false);
    expect(isValidEmail('@mail.com')).toBe(false);
  });

  it('quita espacios mientras se escribe', () => {
    expect(normalizeEmailInput(' juan @ mail.com ')).toBe('juan@mail.com');
  });
});
