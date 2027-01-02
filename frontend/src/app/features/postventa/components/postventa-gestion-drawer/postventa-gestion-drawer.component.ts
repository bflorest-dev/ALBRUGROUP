import { ChangeDetectionStrategy, Component, DestroyRef, HostListener, effect, inject, signal } from '@angular/core';
import { ButtonModule } from 'primeng/button';
import { SelectModule } from 'primeng/select';
import { SkeletonModule } from 'primeng/skeleton';
import { FormsModule } from '@angular/forms';
import { PhoneActionButtonComponent } from '../../../../shared/components/phone-action-button/phone-action-button.component';
import { PostventaWorkspaceFacade } from '../../facades/postventa-workspace.facade';
import { display, semColor as semColorFn, semLabel as semLabelFn } from '../../models/postventa.vm';
import { PostventaPlataformaPanelComponent } from '../postventa-plataforma-panel/postventa-plataforma-panel.component';
import { PostventaFacturacionPanelComponent } from '../postventa-facturacion-panel/postventa-facturacion-panel.component';
import { PostventaEncuestaPanelComponent } from '../postventa-encuesta-panel/postventa-encuesta-panel.component';
import { PostventaHistorialPanelComponent } from '../postventa-historial-panel/postventa-historial-panel.component';
import { PostventaTipificacionBarComponent } from '../postventa-tipificacion-bar/postventa-tipificacion-bar.component';
import { LeadPostventaBandejaResponse } from '../../services/postventa-lead.service';

@Component({
  selector: 'app-postventa-gestion-drawer',
  imports: [
    ButtonModule,
    SelectModule,
    SkeletonModule,
    FormsModule,
    PhoneActionButtonComponent,
    PostventaPlataformaPanelComponent,
    PostventaFacturacionPanelComponent,
    PostventaEncuestaPanelComponent,
    PostventaHistorialPanelComponent,
    PostventaTipificacionBarComponent
  ],
  templateUrl: './postventa-gestion-drawer.component.html',
  styleUrl: './postventa-gestion-drawer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PostventaGestionDrawerComponent {
  protected readonly facade = inject(PostventaWorkspaceFacade);
  protected readonly activeTab = signal<string>('plataforma');
  protected readonly summaryOpen = signal(true);
  protected readonly editingCorte = signal(false);
  protected readonly corteMes = signal('');
  protected readonly corteNumero = signal(1);
  protected readonly editingPromoPreventa = signal(false);
  protected readonly editingPromoPostventa = signal(false);
  protected readonly selectedPromoPreventaId = signal<number | null>(null);
  protected readonly selectedPromoPostventaId = signal<number | null>(null);
  protected readonly skeletonRows = Array.from({ length: 6 });
  private readonly destroyRef = inject(DestroyRef);
  private handledLeadId = -1;

  constructor() {
    effect(() => {
      const lead = this.facade.selectedLead();
      if (!lead || lead.idLead === this.handledLeadId) return;
      this.handledLeadId = lead.idLead;
      this.activeTab.set(this.facade.consultaOnly() ? 'factura' : 'plataforma');
      this.editingCorte.set(false);
      this.editingPromoPreventa.set(false);
      this.editingPromoPostventa.set(false);
      if (lead.mesCorteBase) {
        this.corteMes.set(lead.mesCorteBase.slice(0, 7));
        this.corteNumero.set(lead.numeroCorteBase ?? 1);
      }
    });

    effect(() => {
      const open = this.facade.drawerOpen();
      document.body.style.overflow = open ? 'hidden' : '';
      document.body.classList.toggle('venta-drawer-v2-open', open);
    });

    this.destroyRef.onDestroy(() => {
      document.body.style.overflow = '';
      document.body.classList.remove('venta-drawer-v2-open');
    });
  }

  @HostListener('document:keydown.escape')
  protected onEscape(): void {
    if (this.facade.drawerOpen()) {
      this.facade.requestCloseDrawer();
    }
  }

  protected display(value: unknown): string {
    return display(value);
  }

  protected isClaroProvider(provider?: string | null): boolean {
    return provider?.trim().toUpperCase() === 'CLARO';
  }

  protected semColor(value: unknown): string {
    return semColorFn(value);
  }

  protected semLabel(value: unknown): string {
    return semLabelFn(value);
  }

  protected formatPrice(value: unknown): string {
    if (value === null || value === undefined) return '—';
    const n = Number(value);
    return isNaN(n) ? String(value) : `S/ ${n.toFixed(2)}`;
  }

  protected corteLabel(lead: LeadPostventaBandejaResponse): string {
    if (this.facade.mostrarExpediente()) return lead.ciclo == null ? 'Sin ciclo' : `Ciclo ${lead.ciclo}`;
    if (!lead.mesCorteBase) return '—';
    const month = Number(lead.mesCorteBase.slice(5, 7));
    const monthLabel = ['ENE', 'FEB', 'MAR', 'ABR', 'MAY', 'JUN', 'JUL', 'AGO', 'SEP', 'OCT', 'NOV', 'DIC'][month - 1];
    return `${monthLabel ?? lead.mesCorteBase.slice(5, 7)} ${lead.numeroCorteBase ?? 1}`;
  }

  protected async guardarCorte(): Promise<void> {
    const mes = this.corteMes();
    if (!mes) return;
    const ok = await this.facade.cambiarCorteLead({
      mesCorteBase: mes + '-01',
      numeroCorteBase: this.corteNumero()
    });
    if (ok) this.editingCorte.set(false);
  }

  protected toggleEditPromoPreventa(): void {
    const opening = !this.editingPromoPreventa();
    this.editingPromoPreventa.set(opening);
    if (opening) {
      this.selectedPromoPreventaId.set(this.facade.promoPreventa()?.id ?? null);
    }
  }

  protected toggleEditPromoPostventa(): void {
    const opening = !this.editingPromoPostventa();
    this.editingPromoPostventa.set(opening);
    if (opening) {
      this.selectedPromoPostventaId.set(this.facade.promoPostventa()?.id ?? null);
    }
  }

  protected async guardarPromoPreventa(): Promise<void> {
    const ok = await this.facade.asignarPromocion(this.selectedPromoPreventaId(), 'PREVENTA');
    if (ok) this.editingPromoPreventa.set(false);
  }

  protected async guardarPromoPostventa(): Promise<void> {
    const ok = await this.facade.asignarPromocion(this.selectedPromoPostventaId(), 'POSTVENTA');
    if (ok) this.editingPromoPostventa.set(false);
  }

  protected pendingExpedienteConfirm = false;

  protected onExpedienteSelectChange(event: Event): void {
    const select = event.target as HTMLSelectElement;
    const lead = this.facade.selectedLead();
    if (select.value === 'AUDIO_CONFORME') {
      select.value = lead?.estadoExpediente ?? 'EXPEDIENTE_PENDIENTE';
      this.pendingExpedienteConfirm = true;
      return;
    }
    this.pendingExpedienteConfirm = false;
    this.facade.actualizarEstadoExpediente(select.value);
  }

  protected confirmExpediente(): void {
    this.pendingExpedienteConfirm = false;
    this.facade.actualizarEstadoExpediente('AUDIO_CONFORME');
  }

  protected cancelExpediente(): void {
    this.pendingExpedienteConfirm = false;
  }
}
