import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import {
  OPCION_PRECIO_REGULAR,
  OpcionPrecioValue,
  PlanConOpcionesPrecio,
  opcionesPrecioDe
} from '../../utils/plan-precio-opcion';

/**
 * Elección del precio con que se vende el plan: una de sus opciones promocionales o "Precio regular".
 * Se muestra solo si el plan tiene opciones; el valor lo guarda cada drawer en su formulario.
 */
@Component({
  selector: 'app-plan-precio-opcion',
  templateUrl: './plan-precio-opcion.component.html',
  styleUrl: './plan-precio-opcion.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PlanPrecioOpcionComponent {
  readonly plan = input<PlanConOpcionesPrecio | null>(null);
  readonly value = input<OpcionPrecioValue | null>('');
  readonly disabled = input(false);
  /** Muestra el aviso de obligatorio (p. ej. tras intentar guardar). */
  readonly showRequired = input(false);
  readonly name = input('plan-precio-opcion');
  readonly valueChange = output<OpcionPrecioValue>();

  protected readonly regular = OPCION_PRECIO_REGULAR;
  protected readonly opciones = computed(() => opcionesPrecioDe(this.plan()));
  protected readonly pendiente = computed(() => this.opciones().length > 0 && !this.value());

  protected money(value: number | null | undefined): string {
    return value == null ? '—' : `S/ ${Number(value).toFixed(2)}`;
  }

  protected isSelected(value: string): boolean {
    return this.value() === value;
  }

  protected select(value: string): void {
    if (this.disabled()) return;
    this.valueChange.emit(value);
  }
}
