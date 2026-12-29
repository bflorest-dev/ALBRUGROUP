/**
 * Borrador del diálogo de plan (crear / editar) para no perder lo escrito si la página
 * se recarga (despliegue, F5, caída de red). Vive en localStorage, ligado al usuario
 * y con vencimiento, y se borra al guardar o al descartar los cambios.
 */
export const PLAN_FORM_DRAFT_KEY = 'albru.community.plan-form.draft';
const PLAN_FORM_DRAFT_TTL_MS = 24 * 60 * 60 * 1000;

export type PlanFormDraftMode = 'create' | 'edit';

export interface PlanFormDraftPromoOption {
  id: number | null;
  precio: string;
  meses: string;
}

export interface PlanFormDraftAdditional {
  idAdicional: number;
  nombre: string;
  cantidadIncluida: number;
  permiteCompraAdicional: boolean;
  cantidadMaximaAdicional: number;
}

/** Contenido comparable del formulario (sin metadatos): sirve para saber si hubo cambios. */
export interface PlanFormDraftContent {
  mode: PlanFormDraftMode;
  planId: number | null;
  form: Record<string, unknown>;
  providerId: number;
  additionals: PlanFormDraftAdditional[];
  type: string | null;
  services: string[];
  pricePromotional: boolean;
  promoOptions: PlanFormDraftPromoOption[];
  campaign: string;
  speedPromotional: boolean;
}

export interface PlanFormDraft extends PlanFormDraftContent {
  owner: string;
  savedAt: number;
}

export function readPlanFormDraft(owner: string): PlanFormDraft | null {
  const storage = getStorage();
  if (!storage || !owner) return null;
  const raw = storage.getItem(PLAN_FORM_DRAFT_KEY);
  if (!raw) return null;
  try {
    const value = JSON.parse(raw) as Partial<PlanFormDraft>;
    const valid =
      (value.mode === 'create' || value.mode === 'edit')
      && typeof value.owner === 'string'
      && typeof value.savedAt === 'number'
      && !!value.form && typeof value.form === 'object'
      && (value.mode === 'create' || typeof value.planId === 'number');
    if (!valid) {
      console.warn('PlanFormDraft: borrador con formato inválido, se descarta');
      clearPlanFormDraft();
      return null;
    }
    if (Date.now() - value.savedAt! > PLAN_FORM_DRAFT_TTL_MS) {
      clearPlanFormDraft();
      return null;
    }
    // Otro usuario en el mismo navegador: no se muestra ni se borra el suyo.
    if (value.owner !== owner) return null;
    return value as PlanFormDraft;
  } catch (error) {
    console.warn('PlanFormDraft: no se pudo leer el borrador, se descarta', error);
    clearPlanFormDraft();
    return null;
  }
}

export function savePlanFormDraft(draft: PlanFormDraft): void {
  try {
    getStorage()?.setItem(PLAN_FORM_DRAFT_KEY, JSON.stringify(draft));
  } catch {
    // El borrador es una ayuda: si el navegador niega el almacenamiento, el formulario sigue funcionando.
  }
}

export function clearPlanFormDraft(): void {
  try {
    getStorage()?.removeItem(PLAN_FORM_DRAFT_KEY);
  } catch {
    // Igual que arriba: sin almacenamiento no hay borrador que limpiar.
  }
}

function getStorage(): Storage | null {
  if (typeof window === 'undefined') return null;
  try {
    return window.localStorage;
  } catch {
    return null;
  }
}
