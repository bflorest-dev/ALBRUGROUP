import {
  ChangeDetectionStrategy,
  Component,
  EventEmitter,
  Input,
  Output,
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
import { PasswordModule } from 'primeng/password';
import { DomainBubbleState, DomainChangeBubbleComponent, esMensajeCambioDominio } from '../domain-change-bubble/domain-change-bubble.component';

@Component({
  selector: 'app-login-card',
  imports: [
    ReactiveFormsModule,
    ButtonModule,
    CardModule,
    IconFieldModule,
    InputIconModule,
    InputTextModule,
    MessageModule,
    PasswordModule,
    DomainChangeBubbleComponent
  ],
  templateUrl: './login-card.component.html',
  styleUrl: './login-card.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class LoginCardComponent implements OnChanges {
  @Input({ required: true }) loginForm!: FormGroup;
  @Input() errorMessage = '';
  @Input() isSubmitting = false;
  @Input() welcomeName = '';

  @Output() formSubmit = new EventEmitter<void>();
  @Output() forgotPassword = new EventEmitter<void>();
  @Output() back = new EventEmitter<void>();

  protected readonly esCambioDominio = esMensajeCambioDominio;
  /** Globo de cambio de dominio: queda abierto hasta un envio exitoso (o un error distinto). */
  protected readonly domainBubble = new DomainBubbleState();

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['errorMessage']) {
      this.domainBubble.update(this.errorMessage, this.loginForm.get('username')?.value);
    }
  }

  /** Solo corrige el campo: el empleado confirma con el boton de enviar. */
  protected useUsername(username: string): void {
    this.loginForm.get('username')?.setValue(username);
  }

}
