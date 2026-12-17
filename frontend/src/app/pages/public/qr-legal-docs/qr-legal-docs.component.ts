import { CommonModule } from '@angular/common';
import { Component, ElementRef, OnInit, ViewChild } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { QrLegalDocsService } from '../../../core/services/qr-legal-docs.service';

@Component({
  standalone: true,
  selector: 'app-qr-legal-docs',
  imports: [CommonModule],
  styles: [`
    .qr-sheet {
      position: fixed;
      inset: 0;
      z-index: 2000;
      background: #111827;
      display: flex;
      flex-direction: column;
    }
    .qr-sheet__bar {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      padding: 12px 14px;
      color: #fff;
      background: #0f172a;
    }
    .qr-sheet__bar strong {
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .qr-sheet__close {
      border: 0;
      border-radius: 8px;
      background: #fff;
      color: #0f172a;
      font-weight: 700;
      padding: 8px 14px;
    }
    .qr-sheet__status { color: #e5e7eb; text-align: center; padding: 24px 12px; }
    .qr-sheet__pages {
      flex: 1;
      overflow: auto;
      background: #e5e7eb;
      padding: 12px;
    }
  `],
  template: `
    <div class="container py-4" style="max-width: 900px;">
      <h3 class="mb-1">{{ docs?.company || 'Documentos' }}</h3>
      <p class="text-muted mb-3">Toque un documento para verlo.</p>

      <div class="alert alert-danger" *ngIf="error">{{ error }}</div>
      <div class="text-center py-4" *ngIf="loading">
        <div class="spinner-border text-primary" role="status"></div>
        <div class="mt-2 text-muted">Cargando documentos...</div>
      </div>

      <div class="alert alert-warning" *ngIf="!loading && !error && !token && !code">
        Enlace inválido o expirado.
      </div>

      <div class="card shadow-sm" *ngIf="!loading && !error && (token || code)">
        <div class="card-body">
          <div *ngIf="hasPublicItems(); else fallbackStatic" class="row g-2">
            <div class="col-12 col-md-6 col-lg-4" *ngFor="let it of docs.items">
              <button type="button" class="btn btn-outline-primary w-100 text-truncate" (click)="openItem(it)">
                <i class="fas fa-file-alt me-1"></i>{{ (it?.title || 'Documento') }}
              </button>
            </div>
          </div>
          <ng-template #fallbackStatic>
            <div class="row g-2">
              <div class="col-12 col-md-4">
                <button type="button" class="btn btn-outline-primary w-100" (click)="open('reglamento')">
                  Reglamento Interno
                </button>
              </div>
              <div class="col-12 col-md-4">
                <button type="button" class="btn btn-outline-primary w-100" (click)="open('riesgos')">
                  Matriz de Riesgos
                </button>
              </div>
              <div class="col-12 col-md-4">
                <button type="button" class="btn btn-outline-primary w-100" (click)="open('politicaSst')">
                  Política de SST
                </button>
              </div>
            </div>
          </ng-template>
          <small class="text-muted d-block mt-3">
            Si un documento no se abre, es porque no hay un PDF público cargado para ese requisito.
          </small>
        </div>
      </div>
    </div>

    <div class="qr-sheet" *ngIf="viewing">
      <div class="qr-sheet__bar">
        <strong>{{ viewTitle }}</strong>
        <button type="button" class="qr-sheet__close" (click)="closeViewer()">Cerrar</button>
      </div>
      <div class="qr-sheet__status" *ngIf="viewLoading">Abriendo el documento…</div>
      <div class="qr-sheet__status" *ngIf="viewError">{{ viewError }}</div>
      <div class="qr-sheet__pages" #sheet></div>
    </div>
  `
})
export class QrLegalDocsComponent implements OnInit {
  @ViewChild('sheet') sheet?: ElementRef<HTMLDivElement>;

  ruc: string | null = null;
  token: string | null = null;
  code: string | null = null;
  loading = false;
  error: string | null = null;

  docs: any = null;
  viewing = false;
  viewTitle = 'Documento';
  viewLoading = false;
  viewError = '';

  constructor(
    private route: ActivatedRoute,
    private qrService: QrLegalDocsService
  ) {}

