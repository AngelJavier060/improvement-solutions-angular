import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router, ActivatedRoute } from '@angular/router';
import { trigger, state, style, transition, animate } from '@angular/animations';
import { InventoryAlertService } from '../../../services/inventory-alert.service';
import { AuthService } from '../../../core/services/auth.service';
import { BusinessService } from '../../../services/business.service';
import { TalentoHumanoThemeService, ThTheme } from '../../dashboard/usuario/talento-humano/services/talento-humano-theme.service';
import { catchError, of, Subscription } from 'rxjs';

@Component({
  selector: 'app-inventario-layout',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './inventario-layout.component.html',
  styleUrls: ['./inventario-layout.component.scss'],
  animations: [
    trigger('slideDown', [
      transition(':enter', [
        style({ height: 0, opacity: 0, overflow: 'hidden' }),
        animate('200ms ease-out', style({ height: '*', opacity: 1 }))
      ]),
      transition(':leave', [
        style({ height: '*', opacity: 1, overflow: 'hidden' }),
        animate('200ms ease-in', style({ height: 0, opacity: 0 }))
      ])
    ])
  ]
})
export class InventarioLayoutComponent implements OnInit, OnDestroy {
  ruc: string = '';
  collapsed: boolean = false;
  companyName: string = '';
  companyLogoUrl: string | null = null;
  companyInitials = '';
  isConsulta = false;
  canWrite = true;
  theme: ThTheme = 'light';
  private themeSub?: Subscription;

  /** Rutas de menú que implican escritura (ocultas para Usuario consulta) */
  private readonly writeRoutes = new Set([
    'nueva-entrada',
    'nueva-salida',
    'cambios-reemplazos',
    'devoluciones',
    'prestamos',
    'ajustes',
    'traslados'
  ]);

  private allMenuSections: Array<{
    label: string;
    icon: string;
    route?: string;
    type: 'single' | 'group';
    expanded?: boolean;
    items?: Array<{
      label: string;
      icon: string;
      route: string;
      badge?: number;
      badgeColor?: 'danger' | 'warning';
    }>;
  }> = [
    {
      label: 'Dashboard',
      icon: 'fas fa-home',
      route: 'dashboard',
      type: 'single'
    },
    {
      label: 'INVENTARIO',
      icon: 'fas fa-warehouse',
      type: 'group',
      expanded: true,
      items: [
        { label: 'Catálogo (EPP / Herramientas)', icon: 'fas fa-book', route: 'catalogo-productos' },
        { label: 'Stock Actual', icon: 'fas fa-boxes', route: 'stock-actual' },
        { label: 'Buscar Producto', icon: 'fas fa-search', route: 'buscar-producto' }
      ]
    },
    {
      label: 'ENTRADAS',
      icon: 'fas fa-arrow-down',
      type: 'group',
      expanded: true,
      items: [
        { label: 'Nueva Entrada', icon: 'fas fa-plus', route: 'nueva-entrada' },
        { label: 'Historial de Entradas', icon: 'fas fa-list', route: 'historial-entradas' }
      ]
    },
    {
      label: 'SALIDAS',
      icon: 'fas fa-arrow-up',
      type: 'group',
      expanded: true,
      items: [
        { label: 'Nueva Salida', icon: 'fas fa-minus', route: 'nueva-salida' },
        { label: 'Historial de Salidas', icon: 'fas fa-list-alt', route: 'historial-salidas' }
      ]
    },
    {
      label: 'GESTIÓN ESPECIAL',
      icon: 'fas fa-cogs',
      type: 'group',
      expanded: false,
      items: [
        { label: 'Cambios/Reemplazos', icon: 'fas fa-exchange-alt', route: 'cambios-reemplazos' },
        { label: 'Devoluciones', icon: 'fas fa-undo', route: 'devoluciones' },
        { label: 'Préstamos', icon: 'fas fa-handshake', route: 'prestamos', badge: 0 },
        { label: 'Ajustes', icon: 'fas fa-sliders-h', route: 'ajustes' },
        { label: 'Traslados', icon: 'fas fa-truck', route: 'traslados' }
      ]
    },
    {
      label: 'REPORTES',
      icon: 'fas fa-chart-bar',
      type: 'group',
      expanded: false,
      items: [
        { label: 'General', icon: 'fas fa-chart-line', route: 'reportes-general' },
        { label: 'Kardex', icon: 'fas fa-file-alt', route: 'reportes-kardex' },
        { label: 'Asignaciones por Persona', icon: 'fas fa-user-check', route: 'asignaciones-persona' },
        { label: 'Alertas', icon: 'fas fa-exclamation-triangle', route: 'reportes-alertas', badge: 0, badgeColor: 'danger' as const },
        { label: 'Financiero', icon: 'fas fa-dollar-sign', route: 'reportes-financiero' }
      ]
    }
  ];

