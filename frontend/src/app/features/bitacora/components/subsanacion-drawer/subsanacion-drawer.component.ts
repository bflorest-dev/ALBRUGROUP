import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  input,
  output,
  signal
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormGroup, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize, firstValueFrom } from 'rxjs';
import { DireccionCatalogoService } from '../../../../core/services/direccion-catalogo.service';
import { EquiposNavService } from '../../../../core/services/equipos-nav.service';
import { DateFieldComponent } from '../../../../shared/components/date-field/date-field.component';
import { OrigenResponse } from '../../../../shared/models/common/origen.models';
import { CampoConfigItem, TipoDomicilioOption, UbigeoItem } from '../../../../shared/models/preventa/preventa.models';
import {
  SubsanacionImpacto,
  SubsanacionModo,
  SubsanacionOpciones,
  SubsanacionPlanOpcion,
  SubsanacionPreparacion,
  SubsanacionRequest,
  SubsanacionResponse,
  SubsanacionTipificacionOpcion
} from '../../models/subsanacion.models';
import { SubsanacionService } from '../../services/subsanacion.service';
import {
  coordenadaValidator,
  documentoValidator,
  extraerParCoordenadas,
  limpiarCoordenada,
  limpiarDocumento,
  limpiarNombrePersona,
  limpiarPrefijo,
  limpiarTelefonoPorPrefijo,
  limpiarTextoDireccion,
  limpiarUsermeta,
  prefijoValidator,
  soloDigitos,
  telefonoValidator
} from '../../utils/bitacora-input.rules';
import { PlanPrecioOpcionComponent } from '../../../../shared/components/plan-precio-opcion/plan-precio-opcion.component';
import { OPCION_PRECIO_REGULAR, opcionPrecioInicial, opcionPrecioParaPlanNuevo, opcionPrecioRequest, opcionesPrecioDe, precioVendidoLabel } from '../../../../shared/utils/plan-precio-opcion';

interface CambioVisible {
  label: string;
  antes: string;
  despues: string;
}

type ApiErrorBody = {
  message?: unknown;
  error?: unknown;
  detail?: unknown;
  details?: unknown;
  errors?: unknown;
};

const LABELS: Record<string, string> = {
  prefijo: 'Prefijo',
  usermeta: 'Usermeta',
  tipoDocumento: 'Tipo de documento',
  numeroDocumentoTitularServicio: 'N.º documento',
  nombreTitularServicio: 'Titular del servicio',
  celularRegistro: 'Celular de registro',
  correo: 'Correo',
  fechaNacimiento: 'Fecha de nacimiento',
  parentesco: 'Parentesco',
  ubigeoNacimiento: 'Ubicación de nacimiento',
  ubigeoDomicilio: 'Ubicación del domicilio',
  idTipoDomicilio: 'Tipo de domicilio',
  direccion: 'Dirección',
  referencia: 'Referencia',
  latitud: 'Latitud',
  longitud: 'Longitud',
  idEquipo: 'Equipo',
  idProveedor: 'Proveedor',
  idCampana: 'Campaña',
  idPlan: 'Plan',
  opcionPrecio: 'Precio ofrecido',
  idOrigen: 'Origen'
};

