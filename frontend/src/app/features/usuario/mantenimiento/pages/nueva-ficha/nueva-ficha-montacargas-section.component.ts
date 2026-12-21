import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { FichaCatalogsResponse } from '../../../../../models/vehicle.model';
import { compareCatalogId } from './ficha-catalog-select.util';

@Component({
  selector: 'app-nueva-ficha-montacargas-section',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './nueva-ficha-montacargas-section.component.html',
  styleUrls: ['./nueva-ficha-grua-section.component.scss']
})
export class NuevaFichaMontacargasSectionComponent {
  readonly compareCatalogId = compareCatalogId;
  @Input({ required: true }) form!: FormGroup;
  @Input() catalogs: FichaCatalogsResponse | null = null;
  @Input() fotoPrincipalPreview = '';
  @Input() fotoLateralPreview = '';
  @Input() fotoInteriorPreview = '';

  @Output() fileSelected = new EventEmitter<{ event: Event; type: 'principal' | 'lateral' | 'interior' }>();

  readonly seguridadItems: Array<{ key: string; label: string }> = [
    { key: 'mcSegAlarmaRetroceso', label: 'Alarma de retroceso' },
    { key: 'mcSegLuzRetroceso', label: 'Luz de retroceso' },
    { key: 'mcSegLuzAzul', label: 'Luz azul de advertencia' },
    { key: 'mcSegCinturon', label: 'Cinturón de seguridad' },
    { key: 'mcSegFops', label: 'Protector superior (FOPS)' },
    { key: 'mcSegExtintor', label: 'Extintor' },
    { key: 'mcSegPlacaCapacidad', label: 'Placa de capacidad legible' },
    { key: 'mcSegBocina', label: 'Bocina' }
  ];

  isFieldInvalid(fieldName: string): boolean {
    const field = this.form.get(fieldName);
    return !!(field && field.invalid && field.touched);
  }

  onFile(event: Event, type: 'principal' | 'lateral' | 'interior'): void {
    this.fileSelected.emit({ event, type });
  }

  isElectrico(): boolean {
    return this.form.get('mcTipoEnergia')?.value === 'electrico';
  }

  voltajePlaceholder(): string {
    if (this.isElectrico()) {
      return 'Ej: 48V · 625 Ah';
    }
    const energia = this.form.get('mcTipoEnergia')?.value;
    const labels: Record<string, string> = {
      diesel: 'No aplica (diésel)',
      glp: 'No aplica (GLP / gas)',
      dual: 'No aplica (dual GLP / gasolina)'
    };
    return labels[String(energia)] || 'No aplica';
  }

  onTipoEnergiaChange(): void {
    if (!this.isElectrico()) {
      this.form.patchValue({ mcCambioBateria: 'no_aplica' });
    } else if (this.form.get('mcCambioBateria')?.value === 'no_aplica') {
      this.form.patchValue({ mcCambioBateria: 'lateral' });
    }
  }
}