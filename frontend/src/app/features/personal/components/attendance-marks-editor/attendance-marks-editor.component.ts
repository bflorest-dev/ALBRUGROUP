import { ChangeDetectionStrategy, Component, effect, input, output, signal } from '@angular/core';
import {
  CrearMarcacionAdministrativaRequest,
  GuardarMarcacionesRequest,
  MarcacionEditableResponse
} from '../../../../shared/models/schedule/marcacion-editable-response';
import { ReporteDiaResponse } from '../../../../shared/models/schedule/reporte-dia-response';

interface DraftMarcacion {
  source: MarcacionEditableResponse;
  entrada: string;
  salida: string;
  eliminarSalida: boolean;
}

@Component({
  selector: 'app-attendance-marks-editor',
  standalone: true,
  templateUrl: './attendance-marks-editor.component.html',
  styleUrl: './attendance-marks-editor.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AttendanceMarksEditorComponent {
  readonly reporte = input<ReporteDiaResponse | null>(null);
  readonly externalError = input('');
  readonly saving = input(false);
  readonly cancelar = output<void>();
  readonly guardar = output<GuardarMarcacionesRequest>();
  readonly crear = output<CrearMarcacionAdministrativaRequest>();

  protected readonly drafts = signal<DraftMarcacion[]>([]);
  protected readonly creationEntrada = signal('');
  protected readonly creationSalida = signal('');
  protected readonly creationAlmuerzoInicio = signal('');
  protected readonly creationAlmuerzoFin = signal('');
  protected readonly comentario = signal('');
  protected readonly error = signal('');

  constructor() {
    effect(() => {
      const report = this.reporte();
      this.drafts.set((report?.marcaciones ?? []).map((source) => ({
        source,
        entrada: this.time(source.entradaReal),
        salida: this.time(source.salidaReal),
        eliminarSalida: false
      })));
      const tramo = report?.tramos?.find((item) => item.tipo === 'BASE' && item.inicio && item.fin)
        ?? report?.tramos?.find((item) => item.inicio && item.fin);
      this.creationEntrada.set(this.time(tramo?.inicio ?? null));
      this.creationSalida.set(this.time(tramo?.fin ?? null));
      // El almuerzo programado habilita los campos, pero no se presume que fue tomado.
      this.creationAlmuerzoInicio.set('');
      this.creationAlmuerzoFin.set('');
      this.comentario.set(report?.comentarioMarcacion ?? '');
      this.error.set('');
    });
  }

  protected isCreationMode(): boolean {
    return !!this.reporte() && !this.drafts().length;
  }

  protected hasScheduledLunch(): boolean {
    const report = this.reporte();
    return !!report?.inicioAlmuerzoProgramado && !!report.finAlmuerzoProgramado;
  }

  protected setCreationValue(
    field: 'entrada' | 'salida' | 'almuerzoInicio' | 'almuerzoFin',
    value: string
  ): void {
    const signals = {
      entrada: this.creationEntrada,
      salida: this.creationSalida,
      almuerzoInicio: this.creationAlmuerzoInicio,
      almuerzoFin: this.creationAlmuerzoFin
    };
    signals[field].set(value);
    this.error.set('');
  }

  protected setTime(index: number, field: 'entrada' | 'salida', value: string): void {
    this.drafts.update((items) => items.map((item, current) => current === index
      ? { ...item, [field]: value, ...(field === 'salida' && value ? { eliminarSalida: false } : {}) }
      : item));
    this.error.set('');
  }

  protected canRemoveSalida(mark: MarcacionEditableResponse): boolean {
    return mark.tipoRegistro === 'PRINCIPAL'
      && !!mark.salidaReal
      && mark.salidaForzada === false;
  }

  protected toggleRemoveSalida(index: number): void {
    this.drafts.update((items) => items.map((item, current) => {
      if (current !== index || !this.canRemoveSalida(item.source)) return item;
      const eliminarSalida = !item.eliminarSalida;
      return {
        ...item,
        eliminarSalida,
        salida: eliminarSalida ? '' : this.time(item.source.salidaReal)
      };
    }));
    this.error.set('');
  }

  protected setComentario(value: string): void {
    this.comentario.set(value);
    this.error.set('');
  }

  protected markLabel(mark: MarcacionEditableResponse): string {
    if (mark.tipoRegistro === 'PRINCIPAL' && mark.esBase) return 'Marcación principal';
    if (mark.tipoTramo === 'COMPENSABLE') return 'Compensación';
    if (mark.origen === 'JORNADA_EXTRAORDINARIA') return 'Hora extra';
    if (mark.origen === 'REEMPLAZO_BASE') return 'Horario corrido';
    if (mark.origen === 'AMPLIACION') return 'Ampliación';
    return 'Tramo adicional';
  }

  protected scheduledLabel(mark: MarcacionEditableResponse): string {
    if (!mark.entradaProgramada) return 'Sin horario programado';
    return `${this.time(mark.entradaProgramada)} – ${mark.salidaProgramada ? this.time(mark.salidaProgramada) : '—'}`;
  }

  protected submit(event?: Event): void {
    event?.preventDefault();
    const report = this.reporte();
    const drafts = this.drafts();
    if (!report || !drafts.length) {
      this.error.set('No hay marcaciones editables para esta fecha.');
      return;
    }
    const changed = drafts.filter((draft) => this.hasChanges(draft));
    if (!changed.length) {
      this.error.set('Realiza al menos un cambio antes de guardar.');
      return;
    }
    const markedForReopen = changed.filter((draft) => draft.eliminarSalida);
    if (markedForReopen.length) {
      const otherChanges = changed.filter((draft) => !draft.eliminarSalida);
      if (otherChanges.length) {
        this.error.set('Guarda la reapertura de la salida como una corrección independiente.');
        return;
      }
      this.guardar.emit({
        marcaciones: [],
        comentario: this.comentarioPayload(),
        reabrirSalida: true
      });
      return;
    }
    if (!this.validateDrafts(drafts)) return;

    this.guardar.emit({
      marcaciones: changed.map((draft) => ({
        tipoRegistro: draft.source.tipoRegistro,
        idRegistro: draft.source.idRegistro,
        entrada: this.timestamp(draft.source.entradaReal, draft.entrada, report.fecha),
        salida: this.timestamp(draft.source.salidaReal, draft.salida, report.fecha)
      })),
      comentario: this.comentarioPayload(),
      reabrirSalida: false
    });
  }

  protected submitCreation(event?: Event): void {
    event?.preventDefault();
    const report = this.reporte();
    const entrada = this.creationEntrada();
    const salida = this.creationSalida();
    if (!report || !entrada || !salida) {
      this.error.set('Completa la entrada y la salida para crear la marcación real.');
      return;
    }
    if (salida <= entrada) {
      this.error.set('La salida debe ser posterior a la entrada.');
      return;
    }

    const almuerzoInicio = this.creationAlmuerzoInicio();
    const almuerzoFin = this.creationAlmuerzoFin();
    if (!!almuerzoInicio !== !!almuerzoFin) {
      this.error.set('Completa el inicio y el fin del almuerzo.');
      return;
    }
    if (almuerzoInicio && (almuerzoInicio < entrada || almuerzoFin > salida)) {
      this.error.set('El almuerzo debe quedar dentro de la entrada y la salida.');
      return;
    }

    this.crear.emit({
      entrada: this.toRequestTimestamp(report.fecha, entrada),
      salida: this.toRequestTimestamp(report.fecha, salida),
      almuerzoInicio: almuerzoInicio ? this.toRequestTimestamp(report.fecha, almuerzoInicio) : null,
      almuerzoFin: almuerzoFin ? this.toRequestTimestamp(report.fecha, almuerzoFin) : null,
      comentario: this.comentarioPayload()
    });
  }

  protected cancel(): void {
    this.cancelar.emit();
  }

  private validateDrafts(drafts: DraftMarcacion[]): boolean {
    const windows = drafts
      .filter((draft) => draft.entrada)
      .map((draft) => ({
        draft,
        entrada: this.timestamp(draft.source.entradaReal, draft.entrada, this.reporte()?.fecha ?? ''),
        salida: this.timestamp(draft.source.salidaReal, draft.salida, this.reporte()?.fecha ?? '')
      }))
      .sort((a, b) => (a.entrada ?? '').localeCompare(b.entrada ?? ''));

    for (let index = 0; index < windows.length; index += 1) {
      const window = windows[index];
      if (!window.entrada) {
        this.error.set(`La ${this.markLabel(window.draft.source).toLowerCase()} necesita una hora de entrada.`);
        return false;
      }
      if (window.salida && window.salida <= window.entrada) {
        this.error.set(`La salida de ${this.markLabel(window.draft.source).toLowerCase()} debe ser posterior a la entrada.`);
        return false;
      }
      if (!window.salida && index < windows.length - 1) {
        this.error.set('Una jornada abierta no puede preceder a otro intervalo.');
        return false;
      }
      const previous = windows[index - 1];
      if (previous?.salida && window.entrada < previous.salida) {
        this.error.set('Las marcaciones no pueden solaparse.');
        return false;
      }
    }
    return true;
  }

  private hasChanges(draft: DraftMarcacion): boolean {
    return draft.entrada !== this.time(draft.source.entradaReal)
      || draft.salida !== this.time(draft.source.salidaReal)
      || draft.eliminarSalida;
  }

  private timestamp(original: string | null, time: string, fallbackDate: string): string | null {
    if (!time) return original;
    const date = original?.slice(0, 10) || fallbackDate;
    return `${date}T${time}:00`;
  }

  private toRequestTimestamp(date: string, time: string): string {
    return `${date}T${time}:00`;
  }

  private comentarioPayload(): string | null {
    const value = this.comentario().trim();
    return value || null;
  }

  private time(value: string | null): string {
    return value?.slice(11, 16) ?? '';
  }
}
