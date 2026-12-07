import { ChangeDetectionStrategy, Component, HostListener, Input, OnDestroy, signal } from '@angular/core';
import { Popover, PopoverModule } from 'primeng/popover';
import { formatLabel } from '../../utils/display-label';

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
export class LeadCommentsPopoverComponent implements OnDestroy {
  @Input() comentarioPreventa: string | null | undefined;
  @Input() comentarioValidaciones: string | null | undefined;
  @Input() comentarioSeguimiento: string | null | undefined;
  @Input() legacyComment: string | null | undefined;
  @Input() tipificacion: string | null | undefined;
  @Input() subtipificacion: string | null | undefined;
  @Input() compact = false;
  @Input() triggerLabel = 'Ver comentarios';
  @Input() triggerClass = '';

  protected readonly popoverOpen = signal(false);

  private openTimer: ReturnType<typeof setTimeout> | null = null;
  private closeTimer: ReturnType<typeof setTimeout> | null = null;
  private alignmentTimer: ReturnType<typeof setTimeout> | null = null;
  private activePopover: Popover | null = null;

  protected triggerClasses(): string {
    return ['lead-comments-trigger', this.compact ? 'lead-comments-trigger--compact' : '', this.triggerClass]
      .filter(Boolean)
      .join(' ');
  }

  protected tipificacionLabel(): string {
    return this.formatHeading(this.tipificacion, 'Sin tipificación');
  }

  protected subtipificacionLabel(): string {
    return this.formatHeading(this.subtipificacion, 'Sin subtipificación');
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
    event.stopPropagation();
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

  protected onPopoverShow(popover: Popover): void {
    this.popoverOpen.set(true);
    this.schedulePreferredLeft(popover);
  }

  protected onPopoverHide(): void {
    this.popoverOpen.set(false);
    this.activePopover = null;
  }

  @HostListener('document:keydown.escape')
  protected closeOnEscape(): void {
    this.activePopover?.hide();
  }

  @HostListener('window:resize')
  protected onWindowResize(): void {
    if (this.popoverOpen() && this.activePopover) {
      this.schedulePreferredLeft(this.activePopover);
    }
  }

  ngOnDestroy(): void {
    this.cancelTimers();
    this.cancelAlignmentTimer();
    this.activePopover = null;
  }

  private schedulePreferredLeft(popover: Popover): void {
    this.cancelAlignmentTimer();
    this.alignmentTimer = setTimeout(() => {
      this.alignmentTimer = null;
      this.alignPreferredLeft(popover);
    }, 0);
  }

  private alignPreferredLeft(popover: Popover): void {
    const container = popover.container;
    const target = popover.target as HTMLElement | null;
    if (!container || !target) {
      return;
    }

    const targetRect = target.getBoundingClientRect();
    const panelRect = container.getBoundingClientRect();
    const gap = 10;
    const viewportPadding = 8;
    const left = targetRect.left - panelRect.width - gap;

    // PrimeNG keeps its vertical collision handling when there is not enough room on the left.
    if (left < viewportPadding) {
      container.removeAttribute('data-comments-placement');
      container.style.removeProperty('--comments-arrow-top');
      return;
    }

    const viewportHeight = document.documentElement.clientHeight;
    const top = Math.min(
      Math.max(viewportPadding, targetRect.top + (targetRect.height - panelRect.height) / 2),
      Math.max(viewportPadding, viewportHeight - panelRect.height - viewportPadding)
    );
    const targetCenter = targetRect.top + targetRect.height / 2;
    const arrowTop = Math.min(
      Math.max(12, targetCenter - top),
      Math.max(12, panelRect.height - 12)
    );
    const scrollX = window.scrollX || document.documentElement.scrollLeft;
    const scrollY = window.scrollY || document.documentElement.scrollTop;

    container.style.insetInlineStart = `${Math.round(left + scrollX)}px`;
    container.style.top = `${Math.round(top + scrollY)}px`;
    container.style.marginTop = '0';
    container.style.transformOrigin = 'right center';
    container.style.setProperty('--comments-arrow-top', `${Math.round(arrowTop)}px`);
    container.setAttribute('data-comments-placement', 'left');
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

  private cancelAlignmentTimer(): void {
    if (this.alignmentTimer !== null) {
      clearTimeout(this.alignmentTimer);
      this.alignmentTimer = null;
    }
  }

  private clean(value: string | null | undefined): string {
    return String(value ?? '').trim();
  }

  private formatHeading(value: string | null | undefined, fallback: string): string {
    const cleaned = this.clean(value);
    return cleaned ? formatLabel(cleaned) : fallback;
  }
}
