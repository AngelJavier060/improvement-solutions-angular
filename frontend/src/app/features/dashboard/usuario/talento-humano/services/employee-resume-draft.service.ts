import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';

export interface ResumeExperience {
  id: string;
  role: string;
  company: string;
  from: string;
  to: string;
  description: string;
  fileName: string;
  filePath: string;
}

export interface ResumeEducation {
  id: string;
  title: string;
  institution: string;
  year: string;
  fileName: string;
  filePath: string;
}

export interface ResumeReference {
  id: string;
  kind: 'laboral' | 'personal';
  name: string;
  relation: string;
  phone: string;
  fileName: string;
  filePath: string;
}

export interface ResumeSkill {
  id: string;
  area: string;
  detail: string;
  fileName: string;
  filePath: string;
}

export interface ResumeDraft {
  profile: string;
  skills: ResumeSkill[];
  experience: ResumeExperience[];
  education: ResumeEducation[];
  references: ResumeReference[];
}

@Injectable({ providedIn: 'root' })
export class EmployeeResumeDraftService {
  constructor(private http: HttpClient) {}

  empty(): ResumeDraft {
    return { profile: '', skills: [], experience: [], education: [], references: [] };
  }

  async load(employeeId: number | null): Promise<ResumeDraft> {
    if (!employeeId) return this.empty();
    const raw = await firstValueFrom(this.http.get<any>(`/api/employee-resume/${employeeId}`));
    return this.mapDraft(raw);
  }

  async saveProfile(employeeId: number, profile: string): Promise<void> {
    await firstValueFrom(this.http.put(`/api/employee-resume/${employeeId}/profile`, { profile }));
  }

  async saveItem(employeeId: number, section: string, row: Record<string, string>, file: File | null, editingId: string, clearFile: boolean): Promise<void> {
    const data = new FormData();
    data.append('section', this.sectionName(section));
    Object.keys(row).forEach(key => {
      if (key === 'id' || key === 'fileName' || key === 'filePath') return;
      data.append(key, row[key] == null ? '' : String(row[key]));
    });
    if (file) data.append('file', file);
    if (editingId) {
      data.append('clearFile', clearFile ? 'true' : 'false');
      await firstValueFrom(this.http.put(`/api/employee-resume/items/${editingId}`, data));
    } else {
      await firstValueFrom(this.http.post(`/api/employee-resume/${employeeId}`, data));
    }
  }

  async removeItem(id: string): Promise<void> {
    await firstValueFrom(this.http.delete(`/api/employee-resume/items/${id}`));
  }

  openFile(path: string): void {
    const clean = (path || '').replace(/^\/+/, '');
    if (!clean) return;
    window.open(`/api/files/${clean}`, '_blank', 'noopener');
  }

  private mapDraft(raw: any): ResumeDraft {
    const draft = this.empty();
    draft.profile = raw?.profile || '';
    draft.experience = (raw?.experience || []).map((row: any) => this.withFile(row, {
      id: String(row.id),
      role: row.role || '',
      company: row.company || '',
      from: row.from || '',
      to: row.to || '',
      description: row.description || ''
    }));
    draft.education = (raw?.education || []).map((row: any) => this.withFile(row, {
      id: String(row.id),
      title: row.title || '',
      institution: row.institution || '',
      year: row.year || ''
    }));
    draft.skills = (raw?.skills || []).map((row: any) => this.withFile(row, {
      id: String(row.id),
      area: row.area || '',
      detail: row.detail || ''
    }));
    draft.references = (raw?.references || []).map((row: any) => this.withFile(row, {
      id: String(row.id),
      kind: row.kind === 'personal' ? 'personal' : 'laboral',
      name: row.name || '',
      relation: row.relation || '',
      phone: row.phone || ''
    }));
    return draft;
  }

  private withFile<T>(row: any, base: T): T & { fileName: string; filePath: string } {
    return { ...base, fileName: row?.fileName || '', filePath: row?.filePath || '' };
  }

  private sectionName(section: string): string {
    if (section === 'education') return 'EDUCATION';
    if (section === 'skills') return 'SKILL';
    if (section === 'references') return 'REFERENCE';
    return 'EXPERIENCE';
  }
}
