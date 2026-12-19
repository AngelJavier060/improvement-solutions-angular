import {
  Component, EventEmitter, HostListener, Input, OnChanges, OnDestroy, Output, SimpleChanges, TemplateRef, ViewChild, ViewContainerRef
} from '@angular/core';
import { Overlay, OverlayRef } from '@angular/cdk/overlay';
import { TemplatePortal } from '@angular/cdk/portal';
import {
  EmployeeResumeDraftService,
  ResumeDraft,
  ResumeEducation,
  ResumeExperience,
  ResumeReference,
  ResumeSkill
} from '../services/employee-resume-draft.service';
import { ThFilePreviewService } from '../services/th-file-preview.service';

type Section = 'experience' | 'education' | 'skills' | 'references';

@Component({
  selector: 'app-employee-resume',
  templateUrl: './employee-resume.component.html',
  styleUrls: ['./employee-resume.component.scss']
})
export class EmployeeResumeComponent implements OnChanges, OnDestroy {
  @Input() employeeId: number | null = null;
  @Input() section: Section = 'experience';
  @Input() employeeCedula = '';
  @Input() employeeName = '';
  @Input() employeePhoto = '';
  @Input() employeePosition = '';
  @Input() employeeArea = '';
  @Input() employeeCompany = '';
  @Input() employeeEmail = '';
  @Output() openWorkers = new EventEmitter<void>();

  @ViewChild('formTpl') formTpl?: TemplateRef<unknown>;
  @ViewChild('experienceFormTpl') experienceFormTpl?: TemplateRef<unknown>;
  @ViewChild('educationFormTpl') educationFormTpl?: TemplateRef<unknown>;
  @ViewChild('skillFormTpl') skillFormTpl?: TemplateRef<unknown>;
  @ViewChild('referenceFormTpl') referenceFormTpl?: TemplateRef<unknown>;

  draft: ResumeDraft = this.store.empty();
  ready = false;
  notice = '';
  fileError = '';
  editingId = '';
  pendingFile: File | null = null;
  saving = false;
  expQuery = '';
  eduQuery = '';
  skillQuery = '';
  refQuery = '';
  photoFailed = false;

  experienceForm: ResumeExperience = this.blankExperience();
  educationForm: ResumeEducation = this.blankEducation();
  skillForm: ResumeSkill = this.blankSkill();
  referenceForm: ResumeReference = this.blankReference();

  private overlayRef: OverlayRef | null = null;

