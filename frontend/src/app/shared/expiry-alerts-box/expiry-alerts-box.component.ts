import { Component, Input, OnChanges } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { BusinessService } from '../../services/business.service';
import { ExpiryToastService } from '../expiry-toast/expiry-toast.service';

@Component({
  selector: 'app-expiry-alerts-box',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './expiry-alerts-box.component.html',
  styleUrls: ['./expiry-alerts-box.component.scss']
})
export class ExpiryAlertsBoxComponent implements OnChanges {
  @Input() businessId: number | null = null;
  @Input() canConfigure = false;

  loading = false;
  saving = false;
  error = '';
  savedMsg = '';
  items: any[] = [];
  enabled = true;
  notifyTimes = 1;
  notifyHours: string[] = ['08:00'];
  private fullConfig: any = null;

  readonly hourChoices: string[] = Array.from({ length: 24 }, (_, h) =>
    `${String(h).padStart(2, '0')}:00`);

  constructor(
    private businessService: BusinessService,
    public expiryToast: ExpiryToastService
  ) {}

  ngOnChanges(): void {
    this.load();
  }

  get count(): number {
    return this.items.length;
  }

  daysLabel(days: number): string {
    if (days === 0) return 'Caducado';
    if (days < 0) return 'Caducado';
    return `${days} día(s)`;
  }

  onTimesChange(): void {
    const n = Number(this.notifyTimes) || 1;
    this.notifyTimes = Math.min(3, Math.max(1, n));
    const next = [...this.notifyHours];
    const defaults = ['08:00', '12:00', '16:00'];
    while (next.length < this.notifyTimes) {
      const fill = defaults[next.length] || '18:00';
      next.push(next.includes(fill) ? '18:00' : fill);
    }
    this.notifyHours = next.slice(0, this.notifyTimes);
  }

  saveSchedule(): void {
    if (!this.businessId || !this.canConfigure) return;
    this.onTimesChange();
    this.saving = true;
    this.error = '';
    this.savedMsg = '';
    const body = {
      ...(this.fullConfig || {}),
      enabled: this.enabled,
      notifyTimes: this.notifyTimes,
      notifyHours: this.notifyHours
    };
    this.businessService.updateExpiryAlertConfig(this.businessId, body).subscribe({
      next: (saved) => {
        this.fullConfig = saved || body;
        this.saving = false;
        this.savedMsg = 'Horas guardadas para esta empresa.';
      },
      error: () => {
        this.saving = false;
        this.error = 'No se pudo guardar el horario. Solo el administrador de la empresa puede cambiarlo.';
      }
    });
  }

  private load(): void {
    if (!this.businessId) return;
    this.loading = true;
    this.error = '';
    if (!this.canConfigure) {
      this.loadItems();
      return;
    }
    this.businessService.getExpiryAlertConfig(this.businessId).subscribe({
      next: (cfg) => {
        this.fullConfig = cfg || {};
        this.enabled = cfg?.enabled !== false;
        this.notifyTimes = cfg?.notifyTimes || 1;
        this.notifyHours = Array.isArray(cfg?.notifyHours) && cfg.notifyHours.length
          ? cfg.notifyHours.slice(0, 3)
          : ['08:00'];
        this.notifyTimes = Math.min(3, Math.max(1, this.notifyHours.length || this.notifyTimes));
        this.loadItems();
      },
      error: () => {
        this.fullConfig = null;
        this.loadItems();
      }
    });
  }

  private loadItems(): void {
    if (!this.businessId) return;
    this.businessService.inboxExpiryAlerts(this.businessId).subscribe({
      next: (res) => {
        this.items = Array.isArray(res?.items) ? res.items : [];
        if (res?.notifyTimes) this.notifyTimes = res.notifyTimes;
        if (Array.isArray(res?.notifyHours) && res.notifyHours.length) {
          this.notifyHours = res.notifyHours.slice(0, 3);
        }
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.items = [];
        this.error = 'No se pudieron cargar los avisos de esta empresa.';
      }
    });
  }
}
