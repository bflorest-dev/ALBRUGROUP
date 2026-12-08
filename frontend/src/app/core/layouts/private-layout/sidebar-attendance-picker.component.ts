import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  HostListener,
  OnDestroy,
  computed,
  effect,
  inject,
  input,
  output,
  signal
} from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import {
  ATTENDANCE_STATUS_META,
  AttendanceActionId,
  AttendanceActionOption
} from '../../../shared/models/schedule/estado-asistencia';
import { TramoDiaVm } from '../../../shared/models/schedule/detalle-dia-response';

let nextSidebarAttendanceId = 0;

@Component({
  selector: 'app-sidebar-attendance-picker',
  imports: [ButtonModule, DialogModule],
  templateUrl: './sidebar-attendance-picker.component.html',
  styleUrl: './sidebar-attendance-picker.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class SidebarAttendancePickerComponent implements OnDestroy {
  private readonly confirmationLockMs = 5000;
  protected readonly menuId = `sidebar-attendance-menu-${nextSidebarAttendanceId++}`;
  readonly statusLabel = input('OFFLINE');
  readonly statusColor = input('#8f96ad');
  readonly actions = input<AttendanceActionOption[]>([]);
  readonly isLoading = input(false);
  readonly errorMessage = input('');
  readonly disabled = input(false);
  readonly hint = input('');
  readonly tramos = input<TramoDiaVm[]>([]);
  readonly timerText = input<string | null>(null);
  readonly timerOver = input(false);
  readonly lunchWaitVisible = input(false);
  readonly lunchDurationMinutes = input<number | null>(null);
  readonly placement = input<'up' | 'down'>('up');
  readonly compact = input(false);
  readonly guidedActionId = input<AttendanceActionId | null>(null);

  readonly actionSelected = output<AttendanceActionId>();
  readonly retry = output<void>();
  readonly guidanceCancelled = output<void>();

  protected readonly isOpen = signal(false);
  protected readonly pendingConfirmation = signal<AttendanceActionOption | null>(null);
  protected readonly confirmationSecondsRemaining = signal(0);
  private readonly lunchAcknowledged = signal(false);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private confirmationTimerId: number | null = null;
  private confirmationUnlockAt = 0;

  protected readonly showLunchWait = computed(() => this.lunchWaitVisible() && !this.lunchAcknowledged());
  protected readonly lunchDurationLabel = computed(() => {
    const minutes = this.lunchDurationMinutes();
    if (minutes == null) return 'tu tiempo de almuerzo';
    if (minutes === 60) return '1 hora';
    return `${minutes} minutos`;
  });

  constructor() {
    effect(() => {
      if (!this.lunchWaitVisible()) {
        this.lunchAcknowledged.set(false);
      }
    });
  }

  @HostListener('document:pointerdown', ['$event'])
  protected closeOnOutsidePointer(event: PointerEvent): void {
    if (this.isOpen() && !this.host.nativeElement.contains(event.target as Node)) {
      this.close();
    }
  }

  @HostListener('document:keydown.escape')
  protected closeOnEscape(): void {
    if (this.pendingConfirmation()) {
      this.cancelPendingAction();
      return;
    }

    this.close();
  }

  open(focusFirstAction = false): void {
    if (this.disabled() || this.isLoading()) return;
    this.isOpen.set(true);

    if (focusFirstAction) {
      window.setTimeout(() => {
        this.host.nativeElement
          .querySelector<HTMLElement>('.sidebar-attendance__option:not(:disabled)')
          ?.focus({ preventScroll: true });
      });
    }
  }

  close(): void {
    this.isOpen.set(false);
    this.pendingConfirmation.set(null);
    this.clearConfirmationTimer();
  }

  protected toggleOpen(): void {
    if (this.isOpen()) {
      this.close();
      return;
    }
    this.open();
  }

  protected selectAction(action: AttendanceActionOption): void {
    if (this.disabled() || !action.enabled || !action.actionId) return;

    if (action.actionId === 'REGISTRAR_SALIDA') {
      this.pendingConfirmation.set(action);
      this.startConfirmationTimer();
      window.setTimeout(() => {
        this.host.nativeElement
          .querySelector<HTMLElement>('.sidebar-attendance__confirm-cancel')
          ?.focus({ preventScroll: true });
      });
      return;
    }

    this.confirmAction(action.actionId);
  }

  protected confirmPendingAction(): void {
    const actionId = this.pendingConfirmation()?.actionId;
    if (actionId && this.confirmationSecondsRemaining() === 0) this.confirmAction(actionId);
  }

  protected cancelPendingAction(): void {
    const actionKey = this.pendingConfirmation()?.key;
    this.pendingConfirmation.set(null);
    this.clearConfirmationTimer();

    if (actionKey) {
      window.setTimeout(() => {
        const actionButtons = Array.from(
          this.host.nativeElement.querySelectorAll<HTMLElement>('[data-action-key]')
        );
        actionButtons
          .find((button) => button.dataset['actionKey'] === actionKey)
          ?.focus({ preventScroll: true });
      });
    }
  }

  protected acknowledgeLunch(): void {
    this.lunchAcknowledged.set(true);
  }

  protected actionColor(action: AttendanceActionOption): string {
    return ATTENDANCE_STATUS_META[action.targetStatus].color;
  }

  protected tramoColor(tipo: TramoDiaVm['tipo']): string {
    if (tipo === 'EXTRA') return '#d9a93a';
    if (tipo === 'COMPENSABLE') return '#e08a3c';
    return '#8fb5a9';
  }

  private confirmAction(actionId: AttendanceActionId): void {
    this.pendingConfirmation.set(null);
    this.clearConfirmationTimer();
    this.isOpen.set(false);
    this.actionSelected.emit(actionId);
  }

  ngOnDestroy(): void {
    this.clearConfirmationTimer();
  }

  private startConfirmationTimer(): void {
    this.clearConfirmationTimer();
    this.confirmationUnlockAt = performance.now() + this.confirmationLockMs;
    this.confirmationSecondsRemaining.set(Math.ceil(this.confirmationLockMs / 1000));
    this.confirmationTimerId = window.setInterval(() => {
      const secondsRemaining = Math.max(
        0,
        Math.ceil((this.confirmationUnlockAt - performance.now()) / 1000)
      );
      this.confirmationSecondsRemaining.set(secondsRemaining);

      if (secondsRemaining === 0) {
        this.clearConfirmationTimer();
      }
    }, 100);
  }

  private clearConfirmationTimer(): void {
    if (this.confirmationTimerId !== null) {
      window.clearInterval(this.confirmationTimerId);
      this.confirmationTimerId = null;
    }
    this.confirmationUnlockAt = 0;
    this.confirmationSecondsRemaining.set(0);
  }
}
