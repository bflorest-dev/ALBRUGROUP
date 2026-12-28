/** DNI (8), CE (9-12) o RUC (11), incluso si aparece dentro de otro valor. */
const IDENTIFICATION_DOCUMENT_PATTERN = /^(?:\d{8}|\d{9,12})$/;
// No cuenta la parte decimal (8.005372190936 / 8,005372190936): ahi un CE de 12 digitos es una coordenada.
const IDENTIFICATION_DOCUMENT_SEQUENCE_PATTERN = /(?<!\d)(?<!\d\.)(?<!\d,)\d{8,12}(?!\d)/;

export function looksLikeIdentificationDocument(value: string | null | undefined): boolean {
  const raw = (value ?? '').trim();
  if (!raw) {
    return false;
  }
  const digits = raw.replace(/\D/g, '');
  const withoutSeparators = raw.replace(/[@\s._-]/g, '');
  return IDENTIFICATION_DOCUMENT_SEQUENCE_PATTERN.test(raw)
    || (withoutSeparators === digits && IDENTIFICATION_DOCUMENT_PATTERN.test(digits));
}
