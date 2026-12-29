import { CommonModule, DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  EventEmitter,
  HostListener,
  Inject,
  Input,
  OnChanges,
  OnDestroy,
  Output,
  SimpleChanges,
  signal
} from '@angular/core';
import { AbstractControl, FormGroup, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { CheckboxModule } from 'primeng/checkbox';
import { DatePickerModule } from 'primeng/datepicker';
import { InputTextModule } from 'primeng/inputtext';
import { SelectModule } from 'primeng/select';
import {
  AdicionalResponse,
  EventoResponse,
  LeadDetalleResponse,
  PlanOfertaFilterChange,
  PlanOfertaFilterState,
  PlanOfertaServiceComposition,
  PlanResponse,
  PromocionComercialResponse,
  SubtipificacionResponse,
  Tecnologia,
  TipificacionResponse,
  TipoDomicilioOption,
  UbigeoItem
} from '../../models/preventa/preventa.models';
import { PhoneActionButtonComponent } from '../phone-action-button/phone-action-button.component';
import { LeadCommentsPopoverComponent } from '../lead-comments-popover/lead-comments-popover.component';
import { normalizeEmailInput } from '../../utils/email';
import { normalizePersonNameFinal, normalizePersonNameInput } from '../../utils/person-name';
import { removeDigits } from '../../utils/place-name';
import { PlanPrecioOpcionComponent } from '../plan-precio-opcion/plan-precio-opcion.component';
import { opcionPrecioParaPlanNuevo, opcionPrecioPendiente, precioVendidoLabel } from '../../utils/plan-precio-opcion';

export type VentaDrawerMode = 'gestion' | 'consulta';
export type VentaPostventaConfirmationStep = 'review' | 'final';
export type VentaPostventaConfirmationAction = 'continue' | 'confirm' | 'cancel';
export interface VentaPostventaConfirmation {
  step: VentaPostventaConfirmationStep;
  lead: string;
  cliente: string;
  documento: string;
  fechaInstalacion: string;
  tipificacion: string;
  advertenciaFechaAnterior: boolean;
}
type VentaDrawerTab = 'datos' | 'direccion' | 'plan' | 'historial';
type EditableSection = 'identidad' | 'contacto' | 'proveedor' | 'ubicacion' | 'detalle-direccion' | 'geolocalizacion' | null;
type ProviderOption = { id: number; nombre: string };
type AdditionalSelection = { idAdicional: number; nombre: string; precioUnitario?: number | null; cantidad: number };
type IncludedAdditional = {
  idAdicional?: number | null;
  nombreAdicional?: string | null;
  cantidadIncluida?: number | null;
};
type HistoryGroup = { key: string; label: string; events: EventoResponse[] };

@Component({
  selector: 'app-venta-drawer-v2',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    ButtonModule,
    CheckboxModule,
    DatePickerModule,
    InputTextModule,
    SelectModule,
    PhoneActionButtonComponent,
    LeadCommentsPopoverComponent,
    PlanPrecioOpcionComponent
  ],
  templateUrl: './venta-drawer-v2.component.html',
  styleUrl: './venta-drawer-v2.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class VentaDrawerV2Component implements OnChanges, OnDestroy {
  @Input() visible = false;
  @Input() mode: VentaDrawerMode = 'gestion';
  @Input() detail: LeadDetalleResponse | null = null;
  @Input({ required: true }) datosForm!: FormGroup;
  @Input({ required: true }) direccionForm!: FormGroup;
  @Input({ required: true }) ofertaForm!: FormGroup;
  @Input({ required: true }) tipificacionForm!: FormGroup;
  @Input() camposVisibles: ReadonlySet<string> = new Set<string>();
  @Input() tipoDocumentoOptions: string[] = [];
  @Input() tipoDomicilioOptions: TipoDomicilioOption[] = [];
  @Input() tipoViaOptions: string[] = [];
  @Input() tipoUrbanizacionOptions: string[] = [];
  @Input() departamentos: UbigeoItem[] = [];
  @Input() provinciasDomicilio: UbigeoItem[] = [];
  @Input() distritosDomicilio: UbigeoItem[] = [];
  @Input() providerOptions: ProviderOption[] = [];
  @Input() providerLocked = false;
  @Input() planOptions: Array<Partial<PlanResponse> & { id: number; nombre: string }> = [];
  @Input() currentPlanId: number | null = null;
  @Input() showPlanFilters = false;
  @Input() planOfertaFilters: PlanOfertaFilterState = {
    tienePrecioPromocional: true,
    tieneVelocidadPromocional: false,
    tienePromocionInterna: true,
    tipoServicio: null
  };
  @Input() planOfertaLoading = false;
  @Input() planOfertaError: string | null = null;
  @Input() planOfertaZoneLabel: string | null = null;
  @Input() planOfertaZoneAvailable = false;
  @Input() promocionOptions: Array<Partial<PromocionComercialResponse> & { id: number; reglaComercial: string }> = [];
  @Input() adicionales: AdicionalResponse[] = [];
  @Input() selectedAdditionals: AdditionalSelection[] = [];
  @Input() additionalsTotal = 0;
  @Input() offerLocked = false;
  @Input() offerNoticeText: string | null = null;
  @Input() tipificaciones: TipificacionResponse[] = [];
  @Input() subtipificaciones: SubtipificacionResponse[] = [];
  @Input() requiresProgramming = false;
  @Input() requiresInstallDate = false;
  @Input() requiresRejectionDate = false;
  @Input() requiresSecSot = false;
  @Input() requiresCustomerId = false;
  @Input() canMutate = true;
  @Input() saving = false;
  @Input() postventaConfirmation: VentaPostventaConfirmation | null = null;
  @Input() tipificationMessage: string | null = null;
  @Input() eventos: EventoResponse[] = [];
  @Input() historyLoading = false;
  @Input() historyError: string | null = null;
  @Input() saveChanges: (() => Promise<boolean>) | null = null;
  @Input() estadoExpediente: string | null = null;

  @Output() closeRequested = new EventEmitter<void>();
  @Output() callStarted = new EventEmitter<void>();
  @Output() callError = new EventEmitter<string>();
  @Output() chatRequested = new EventEmitter<void>();
  @Output() tipoDocumentoChange = new EventEmitter<void>();
  @Output() departamentoDomicilioChange = new EventEmitter<void>();
  @Output() provinciaDomicilioChange = new EventEmitter<void>();
  @Output() distritoDomicilioChange = new EventEmitter<void>();
  @Output() ofertaProviderChange = new EventEmitter<number>();
  @Output() planChange = new EventEmitter<void>();
  @Output() planOfertaFilterChange = new EventEmitter<PlanOfertaFilterChange>();
  @Output() incrementarAdicional = new EventEmitter<AdicionalResponse>();
  @Output() disminuirAdicional = new EventEmitter<AdicionalResponse>();
  @Output() tipificacionSelected = new EventEmitter<string | null>();
  @Output() subtipificacionSelected = new EventEmitter<string | null>();
  @Output() tipifyRequested = new EventEmitter<void>();
  @Output() postventaConfirmationAction = new EventEmitter<VentaPostventaConfirmationAction>();
  @Output() retryHistory = new EventEmitter<void>();
  @Output() estadoExpedienteChange = new EventEmitter<string>();
  protected pendingExpedienteConfirm = false;

  protected readonly activeTab = signal<VentaDrawerTab>('datos');
  protected readonly summaryOpen = signal(true);
  protected readonly editingSection = signal<EditableSection>(null);
  protected readonly planEditing = signal(false);
  protected readonly coordinatePasteMessage = signal<string | null>(null);
  protected readonly historyFilter = signal<'TODO' | 'COMENTARIOS' | 'TIPIFICACION' | 'ASIGNACION'>('COMENTARIOS');
  protected readonly sectionSaving = signal(false);
  protected readonly tecnologiaOptions: Tecnologia[] = ['HFC', 'FTTH', 'HIBRIDA'];
  protected readonly providerCopyState = signal<'idle' | 'success' | 'error'>('idle');
  protected readonly planOfertaServiceOptions: { label: string; value: PlanOfertaServiceComposition | null }[] = [
    { label: 'Todos', value: null },
    { label: 'Internet', value: 'INTERNET' },
    { label: 'Internet + TV', value: 'INTERNET_TV' },
    { label: 'Internet + TV + teléfono', value: 'INTERNET_TV_TELEFONIA' }
  ];

  private sectionSnapshot: Record<string, unknown> | null = null;
  private planSnapshot: Record<string, unknown> | null = null;
  protected readonly planPriceRequired = signal(false);
  private previousBodyOverflow = '';
  private previousRootOverflow = '';
  private readonly pickerDateCache = new Map<string, Date | null>();

  constructor(@Inject(DOCUMENT) private readonly document: Document) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['visible']) {
      this.document.body.classList.toggle('venta-drawer-v2-open', this.visible);
      if (this.visible) {
        this.previousBodyOverflow = this.document.body.style.overflow;
        this.previousRootOverflow = this.document.documentElement.style.overflow;
        this.document.body.style.overflow = 'hidden';
        this.document.documentElement.style.overflow = 'hidden';
        this.activeTab.set('datos');
        this.historyFilter.set('COMENTARIOS');
        this.summaryOpen.set(true);
        this.editingSection.set(null);
        this.planEditing.set(false);
        this.providerCopyState.set('idle');
      } else {
        this.restoreBodyScroll();
        this.pickerDateCache.clear();
      }
    }
  }

  ngOnDestroy(): void {
    this.document.body.classList.remove('venta-drawer-v2-open');
    this.restoreBodyScroll();
  }

  @HostListener('document:keydown.escape')
  protected onEscape(): void {
    if (this.visible && !this.saving) {
      this.closeRequested.emit();
    }
  }

  protected readonly tabs: Array<{ id: VentaDrawerTab; label: string; icon: string }> = [
    { id: 'datos', label: 'Datos', icon: 'pi pi-id-card' },
    { id: 'direccion', label: 'Dirección', icon: 'pi pi-map-marker' },
    { id: 'plan', label: 'Plan', icon: 'pi pi-box' },
    { id: 'historial', label: 'Historial', icon: 'pi pi-history' }
  ];

  protected get readOnly(): boolean {
    return this.mode === 'consulta';
  }

  protected setTab(tab: VentaDrawerTab): void {
    this.activeTab.set(tab);
    if (tab === 'historial') {
      this.historyFilter.set('COMENTARIOS');
    }
    this.editingSection.set(null);
    this.planEditing.set(false);
    this.coordinatePasteMessage.set(null);
  }

  protected startSectionEdit(section: Exclude<EditableSection, null>): void {
    if (this.readOnly || !this.canMutate) return;
    this.sectionSnapshot = this.formForSection(section).getRawValue();
    this.editingSection.set(section);
  }

  protected cancelSectionEdit(): void {
    const section = this.editingSection();
    if (section && this.sectionSnapshot) {
      this.formForSection(section).reset(this.sectionSnapshot);
    }
    this.sectionSnapshot = null;
    this.editingSection.set(null);
    this.coordinatePasteMessage.set(null);
  }

  protected async applySectionEdit(): Promise<void> {
    if (!this.saveChanges || this.sectionSaving()) return;
    this.sectionSaving.set(true);
    try {
      if (await this.saveChanges()) {
        this.sectionSnapshot = null;
        this.editingSection.set(null);
        this.coordinatePasteMessage.set(null);
      }
    } finally {
      this.sectionSaving.set(false);
    }
  }

  protected startPlanEdit(): void {
    if (this.readOnly || this.offerLocked || !this.canMutate) return;
    this.planSnapshot = this.ofertaForm.getRawValue();
    this.planEditing.set(true);
  }

  protected cancelPlanEdit(): void {
    if (this.planSnapshot) this.ofertaForm.reset(this.planSnapshot);
    this.planSnapshot = null;
    this.planEditing.set(false);
  }

  protected async applyPlanEdit(): Promise<void> {
    if (!this.saveChanges || this.sectionSaving()) return;
    if (opcionPrecioPendiente(this.selectedPlan(), this.opcionPrecioValue())) {
      this.planPriceRequired.set(true);
      return;
    }
    this.planPriceRequired.set(false);
    this.sectionSaving.set(true);
    try {
      if (await this.saveChanges()) {
        this.planSnapshot = null;
        this.planEditing.set(false);
      }
    } finally {
      this.sectionSaving.set(false);
    }
  }

  protected onPlanWheel(event: WheelEvent): void {
    if (!this.planEditing() || this.readOnly || this.offerLocked || !this.canMutate || this.planOptions.length < 2) {
      return;
    }

    event.preventDefault();
    event.stopPropagation();

    const direction = event.deltaY > 0 ? 1 : event.deltaY < 0 ? -1 : 0;
    if (!direction) return;

    const control = this.ofertaForm.get('idPlan');
    const currentId = Number(control?.value ?? 0);
    const currentIndex = this.planOptions.findIndex((plan) => plan.id === currentId);
    if (!control || currentIndex < 0) return;

    const nextIndex = Math.max(0, Math.min(this.planOptions.length - 1, currentIndex + direction));
    if (nextIndex === currentIndex) return;

    control.setValue(this.planOptions[nextIndex].id);
    control.markAsDirty();
    this.onPlanSelected();
  }

  protected formForSection(section: Exclude<EditableSection, null>): FormGroup {
    return section === 'identidad' || section === 'contacto' || section === 'proveedor'
      ? this.datosForm
      : this.direccionForm;
  }

  protected hasValue(form: FormGroup, control: string): boolean {
    const value = form.get(control)?.value;
    return value !== null && value !== undefined && String(value).trim() !== '';
  }

  protected showConfiguredField(key: string, form: FormGroup, control: string): boolean {
    return this.camposVisibles.has(key) || this.hasValue(form, control);
  }

  protected providerName(): string {
    if (this.planEditing()) {
      return String(this.selectedPlan()?.nombreProveedor ?? '').trim().toUpperCase();
    }
    const nestedProvider = String(this.detail?.plan?.nombreProveedor ?? '').trim();
    const fallbackProvider = String(this.detail?.nombreProveedorPlan ?? '').trim();
    return (nestedProvider || fallbackProvider).toUpperCase();
  }

  protected isClaro(): boolean {
    return this.providerName() === 'CLARO';
  }

  protected isWin(): boolean {
    return this.providerName() === 'WIN';
  }

  protected hasProviderSpecificSummary(): boolean {
    return this.isWin() || this.isClaro();
  }

  protected providerSummaryFeatureLabel(): string {
    return this.isWin() ? 'Jala cobertura' : 'Full Claro';
  }

  protected providerSummaryFeatureValue(): string {
    const controlName = this.isWin() ? 'esJalaCobertura' : 'esFullClaro';
    const formValue = this.direccionForm?.get(controlName)?.value;
    const detailValue = this.isWin() ? this.detail?.esJalaCobertura : this.detail?.esFullClaro;
    return this.booleanDisplay(formValue ?? detailValue);
  }

  protected summaryBirth(): string {
    const parts = [
      this.detail?.fechaNacimiento ? this.formatDate(this.detail.fechaNacimiento) : null,
      this.birthPlace()
    ].filter((value): value is string => !!value && value !== 'Sin registrar');
    return parts.join(' · ') || 'Sin registrar';
  }

  protected birthPlace(): string {
    return [
      this.detail?.departamentoNacimiento,
      this.detail?.provinciaNacimiento,
      this.detail?.distritoNacimiento
    ].filter((value): value is string => !!value && value.trim() !== '').join(' · ')
      || this.detail?.ubigeoNacimiento
      || '';
  }

  protected summaryDomicileUbigeo(): string {
    return [
      this.detail?.departamentoDomicilio,
      this.detail?.provinciaDomicilio,
      this.detail?.distritoDomicilio
    ].filter((value): value is string => !!value && value.trim() !== '').join(' · ')
      || 'Sin registrar';
  }

  protected summaryPlan(): string {
    const plan = this.selectedPlan()?.nombre || this.detail?.plan?.nombre || this.detail?.nombrePlan;
    const promotion = this.selectedPromotion()?.reglaComercial
      || this.detail?.promocionInterna?.reglaComercial
      || this.detail?.nombrePromocionInterna;
    return [plan, promotion].filter((value): value is string => !!value && value.trim() !== '').join(' · ') || 'Sin registrar';
  }

  protected summaryCoordinates(): string {
    return [this.detail?.latitud, this.detail?.longitud]
      .filter((value): value is string => !!value && value.trim() !== '')
      .join(' · ') || 'Sin registrar';
  }

  protected providerDataSectionTitle(): string {
    if (this.isWin()) {
      return 'Datos Titular Linea Telefonica';
    }
    if (this.isClaro()) {
      return 'Datos adicionales del Titular';
    }
    return 'Datos según proveedor';
  }

  protected async copyWinProviderData(): Promise<void> {
    const values = [
      this.datosForm.get('numeroDocumentoTitularCelularRegistro')?.value,
      this.datosForm.get('nombreTitularCelularRegistro')?.value,
      this.datosForm.get('parentesco')?.value
    ]
      .map((value) => String(value ?? '').trim())
      .filter(Boolean);
    const text = values.join(' ');

    if (!text) {
      this.providerCopyState.set('error');
      return;
    }

    try {
      const windowRef = this.document.defaultView;
      if (windowRef?.navigator?.clipboard && windowRef.isSecureContext) {
        await windowRef.navigator.clipboard.writeText(text);
      } else if (!this.copyTextLegacy(text)) {
        throw new Error('Clipboard API unavailable');
      }
      this.providerCopyState.set('success');
    } catch {
      this.providerCopyState.set('error');
    }
  }

  private copyTextLegacy(value: string): boolean {
    const textarea = this.document.createElement('textarea');
    textarea.value = value;
    textarea.setAttribute('readonly', '');
    textarea.style.position = 'fixed';
    textarea.style.opacity = '0';
    this.document.body.appendChild(textarea);
    textarea.select();
    const copied = this.document.execCommand('copy');
    textarea.remove();
    return copied;
  }

  protected tipoDomicilioNombre(): string {
    const id = this.direccionForm.get('idTipoDomicilio')?.value;
    if (!id) return this.display(this.detail?.nombreTipoDomicilio);
    return this.tipoDomicilioOptions.find(o => o.id === id)?.nombre
      ?? this.display(this.detail?.nombreTipoDomicilio);
  }

  protected booleanDisplay(value: unknown): string {
    return value === true ? 'Sí' : 'No';
  }

  protected display(value: unknown, empty = 'Sin registrar'): string {
    if (value === null || value === undefined || String(value).trim() === '') return empty;
    return String(value);
  }

  protected providerLabel(): string {
    if (this.planEditing()) {
      return this.display(
        this.selectedPlan()?.nombreProveedor
          ?? this.detail?.nombreProveedorPlan
          ?? this.detail?.nombreProveedorEquipo,
        'Proveedor'
      );
    }
    return this.display(
      this.detail?.nombreProveedorPlan ?? this.detail?.nombreProveedorCampana ?? this.detail?.nombreProveedorEquipo,
      'Proveedor'
    );
  }

  protected changePlanOfertaFilter(key: PlanOfertaFilterChange['key'], value: PlanOfertaFilterChange['value']): void {
    this.planOfertaFilterChange.emit({ key, value });
  }

  protected documentLabel(): string {
    return [this.detail?.tipoDocumento, this.detail?.numeroDocumentoTitularServicio].filter(Boolean).join(' · ') || 'Documento sin registrar';
  }

  protected currentTipification(): string {
    return this.display(
      this.detail?.tipificacionActual
        || this.tipificacionForm?.get('codigoTipificacion')?.value
        || this.latestVentaTipification()?.tipificacion,
      'Sin tipificar'
    );
  }

  protected currentSubtipification(): string {
    return this.display(
      this.detail?.subtipificacionActual
        || this.tipificacionForm?.get('codigoSubtipificacion')?.value
        || this.latestVentaTipification()?.subtipificacion,
      'Sin subtipificación'
    );
  }

  protected salesAdvisor(): string {
    return this.display(this.detail?.nombreAsesorMeritoPreventa, 'Sin registrar');
  }

  private latestVentaTipification(): EventoResponse | null {
    return this.eventos.find((event) =>
      event.accion === 'TIPIFICACION' && (!event.etapa || event.etapa === 'VENTA')
    ) ?? null;
  }

  protected relevantDate(): string {
    const type = String(this.detail?.tipoFechaRelevante ?? '').toUpperCase();
    const labels: Record<string, string> = {
      PROGRAMACION: 'Programación',
      RECHAZO: 'Rechazo',
      INSTALACION: 'Instalación',
      REGISTRO_CRM: 'Ingreso a venta',
      GRABACION: 'Grabación',
      TIPIFICACION: 'Tipificación',
      INGRESO: 'Ingreso',
      ULTIMA_GESTION: 'Última gestión'
    };
    const label = labels[type];
    let formatted = 'Sin registrar';
    if (this.detail?.fechaRelevanteAt) {
      formatted = this.formatRelevantDate(this.detail.fechaRelevanteAt, true);
    } else if (this.detail?.fechaRelevante) {
      const value = this.detail.horaRelevante
        ? `${this.detail.fechaRelevante}T${this.detail.horaRelevante}`
        : this.detail.fechaRelevante;
      formatted = this.formatRelevantDate(value, Boolean(this.detail.horaRelevante));
    }
    return formatted === 'Sin registrar' || !label ? formatted : `${formatted} · ${label}`;
  }

  private formatRelevantDate(value: string, withTime: boolean): string {
    const date = new Date(value.length === 10 ? `${value}T00:00:00` : value);
    if (Number.isNaN(date.getTime())) return value;
    const datePart = new Intl.DateTimeFormat('es-PE', {
      day: '2-digit', month: '2-digit', year: 'numeric'
    }).format(date);
    if (!withTime) return datePart;
    const timePart = new Intl.DateTimeFormat('es-PE', {
      hour: '2-digit', minute: '2-digit', hour12: false
    }).format(date);
    return `${datePart} ${timePart}`;
  }

  protected formatDate(value?: string | null, withTime = false): string {
    if (!value) return 'Sin registrar';
    const date = new Date(value.length === 10 ? `${value}T00:00:00` : value);
    if (Number.isNaN(date.getTime())) return value;
    return new Intl.DateTimeFormat('es-PE', {
      day: '2-digit', month: 'short', year: 'numeric',
      ...(withTime ? { hour: '2-digit', minute: '2-digit' } : {})
    }).format(date);
  }

  protected onSummaryCopy(event: ClipboardEvent): void {
    const selection = this.document.getSelection();
    if (!selection || !event.clipboardData) return;
    event.preventDefault();
    event.clipboardData.setData('text/plain', selection.toString());
  }

  protected money(value?: number | null): string {
    return new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN', minimumFractionDigits: 2 }).format(value ?? 0);
  }

  protected previewPlanPrice(): number {
    if (this.planEditing()) {
      return Number(this.selectedPlan()?.precio ?? 0);
    }
    return Number(this.detail?.precioPlan ?? this.selectedPlan()?.precio ?? 0);
  }

  protected previewAdditionalsPrice(): number {
    if (this.planEditing()) {
      return Number(this.additionalsTotal ?? 0);
    }
    return Number(this.detail?.precioAdicionales ?? this.additionalsTotal ?? 0);
  }

  protected previewTotal(): number {
    if (this.planEditing()) {
      return this.previewPlanPrice() + this.previewAdditionalsPrice();
    }
    return Number(this.detail?.precioFinal ?? (this.previewPlanPrice() + this.previewAdditionalsPrice()));
  }

  /** Al cambiar de plan, la opción de precio se vuelve a elegir (o queda en regular si el plan no tiene). */
  protected onPlanSelected(): void {
    this.ofertaForm.get('opcionPrecio')?.setValue(opcionPrecioParaPlanNuevo(this.selectedPlan()));
    this.planChange.emit();
  }

  protected opcionPrecioValue(): string {
    return String(this.ofertaForm.get('opcionPrecio')?.value ?? '');
  }

  protected setOpcionPrecio(value: string): void {
    const control = this.ofertaForm.get('opcionPrecio');
    if (!control) return;
    control.setValue(value);
    control.markAsDirty();
  }

  /** Precio con que quedó vendido el plan (valores congelados en el lead). */
  protected precioVendido(): string {
    return precioVendidoLabel(this.detail?.precioPlan, this.detail?.precioPromocionalSnapshot, this.detail?.mesesPromocionPrecioSnapshot);
  }

  protected selectedPlan(): Array<Partial<PlanResponse> & { id: number; nombre: string }> [number] | null {
    const formValue = this.ofertaForm.get('idPlan')?.value;
    const id = Number(this.planEditing() ? (formValue ?? 0) : (formValue ?? this.detail?.idPlan ?? 0));
    return this.planOptions.find((plan) => plan.id === id) ?? null;
  }

  protected selectedPromotion(): Array<Partial<PromocionComercialResponse> & { id: number; reglaComercial: string }> [number] | null {
    const formValue = this.ofertaForm.get('idPromocionInterna')?.value;
    const id = Number(this.planEditing() ? (formValue ?? 0) : (formValue ?? this.detail?.idPromocionInterna ?? 0));
    return this.promocionOptions.find((promotion) => promotion.id === id) ?? null;
  }

  protected internetSpeed(): string {
    const catalogPlan = this.selectedPlan();
    const internet = this.planEditing() ? null : this.detail?.plan?.internet;
    const speed = internet?.velocidad ?? catalogPlan?.internetVelocidad;
    const unit = internet?.unidad ?? catalogPlan?.internetUnidad ?? 'Mbps';
    return speed ? `${speed} ${unit}` : 'No incluido';
  }

  protected internetPromotion(): string {
    const catalogPlan = this.selectedPlan();
    const speed = (this.planEditing() ? catalogPlan?.velocidadPromocional : this.detail?.plan?.velocidadPromocional)
      ?? catalogPlan?.velocidadPromocional;
    const months = (this.planEditing() ? catalogPlan?.mesesPromocionVelocidad : this.detail?.plan?.mesesPromocionVelocidad)
      ?? catalogPlan?.mesesPromocionVelocidad;
    return speed ? `${speed} Mbps${months ? ` por ${months} meses` : ''}` : '';
  }

  protected televisionName(): string {
    const catalogPlan = this.selectedPlan();
    return this.display(
      (this.planEditing() ? catalogPlan?.televisionNombre : this.detail?.plan?.television?.nombre) ?? catalogPlan?.televisionNombre,
      'No incluida'
    );
  }

  protected televisionDetail(): string {
    const catalogPlan = this.selectedPlan();
    const channels = (this.planEditing() ? catalogPlan?.televisionCanales : this.detail?.plan?.television?.cantidadCanales)
      ?? catalogPlan?.televisionCanales;
    return channels ? `${channels} canales` : '';
  }

  protected phoneName(): string {
    const catalogPlan = this.selectedPlan();
    return this.display(
      (this.planEditing() ? catalogPlan?.telefonoDescripcion : this.detail?.plan?.telefono?.descripcion) ?? catalogPlan?.telefonoDescripcion,
      'No incluida'
    );
  }

  protected phoneDetail(): string {
    const catalogPlan = this.selectedPlan();
    const minutes = (this.planEditing() ? catalogPlan?.telefonoMinutos : this.detail?.plan?.telefono?.minutos)
      ?? catalogPlan?.telefonoMinutos;
    return minutes ? `${minutes} minutos` : '';
  }

  protected availableAdditionals(): AdicionalResponse[] {
    const selected = new Set(this.selectedAdditionals.map((item) => item.idAdicional));
    return this.adicionales.filter((item) => !selected.has(item.id));
  }

  protected includedAdditionals(): IncludedAdditional[] {
    return this.detail?.plan?.adicionalesIncluidos ?? [];
  }

  protected historyGroups(): HistoryGroup[] {
    const filter = this.historyFilter();
    const filtered = this.eventos.filter((event) => {
      if (filter === 'TODO') return true;
      if (filter === 'COMENTARIOS') return Boolean(event.comentario?.trim());
      return event.accion === filter;
    });
    const groups = new Map<string, EventoResponse[]>();
    for (const event of filtered) {
      const key = event.createdAt?.slice(0, 10) ?? 'sin-fecha';
      groups.set(key, [...(groups.get(key) ?? []), event]);
    }
    return [...groups.entries()].map(([key, events]) => ({
      key,
      label: key === 'sin-fecha' ? 'Sin fecha' : this.formatDate(key),
      events
    }));
  }

  protected historyTitle(event: EventoResponse): string {
    if (event.accion === 'TIPIFICACION') {
      return [event.tipificacion, event.subtipificacion].filter(Boolean).join(' · ') || 'Tipificación';
    }
    if (event.accion === 'ASIGNACION') return `Asignación a ${this.display(event.nombreAsesorAsignado, 'asesor')}`;
    return this.display(event.accion, 'Actividad').replaceAll('_', ' ');
  }

  /** DNI 8, RUC 11, CE 12 (misma regla que Preventa/GTR). */
  protected documentoMaxLength(): number {
    switch (this.datosForm.get('tipoDocumento')?.value) {
      case 'DNI':
        return 8;
      case 'RUC':
        return 11;
      default:
        return 12;
    }
  }

  protected setFormDigits(form: FormGroup, controlName: string, value: string, max: number): void {
    const control = form.get(controlName);
    if (!control) return;
    const normalized = value.replace(/\D/g, '').slice(0, max);
    if (control.value !== normalized) {
      control.setValue(normalized);
      control.markAsDirty();
    }
  }

  protected setPersonNameValue(control: AbstractControl | null, value: string, trimEnd = false): void {
    if (!control) return;
    const normalized = trimEnd ? normalizePersonNameFinal(value) : normalizePersonNameInput(value);
    if (control.value !== normalized) {
      control.setValue(normalized);
      control.markAsDirty();
    }
  }

  protected setNoDigitsValue(control: AbstractControl | null, value: string): void {
    if (!control) return;
    const normalized = removeDigits(value);
    if (control.value !== normalized) {
      control.setValue(normalized);
      control.markAsDirty();
    }
  }

  protected setEmailValue(control: AbstractControl | null, value: string): void {
    if (!control) return;
    const normalized = normalizeEmailInput(value);
    if (control.value !== normalized) {
      control.setValue(normalized);
      control.markAsDirty();
    }
  }

  protected setDigits(control: string, value: string, max: number): void {
    this.tipificacionForm.get(control)?.setValue(value.replace(/\D/g, '').slice(0, max));
    this.tipificacionForm.get(control)?.markAsDirty();
  }

  protected async pasteCoordinatesFromClipboard(): Promise<void> {
    this.coordinatePasteMessage.set(null);

    if (!navigator.clipboard?.readText) {
      this.coordinatePasteMessage.set('No pudimos acceder al portapapeles. Revisa el permiso e intenta nuevamente.');
      return;
    }

    let pasted: string;
    try {
      pasted = await navigator.clipboard.readText();
    } catch {
      this.coordinatePasteMessage.set('No pudimos acceder al portapapeles. Revisa el permiso e intenta nuevamente.');
      return;
    }

    const coordinates = this.extractCoordinatePair(pasted);
    if (!coordinates) {
      this.coordinatePasteMessage.set('Copia la latitud y longitud juntas e intenta nuevamente.');
      return;
    }

    this.direccionForm.get('latitud')?.setValue(coordinates.latitud);
    this.direccionForm.get('longitud')?.setValue(coordinates.longitud);
    this.direccionForm.get('latitud')?.markAsDirty();
    this.direccionForm.get('longitud')?.markAsDirty();
  }

  private extractCoordinatePair(value: string): { latitud: string; longitud: string } | null {
    const matches = value.match(/-?\d+(?:[.,]\d+)?/g);
    if (!matches || matches.length < 2) return null;

    const latitud = this.normalizeCoordinate(matches[0]);
    const longitud = this.normalizeCoordinate(matches[1]);
    const latitudNumber = Number(latitud);
    const longitudNumber = Number(longitud);
    if (
      !Number.isFinite(latitudNumber) || latitudNumber < -90 || latitudNumber > 90
      || !Number.isFinite(longitudNumber) || longitudNumber < -180 || longitudNumber > 180
    ) {
      return null;
    }
    return { latitud, longitud };
  }

  private normalizeCoordinate(value: string): string {
    const normalizedSeparator = value.replace(',', '.');
    const sign = normalizedSeparator.trimStart().startsWith('-') ? '-' : '';
    const unsigned = normalizedSeparator.replace(/-/g, '');
    const [integerPart = '', ...decimalParts] = unsigned.split('.');
    const integerDigits = integerPart.replace(/\D/g, '').slice(0, 3);
    const decimalDigits = decimalParts.join('').replace(/\D/g, '').slice(0, 40);
    if (!integerDigits && !decimalDigits) return sign;
    return this.stripTrailingCoordinateZeros(`${sign}${integerDigits}${decimalDigits ? `.${decimalDigits}` : ''}`);
  }

  private stripTrailingCoordinateZeros(value: string): string {
    if (!value.includes('.')) return value;
    return value.replace(/(\.\d*?)0+$/, '$1').replace(/\.$/, '');
  }

  protected onExpedienteSelectChange(event: Event): void {
    const select = event.target as HTMLSelectElement;
    const newValue = select.value;
    if (newValue === 'AUDIO_CONFORME') {
      select.value = this.estadoExpediente!;
      this.pendingExpedienteConfirm = true;
      return;
    }
    this.pendingExpedienteConfirm = false;
    this.estadoExpedienteChange.emit(newValue);
  }

  protected confirmExpediente(): void {
    this.pendingExpedienteConfirm = false;
    this.estadoExpedienteChange.emit('AUDIO_CONFORME');
  }

  protected cancelExpediente(): void {
    this.pendingExpedienteConfirm = false;
  }

  protected expedienteDisplayLabel(estado: string): string {
    const labels: Record<string, string> = {
      AUDIO_CONFORME: 'Audio conforme',
      AUDIO_OBSERVADO: 'Audio observado',
      SERVICIO_DESACTIVO: 'Servicio desactivo',
      SERVICIO_SUSPENDIDO: 'Servicio suspendido',
      EXPEDIENTE_PENDIENTE: 'Expediente pendiente',
      CLAWBACK: 'Clawback'
    };
    return labels[estado] ?? estado;
  }

  protected pickerDate(value: unknown): Date | null {
    if (value instanceof Date) return value;
    if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return null;
    const cached = this.pickerDateCache.get(value);
    if (cached !== undefined) return cached;
    const [year, month, day] = value.split('-').map(Number);
    const date = new Date(year, month - 1, day);
    const result = Number.isNaN(date.getTime()) ? null : date;
    this.pickerDateCache.set(value, result);
    return result;
  }

  protected setDateValue(form: FormGroup, control: string, value: Date | string | null): void {
    let normalized = '';
    if (value instanceof Date && !Number.isNaN(value.getTime())) {
      const year = value.getFullYear();
      const month = `${value.getMonth() + 1}`.padStart(2, '0');
      const day = `${value.getDate()}`.padStart(2, '0');
      normalized = `${year}-${month}-${day}`;
    } else if (typeof value === 'string') {
      normalized = value;
    }
    form.get(control)?.setValue(normalized);
    form.get(control)?.markAsDirty();
  }

  private restoreBodyScroll(): void {
    this.document.body.style.overflow = this.previousBodyOverflow;
    this.document.documentElement.style.overflow = this.previousRootOverflow;
  }
}
