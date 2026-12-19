import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { BusinessService } from '../../../services/business.service';
import { EmployeeService } from '../../dashboard/usuario/talento-humano/services/employee.service';
import { EmployeeResponse } from '../../dashboard/usuario/talento-humano/models/employee.model';
import { OccupationalExam, OccupationalExamService } from './occupational-exam.service';

type MedView = 'dashboard' | 'examenes' | 'fichas' | 'historia' | 'laboratorio' | 'restricciones' | 'alertas' | 'indicadores';
type ExamStatus = 'vigente' | 'por-vencer' | 'vencido';

@Component({
  selector: 'app-medico',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './medico.component.html',
  styleUrls: ['./medico.component.scss']
})
export class MedicoComponent implements OnInit, OnDestroy {
  ruc = '';
  companyName = '';
  userEmail = '';
  userName = '';
  canManageExams = false;
  view: MedView = 'examenes';
  loading = true;
  loadError = '';
  exams: OccupationalExam[] = [];
  employees: EmployeeResponse[] = [];
  statusFilter: 'all' | ExamStatus = 'all';
  typeFilter = 'all';
  query = '';
  modalOpen = false;
  saving = false;
  formError = '';
  form: OccupationalExam = this.emptyForm();
  formFile: File | null = null;
  clearFile = false;
  workerQuery = '';
  workerLocked = '';
  workerOpen = false;
  previewOpen = false;
  previewLoading = false;
  previewError = '';
  previewName = '';
  previewUrl: SafeResourceUrl | null = null;
  private previewRaw = '';

