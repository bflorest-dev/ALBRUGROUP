import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  EventEmitter,
  Input,
  OnDestroy,
  Output,
  ViewChild
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { PostulacionResponse } from '../../models/recruitment/postulacion-response';
import { DarBajaPostulacionRequest } from '../../models/recruitment/dar-baja-postulacion-request';

@Component({
  selector: 'app-postulation-close-confirmation',
  imports: [FormsModule],
  templateUrl: './postulation-close-confirmation.component.html',
  styleUrl: './postulation-close-confirmation.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PostulationCloseConfirmationComponent implements AfterViewInit, OnDestroy {
  @Input({ required: true }) postulacion!: PostulacionResponse;
  @Input() related = 'Sin actividad asociada';
  @Input() busy = false;
  @Input() errorMessage = '';

  @Output() confirmed = new EventEmitter<DarBajaPostulacionRequest>();
  @Output() cancelled = new EventEmitter<void>();

  @ViewChild('dialog', { static: true }) private dialog!: ElementRef<HTMLDialogElement>;

  protected motivo = '';
  protected observacion = '';
  protected esListaNegra = false;
  protected readonly motivoOptions = [
    { value: 'No desea continuar', label: 'No desea continuar' },
    { value: 'No asistió al Meet', label: 'No asistió al Meet' },
    { value: 'No apto para el proceso', label: 'No apto para el proceso' },
    { value: 'Solicitud del postulante', label: 'Solicitud del postulante' },
    { value: 'LISTA_NEGRA', label: 'Lista Negra', danger: true },
    { value: 'Otro motivo', label: 'Otro motivo' }
  ];

  ngAfterViewInit(): void {
    this.setModalOpen(true);
    this.dialog.nativeElement.showModal();
  }

  ngOnDestroy(): void {
    this.setModalOpen(false);
  }

  private setModalOpen(open: boolean): void {
    const document = this.dialog?.nativeElement.ownerDocument;
    if (!document) return;

    document.body.classList.toggle('recruiter-modal-open', open);
    document.dispatchEvent(new CustomEvent('recruiter-modal-toggle', { detail: open }));
  }

  protected nombre(): string {
    const p = this.postulacion?.postulante;
    const nombre = [p?.nombres, p?.apellidos].filter(Boolean).join(' ').trim();
    return nombre || (p?.usuarioMeta ? `@${p.usuarioMeta.replace(/^@+/, '')}` : 'Postulante sin nombre');
  }

  protected etapa(): string {
    const labels: Record<string, string> = {
      RECLUTAMIENTO: 'Reclutamiento',
      CAPACITACION: 'Capacitación',
      CONTRATACION: 'Contratación'
    };
    const value = this.postulacion?.etapa;
    return value ? labels[value] ?? value.toLowerCase().replace(/_/g, ' ').replace(/^./, letter => letter.toUpperCase()) : '—';
  }

  protected motivoLabel(): string {
    return this.motivoOptions.find(option => option.value === this.motivo)?.label ?? 'Seleccionar motivo';
  }

  protected submit(): void {
    const motivo = this.motivo.trim();
    if (!motivo || this.busy) return;
    this.confirmed.emit({ motivo, esListaNegra: this.esListaNegra, observacion: this.observacion.trim() || null });
  }

  protected onMotivoChange(value: string): void {
    this.motivo = value;
    this.esListaNegra = value === 'LISTA_NEGRA';
  }

  protected selectMotivo(value: string, menu: HTMLDetailsElement): void {
    this.onMotivoChange(value);
    menu.open = false;
  }

  protected cancel(): void {
    if (this.busy) return;
    this.cancelled.emit();
  }
}
