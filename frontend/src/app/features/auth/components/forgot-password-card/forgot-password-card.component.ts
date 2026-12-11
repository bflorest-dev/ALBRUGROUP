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
import { CredencialesResponse } from '../../../../shared/models/auth/credenciales-response';

@Component({
  selector: 'app-forgot-password-card',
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
  templateUrl: './forgot-password-card.component.html',
  styleUrl: './forgot-password-card.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ForgotPasswordCardComponent implements AfterViewInit, OnChanges {
  @Input({ required: true }) forgotPasswordForm!: FormGroup;
  @Input() errorMessage = '';
  @Input() isSubmitting = false;
  @Input() generatedCredentials: CredencialesResponse | null = null;
  @Input() copyFeedbackMessage = '';
  @Input() copyFeedbackSeverity: 'success' | 'error' = 'success';

  @Output() formSubmit = new EventEmitter<void>();
  @Output() copyPassword = new EventEmitter<string>();
  @Output() continueToLogin = new EventEmitter<void>();
  @Output() back = new EventEmitter<void>();

  protected readonly emailInput = viewChild<ElementRef<HTMLInputElement>>('emailInput');

  protected readonly esCambioDominio = esMensajeCambioDominio;
  /** Globo de cambio de dominio: queda abierto hasta un envio exitoso (o un error distinto). */
  protected readonly domainBubble = new DomainBubbleState();

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['errorMessage']) {
      this.domainBubble.update(this.errorMessage, this.forgotPasswordForm.get('username')?.value);
    }
  }

  /** Solo corrige el campo: el empleado confirma con el boton de enviar. */
  protected useUsername(username: string): void {
    this.forgotPasswordForm.get('username')?.setValue(username);
  }


  ngAfterViewInit(): void {
    this.emailInput()?.nativeElement.focus();
  }
}
