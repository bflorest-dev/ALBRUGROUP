import { ChangeDetectionStrategy, Component, HostListener, Input, signal } from '@angular/core';
import { Popover, PopoverModule } from 'primeng/popover';

type CommentTone = 'preventa' | 'validaciones' | 'seguimiento' | 'legacy';

interface LeadCommentItem {
  key: CommentTone;
  label: string;
  value: string;
}

@Component({
  selector: 'app-lead-comments-popover',
  standalone: true,
  imports: [PopoverModule],
  templateUrl: './lead-comments-popover.component.html',
  styleUrl: './lead-comments-popover.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class LeadCommentsPopoverComponent {
  @Input() comentarioPreventa: string | null | undefined;
  @Input() comentarioValidaciones: string | null | undefined;
  @Input() comentarioSeguimiento: string | null | undefined;
  @Input() legacyComment: string | null | undefined;
  @Input() compact = false;
  @Input() triggerLabel = 'Ver comentarios';
  @Input() triggerClass = '';

  protected readonly popoverOpen = signal(false);

  private openTimer: ReturnType<typeof setTimeout> | null = null;
  private closeTimer: ReturnType<typeof setTimeout> | null = null;
  private activePopover: Popover | null = null;

  protected triggerClasses(): string {
    return ['lead-comments-trigger', this.compact ? 'lead-comments-trigger--compact' : '', this.triggerClass]
      .filter(Boolean)
      .join(' ');
  }

  protected commentItems(): LeadCommentItem[] {
    const phaseItems: LeadCommentItem[] = [
      { key: 'preventa', label: 'Preventa', value: this.clean(this.comentarioPreventa) },
      { key: 'validaciones', label: 'Validaciones', value: this.clean(this.comentarioValidaciones) },
      { key: 'seguimiento', label: 'Seguimiento', value: this.clean(this.comentarioSeguimiento) }
    ];
    const hasPhaseComment = phaseItems.some((item) => item.value.length > 0);
    const legacy = this.clean(this.legacyComment);

    return hasPhaseComment || !legacy
      ? phaseItems
      : [...phaseItems, { key: 'legacy', label: 'Último comentario', value: legacy }];
  }

  protected onTriggerEnter(event: MouseEvent, popover: Popover): void {
    this.cancelTimers();
    this.activePopover = popover;
    if (this.popoverOpen()) return;

    const target = event.currentTarget as HTMLElement;
    this.openTimer = setTimeout(() => {
      this.openTimer = null;
      popover.show(event, target);
    }, 160);
  }

  protected onTriggerLeave(popover: Popover): void {
    this.cancelOpenTimer();
    this.scheduleClose(popover);
  }

  protected onTriggerFocus(event: FocusEvent, popover: Popover): void {
    this.cancelTimers();
    this.activePopover = popover;
    if (!this.popoverOpen()) {
      popover.show(event, event.currentTarget as HTMLElement);
    }
  }

  protected onTriggerBlur(popover: Popover): void {
    this.scheduleClose(popover);
  }

  protected onTriggerClick(event: MouseEvent, popover: Popover): void {
    this.cancelTimers();
    this.activePopover = popover;
    if (!this.popoverOpen()) {
      popover.show(event, event.currentTarget as HTMLElement);
    }
  }

  protected onPanelEnter(): void {
    this.cancelCloseTimer();
  }

  protected onPanelLeave(popover: Popover): void {
    this.scheduleClose(popover);
  }

  protected onPopoverShow(): void {
    this.popoverOpen.set(true);
  }

  protected onPopoverHide(): void {
    this.popoverOpen.set(false);
    this.activePopover = null;
  }

  @HostListener('document:keydown.escape')
  protected closeOnEscape(): void {
    this.activePopover?.hide();
  }

  private scheduleClose(popover: Popover): void {
    this.cancelCloseTimer();
    this.closeTimer = setTimeout(() => {
      this.closeTimer = null;
      popover.hide();
    }, 220);
  }

  private cancelTimers(): void {
    this.cancelOpenTimer();
    this.cancelCloseTimer();
  }

  private cancelOpenTimer(): void {
    if (this.openTimer !== null) {
      clearTimeout(this.openTimer);
      this.openTimer = null;
    }
  }

  private cancelCloseTimer(): void {
    if (this.closeTimer !== null) {
      clearTimeout(this.closeTimer);
      this.closeTimer = null;
    }
  }

  private clean(value: string | null | undefined): string {
    return String(value ?? '').trim();
  }
}
