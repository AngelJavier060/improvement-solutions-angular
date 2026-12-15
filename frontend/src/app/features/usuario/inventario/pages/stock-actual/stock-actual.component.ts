import { Component, HostBinding, NgZone, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { ActivatedRoute } from '@angular/router';
import { forkJoin, of, Subscription } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { InventoryVariantService, InventoryStockRow } from '../../../../../services/inventory-variant.service';
import { BusinessService } from '../../../../../services/business.service';
import { InventoryLotService, InventoryLotDto } from '../../../../../services/inventory-lot.service';
import { InventoryCategoryService, InventoryCategory } from '../../../../../services/inventory-category.service';
import {
  InventoryVariantAttributeService,
  VariantAttribute
} from '../../../../../services/inventory-variant-attribute.service';
import { FileService } from '../../../../../services/file.service';
import { TalentoHumanoThemeService, ThTheme } from '../../../../dashboard/usuario/talento-humano/services/talento-humano-theme.service';

interface StockVariantRow {
  variantId: number;
  variantCode: string;
  sizeLabel?: string;
  currentQty: number;
  minQty?: number;
  location?: string;
  brand?: string;
  attrsLabel?: string;
}

interface StockProductGroup {
  productId: number;
  productName: string;
  productCode: string;
  productImage?: string;
  category?: string;
  totalQty: number;
  variantCount: number;
  underMin: boolean;
  variants: StockVariantRow[];
}

@Component({
  selector: 'app-stock-actual',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="stk">
      <header class="stk-top">
        <div class="stk-brand">
          <div class="stk-mark" aria-hidden="true"><i class="fas fa-boxes"></i></div>
          <div>
            <h1>Stock Actual</h1>
            <p>{{ businessName || 'Inventario' }} · Un renglón por producto · total en bodega · detalle por marca y talla al expandir</p>
          </div>
        </div>
        <div class="stk-actions">
          <button type="button" class="stk-btn stk-btn--ghost" (click)="reload()" [disabled]="loading">
            <i class="fas fa-sync-alt" [class.fa-spin]="loading"></i> Actualizar
          </button>
          <button type="button" class="stk-btn stk-btn--primary" (click)="openReport()" [disabled]="loading || pdfBuilding || !groups.length">
            <i class="fas fa-file-pdf"></i> {{ pdfBuilding ? 'Generando…' : 'Ver reporte' }}
          </button>
        </div>
      </header>

      <main class="stk-main">
      <section class="stk-kpis" aria-label="Indicadores de stock">
        <article class="stk-kpi">
          <div>
            <span>Productos</span>
            <strong>{{ filteredGroups.length }} / {{ groups.length }}</strong>
            <small>Ítems en bodega</small>
          </div>
          <i class="fas fa-th-large" aria-hidden="true"></i>
        </article>
        <article class="stk-kpi">
          <div>
            <span>Stock total bodega</span>
            <strong class="is-primary">{{ warehouseQty | number:'1.0-2' }}</strong>
            <small>Unidades disponibles</small>
          </div>
          <i class="fas fa-warehouse is-primary" aria-hidden="true"></i>
        </article>
        <article class="stk-kpi">
          <div>
            <span>Variantes</span>
            <strong>{{ warehouseVariants }}</strong>
            <small>Marcas y tallas registradas</small>
          </div>
          <i class="fas fa-tags" aria-hidden="true"></i>
        </article>
        <article class="stk-kpi stk-kpi--alert">
          <div>
            <span>Sin stock</span>
            <strong>{{ outOfStockCount }}</strong>
            <small>Requieren reposición</small>
          </div>
          <i class="fas fa-exclamation-triangle" aria-hidden="true"></i>
        </article>
      </section>

      <div class="stk-alert" *ngIf="errorMessage">
        <span>{{ errorMessage }}</span>
        <button type="button" (click)="errorMessage = ''" aria-label="Cerrar">×</button>
      </div>

      <section class="stk-card" aria-label="Tabla de stock actual">
        <div class="stk-filters">
          <div class="stk-filters__left">
            <label class="stk-search">
              <i class="fas fa-search" aria-hidden="true"></i>
              <input type="search" [(ngModel)]="searchTerm" (ngModelChange)="applyFilters()"
                placeholder="Buscar por producto, código, marca, talla">
            </label>
            <select [(ngModel)]="selectedCategory" (change)="applyFilters()">
              <option [ngValue]="''">Todas las categorías</option>
              <option *ngFor="let c of categories" [ngValue]="c.name">{{ c.name }}</option>
            </select>
            <label class="stk-check">
              <input type="checkbox" [(ngModel)]="onlyUnderMin" (change)="applyFilters()" id="underMinChk">
              <span>Solo por debajo del mínimo</span>
            </label>
          </div>
          <label class="stk-pagesize">
            <span>Mostrar</span>
            <select [(ngModel)]="pageSize" (change)="goToPage(1)">
              <option [ngValue]="10">10</option>
              <option [ngValue]="25">25</option>
              <option [ngValue]="50">50</option>
              <option [ngValue]="100">100</option>
            </select>
          </label>
        </div>

        <div class="stk-table-wrap">
          <table class="stk-table">
            <colgroup>
              <col class="stk-w-go">
              <col>
              <col class="stk-w-cat">
              <col class="stk-w-var">
              <col class="stk-w-qty">
              <col class="stk-w-state">
              <col class="stk-w-act">
            </colgroup>
            <thead>
              <tr>
                <th></th>
                <th (click)="setSort('productName')" role="button">Producto</th>
                <th>Categoría</th>
                <th class="is-center">Variantes</th>
                <th (click)="setSort('totalQty')" role="button" class="is-end">Stock total</th>
                <th class="is-center">Estado</th>
                <th class="is-end">Detalle</th>
              </tr>
            </thead>
            <tbody>
              <ng-container *ngFor="let g of visibleGroups">
                <tr class="stk-row" [class.stk-row--open]="expandedProducts[g.productId]" (click)="toggleProduct(g)">
                  <td class="is-center">
                    <i class="fas" [class.fa-chevron-right]="!expandedProducts[g.productId]" [class.fa-chevron-down]="expandedProducts[g.productId]"></i>
                  </td>
                  <td>
                    <div class="stk-product">
                      <img *ngIf="g.productImage" [src]="getImageUrl(g.productImage)" [alt]="g.productName">
                      <span *ngIf="!g.productImage" class="stk-product__ph" [class.is-empty]="g.totalQty <= 0"><i class="fas fa-box"></i></span>
                      <div>
                        <strong>{{ g.productName }}</strong>
                        <small>{{ g.productCode }}</small>
                      </div>
                    </div>
                  </td>
                  <td class="stk-muted">{{ g.category || '—' }}</td>
                  <td class="is-center"><span class="stk-count">{{ g.variantCount }}</span></td>
                  <td class="is-end stk-qty" [class.is-empty]="g.totalQty <= 0">{{ g.totalQty | number:'1.0-2' }}</td>
                  <td class="is-center">
                    <span class="stk-state" [class.is-ok]="stockStatus(g) === 'Disponible'" [class.is-low]="stockStatus(g) === 'Stock bajo'" [class.is-empty]="stockStatus(g) === 'Agotado'">
                      {{ stockStatus(g) === 'Agotado' ? 'Sin stock' : stockStatus(g) }}
                    </span>
                  </td>
                  <td class="is-end" (click)="$event.stopPropagation()">
                    <button type="button" class="stk-link" (click)="toggleProduct(g)">
                      <i class="fas fa-list"></i> {{ expandedProducts[g.productId] ? 'Ocultar' : 'Detalle' }}
                    </button>
                  </td>
                </tr>
                <tr *ngIf="expandedProducts[g.productId]" class="stk-detail-row">
                  <td colspan="7">
                    <div class="stk-detail">
                      <div class="stk-detail__title">Detalle por marca / talla · total producto: {{ g.totalQty | number:'1.0-2' }}</div>
                      <table>
                        <thead>
                          <tr>
                            <th>Código variante</th>
                            <th>Marca</th>
                            <th>Talla</th>
                            <th class="is-end">Stock</th>
                            <th class="is-end">Mínimo</th>
                            <th>Ubicación</th>
                            <th></th>
                          </tr>
                        </thead>
                        <tbody>
                          <ng-container *ngFor="let v of g.variants">
                            <tr>
                              <td class="stk-code">{{ v.variantCode }}</td>
                              <td class="stk-brand">
                                {{ v.brand || (attrsLoading[g.productId] ? '…' : '—') }}
                                <small *ngIf="v.attrsLabel">{{ v.attrsLabel }}</small>
                              </td>
                              <td>{{ v.sizeLabel || '—' }}</td>
                              <td class="is-end" [class.is-empty]="v.currentQty <= 0">{{ v.currentQty | number:'1.0-2' }}</td>
                              <td class="is-end stk-muted">{{ v.minQty ?? 0 }}</td>
                              <td>{{ v.location || '—' }}</td>
                              <td class="is-end">
                                <button type="button" class="stk-link" (click)="toggleLots(v)">
                                  <i class="fas fa-layer-group"></i> Lotes
                                </button>
                              </td>
                            </tr>
                            <tr *ngIf="expandedLots[v.variantId]">
                              <td colspan="7" class="stk-lots">
                                <div>Lotes — {{ v.variantCode }}</div>
                                <p *ngIf="!lotOptions[v.variantId]?.length">Sin lotes</p>
                                <table *ngIf="lotOptions[v.variantId]?.length">
                                  <thead>
                                    <tr>
                                      <th>Lote</th><th>Fabricación</th><th>Expira</th><th>Ubicación</th><th class="is-end">Cantidad</th>
                                    </tr>
                                  </thead>
                                  <tbody>
                                    <tr *ngFor="let l of lotOptions[v.variantId]">
                                      <td>{{ l.lotNumber }}</td>
                                      <td>{{ l.manufacturingDate || '—' }}</td>
                                      <td>{{ l.expirationDate || '—' }}</td>
                                      <td>{{ l.warehouseLocation || '—' }}</td>
                                      <td class="is-end">{{ l.currentQty }}</td>
                                    </tr>
                                  </tbody>
                                </table>
                              </td>
                            </tr>
                          </ng-container>
                        </tbody>
                      </table>
                    </div>
                  </td>
                </tr>
              </ng-container>
              <tr *ngIf="!loading && visibleGroups.length === 0">
                <td colspan="7" class="stk-empty"><i class="fas fa-inbox"></i><div>No hay resultados</div></td>
              </tr>
              <tr *ngIf="loading">
                <td colspan="7" class="stk-empty"><i class="fas fa-spinner fa-spin"></i> Cargando inventario…</td>
              </tr>
            </tbody>
          </table>
        </div>
        <footer class="stk-foot">
          <span>Mostrando {{ totalRecords ? startIndex + 1 : 0 }} - {{ endIndex }} de {{ totalRecords }} productos</span>
          <div>
            <button type="button" (click)="prevPage()" [disabled]="pageIndex === 1">Anterior</button>
            <button type="button" (click)="nextPage()" [disabled]="pageIndex * pageSize >= totalRecords">Siguiente</button>
          </div>
        </footer>
      </section>
      </main>
    </div>

    <div class="stock-preview" *ngIf="reportOpen" (click)="closeReport()">
      <div class="stock-preview__panel" (click)="$event.stopPropagation()">
        <div class="stock-preview__bar">
          <strong>Reporte de stock actual</strong>
          <div class="d-flex gap-2">
            <button type="button" class="btn btn-primary btn-sm" (click)="downloadOpenReport()">
              <i class="fas fa-download me-1"></i>Descargar
            </button>
            <button type="button" class="btn btn-outline-secondary btn-sm" (click)="closeReport()">Cerrar</button>
          </div>
        </div>
        <iframe class="stock-preview__frame" [src]="reportUrl" title="Vista del reporte de stock"></iframe>
      </div>
    </div>
  `,
  styles: [`
    :host {
      display: block;
      color-scheme: light;
      --page: #f8fafc;
      --card: #ffffff;
      --low: #f5f3f6;
      --text: #1b1b1e;
      --muted: #44474e;
      --title: #0f172a;
      --primary: #031635;
      --btn: #2563eb;
      --on-btn: #ffffff;
      --line: #c5c6cf;
      --bar: #ffffff;
      --ok: #166534;
      --ok-bg: #dcfce7;
      --warn: #b45309;
      --warn-bg: #fef3c7;
      --alert: #ba1a1a;
      --alert-bg: #ffdad6;
      --link: #2563eb;
      --input: #f5f3f6;
      --hover: #f5f3f6;
    }
    :host.th-theme-dark {
      color-scheme: dark;
      --page: #090d16;
      --card: #131b2e;
      --low: #1b2740;
      --text: #f1f5f9;
      --muted: #94a3b8;
      --title: #ffffff;
      --primary: #38bdf8;
      --btn: #2563eb;
      --on-btn: #ffffff;
      --line: #1f2d47;
      --bar: #0d1322;
      --ok: #34d399;
      --ok-bg: #1b2740;
      --warn: #fbbf24;
      --warn-bg: #1b2740;
      --alert: #fbbf24;
      --alert-bg: #1b2740;
      --link: #38bdf8;
      --input: #0d1322;
      --hover: #1b2740;
    }
    :host.th-theme-panel {
      color-scheme: light;
      --page: #f4f7fb;
      --card: #ffffff;
      --low: #f4f7fb;
      --text: #0f172a;
      --muted: #64748b;
      --title: #0f172a;
      --primary: #1e3a5f;
      --btn: #1e3a5f;
      --on-btn: #ffffff;
      --line: #e6ebf2;
      --bar: #ffffff;
      --ok: #059669;
      --ok-bg: #ecfdf5;
      --warn: #f59e0b;
      --warn-bg: #ffffff;
      --alert: #f59e0b;
      --alert-bg: #ffffff;
      --link: #1e3a5f;
      --input: #ffffff;
      --hover: #f4f7fb;
    }
    .stk { background: var(--page); color: var(--text); min-height: 100%; font-family: 'Segoe UI', sans-serif; }
    .stk-top {
      display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 16px;
      padding: 16px 24px; background: var(--bar); border-bottom: 1px solid var(--line);
    }
    .stk-brand, .stk-actions, .stk-product { display: flex; align-items: center; gap: 12px; }
    .stk-mark {
      width: 40px; height: 40px; border-radius: 12px; background: var(--btn); color: var(--on-btn);
      display: flex; align-items: center; justify-content: center; flex: 0 0 auto;
    }
    .stk-top h1 { margin: 0; font-size: 22px; line-height: 28px; font-weight: 600; color: var(--title); }
    .stk-top p, .stk-kpi small { margin: 2px 0 0; font-size: 12px; color: var(--muted); }
    .stk-btn {
      display: inline-flex; align-items: center; gap: 8px; border-radius: 8px; padding: 8px 14px;
      font-weight: 600; font-size: 14px; cursor: pointer;
    }
    .stk-btn:disabled { opacity: .55; cursor: not-allowed; }
    .stk-btn--ghost { background: var(--card); color: var(--text); border: 1px solid var(--line); }
    .stk-btn--primary { background: var(--btn); color: var(--on-btn); border: 0; }
    .stk-main { padding: 24px; display: flex; flex-direction: column; gap: 24px; }
    .stk-kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 16px; }
    .stk-kpi {
      background: var(--card); border: 1px solid var(--line); border-radius: 16px; padding: 20px;
      display: flex; justify-content: space-between; gap: 12px; min-height: 128px;
    }
    .stk-kpi span { display: block; font-size: 12px; font-weight: 600; color: var(--muted); }
    .stk-kpi strong { display: block; margin-top: 4px; font-size: 28px; line-height: 34px; color: var(--title); }
    .stk-kpi strong.is-primary, .stk-kpi i.is-primary { color: var(--primary); }
    .stk-kpi > i {
      width: 36px; height: 36px; border-radius: 12px; background: var(--low); color: var(--muted);
      display: flex; align-items: center; justify-content: center; flex: 0 0 auto;
    }
    .stk-kpi > i.is-primary { background: var(--low); color: var(--primary); }
    .stk-kpi--alert { background: var(--alert-bg); border-color: var(--line); }
    .stk-kpi--alert span, .stk-kpi--alert strong, .stk-kpi--alert small { color: var(--alert); }
    .stk-kpi--alert > i { background: var(--card); color: var(--alert); }
    .stk-alert {
      display: flex; justify-content: space-between; gap: 12px; background: var(--alert-bg); color: var(--alert);
      border: 1px solid var(--line); border-radius: 8px; padding: 10px 14px;
    }
    .stk-alert button { border: 0; background: transparent; color: inherit; font-size: 18px; cursor: pointer; }
    .stk-card { background: var(--card); border: 1px solid var(--line); border-radius: 16px; overflow: hidden; }
    .stk-filters {
      display: flex; flex-wrap: wrap; justify-content: space-between; gap: 12px;
      padding: 16px 24px; border-bottom: 1px solid var(--line);
    }
    .stk-filters__left, .stk-pagesize { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
    .stk-search { position: relative; display: flex; align-items: center; flex: 1; min-width: 240px; max-width: 420px; }
    .stk-search i { position: absolute; left: 12px; color: var(--muted); }
    .stk-search input, .stk-filters select, .stk-check {
      border: 1px solid var(--line); background: var(--input); border-radius: 8px; color: var(--text); font-size: 14px;
    }
    .stk-search input { width: 100%; padding: 8px 12px 8px 34px; }
    .stk-search input::placeholder { color: var(--muted); }
    .stk-filters select { padding: 8px 12px; background: var(--card); }
    .stk-check { display: inline-flex; align-items: center; gap: 8px; padding: 8px 12px; font-size: 12px; accent-color: var(--btn); }
    .stk-pagesize span { font-size: 12px; color: var(--muted); }
    .stk-table-wrap { overflow-x: auto; }
    .stk-table { width: 100%; border-collapse: collapse; table-layout: fixed; }
    .stk-w-go { width: 44px; }
    .stk-w-cat { width: 140px; }
    .stk-w-var { width: 110px; }
    .stk-w-qty { width: 120px; }
    .stk-w-state { width: 130px; }
    .stk-w-act { width: 120px; }
    .stk-table th {
      text-align: left; font-size: 12px; color: var(--muted); background: var(--low);
      padding: 12px 16px; border-bottom: 1px solid var(--line); font-weight: 600;
    }
    .stk-table th.is-end, .stk-table td.is-end { text-align: right; }
    .stk-table th.is-center, .stk-table td.is-center { text-align: center; }
    .stk-table th[role="button"] { cursor: pointer; user-select: none; }
    .stk-table td { padding: 14px 16px; border-bottom: 1px solid var(--line); vertical-align: middle; font-size: 14px; color: var(--text); }
    .stk-row { cursor: pointer; }
    .stk-row:hover, .stk-row--open { background: var(--hover); }
    .is-center { text-align: center; }
    .is-end { text-align: right; }
    .stk-muted { color: var(--muted); }
    .stk-product img, .stk-product__ph {
      width: 40px; height: 40px; border-radius: 8px; object-fit: cover; flex: 0 0 auto;
    }
    .stk-product__ph {
      display: flex; align-items: center; justify-content: center; background: var(--low); color: var(--primary);
    }
    .stk-product__ph.is-empty { background: var(--alert-bg); color: var(--alert); }
    .stk-product strong { display: block; font-size: 14px; color: var(--title); }
    .stk-product small { display: block; font-family: ui-monospace, monospace; font-size: 12px; color: var(--muted); }
    .stk-count { display: inline-flex; min-width: 28px; justify-content: center; padding: 2px 8px; border-radius: 8px; background: var(--low); color: var(--text); }
    .stk-qty { font-weight: 700; font-variant-numeric: tabular-nums; color: var(--title); }
    .stk-qty.is-empty { color: var(--alert); }
    .stk-state { display: inline-flex; padding: 2px 10px; border-radius: 999px; font-size: 11px; font-weight: 600; }
    .stk-state.is-ok { background: var(--ok-bg); color: var(--ok); }
    .stk-state.is-low { background: var(--warn-bg); color: var(--warn); }
    .stk-state.is-empty { background: var(--alert-bg); color: var(--alert); }
    .stk-link {
      border: 0; background: transparent; color: var(--link); font-weight: 600; font-size: 12px; cursor: pointer;
      display: inline-flex; align-items: center; gap: 6px; border-radius: 8px; padding: 4px 8px;
    }
    .stk-link:hover { background: var(--hover); }
    .stk-detail { margin: 0 24px 12px 48px; border: 1px solid var(--line); border-radius: 12px; overflow: hidden; background: var(--card); }
    .stk-detail__title {
      padding: 8px 16px; background: var(--low); border-bottom: 1px solid var(--line);
      font-size: 11px; font-weight: 600; letter-spacing: .04em; text-transform: uppercase; color: var(--muted);
    }
    .stk-detail table { width: 100%; border-collapse: collapse; }
    .stk-detail th, .stk-detail td { padding: 8px 16px; font-size: 13px; color: var(--text); }
    .stk-detail th { color: var(--muted); }
    .stk-code, .stk-brand { color: var(--primary); font-weight: 600; }
    .stk-brand small { display: block; color: var(--muted); font-weight: 400; }
    .stk-lots { background: var(--page); }
    .stk-lots p { margin: 6px 0 0; color: var(--muted); }
    .stk-empty { text-align: center; color: var(--muted); padding: 28px !important; }
    .stk-foot {
      display: flex; justify-content: space-between; gap: 12px; align-items: center;
      padding: 12px 24px; background: var(--low); border-top: 1px solid var(--line); font-size: 12px; color: var(--muted);
    }
    .stk-foot button {
      margin-left: 8px; border: 1px solid var(--line); background: var(--card); color: var(--text); border-radius: 8px; padding: 6px 12px; cursor: pointer;
    }
    .stk-foot button:disabled { opacity: .5; cursor: not-allowed; }
    @media (max-width: 1100px) { .stk-kpis { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
    @media (max-width: 700px) { .stk-kpis { grid-template-columns: 1fr; } .stk-top, .stk-main { padding: 16px; } }
    .stock-preview {
      position: fixed;
      inset: 0;
      z-index: 2000;
      background: rgba(15, 23, 42, 0.55);
      display: flex;
      align-items: stretch;
      justify-content: center;
      padding: 8px;
    }
    .stock-preview__panel {
      width: min(1100px, 100%);
      height: calc(100vh - 16px);
      background: var(--card);
      color: var(--text);
      border: 1px solid var(--line);
      border-radius: 12px;
      display: flex;
      flex-direction: column;
      overflow: hidden;
    }
    .stock-preview__bar {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      padding: 10px 14px;
      background: var(--bar);
      color: var(--title);
      border-bottom: 1px solid var(--line);
    }
    .stock-preview__bar .btn-primary { background: var(--btn); border-color: var(--btn); color: var(--on-btn); }
    .stock-preview__bar .btn-outline-secondary { background: var(--card); border-color: var(--line); color: var(--text); }
    .stock-preview__frame { flex: 1; width: 100%; border: 0; background: #ffffff; }
  `]
})
export class StockActualComponent implements OnInit, OnDestroy {
  theme: ThTheme = 'light';
  private themeSub?: Subscription;
  @HostBinding('class.th-theme-dark') get themeDark(): boolean { return this.theme === 'dark'; }
  @HostBinding('class.th-theme-panel') get themePanel(): boolean { return this.theme === 'panel'; }

  ruc: string = '';
  loading = false;
  errorMessage = '';
  categories: InventoryCategory[] = [];
  selectedCategory: string = '';
  searchTerm: string = '';
  onlyUnderMin = false;
  pageSize = 10;
  pageIndex = 1;
  totalRecords = 0;
  startIndex = 0;
  endIndex = 0;
  sortKey: 'productName' | 'totalQty' = 'productName';
  sortDir: 'asc' | 'desc' = 'asc';

  groups: StockProductGroup[] = [];
  filteredGroups: StockProductGroup[] = [];
  visibleGroups: StockProductGroup[] = [];

  businessName = '';
  pdfBuilding = false;
  reportOpen = false;
  reportUrl: SafeResourceUrl | null = null;
  private reportRaw = '';
  private reportFileName = 'stock-actual.pdf';
  private pdfMakeReady: Promise<any> | null = null;

  expandedProducts: { [productId: number]: boolean } = {};
  expandedLots: { [variantId: number]: boolean } = {};
  lotOptions: { [variantId: number]: InventoryLotDto[] } = {};
  attrsLoading: { [productId: number]: boolean } = {};
  attrsLoaded: { [productId: number]: boolean } = {};

  constructor(
    private route: ActivatedRoute,
    private variantService: InventoryVariantService,
    private lotService: InventoryLotService,
    private categoryService: InventoryCategoryService,
    private attrService: InventoryVariantAttributeService,
    private fileService: FileService,
    private businessService: BusinessService,
    private sanitizer: DomSanitizer,
    private zone: NgZone,
    private themeService: TalentoHumanoThemeService
  ) {}

  ngOnDestroy(): void {
    this.themeSub?.unsubscribe();
    this.closeReport();
  }

  ngOnInit(): void {
    this.themeSub = this.themeService.theme$.subscribe(theme => this.theme = theme);
    this.ruc = this.route.parent?.snapshot.params['ruc'] || '';
    this.businessService.getByRuc(this.ruc).subscribe({
      next: (biz) => this.businessName = biz?.name || '',
      error: () => this.businessName = ''
    });
    this.reload();
  }

  get warehouseQty(): number {
    return this.groups.reduce((acc, g) => acc + Number(g.totalQty || 0), 0);
  }

  get warehouseVariants(): number {
    return this.groups.reduce((acc, g) => acc + g.variants.length, 0);
  }

  get outOfStockCount(): number {
    return this.groups.filter(g => Number(g.totalQty || 0) <= 0).length;
  }

  reload(): void {
    this.loading = true;
    this.errorMessage = '';
    this.categories = [];
    this.groups = [];
    this.filteredGroups = [];
    this.visibleGroups = [];
    this.expandedProducts = {};
    this.expandedLots = {};
    this.attrsLoaded = {};
    this.attrsLoading = {};

    forkJoin({
      rows: this.variantService.stock(this.ruc).pipe(catchError(() => of([] as InventoryStockRow[]))),
      categories: this.categoryService.list(this.ruc).pipe(catchError(() => of([] as InventoryCategory[])))
    }).subscribe({
      next: (res) => {
        this.categories = res.categories || [];
        this.groups = this.groupStock(res.rows || []);
        this.loading = false;
        this.applyFilters();
      },
      error: () => {
        this.loading = false;
        this.errorMessage = 'No se pudo cargar el inventario';
      }
    });
  }

  private groupStock(rows: InventoryStockRow[]): StockProductGroup[] {
    const byProduct = new Map<number, StockProductGroup>();
    for (const row of rows) {
      if (!row?.productId || !row?.variantId) continue;
      let group = byProduct.get(row.productId);
      if (!group) {
        group = {
          productId: row.productId,
          productName: row.productName,
          productCode: row.productCode,
          productImage: row.productImage,
          category: row.category,
          totalQty: 0,
          variantCount: 0,
          underMin: false,
          variants: []
        };
        byProduct.set(row.productId, group);
      }
      const variant: StockVariantRow = {
        variantId: row.variantId,
        variantCode: row.variantCode,
        sizeLabel: row.sizeLabel,
        currentQty: Number(row.currentQty || 0),
        minQty: row.minQty != null ? Number(row.minQty) : undefined,
        location: row.location,
        brand: row.brand || ''
      };
      group.variants.push(variant);
      group.totalQty += variant.currentQty;
      group.variantCount = group.variants.length;
      group.underMin = group.variants.some(v => this.isUnderMin(v));
    }
    return Array.from(byProduct.values());
  }

  applyFilters(): void {
    const term = (this.searchTerm || '').toLowerCase().trim();
    let arr = this.groups.slice();
    if (this.selectedCategory) {
      arr = arr.filter(g => (g.category || '').toLowerCase() === this.selectedCategory.toLowerCase());
    }
    if (term) {
      arr = arr.filter(g => {
        if ((g.productName || '').toLowerCase().includes(term)) return true;
        if ((g.productCode || '').toLowerCase().includes(term)) return true;
        return g.variants.some(v =>
          (v.variantCode || '').toLowerCase().includes(term) ||
          (v.sizeLabel || '').toLowerCase().includes(term) ||
          (v.brand || '').toLowerCase().includes(term) ||
          (v.attrsLabel || '').toLowerCase().includes(term)
        );
      });
    }
    if (this.onlyUnderMin) arr = arr.filter(g => g.underMin);
    this.filteredGroups = this.sortGroups(arr);
    this.goToPage(1);
  }

  sortGroups(arr: StockProductGroup[]): StockProductGroup[] {
    const key = this.sortKey;
    const dir = this.sortDir === 'asc' ? 1 : -1;
    return arr.sort((a, b) => {
      if (key === 'totalQty') return (a.totalQty - b.totalQty) * dir;
      return String(a.productName || '').localeCompare(String(b.productName || '')) * dir;
    });
  }

  setSort(key: 'productName' | 'totalQty'): void {
    if (this.sortKey === key) {
      this.sortDir = this.sortDir === 'asc' ? 'desc' : 'asc';
    } else {
      this.sortKey = key;
      this.sortDir = 'asc';
    }
    this.filteredGroups = this.sortGroups(this.filteredGroups.slice());
    this.goToPage(this.pageIndex);
  }

  goToPage(page: number): void {
    this.pageIndex = page;
    this.totalRecords = this.filteredGroups.length;
    this.startIndex = (this.pageIndex - 1) * this.pageSize;
    let end = this.startIndex + this.pageSize;
    if (end > this.totalRecords) end = this.totalRecords;
    this.endIndex = end;
    this.visibleGroups = this.filteredGroups.slice(this.startIndex, this.endIndex);
  }

  prevPage(): void { if (this.pageIndex > 1) this.goToPage(this.pageIndex - 1); }
  nextPage(): void { if (this.pageIndex * this.pageSize < this.totalRecords) this.goToPage(this.pageIndex + 1); }

  isUnderMin(v: { currentQty: number; minQty?: number }): boolean {
    const m = Number(v.minQty || 0);
    if (!m) return false;
    return Number(v.currentQty || 0) < m;
  }

  toggleProduct(g: StockProductGroup): void {
    const id = g.productId;
    this.expandedProducts[id] = !this.expandedProducts[id];
    if (this.expandedProducts[id] && !this.attrsLoaded[id]) {
      this.loadVariantAttrs(g);
    }
  }

  private loadVariantAttrs(g: StockProductGroup): void {
    this.attrsLoading[g.productId] = true;
    const calls = g.variants.map(v =>
      this.attrService.list(this.ruc, v.variantId).pipe(catchError(() => of([] as VariantAttribute[])))
    );
    forkJoin(calls.length ? calls : [of([] as VariantAttribute[])]).subscribe({
      next: (lists) => {
        g.variants.forEach((v, i) => {
          const attrs = lists[i] || [];
          const brandAttr = attrs.find(a => (a.attributeName || '').toLowerCase() === 'marca');
          v.brand = brandAttr?.attributeValue || '';
          const extras = attrs
            .filter(a => (a.attributeName || '').toLowerCase() !== 'marca')
            .map(a => `${a.attributeName}: ${a.attributeValue}`);
          v.attrsLabel = extras.join(' · ');
        });
        this.attrsLoading[g.productId] = false;
        this.attrsLoaded[g.productId] = true;
      },
      error: () => {
        this.attrsLoading[g.productId] = false;
        this.attrsLoaded[g.productId] = true;
      }
    });
  }

  toggleLots(v: StockVariantRow): void {
    const id = v.variantId;
    this.expandedLots[id] = !this.expandedLots[id];
    if (this.expandedLots[id] && !this.lotOptions[id]) {
      this.lotService.listAvailable(this.ruc, id).subscribe({
        next: (lots) => this.lotOptions[id] = lots || [],
        error: () => this.lotOptions[id] = []
      });
    }
  }

  async openReport(): Promise<void> {
    if (this.pdfBuilding || !this.groups.length) return;
    this.pdfBuilding = true;
    this.errorMessage = '';
    try {
      const pdfMake = await this.loadPdfMake();
      const company = (this.businessName || 'la empresa').trim();
      const now = new Date();
      const stamp = this.formatStamp(now);
      const reportNo = `REP-STK-${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}`;
      const products = this.sortGroups(this.groups.slice());
      const navy = '#004ac6';
      const text = '#191b23';
      const muted = '#434655';
      const line = '#c3c6d7';
      const alert = '#ac0031';

      const kpi = (label: string, value: string, danger = false) => ({
        stack: [
          { text: label, fontSize: 8, color: danger ? alert : muted, margin: [0, 0, 0, 2] },
          { text: value, fontSize: 14, bold: true, color: danger ? alert : text }
        ],
        fillColor: danger ? '#fff1f2' : '#f3f3fe',
        margin: [8, 6, 8, 6]
      });

      const productBlocks: any[] = [];
      for (const g of products) {
        const status = this.stockStatus(g);
        const statusColor = status === 'Agotado' ? alert : status === 'Stock bajo' ? '#b45309' : navy;
        productBlocks.push({
          table: {
            widths: ['*'],
            body: [[{
              columns: [
                { text: g.productCode || '—', width: 'auto', color: navy, bold: true, fontSize: 9 },
                { text: g.productName || '—', width: '*', bold: true, fontSize: 10, margin: [8, 0, 0, 0] },
                { text: `${g.variantCount} variante${g.variantCount === 1 ? '' : 's'}`, width: 'auto', fontSize: 8, color: muted },
                { text: status, width: 'auto', fontSize: 8, color: statusColor, bold: true, margin: [10, 0, 8, 0] },
                { text: `Total: ${this.qtyText(g.totalQty)}`, width: 'auto', fontSize: 9, bold: true, color: status === 'Agotado' ? alert : text, alignment: 'right' }
              ],
              fillColor: '#f3f3fe',
              margin: [6, 4, 6, 4]
            }]]
          },
          layout: {
            hLineColor: () => line,
            vLineColor: () => line,
            hLineWidth: () => 0.6,
            vLineWidth: () => 0.6
          },
          margin: [0, 8, 0, 0]
        });
        productBlocks.push({
          table: {
            headerRows: 1,
            widths: ['*', 90, 80, 50, 50],
            body: [
              ['Código variante', 'Marca', 'Talla', 'Mínimo', 'Stock'].map(h => ({
                text: h, fontSize: 8, color: muted, bold: true, alignment: h === 'Mínimo' || h === 'Stock' ? 'right' : 'left'
              })),
              ...g.variants.map(v => {
                const qty = Number(v.currentQty || 0);
                return [
                  { text: v.variantCode || '—', fontSize: 8, color: qty <= 0 ? alert : muted },
                  { text: v.brand || '—', fontSize: 8, color: navy },
                  { text: v.sizeLabel || '—', fontSize: 8 },
                  { text: this.qtyText(v.minQty || 0), fontSize: 8, alignment: 'right', color: muted },
                  { text: this.qtyText(qty), fontSize: 8, alignment: 'right', bold: true, color: qty <= 0 ? alert : text }
                ];
              })
            ]
          },
          layout: {
            hLineColor: () => line,
            vLineColor: () => line,
            hLineWidth: () => 0.4,
            vLineWidth: () => 0.4
          }
        });
      }

      const doc = {
        pageSize: 'A4',
        pageMargins: [28, 28, 28, 42],
        footer: (current: number, total: number) => ({
          margin: [28, 8, 28, 0],
          columns: [
            { text: `Documento generado desde el inventario de ${company}`, fontSize: 8, color: muted },
            { text: `Página ${current} de ${total} · Uso interno`, fontSize: 8, color: muted, alignment: 'right' }
          ]
        }),
        content: [
          {
            columns: [
              {
                stack: [
                  { text: company, fontSize: 16, bold: true, color: text },
                  { text: 'Departamento de Bodega y Control de Inventario', fontSize: 9, color: muted, margin: [0, 2, 0, 0] }
                ]
              },
              {
                stack: [
                  { text: 'REPORTE DE STOCK ACTUAL', fontSize: 11, bold: true, color: navy, alignment: 'right' },
                  { text: reportNo, fontSize: 9, alignment: 'right', margin: [0, 2, 0, 0] },
                  { text: `Fecha de emisión: ${stamp}`, fontSize: 8, color: muted, alignment: 'right' }
                ]
              }
            ],
            margin: [0, 0, 0, 8]
          },
          { canvas: [{ type: 'line', x1: 0, y1: 0, x2: 539, y2: 0, lineWidth: 1.5, lineColor: navy }], margin: [0, 0, 0, 10] },
          {
            table: {
              widths: ['*', '*', '*', '*'],
              body: [[
                kpi('Productos', String(products.length)),
                kpi('Stock total bodega', `${this.qtyText(this.warehouseQty)} uds.`),
                kpi('Total variantes', String(this.warehouseVariants)),
                kpi('Sin stock', String(this.outOfStockCount), true)
              ]]
            },
            layout: 'noBorders',
            margin: [0, 0, 0, 6]
          },
          { text: 'Inventario por producto y detalle por talla', fontSize: 11, bold: true, margin: [0, 6, 0, 0] },
          { text: `${products.length} productos · saldo real de cada variante`, fontSize: 8, color: muted },
          ...productBlocks,
          {
            unbreakable: true,
            margin: [40, 72, 40, 0],
            columns: [
              {
                stack: [
                  { canvas: [{ type: 'line', x1: 0, y1: 0, x2: 180, y2: 0, lineWidth: 0.8, lineColor: '#737686' }] },
                  { text: 'Responsable de Bodega', fontSize: 8, color: muted, alignment: 'center', margin: [0, 6, 0, 0] }
                ]
              },
              {
                stack: [
                  { canvas: [{ type: 'line', x1: 0, y1: 0, x2: 180, y2: 0, lineWidth: 0.8, lineColor: '#737686' }] },
                  { text: 'Visto Bueno · HSE', fontSize: 8, color: muted, alignment: 'center', margin: [0, 6, 0, 0] }
                ]
              }
            ]
          }
        ]
      };
      const blob: Blob = await new Promise(resolve => pdfMake.createPdf(doc).getBlob((file: Blob) => resolve(file)));
      const fileName = `stock-actual-${this.ruc}-${reportNo}.pdf`;
      this.zone.run(() => this.showReport(blob, fileName));
    } catch {
      this.errorMessage = 'No se pudo generar el reporte de stock.';
    } finally {
      this.pdfBuilding = false;
    }
  }

  downloadOpenReport(): void {
    if (!this.reportRaw) return;
    const a = document.createElement('a');
    a.href = this.reportRaw;
    a.download = this.reportFileName;
    a.click();
  }

  closeReport(): void {
    this.reportOpen = false;
    this.reportUrl = null;
    if (this.reportRaw) {
      URL.revokeObjectURL(this.reportRaw);
      this.reportRaw = '';
    }
  }

  private showReport(blob: Blob, fileName: string): void {
    this.closeReport();
    this.reportFileName = fileName;
    this.reportRaw = URL.createObjectURL(blob);
    this.reportUrl = this.sanitizer.bypassSecurityTrustResourceUrl(this.reportRaw + '#view=FitV&toolbar=1');
    this.reportOpen = true;
  }

  stockStatus(g: StockProductGroup): string {
    if (Number(g.totalQty || 0) <= 0) return 'Agotado';
    if (g.underMin) return 'Stock bajo';
    return 'Disponible';
  }

  private qtyText(value: number): string {
    const n = Number(value || 0);
    if (Number.isInteger(n)) return String(n);
    return n.toLocaleString('es', { minimumFractionDigits: 0, maximumFractionDigits: 2 });
  }

  private formatStamp(d: Date): string {
    const p = (n: number) => String(n).padStart(2, '0');
    return `${p(d.getDate())}/${p(d.getMonth() + 1)}/${d.getFullYear()} · ${p(d.getHours())}:${p(d.getMinutes())}`;
  }

  private loadPdfMake(): Promise<any> {
    if (!this.pdfMakeReady) {
      this.pdfMakeReady = (async () => {
        const pdfMakeImport: any = await import('pdfmake/build/pdfmake');
        const pdfFontsImport: any = await import('pdfmake/build/vfs_fonts');
        const pdfMake: any = pdfMakeImport?.default || pdfMakeImport;
        const pdfFonts: any = pdfFontsImport?.default || pdfFontsImport;
        const vfs = pdfFonts?.pdfMake?.vfs || pdfFonts?.vfs;
        if (vfs) pdfMake.vfs = vfs;
        return pdfMake;
      })();
    }
    return this.pdfMakeReady;
  }

  getImageUrl(imagePath?: string): string {
    if (!imagePath) return 'assets/img/company-placeholder.svg';
    if (imagePath.startsWith('http')) return imagePath;
    return this.fileService.getFileUrl(imagePath);
  }
}