  readonly types = [
    { id: 'PERIODICO', label: 'Aptitud periódica' },
    { id: 'PREOCUPACIONAL', label: 'Preocupacional (Ingreso)' },
    { id: 'ALTURA', label: 'Trabajo en altura' },
    { id: 'REINTEGRO', label: 'Reintegro laboral' }
  ];

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private auth: AuthService,
    private businessService: BusinessService,
    private employeeService: EmployeeService,
    private examsApi: OccupationalExamService,
    private sanitizer: DomSanitizer
  ) {}

  ngOnDestroy(): void {
    this.releasePreview();
  }

  ngOnInit(): void {
    this.ruc = this.route.snapshot.params['ruc'] || '';
    if (!this.auth.isAuthenticated() || !this.auth.hasPortalEntry() || !this.auth.userCanAccessRuc(this.ruc)) {
      this.router.navigate(['/auth/usuario-login'], { replaceUrl: true });
      return;
    }
    const user = this.auth.getCurrentUser();
    this.userEmail = user?.email || user?.username || '';
    this.userName = user?.name || user?.fullName || user?.username || 'Usuario';
    this.canManageExams = this.auth.hasRole('ROLE_ADMIN') || this.auth.hasRole('ROLE_SUPER_ADMIN');
    this.businessService.getByRuc(this.ruc).subscribe({
      next: (business) => { this.companyName = business?.name || business?.nameShort || ''; },
      error: () => { this.companyName = ''; }
    });
    this.reload();
  }

  closeModule(): void {
    this.router.navigate(['/usuario', this.ruc, 'welcome']);
  }

  setView(view: MedView): void {
    this.view = view;
  }

  reload(): void {
    this.loading = true;
    this.loadError = '';
    this.ensureEmployees();
    this.examsApi.list(this.ruc).subscribe({
      next: (rows) => {
        this.exams = rows || [];
        this.loading = false;
      },
      error: () => {
        this.exams = [];
        this.loading = false;
        this.loadError = 'No se pudieron leer los exámenes.';
      }
    });
  }

  count(status: 'all' | ExamStatus): number {
    if (status === 'all') return this.exams.length;
    return this.exams.filter(exam => this.statusOf(exam) === status).length;
  }

  viewTitle(): string {
    const titles: Record<MedView, string> = {
      dashboard: 'Dashboard',
      examenes: 'Exámenes de aptitud',
      fichas: 'Fichas médicas',
      historia: 'Historia clínica',
      laboratorio: 'Vacunación y laboratorio',
      restricciones: 'Restricciones médicas',
      alertas: 'Alertas de vigencia',
      indicadores: 'Indicadores médicos'
    };
    return titles[this.view];
  }

  filtered(): OccupationalExam[] {
    const q = this.query.trim().toLowerCase();
    return this.exams.filter(exam => {
      const status = this.statusOf(exam);
      const statusOk = this.view === 'alertas'
        ? status === 'por-vencer' || status === 'vencido'
        : this.statusFilter === 'all' || status === this.statusFilter;
      const typeOk = this.typeFilter === 'all' || exam.examType === this.typeFilter;
      const text = `${exam.employeeName || ''} ${exam.cedula || ''} ${exam.title || ''}`.toLowerCase();
      return statusOk && typeOk && (!q || text.includes(q));
    });
  }

  statusOf(exam: OccupationalExam): ExamStatus {
    const days = this.daysLeft(exam.expiryDate);
    if (days !== null && days < 0) return 'vencido';
    if (days !== null && days <= 30) return 'por-vencer';
    return 'vigente';
  }

  statusLabel(exam: OccupationalExam): string {
    const status = this.statusOf(exam);
    if (status === 'vencido') return 'Vencido';
    if (status === 'vigente') return 'Vigente';
    const days = this.daysLeft(exam.expiryDate);
    if (days === 0) return 'Por vencer · hoy';
    return `Por vencer · ${days} ${days === 1 ? 'día' : 'días'}`;
  }

  formatDmy(value?: string | null): string {
    const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value || '');
    if (!match) return '—';
    return `${match[3]}/${match[2]}/${match[1]}`;
  }

  initials(name?: string): string {
    const parts = (name || '').trim().split(/\s+/).filter(Boolean);
    return ((parts[0]?.[0] || '') + (parts[1]?.[0] || '')).toUpperCase() || '—';
  }

  positionLabel(exam: OccupationalExam): string {
    const fromExam = (exam.positionName || '').trim();
    if (fromExam) return fromExam;
    const emp = this.employeeOf(exam);
    const fromList = (emp?.positionName || emp?.position?.name || emp?.position || '').toString().trim();
    return fromList || 'Sin asignar';
  }

  areaLabel(exam: OccupationalExam): string {
    const fromExam = (exam.departmentName || '').trim();
    if (fromExam) return fromExam;
    const emp = this.employeeOf(exam);
    const fromList = (emp?.departmentName || emp?.contractorBlockName || emp?.contractorCompanyName || '').trim();
    return fromList || '—';
  }

  hasFile(exam: OccupationalExam | null | undefined): boolean {
    if (!exam) return false;
    if (exam.hasFile) return true;
    return !!((exam.filePath || '').trim() || (exam.fileName || '').trim());
  }

  photoUrl(path?: string | null): string {
    let rel = String(path || '').replace(/\\/g, '/').replace(/^\.?\/?/, '').trim();
    if (!rel) return '';
    if (/^https?:\/\//i.test(rel) || rel.startsWith('/api/')) return rel;
    if (rel.startsWith('uploads/')) rel = rel.substring('uploads/'.length);
    if (rel.startsWith('profiles/') || rel.includes('/profiles/')) return `/api/files/${rel}`;
    if (!rel.includes('/')) return `/api/files/profiles/${rel}`;
    return `/api/files/${rel}`;
  }

  openCreate(): void {
    if (!this.canManageExams) return;
    this.form = this.emptyForm();
    this.formFile = null;
    this.clearFile = false;
    this.formError = '';
    this.workerQuery = '';
    this.workerLocked = '';
    this.workerOpen = false;
    this.modalOpen = true;
    this.ensureEmployees();
  }

  openEdit(exam: OccupationalExam): void {
    if (!this.canManageExams) return;
    this.form = {
      id: exam.id,
      businessEmployeeId: exam.businessEmployeeId,
      examType: exam.examType,
      title: exam.title || '',
      detail: exam.detail || '',
      issueDate: (exam.issueDate || '').slice(0, 10),
      expiryDate: (exam.expiryDate || '').slice(0, 10),
      fileName: exam.fileName || '',
      filePath: exam.filePath || ''
    };
    this.formFile = null;
    this.clearFile = false;
    this.formError = '';
    this.workerQuery = this.examWorkerLabel(exam);
    this.workerLocked = this.workerQuery;
    this.workerOpen = false;
    this.modalOpen = true;
    this.ensureEmployees();
  }

  closeModal(): void {
    if (this.saving) return;
    this.modalOpen = false;
  }

  onFilePicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files && input.files[0] ? input.files[0] : null;
    if (!file) return;
    if (!file.name.toLowerCase().endsWith('.pdf') && file.type !== 'application/pdf') {
      this.formError = 'El certificado debe ser un PDF.';
      input.value = '';
      return;
    }
    if (file.size > 4 * 1024 * 1024) {
      this.formError = 'El PDF no puede pasar de 4 MB.';
      input.value = '';
      return;
    }
    this.formFile = file;
    this.clearFile = false;
    this.formError = '';
  }

  dropFile(): void {
    this.formFile = null;
    this.clearFile = true;
    this.form.fileName = '';
    this.form.filePath = '';
  }

  workerName(emp: EmployeeResponse): string {
    return `${emp.apellidos || ''} ${emp.nombres || emp.name || ''}`.replace(/\s+/g, ' ').trim() || 'Trabajador';
  }

  workerOption(emp: EmployeeResponse): string {
    return `${this.workerName(emp)} — CI: ${emp.cedula || '—'}`;
  }

  filteredWorkers(): EmployeeResponse[] {
    const q = this.workerQuery.trim().toLowerCase();
    const locked = this.workerLocked.trim().toLowerCase();
    const pool = !q || q === locked
      ? this.employees
      : this.employees.filter(emp => this.workerHaystack(emp).includes(q));
    return pool;
  }

  onWorkerQuery(): void {
    this.workerOpen = true;
    if (this.workerQuery.trim() !== this.workerLocked.trim()) {
      this.form.businessEmployeeId = 0;
    }
  }

  onWorkerEnter(ev: Event): void {
    if (!this.workerOpen) return;
    const rows = this.filteredWorkers();
    if (!rows.length) return;
    ev.preventDefault();
    this.pickWorker(rows[0]);
  }

  pickWorker(emp: EmployeeResponse, ev?: Event): void {
    ev?.preventDefault();
    this.form.businessEmployeeId = emp.id;
    this.workerQuery = this.workerOption(emp);
    this.workerLocked = this.workerQuery;
    this.workerOpen = false;
    this.formError = '';
  }

  clearWorker(ev?: Event): void {
    ev?.preventDefault();
    this.form.businessEmployeeId = 0;
    this.workerQuery = '';
    this.workerLocked = '';
    this.workerOpen = true;
  }

  closeWorkerList(): void {
    setTimeout(() => { this.workerOpen = false; }, 160);
  }

  filePrimary(): string {
    if (this.formFile) return this.formFile.name;
    if (this.form.fileName) return this.form.fileName;
    return 'Seleccionar archivo PDF del certificado';
  }

  fileSecondary(): string {
    if (this.formFile) return `PDF seleccionado · ${this.fileSize(this.formFile.size)}`;
    if (this.form.fileName) return 'PDF ya adjunto · puede reemplazarlo';
    return 'Formato PDF únicamente · Tamaño máximo 4 MB';
  }

  fileUrl(path?: string | null): string {
    const clean = String(path || '').replace(/^\/+/, '');
    return clean ? `/api/files/${clean}` : '';
  }

  openFile(exam: OccupationalExam, ev?: Event): void {
    ev?.preventDefault();
    ev?.stopPropagation();
    if (!exam?.id || !this.hasFile(exam)) return;
    this.releasePreview();
    this.previewOpen = true;
    this.previewLoading = true;
    this.previewError = '';
    this.previewName = exam.fileName || exam.title || 'Certificado';
    this.examsApi.file(this.ruc, exam.id).subscribe({
      next: (blob) => {
        const pdf = blob.type === 'application/pdf' ? blob : new Blob([blob], { type: 'application/pdf' });
        this.previewRaw = URL.createObjectURL(pdf);
        this.previewUrl = this.sanitizer.bypassSecurityTrustResourceUrl(this.previewRaw);
        this.previewLoading = false;
      },
      error: () => {
        this.previewLoading = false;
        this.previewError = 'No se pudo abrir el certificado.';
      }
    });
  }

  closePreview(): void {
    this.previewOpen = false;
    this.previewLoading = false;
    this.previewError = '';
    this.releasePreview();
  }

  save(): void {
    if (!this.canManageExams) return;
    if (!this.form.businessEmployeeId) {
      this.formError = 'Seleccione el trabajador.';
      return;
    }
    this.saving = true;
    this.formError = '';
    const body = { ...this.form, businessEmployeeId: Number(this.form.businessEmployeeId) };
    this.examsApi.save(this.ruc, body, this.formFile, this.clearFile).subscribe({
      next: () => {
        this.saving = false;
        this.modalOpen = false;
        this.reload();
      },
      error: (err) => {
        this.saving = false;
        this.formError = err?.error?.message || 'No se pudo guardar el examen.';
      }
    });
  }

  remove(exam?: OccupationalExam): void {
    if (!this.canManageExams) return;
    const id = exam?.id || this.form.id;
    if (!id || !confirm('¿Quitar este examen de la lista?')) return;
    this.saving = true;
    this.examsApi.remove(this.ruc, id).subscribe({
      next: () => {
        this.saving = false;
        this.modalOpen = false;
        this.reload();
      },
      error: () => {
        this.saving = false;
        this.formError = 'No se pudo quitar el examen.';
      }
    });
  }

  printReport(): void {
    window.print();
  }

  private employeeOf(exam: OccupationalExam): EmployeeResponse | undefined {
    return this.employees.find(emp =>
      Number(emp.id) === Number(exam.businessEmployeeId)
      || (!!exam.cedula && emp.cedula === exam.cedula)
    );
  }

  private ensureEmployees(): void {
    if (this.employees.length) return;
    this.employeeService.getEmployeesByBusinessRucPaginated(this.ruc, {
      page: 0,
      size: 300,
      activeOnly: true,
      sortBy: 'apellidos',
      sortDir: 'asc'
    }).subscribe({
      next: (page) => { this.employees = page?.content || []; },
      error: () => { this.employees = []; }
    });
  }

  private emptyForm(): OccupationalExam {
    return {
      businessEmployeeId: 0,
      examType: 'PERIODICO',
      title: '',
      detail: '',
      issueDate: '',
      expiryDate: '',
      fileName: '',
      filePath: ''
    };
  }

  private examWorkerLabel(exam: { employeeName?: string; cedula?: string; businessEmployeeId?: number }): string {
    const emp = this.employees.find(row => Number(row.id) === Number(exam.businessEmployeeId));
    if (emp) return this.workerOption(emp);
    const name = (exam.employeeName || '').trim();
    const cedula = (exam.cedula || '').trim();
    if (name && cedula) return `${name} — CI: ${cedula}`;
    return name;
  }

  private workerHaystack(emp: EmployeeResponse): string {
    return `${emp.apellidos || ''} ${emp.nombres || ''} ${emp.name || ''} ${emp.cedula || ''}`.toLowerCase();
  }

  private releasePreview(): void {
    if (this.previewRaw) URL.revokeObjectURL(this.previewRaw);
    this.previewRaw = '';
    this.previewUrl = null;
  }

  private fileSize(bytes: number): string {
    if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  }

  private daysLeft(value?: string | null): number | null {
    const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value || '');
    if (!match) return null;
    const end = new Date(+match[1], +match[2] - 1, +match[3]);
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    return Math.round((end.getTime() - today.getTime()) / 86400000);
  }
}