  ngOnInit(): void {
    this.ruc = this.route.snapshot.paramMap.get('ruc');
    this.code = this.route.snapshot.paramMap.get('code');
    this.token = this.route.snapshot.queryParamMap.get('token');

    if (!this.code && (!this.ruc || !this.token)) {
      return;
    }

    this.loading = true;
    this.error = null;

    const request = this.code
      ? this.qrService.getPublicDocsByCode(this.code)
      : this.qrService.getPublicDocs(this.ruc as string, this.token as string);

    request.subscribe({
      next: (data) => {
        this.docs = data;
        this.loading = false;
      },
      error: () => {
        this.error = 'No se pudo cargar la información del QR. El enlace puede haber expirado.';
        this.loading = false;
      }
    });
  }

  open(key: 'reglamento' | 'riesgos' | 'politicaSst'): void {
    if (!this.code && (!this.ruc || !this.token)) return;
    const doc = this.docs?.[key];
    const fileId = Number(doc?.fileId);
    if (!doc?.found) {
      alert('No se encontró este documento en la matriz legal.');
      return;
    }
    if (!doc?.hasPdf || !fileId) {
      alert('No hay un PDF público cargado para este documento.');
      return;
    }
    this.openFile(fileId, doc.title || doc.fileName || 'Documento');
  }

  openItem(item: any): void {
    if (!this.code && (!this.ruc || !this.token)) return;
    const fileId = Number(item?.fileId);
    if (!item?.found) { alert('No se encontró este documento en la matriz legal.'); return; }
    if (!item?.hasPdf || !fileId) { alert('No hay un PDF público cargado para este documento.'); return; }
    this.openFile(fileId, item.title || item.fileName || 'Documento');
  }

  hasPublicItems(): boolean {
    const arr: any[] = this.docs?.items || [];
    return Array.isArray(arr) && arr.length > 0;
  }

  closeViewer(): void {
    this.viewing = false;
    this.viewLoading = false;
    this.viewError = '';
    if (this.sheet?.nativeElement) this.sheet.nativeElement.replaceChildren();
  }

  private openFile(fileId: number, title: string): void {
    this.viewing = true;
    this.viewTitle = title;
    this.viewLoading = true;
    this.viewError = '';
    const request = this.code
      ? this.qrService.fetchPublicFileByCode(this.code, fileId)
      : this.qrService.fetchPublicFile(this.ruc as string, fileId, this.token as string);
    request.subscribe({
      next: (blob) => { void this.paint(blob); },
      error: () => {
        this.viewLoading = false;
        this.viewError = 'No se pudo mostrar el documento.';
      }
    });
  }

  private async paint(blob: Blob): Promise<void> {
    try {
      const pdfjs: any = await import('pdfjs-dist/build/pdf');
      const base = document.querySelector('base')?.getAttribute('href') || '/';
      const prefix = base.endsWith('/') ? base : base + '/';
      pdfjs.GlobalWorkerOptions.workerSrc = prefix + 'assets/pdf.worker.min.js';
      const data = await blob.arrayBuffer();
      const pdf = await pdfjs.getDocument({ data, disableAutoFetch: true }).promise;
      await new Promise(resolve => setTimeout(resolve, 0));
      const host = this.sheet?.nativeElement;
      if (!host) throw new Error('visor');
      host.replaceChildren();
      const maxWidth = Math.max(280, host.clientWidth - 8);
      for (let n = 1; n <= pdf.numPages; n++) {
        const page = await pdf.getPage(n);
        const natural = page.getViewport({ scale: 1 });
        const viewport = page.getViewport({ scale: maxWidth / natural.width });
        const canvas = document.createElement('canvas');
        const ctx = canvas.getContext('2d');
        if (!ctx) continue;
        canvas.width = Math.floor(viewport.width);
        canvas.height = Math.floor(viewport.height);
        canvas.style.width = '100%';
        canvas.style.height = 'auto';
        canvas.style.display = 'block';
        canvas.style.margin = '0 auto 12px';
        canvas.style.background = '#fff';
        host.appendChild(canvas);
        await page.render({ canvasContext: ctx, viewport }).promise;
      }
      this.viewLoading = false;
    } catch {
      this.viewLoading = false;
      this.viewError = 'No se pudo mostrar el documento.';
    }
  }
}
