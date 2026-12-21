import { Component, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { EntidadRemitente } from '../../../../../models/entidad-remitente.model';
import { EntidadRemitenteService } from '../../../../../services/entidad-remitente.service';
import {
  FLEET_DOC_CATEGORIES,
  fleetDocCategoryLabel
} from '../../../../../models/tipo-documento-vehiculo.model';

@Component({
  selector: 'app-lista-entidad-remitente',
  templateUrl: './lista-entidad-remitente.component.html',
  styleUrls: ['./lista-entidad-remitente.component.scss']
})
export class ListaEntidadRemitenteComponent implements OnInit {
  items: EntidadRemitente[] = [];
  filteredItems: EntidadRemitente[] = [];
  searchTerm = '';
  categoryFilter = '';
  readonly categoryOptions = FLEET_DOC_CATEGORIES;
  loading = true;
  error = '';

  constructor(private service: EntidadRemitenteService, private router: Router) {}

  ngOnInit(): void {
    this.loadItems();
  }

  loadItems(): void {
    this.loading = true;
    this.service.getAll().subscribe({
      next: (data) => {
        this.items = data;
        this.applyFilter();
        this.loading = false;
      },
      error: (err) => {
        this.error = 'Error al cargar los datos';
        this.loading = false;
        console.error(err);
      }
    });
  }

  deleteItem(id: number): void {
    if (confirm('¿Está seguro de eliminar este registro?')) {
      this.service.delete(id).subscribe({
        next: () => this.loadItems(),
        error: (err) => {
          this.error = 'Error al eliminar el registro';
          console.error(err);
        }
      });
    }
  }

  goToNew(): void {
    this.router.navigate(['dashboard/admin/configuracion/entidad-remitente/nueva']);
  }

  goToEdit(id: number): void {
    this.router.navigate(['dashboard/admin/configuracion/entidad-remitente/editar', id]);
  }

  goBack(): void {
    this.router.navigate(['dashboard/admin/configuracion']);
  }

  categoryLabel(code: string | null | undefined): string {
    return fleetDocCategoryLabel(code);
  }

  onSearchChange(): void {
    this.applyFilter();
  }

  clearFilters(): void {
    this.searchTerm = '';
    this.categoryFilter = '';
    this.applyFilter();
  }

  applyFilter(): void {
    const q = this.normalizeText(this.searchTerm);
    this.filteredItems = this.items.filter(item => {
      if (this.categoryFilter && (item.category || '') !== this.categoryFilter) {
        return false;
      }
      if (!q) return true;
      const blob = [
        item.name,
        item.description,
        this.categoryLabel(item.category),
        item.category
      ]
        .map(v => this.normalizeText(v))
        .join(' ');
      return blob.includes(q);
    });
  }

  private normalizeText(value: unknown): string {
    return String(value ?? '')
      .trim()
      .toLowerCase()
      .normalize('NFD')
      .replace(/\p{M}/gu, '');
  }
}
