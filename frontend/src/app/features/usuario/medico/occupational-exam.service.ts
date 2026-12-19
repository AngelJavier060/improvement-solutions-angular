import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

export interface OccupationalExam {
  id?: number;
  businessEmployeeId: number;
  employeeName?: string;
  cedula?: string;
  positionName?: string;
  departmentName?: string;
  imagePath?: string;
  examType: string;
  title: string;
  detail: string;
  issueDate: string;
  expiryDate: string;
  fileName?: string;
  filePath?: string;
  hasFile?: boolean;
}

@Injectable({ providedIn: 'root' })
export class OccupationalExamService {
  constructor(private http: HttpClient) {}

  list(ruc: string): Observable<OccupationalExam[]> {
    return this.http.get<OccupationalExam[]>(`/api/occupational-exams/business/${ruc}`);
  }

  save(ruc: string, body: OccupationalExam, file: File | null, clearFile = false): Observable<OccupationalExam> {
    const data = new FormData();
    data.append('businessEmployeeId', String(body.businessEmployeeId));
    data.append('examType', body.examType || '');
    data.append('title', body.title || '');
    data.append('detail', body.detail || '');
    data.append('issueDate', body.issueDate || '');
    data.append('expiryDate', body.expiryDate || '');
    if (file) data.append('file', file, file.name);
    if (body.id) {
      data.append('clearFile', clearFile ? 'true' : 'false');
      return this.http.put<OccupationalExam>(`/api/occupational-exams/business/${ruc}/${body.id}`, data);
    }
    return this.http.post<OccupationalExam>(`/api/occupational-exams/business/${ruc}`, data);
  }

  remove(ruc: string, id: number): Observable<void> {
    return this.http.delete<void>(`/api/occupational-exams/business/${ruc}/${id}`);
  }

  file(ruc: string, id: number): Observable<Blob> {
    return this.http.get(`/api/occupational-exams/business/${ruc}/${id}/file`, { responseType: 'blob' });
  }
}
