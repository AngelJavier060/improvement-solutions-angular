import { Component, HostListener, Input, OnInit, OnChanges, OnDestroy, SimpleChanges, Output, EventEmitter, TemplateRef, ViewChild, ViewContainerRef } from '@angular/core';
import { Overlay, OverlayRef } from '@angular/cdk/overlay';
import { TemplatePortal } from '@angular/cdk/portal';
import { EmployeeCourseService, EmployeeCourseResponse, CreateEmployeeCourseRequest } from '../services/employee-course.service';
import { CourseCertificationService, CourseCertification } from '../../../../../services/course-certification.service';
import { AuthService } from '../../../../../core/services/auth.service';
import { ThFilePreviewService } from '../services/th-file-preview.service';

@Component({
  selector: 'app-employee-courses',
  templateUrl: './employee-courses.component.html',
  styleUrls: ['./employee-courses.component.scss']
})
export class EmployeeCoursesComponent implements OnInit, OnChanges, OnDestroy {
  @Input() employeeId!: number;
  @Input() employeeCedula!: string;
  @Input() employeeName = '';
  @Input() employeePhoto = '';
  @Input() employeePosition = '';
  @Input() employeeArea = '';
  @Input() employeeCompany = '';
  @Input() employeeEmail = '';
  @Output() changed = new EventEmitter<void>();
  @Output() openWorkers = new EventEmitter<void>();

  @ViewChild('uploadFormTpl') uploadFormTpl?: TemplateRef<unknown>;

  courses: EmployeeCourseResponse[] = [];
  catalog: CourseCertification[] = [];

  loading = false;
  saving = false;
  error: string | null = null;
  canWrite = false;

  // Form inputs
  selectedCourseId: string = '';
  issueDate: string = '';
  expiryDate: string = '';
  hours: string = '';
  score: string = '';
  observations: string = '';
  selectedFiles: File[] = [];
  showUpload = false;
  courseFilter: 'all' | 'expired' | 'valid' = 'all';
  courseQuery = '';
  photoFailed = false;
  private uploadOverlay: OverlayRef | null = null;

  // Confirmación de renovación
  showRenewConfirm = false;
  renewTarget: EmployeeCourseResponse | null = null;
  // Formulario de renovación (modal independiente)
  showRenewForm = false;
  renewSaving = false;
  renewIssueDate: string = '';
  renewExpiryDate: string = '';
  renewHours: string = '';
  renewScore: string = '';
  renewObservations: string = '';
  renewFiles: File[] = [];
  renewFileError: string | null = null;
  renewCourseName: string = '';

  showEditForm = false;
  editSaving = false;
  editTarget: EmployeeCourseResponse | null = null;
  editCourseName = '';
  editIssueDate = '';
  editExpiryDate = '';
  editHours = '';
  editScore = '';
  editObservations = '';
  editFiles: File[] = [];
  editFileError: string | null = null;

  constructor(
    private employeeCourseService: EmployeeCourseService,
    private courseCatalogService: CourseCertificationService,
    private authService: AuthService,
    private filePreview: ThFilePreviewService,
    private overlay: Overlay,
    private vcr: ViewContainerRef
  ) {}

