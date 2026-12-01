import { Injectable } from '@angular/core';

export interface ExpiryToastItem {
  module: string;
  subject: string;
  document: string;
  daysLeft: number;
}

@Injectable({ providedIn: 'root' })
export class ExpiryToastService {
  visible = false;
  items: ExpiryToastItem[] = [];
  private timer: ReturnType<typeof setTimeout> | null = null;

  close(): void {
    this.visible = false;
    if (this.timer) {
      clearTimeout(this.timer);
      this.timer = null;
    }
  }

  show(items: ExpiryToastItem[]): void {
    const list = (items || []).filter(it => it && (it.document || it.subject));
    if (!list.length) return;
    this.items = list.slice(0, 4);
    this.visible = true;
    if (this.timer) clearTimeout(this.timer);
    this.timer = setTimeout(() => {
      this.visible = false;
      this.timer = null;
    }, 10000);
  }

  preview(): void {
    this.show([
      {
        module: 'Documentos personales',
        subject: 'Trabajador de la empresa',
        document: 'Certificado de trabajo en altura',
        daysLeft: 10
      },
      {
        module: 'Cursos y certificaciones',
        subject: 'Trabajador de la empresa',
        document: 'Curso de primeros auxilios',
        daysLeft: 5
      },
      {
        module: 'Vehículos y maquinaria',
        subject: 'Unidad ABC-1234',
        document: 'Matrícula',
        daysLeft: 0
      }
    ]);
  }

  daysLabel(days: number): string {
    if (days <= 0) return 'Caducado hoy';
    if (days === 1) return 'Vence en 1 día';
    return `Vence en ${days} días`;
  }
}
