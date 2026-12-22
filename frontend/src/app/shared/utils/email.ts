import { AbstractControl, ValidationErrors } from '@angular/forms';

const VALID_EMAIL_REGEX = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}$/;

/** Quita espacios mientras se escribe: un correo nunca los lleva. */
export function normalizeEmailInput(value: string): string {
  return value.replace(/\s/g, '');
}

export function isValidEmail(value: string | null | undefined): boolean {
  const normalized = value?.trim() ?? '';
  return !normalized || VALID_EMAIL_REGEX.test(normalized);
}

/** Mas estricto que Validators.email (que acepta "a@b"): exige dominio con punto y TLD de 2+ letras. Vacio es valido. */
export function emailValidator(control: AbstractControl<string | null>): ValidationErrors | null {
  return isValidEmail(control.value) ? null : { email: true };
}