  ngOnDestroy(): void {
    this.filePreview.close();
    this.disposeUpload();
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.showUpload) this.closeUpload();
  }

  ngOnInit(): void {
    this.canWrite = this.authService.canWrite();
    this.loadCatalog();
    this.loadCourses();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['employeePhoto']) this.photoFailed = false;
    if (changes['employeeId'] || changes['employeeCedula']) {
      this.loadCourses();
    }
  }

  loadCatalog(): void {
    this.courseCatalogService.getAll().subscribe({
      next: (items) => (this.catalog = items || []),
      error: (err) => console.error('Error loading course catalog', err)
    });
  }

  loadCourses(): void {
    if (!this.employeeId) return;
    this.loading = true;
    // Siempre pedir con histórico; el filtrado visible lo maneja filteredCourses() según el toggle
    this.employeeCourseService.getByBusinessEmployeeId(this.employeeId, true).subscribe({
      next: (items) => {
        this.courses = items || [];
        this.loading = false;
      },
      error: (err) => {
        console.error('Error loading employee courses', err);
        this.loading = false;
      }
    });
  }

  // Lista vigente: último curso activo. El histórico vive en la pestaña Histórico.
  filteredCourses(): EmployeeCourseResponse[] {
    const items = this.courses || [];
    const hasActive = items.some(c => (c as any).active !== undefined);
    const base = hasActive ? items.filter(c => (c as any).active !== false) : items;

    const score = (c: EmployeeCourseResponse): number => {
      const toTs = (d?: string) => {
        if (!d) return Number.NEGATIVE_INFINITY;
        const t = new Date(d as string).getTime();
        return isNaN(t) ? Number.NEGATIVE_INFINITY : t;
      };
      const exp = toTs(c.expiry_date);
      if (exp !== Number.NEGATIVE_INFINITY) return exp;
      return toTs(c.issue_date);
    };

    const byCourse = new Map<number, EmployeeCourseResponse>();
    for (const c of base) {
      const id = ((c as any)?.course?.id ?? -1) as number;
      const prev = byCourse.get(id);
      if (!prev || score(c) > score(prev)) {
        byCourse.set(id, c);
      }
    }

    const visible = Array.from(byCourse.values());
    visible.sort((a, b) => ((a as any)?.course?.name || '').localeCompare(((b as any)?.course?.name || '')));
    return visible;
  }

  onFilesSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (input.files && input.files.length) this.selectedFiles = Array.from(input.files);
  }

  clearForm(): void {
    this.selectedCourseId = '';
    this.issueDate = '';
    this.expiryDate = '';
    this.hours = '';
    this.score = '';
    this.observations = '';
    this.selectedFiles = [];
  }

  createCourse(): void {
    if (!this.employeeId || !this.selectedCourseId) {
      this.error = 'Seleccione el curso/certificación';
      return;
    }
    this.saving = true;
    this.error = null;

    const req: CreateEmployeeCourseRequest = {
      business_employee_id: this.employeeId,
      course_certification_id: Number(this.selectedCourseId),
      issue_date: this.issueDate || undefined,
      expiry_date: this.expiryDate || undefined,
      hours: this.hours ? Number(this.hours) : undefined,
      score: this.score || undefined,
      observations: this.observations || undefined,
      files: this.selectedFiles && this.selectedFiles.length ? this.selectedFiles : undefined
    };

    this.employeeCourseService.create(req).subscribe({
      next: () => {
        this.saving = false;
        this.clearForm();
        this.showUpload = false;
        this.disposeUpload();
        this.loadCourses();
        this.changed.emit();
      },
      error: (err) => {
        console.error('Error creating course', err);
        const serverMsg = (err?.error && (err.error.message || err.error.error || (typeof err.error === 'string' ? err.error : null))) || err?.message;
        this.error = serverMsg ? `Error al crear registro: ${serverMsg}` : 'No se pudo crear el registro';
        this.saving = false;
      }
    });
  }

  deleteCourse(item: EmployeeCourseResponse): void {
    if (!confirm('¿Eliminar este curso/certificación?')) return;
    this.employeeCourseService.delete(item.id).subscribe({
      next: () => { this.loadCourses(); this.changed.emit(); },
      error: (err) => console.error('Error deleting course', err)
    });
  }

  openUpload(): void {
    if (!this.canWrite) return;
    this.error = null;
    this.showUpload = true;
    setTimeout(() => this.mountUpload(), 0);
  }

  closeUpload(): void {
    if (this.saving) return;
    this.showUpload = false;
    this.disposeUpload();
  }

  visibleCourses(): EmployeeCourseResponse[] {
    const q = this.courseQuery.trim().toLowerCase();
    return this.filteredCourses().filter(c => {
      const status = this.getExpiryStatus(c.expiry_date);
      const tabOk = this.courseFilter === 'all'
        || (this.courseFilter === 'expired' && status === 'Caducado')
        || (this.courseFilter === 'valid' && status !== 'Caducado');
      const text = `${c.course?.name || ''} ${c.observations || ''}`.toLowerCase();
      return tabOk && (!q || text.includes(q));
    });
  }

  statusCount(kind: 'all' | 'expired' | 'valid'): number {
    const rows = this.filteredCourses();
    if (kind === 'all') return rows.length;
    if (kind === 'expired') return rows.filter(c => this.getExpiryStatus(c.expiry_date) === 'Caducado').length;
    return rows.filter(c => this.getExpiryStatus(c.expiry_date) !== 'Caducado').length;
  }

  pillClass(dateStr?: string | null): string {
    const status = this.getExpiryStatus(dateStr);
    if (status === 'Caducado') return 'is-bad';
    if (status === 'Próximo a vencer') return 'is-soon';
    if (status === 'Vigente') return 'is-ok';
    return '';
  }

  daysLabel(dateStr?: string | null): string {
    const raw = this.getDaysLeft(dateStr);
    const n = Number(raw);
    if (!Number.isFinite(n)) return '—';
    return `${n} ${Math.abs(n) === 1 ? 'día' : 'días'}`;
  }

  showPhoto(): boolean {
    return !!this.employeePhoto && !this.photoFailed;
  }

  workerInitials(): string {
    const parts = this.employeeName.trim().split(/\s+/).filter(Boolean);
    return ((parts[0]?.[0] || '') + (parts[1]?.[0] || '')).toUpperCase() || '—';
  }

  cleanMeta(value: string): string {
    const text = (value || '').trim();
    return text === '—' || text === '-' ? '' : text;
  }

  workplaceLine(): string {
    return [this.cleanMeta(this.employeeArea), this.cleanMeta(this.employeeCompany)].filter(Boolean).join(' · ');
  }

  filePrimary(): string {
    if (!this.selectedFiles.length) return 'Seleccionar o arrastrar archivos PDF';
    if (this.selectedFiles.length === 1) return this.selectedFiles[0].name;
    return `${this.selectedFiles.length} archivos PDF seleccionados`;
  }

  fileSecondary(): string {
    if (!this.selectedFiles.length) return 'Puede adjuntar uno o varios archivos PDF';
    return 'Listos para adjuntar al expediente del trabajador';
  }

  private mountUpload(): void {
    if (!this.uploadFormTpl) return;
    this.disposeUpload();
    this.uploadOverlay = this.overlay.create({
      hasBackdrop: true,
      backdropClass: 'dp-fly-backdrop',
      panelClass: 'ed-renew-panel',
      scrollStrategy: this.overlay.scrollStrategies.block(),
      positionStrategy: this.overlay.position().global().centerHorizontally().centerVertically(),
      width: '100vw',
      height: '100vh',
      maxWidth: '100vw',
      maxHeight: '100vh'
    });
    this.uploadOverlay.attach(new TemplatePortal(this.uploadFormTpl, this.vcr));
    this.uploadOverlay.backdropClick().subscribe(() => this.closeUpload());
  }

  private disposeUpload(): void {
    if (this.uploadOverlay) {
      try { this.uploadOverlay.dispose(); } catch { /* ignore */ }
      this.uploadOverlay = null;
    }
  }

  openFile(file: { file: string; file_name?: string; file_type?: string }): void {
    this.filePreview.open(file);
  }

  // === Helpers de vigencia ===
  getDaysLeft(dateStr?: string | null): string {
    if (!dateStr) return '-';
    try {
      const end = new Date(dateStr as string);
      if (isNaN(end.getTime())) return '-';
      const today = new Date();
      end.setHours(0,0,0,0);
      today.setHours(0,0,0,0);
      const diffMs = end.getTime() - today.getTime();
      const days = Math.round(diffMs / (1000 * 60 * 60 * 24));
      return String(days);
    } catch {
      return '-';
    }
  }

  getExpiryStatus(dateStr?: string | null): string {
    if (!dateStr) return '-';
    const v = Number(this.getDaysLeft(dateStr));
    if (isNaN(v)) return '-';
    if (v < 0) return 'Caducado';
    if (v <= 30) return 'Próximo a vencer';
    return 'Vigente';
  }

  getExpiryBadgeClass(dateStr?: string | null): string {
    const status = this.getExpiryStatus(dateStr);
    if (status === 'Caducado') return 'bg-danger';
    if (status === 'Próximo a vencer') return 'bg-warning text-dark';
    if (status === 'Vigente') return 'bg-success';
    return 'bg-secondary';
  }

  // === Edición ===
  openEdit(c: EmployeeCourseResponse): void {
    this.editTarget = c;
    this.editCourseName = (c as any)?.course?.name || 'curso';
    this.editIssueDate = this.toInputDate(c.issue_date);
    this.editExpiryDate = this.toInputDate(c.expiry_date);
    this.editHours = c.hours != null ? String(c.hours) : '';
    this.editScore = c.score || '';
    this.editObservations = c.observations || '';
    this.editFiles = [];
    this.editFileError = null;
    this.showEditForm = true;
  }

  cancelEditForm(): void {
    this.showEditForm = false;
    this.editSaving = false;
    this.editTarget = null;
    this.editCourseName = '';
    this.editIssueDate = '';
    this.editExpiryDate = '';
    this.editHours = '';
    this.editScore = '';
    this.editObservations = '';
    this.editFiles = [];
    this.editFileError = null;
  }

  onEditFilesSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (input.files && input.files.length) this.editFiles = Array.from(input.files);
  }

  submitEdit(): void {
    if (!this.editTarget) return;
    if (this.editIssueDate && this.editExpiryDate && this.editIssueDate > this.editExpiryDate) {
      this.editFileError = 'La fecha de emisión no puede ser posterior a la fecha de expiración.';
      return;
    }
    this.editSaving = true;
    this.employeeCourseService.update(this.editTarget.id, {
      issue_date: this.editIssueDate || undefined,
      expiry_date: this.editExpiryDate || undefined,
      hours: this.editHours ? Number(this.editHours) : undefined,
      score: this.editScore || undefined,
      observations: this.editObservations || undefined,
      files: this.editFiles.length ? this.editFiles : undefined
    }).subscribe({
      next: () => {
        this.editSaving = false;
        this.cancelEditForm();
        this.loadCourses();
        this.changed.emit();
      },
      error: (err) => {
        console.error('Error actualizando curso', err);
        this.editSaving = false;
        this.editFileError = err?.error?.message || 'No se pudo guardar la edición.';
      }
    });
  }

  private toInputDate(value?: string | null): string {
    if (!value) return '';
    const s = String(value);
    return s.length >= 10 ? s.substring(0, 10) : s;
  }

  // === Renovación ===
  renewCourse(c: EmployeeCourseResponse): void {
    try {
      this.selectedCourseId = String((c as any)?.course?.id ?? '');
      this.observations = `Renovación de ${(c as any)?.course?.name || 'curso'}`;
      const today = new Date();
      const mm = String(today.getMonth() + 1).padStart(2, '0');
      const dd = String(today.getDate()).padStart(2, '0');
      this.issueDate = `${today.getFullYear()}-${mm}-${dd}`;
      this.expiryDate = '';
      this.hours = '';
      this.score = '';
      this.selectedFiles = [];
    } catch (e) {
      console.error('Error preparando renovación de curso', e);
    }
  }

  openRenewConfirm(c: EmployeeCourseResponse): void {
    this.renewTarget = c;
    this.showRenewConfirm = true;
  }

  closeRenewConfirm(): void {
    this.showRenewConfirm = false;
    this.renewTarget = null;
  }

  confirmRenew(): void {
    // Preparar modal de renovación sin tocar el formulario principal
    if (this.renewTarget) {
      this.renewCourseName = (this.renewTarget as any)?.course?.name || 'curso';
      const today = new Date();
      const mm = String(today.getMonth() + 1).padStart(2, '0');
      const dd = String(today.getDate()).padStart(2, '0');
      this.renewIssueDate = `${today.getFullYear()}-${mm}-${dd}`;
      this.renewExpiryDate = '';
      this.renewHours = '';
      this.renewScore = '';
      this.renewObservations = `Renovación de ${this.renewCourseName}`;
      this.renewFiles = [];
      this.renewFileError = null;
    }
    this.showRenewConfirm = false;
    this.showRenewForm = true;
  }

  onRenewFilesSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (input.files && input.files.length) this.renewFiles = Array.from(input.files);
  }

  cancelRenewForm(): void {
    this.showRenewForm = false;
    this.renewSaving = false;
    this.renewIssueDate = '';
    this.renewExpiryDate = '';
    this.renewHours = '';
    this.renewScore = '';
    this.renewObservations = '';
    this.renewFiles = [];
    this.renewFileError = null;
    this.renewCourseName = '';
    this.renewTarget = null;
  }

  submitRenewal(): void {
    if (!this.employeeId || !this.renewTarget) return;
    if (!this.renewFiles || this.renewFiles.length === 0) {
      this.renewFileError = 'Adjunte al menos un archivo PDF.';
      return;
    }
    if (this.renewIssueDate && this.renewExpiryDate && this.renewIssueDate > this.renewExpiryDate) {
      this.renewFileError = 'La fecha de emisión no puede ser posterior a la fecha de expiración.';
      return;
    }
    this.renewSaving = true;
    const req: CreateEmployeeCourseRequest = {
      business_employee_id: this.employeeId,
      course_certification_id: Number((this.renewTarget as any)?.course?.id),
      issue_date: this.renewIssueDate || undefined,
      expiry_date: this.renewExpiryDate || undefined,
      hours: this.renewHours ? Number(this.renewHours) : undefined,
      score: this.renewScore || undefined,
      observations: this.renewObservations || undefined,
      files: this.renewFiles
    };
    this.employeeCourseService.create(req).subscribe({
      next: () => {
        this.renewSaving = false;
        this.cancelRenewForm();
        this.loadCourses();
        this.changed.emit();
      },
      error: (err) => {
        console.error('Error creando renovación de curso', err);
        this.renewSaving = false;
        this.renewFileError = 'No se pudo completar la renovación.';
      }
    });
  }
}
