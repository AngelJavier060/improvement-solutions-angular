import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';

export interface BackupSection {
  ok?: boolean;
  at?: string;
  message?: string;
  file?: string;
  dbFile?: string;
  filesFile?: string;
  pendingAlert?: boolean;
}

export interface BackupAlert {
  level: 'success' | 'warning' | 'danger';
  text: string;
}

export interface BackupStatusResponse {
  serverDatabase?: BackupSection;
  serverFiles?: BackupSection;
  localCopy?: BackupSection;
  updatedAt?: string;
  overallOk?: boolean;
  alerts?: BackupAlert[];
}

@Injectable({ providedIn: 'root' })
export class AdminBackupStatusService {
  private readonly endpoint = '/api/admin/backup/status';

  constructor(private http: HttpClient) {}

  getStatus(): Observable<BackupStatusResponse> {
    return this.http.get<BackupStatusResponse>(this.endpoint).pipe(
      catchError((err) => {
        if (err?.status === 403) {
          return throwError(() => new Error('Sin permiso para ver respaldos.'));
        }
        return throwError(() => err);
      })
    );
  }
}