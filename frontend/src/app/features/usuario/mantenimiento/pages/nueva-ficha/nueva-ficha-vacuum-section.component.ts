import { Component, EventEmitter, Input, OnInit, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { FichaCatalogsResponse } from '../../../../../models/vehicle.model';
import { compareCatalogId } from './ficha-catalog-select.util';

@Component({
  selector: 'app-nueva-ficha-vacuum-section',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './nueva-ficha-vacuum-section.component.html',
  styleUrls: ['./nueva-ficha-grua-section.component.scss']
})
export class NuevaFichaVacuumSectionComponent implements OnInit {
  readonly compareCatalogId = compareCatalogId;
  @Input({ required: true }) form!: FormGroup;
  @Input() catalogs: FichaCatalogsResponse | null = null;
  @Input() fotoPrincipalPreview = '';
  @Input() fotoLateralPreview = '';
  @Input() fotoInteriorPreview = '';

  @Output() fileSelected = new EventEmitter<{ event: Event; type: 'principal' | 'lateral' | 'interior' }>();

  readonly seguridadItems: Array<{ key: string; label: string }> = [
    { key: 'vacSegAlivioPresion', label: 'Válvula de alivio de presión' },
    { key: 'vacSegAlivioVacio', label: 'Válvula de alivio de vacío' },
    { key: 'vacSegRebosePrimario', label: 'Corte por rebose primario' },
    { key: 'vacSegReboseSecundario', label: 'Corte por rebose secundario' },
    { key: 'vacSegVacuometro', label: 'Vacuómetro / manómetro' },
    { key: 'vacSegArrestallamas', label: 'Arrestallamas en escape' },
    { key: 'vacSegPuestaTierra', label: 'Cable de puesta a tierra' },
    { key: 'vacSegRomboNfpa', label: 'Rombo NFPA / placa UN' },
    { key: 'vacSegKitAntiderrames', label: 'Kit antiderrames' },
    { key: 'vacSegGuardachoques', label: 'Guardachoques trasero' },
    { key: 'vacSegCintaReflectiva', label: 'Cinta reflectiva perimetral' },
    { key: 'vacSegPasarelaBaranda', label: 'Escalera y pasarela con baranda' }
  ];

  ngOnInit(): void {
    this.syncEjesMotricesControl();
  }

  isFieldInvalid(fieldName: string): boolean {
    const field = this.form.get(fieldName);
    return !!(field && field.invalid && field.touched);
  }

  onFile(event: Event, type: 'principal' | 'lateral' | 'interior'): void {
    this.fileSelected.emit({ event, type });
  }

  isRemolque(): boolean {
    return this.form.get('vacModalidadUnidad')?.value !== 'camion';
  }

  onModalidadChange(): void {
    if (this.isRemolque()) {
      this.form.patchValue({ vacEjesMotrices: 'no_aplica' });
    }
    this.syncEjesMotricesControl();
  }

  private syncEjesMotricesControl(): void {
    const ctrl = this.form.get('vacEjesMotrices');
    if (!ctrl) {
      return;
    }
    if (this.isRemolque()) {
      ctrl.disable({ emitEvent: false });
    } else {
      ctrl.enable({ emitEvent: false });
    }
  }

  axleCount(): number {
    const id = this.form.get('numeroEjeId')?.value;
    const item = this.catalogs?.numeroEjes?.find(x => x.id === id);
    if (!item?.name) {
      const n = Number(this.form.get('vacNumeroEjes')?.value);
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
    return this.form.get('vacEjeLevantable')?.value === 'si_eje1';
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
    return `${count} ejes duales · ${count * 4} llantas`;
  }

  schematicCaption(): string {
    const base = this.dualAxleCaption();
    return this.liftAxle1() ? `${base} (Eje 1 levantable)` : base;
  }

  configuracionEjesDisplay(): string {
    const cid = this.form.get('configuracionEjeId')?.value;
    const cfg = this.catalogs?.configuracionEjes?.find(x => x.id === cid);
    return cfg?.name || this.dualAxleCaption();
  }
}