@Component({
  selector: 'app-subsanacion-drawer',
  standalone: true,
  imports: [FormsModule, ReactiveFormsModule, DateFieldComponent, PlanPrecioOpcionComponent],
  templateUrl: './subsanacion-drawer.component.html',
  styleUrl: './subsanacion-drawer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class SubsanacionDrawerComponent implements OnInit {
  readonly modo = input.required<SubsanacionModo>();
  readonly idLead = input<number | null>(null);
  readonly telefonoInicial = input('');
  readonly pasoInicial = input(0);
  readonly tema = input<'light' | 'dark'>('light');

  readonly cerrar = output<void>();
  readonly completada = output<SubsanacionResponse>();
  readonly cambiarAExistente = output<number>();
  readonly abrirExpediente = output<number>();

  private readonly fb = inject(FormBuilder);
  private readonly api = inject(SubsanacionService);
  private readonly direccionCatalogoService = inject(DireccionCatalogoService);
  private readonly equiposNav = inject(EquiposNavService);
  private readonly destroyRef = inject(DestroyRef);

  readonly equipos = this.equiposNav.activeTeams;
  readonly paso = signal(0);
  readonly cargando = signal(false);
  readonly cargandoOpciones = signal(false);
  readonly verificandoTelefono = signal(false);
  readonly enviando = signal(false);
  readonly error = signal<string | null>(null);
  readonly validacionDetalle = signal<string[]>([]);
  readonly confirmacionError = signal<string | null>(null);
  readonly confirmacionDetalle = signal<string[]>([]);
  readonly preparacion = signal<SubsanacionPreparacion | null>(null);
  readonly opciones = signal<SubsanacionOpciones | null>(null);
  readonly camposConfig = signal<CampoConfigItem[]>([]);
  readonly departamentos = signal<UbigeoItem[]>([]);
  readonly provinciasNacimiento = signal<UbigeoItem[]>([]);
  readonly distritosNacimiento = signal<UbigeoItem[]>([]);
  readonly provinciasDomicilio = signal<UbigeoItem[]>([]);
  readonly distritosDomicilio = signal<UbigeoItem[]>([]);
  readonly cargandoDepartamentos = signal(false);
  readonly cargandoUbigeoNacimiento = signal(false);
  readonly cargandoUbigeoDomicilio = signal(false);
  readonly errorUbigeoNacimiento = signal<string | null>(null);
  readonly errorUbigeoDomicilio = signal<string | null>(null);
  readonly duplicados = signal<SubsanacionImpacto[]>([]);
  readonly confirmacionAbierta = signal(false);
  readonly confirmarContacto = signal(false);
  readonly confirmarPostventa = signal(false);
  readonly resultado = signal<SubsanacionResponse | null>(null);
  private readonly formVersion = signal(0);
  private original: Record<string, string> = {};
  private requestId = this.nuevoRequestId();
  private nacimientoResolveSeq = 0;
  private domicilioResolveSeq = 0;
  private departamentosPromise: Promise<UbigeoItem[]> | null = null;

  readonly pasos = ['Identidad', 'Contexto', 'Expediente', 'Flujo ideal', 'Revisión'];
  readonly tiposDocumento = ['DNI', 'CE', 'RUC'];
  readonly parentescos = ['TITULAR', 'MADRE', 'PADRE', 'HERMANO_A', 'TIO_A', 'CONOCIDO'];
  readonly tiposDomicilio = signal<TipoDomicilioOption[]>([]);
  readonly tiposUrbanizacion = signal<string[]>([]);
  readonly tiposVia = ['AVENIDA', 'JIRON', 'CALLE', 'PASAJE', 'PROLONGACION'];
  readonly origenes = signal<OrigenResponse[]>([]);

  readonly fechaGestionMin = this.isoLocal(this.hoyMovidoMeses(-6));
  readonly fechaGestionMax = this.isoLocal(this.hoyMovidoDias(-1));
  readonly fechaInstalacionMax = this.isoLocal(new Date());

  readonly identidadForm = this.fb.group({
    prefijo: ['51'],
    lead: [''],
    usermeta: ['']
  });

  readonly fechasForm = this.fb.group({
    fechaGestion: ['', Validators.required],
    fechaInstalacion: ['', Validators.required]
  });

  readonly datosForm = this.fb.group({
    tipoDocumento: [''],
    numeroDocumentoTitularServicio: [''],
    ubigeoNacimiento: [''],
    idDepartamentoNacimiento: [null as number | null],
    idProvinciaNacimiento: [null as number | null],
    idDistritoNacimiento: [null as number | null],
    nombreTitularServicio: ['', Validators.required],
    celularRegistro: [''],
    celularReferencia: [''],
    celularGrabacion: [''],
    correo: ['', [Validators.required, Validators.email]],
    fechaNacimiento: ['', Validators.required],
    parentesco: ['', Validators.required],
    nombreMadre: [''],
    nombrePadre: [''],
    numeroDocumentoTitularCelularRegistro: [''],
    nombreTitularCelularRegistro: ['']
  });

  readonly direccionForm = this.fb.group({
    ubigeoDomicilio: ['', Validators.required],
    idDepartamentoDomicilio: [null as number | null, Validators.required],
    idProvinciaDomicilio: [null as number | null, Validators.required],
    idDistritoDomicilio: [null as number | null, Validators.required],
    idTipoDomicilio: [null as number | null, Validators.required],
    tipoUrbanizacion: [''],
    tipoVia: [''],
    via: [''],
    direccion: ['', Validators.required],
    referencia: ['', Validators.required],
    latitud: [''],
    longitud: [''],
    urbanizacion: [''],
    numero: [''],
    manzana: [''],
    lote: [''],
    nombreEdificio: [''],
    nombreCondominio: [''],
    plano: [''],
    piso: [''],
    interior: ['']
  });

  readonly comercialForm = this.fb.group({
    idEquipo: [null as number | null, Validators.required],
    idProveedor: [null as number | null, Validators.required],
    idCampana: [null as number | null, Validators.required],
    idPlan: [null as number | null, Validators.required],
    /** '' | 'REGULAR' | id de opción; obligatorio solo si el plan tiene opciones (rework 69). */
    opcionPrecio: [''],
    idOrigen: [null as number | null, Validators.required],
    preventa: ['', Validators.required],
    venta: ['', Validators.required],
    sec: [''],
    sot: [''],
    customerId: ['']
  });

  readonly motivoControl = this.fb.control('', [Validators.required, Validators.maxLength(1000)]);

  readonly proveedorSeleccionado = computed(() => {
    this.formVersion();
    const id = this.comercialForm.controls.idProveedor.value;
    return this.opciones()?.proveedores.find((item) => item.id === id) ?? null;
  });

  readonly ventaSeleccionada = computed(() => {
    this.formVersion();
    return this.buscarMatriz(this.opciones()?.venta ?? [], this.comercialForm.controls.venta.value ?? '');
  });

  readonly requiereCustomerId = computed(() =>
    this.ventaSeleccionada()?.comportamientos.includes('REQUIERE_CUSTOMER_ID') ?? false
  );

  readonly requiereSecSot = computed(() =>
    (this.ventaSeleccionada()?.comportamientos.includes('REQUIERE_SEC_SOT') ?? false) &&
    (this.proveedorSeleccionado()?.requiereSecSotVenta ?? false)
  );

  readonly impactoPostventa = computed(() => {
    const i = this.preparacion()?.impacto;
    return i
      ? i.calendariosPostventa + i.periodosPostventa + i.pagosPostventa + i.encuestasPostventa +
          i.entregasCredenciales + i.dispositivosEntregados
      : 0;
  });

  readonly cambios = computed<CambioVisible[]>(() => {
    this.formVersion();
    if (this.modo() !== 'EXISTENTE') return [];
    const actual = this.valoresComparables();
    return Object.keys(LABELS)
      .filter((key) => (this.original[key] ?? '') !== (actual[key] ?? ''))
      .map((key) => ({
        label: LABELS[key],
        antes: this.mostrarCambio(key, this.original[key]),
        despues: this.mostrarCambio(key, actual[key])
      }));
  });

  readonly identidadModificada = computed(() => {
    this.formVersion();
    return this.identidadCambio();
  });

  readonly puedeConfirmar = computed(() => {
    const prep = this.preparacion();
    const contactoOk = !prep?.impacto.requiereConfirmacionContacto || !this.identidadCambio() || this.confirmarContacto();
    const postventaOk = !prep?.impacto.requiereConfirmacionPostventa || this.confirmarPostventa();
    return contactoOk && postventaOk && this.motivoControl.valid && !this.enviando();
  });

  ngOnInit(): void {
    this.paso.set(Math.max(0, Math.min(this.pasos.length - 1, this.pasoInicial())));
    this.equiposNav.ensureLoaded();
    void this.cargarDepartamentos().catch(() => {
      const mensaje = 'No se pudo cargar el catálogo de ubicaciones. Cierra el flujo e inténtalo nuevamente.';
      this.errorUbigeoNacimiento.set(mensaje);
      this.errorUbigeoDomicilio.set(mensaje);
    });
    this.configurarValidadores();
    this.configurarNormalizadores();
    this.observarFormularios();
    if (this.modo() === 'EXISTENTE') {
      const id = this.idLead();
      if (!id) {
        this.error.set('No se recibió el lead que se desea subsanar.');
        return;
      }
      // El catálogo de orígenes debe estar cargado antes del prefill: el detalle del lead trae el
      // código del origen y aquí se resuelve al id que espera el formulario.
      void this.cargarOrigenes().finally(() => this.cargarPreparacion(id));
    } else {
      void this.cargarOrigenes();
      const telefono = this.telefonoInicial().replace(/\D/g, '');
      if (telefono.length >= 6) this.identidadForm.controls.lead.setValue(telefono);
      this.original = this.valoresComparables();
    }
  }

  private async cargarOrigenes(): Promise<void> {
    try {
      this.origenes.set(await firstValueFrom(this.api.listarOrigenes()));
    } catch {
      this.origenes.set([]);
    }
  }

  private idOrigenPorCodigo(codigo?: string | null): number | null {
    if (!codigo) return null;
    return this.origenes().find((item) => item.codigo === codigo)?.id ?? null;
  }

  // El diff de "Revisión" compara valores crudos del formulario; para el origen se guarda el id, así
  // que aquí se traduce al nombre legible del catálogo.
  private mostrarCambio(key: string, value?: string): string {
    if (key === 'idOrigen' && value) {
      const id = Number(value);
      return this.origenes().find((item) => item.id === id)?.nombre ?? value;
    }
    return value || '—';
  }

  cambiarEquipo(): void {
    this.comercialForm.patchValue({ idProveedor: null, idCampana: null, idPlan: null, preventa: '', venta: '' });
    this.opciones.set(null);
    this.camposConfig.set([]);
    this.cargarOpciones();
  }

  cambiarProveedor(): void {
    this.comercialForm.patchValue({ idCampana: null, idPlan: null });
    const proveedor = this.comercialForm.controls.idProveedor.value;
    if (proveedor) this.cargarCampos(proveedor);
    this.refreshDireccionCatalogos(proveedor);
    this.cargarOpciones();
  }

  cambiarFechaGestion(): void {
    this.validarFechasCliente();
    if (this.comercialForm.controls.idEquipo.value) this.cargarOpciones(true);
  }

  cambiarFechaInstalacion(): void {
    this.validarFechasCliente();
  }

  async cambiarDepartamentoNacimiento(): Promise<void> {
    this.nacimientoResolveSeq++;
    this.cargandoUbigeoNacimiento.set(false);
    const idDepartamento = this.datosForm.controls.idDepartamentoNacimiento.value;
    this.errorUbigeoNacimiento.set(null);
    this.datosForm.patchValue({
      idProvinciaNacimiento: null,
      idDistritoNacimiento: null,
      ubigeoNacimiento: ''
    });
    this.provinciasNacimiento.set([]);
    this.distritosNacimiento.set([]);
    if (idDepartamento) await this.cargarProvincias(idDepartamento, 'nacimiento');
  }

  async cambiarProvinciaNacimiento(): Promise<void> {
    this.nacimientoResolveSeq++;
    this.cargandoUbigeoNacimiento.set(false);
    const idProvincia = this.datosForm.controls.idProvinciaNacimiento.value;
    this.errorUbigeoNacimiento.set(null);
    this.datosForm.patchValue({ idDistritoNacimiento: null, ubigeoNacimiento: '' });
    this.distritosNacimiento.set([]);
    if (idProvincia) await this.cargarDistritos(idProvincia, 'nacimiento');
  }

  cambiarDistritoNacimiento(): void {
    this.nacimientoResolveSeq++;
    this.cargandoUbigeoNacimiento.set(false);
    const idDistrito = this.datosForm.controls.idDistritoNacimiento.value;
    const distrito = this.distritosNacimiento().find((item) => item.id === idDistrito);
    this.datosForm.controls.ubigeoNacimiento.setValue(distrito?.codigo ?? '');
    this.errorUbigeoNacimiento.set(distrito?.codigo ? null : 'Selecciona un distrito válido.');
  }

  async cambiarDepartamentoDomicilio(): Promise<void> {
    this.domicilioResolveSeq++;
    this.cargandoUbigeoDomicilio.set(false);
    const idDepartamento = this.direccionForm.controls.idDepartamentoDomicilio.value;
    this.errorUbigeoDomicilio.set(null);
    this.direccionForm.patchValue({
      idProvinciaDomicilio: null,
      idDistritoDomicilio: null,
      ubigeoDomicilio: ''
    });
    this.provinciasDomicilio.set([]);
    this.distritosDomicilio.set([]);
    if (idDepartamento) await this.cargarProvincias(idDepartamento, 'domicilio');
  }

  async cambiarProvinciaDomicilio(): Promise<void> {
    this.domicilioResolveSeq++;
    this.cargandoUbigeoDomicilio.set(false);
    const idProvincia = this.direccionForm.controls.idProvinciaDomicilio.value;
    this.errorUbigeoDomicilio.set(null);
    this.direccionForm.patchValue({ idDistritoDomicilio: null, ubigeoDomicilio: '' });
    this.distritosDomicilio.set([]);
    if (idProvincia) await this.cargarDistritos(idProvincia, 'domicilio');
  }

  cambiarDistritoDomicilio(): void {
    this.domicilioResolveSeq++;
    this.cargandoUbigeoDomicilio.set(false);
    const idDistrito = this.direccionForm.controls.idDistritoDomicilio.value;
    const distrito = this.distritosDomicilio().find((item) => item.id === idDistrito);
    this.direccionForm.controls.ubigeoDomicilio.setValue(distrito?.codigo ?? '');
    this.errorUbigeoDomicilio.set(distrito?.codigo ? null : 'Selecciona un distrito válido.');
  }

  pegarCoordenadas(event: ClipboardEvent, origen: 'latitud' | 'longitud'): void {
    const par = extraerParCoordenadas(event.clipboardData?.getData('text') ?? '');
    if (!par) return;
    event.preventDefault();
    this.direccionForm.patchValue({ latitud: par[0], longitud: par[1] });
    this.direccionForm.controls[origen].markAsDirty();
    this.direccionForm.controls.latitud.updateValueAndValidity({ emitEvent: false });
    this.direccionForm.controls.longitud.updateValueAndValidity({ emitEvent: false });
    this.formVersion.update((value) => value + 1);
  }

  avanzar(): void {
    this.error.set(null);
    this.validacionDetalle.set([]);
    if (!this.validarPasoActual()) return;
    if (this.paso() === 0 && this.modo() === 'NUEVO') {
      this.verificarDuplicado(true);
      return;
    }
    this.paso.update((value) => Math.min(4, value + 1));
  }

  retroceder(): void {
    this.error.set(null);
    this.validacionDetalle.set([]);
    this.paso.update((value) => Math.max(0, value - 1));
  }

  irPaso(indice: number): void {
    if (indice < this.paso()) this.paso.set(indice);
  }

  verificarDuplicado(avanzar = false): void {
    if (this.modo() !== 'NUEVO' || this.identidadForm.invalid) return;
    const raw = this.identidadForm.getRawValue();
    this.verificandoTelefono.set(true);
    this.api.buscarLeads(raw.lead ?? '')
      .pipe(finalize(() => this.verificandoTelefono.set(false)))
      .subscribe({
        next: (leads) => {
          const prefijoActual = limpiarPrefijo(raw.prefijo);
          const encontrados = leads.filter((item) => item.lead === raw.lead && limpiarPrefijo(item.prefijo) === prefijoActual);
          this.duplicados.set(encontrados);
          if (!encontrados.length && avanzar) this.paso.set(1);
        },
        error: () => this.error.set('No se pudo verificar el teléfono. Inténtalo nuevamente.')
      });
  }

  usarLeadExistente(idLead: number): void {
    this.cambiarAExistente.emit(idLead);
  }

  cambiarTipificacionVenta(): void {
    this.actualizarValidadoresVenta();
  }

  /** Cambio de plan desde el selector: el precio ofrecido se vuelve a elegir. */
  cambiarPlan(): void {
    this.comercialForm.controls.opcionPrecio.setValue(opcionPrecioParaPlanNuevo(this.planSubsanacion()));
    this.comercialForm.controls.opcionPrecio.markAsUntouched();
    this.validarPlanSeleccionado();
  }

  planSubsanacion(): SubsanacionPlanOpcion | null {
    const id = this.comercialForm.controls.idPlan.value;
    return id ? this.opciones()?.planes.find((item) => item.id === id) ?? null : null;
  }

  /** Texto del precio que quedará vendido, para la revisión. */
  precioOfrecidoLabel(): string | null {
    const plan = this.planSubsanacion();
    const valor = this.comercialForm.controls.opcionPrecio.value;
    if (!plan || !valor) return null;
    if (valor === OPCION_PRECIO_REGULAR) return precioVendidoLabel(plan.precio, null, null);
    const opcion = opcionesPrecioDe(plan).find((item) => String(item.id) === valor);
    return opcion ? precioVendidoLabel(plan.precio, opcion.precio, opcion.meses) : null;
  }

  setOpcionPrecio(value: string): void {
    this.comercialForm.controls.opcionPrecio.setValue(value);
    this.comercialForm.controls.opcionPrecio.markAsTouched();
  }

  private sincronizarValidadorOpcionPrecio(): void {
    const control = this.comercialForm.controls.opcionPrecio;
    control.setValidators(opcionesPrecioDe(this.planSubsanacion()).length ? Validators.required : null);
    control.updateValueAndValidity({ emitEvent: false });
  }

  validarPlanSeleccionado(): void {
    this.sincronizarValidadorOpcionPrecio();
    const control = this.comercialForm.controls.idPlan;
    control.updateValueAndValidity({ emitEvent: false });
    const plan = this.opciones()?.planes.find((item) => item.id === control.value);
    if (plan && !plan.compatibleHistoricamente) {
      control.setErrors({ ...(control.errors ?? {}), vigenciaHistorica: true });
    }
  }

  abrirConfirmacion(): void {
    if (!this.validarTodo()) return;
    this.confirmacionError.set(null);
    this.confirmacionDetalle.set([]);
    this.confirmacionAbierta.set(true);
  }

  cerrarConfirmacion(): void {
    if (!this.enviando()) this.confirmacionAbierta.set(false);
  }

  ejecutar(): void {
    if (!this.puedeConfirmar()) return;
    const request = this.construirRequest();
    if (!request) return;
    this.enviando.set(true);
    this.error.set(null);
    this.validacionDetalle.set([]);
    this.confirmacionError.set(null);
    this.confirmacionDetalle.set([]);
    this.api.ejecutar(request)
      .pipe(finalize(() => this.enviando.set(false)))
      .subscribe({
        next: (resultado) => {
          this.confirmacionAbierta.set(false);
          this.resultado.set(resultado);
          this.completada.emit(resultado);
        },
        error: (error: HttpErrorResponse) => {
          const apiError = this.extraerErrorApi(error);
          this.confirmacionError.set(apiError.message);
          this.confirmacionDetalle.set(apiError.details);
          this.error.set(apiError.message);
          this.validacionDetalle.set(apiError.details);
        }
      });
  }

  cerrarDrawer(): void {
    if (this.enviando()) return;
    if (this.tieneProcesoEnCurso() && !window.confirm('Hay una subsanación en curso. Si sales ahora, se perderán los datos cargados en este flujo. ¿Deseas salir?')) {
      return;
    }
    this.cerrar.emit();
  }

  abrirLeadResultado(): void {
    const result = this.resultado();
    if (result) this.abrirExpediente.emit(result.idLead);
  }

  matrizKey(item: SubsanacionTipificacionOpcion): string {
    return `${item.codigoTipificacion}::${item.codigoSubtipificacion}`;
  }

  opcionMatriz(item: SubsanacionTipificacionOpcion): string {
    const estado = item.tipificacionActiva && item.subtipificacionActiva ? '' : ' · histórica';
    return `${item.descripcionTipificacion || item.codigoTipificacion} — ${item.descripcionSubtipificacion || item.codigoSubtipificacion}${estado}`;
  }

  nombreEquipo(id?: number | null): string {
    return this.equipos().find((item) => item.id === id)?.nombre ?? (id ? `Equipo #${id}` : '—');
  }

  nombreProveedor(id?: number | null): string {
    return this.opciones()?.proveedores.find((item) => item.id === id)?.nombre ?? '—';
  }

  nombreCampana(id?: number | null): string {
    return this.opciones()?.campanas.find((item) => item.id === id)?.nombre ?? '—';
  }

  nombrePlan(id?: number | null): string {
    return this.opciones()?.planes.find((item) => item.id === id)?.nombre ?? '—';
  }

  private cargarPreparacion(idLead: number): void {
    this.cargando.set(true);
    this.api.preparar(idLead)
      .pipe(finalize(() => this.cargando.set(false)))
      .subscribe({
        next: (prep) => {
          this.preparacion.set(prep);
          this.patchPreparacion(prep);
          void this.resolverUbigeoGuardado(prep.detalle.ubigeoNacimiento ?? null, 'nacimiento');
          void this.resolverUbigeoGuardado(prep.detalle.ubigeoDomicilio ?? null, 'domicilio');
          this.original = this.valoresComparables();
          if (prep.idProveedor) this.cargarCampos(prep.idProveedor);
          this.cargarOpciones(true);
        },
        error: (error: HttpErrorResponse) => this.error.set(this.mensajeError(error))
      });
  }

  private patchPreparacion(prep: SubsanacionPreparacion): void {
    const d = prep.detalle;
    this.identidadForm.reset({ prefijo: limpiarPrefijo(d.prefijo ?? '51'), lead: d.lead ?? '', usermeta: d.usermeta ?? '' }, { emitEvent: false });
    this.identidadForm.controls.lead.disable({ emitEvent: false });
    this.datosForm.reset({
      tipoDocumento: d.tipoDocumento ?? '', numeroDocumentoTitularServicio: d.numeroDocumentoTitularServicio ?? '',
      ubigeoNacimiento: d.ubigeoNacimiento ?? '', idDepartamentoNacimiento: null, idProvinciaNacimiento: null,
      idDistritoNacimiento: null, nombreTitularServicio: d.nombreTitular ?? '',
      celularRegistro: d.celularRegistro ?? '', celularReferencia: d.celularReferencia ?? '', celularGrabacion: d.celularGrabacion ?? '', correo: d.correo ?? '',
      fechaNacimiento: d.fechaNacimiento ?? '', parentesco: d.parentesco ?? '', nombreMadre: d.nombreMadre ?? '',
      nombrePadre: d.nombrePadre ?? '', numeroDocumentoTitularCelularRegistro: d.numeroDocumentoTitularCelularRegistro ?? '',
      nombreTitularCelularRegistro: d.nombreTitularCelularRegistro ?? ''
    }, { emitEvent: false });
    this.direccionForm.reset({
      ubigeoDomicilio: d.ubigeoDomicilio ?? '', idDepartamentoDomicilio: null, idProvinciaDomicilio: null,
      idDistritoDomicilio: null, idTipoDomicilio: d.idTipoDomicilio ?? null, tipoUrbanizacion: d.tipoUrbanizacion ?? '', tipoVia: d.tipoVia ?? '',
      via: d.via ?? '', direccion: d.direccion ?? '', referencia: d.referencia ?? '', latitud: d.latitud ?? '',
      longitud: d.longitud ?? '', urbanizacion: d.urbanizacion ?? '', numero: d.numero ?? '', manzana: d.manzana ?? '',
      lote: d.lote ?? '', nombreEdificio: d.nombreEdificio ?? '', nombreCondominio: d.nombreCondominio ?? '',
      plano: d.plano ?? '', piso: d.piso ?? '', interior: d.interior ?? ''
    }, { emitEvent: false });
    const gestion = prep.impacto.createdAt?.slice(0, 10) ?? '';
    this.fechasForm.reset({ fechaGestion: gestion, fechaInstalacion: prep.fechaInstalacionActual ?? gestion }, { emitEvent: false });
    this.comercialForm.reset({
      idEquipo: prep.idEquipo ?? null, idProveedor: prep.idProveedor ?? null, idCampana: prep.idCampana ?? null,
      idPlan: prep.idPlan ?? null, opcionPrecio: opcionPrecioInicial(prep.idPlan, d.idPlanPrecioPromocional),
      idOrigen: this.idOrigenPorCodigo(d.origen), preventa: '', venta: '', sec: d.sec ?? '', sot: d.sot ?? '',
      customerId: d.customerId ?? ''
    }, { emitEvent: false });
    this.formVersion.update((value) => value + 1);
    this.validarFechasCliente();
    this.refreshDireccionCatalogos(prep.idProveedor ?? null);
  }

  private cargarOpciones(preservar = false): void {
    const equipo = this.comercialForm.controls.idEquipo.value;
    if (!equipo) return;
    const proveedor = this.comercialForm.controls.idProveedor.value;
    const fecha = this.fechasForm.controls.fechaGestion.value;
    const current = this.comercialForm.getRawValue();
    this.cargandoOpciones.set(true);
    this.api.opciones(equipo, proveedor, fecha)
      .pipe(finalize(() => this.cargandoOpciones.set(false)))
      .subscribe({
        next: (opciones) => {
          this.opciones.set(opciones);
          if (preservar) {
            this.comercialForm.patchValue({
              idProveedor: current.idProveedor, idCampana: current.idCampana, idPlan: current.idPlan,
              opcionPrecio: current.opcionPrecio
            }, { emitEvent: false });
            this.sincronizarValidadorOpcionPrecio();
          }
          this.autoseleccionarMatrices(opciones);
          this.actualizarValidadoresVenta();
          this.validarPlanSeleccionado();
          this.formVersion.update((value) => value + 1);
        },
        error: (error: HttpErrorResponse) => this.error.set(this.mensajeError(error))
      });
  }

  private autoseleccionarMatrices(opciones: SubsanacionOpciones): void {
    const patch: Record<string, string> = {};
    if (!this.comercialForm.controls.preventa.value && opciones.preventa.length === 1) {
      patch['preventa'] = this.matrizKey(opciones.preventa[0]);
    }
    if (!this.comercialForm.controls.venta.value && opciones.venta.length === 1) {
      patch['venta'] = this.matrizKey(opciones.venta[0]);
    }
    if (Object.keys(patch).length) this.comercialForm.patchValue(patch, { emitEvent: false });
  }

  private cargarCampos(idProveedor: number): void {
    this.api.camposCaptura(idProveedor).subscribe({
      next: (campos) => {
        this.camposConfig.set(campos);
        this.aplicarValidadoresConfigurables(campos);
      },
      error: () => this.camposConfig.set([])
    });
  }

  private cargarDepartamentos(): Promise<UbigeoItem[]> {
    if (this.departamentos().length) return Promise.resolve(this.departamentos());
    if (this.departamentosPromise) return this.departamentosPromise;
    this.cargandoDepartamentos.set(true);
    this.departamentosPromise = firstValueFrom(this.api.listarDepartamentos())
      .then((items) => {
        this.departamentos.set(items);
        return items;
      })
      .finally(() => {
        this.cargandoDepartamentos.set(false);
        this.departamentosPromise = null;
      });
    return this.departamentosPromise;
  }

  private async cargarProvincias(idDepartamento: number, tipo: 'nacimiento' | 'domicilio'): Promise<UbigeoItem[]> {
    const loading = tipo === 'nacimiento' ? this.cargandoUbigeoNacimiento : this.cargandoUbigeoDomicilio;
    const error = tipo === 'nacimiento' ? this.errorUbigeoNacimiento : this.errorUbigeoDomicilio;
    loading.set(true);
    try {
      const items = await firstValueFrom(this.api.listarProvincias(idDepartamento));
      if (tipo === 'nacimiento') this.provinciasNacimiento.set(items);
      else this.provinciasDomicilio.set(items);
      return items;
    } catch {
      error.set('No se pudieron cargar las provincias. Vuelve a elegir el departamento.');
      return [];
    } finally {
      loading.set(false);
    }
  }

  private async cargarDistritos(idProvincia: number, tipo: 'nacimiento' | 'domicilio'): Promise<UbigeoItem[]> {
    const loading = tipo === 'nacimiento' ? this.cargandoUbigeoNacimiento : this.cargandoUbigeoDomicilio;
    const error = tipo === 'nacimiento' ? this.errorUbigeoNacimiento : this.errorUbigeoDomicilio;
    loading.set(true);
    try {
      const items = await firstValueFrom(this.api.listarDistritos(idProvincia));
      if (tipo === 'nacimiento') this.distritosNacimiento.set(items);
      else this.distritosDomicilio.set(items);
      return items;
    } catch {
      error.set('No se pudieron cargar los distritos. Vuelve a elegir la provincia.');
      return [];
    } finally {
      loading.set(false);
    }
  }

  private async resolverUbigeoGuardado(codigoOriginal: string | null, tipo: 'nacimiento' | 'domicilio'): Promise<void> {
    const codigo = codigoOriginal?.replace(/\D/g, '') ?? '';
    if (!codigo) return;
    const sequence = tipo === 'nacimiento' ? ++this.nacimientoResolveSeq : ++this.domicilioResolveSeq;
    const loading = tipo === 'nacimiento' ? this.cargandoUbigeoNacimiento : this.cargandoUbigeoDomicilio;
    const error = tipo === 'nacimiento' ? this.errorUbigeoNacimiento : this.errorUbigeoDomicilio;
    loading.set(true);
    error.set(null);
    try {
      if (codigo.length !== 6) throw new Error('UBIGEO_INVALIDO');
      const departamentos = await this.cargarDepartamentos();
      if (!this.esResolucionActual(tipo, sequence)) return;
      const departamento = departamentos.find((item) => item.codigo === codigo.slice(0, 2));
      if (!departamento) throw new Error('DEPARTAMENTO_NO_ENCONTRADO');
      const provincias = await firstValueFrom(this.api.listarProvincias(departamento.id));
      if (!this.esResolucionActual(tipo, sequence)) return;
      const provincia = provincias.find((item) => item.codigo === codigo.slice(0, 4));
      if (!provincia) throw new Error('PROVINCIA_NO_ENCONTRADA');
      const distritos = await firstValueFrom(this.api.listarDistritos(provincia.id));
      if (!this.esResolucionActual(tipo, sequence)) return;
      const distrito = distritos.find((item) => item.codigo === codigo);
      if (!distrito) throw new Error('DISTRITO_NO_ENCONTRADO');

      if (tipo === 'nacimiento') {
        this.provinciasNacimiento.set(provincias);
        this.distritosNacimiento.set(distritos);
        this.datosForm.patchValue({
          idDepartamentoNacimiento: departamento.id,
          idProvinciaNacimiento: provincia.id,
          idDistritoNacimiento: distrito.id,
          ubigeoNacimiento: codigo
        }, { emitEvent: false });
      } else {
        this.provinciasDomicilio.set(provincias);
        this.distritosDomicilio.set(distritos);
        this.direccionForm.patchValue({
          idDepartamentoDomicilio: departamento.id,
          idProvinciaDomicilio: provincia.id,
          idDistritoDomicilio: distrito.id,
          ubigeoDomicilio: codigo
        }, { emitEvent: false });
      }
      this.formVersion.update((value) => value + 1);
    } catch {
      error.set('No se pudo reconocer la ubicación guardada. Selecciónala nuevamente.');
      if (tipo === 'domicilio') this.direccionForm.controls.ubigeoDomicilio.setErrors({ ubigeoNoReconocido: true });
      else this.datosForm.controls.ubigeoNacimiento.setErrors({ ubigeoNoReconocido: true });
    } finally {
      if (this.esResolucionActual(tipo, sequence)) loading.set(false);
    }
  }

  private esResolucionActual(tipo: 'nacimiento' | 'domicilio', sequence: number): boolean {
    return tipo === 'nacimiento' ? sequence === this.nacimientoResolveSeq : sequence === this.domicilioResolveSeq;
  }

  private aplicarValidadoresConfigurables(campos: CampoConfigItem[]): void {
    const mapa: Record<string, string> = {
      NOMBRE_MADRE: 'nombreMadre', NOMBRE_PADRE: 'nombrePadre',
      DOC_TITULAR_CELULAR: 'numeroDocumentoTitularCelularRegistro',
      NOMBRE_TITULAR_CELULAR: 'nombreTitularCelularRegistro', PLANO: 'plano'
    };
    const baseValidators: Record<string, ReturnType<typeof Validators.pattern>[]> = {
      nombreMadre: [Validators.pattern(/^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ' -]*$/)],
      nombrePadre: [Validators.pattern(/^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ' -]*$/)],
      numeroDocumentoTitularCelularRegistro: [Validators.pattern(/^\d*$/)],
      nombreTitularCelularRegistro: [Validators.pattern(/^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ' -]*$/)]
    };
    for (const campo of campos) {
      const nombre = mapa[campo.campo];
      if (!nombre) continue;
      const control = this.datosForm.get(nombre) ?? this.direccionForm.get(nombre);
      if (!control) continue;
      control.setValidators([...(campo.requerido ? [Validators.required] : []), ...(baseValidators[nombre] ?? [])]);
      control.updateValueAndValidity({ emitEvent: false });
    }
  }

  private configurarValidadores(): void {
    this.identidadForm.controls.prefijo.setValidators([Validators.required, prefijoValidator()]);
    this.identidadForm.controls.lead.setValidators([Validators.required, telefonoValidator(() => this.identidadForm.controls.prefijo.value)]);
    this.datosForm.controls.tipoDocumento.setValidators([Validators.required]);
    this.datosForm.controls.numeroDocumentoTitularServicio.setValidators([
      Validators.required,
      documentoValidator(() => this.datosForm.controls.tipoDocumento.value)
    ]);
    this.datosForm.controls.nombreTitularServicio.setValidators([Validators.required, Validators.pattern(/^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ' -]*$/)]);
    this.datosForm.controls.celularRegistro.setValidators([Validators.required, telefonoValidator(() => this.identidadForm.controls.prefijo.value)]);
    this.datosForm.controls.celularReferencia.setValidators([telefonoValidator(() => this.identidadForm.controls.prefijo.value)]);
    this.datosForm.controls.celularGrabacion.setValidators([telefonoValidator(() => this.identidadForm.controls.prefijo.value)]);
    this.datosForm.controls.correo.setValidators([Validators.required, Validators.email]);
    this.datosForm.controls.fechaNacimiento.setValidators([Validators.required]);
    this.datosForm.controls.parentesco.setValidators([Validators.required]);
    this.datosForm.controls.numeroDocumentoTitularCelularRegistro.setValidators([Validators.pattern(/^\d*$/)]);
    this.datosForm.controls.nombreTitularCelularRegistro.setValidators([Validators.pattern(/^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ' -]*$/)]);
    this.datosForm.controls.nombreMadre.setValidators([Validators.pattern(/^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ' -]*$/)]);
    this.datosForm.controls.nombrePadre.setValidators([Validators.pattern(/^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ' -]*$/)]);
    this.direccionForm.controls.ubigeoDomicilio.setValidators([Validators.required]);
    this.direccionForm.controls.idDepartamentoDomicilio.setValidators([Validators.required]);
    this.direccionForm.controls.idProvinciaDomicilio.setValidators([Validators.required]);
    this.direccionForm.controls.idDistritoDomicilio.setValidators([Validators.required]);
    this.direccionForm.controls.idTipoDomicilio.setValidators([Validators.required]);
    this.direccionForm.controls.direccion.setValidators([Validators.required]);
    this.direccionForm.controls.referencia.setValidators([Validators.required]);
    this.direccionForm.controls.latitud.setValidators([coordenadaValidator('latitud')]);
    this.direccionForm.controls.longitud.setValidators([coordenadaValidator('longitud')]);
  }

  private actualizarValidadoresVenta(): void {
    const requiereSecSot = this.requiereSecSot();
    const requiereCustomerId = this.requiereCustomerId();
    const secValidators = requiereSecSot && !requiereCustomerId
      ? [Validators.required, Validators.pattern(/^\d{9}$/)]
      : [];
    const sotValidators = requiereSecSot
      ? [Validators.required, Validators.pattern(/^\d{8}$/)]
      : [];
    const customerValidators = requiereCustomerId ? [Validators.required, Validators.pattern(/^\d{1,8}$/)] : [];
    this.comercialForm.controls.sec.setValidators(secValidators);
    this.comercialForm.controls.sot.setValidators(sotValidators);
    this.comercialForm.controls.customerId.setValidators(customerValidators);
    this.comercialForm.controls.sec.updateValueAndValidity({ emitEvent: false });
    this.comercialForm.controls.sot.updateValueAndValidity({ emitEvent: false });
    this.comercialForm.controls.customerId.updateValueAndValidity({ emitEvent: false });
  }

  private configurarNormalizadores(): void {
    this.normalizarControl(this.identidadForm, 'prefijo', limpiarPrefijo, () => this.normalizarTelefonosPorPrefijo());
    this.normalizarControl(this.identidadForm, 'lead', (value) => this.limpiarTelefonoActual(value));
    this.normalizarControl(this.identidadForm, 'usermeta', limpiarUsermeta);
    this.datosForm.controls.tipoDocumento.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.datosForm.controls.numeroDocumentoTitularServicio.updateValueAndValidity({ emitEvent: false }));
    this.normalizarControl(this.datosForm, 'numeroDocumentoTitularServicio', limpiarDocumento);
    for (const campo of ['celularRegistro', 'celularReferencia', 'celularGrabacion'] as const) {
      this.normalizarControl(this.datosForm, campo, (value) => this.limpiarTelefonoActual(value));
    }
    this.normalizarControl(this.datosForm, 'numeroDocumentoTitularCelularRegistro', (value) => soloDigitos(value, 12));
    for (const campo of ['nombreTitularServicio', 'nombreTitularCelularRegistro', 'nombreMadre', 'nombrePadre'] as const) {
      this.normalizarControl(this.datosForm, campo, limpiarNombrePersona);
    }
    for (const campo of ['via', 'direccion', 'referencia', 'urbanizacion', 'numero', 'manzana', 'lote', 'nombreEdificio', 'nombreCondominio', 'plano', 'piso', 'interior'] as const) {
      this.normalizarControl(this.direccionForm, campo, limpiarTextoDireccion);
    }
    this.normalizarControl(this.direccionForm, 'latitud', limpiarCoordenada);
    this.normalizarControl(this.direccionForm, 'longitud', limpiarCoordenada);
    this.normalizarControl(this.comercialForm, 'sec', (value) => soloDigitos(value, 9));
    this.normalizarControl(this.comercialForm, 'sot', (value) => soloDigitos(value, 8));
    this.normalizarControl(this.comercialForm, 'customerId', (value) => soloDigitos(value, 8));
  }

  private normalizarControl(
    form: FormGroup,
    nombre: string,
    limpiar: (value: unknown) => string,
    despues?: () => void
  ): void {
    const control = form.controls[nombre];
    control.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((value) => {
      const limpio = limpiar(value);
      if (value !== limpio) {
        control.setValue(limpio, { emitEvent: false });
      }
      despues?.();
      this.formVersion.update((actual) => actual + 1);
    });
  }

  private limpiarTelefonoActual(value: unknown): string {
    return limpiarTelefonoPorPrefijo(value, this.identidadForm.controls.prefijo.value);
  }

  private normalizarTelefonosPorPrefijo(): void {
    const lead = this.identidadForm.controls.lead;
    lead.setValue(this.limpiarTelefonoActual(lead.value), { emitEvent: false });
    lead.updateValueAndValidity({ emitEvent: false });
    for (const campo of ['celularRegistro', 'celularReferencia', 'celularGrabacion'] as const) {
      const control = this.datosForm.controls[campo];
      control.setValue(this.limpiarTelefonoActual(control.value), { emitEvent: false });
      control.updateValueAndValidity({ emitEvent: false });
    }
  }

  private observarFormularios(): void {
    const forms: FormGroup[] = [
      this.identidadForm,
      this.fechasForm,
      this.datosForm,
      this.direccionForm,
      this.comercialForm
    ];
    for (const form of forms) {
      form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.formVersion.update((value) => value + 1));
    }
    this.fechasForm.controls.fechaGestion.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.cambiarFechaGestion());
    this.fechasForm.controls.fechaInstalacion.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.cambiarFechaInstalacion());
  }

  private validarPasoActual(): boolean {
    if (this.paso() === 0) return this.validarGrupo(this.identidadForm, 'Completa una identidad válida.', this.labelsIdentidad());
    if (this.paso() === 1) {
      this.validarFechasCliente();
      const equipo = this.comercialForm.controls.idEquipo;
      const proveedor = this.comercialForm.controls.idProveedor;
      equipo.markAsTouched();
      proveedor.markAsTouched();
      this.fechasForm.markAllAsTouched();
      const detalles = [
        ...this.camposInvalidos(this.fechasForm, this.labelsFechas(), 'Fechas'),
        ...(!equipo.value ? ['Contexto: Equipo — obligatorio'] : []),
        ...(!proveedor.value ? ['Contexto: Proveedor — obligatorio'] : [])
      ];
      if (detalles.length) {
        this.registrarValidacion('Selecciona equipo, proveedor y revisa las fechas.', detalles);
        return false;
      }
      return true;
    }
    if (this.paso() === 2) {
      const ubicacionNacimiento = this.validarUbigeoNacimientoCompleto();
      this.datosForm.markAllAsTouched();
      this.direccionForm.markAllAsTouched();
      const detalles = [
        ...this.camposInvalidos(this.datosForm, this.labelsDatos(), 'Titular'),
        ...this.camposInvalidos(this.direccionForm, this.labelsDireccion(), 'Dirección'),
        ...(!ubicacionNacimiento ? ['Titular: ubicación de nacimiento incompleta'] : [])
      ];
      if (detalles.length) {
        this.registrarValidacion('Completa el expediente antes de continuar.', detalles);
        return false;
      }
      return true;
    }
    if (this.paso() === 3) {
      this.actualizarValidadoresVenta();
      this.validarPlanSeleccionado();
      return this.validarGrupo(this.comercialForm, 'Completa el flujo comercial y sus tipificaciones.', this.labelsComercial());
    }
    return true;
  }

  private validarTodo(): boolean {
    this.validarFechasCliente();
    this.actualizarValidadoresVenta();
    this.validarPlanSeleccionado();
    this.validarUbigeoNacimientoCompleto();
    const forms = [this.identidadForm, this.fechasForm, this.datosForm, this.direccionForm, this.comercialForm];
    forms.forEach((form) => form.markAllAsTouched());
    this.motivoControl.markAsTouched();
    if (forms.some((form) => form.invalid) || this.motivoControl.invalid) {
      this.registrarValidacion('Todavía hay campos obligatorios o inválidos. Revisa los pasos señalados.', [
        ...this.camposInvalidos(this.identidadForm, this.labelsIdentidad(), 'Identidad'),
        ...this.camposInvalidos(this.fechasForm, this.labelsFechas(), 'Fechas'),
        ...this.camposInvalidos(this.datosForm, this.labelsDatos(), 'Expediente'),
        ...this.camposInvalidos(this.direccionForm, this.labelsDireccion(), 'Dirección'),
        ...this.camposInvalidos(this.comercialForm, this.labelsComercial(), 'Flujo ideal'),
        ...(this.motivoControl.invalid ? ['Revisión: motivo de la subsanación'] : [])
      ]);
      return false;
    }
    return true;
  }

  private validarGrupo(form: FormGroup, mensaje: string, labels: Record<string, string>): boolean {
    form.markAllAsTouched();
    if (form.invalid) this.registrarValidacion(mensaje, this.camposInvalidos(form, labels));
    return form.valid;
  }

  private registrarValidacion(mensaje: string, detalles: string[]): void {
    this.error.set(mensaje);
    this.validacionDetalle.set(Array.from(new Set(detalles)).slice(0, 8));
  }

  private camposInvalidos(form: FormGroup, labels: Record<string, string>, prefijo?: string): string[] {
    return Object.entries(form.controls)
      .filter(([, control]) => control.invalid)
      .map(([nombre, control]) => {
        const label = labels[nombre] ?? nombre;
        const motivo = this.motivoInvalido(control.errors ?? {});
        return `${prefijo ? `${prefijo}: ` : ''}${label}${motivo ? ` — ${motivo}` : ''}`;
      });
  }

  private motivoInvalido(errors: Record<string, unknown>): string {
    if (errors['required']) return 'obligatorio';
    if (errors['email']) return 'correo inválido';
    if (errors['telefonoPeru']) return 'debe empezar en 9 y tener 9 dígitos';
    if (errors['telefonoInternacional']) return 'debe tener entre 6 y 15 dígitos';
    if (errors['dni']) return 'DNI debe tener 8 dígitos';
    if (errors['ruc']) return 'RUC debe tener 11 dígitos';
    if (errors['ce']) return 'CE debe tener entre 6 y 12 dígitos';
    if (errors['coordenada']) return 'usa formato decimal válido';
    if (errors['rangoCoordenada']) return 'fuera de rango';
    if (errors['rango']) return 'fuera del rango permitido';
    if (errors['vigenciaHistorica']) return 'fuera de vigencia para la fecha de gestión';
    if (errors['pattern']) return 'formato inválido';
    if (errors['seleccionIncompleta']) return 'selección incompleta';
    if (errors['ubigeoNoReconocido']) return 'selecciona nuevamente';
    return '';
  }

  private labelsIdentidad(): Record<string, string> {
    return { prefijo: 'Prefijo', lead: 'Teléfono', usermeta: 'Usermeta' };
  }

  private labelsFechas(): Record<string, string> {
    return { fechaGestion: 'Fecha de gestión', fechaInstalacion: 'Fecha de instalación' };
  }

  private labelsDatos(): Record<string, string> {
    return {
      tipoDocumento: 'Tipo de documento',
      numeroDocumentoTitularServicio: 'N.º documento',
      ubigeoNacimiento: 'Ubicación de nacimiento',
      nombreTitularServicio: 'Nombre del titular',
      celularRegistro: 'Celular de registro',
      celularReferencia: 'Celular de referencia',
      celularGrabacion: 'Celular de grabación',
      correo: 'Correo',
      fechaNacimiento: 'Fecha de nacimiento',
      parentesco: 'Parentesco',
      nombreMadre: 'Nombre de la madre',
      nombrePadre: 'Nombre del padre',
      numeroDocumentoTitularCelularRegistro: 'Doc. titular del celular',
      nombreTitularCelularRegistro: 'Nombre titular del celular'
    };
  }

  private labelsDireccion(): Record<string, string> {
    return {
      ubigeoDomicilio: 'Ubicación del domicilio',
      idDepartamentoDomicilio: 'Departamento del domicilio',
      idProvinciaDomicilio: 'Provincia del domicilio',
      idDistritoDomicilio: 'Distrito del domicilio',
      idTipoDomicilio: 'Tipo de domicilio',
      tipoVia: 'Tipo de vía',
      via: 'Vía',
      direccion: 'Dirección',
      referencia: 'Referencia',
      latitud: 'Latitud',
      longitud: 'Longitud'
    };
  }

  private labelsComercial(): Record<string, string> {
    return {
      idEquipo: 'Equipo',
      idProveedor: 'Proveedor',
      idCampana: 'Campaña',
      idPlan: 'Plan',
      opcionPrecio: 'Precio ofrecido',
      idOrigen: 'Origen',
      preventa: 'Tipificación PREVENTA',
      venta: 'Tipificación VENTA',
      sec: 'SEC',
      sot: 'SOT',
      customerId: 'Customer ID'
    };
  }

  campoConfigVisible(campo: string): boolean {
    const config = this.camposConfig();
    if (!config.length) return true;
    return config.some((item) => item.campo === campo && item.visible);
  }

  private tieneProcesoEnCurso(): boolean {
    if (this.resultado()) return false;
    return this.confirmacionAbierta() || this.paso() > 0 || this.identidadForm.dirty || this.fechasForm.dirty ||
      this.datosForm.dirty || this.direccionForm.dirty || this.comercialForm.dirty || this.motivoControl.dirty;
  }

  private validarUbigeoNacimientoCompleto(): boolean {
    const departamento = this.datosForm.controls.idDepartamentoNacimiento.value;
    const provincia = this.datosForm.controls.idProvinciaNacimiento.value;
    const distrito = this.datosForm.controls.idDistritoNacimiento.value;
    const codigo = this.datosForm.controls.ubigeoNacimiento.value ?? '';
    const algunoSeleccionado = !!departamento || !!provincia || !!distrito;
    const completo = !!departamento && !!provincia && !!distrito && codigo.length === 6;
    const control = this.datosForm.controls.ubigeoNacimiento;
    if (completo) {
      control.setErrors(null);
      return true;
    }
    if (algunoSeleccionado) {
      control.setErrors({ seleccionIncompleta: true });
      return false;
    }
    if (!codigo) control.setErrors(null);
    return control.valid;
  }

  private validarFechasCliente(): void {
    const gestion = this.fechasForm.controls.fechaGestion;
    const instalacion = this.fechasForm.controls.fechaInstalacion;
    const g = gestion.value;
    const i = instalacion.value;
    gestion.setErrors(!g ? { required: true } : g < this.fechaGestionMin || g > this.fechaGestionMax ? { rango: true } : null);
    instalacion.setErrors(!i ? { required: true } : g && (i < g || i > this.fechaInstalacionMax) ? { rango: true } : null);
  }

  private construirRequest(): SubsanacionRequest | null {
    const identidad = this.identidadForm.getRawValue();
    const fechas = this.fechasForm.getRawValue();
    const datos = this.datosForm.getRawValue();
    const direccion = this.direccionForm.getRawValue();
    const comercial = this.comercialForm.getRawValue();
    const preventa = this.separarMatriz(comercial.preventa ?? '');
    const venta = this.separarMatriz(comercial.venta ?? '');
    if (!preventa || !venta || !comercial.idEquipo || !comercial.idCampana || !comercial.idPlan || !comercial.idOrigen || !fechas.fechaGestion || !fechas.fechaInstalacion) {
      this.error.set('No se pudo construir el flujo. Revisa las selecciones comerciales.');
      return null;
    }
    return {
      requestId: this.requestId,
      modo: this.modo(),
      idLead: this.modo() === 'EXISTENTE' ? this.idLead() : null,
      prefijo: this.prefijoApi(identidad.prefijo), lead: identidad.lead ?? '', usermeta: this.nulo(identidad.usermeta),
      idEquipo: comercial.idEquipo, idCampana: comercial.idCampana, idPlan: comercial.idPlan,
      ...opcionPrecioRequest(comercial.opcionPrecio),
      idOrigen: comercial.idOrigen,
      datosPreventa: {
        tipoDocumento: datos.tipoDocumento ?? '', numeroDocumentoTitularServicio: datos.numeroDocumentoTitularServicio ?? '',
        ubigeoNacimiento: this.nulo(datos.ubigeoNacimiento), nombreTitularServicio: this.nulo(datos.nombreTitularServicio),
        celularRegistro: this.nulo(datos.celularRegistro), celularReferencia: this.nulo(datos.celularReferencia),
        celularGrabacion: this.nulo(datos.celularGrabacion),
        correo: this.nulo(datos.correo), fechaNacimiento: this.nulo(datos.fechaNacimiento), parentesco: this.nulo(datos.parentesco),
        nombreMadre: this.nulo(datos.nombreMadre), nombrePadre: this.nulo(datos.nombrePadre),
        numeroDocumentoTitularCelularRegistro: this.nulo(datos.numeroDocumentoTitularCelularRegistro),
        nombreTitularCelularRegistro: this.nulo(datos.nombreTitularCelularRegistro)
      },
      direccion: {
        ubigeoDomicilio: direccion.ubigeoDomicilio ?? '', idTipoDomicilio: direccion.idTipoDomicilio ?? null, tipoUrbanizacion: this.nulo(direccion.tipoUrbanizacion),
        tipoVia: this.nulo(direccion.tipoVia), via: this.nulo(direccion.via), direccion: direccion.direccion ?? '',
        referencia: this.nulo(direccion.referencia), latitud: this.coordenadaApi(direccion.latitud), longitud: this.coordenadaApi(direccion.longitud),
        urbanizacion: this.nulo(direccion.urbanizacion), numero: this.nulo(direccion.numero), manzana: this.nulo(direccion.manzana),
        lote: this.nulo(direccion.lote), nombreEdificio: this.nulo(direccion.nombreEdificio),
        nombreCondominio: this.nulo(direccion.nombreCondominio), plano: this.nulo(direccion.plano),
        piso: this.nulo(direccion.piso), interior: this.nulo(direccion.interior)
      },
      codigoTipificacionPreventa: preventa[0], codigoSubtipificacionPreventa: preventa[1],
      codigoTipificacionVenta: venta[0], codigoSubtipificacionVenta: venta[1],
      sec: this.nulo(comercial.sec), sot: this.nulo(comercial.sot), customerId: this.nulo(comercial.customerId),
      fechaGestion: fechas.fechaGestion, fechaInstalacion: fechas.fechaInstalacion,
      motivo: this.motivoControl.value ?? '', confirmarRecreacionPostventa: this.confirmarPostventa(),
      confirmarImpactoContacto: this.confirmarContacto()
    };
  }

  private valoresComparables(): Record<string, string> {
    const raw = { ...this.identidadForm.getRawValue(), ...this.datosForm.getRawValue(), ...this.direccionForm.getRawValue(), ...this.comercialForm.getRawValue() };
    return Object.fromEntries(Object.entries(raw).map(([key, value]) => [key, value === null || value === undefined ? '' : String(value).trim()]));
  }

  private identidadCambio(): boolean {
    const actual = this.valoresComparables();
    return (this.original['prefijo'] ?? '') !== (actual['prefijo'] ?? '') || (this.original['usermeta'] ?? '') !== (actual['usermeta'] ?? '');
  }

  private buscarMatriz(items: SubsanacionTipificacionOpcion[], key: string): SubsanacionTipificacionOpcion | null {
    return items.find((item) => this.matrizKey(item) === key) ?? null;
  }

  private separarMatriz(value: string): [string, string] | null {
    const [tipo, sub] = value.split('::');
    return tipo && sub ? [tipo, sub] : null;
  }

  private nulo(value?: string | null): string | null {
    const clean = value?.trim();
    return clean ? clean : null;
  }

  private prefijoApi(value?: string | null): string {
    const limpio = limpiarPrefijo(value ?? '51') || '51';
    return `+${limpio}`;
  }

  private coordenadaApi(value?: string | null): string | null {
    return this.nulo(String(value ?? '').replace(',', '.'));
  }

  private mensajeError(error: HttpErrorResponse): string {
    return this.extraerErrorApi(error).message;
  }

  private extraerErrorApi(error: HttpErrorResponse): { message: string; details: string[] } {
    const fallback = 'No se pudo completar la subsanación. Revisa los datos e inténtalo nuevamente.';
    const body = error.error as ApiErrorBody | string | null;
    if (typeof body === 'string') {
      const clean = body.trim();
      return { message: clean || fallback, details: [] };
    }
    if (!body || typeof body !== 'object') {
      return { message: fallback, details: [] };
    }
    const details = [
      ...this.extraerDetalles(body.details),
      ...this.extraerDetalles(body.errors)
    ];
    const rawMessage = this.primerTexto(body.message) || this.primerTexto(body.detail) || this.primerTexto(body.error);
    const message = rawMessage && rawMessage !== 'Bad Request'
      ? rawMessage
      : details[0] ?? fallback;
    return { message, details: details.filter((item) => item !== message).slice(0, 8) };
  }

  private extraerDetalles(value: unknown): string[] {
    if (!value) return [];
    if (typeof value === 'string') return value.trim() ? [value.trim()] : [];
    if (Array.isArray(value)) return value.flatMap((item) => this.extraerDetalles(item));
    if (typeof value === 'object') {
      return Object.entries(value as Record<string, unknown>).flatMap(([key, item]) => {
        const textos = this.extraerDetalles(item);
        return textos.length ? textos.map((texto) => key ? `${key}: ${texto}` : texto) : [];
      });
    }
    return [String(value)];
  }

  private primerTexto(value: unknown): string | null {
    return this.extraerDetalles(value)[0] ?? null;
  }

  private nuevoRequestId(): string {
    if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID();
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
      const random = Math.floor(Math.random() * 16);
      const value = char === 'x' ? random : (random & 0x3) | 0x8;
      return value.toString(16);
    });
  }

  private hoyMovidoDias(dias: number): Date {
    const date = new Date();
    date.setDate(date.getDate() + dias);
    return date;
  }

  private hoyMovidoMeses(meses: number): Date {
    const date = new Date();
    date.setMonth(date.getMonth() + meses);
    return date;
  }

  private refreshDireccionCatalogos(idProveedor: number | null): void {
    if (idProveedor) {
      firstValueFrom(this.direccionCatalogoService.listarTiposDomicilio(idProveedor))
        .then((tipos) => this.tiposDomicilio.set(tipos))
        .catch(() => this.tiposDomicilio.set([]));
    } else {
      this.tiposDomicilio.set([]);
    }
    if (!this.tiposUrbanizacion().length) {
      firstValueFrom(this.direccionCatalogoService.listarTiposUrbanizacion())
        .then((tipos) => this.tiposUrbanizacion.set(tipos))
        .catch(() => {});
    }
  }

  private isoLocal(date: Date): string {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }
}
