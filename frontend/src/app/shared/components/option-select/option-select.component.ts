import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  HostListener,
  Injector,
  afterNextRender,
  computed,
  forwardRef,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  viewChildren
} from '@angular/core';
import { NG_VALUE_ACCESSOR, type ControlValueAccessor } from '@angular/forms';

export interface OptionSelectItem<T = unknown> {
  value: T;
  label: string;
  disabled?: boolean;
}

let nextOptionSelectId = 0;

/**
 * Lista desplegable con el diseño de `app-plan-select` (Community · Planes), usable con
 * formularios reactivos (`formControlName` / `[formControl]`). Se tematiza con variables CSS
 * desde el contenedor: --option-select-accent, --option-select-accent-soft, --option-select-line,
 * --option-select-ink, --option-select-muted.
 */
@Component({
  selector: 'app-option-select',
  templateUrl: './option-select.component.html',
  styleUrl: './option-select.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => OptionSelectComponent), multi: true }]
})
export class OptionSelectComponent<T = unknown> implements ControlValueAccessor {
  private readonly host: ElementRef<HTMLElement> = inject(ElementRef);
  private readonly injector = inject(Injector);

  readonly options = input<ReadonlyArray<OptionSelectItem<T>>>([]);
  readonly placeholder = input('Selecciona');
  readonly disabled = input(false);
  readonly ariaLabel = input<string | null>(null);
  /** Valor sin formulario reactivo (con `formControlName` / `[formControl]` no hace falta). */
  readonly current = input<T | null | undefined>(undefined);
  /** Se emite al elegir una opción, después de actualizar el formulario (reemplaza al `(change)` del select). */
  readonly selectionChange = output<T | null>();

  protected readonly listboxId = `option-select-${++nextOptionSelectId}`;
  protected readonly open = signal(false);
  protected readonly openUp = signal(false);
  protected readonly activeIndex = signal(-1);
  protected readonly value = linkedSignal<T | null>(() => this.current() ?? null);
  private readonly formDisabled = signal(false);
  protected readonly isDisabled = computed(() => this.disabled() || this.formDisabled());
  protected readonly selectedIndex = computed(() =>
    this.options().findIndex((option) => Object.is(option.value, this.value()))
  );
  /** Sin valor real ('', null o 0, como "Selecciona" / "Sin vía"): se muestra con estilo de placeholder. */
  protected readonly isEmpty = computed(() => {
    const value = this.value();
    return this.selectedIndex() < 0 || value === null || value === '' || value === 0;
  });
  protected readonly selectedLabel = computed(() => this.options()[this.selectedIndex()]?.label ?? this.placeholder());
  private readonly optionButtons = viewChildren<ElementRef<HTMLButtonElement>>('optionButton');

  private onChange: (value: T | null) => void = () => {};
  private onTouched: () => void = () => {};

  writeValue(value: T | null): void {
    this.value.set(value ?? null);
  }

  registerOnChange(fn: (value: T | null) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.formDisabled.set(isDisabled);
    if (isDisabled) this.close(false);
  }

  protected toggle(): void {
    if (this.open()) {
      this.close(true);
    } else {
      this.openMenu();
    }
  }

  protected choose(option: OptionSelectItem<T>): void {
    if (option.disabled || this.isDisabled()) return;
    if (!Object.is(option.value, this.value())) {
      this.value.set(option.value);
      this.onChange(option.value);
      this.selectionChange.emit(option.value);
    }
    this.close(true);
  }

  protected onTriggerKeydown(event: KeyboardEvent): void {
    if (this.isDisabled()) return;
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      this.openMenu();
    } else if (event.key === 'Escape' && this.open()) {
      event.preventDefault();
      event.stopPropagation();
      this.close(true);
    }
  }

  protected onMenuKeydown(event: KeyboardEvent): void {
    const enabled = this.options()
      .map((option, index) => (option.disabled ? -1 : index))
      .filter((index) => index >= 0);
    if (!enabled.length) return;
    const position = enabled.indexOf(this.activeIndex());
    switch (event.key) {
      case 'ArrowDown':
        event.preventDefault();
        this.focusOption(enabled[Math.min(enabled.length - 1, position + 1)]);
        break;
      case 'ArrowUp':
        event.preventDefault();
        this.focusOption(enabled[Math.max(0, position - 1)]);
        break;
      case 'Home':
        event.preventDefault();
        this.focusOption(enabled[0]);
        break;
      case 'End':
        event.preventDefault();
        this.focusOption(enabled[enabled.length - 1]);
        break;
      case 'Escape':
        event.preventDefault();
        // El drawer también cierra con Escape: aquí solo se cierra la lista.
        event.stopPropagation();
        this.close(true);
        break;
      case 'Tab':
        this.close(false);
        break;
    }
  }

  @HostListener('document:pointerdown', ['$event'])
  protected onDocumentPointerDown(event: PointerEvent): void {
    if (this.open() && !this.host.nativeElement.contains(event.target as Node)) {
      this.close(false);
    }
  }

  private openMenu(): void {
    if (this.isDisabled() || this.open()) return;
    const rect = this.host.nativeElement.getBoundingClientRect();
    const view = this.host.nativeElement.ownerDocument.defaultView;
    const spaceBelow = (view?.innerHeight ?? 0) - rect.bottom;
    // 16rem de lista + margen: si no entra abajo y hay más espacio arriba, se abre hacia arriba.
    this.openUp.set(spaceBelow < 280 && rect.top > spaceBelow);
    this.open.set(true);
    const start = this.selectedIndex() >= 0 ? this.selectedIndex() : this.options().findIndex((option) => !option.disabled);
    // Las opciones se dibujan en el siguiente render: recién ahí pueden recibir el foco.
    afterNextRender(() => this.focusOption(start), { injector: this.injector });
  }

  private close(returnFocus: boolean): void {
    if (!this.open()) return;
    this.open.set(false);
    this.activeIndex.set(-1);
    this.onTouched();
    if (returnFocus) {
      this.host.nativeElement.querySelector<HTMLButtonElement>('.option-select__trigger')?.focus();
    }
  }

  private focusOption(index: number): void {
    if (index < 0) return;
    this.activeIndex.set(index);
    this.optionButtons()[index]?.nativeElement.focus();
  }
}
