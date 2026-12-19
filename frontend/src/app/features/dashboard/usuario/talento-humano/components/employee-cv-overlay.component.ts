import {
  AfterViewInit, Component, EventEmitter, HostListener, Input, OnChanges, OnDestroy,
  Output, SimpleChanges, TemplateRef, ViewChild, ViewContainerRef, ViewEncapsulation
} from '@angular/core';
import { Overlay, OverlayRef } from '@angular/cdk/overlay';
import { TemplatePortal } from '@angular/cdk/portal';
import { forkJoin, from, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { EmployeeResponse } from '../models/employee.model';
import { DocumentService, EmployeeDocumentResponse } from '../services/document.service';
import { EmployeeCourseService, EmployeeCourseResponse } from '../services/employee-course.service';
import { EmployeeCardService, EmployeeCardResponse } from '../services/employee-card.service';
import { EmployeeService } from '../services/employee.service';
import { EmployeeResumeDraftService, ResumeDraft, ResumeSkill } from '../services/employee-resume-draft.service';
import { BusinessService } from '../../../../../services/business.service';
import { OccupationalExam, OccupationalExamService } from '../../../../usuario/medico/occupational-exam.service';

@Component({
  selector: 'app-employee-cv-overlay',
  templateUrl: './employee-cv-overlay.component.html',
  styleUrls: ['./employee-cv-overlay.component.scss'],
  encapsulation: ViewEncapsulation.None
})
export class EmployeeCvOverlayComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() employee: EmployeeResponse | null = null;
  @Input() businessRuc = '';
  /** Texto escrito en la pestaña Perfil del mismo trabajador. */
  @Input() savedProfile = '';
  @Output() closed = new EventEmitter<void>();

  @ViewChild('cvTpl') cvTpl!: TemplateRef<unknown>;

  loading = true;
  profile: EmployeeResponse | null = null;
  documents: EmployeeDocumentResponse[] = [];
  courses: EmployeeCourseResponse[] = [];
  cards: EmployeeCardResponse[] = [];
  exams: OccupationalExam[] = [];
  resume: ResumeDraft = {
    profile: '',
    skills: [],
    experience: [],
    education: [],
    references: []
  };
  companyName = '';
  companyRuc = '';
  companyLogo = '';

  private overlayRef: OverlayRef | null = null;
  private attached = false;

  constructor(
    private overlay: Overlay,
    private vcr: ViewContainerRef,
    private employeeService: EmployeeService,
    private documentService: DocumentService,
    private courseService: EmployeeCourseService,
    private cardService: EmployeeCardService,
    private resumeDraft: EmployeeResumeDraftService,
    private businessService: BusinessService,
    private examsApi: OccupationalExamService
  ) {}

  ngAfterViewInit(): void {
    this.attachOverlay();
    this.load();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['employee'] && !changes['employee'].firstChange) {
      this.load();
    }
  }

  ngOnDestroy(): void {
    this.disposeOverlay();
    document.documentElement.classList.remove('ed-cv-print-mode');
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.close();
  }

  close(): void {
    this.disposeOverlay();
    this.closed.emit();
  }

  downloadPdf(): void {
    document.documentElement.classList.add('ed-cv-print-mode');
    setTimeout(() => {
      window.print();
      setTimeout(() => document.documentElement.classList.remove('ed-cv-print-mode'), 400);
    }, 50);
  }

  fullName(emp: EmployeeResponse | null): string {
    if (!emp) return '';
    return `${emp.nombres || emp.name || ''} ${emp.apellidos || ''}`.trim();
  }

  photoUrl(emp: EmployeeResponse | null): string {
    try {
      let rel = String(emp?.imagePath || '').replace(/\\/g, '/').replace(/^\.?\/?/, '').trim();
      if (!rel) return 'assets/img/default-avatar.svg';
      if (/^https?:\/\//i.test(rel)) return rel;
      if (rel.startsWith('/api/')) return rel;
      if (rel.startsWith('uploads/')) rel = rel.substring('uploads/'.length);
      if (rel.startsWith('profiles/') || rel.includes('/profiles/')) return `/api/files/${rel}`;
      if (!rel.includes('/')) return `/api/files/profiles/${rel}`;
      return `/api/files/${rel}`;
    } catch {
      return 'assets/img/default-avatar.svg';
    }
  }

  onImgError(event: Event): void {
    const img = event?.target as HTMLImageElement | null;
    if (img) img.src = 'assets/img/default-avatar.svg';
  }

  companyLine(emp: EmployeeResponse | null): string {
    if (!emp) return '—';
    const ruc = emp.codigoEmpresa || this.businessRuc || '';
    const name = emp.businessName || '';
    if (ruc && name) return `${ruc} (${name})`;
    return name || ruc || '—';
  }

  expiryStatus(dateStr?: string | null): string {
    const v = this.daysLeft(dateStr);
    if (v === null) return '—';
    if (v < 0) return 'Caducado';
    if (v === 0) return 'Por vencer · hoy';
    if (v <= 30) return `Por vencer · ${v} ${v === 1 ? 'día' : 'días'}`;
    return 'Vigente';
  }

  examTypeLabel(type?: string): string {
    const labels: Record<string, string> = {
      PERIODICO: 'Aptitud periódica',
      PREOCUPACIONAL: 'Preocupacional',
      ALTURA: 'Trabajo en altura',
      REINTEGRO: 'Reintegro laboral'
    };
    return labels[(type || '').toUpperCase()] || type || '—';
  }

  examClass(dateStr?: string | null): string {
    const days = this.daysLeft(dateStr);
    if (days === null) return '';
    if (days < 0) return 'is-expired';
    if (days <= 30) return 'is-soon';
    return 'is-ok';
  }

  expiryClass(dateStr?: string | null): string {
    const s = this.expiryStatus(dateStr);
    if (s === 'Caducado') return 'is-expired';
    if (s === 'Próximo a vencer') return 'is-soon';
    if (s === 'Vigente') return 'is-ok';
    return '';
  }

  areaLabel(area: string): string {
    const value = (area || '').trim();
    if (value === 'herramientas') return 'Herramientas';
    if (value === 'sistemas') return 'Sistemas';
    if (value === 'equipos') return 'Equipos y maquinaria';
    return value;
  }

  laboralRefs() {
    return this.resume.references.filter(item => item.kind === 'laboral');
  }

  personalRefs() {
    return this.resume.references.filter(item => item.kind === 'personal');
  }

  emergencyLine(emp: EmployeeResponse | null): string {
    if (!emp) return '—';
    const name = emp.contactName || emp.contact_name || '';
    const kinship = emp.contactKinship || emp.contact_kinship || '';
    const phone = emp.contactPhone || emp.contact_phone || '';
    const who = [name, kinship ? `(${kinship})` : ''].filter(Boolean).join(' ');
    if (!who && !phone) return '—';
    return [who, phone].filter(Boolean).join(' · ');
  }

  issuedOn(): string {
    const d = new Date();
    const p = (n: number) => String(n).padStart(2, '0');
    return `${p(d.getDate())}/${p(d.getMonth() + 1)}/${d.getFullYear()}`;
  }

  sheetProfile(emp: EmployeeResponse | null): string {
    const fromResume = (this.resume?.profile || '').trim();
    const fromEmployee = String((emp as any)?.professionalProfile || '').trim();
    const fromScreen = this.sameWorker(emp) ? (this.savedProfile || '').trim() : '';
    return fromScreen || fromResume || fromEmployee;
  }

  roleLine(emp: EmployeeResponse | null): string {
    const parts = [emp?.positionName, emp?.departmentName].filter(Boolean);
    return parts.join(' · ') || '—';
  }

  skillGroups(): { label: string; text: string }[] {
    const order = ['equipos', 'herramientas', 'sistemas'];
    const labels: Record<string, string> = {
      equipos: 'Equipos y maquinaria',
      herramientas: 'Herramientas',
      sistemas: 'Sistemas'
    };
    const used = new Set<string>();
    const groups = order.map(area => {
      used.add(area);
      return { label: labels[area], text: this.joinSkills(area) };
    }).filter(group => group.text);
    const extra = this.resume.skills
      .map(item => item.area || 'equipos')
      .filter(area => !used.has(area));
    extra.forEach(area => {
      if (used.has(area)) return;
      used.add(area);
      const text = this.joinSkills(area);
      if (text) groups.push({ label: this.areaLabel(area), text });
    });
    return groups;
  }

  private joinSkills(area: string): string {
    return this.resume.skills
      .filter((item: ResumeSkill) => (item.area || 'equipos') === area)
      .map(item => (item.detail || '').trim())
      .filter(Boolean)
      .join('. ');
  }

  monthLabel(value: string): string {
    const match = /^(\d{4})-(\d{2})$/.exec(value || '');
    if (!match) return value || '—';
    const names = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];
    return `${names[Number(match[2]) - 1]} ${match[1]}`;
  }

  private sameWorker(emp: EmployeeResponse | null): boolean {
    if (!emp || !this.employee) return false;
    const cedula = String(emp.cedula || '');
    return !!cedula && cedula === String(this.employee.cedula || '');
  }

  private loadCompany(): void {
    const ruc = (this.businessRuc || '').trim();
    this.companyRuc = ruc;
    this.companyName = '';
    this.companyLogo = '';
    if (!ruc) return;
    this.businessService.getByRuc(ruc).subscribe({
      next: (business) => {
        this.companyName = (business?.name || business?.nameShort || '').toString();
        this.companyRuc = (business?.ruc || ruc).toString();
        this.companyLogo = this.resolveLogo(business?.logo || '');
      },
      error: () => {
        this.companyRuc = ruc;
      }
    });
  }

  private resolveLogo(value: string): string {
    const logo = (value || '').trim();
    if (!logo) return '';
    if (/^https?:\/\//i.test(logo)) return logo;
    if (logo.startsWith('/api/')) return logo;
    if (logo.startsWith('logos/')) return `/api/files/${logo}`;
    return `/api/files/logos/${logo.replace(/^\/+/, '')}`;
  }

  private daysLeft(dateStr?: string | null): number | null {
    if (!dateStr) return null;
    const iso = String(dateStr).split(/[T\s]/)[0];
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso);
    if (!m) return null;
    const end = new Date(+m[1], +m[2] - 1, +m[3]);
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    return Math.round((end.getTime() - today.getTime()) / 86400000);
  }

  private attachOverlay(): void {
    if (this.attached || !this.cvTpl) return;
    this.overlayRef = this.overlay.create({
      hasBackdrop: false,
      panelClass: 'ed-cv-panel',
      scrollStrategy: this.overlay.scrollStrategies.block(),
      positionStrategy: this.overlay.position().global().top('0').left('0'),
      width: '100vw',
      height: '100vh',
      maxWidth: '100vw',
      maxHeight: '100vh'
    });
    this.overlayRef.attach(new TemplatePortal(this.cvTpl, this.vcr));
    this.attached = true;
  }

  private disposeOverlay(): void {
    if (this.overlayRef) {
      try { this.overlayRef.dispose(); } catch { /* ignore */ }
      this.overlayRef = null;
    }
    this.attached = false;
  }

  private load(): void {
    const seed = this.employee;
    if (!seed) return;
    this.loading = true;
    this.profile = seed;
    this.loadCompany();
    const rawId = Number((seed as any).id);
    const beId = Number.isFinite(rawId) && rawId > 0 ? rawId : null;
    const cedula = seed.cedula;
    const profile$ = (this.businessRuc && cedula)
      ? this.employeeService.getEmployeeByCedulaScopedByRuc(this.businessRuc, cedula).pipe(catchError(() => of(seed)))
      : of(seed);
    const docs$ = beId
      ? this.documentService.getByBusinessEmployeeId(beId, false).pipe(catchError(() => of([])))
      : of([]);
    const courses$ = beId
      ? this.courseService.getByBusinessEmployeeId(beId, false).pipe(catchError(() => of([])))
      : of([]);
    const cards$ = beId
      ? this.cardService.getByBusinessEmployeeId(beId, false).pipe(catchError(() => of([])))
      : of([]);
    const resume$ = from(this.resumeDraft.load(beId)).pipe(catchError(() => of(this.resumeDraft.empty())));
    const exams$ = this.businessRuc
      ? this.examsApi.list(this.businessRuc).pipe(catchError(() => of([] as OccupationalExam[])))
      : of([] as OccupationalExam[]);

    forkJoin({ profile: profile$, docs: docs$, courses: courses$, cards: cards$, resume: resume$, exams: exams$ }).subscribe({
      next: ({ profile, docs, courses, cards, resume, exams }) => {
        this.profile = profile || seed;
        const workerCedula = String(this.profile?.cedula || cedula || '');
        const workerId = Number(this.profile?.id || beId || 0);
        this.exams = (exams || []).filter(exam =>
          (!!workerCedula && String(exam.cedula || '') === workerCedula)
          || (!!workerId && Number(exam.businessEmployeeId) === workerId)
        );
        this.documents = docs || [];
        this.courses = courses || [];
        this.cards = cards || [];
        const draft = resume || this.resumeDraft.empty();
        const fromEmployee = String((this.profile as any)?.professionalProfile || '').trim();
        const fromScreen = this.sameWorker(this.profile) ? (this.savedProfile || '').trim() : '';
        draft.profile = fromScreen || (draft.profile || '').trim() || fromEmployee;
        this.resume = draft;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });
  }
}