  menuSections: typeof this.allMenuSections = [];

  constructor(
    private router: Router,
    private route: ActivatedRoute,
    private alertService: InventoryAlertService,
    private authService: AuthService,
    private businessService: BusinessService,
    private themeService: TalentoHumanoThemeService
  ) {}

  ngOnInit(): void {
    this.canWrite = this.authService.canWrite();
    this.isConsulta = this.authService.isConsultaUser();
    this.menuSections = this.buildMenuSections();
    this.ruc = this.route.snapshot.params['ruc'] || '';
    this.theme = this.themeService.current;
    this.themeSub = this.themeService.theme$.subscribe(theme => this.theme = theme);
    this.loadCompany();
    this.loadAlertBadges();
  }

  ngOnDestroy(): void {
    this.themeSub?.unsubscribe();
  }

  setTheme(theme: ThTheme): void {
    this.themeService.set(theme);
  }

  private loadCompany(): void {
    if (!this.ruc) return;
    this.businessService.getByRuc(this.ruc).subscribe({
      next: (b) => {
        this.companyName = (b?.name || '').trim();
        this.companyInitials = this.initialsOf(this.companyName);
        this.companyLogoUrl = this.resolveLogo(b?.logo || '');
      },
      error: () => {
        this.companyName = '';
        this.companyInitials = '';
        this.companyLogoUrl = null;
      }
    });
  }

  private initialsOf(name: string): string {
    const parts = name.split(/\s+/).filter(Boolean).slice(0, 2);
    return parts.map(p => p.charAt(0).toUpperCase()).join('');
  }

  private resolveLogo(raw: string): string | null {
    const value = (raw || '').trim();
    if (!value) return null;
    if (/^https?:\/\//i.test(value)) return value;
    if (value.startsWith('/api/')) return value;
    if (value.startsWith('logos/')) return `/api/files/${value}`;
    if (value.startsWith('uploads/')) return `/api/files/${value.replace(/^uploads\//, '')}`;
    return `/api/files/logos/${value}`;
  }

  onLogoError(): void {
    this.companyLogoUrl = null;
  }

  private buildMenuSections(): typeof this.allMenuSections {
    if (this.canWrite) {
      return this.allMenuSections.map(s => ({
        ...s,
        items: s.items ? [...s.items] : undefined
      }));
    }
    return this.allMenuSections
      .map(section => {
        if (section.type !== 'group' || !section.items) {
          return { ...section };
        }
        const items = section.items.filter(i => !this.writeRoutes.has(i.route));
        return { ...section, items: [...items] };
      })
      .filter(section => section.type === 'single' || (section.items && section.items.length > 0));
  }

  loadAlertBadges(): void {
    if (!this.ruc) return;
    this.alertService.getAlerts(this.ruc).pipe(catchError(() => of(null))).subscribe(alerts => {
      if (!alerts) return;
      // Update Préstamos badge
      const gestionSection = this.menuSections.find(s => s.label === 'GESTIÓN ESPECIAL');
      if (gestionSection?.items) {
        const loanItem = gestionSection.items.find(i => i.route === 'prestamos');
        if (loanItem) loanItem.badge = alerts.prestamosVencidos?.length ?? 0;
      }
      // Update Alertas badge
      const reportesSection = this.menuSections.find(s => s.label === 'REPORTES');
      if (reportesSection?.items) {
        const alertItem = reportesSection.items.find(i => i.route === 'reportes-alertas');
        if (alertItem) alertItem.badge = alerts.totalAlertas ?? 0;
      }
    });
  }

  toggleSidebar(): void {
    this.collapsed = !this.collapsed;
  }

  toggleSection(section: any): void {
    if (section.type === 'group') {
      section.expanded = !section.expanded;
    }
  }

  navigateTo(route: string): void {
    const fullRoute = `/usuario/${this.ruc}/inventario/${route}`;
    this.router.navigate([fullRoute]);
  }

  isActive(route: string): boolean {
    return this.router.url.includes(route);
  }

  goBack(): void {
    this.router.navigate([`/usuario/${this.ruc}/welcome`]);
  }
}
