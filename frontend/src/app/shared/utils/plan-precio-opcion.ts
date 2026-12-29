/**
 * Elección del precio promocional de un plan en la venta (rework 69).
 * Un solo valor de formulario por drawer:
 *   ''        → aún no elegido (obligatorio si el plan tiene opciones)
 *   'REGULAR' → el asesor eligió "Precio regular"
 *   '<id>'    → id de la opción de precio promocional elegida
 */
export type OpcionPrecioValue = string;
export const OPCION_PRECIO_REGULAR = 'REGULAR';

export interface PlanConOpcionesPrecio {
  id?: number | null;
  precio?: number | null;
  preciosPromocionales?: ReadonlyArray<{ id: number; precio: number; meses: number }> | null;
  precioPromocional?: number | null;
  mesesPromocionPrecio?: number | null;
}

export function opcionesPrecioDe(plan: PlanConOpcionesPrecio | null | undefined): ReadonlyArray<{ id: number; precio: number; meses: number }> {
  return plan?.preciosPromocionales ?? [];
}

/** Valor inicial al abrir un lead que ya tiene plan. */
export function opcionPrecioInicial(idPlan: number | null | undefined, idOpcion: number | null | undefined): OpcionPrecioValue {
  if (!idPlan) return '';
  return idOpcion ? String(idOpcion) : OPCION_PRECIO_REGULAR;
}

/** Valor al cambiar de plan: sin opciones no hay nada que elegir; con opciones, el asesor debe elegir. */
export function opcionPrecioParaPlanNuevo(plan: PlanConOpcionesPrecio | null | undefined): OpcionPrecioValue {
  if (!plan?.id) return '';
  return opcionesPrecioDe(plan).length ? '' : OPCION_PRECIO_REGULAR;
}

/** Falta elegir: hay plan con opciones y no se marcó ninguna (ni "Precio regular"). */
export function opcionPrecioPendiente(plan: PlanConOpcionesPrecio | null | undefined, value: OpcionPrecioValue | null | undefined): boolean {
  return !!plan?.id && opcionesPrecioDe(plan).length > 0 && !value;
}

/** Campos del request (LeadOfertaComercialRequest, freelance, subsanación). */
export function opcionPrecioRequest(value: OpcionPrecioValue | null | undefined): {
  idPlanPrecioPromocional: number | null;
  sinPrecioPromocional: boolean | null;
} {
  if (value === OPCION_PRECIO_REGULAR) return { idPlanPrecioPromocional: null, sinPrecioPromocional: true };
  const id = Number(value);
  return Number.isInteger(id) && id > 0
    ? { idPlanPrecioPromocional: id, sinPrecioPromocional: null }
    : { idPlanPrecioPromocional: null, sinPrecioPromocional: null };
}

/** Texto del precio vendido, desde los valores congelados en el lead. */
export function precioVendidoLabel(
  precioPlan: number | null | undefined,
  precioPromocional: number | null | undefined,
  meses: number | null | undefined
): string {
  const money = (v: number) => `S/ ${Number(v).toFixed(2)}`;
  if (precioPromocional != null) {
    return `${money(precioPromocional)} por ${meses ?? '?'} ${meses === 1 ? 'mes' : 'meses'}, luego ${precioPlan != null ? money(precioPlan) : 'precio regular'}`;
  }
  return precioPlan != null ? `${money(precioPlan)} (precio regular)` : '';
}
