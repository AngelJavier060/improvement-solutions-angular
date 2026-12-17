import { Injectable } from '@angular/core';
import { HttpClient, HttpContext } from '@angular/common/http';
import { SKIP_AUTH_REDIRECT } from '../core/interceptors/auth.interceptor';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { Business } from '../models/business.model';
import { ApiUrlService } from '../core/services/api-url.service';

@Injectable({
  providedIn: 'root'
})
export class BusinessService {
  private apiUrl: string;
  constructor(private http: HttpClient, private apiUrlService: ApiUrlService) {
    // Asegurarse de que la ruta incluya el prefijo /api/
    this.apiUrl = this.apiUrlService.getUrl('api/businesses');
  }

  getAll(): Observable<Business[]> {
    return this.http.get<Business[]>(this.apiUrl);
  }

  getById(id: number): Observable<Business> {
    return this.http.get<Business>(`${this.apiUrl}/${id}`);
  }

  // Detalles accesibles para USER/ADMIN con relaciones necesarias (contratistas/bloques)
  getDetails(id: number): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/${id}/details`);
  }

  getBusinessAdminDetails(id: number): Observable<Business> {
    return this.http.get<Business>(`${this.apiUrl}/${id}/admin`);
  }

  getByUserId(userId: number): Observable<Business[]> {
    return this.http.get<Business[]>(`${this.apiUrl}/byUser/${userId}`);
  }

  create(business: Business): Observable<Business> {
    return this.http.post<Business>(this.apiUrl, business);
  }

  update(id: number, business: Business): Observable<Business> {
    return this.http.put<Business>(`${this.apiUrl}/${id}`, business);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  // Métodos para manejar la asociación de usuarios a empresas
  addUserToBusiness(businessId: number, userId: number): Observable<void> {
    return this.http.post<void>(`${this.apiUrl}/${businessId}/users/${userId}`, {});
  }

  removeUserFromBusiness(businessId: number, userId: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${businessId}/users/${userId}`);
  }

  // === MÉTODOS PARA DEPARTAMENTOS ===
  addDepartmentToBusiness(businessId: number, departmentId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/departments/${departmentId}`, {});
  }

  removeDepartmentFromBusiness(businessId: number, departmentId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/departments/${departmentId}`);
  }

  /** Vincula un ítem del catálogo global ISO 9001 (Configuración) a la empresa. */
  addIso9001CatalogItemToBusiness(businessId: number, catalogItemId: number): Observable<{ message?: string }> {
    return this.http.post<{ message?: string }>(
      `${this.apiUrl}/${businessId}/iso-9001-catalog-item/${catalogItemId}`,
      {}
    );
  }

  removeIso9001CatalogItemFromBusiness(businessId: number, catalogItemId: number): Observable<{ message?: string }> {
    return this.http.delete<{ message?: string }>(
      `${this.apiUrl}/${businessId}/iso-9001-catalog-item/${catalogItemId}`
    );
  }

  /** Vincula Familia / Sección del catálogo Inventario-Bodega a la empresa. */
  addEppFamilyToBusiness(businessId: number, familyId: number): Observable<{ message?: string }> {
    return this.http.post<{ message?: string }>(`${this.apiUrl}/${businessId}/epp-family/${familyId}`, {});
  }

  removeEppFamilyFromBusiness(businessId: number, familyId: number): Observable<{ message?: string }> {
    return this.http.delete<{ message?: string }>(`${this.apiUrl}/${businessId}/epp-family/${familyId}`);
  }

  addEppSectionToBusiness(businessId: number, sectionId: number): Observable<{ message?: string }> {
    return this.http.post<{ message?: string }>(`${this.apiUrl}/${businessId}/epp-section/${sectionId}`, {});
  }

  removeEppSectionFromBusiness(businessId: number, sectionId: number): Observable<{ message?: string }> {
    return this.http.delete<{ message?: string }>(`${this.apiUrl}/${businessId}/epp-section/${sectionId}`);
  }

  addInventorySupplierGlobalToBusiness(businessId: number, supplierId: number): Observable<{ message?: string }> {
    return this.http.post<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-supplier-global/${supplierId}`, {});
  }

  removeInventorySupplierGlobalFromBusiness(businessId: number, supplierId: number): Observable<{ message?: string }> {
    return this.http.delete<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-supplier-global/${supplierId}`);
  }

  addInventoryEntryTypeToBusiness(businessId: number, typeId: number): Observable<{ message?: string }> {
    return this.http.post<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-entry-type/${typeId}`, {});
  }

  removeInventoryEntryTypeFromBusiness(businessId: number, typeId: number): Observable<{ message?: string }> {
    return this.http.delete<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-entry-type/${typeId}`);
  }

  addInventoryOutputTypeToBusiness(businessId: number, typeId: number): Observable<{ message?: string }> {
    return this.http.post<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-output-type/${typeId}`, {});
  }

  removeInventoryOutputTypeFromBusiness(businessId: number, typeId: number): Observable<{ message?: string }> {
    return this.http.delete<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-output-type/${typeId}`);
  }

  addInventoryAcontecimientoTypeToBusiness(businessId: number, typeId: number): Observable<{ message?: string }> {
    return this.http.post<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-acontecimiento-type/${typeId}`, {});
  }

  removeInventoryAcontecimientoTypeFromBusiness(businessId: number, typeId: number): Observable<{ message?: string }> {
    return this.http.delete<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-acontecimiento-type/${typeId}`);
  }

  addInventoryEstadoEpiToBusiness(businessId: number, estadoId: number): Observable<{ message?: string }> {
    return this.http.post<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-estado-epi/${estadoId}`, {});
  }

  removeInventoryEstadoEpiFromBusiness(businessId: number, estadoId: number): Observable<{ message?: string }> {
    return this.http.delete<{ message?: string }>(`${this.apiUrl}/${businessId}/inventory-estado-epi/${estadoId}`);
  }

  // === MÉTODOS PARA CARGOS ===
  addPositionToBusiness(businessId: number, positionId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/positions/${positionId}`, {});
  }

  removePositionFromBusiness(businessId: number, positionId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/positions/${positionId}`);
  }

  // === MÉTODOS PARA TIPOS DE DOCUMENTO ===
  addTypeDocumentToBusiness(businessId: number, typeDocumentId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/type-documents/${typeDocumentId}`, {});
  }

  removeTypeDocumentFromBusiness(businessId: number, typeDocumentId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/type-documents/${typeDocumentId}`);
  }

  // === MÉTODOS PARA TIPOS DE CONTRATO ===
  addTypeContractToBusiness(businessId: number, typeContractId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/type-contracts/${typeContractId}`, {});
  }

  removeTypeContractFromBusiness(businessId: number, typeContractId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/type-contracts/${typeContractId}`);
  }

  // === MÉTODOS PARA MATRICES DE OBLIGACIONES ===
  addObligationMatrixToBusiness(businessId: number, obligationMatrixId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/obligation-matrices/${obligationMatrixId}`, {});
  }

  removeObligationMatrixFromBusiness(businessId: number, obligationMatrixId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/obligation-matrices/${obligationMatrixId}`);
  }

  // === MÉTODO PARA ACTUALIZAR CONFIGURACIONES GENERALES ===
  updateBusinessConfigurations(businessId: number, configurations: any): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/admin/configurations`, configurations);
  }

  // === CONFIGURACIÓN DE MANTENIMIENTO (por empresa) ===
  getMaintenanceConfig(businessId: number): Observable<any> {
    return this.http.get(`${this.apiUrl}/${businessId}/maintenance-config`, { responseType: 'text' })
      .pipe(map(raw => {
        try { return raw ? JSON.parse(raw as any) : {}; } catch { return {}; }
      }));
  }

  updateMaintenanceConfig(businessId: number, config: any): Observable<any> {
    const body = JSON.stringify(config || {});
    return this.http.put(`${this.apiUrl}/${businessId}/maintenance-config`, body, { responseType: 'text' })
      .pipe(map(raw => {
        try { return raw ? JSON.parse(raw as any) : {}; } catch { return {}; }
      }));
  }

  // === CONTACTOS DE EMERGENCIA (por empresa) ===
  getEmergencyContacts(businessId: number): Observable<Array<{ area: string; phone: string }>> {
    return this.http.get(`${this.apiUrl}/${businessId}/emergency-contacts`, { responseType: 'text' })
      .pipe(map(raw => {
        try {
          const parsed = raw ? JSON.parse(raw as any) : [];
          if (Array.isArray(parsed)) {
            return parsed
              .map((x: any) => ({ area: (x?.area || '').toString(), phone: (x?.phone || x?.numero || x?.contact || '').toString() }))
              .filter((x: any) => x.area || x.phone)
              .slice(0, 4);
          }
          return [];
        } catch { return []; }
      }));
  }

  updateEmergencyContacts(businessId: number, contacts: Array<{ area: string; phone: string }>): Observable<Array<{ area: string; phone: string }>> {
    const sanitized = (Array.isArray(contacts) ? contacts : [])
      .map(c => ({ area: (c.area || '').toString().trim(), phone: (c.phone || '').toString().trim() }))
      .filter(c => c.area || c.phone)
      .slice(0, 4);
    const body = JSON.stringify(sanitized);
    return this.http.put(`${this.apiUrl}/${businessId}/emergency-contacts`, body, { responseType: 'text' })
      .pipe(map(raw => {
        try { const arr = raw ? JSON.parse(raw as any) : []; return Array.isArray(arr) ? arr : []; } catch { return []; }
      }));
  }

  // === MÉTODOS PARA IESS ===
  addIessToBusiness(businessId: number, iessId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/iess/${iessId}`, {});
  }

  removeIessFromBusiness(businessId: number, iessId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/iess/${iessId}`);
  }

  // Métodos públicos
  searchByName(name: string): Observable<Business[]> {
    return this.http.get<Business[]>(`${this.apiUrl}/public/search?name=${name}`);
  }

  getByRuc(ruc: string): Observable<Business> {
    return this.http.get<Business>(`${this.apiUrl}/public/ruc/${ruc}`);
  }

  // === ADMINISTRADORES DE EMPRESA ===
  createBusinessAdmin(businessId: number, payload: {
    name: string;
    email: string;
    phone?: string;
    username: string;
    password: string;
  }): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/admin/${businessId}/admins`, payload);
  }

  promoteUserToBusinessAdmin(businessId: number, userId: number): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/admin/${businessId}/admins/${userId}`, {});
  }

  // === MÉTODOS PARA CURSOS Y CERTIFICACIONES ===
  addCourseCertificationToBusiness(businessId: number, courseCertificationId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/course-certifications/${courseCertificationId}`, {});
  }

  removeCourseCertificationFromBusiness(businessId: number, courseCertificationId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/course-certifications/${courseCertificationId}`);
  }

  // === MÉTODOS PARA TARJETAS ===
  addCardToBusiness(businessId: number, cardId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/cards/${cardId}`, {});
  }

  removeCardFromBusiness(businessId: number, cardId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/cards/${cardId}`);
  }

  // === MÉTODOS PARA JORNADAS DE TRABAJO ===
  addWorkScheduleToBusiness(businessId: number, workScheduleId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/work-schedules/${workScheduleId}`, {});
  }

  removeWorkScheduleFromBusiness(businessId: number, workScheduleId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/work-schedules/${workScheduleId}`);
  }

  // === MÉTODOS PARA HORARIOS DE TRABAJO ===
  addWorkShiftToBusiness(businessId: number, workShiftId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/work-shifts/${workShiftId}`, {});
  }

  addBloodTypeToBusiness(businessId: number, bloodTypeId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/blood-types/${bloodTypeId}`, {});
  }

  removeBloodTypeFromBusiness(businessId: number, bloodTypeId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/blood-types/${bloodTypeId}`);
  }

  removeWorkShiftFromBusiness(businessId: number, workShiftId: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/work-shifts/${workShiftId}`);
  }

  // === Documentos de flota por tipo de vehículo (por empresa) ===
  summarizeTipoVehiculoDocumentos(businessId: number): Observable<{
    businessId: number;
    items: Array<{ tipoVehiculoId: number; tipoVehiculoName: string; documentCount: number }>;
  }> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/tipo-vehiculo-documentos`);
  }

  listDocumentosByTipoVehiculo(businessId: number, tipoVehiculoId: number): Observable<Array<{
    id: number;
    name: string;
    description?: string;
    category?: string;
  }>> {
    return this.http.get<any[]>(`${this.apiUrl}/${businessId}/tipo-vehiculo/${tipoVehiculoId}/documentos`);
  }

  replaceDocumentosByTipoVehiculo(
    businessId: number,
    tipoVehiculoId: number,
    entidadRemitenteIds: number[]
  ): Observable<Array<{ id: number; name: string; description?: string; category?: string }>> {
    return this.http.put<any[]>(
      `${this.apiUrl}/${businessId}/tipo-vehiculo/${tipoVehiculoId}/documentos`,
      { entidadRemitenteIds }
    );
  }

  getExpiryAlertConfig(businessId: number): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/expiry-alerts`);
  }

  updateExpiryAlertConfig(businessId: number, config: any): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/expiry-alerts`, config);
  }

  previewExpiryAlerts(businessId: number): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/expiry-alerts/preview`);
  }

  inboxExpiryAlerts(businessId: number): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/expiry-alerts/inbox`, {
      context: new HttpContext().set(SKIP_AUTH_REDIRECT, true)
    });
  }

  inboxTalentExpiryAlerts(businessId: number): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/expiry-alerts/inbox-talent`, {
      context: new HttpContext().set(SKIP_AUTH_REDIRECT, true)
    });
  }

  testExpiryAlerts(businessId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/expiry-alerts/test`, {});
  }

  runExpiryAlerts(businessId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/expiry-alerts/run`, {});
  }

  getBirthdayGreetingConfig(businessId: number): Observable<{ enabled?: boolean; message?: string; showPhoto?: boolean }> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/birthday-greeting`);
  }

  updateBirthdayGreetingConfig(
    businessId: number,
    config: { enabled: boolean; message?: string; showPhoto?: boolean }
  ): Observable<{ enabled?: boolean; message?: string; showPhoto?: boolean }> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/birthday-greeting`, config);
  }

  getBirthdayUpcoming(businessId: number): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/birthday-greeting/upcoming`);
  }

  sendBirthdayGreetingNow(businessId: number): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/birthday-greeting/send-now`, {});
  }

  testGreetingMail(businessId: number, kind: 'birthday' | 'anniversary', email: string): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/${businessId}/birthday-greeting/test`, { kind, email });
  }

  saveGreetingEmployeeEmail(businessId: number, employeeId: number, email: string): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/birthday-greeting/employees/${employeeId}/email`, { email });
  }

  getGreetingCards(businessId: number): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/greeting-cards`);
  }

  uploadGreetingCard(businessId: number, kind: 'birthday' | 'anniversary', slot: number, file: File): Observable<any> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<any>(`${this.apiUrl}/${businessId}/greeting-cards/${kind}/${slot}`, body);
  }

  saveGreetingPlacement(businessId: number, kind: 'birthday' | 'anniversary', slot: number, placement: string): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/greeting-cards/${kind}/${slot}/placement`, { placement });
  }

  activateGreetingCard(businessId: number, kind: 'birthday' | 'anniversary', slot: number): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/greeting-cards/${kind}/${slot}/activate`, {});
  }

  setAnniversaryGreetingEnabled(businessId: number, enabled: boolean): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/greeting-cards/anniversary/enabled`, { enabled });
  }

  previewGreetingDraft(businessId: number, kind: 'birthday' | 'anniversary', placement: string, slot: number): Observable<import('@angular/common/http').HttpResponse<Blob>> {
    return this.http.post(`${this.apiUrl}/${businessId}/greeting-cards/${kind}/preview`, { placement, slot }, { responseType: 'blob', observe: 'response' });
  }

  previewGreetingCard(businessId: number, kind: 'birthday' | 'anniversary', employeeId?: number): Observable<import('@angular/common/http').HttpResponse<Blob>> {
    const query = employeeId ? `?employeeId=${employeeId}` : '';
    return this.http.get(`${this.apiUrl}/${businessId}/greeting-cards/${kind}/preview${query}`, { responseType: 'blob', observe: 'response' });
  }

  getGreetingCardFile(businessId: number, kind: 'birthday' | 'anniversary', slot: number): Observable<Blob> {
    return this.http.get(`${this.apiUrl}/${businessId}/greeting-cards/${kind}/${slot}/file`, { responseType: 'blob' });
  }

  getCredentialDesigns(businessId: number): Observable<{ slots: Array<{ slot: number; active: boolean; hasImage: boolean; layout?: string; placement?: string | null }>; primaryColor?: string; accentColor?: string }> {
    return this.http.get<any>(`${this.apiUrl}/${businessId}/credential-designs`);
  }

  uploadCredentialDesign(businessId: number, slot: number, file: File): Observable<any> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<any>(`${this.apiUrl}/${businessId}/credential-designs/${slot}`, body);
  }

  updateCredentialColors(businessId: number, primaryColor: string, accentColor: string): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/credential-designs/colors`, { primaryColor, accentColor });
  }

  saveCredentialPlacement(businessId: number, slot: number, placement: string): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/credential-designs/${slot}/placement`, { placement });
  }

  updateCredentialLayout(businessId: number, slot: number, layout: string): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/credential-designs/${slot}/layout`, { layout });
  }

  activateCredentialDesign(businessId: number, slot: number): Observable<any> {
    return this.http.put<any>(`${this.apiUrl}/${businessId}/credential-designs/${slot}/activate`, {});
  }

  deleteCredentialDesign(businessId: number, slot: number): Observable<any> {
    return this.http.delete<any>(`${this.apiUrl}/${businessId}/credential-designs/${slot}`);
  }

  getCredentialDesignFile(businessId: number, slot: number): Observable<Blob> {
    return this.http.get(`${this.apiUrl}/${businessId}/credential-designs/${slot}/file`, { responseType: 'blob' });
  }
}
