import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { Subscription, forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { InventoryAlertService, InventoryAlerts, StockBajoItem } from '../../../../../services/inventory-alert.service';
import { InventoryProductService, InventoryProduct } from '../../../../../services/inventory-product.service';
import { InventoryVariantService } from '../../../../../services/inventory-variant.service';
import { InventoryEntryService, InventoryEntry } from '../../../../../services/inventory-entry.service';
import { InventoryOutputService, InventoryOutput } from '../../../../../services/inventory-output.service';
import { AuthService } from '../../../../../core/services/auth.service';
import { TalentoHumanoThemeService, ThTheme } from '../../../../dashboard/usuario/talento-humano/services/talento-humano-theme.service';

interface WeekBar {
  label: string;
  inQty: number;
  outQty: number;
  inPct: number;
  outPct: number;
}

interface MoveRow {
  kind: 'entrada' | 'salida';
  title: string;
  detail: string;
  qtyLabel: string;
  tone: 'in' | 'out' | 'neutral';
}

interface CatSlice {
  label: string;
  count: number;
  pct: number;
  dash: string;
  offset: number;
}

@Component({
  selector: 'app-inventario-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './inventario-dashboard.component.html',
  styleUrls: ['./inventario-dashboard.component.scss']
})
export class InventarioDashboardComponent implements OnInit, OnDestroy {
  ruc = '';
  loading = false;
  canWrite = true;
  theme: ThTheme = 'light';
  alerts: InventoryAlerts | null = null;
  productCount = 0;
  weekBars: WeekBar[] = [];
  weekIn = 0;
  weekOut = 0;
  categories: CatSlice[] = [];
  moves: MoveRow[] = [];
  stockRows: StockBajoItem[] = [];
  private themeSub?: Subscription;

  constructor(
    private route: ActivatedRoute,
    private alertService: InventoryAlertService,
    private productService: InventoryProductService,
    private variantService: InventoryVariantService,
    private entryService: InventoryEntryService,
    private outputService: InventoryOutputService,
    private authService: AuthService,
    private themeService: TalentoHumanoThemeService
  ) {}

  ngOnInit(): void {
    this.ruc = this.route.parent?.snapshot.params['ruc'] || '';
    this.canWrite = this.authService.canWrite();
    this.theme = this.themeService.current;
    this.themeSub = this.themeService.theme$.subscribe(theme => this.theme = theme);
    this.loadData();
  }

  ngOnDestroy(): void {
    this.themeSub?.unsubscribe();
  }

  get stockBajo(): StockBajoItem[] {
    return this.stockRows;
  }

  loadData(): void {
    if (!this.ruc) return;
    this.loading = true;
    forkJoin({
      products: this.productService.list(this.ruc).pipe(catchError(() => of([] as InventoryProduct[]))),
      alerts: this.alertService.getAlerts(this.ruc).pipe(catchError(() => of(null))),
      entries: this.entryService.list(this.ruc).pipe(catchError(() => of([] as InventoryEntry[]))),
      outputs: this.outputService.list(this.ruc).pipe(catchError(() => of([] as InventoryOutput[])))
    }).subscribe(({ products, alerts, entries, outputs }) => {
      this.loading = false;
      this.alerts = alerts;
      const active = (products || []).filter(p => p.status !== 'INACTIVO' && p.status !== 'DESCONTINUADO');
      this.productCount = active.length;
      this.categories = this.buildCategories(active);
      this.buildWeek(entries || [], outputs || []);
      this.moves = this.buildMoves(entries || [], outputs || []);
      this.stockRows = this.buildLowStock(alerts, entries || [], outputs || []);
      this.applyWarehouseQty(active);
    });
  }

  private applyWarehouseQty(products: InventoryProduct[]): void {
    const calls = products
      .filter(p => p.id != null)
      .map(p => this.variantService.listByProduct(this.ruc, p.id as number).pipe(catchError(() => of([]))));
    if (!calls.length) return;
    forkJoin(calls).subscribe(lists => {
      const byId = new Map<number, number>();
      const byCode = new Map<string, number>();
      for (const list of lists) {
        for (const variant of list || []) {
          const qty = Number(variant.currentQty || 0);
          if (variant.id != null) byId.set(variant.id, qty);
          const code = (variant.code || '').trim().toUpperCase();
          if (code) byCode.set(code, qty);
        }
      }
      this.stockRows = this.stockRows.map(item => {
        const code = (item.variantCode || '').trim().toUpperCase();
        const fromId = byId.has(item.variantId) ? byId.get(item.variantId) : undefined;
        const fromCode = code && byCode.has(code) ? byCode.get(code) : undefined;
        const warehouse = fromId != null ? fromId : fromCode;
        if (warehouse == null) return item;
        const qty = warehouse > 0 ? warehouse : Number(item.currentQty || 0);
        return { ...item, currentQty: qty };
      }).filter(item => Number(item.currentQty) <= Number(item.minQty || 0));
    });
  }

  private buildLowStock(
    alerts: InventoryAlerts | null,
    entries: InventoryEntry[],
    outputs: InventoryOutput[]
  ): StockBajoItem[] {
    const byId = new Map<number, number>();
    const byCode = new Map<string, number>();
    const add = (id: number, code: string, qty: number) => {
      if (id) byId.set(id, (byId.get(id) || 0) + qty);
      const key = (code || '').trim().toUpperCase();
      if (key) byCode.set(key, (byCode.get(key) || 0) + qty);
    };
    for (const entry of entries) {
      if (entry.status !== 'CONFIRMADO') continue;
      for (const detail of entry.details || []) {
        const row = detail as InventoryEntry['details'][number] & { variant?: { id?: number; code?: string } };
        add(Number(row.variantId || row.variant?.id || 0), row.variantCode || row.variant?.code || '', Number(row.quantity || 0));
      }
    }
    for (const output of outputs) {
      if (output.status !== 'CONFIRMADO') continue;
      for (const detail of output.details || []) {
        add(Number(detail.variantId || 0), detail.variantCode || '', -Number(detail.quantity || 0));
      }
    }
    return (alerts?.stockBajo || []).map(item => {
      const code = (item.variantCode || '').trim().toUpperCase();
      const fromId = byId.has(item.variantId) ? byId.get(item.variantId) : undefined;
      const fromCode = code && byCode.has(code) ? byCode.get(code) : undefined;
      const stored = Number(item.currentQty || 0);
      const fromDocs = fromId != null ? fromId : fromCode;
      const qty = fromDocs != null ? fromDocs : stored;
      return { ...item, currentQty: qty < 0 ? 0 : qty };
    }).filter(item => Number(item.currentQty) <= Number(item.minQty || 0));
  }

  private buildCategories(products: InventoryProduct[]): CatSlice[] {
    const counts = { EPP: 0, HERRAMIENTA: 0, PIEZA: 0 };
    for (const p of products) {
      const kind = p.productKind;
      if (kind === 'EPP' || kind === 'HERRAMIENTA' || kind === 'PIEZA') counts[kind] += 1;
    }
    const total = counts.EPP + counts.HERRAMIENTA + counts.PIEZA;
    const circ = 301.59;
    const rows: Array<{ label: string; count: number }> = [
      { label: 'EPP', count: counts.EPP },
      { label: 'Herramientas', count: counts.HERRAMIENTA },
      { label: 'Piezas', count: counts.PIEZA }
    ];
    let acc = 0;
    return rows.map(row => {
      const len = total ? (row.count / total) * circ : 0;
      const slice: CatSlice = {
        label: row.label,
        count: row.count,
        pct: total ? Math.round((row.count / total) * 100) : 0,
        dash: `${len} ${circ - len}`,
        offset: -acc
      };
      acc += len;
      return slice;
    });
  }

  private buildWeek(entries: InventoryEntry[], outputs: InventoryOutput[]): void {
    const days: WeekBar[] = [];
    const names = ['Dom', 'Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb'];
    const today = new Date();
    today.setHours(12, 0, 0, 0);
    for (let i = 6; i >= 0; i--) {
      const d = new Date(today);
      d.setDate(today.getDate() - i);
      const key = this.iso(d);
      const inQty = this.sumQty(entries.filter(e => this.sameDay(e.entryDate, key) && e.status !== 'ANULADO'));
      const outQty = this.sumQty(outputs.filter(o => this.sameDay(o.outputDate, key) && o.status !== 'ANULADO'));
      days.push({ label: names[d.getDay()], inQty, outQty, inPct: 0, outPct: 0 });
    }
    const max = Math.max(1, ...days.map(d => Math.max(d.inQty, d.outQty)));
    this.weekBars = days.map(d => ({
      ...d,
      inPct: Math.round((d.inQty / max) * 100),
      outPct: Math.round((d.outQty / max) * 100)
    }));
    this.weekIn = days.reduce((s, d) => s + d.inQty, 0);
    this.weekOut = days.reduce((s, d) => s + d.outQty, 0);
  }

  private buildMoves(entries: InventoryEntry[], outputs: InventoryOutput[]): MoveRow[] {
    const rows: Array<MoveRow & { time: number }> = [];
    for (const e of entries) {
      if (e.status === 'ANULADO') continue;
      const qty = this.sumQty([e]);
      rows.push({
        kind: 'entrada',
        title: this.lineTitle(e.details, e.entryNumber),
        detail: `Entrada · ${e.entryType || 'Registro'} · ${this.whenLabel(e.entryDate)}`,
        qtyLabel: `+${qty} u.`,
        tone: 'in',
        time: this.timeOf(e.entryDate)
      });
    }
    for (const o of outputs) {
      if (o.status === 'ANULADO') continue;
      const qty = this.sumQty([o]);
      const loan = o.outputType === 'PRESTAMO';
      rows.push({
        kind: 'salida',
        title: this.lineTitle(o.details, o.outputNumber),
        detail: `${loan ? 'Préstamo' : 'Salida'} · ${o.outputType || 'Registro'} · ${this.whenLabel(o.outputDate)}`,
        qtyLabel: loan ? `${qty} u.` : `-${qty} u.`,
        tone: loan ? 'neutral' : 'out',
        time: this.timeOf(o.outputDate)
      });
    }
    return rows.sort((a, b) => b.time - a.time).slice(0, 6);
  }

  private lineTitle(details: Array<{ productName?: string; variantCode?: string }> | undefined, fallback: string): string {
    const first = details?.[0];
    return (first?.productName || first?.variantCode || fallback || 'Movimiento').toString();
  }

  private sumQty(rows: Array<{ details?: Array<{ quantity?: number }> }>): number {
    let total = 0;
    for (const row of rows) {
      for (const d of row.details || []) total += Number(d.quantity || 0);
    }
    return total;
  }

  private iso(d: Date): string {
    const m = `${d.getMonth() + 1}`.padStart(2, '0');
    const day = `${d.getDate()}`.padStart(2, '0');
    return `${d.getFullYear()}-${m}-${day}`;
  }

  private sameDay(value: string | undefined, key: string): boolean {
    return String(value || '').slice(0, 10) === key;
  }

  private timeOf(value: string | undefined): number {
    const t = Date.parse(String(value || '').slice(0, 10) + 'T12:00:00');
    return Number.isNaN(t) ? 0 : t;
  }

  private whenLabel(value: string | undefined): string {
    const key = String(value || '').slice(0, 10);
    if (!key) return 'Sin fecha';
    const today = this.iso(new Date());
    const y = new Date();
    y.setDate(y.getDate() - 1);
    if (key === today) return 'Hoy';
    if (key === this.iso(y)) return 'Ayer';
    return key;
  }
}
