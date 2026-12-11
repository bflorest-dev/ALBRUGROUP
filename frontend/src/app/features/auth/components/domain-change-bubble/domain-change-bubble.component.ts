import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';

/** Dominios de usuario por empresa contratista (auth-service: MENSAJE_USERNAME_CAMBIO_DOMINIO). */
const DOMINIOS_EMPRESA = ['albru.pe', 'runa.pe', 'lybtel.pe'] as const;

/**
 * El backend responde este texto cuando el username existe con otro dominio de empresa
 * (reworks/62). Se detecta por su frase fija para mostrar el globo en vez del error generico.
 */
export function esMensajeCambioDominio(message: string | null | undefined): boolean {
  return !!message && message.toLowerCase().includes('cambio al dominio de tu empresa');
}

/**
 * Estado del globo en una tarjeta de auth. Se abre cuando el backend avisa el cambio de dominio
 * y se mantiene mientras el empleado corrige y reenvia (durante la carga el error viene vacio):
 * solo se cierra con otro error distinto o cuando la tarjeta se destruye al pasar de paso.
 */
export class DomainBubbleState {
  /** Username con el que fallo (el del dominio viejo); null = globo cerrado. */
  readonly failedUsername = signal<string | null>(null);

  update(errorMessage: string, currentUsername: string | null | undefined): void {
    if (esMensajeCambioDominio(errorMessage)) {
      this.failedUsername.set((currentUsername ?? '').trim());
    } else if (errorMessage) {
      this.failedUsername.set(null);
    }
  }
}

@Component({
  selector: 'app-domain-change-bubble',
  templateUrl: './domain-change-bubble.component.html',
  styleUrl: './domain-change-bubble.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class DomainChangeBubbleComponent {
  /** Username que el empleado escribio (con el dominio viejo). */
  readonly username = input('');
  /** Emite el username corregido con el dominio elegido (solo rellena el campo). */
  readonly usernameChange = output<string>();

  protected readonly prefix = computed(() => this.username().split('@')[0] ?? '');
  private readonly failedDomain = computed(() => this.username().split('@')[1]?.toLowerCase() ?? '');

  /** No se ofrece el dominio que ya fallo. */
  protected readonly domains = computed(() => DOMINIOS_EMPRESA.filter((domain) => domain !== this.failedDomain()));
  protected readonly picked = signal('');

  protected pick(domain: string): void {
    const prefix = this.prefix();
    if (!prefix) return;
    this.picked.set(domain);
    this.usernameChange.emit(`${prefix}@${domain}`);
  }
}
