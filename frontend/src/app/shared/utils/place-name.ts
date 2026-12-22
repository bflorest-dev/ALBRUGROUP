import { AbstractControl, ValidationErrors } from '@angular/forms';

const DIGIT_REGEX = /\d/u;

/** Quita los digitos mientras se escribe o pega; conserva letras, espacios y signos (. - ' / etc.). */
export function removeDigits(value: string): string {
  return value.replace(/\d/gu, '');
}

export function hasNoDigits(value: string | null | undefined): boolean {
  return !DIGIT_REGEX.test(value ?? '');
}

/** Para nombres de lugar (urbanizacion): vacio es valido, cualquier numero no. */
export function noDigitsValidator(control: AbstractControl<string | null>): ValidationErrors | null {
  return hasNoDigits(control.value) ? null : { noDigits: true };
}
