import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { FichaCatalogsResponse } from '../../../../../models/vehicle.model';
import { compareCatalogId } from './ficha-catalog-select.util';

@Component({
  selector: 'app-nueva-ficha-grua-section',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './nueva-ficha-grua-section.component.html',
  styleUrls: ['./nueva-ficha-grua-section.component.scss']
})
export class NuevaFichaGruaSectionComponent {
  readonly compareCatalogId = compareCatalogId;
  @Input({ required: true }) form!: FormGroup;
  @Input() catalogs: FichaCatalogsResponse | null = null;
  @Input() fotoPrincipalPreview = '';
  @Input() fotoLateralPreview = '';
  @Input() fotoInteriorPreview = '';

  @Output() fileSelected = new EventEmitter<{ event: Event; type: 'principal' | 'lateral' | 'interior' }>();

  isFieldInvalid(fieldName: string): boolean {
    const field = this.form.get(fieldName);
    return !!(field && field.invalid && field.touched);
  }

  onFile(event: Event, type: 'principal' | 'lateral' | 'interior'): void {
    this.fileSelected.emit({ event, type });
  }

  showAperturaEstabilizadores(): boolean {
    return this.form.get('gruaEstabilizadores')?.value === 'si';
  }

  readonly gruaSeguridadItems: Array<{ key: string; label: string }> = [
    { key: 'gruaSegLmi', label: 'Limitador de carga (LMI)' },
    { key: 'gruaSegAnguloRadio', label: 'Indicador ángulo y radio' },
    { key: 'gruaSegAnemometro', label: 'Anemómetro' },
    { key: 'gruaSegAntiTwoBlock', label: 'Anti-two-block' },
    { key: 'gruaSegAlarmaRetroceso', label: 'Alarma de retroceso' },
    { key: 'gruaSegPestilloGancho', label: 'Pestillo en gancho' },
    { key: 'gruaSegParoEmergencia', label: 'Paro de emergencia' },
    { key: 'gruaSegExtintor', label: 'Extintor' }
  ];
}