  constructor(
    private store: EmployeeResumeDraftService,
    private overlay: Overlay,
    private vcr: ViewContainerRef,
    private filePreview: ThFilePreviewService
  ) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['employeePhoto']) this.photoFailed = false;
    if (changes['employeeId'] || changes['section']) {
      this.closeModal();
      this.reload();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.overlayRef) this.closeModal();
  }

  ngOnDestroy(): void {
    this.closeModal();
    this.filePreview.close();
  }

  async reload(): Promise<void> {
    this.ready = false;
    try {
      this.draft = await this.store.load(this.employeeId);
    } catch {
      this.draft = this.store.empty();
      this.notice = 'No se pudo cargar la lista del servidor.';
    }
    this.ready = true;
  }

  title(): string {
    if (this.section === 'education') return 'Formación académica';
    if (this.section === 'skills') return 'Habilidades técnicas';
    if (this.section === 'references') return 'Referencias';
    return 'Experiencia laboral previa';
  }

  addLabel(): string {
    if (this.section === 'education') return 'Agregar formación';
    if (this.section === 'skills') return 'Agregar habilidad';
    if (this.section === 'references') return 'Agregar referencia';
    return 'Agregar experiencia';
  }

  openAdd(): void {
    this.editingId = '';
    this.pendingFile = null;
    this.fileError = '';
    this.experienceForm = this.blankExperience();
    this.educationForm = this.blankEducation();
    this.skillForm = this.blankSkill();
    this.referenceForm = this.blankReference();
    if (this.section === 'experience') this.openExperienceModal();
    else if (this.section === 'education') this.openEducationModal();
    else if (this.section === 'skills') this.openSkillModal();
    else this.openReferenceModal();
  }

  openEditExperience(row: ResumeExperience): void {
    this.editingId = row.id;
    this.pendingFile = null;
    this.fileError = '';
    this.experienceForm = { ...row };
    this.openExperienceModal();
  }

  openEditEducation(row: ResumeEducation): void {
    this.editingId = row.id;
    this.pendingFile = null;
    this.fileError = '';
    this.educationForm = { ...row };
    this.openEducationModal();
  }

  openEditSkill(row: ResumeSkill): void {
    this.editingId = row.id;
    this.pendingFile = null;
    this.fileError = '';
    this.skillForm = { ...row, area: this.areaLabel(row.area) };
    this.openSkillModal();
  }

  openEditReference(row: ResumeReference): void {
    this.editingId = row.id;
    this.pendingFile = null;
    this.fileError = '';
    this.referenceForm = { ...row };
    this.openReferenceModal();
  }

  pickFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files && input.files[0];
    input.value = '';
    if (!file) return;
    if (file.type && file.type !== 'application/pdf') {
      this.fileError = 'El respaldo debe ser un PDF.';
      return;
    }
    if (file.size > 4 * 1024 * 1024) {
      this.fileError = 'El PDF no puede pasar de 4 MB en esta vista previa.';
      return;
    }
    this.fileError = '';
    this.pendingFile = file;
    this.currentForm().fileName = file.name;
  }

  clearPendingFile(): void {
    this.pendingFile = null;
    this.currentForm().fileName = '';
  }

  async save(): Promise<void> {
    if (!this.employeeId) {
      this.fileError = 'Todavía no está cargado el trabajador.';
      return;
    }
    if (!this.valid()) return;
    const clearFile = !!this.editingId && !this.pendingFile && !this.currentForm().fileName;
    this.saving = true;
    try {
      await this.store.saveItem(this.employeeId, this.section, this.payload(), this.pendingFile, this.editingId, clearFile);
      this.closeModal();
      await this.reload();
      this.notice = 'Guardado. Ya aparece en la lista.';
    } catch {
      this.fileError = 'No se pudo guardar. Revisa los datos o el PDF.';
    } finally {
      this.saving = false;
    }
  }

  async remove(id: string): Promise<void> {
    if (!confirm('¿Quitar este registro de la lista?')) return;
    try {
      await this.store.removeItem(id);
      await this.reload();
      this.notice = 'Se quitó de la lista.';
    } catch {
      this.notice = 'No se pudo quitar el registro.';
    }
  }

  openStored(id: string): void {
    const row = [...this.draft.experience, ...this.draft.education, ...this.draft.skills, ...this.draft.references]
      .find(item => item.id === id);
    if (!row?.filePath) return;
    if (this.section === 'experience' || this.section === 'education' || this.section === 'skills' || this.section === 'references') {
      this.filePreview.open({ file: row.filePath, file_name: row.fileName || 'Respaldo.pdf', file_type: 'application/pdf' });
      return;
    }
    this.store.openFile(row.filePath);
  }

  currentFileName(): string {
    return this.currentForm().fileName || 'Sin archivo';
  }

  closeModal(): void {
    this.disposeOverlay();
    this.pendingFile = null;
    this.editingId = '';
  }

  visibleReferences(): ResumeReference[] {
    const q = this.refQuery.trim().toLowerCase();
    return this.draft.references.filter(row => {
      if (!q) return true;
      return `${this.kindLabel(row.kind)} ${row.name} ${row.relation || ''} ${row.phone || ''}`.toLowerCase().includes(q);
    });
  }

  visibleSkills(): ResumeSkill[] {
    const q = this.skillQuery.trim().toLowerCase();
    return this.draft.skills.filter(row => {
      if (!q) return true;
      return `${this.areaLabel(row.area)} ${row.detail || ''}`.toLowerCase().includes(q);
    });
  }

  visibleEducation(): ResumeEducation[] {
    const q = this.eduQuery.trim().toLowerCase();
    return this.draft.education.filter(row => {
      if (!q) return true;
      return `${row.title} ${row.institution} ${row.year || ''}`.toLowerCase().includes(q);
    });
  }

  visibleExperience(): ResumeExperience[] {
    const q = this.expQuery.trim().toLowerCase();
    return this.draft.experience.filter(row => {
      if (!q) return true;
      return `${row.role} ${row.company} ${row.description || ''}`.toLowerCase().includes(q);
    });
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

  experienceFileTitle(): string {
    return this.currentFileName() === 'Sin archivo' ? 'Seleccionar o arrastrar un PDF' : this.currentFileName();
  }

  experienceFileHint(): string {
    return this.currentFileName() === 'Sin archivo'
      ? 'El respaldo es opcional'
      : 'Listo para guardar con la experiencia';
  }

  period(row: ResumeExperience): string {
    const from = this.monthLabel(row.from);
    const to = row.to ? this.monthLabel(row.to) : 'Actual';
    if (!from && !row.to) return '—';
    return `${from || '—'} – ${to}`;
  }

  areaLabel(area: string): string {
    const value = (area || '').trim();
    if (value === 'herramientas') return 'Herramientas';
    if (value === 'sistemas') return 'Sistemas';
    if (value === 'equipos') return 'Equipos y maquinaria';
    return value;
  }

  kindLabel(kind: string): string {
    return kind === 'personal' ? 'Personal' : 'Laboral';
  }

  private valid(): boolean {
    if (this.section === 'experience' && (!this.experienceForm.role.trim() || !this.experienceForm.company.trim())) {
      this.fileError = 'Escribe el cargo y la empresa.';
      return false;
    }
    if (this.section === 'education' && (!this.educationForm.title.trim() || !this.educationForm.institution.trim())) {
      this.fileError = 'Escribe el título y la institución.';
      return false;
    }
    if (this.section === 'skills' && (!this.skillForm.area.trim() || !this.skillForm.detail.trim())) {
      this.fileError = 'Escribe el área y la habilidad.';
      return false;
    }
    if (this.section === 'references' && !this.referenceForm.name.trim()) {
      this.fileError = 'Escribe el nombre de la referencia.';
      return false;
    }
    this.fileError = '';
    return true;
  }

  private currentForm(): { fileName: string } {
    if (this.section === 'education') return this.educationForm;
    if (this.section === 'skills') return this.skillForm;
    if (this.section === 'references') return this.referenceForm;
    return this.experienceForm;
  }

  private payload(): Record<string, string> {
    if (this.section === 'education') return { ...this.educationForm };
    if (this.section === 'skills') return { ...this.skillForm, detail: this.skillForm.detail.trim() };
    if (this.section === 'references') return { ...this.referenceForm, name: this.referenceForm.name.trim() };
    return { ...this.experienceForm, role: this.experienceForm.role.trim(), company: this.experienceForm.company.trim() };
  }

  private disposeOverlay(): void {
    if (this.overlayRef) {
      try { this.overlayRef.dispose(); } catch { /* ignore */ }
      this.overlayRef = null;
    }
  }

  private openExperienceModal(): void {
    setTimeout(() => this.openModal(this.experienceFormTpl, 'dp-fly-backdrop'), 0);
  }

  private openEducationModal(): void {
    setTimeout(() => this.openModal(this.educationFormTpl, 'dp-fly-backdrop'), 0);
  }

  private openSkillModal(): void {
    setTimeout(() => this.openModal(this.skillFormTpl, 'dp-fly-backdrop'), 0);
  }

  private openReferenceModal(): void {
    setTimeout(() => this.openModal(this.referenceFormTpl, 'dp-fly-backdrop'), 0);
  }

  private openModal(tpl?: TemplateRef<unknown>, backdropClass = 'ed-renew-backdrop'): void {
    if (!tpl) return;
    this.disposeOverlay();
    this.overlayRef = this.overlay.create({
      hasBackdrop: true,
      backdropClass,
      panelClass: 'ed-renew-panel',
      scrollStrategy: this.overlay.scrollStrategies.block(),
      positionStrategy: this.overlay.position().global().centerHorizontally().centerVertically(),
      width: '100vw',
      height: '100vh',
      maxWidth: '100vw',
      maxHeight: '100vh'
    });
    this.overlayRef.attach(new TemplatePortal(tpl, this.vcr));
    this.overlayRef.backdropClick().subscribe(() => this.closeModal());
  }

  private monthLabel(value: string): string {
    const match = /^(\d{4})-(\d{2})$/.exec(value || '');
    if (!match) return value || '';
    const names = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];
    return `${names[Number(match[2]) - 1]} ${match[1]}`;
  }

  private blankExperience(): ResumeExperience {
    return { id: '', role: '', company: '', from: '', to: '', description: '', fileName: '', filePath: '' };
  }

  private blankEducation(): ResumeEducation {
    return { id: '', title: '', institution: '', year: '', fileName: '', filePath: '' };
  }

  private blankSkill(): ResumeSkill {
    return { id: '', area: '', detail: '', fileName: '', filePath: '' };
  }

  private blankReference(): ResumeReference {
    return { id: '', kind: 'laboral', name: '', relation: '', phone: '', fileName: '', filePath: '' };
  }
}
