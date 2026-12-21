import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { FichaCatalogsResponse } from '../../../../../models/vehicle.model';
import { compareCatalogId } from './ficha-catalog-select.util';
import { FichaTipoProfile } from './ficha-tipo-profile.util';

@Component({
  selector: 'app-nueva-ficha-maquinaria-section',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './nueva-ficha-maquinaria-section.component.html',
  styleUrls: ['./nueva-ficha-grua-section.component.scss']
})
export class NuevaFichaMaquinariaSectionComponent {
  readonly compareCatalogId = compareCatalogId;
  @Input({ required: true }) form!: FormGroup;
  @Input() catalogs: FichaCatalogsResponse | null = null;
  @Input() profile: FichaTipoProfile = 'excavadora';
  @Input() tipoLabel = '';
  @Input() fotoPrincipalPreview = '';
  @Input() fotoLateralPreview = '';
  @Input() fotoInteriorPreview = '';

  @Output() fileSelected = new EventEmitter<{ event: Event; type: 'principal' | 'lateral' | 'interior' }>();

  readonly accesoriosItems: Array<{ key: string; label: string }> = [
    { key: 'maqAccMartillo', label: 'Martillo hidráulico' },
    { key: 'maqAccCucharonZanja', label: 'Cucharón de zanja' },
    { key: 'maqAccAcopleRapido', label: 'Acople rápido' },
    { key: 'maqAccRipper', label: 'Ripper' },
    { key: 'maqAccPinza', label: 'Pinza hidráulica' }
  ];

  isExcavadora(): boolean {
    return this.profile === 'excavadora';
  }

  especificosTitle(): string {
    if (this.tipoLabel) {
      return `Datos específicos: ${this.tipoLabel}`;
    }
    return this.isExcavadora() ? 'Datos específicos: Excavadora' : 'Datos específicos de maquinaria';
  }

  isFieldInvalid(fieldName: string): boolean {
    const field = this.form.get(fieldName);
    return !!(field && field.invalid && field.touched);
  }

  onFile(event: Event, type: 'principal' | 'lateral' | 'interior'): void {
    this.fileSelected.emit({ event, type });
  }

  setTrenRodaje(tipo: 'orugas' | 'neumaticos'): void {
    this.form.patchValue({ maqTrenRodaje: tipo });
  }

  isOrugas(): boolean {
    return this.form.get('maqTrenRodaje')?.value !== 'neumaticos';
  }
}