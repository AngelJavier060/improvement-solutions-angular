import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges, ViewEncapsulation } from '@angular/core';
import { CommonModule } from '@angular/common';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { Vehicle } from '../../../../../models/vehicle.model';
import { Business } from '../../../../../models/business.model';
import { FichaTipoProfile } from '../nueva-ficha/ficha-tipo-profile.util';
import { FleetDocumentationService } from '../../../../../services/fleet-documentation.service';
import {
  buildExecutiveView,
  buildFichaChecks,
  buildFichaDocNumber,
  buildHeroKpis,
  buildHeroSubtitle,
  buildHeroTitle,
  complianceStatusUi,
  dash,
  FichaCheckItem,
  FichaDocRow,
  FichaExecutiveView,
  FichaKpi,
  interiorPhotoLabel,
  profileTitle,
  resolveLogoUrl,
  resolveVehicleProfile,
  statusBadgeLabel
} from './ficha-tecnica-view.util';

@Component({
  selector: 'app-ficha-tecnica-viewer',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './ficha-tecnica-viewer.component.html',
  styleUrls: ['./ficha-tecnica-viewer.component.scss'],
  encapsulation: ViewEncapsulation.None
})
export class FichaTecnicaViewerComponent implements OnChanges {
  @Input() vehicle: Vehicle | null = null;
  @Input() business: Business | null = null;
  @Input() businessRuc = '';
  @Input() loading = false;
  @Output() closed = new EventEmitter<void>();

  profile: FichaTipoProfile = 'vehiculo';
  executive: FichaExecutiveView | null = null;
  heroKpis: FichaKpi[] = [];
  checks: { title: string; items: FichaCheckItem[] } | null = null;
  documentRows: FichaDocRow[] = [];
  chassisSvg: SafeHtml | null = null;

  constructor(
    private sanitizer: DomSanitizer,
    private docService: FleetDocumentationService
  ) {}

  ngOnChanges(_changes: SimpleChanges): void {
    if (!this.vehicle) {
      this.executive = null;
      this.checks = null;
      this.heroKpis = [];
      this.documentRows = [];
      this.chassisSvg = null;
      this.profile = 'vehiculo';
      return;
    }
    this.profile = resolveVehicleProfile(this.vehicle);
    this.executive = buildExecutiveView(this.vehicle, this.profile);
    this.heroKpis = buildHeroKpis(this.vehicle, this.profile);
    this.checks = buildFichaChecks(this.vehicle, this.profile);
    if (this.executive.chassis?.svg) {
      this.chassisSvg = this.sanitizer.bypassSecurityTrustHtml(this.executive.chassis.svg);
    } else {
      this.chassisSvg = null;
    }
    this.loadDocuments();
  }

  private loadDocuments(): void {
    if (!this.vehicle?.id || !this.businessRuc) {
      this.documentRows = [];
      return;
    }
    this.docService.initForRuc(this.businessRuc);
    const docs = this.docService.getCurrentDocuments(this.vehicle.id).slice(0, 8);
    this.documentRows = docs.map(d => {
      const ui = complianceStatusUi(this.docService.complianceStatusForDoc(d));
      return {
        label: (d.typeLabel || d.typeCode || 'Documento').toUpperCase(),
        statusLabel: ui.label,
        statusClass: ui.className,
        dateLabel: d.expiryDate ? this.formatDocDate(d.expiryDate) : '—'
      };
    });
  }

  private formatDocDate(iso: string): string {
    const d = new Date(iso + 'T12:00:00');
    if (isNaN(d.getTime())) return iso;
    return d.toLocaleDateString('es-EC');
  }

  get companyName(): string {
    return this.business?.name || this.businessRuc || 'Empresa';
  }

  get companySubtitle(): string {
    const ruc = this.business?.ruc || this.businessRuc;
    return ruc ? `Gestión de activos y mantenimiento · RUC ${ruc}` : 'Gestión de activos y mantenimiento';
  }

  get companyLogo(): string {
    return resolveLogoUrl(this.business?.logo);
  }

  get profileLabel(): string {
    return profileTitle(this.profile);
  }

  get interiorLabel(): string {
    return interiorPhotoLabel(this.profile);
  }

  get estadoBadge(): string {
    return statusBadgeLabel(this.vehicle?.estadoActivo);
  }

  get heroTitle(): string {
    return this.vehicle ? buildHeroTitle(this.vehicle) : '—';
  }

  get heroSubtitle(): string {
    return this.vehicle ? buildHeroSubtitle(this.vehicle) : '';
  }

  get docNumber(): string {
    return this.vehicle ? buildFichaDocNumber(this.vehicle) : '';
  }

  dash(value: unknown): string {
    return dash(value);
  }

  close(): void {
    this.closed.emit();
  }

  printSheet(): void {
    document.body.classList.add('ficha-print-mode');
    const cleanup = () => {
      document.body.classList.remove('ficha-print-mode');
      window.removeEventListener('afterprint', cleanup);
    };
    window.addEventListener('afterprint', cleanup);
    window.print();
    setTimeout(cleanup, 1500);
  }
}