import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

@Injectable({
  providedIn: 'root'
})
export class QrLegalDocsService {
  private readonly apiUrl = '/api';

  constructor(private http: HttpClient) {}

  ensureCode(ruc: string): Observable<{ code: string }> {
    return this.http.post<{ code: string }>(`${this.apiUrl}/qr/legal-docs/code`, { ruc });
  }

  issueToken(ruc: string): Observable<{ token: string; version?: number }> {
    return this.http.post<{ token: string; version?: number }>(`${this.apiUrl}/qr/legal-docs/token`, { ruc });
  }

  rotateToken(ruc: string): Observable<{ token: string; version: number }> {
    return this.http.post<{ token: string; version: number }>(`${this.apiUrl}/qr/legal-docs/rotate`, { ruc });
  }

  getPublicDocs(ruc: string, token: string): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/public/qr/legal-docs/${encodeURIComponent(ruc)}?token=${encodeURIComponent(token)}`);
  }

  getPublicFileUrl(ruc: string, fileId: number, token: string): string {
    return `${this.apiUrl}/public/qr/legal-docs/${encodeURIComponent(ruc)}/files/${fileId}?token=${encodeURIComponent(token)}`;
  }

  getPublicDocsByCode(code: string): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/public/qr/legal-docs/c/${encodeURIComponent(code)}`);
  }

  getPublicFileUrlByCode(code: string, fileId: number): string {
    return `${this.apiUrl}/public/qr/legal-docs/c/${encodeURIComponent(code)}/files/${fileId}`;
  }

  fetchPublicFile(ruc: string, fileId: number, token: string): Observable<Blob> {
    return this.http.get(this.getPublicFileUrl(ruc, fileId, token), { responseType: 'blob' });
  }

  fetchPublicFileByCode(code: string, fileId: number): Observable<Blob> {
    return this.http.get(this.getPublicFileUrlByCode(code, fileId), { responseType: 'blob' });
  }
}
