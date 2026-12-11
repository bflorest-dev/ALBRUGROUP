import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  EventEmitter,
  Input,
  Output,
  viewChild,
  OnChanges,
  SimpleChanges
} from '@angular/core';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { CardModule } from 'primeng/card';
import { IconFieldModule } from 'primeng/iconfield';
import { InputIconModule } from 'primeng/inputicon';
import { InputTextModule } from 'primeng/inputtext';
import { MessageModule } from 'primeng/message';
import { DomainBubbleState, DomainChangeBubbleComponent, esMensajeCambioDominio } from '../domain-change-bubble/domain-change-bubble.component';

@Component({
  selector: 'app-access-check-card',
  imports: [
    ReactiveFormsModule,
    ButtonModule,
    CardModule,
    IconFieldModule,
    InputIconModule,
    InputTextModule,
    MessageModule,
    DomainChangeBubbleComponent
  ],
  templateUrl: './access-check-card.component.html',
  styleUrl: './access-check-card.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AccessCheckCardComponent implements AfterViewInit, OnChanges {
  @Input({ required: true }) accessForm!: FormGroup;
  @Input() errorMessage = '';
  @Input() isSubmitting = false;

  @Output() formSubmit = new EventEmitter<void>();

  protected readonly usernameInput = viewChild<ElementRef<HTMLInputElement>>('usernameInput');

  protected readonly esCambioDominio = esMensajeCambioDominio;
  /** Globo de cambio de dominio: queda abierto hasta un envio exitoso (o un error distinto). */
  protected readonly domainBubble = new DomainBubbleState();

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['errorMessage']) {
      this.domainBubble.update(this.errorMessage, this.accessForm.get('username')?.value);
    }
  }

  /** Solo corrige el campo: el empleado confirma con el boton de enviar. */
  protected useUsername(username: string): void {
    this.accessForm.get('username')?.setValue(username);
  }


  ngAfterViewInit(): void {
    this.usernameInput()?.nativeElement.focus();
  }
}
