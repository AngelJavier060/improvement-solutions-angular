import { Component, OnInit, Inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { BusinessService } from '../../../../services/business.service';
import { FileService } from '../../../../services/file.service';
import { environment } from '../../../../../environments/environment';
import { MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';

@Component({
  selector: 'app-nueva-empresa',
  templateUrl: './nueva-empresa.component.html',
  styleUrls: ['./nueva-empresa.component.scss']
})
export class NuevaEmpresaComponent implements OnInit {
  empresaForm: FormGroup;
  loading = false;
  error = '';
  submitted = false;
  logoFile: File | null = null;
  logoPreviewUrl: string | null = null;
  logoError: string | null = null;
  constructor(
    private fb: FormBuilder,
    private businessService: BusinessService,
    private fileService: FileService,
    private router: Router,
    public dialogRef: MatDialogRef<NuevaEmpresaComponent>,
    @Inject(MAT_DIALOG_DATA) public data: any
  ) {
    this.empresaForm = this.fb.group({
      ruc: ['', [Validators.required, Validators.pattern(/^[0-9]{13}$/)]],
      taxId: ['', [Validators.maxLength(20)]],
      name: ['', [Validators.required, Validators.maxLength(255)]],
      nameShort: ['', [Validators.maxLength(50)]],
      legalRepresentative: ['', [Validators.required, Validators.maxLength(255)]],
      email: ['', [Validators.required, Validators.email, Validators.maxLength(255)]],
      website: ['', [this.optionalWebsite]],
      address: ['', [Validators.required, Validators.maxLength(2000)]],
      city: ['', [Validators.maxLength(100)]],
      province: ['', [Validators.maxLength(100)]],
      country: ['Ecuador', [Validators.maxLength(100)]],
      postalCode: ['', [Validators.maxLength(20)]],
      phone: ['', [Validators.required, Validators.maxLength(40)]],
      sector: ['', [Validators.maxLength(255)]],
      employeesCount: [null, [Validators.min(0), Validators.max(1000000)]],
      description: ['', [Validators.maxLength(8000)]],
      status: ['active']
    });
  }

  ngOnInit(): void {
  }
  get f(): any {
    return this.empresaForm.controls;
  }

  /** Aviso visible mientras Guardar está deshabilitado. */
  get pendingIssues(): string[] {
    const labels: Record<string, string> = {
      ruc: 'RUC',
      taxId: 'Tax ID',
      name: 'Razón social',
      nameShort: 'Nombre corto',
      legalRepresentative: 'Representante legal',
      email: 'Correo',
      website: 'Sitio web',
      address: 'Dirección',
      city: 'Ciudad',
      province: 'Provincia',
      phone: 'Teléfono',
      sector: 'Sector',
      employeesCount: 'Número de empleados',
      description: 'Descripción'
    };
    const issues: string[] = [];
    Object.keys(this.empresaForm.controls).forEach(key => {
      const control = this.empresaForm.get(key);
      if (!control || control.valid || !control.errors) return;
      const label = labels[key] || key;
      const errors = control.errors;
      if (errors['required']) issues.push(`${label} es obligatorio.`);
      if (errors['maxlength']) {
        const max = errors['maxlength'].requiredLength;
        const actual = errors['maxlength'].actualLength;
        issues.push(`${label} tiene ${actual} caracteres y el máximo es ${max}.`);
      }
      if (errors['pattern'] && key === 'ruc') issues.push('El RUC debe tener exactamente 13 dígitos, sin letras ni guiones.');
      if (errors['email']) issues.push('El correo no tiene un formato válido.');
      if (errors['website']) issues.push('El sitio web no es válido. Déjelo vacío o escríbalo como https://empresa.com.');
      if (errors['min'] || errors['max']) issues.push(`${label} está fuera del rango permitido.`);
    });
    return issues;
  }

  private optionalWebsite(control: { value: string | null }): { website: true } | null {
    const value = (control?.value || '').trim();
    if (!value) return null;
    const withProtocol = /^https?:\/\//i.test(value) ? value : `https://${value}`;
    try {
      const url = new URL(withProtocol);
      if (!url.hostname.includes('.')) return { website: true };
      return null;
    } catch {
      return { website: true };
    }
  }

  onFileSelected(event: any): void {
    const file = event.target.files[0];
    if (file) {
      // Validar el tipo de archivo
      if (!file.type.startsWith('image/')) {
        this.logoError = 'Por favor seleccione una imagen válida';
        this.logoFile = null;
        this.logoPreviewUrl = null;
        return;
      }

      // Validar el tamaño (máximo 2MB)
      if (file.size > 2 * 1024 * 1024) {
        this.logoError = 'La imagen no debe exceder 2MB';
        this.logoFile = null;
        this.logoPreviewUrl = null;
        return;
      }

      this.logoFile = file;
      this.logoError = null;

      // Crear preview
      const reader = new FileReader();
      reader.onload = () => {
        this.logoPreviewUrl = reader.result as string;
      };
      reader.readAsDataURL(file);
    }
  }
  onSubmit(): void {
    this.submitted = true;
    this.error = '';

    if (this.empresaForm.invalid) {
      // Resaltamos los campos con error
      Object.keys(this.empresaForm.controls).forEach(key => {
        const control = this.empresaForm.get(key);
        if (control?.invalid) {
          control.markAsDirty();
        }
      });
      return;
    }

    this.loading = true;// Si hay un logo seleccionado, súbelo primero
    if (this.logoFile) {
      // Crear FormData objeto explícitamente para asegurar que la solicitud multipart se forme correctamente
      const formData = new FormData();
      formData.append('file', this.logoFile);
      
      // Usar el método HTTP directamente para asegurar que se envíe como multipart/form-data
      this.fileService.uploadFileToDirectory('logos', this.logoFile).subscribe({
        next: (response) => {
          // Agregar la URL del logo al formulario
          const empresaData = {
            ...this.empresaForm.value,
            logo: response.url
          };
          this.createBusiness(empresaData);
        },
        error: (err) => {
          this.error = 'Error al subir el logo: ' + (err.error?.message || err.message || 'Error desconocido');
          this.loading = false;
          console.error('Error al subir logo:', err);
        }
      });
    } else {
      // Si no hay logo, crear la empresa directamente
      this.createBusiness(this.empresaForm.value);
    }
  }  private createBusiness(empresaData: any): void {
    console.log('Intentando crear empresa con datos:', JSON.stringify(empresaData, null, 2));
    this.businessService.create(empresaData).subscribe({
      next: (response: any) => {
        console.log('Empresa creada con éxito, ID:', response.id);
        
        // Deshabilitar el indicador de carga
        this.loading = false;
        
        // Cerrar el diálogo y notificar al componente padre que debe refrescar la lista
        this.dialogRef.close('refresh');
      },
      error: (err) => {
        const backendMsg = (err?.error && typeof err.error === 'object' && 'message' in err.error)
          ? (err.error as any).message
          : (typeof err?.error === 'string' ? err.error : (err?.message || 'Error desconocido'));
        this.error = 'Error al crear la empresa: ' + backendMsg;
        console.error('Error en createBusiness:', err);
        this.loading = false;
      }
    });
  }
  cancelar(): void {
    this.dialogRef.close();
  }
}
