import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { FichaCatalogsResponse } from '../../../../../models/vehicle.model';
import { compareCatalogId } from './ficha-catalog-select.util';

@Component({
  selector: 'app-nueva-ficha-plataforma-section',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './nueva-ficha-plataforma-section.component.html',
  styleUrls: ['./nueva-ficha-grua-section.component.scss']
})
export class NuevaFichaPlataformaSectionComponent {
  readonly compareCatalogId = compareCatalogId;
  @Input({ required: true }) form!: FormGroup;
  @Input() catalogs: FichaCatalogsResponse | null = null;
  @Input() fotoPrincipalPreview = '';
  @Input() fotoLateralPreview = '';
  @Input() fotoInteriorPreview = '';

  @Output() fileSelected = new EventEmitter<{ event: Event; type: 'principal' | 'lateral' | 'interior' }>();

  readonly seguridadItems: Array<{ key: string; label: string }> = [
    { key: 'platSegGuardachoques', label: 'Guardachoques trasero' },
    { key: 'platSegCintaReflectiva', label: 'Cinta reflectiva perimetral' },
    { key: 'platSegLuces', label: 'Luces lat. y posteriores' },
    { key: 'platSegLoderas', label: 'Loderas' },
    { key: 'platSegCadenas', label: 'Cadenas / eslingas (10x4")' },
    { key: 'platSegConos', label: 'Conos y triángulos' },
    { key: 'platSegBanderolas', label: 'Banderolas (carga larga)' },
    { key: 'platSegExtintor', label: 'Extintor propio' }
  ];

  isFieldInvalid(fieldName: string): boolean {
    const field = this.form.get(fieldName);
    return !!(field && field.invalid && field.touched);
  }

  onFile(event: Event, type: 'principal' | 'lateral' | 'interior'): void {
    this.fileSelected.emit({ event, type });
  }

  axleCount(): number {
    const id = this.form.get('numeroEjeId')?.value;
    const item = this.catalogs?.numeroEjes?.find(x => x.id === id);
    if (!item?.name) {
      const n = Number(this.form.get('platNumeroEjes')?.value);
      if (n >= 2 && n <= 4) {
        return n;
      }
      return 3;
    }
    const m = String(item.name).match(/\d+/);
    if (!m) {
      return 3;
    }
    return Math.min(4, Math.max(2, parseInt(m[0], 10)));
  }

  axleIndexes(): number[] {
    return Array.from({ length: this.axleCount() }, (_, i) => i);
  }

  liftAxle1(): boolean {
    return this.form.get('platEjeLevantable')?.value === 'si_eje1';
  }

  axleLineY(index: number): number {
    const count = this.axleCount();
    if (count === 2) {
      return 28 + index * 38;
    }
    if (count === 3) {
      return 20 + index * 28;
    }
    return 14 + index * 22;
  }

  dualAxleCaption(): string {
    const count = this.axleCount();
    const totalWheels = count * 4;
    return `${count} ejes duales · ${totalWheels} llantas`;
  }

  schematicCaption(): string {
    const base = this.dualAxleCaption();
    return this.liftAxle1() ? `${base} (Eje 1 levantable)` : base;
  }

  configuracionEjesDisplay(): string {
    const cid = this.form.get('configuracionEjeId')?.value;
    const cfg = this.catalogs?.configuracionEjes?.find(x => x.id === cid);
    if (cfg?.name) {
      return cfg.name;
    }
    return this.dualAxleCaption();
  }
}