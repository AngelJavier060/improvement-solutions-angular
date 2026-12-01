import { Component, EventEmitter, Input, OnInit, Output, OnChanges, SimpleChanges } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { EmployeeService } from '../services/employee.service';
import { Employee, UpdateEmployeeRequest } from '../models/employee.model';
import { ContractorCompanyService } from '../../../../../services/contractor-company.service';
import { ContractorBlockService } from '../../../../../services/contractor-block.service';
import { BusinessService } from '../../../../../services/business.service';
import { ContractorCompany, ContractorBlock } from '../../../../../models/contractor-company.model';
import { ConfigurationService, Position, Degree, Gender, CivilStatus, Ethnicity, Department, TypeContract, IessCode, WorkSchedule, WorkShift } from '../services/configuration.service';
import { forkJoin } from 'rxjs';
import { AuthService } from '../../../../../core/services/auth.service';

@Component({
  selector: 'app-edit-employee-modal',
  templateUrl: './edit-employee-modal.component.html',
  styleUrls: ['./edit-employee-modal.component.scss']
})
export class EditEmployeeModalComponent implements OnInit, OnChanges {
  @Input() employee: Employee | null = null;
  @Input() businessId: number = 1; // Agregar el input businessId
  @Output() onClose = new EventEmitter<void>();
  @Output() onEmployeeUpdated = new EventEmitter<void>();
  @Output() onPhotoUpdated = new EventEmitter<void>();

  employeeForm: FormGroup;
  loading = false;
  error: string | null = null;

  // Variables para empresas contratistas
  contractorCompanies: ContractorCompany[] = [];
  availableContractorBlocks: ContractorBlock[] = [];

  // Catálogos de configuración
  genders: Gender[] = [];
  civilStatuses: CivilStatus[] = [];
  etnias: Ethnicity[] = [];
  positions: Position[] = [];
  departments: Department[] = [];
  typeContracts: TypeContract[] = [];
  workSchedules: WorkSchedule[] = [];
  workShifts: WorkShift[] = [];
  degrees: Degree[] = [];
  bloodTypes: Array<{ id: number; name: string }> = [];
  iessCodes: IessCode[] = [];

  // Tabs
  activeTab: 'datos' | 'documentos' | 'contratos' = 'datos';

  // Foto de perfil (cambio en edición)
  selectedProfilePicture: File | null = null;
  selectedProfilePicturePreview: string | null = null;
  // Readiness flags para re-aplicar selecciones apenas ambos (empleado y catálogos) estén listos
  private employeeLoaded = false;
  private catalogsLoaded = false;

  constructor(
    private fb: FormBuilder,
    private employeeService: EmployeeService,
    private configurationService: ConfigurationService,
    private contractorCompanyService: ContractorCompanyService,
    private contractorBlockService: ContractorBlockService,
    private businessService: BusinessService,
    private authService: AuthService
  ) {
    this.employeeForm = this.createForm();
    if (this.puedeEditarCedula()) {
      this.employeeForm.get('cedula')?.enable();
    }
  }

  puedeEditarCedula(): boolean {
    return this.authService.hasRole('ROLE_SUPER_ADMIN') || this.authService.hasRole('ROLE_ADMIN');
  }

  private tryReapplySelections(): void {
    if (!this.employee) return;
    if (!this.catalogsLoaded) return;
    // Reaplicar siempre que ambos estén listos
    this.reapplyCatalogSelections();
    // Ejecutar de nuevo en el siguiente tick por si el template aún no terminó de renderizar
    setTimeout(() => this.reapplyCatalogSelections(), 0);
  }

  private loadEmployeeDetails(): void {
    if (!this.employee || !this.employee.id) {
      return;
    }
    this.employeeService.getEmployeeById(this.employee.id).subscribe({
      next: (full) => {
        this.employee = full as any;
        this.populateForm();
        this.employeeLoaded = true;
        if ((this.positions?.length || 0) > 0 || (this.departments?.length || 0) > 0 || (this.genders?.length || 0) > 0) {
          this.tryReapplySelections();
        }
      },
      error: (err) => {
        console.error('Error al cargar detalles completos del empleado:', err);
        this.employeeLoaded = true;
      }
    });
  }

  // Cambiar pestaña en el modal
  setTab(tab: 'datos' | 'documentos' | 'contratos') {
    this.activeTab = tab;
  }

  ngOnInit(): void {
    this.populateForm();
    this.loadEmployeeDetails();
    this.loadConfigurations();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['employee'] && this.employee) {
      this.populateForm();
      this.loadEmployeeDetails();
    }
    if (changes['businessId'] && this.businessId) {
      this.loadConfigurations();
    }
  }

  createForm(): FormGroup {
    return this.fb.group({
      cedula: [{ value: '', disabled: true }, [Validators.required, Validators.pattern(/^\d{10}$/)]],
      nombres: [''],
      apellidos: [''],
      name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
      phone: ['', [Validators.required, Validators.pattern(/^[\+]?[\d\s\-\(\)\.]{6,25}$/)]],
      email: ['', [Validators.required, Validators.email]],
      birthdate: ['', [Validators.required]],
      address: [''],
      direccionDomiciliaria: [''],
      lugarNacimientoProvincia: [''],
      lugarNacimientoCiudad: [''],
      lugarNacimientoParroquia: [''],
      fechaIngreso: [''],
      tipoSangre: [''],
      discapacidad: [''],
      codigoIess: [''],
      contact_kinship: [''],
      contact_name: [''],
      contact_phone: ['', [Validators.pattern(/^[\+]?[\d\s\-\(\)\.]{6,25}$/)]],
      status: [true],
      codigo_trabajador: [{ value: '', disabled: true }],
      salario: [''],
      position_id: [''],
      department_id: [''],
      type_contract_id: [''],
      work_schedule_id: [''],
      work_shift_id: [''],
      gender_id: [''],
      ethnicity_id: [''],
      civil_status_id: [''],
      resident_address_id: [''],
      iess_id: [''],
      degree_id: [''],
      contractor_company_id: [''],
      contractor_block_id: ['']
    });
  }

  private getId(source: any, ...keys: string[]): any {
    // Try direct scalar ids by keys, then nested object { id }
    for (const k of keys) {
      if (source && source[k] !== undefined && source[k] !== null && source[k] !== '') {
        const v = source[k];
        const n = Number(v);
        return isNaN(n) ? v?.id ?? '' : n;
      }
    }
    // Try nested objects: position, department, etc.
    const nestedKeys = keys
      .map(k => k.replace(/_?id$/i, ''))
      .map(k => k.replace(/Id$/i, ''))
      .map(k => k.replace(/_+$/,'')); // corregir snake_case: 'position_id' -> 'position'
    for (const nk of nestedKeys) {
      const obj = source?.[nk];
      if (obj && obj.id !== undefined && obj.id !== null) {
        const n = Number(obj.id);
        return isNaN(n) ? '' : n;
      }
    }
    return '';
  }

  private resolveIdByName(catalog: any[], name: string | null | undefined): string {
    if (!catalog || !catalog.length || !name) return '';
    const n = String(name).trim().toLowerCase();
    const found = catalog.find((x: any) => (x?.name || x?.nombre || '').toString().trim().toLowerCase() === n);
    return found ? String(found.id) : '';
  }

  private reapplyCatalogSelections(): void {
    const emp: any = this.employee || {};
    const toStrId = (v: any) => (v === '' || v === null || v === undefined) ? '' : String(v);
    let positionId = this.getId(emp, 'position_id', 'positionId', 'position');
    let departmentId = this.getId(emp, 'department_id', 'departmentId', 'department');
    let typeContractId = this.getId(emp, 'type_contract_id', 'typeContractId', 'type_contract', 'typeContract');
    let workScheduleId = this.getId(emp, 'work_schedule_id', 'workScheduleId', 'work_schedule', 'workSchedule');
    let workShiftId = this.getId(emp, 'work_shift_id', 'workShiftId', 'work_shift', 'workShift');
    let degreeId = this.getId(emp, 'degree_id', 'degreeId', 'degree');
    let genderId = this.getId(emp, 'gender_id', 'genderId', 'gender');
    let civilStatusId = this.getId(emp, 'civil_status_id', 'civilStatusId', 'civil_status', 'civilStatus');
    let ethnicityId = this.getId(emp, 'ethnicity_id', 'ethnia_id', 'etnia_id', 'ethnicityId', 'etniaId', 'ethnicity', 'ethnia', 'etnia');
    let contractorCompanyId = this.getId(emp, 'contractor_company_id', 'contractorCompanyId', 'contractorCompany');
    let contractorBlockId = this.getId(emp, 'contractor_block_id', 'contractorBlockId', 'contractorBlock');

    // Fallback por nombre si no hay id
    if (positionId === '') positionId = this.resolveIdByName(this.positions, emp.position_name || emp.positionName || emp.position?.name || emp.position);
    if (departmentId === '') departmentId = this.resolveIdByName(this.departments, emp.department_name || emp.departmentName || emp.department?.name || emp.department);
    if (typeContractId === '') typeContractId = this.resolveIdByName(this.typeContracts, emp.type_contract_name || emp.typeContractName || emp.type_contract?.name || emp.typeContract?.name || emp.type_contract || emp.typeContract);
    if (degreeId === '') degreeId = this.resolveIdByName(this.degrees, emp.degree_name || emp.degreeName || emp.degree?.name || emp.degree);
    if (genderId === '') genderId = this.resolveIdByName(this.genders, emp.gender_name || emp.genderName || emp.gender?.name || emp.gender);
    if (civilStatusId === '') civilStatusId = this.resolveIdByName(this.civilStatuses, emp.civil_status_name || emp.civilStatusName || emp.civil_status?.name || emp.civilStatus?.name || emp.civil_status || emp.civilStatus);
    if (ethnicityId === '') ethnicityId = this.resolveIdByName(this.etnias, emp.ethnicity_name || emp.ethnia_name || emp.etnia_name || emp.ethnicityName || emp.etniaName || emp.ethnia?.name || emp.ethnicity?.name || emp.etnia?.name || emp.ethnia || emp.ethnicity || emp.etnia);
    if (contractorCompanyId === '') contractorCompanyId = this.resolveIdByName(this.contractorCompanies as any[], emp.contractor_company_name || emp.contractorCompanyName || emp.contractor_company?.name || emp.contractorCompany?.name);
    // Fallback por nombre para jornada y horario
    if (workScheduleId === '') workScheduleId = this.resolveIdByName(this.workSchedules, emp.workScheduleName || emp.work_schedule_name || emp.workSchedule?.name);
    if (workShiftId === '') workShiftId = this.resolveIdByName(this.workShifts, emp.workShiftName || emp.work_shift_name || emp.workShift?.name);

    // Si el id existe pero no está en el catálogo cargado (otra empresa), intentar resolver por nombre
    const ensureInCatalog = (id: any, catalog: any[], nameProvider: () => string | undefined | null) => {
      const idStr = toStrId(id);
      if (!idStr) return id;
      const exists = Array.isArray(catalog) && catalog.some(opt => toStrId(opt.id) === idStr);
      if (exists) return id;
      const name = nameProvider();
      const resolved = this.resolveIdByName(catalog as any[], name);
      return resolved || id;
    };

    positionId = ensureInCatalog(positionId, this.positions, () => emp.position_name || emp.positionName || emp.position?.name || emp.position);
    departmentId = ensureInCatalog(departmentId, this.departments, () => emp.department_name || emp.departmentName || emp.department?.name || emp.department);
    typeContractId = ensureInCatalog(typeContractId, this.typeContracts, () => emp.type_contract_name || emp.typeContractName || emp.type_contract?.name || emp.typeContract?.name || emp.type_contract || emp.typeContract);
    degreeId = ensureInCatalog(degreeId, this.degrees, () => emp.degree_name || emp.degreeName || emp.degree?.name || emp.degree);
    genderId = ensureInCatalog(genderId, this.genders, () => emp.gender_name || emp.genderName || emp.gender?.name || emp.gender);
    civilStatusId = ensureInCatalog(civilStatusId, this.civilStatuses, () => emp.civil_status_name || emp.civilStatusName || emp.civil_status?.name || emp.civilStatus?.name || emp.civil_status || emp.civilStatus);
    ethnicityId = ensureInCatalog(ethnicityId, this.etnias, () => emp.ethnicity_name || emp.ethnia_name || emp.etnia_name || emp.ethnicityName || emp.etniaName || emp.ethnia?.name || emp.ethnicity?.name || emp.etnia?.name || emp.ethnia || emp.ethnicity || emp.etnia);
    contractorCompanyId = ensureInCatalog(contractorCompanyId, this.contractorCompanies as any[], () => emp.contractor_company_name || emp.contractorCompanyName || emp.contractor_company?.name || emp.contractorCompany?.name);
    workScheduleId = ensureInCatalog(workScheduleId, this.workSchedules, () => emp.workScheduleName || emp.work_schedule_name || emp.workSchedule?.name);
    workShiftId = ensureInCatalog(workShiftId, this.workShifts, () => emp.workShiftName || emp.work_shift_name || emp.workShift?.name);

    this.employeeForm.patchValue({
      position_id: toStrId(positionId),
      department_id: toStrId(departmentId),
      type_contract_id: toStrId(typeContractId),
      work_schedule_id: toStrId(workScheduleId),
      work_shift_id: toStrId(workShiftId),
      degree_id: toStrId(degreeId),
      gender_id: toStrId(genderId),
      civil_status_id: toStrId(civilStatusId),
      ethnicity_id: toStrId(ethnicityId),
      contractor_company_id: toStrId(contractorCompanyId)
    });

    // Reaplicar Código IESS por code o por iess_id
    const empCodigoIess = (emp.codigoIess || emp.codigo_iess || emp.iess?.code || emp.iess?.codigo || emp.iess?.codigoSectorial || '').toString();
    let finalCodigo = '';
    if (empCodigoIess) {
      const found = this.iessCodes.find((x: any) => String(x.code) === empCodigoIess);
      finalCodigo = found ? String(found.code) : empCodigoIess;
    } else {
      const iessId = this.getId(emp, 'iess_id', 'iessId', 'iess');
      if (iessId) {
        const foundById = this.iessCodes.find((x: any) => String(x.id) === String(iessId));
        if (foundById) finalCodigo = String(foundById.code);
      }
    }
    if (finalCodigo) {
      this.employeeForm.patchValue({ codigoIess: finalCodigo });
    }

    // Si tenemos empresa contratista y bloque del empleado, cargar bloques y preseleccionar
    if (contractorCompanyId) {
      const ccIdNum = Number(contractorCompanyId);
      if (!isNaN(ccIdNum)) {
        this.loadContractorBlocksForBusiness(ccIdNum, () => {
          // Intentar preseleccionar el bloque
          const blockIdStr = toStrId(contractorBlockId);
          if (blockIdStr) {
            this.employeeForm.patchValue({ contractor_block_id: blockIdStr });
          }
        });
      }
    }
  }

  populateForm(): void {
    if (this.employee) {
      // Formatear la fecha para el input date (aceptar birthdate o dateBirth)
      const rawBirth = (this as any).employee.birthdate || (this as any).employee.dateBirth || '';
      let birthdate = '';
      if (rawBirth) {
        try {
          // rawBirth puede venir como 'yyyy-MM-ddTHH:mm:ss' o 'yyyy-MM-dd HH:mm:ss' o solo 'yyyy-MM-dd'
          const onlyDate = String(rawBirth).split('T')[0].split(' ')[0];
          birthdate = onlyDate;
        } catch (e) {
          birthdate = '';
        }
      }

      const codigoTrab = (this as any).employee.codigoTrabajador || (this as any).employee.codigo_trabajador || (this as any).employee.codigoEmpresa || '';
      const salario = (this as any).employee.salario || '';

      const nombres = ((this as any).employee.nombres || '').trim();
      const apellidos = ((this as any).employee.apellidos || '').trim();
      const rawName = ((this as any).employee.name || '').trim();
      const fullName = rawName.length > 0
        ? rawName
        : `${nombres} ${apellidos}`.trim();

      // Flexible mapping for contact and address fields
      const contactNameVal = ((this as any).employee.contact_name || (this as any).employee.contactName || '').trim();
      const contactKinshipVal = ((this as any).employee.contact_kinship || (this as any).employee.contactKinship || '').trim();
      const contactPhoneVal = (
        (this as any).employee.contact_phone ||
        (this as any).employee.contactPhone ||
        (this as any).employee.telefonoContacto ||
        (this as any).employee.telefono_contacto ||
        ''
      ).toString().trim();
      // address: usar cualquier fuente disponible, nunca dejar null
      const addressVal = (
        (this as any).employee.address ||
        (this as any).employee.direccionDomiciliaria ||
        (this as any).employee.residentAddress || ''
      ).trim();

      const toStrId = (v: any) => (v === '' || v === null || v === undefined) ? '' : String(v);
      this.employeeForm.patchValue({
        cedula: (this.employee.cedula || '').trim(),
        nombres: nombres,
        apellidos: apellidos,
        name: fullName,
        phone: ((this.employee.phone || (this as any).employee.telefono || (this as any).employee.celular || '') as string).toString().trim(),
        email: (this.employee.email || '').trim(),
        birthdate: birthdate,
        address: addressVal,
        direccionDomiciliaria: (this as any).employee.direccionDomiciliaria || (this as any).employee.residentAddress || '',
        lugarNacimientoProvincia: (this as any).employee.lugarNacimientoProvincia || '',
        lugarNacimientoCiudad: (this as any).employee.lugarNacimientoCiudad || '',
        lugarNacimientoParroquia: (this as any).employee.lugarNacimientoParroquia || '',
        fechaIngreso: this.onlyDate((this as any).employee.fechaIngreso || (this as any).employee.fecha_ingreso),
        tipoSangre: (this as any).employee.tipoSangre || '',
        discapacidad: (this as any).employee.discapacidad || '',
        codigoIess: ((this as any).employee.codigoIess || (this as any).employee.codigo_iess || '').toString(),
        contact_kinship: contactKinshipVal,
        contact_name: contactNameVal,
        contact_phone: contactPhoneVal,
        status: this.employee.status,
        codigo_trabajador: codigoTrab,
        salario: salario,
        position_id: toStrId(this.getId((this as any).employee, 'position_id', 'positionId', 'position')),
        department_id: toStrId(this.getId((this as any).employee, 'department_id', 'departmentId', 'department')),
        type_contract_id: toStrId(this.getId((this as any).employee, 'type_contract_id', 'typeContractId', 'type_contract', 'typeContract')),
        work_schedule_id: toStrId(this.getId((this as any).employee, 'work_schedule_id', 'workScheduleId', 'work_schedule', 'workSchedule')),
        work_shift_id: toStrId(this.getId((this as any).employee, 'work_shift_id', 'workShiftId', 'work_shift', 'workShift')),
        gender_id: toStrId(this.getId((this as any).employee, 'gender_id', 'genderId', 'gender')),
        ethnicity_id: toStrId(this.getId((this as any).employee, 'ethnicity_id', 'ethnia_id', 'etnia_id', 'ethnicityId', 'etniaId', 'ethnicity', 'ethnia', 'etnia')),
        civil_status_id: toStrId(this.getId((this as any).employee, 'civil_status_id', 'civilStatusId', 'civil_status', 'civilStatus')),
        resident_address_id: toStrId(this.getId((this as any).employee, 'resident_address_id', 'residentAddressId', 'resident_address', 'residentAddress')),
        iess_id: toStrId(this.getId((this as any).employee, 'iess_id', 'iessId', 'iess')),
        degree_id: toStrId(this.getId((this as any).employee, 'degree_id', 'degreeId', 'degree')),
        contractor_company_id: toStrId(this.getId((this as any).employee, 'contractor_company_id', 'contractorCompanyId', 'contractorCompany')),
        contractor_block_id: toStrId(this.getId((this as any).employee, 'contractor_block_id', 'contractorBlockId', 'contractorBlock'))
      });

      // Si las opciones ya están cargadas, re-aplicar una vez más
      if (this.positions?.length || this.departments?.length) {
        this.reapplyCatalogSelections();
      }
    }
  }

  onSubmit(): void {
    if (this.employeeForm.valid && this.employee && this.employee.id) {
      this.loading = true;
      this.error = null;

      const fv = this.employeeForm.getRawValue();

      // Mapear a las propiedades esperadas por UpdateBusinessEmployeeDto (camelCase)
      const payload: any = {
        cedula: fv.cedula,
        apellidos: fv.apellidos,
        nombres: fv.nombres,
        phone: fv.phone,
        email: fv.email,
        address: fv.address,
        direccionDomiciliaria: fv.direccionDomiciliaria || undefined,
        residentAddress: fv.direccionDomiciliaria || undefined,
        dateBirth: fv.birthdate ? `${fv.birthdate} 00:00:00` : undefined,
        lugarNacimientoProvincia: fv.lugarNacimientoProvincia || undefined,
        lugarNacimientoCiudad: fv.lugarNacimientoCiudad || undefined,
        lugarNacimientoParroquia: fv.lugarNacimientoParroquia || undefined,
        contactKinship: fv.contact_kinship,
        contactName: fv.contact_name,
        contactPhone: fv.contact_phone,
        fechaIngreso: fv.fechaIngreso || undefined,
        salario: fv.salario !== '' && fv.salario !== null && fv.salario !== undefined ? Number(fv.salario) : undefined,
        // IDs de catálogos
        positionId: fv.position_id ? Number(fv.position_id) : undefined,
        departmentId: fv.department_id ? Number(fv.department_id) : undefined,
        typeContractId: fv.type_contract_id ? Number(fv.type_contract_id) : undefined,
        workScheduleId: fv.work_schedule_id ? Number(fv.work_schedule_id) : undefined,
        workShiftId: fv.work_shift_id ? Number(fv.work_shift_id) : undefined,
        degreeId: fv.degree_id ? Number(fv.degree_id) : undefined,
        genderId: fv.gender_id ? Number(fv.gender_id) : undefined,
        civilStatusId: fv.civil_status_id ? Number(fv.civil_status_id) : undefined,
        etniaId: fv.ethnicity_id ? Number(fv.ethnicity_id) : undefined,
        // Contratista
        contractorCompanyId: fv.contractor_company_id ? Number(fv.contractor_company_id) : undefined,
        contractorBlockId: fv.contractor_block_id ? Number(fv.contractor_block_id) : undefined,
        // Otros
        tipoSangre: fv.tipoSangre || undefined,
        discapacidad: fv.discapacidad || undefined,
        codigoIess: fv.codigoIess || undefined,
        // Foto (si el usuario seleccionó una nueva)
        profile_picture: this.selectedProfilePicture || undefined,
        // status/active se gestionan con toggle específico; no enviar si no cambian
      };

      // Limpiar propiedades vacías/undefined
      Object.keys(payload).forEach(k => {
        const v = (payload as any)[k];
        if (v === '' || v === undefined) {
          delete (payload as any)[k];
        }
      });

      this.employeeService.updateEmployee(this.employee.id, payload).subscribe({
        next: (response) => {
          console.log('Empleado actualizado exitosamente:', response);
          this.onEmployeeUpdated.emit();
        },
        error: (error) => {
          console.error('Error al actualizar empleado:', error);
          this.error = 'Error al actualizar el empleado. Por favor, inténtelo de nuevo.';
          this.loading = false;
        }
      });
    } else {
      this.markFormGroupTouched();
    }
  }

  // === MANEJO DE FOTO ===
  onProfilePictureChange(event: any): void {
    const file: File | undefined = event?.target?.files?.[0];
    if (!file) return;
    // Validar tipo
    const allowedTypes = ['image/jpeg', 'image/png', 'image/webp'];
    if (!allowedTypes.includes(file.type)) {
      this.error = 'Formato no permitido. Solo JPG, PNG o WEBP';
      this.selectedProfilePicture = null;
      this.selectedProfilePicturePreview = null;
      return;
    }
    if (file.size > 5 * 1024 * 1024) { // 5MB
      this.error = 'La imagen supera el tamaño máximo permitido de 5MB';
      this.selectedProfilePicture = null;
      this.selectedProfilePicturePreview = null;
      return;
    }
    this.error = null;
    this.selectedProfilePicture = file;
    const reader = new FileReader();
    reader.onload = () => {
      this.selectedProfilePicturePreview = reader.result as string;
    };
    reader.readAsDataURL(file);
  }

  getProfileImageSrc(): string {
    if (!this.employee) return 'assets/img/user-placeholder.svg';
    const emp: any = this.employee;
    const path: string = emp.imagePath || emp.profile_picture || emp.photoFileName || '';
    if (!path) return 'assets/img/user-placeholder.svg';
    if (path.startsWith('http')) return path;
    if (path.startsWith('uploads/')) {
      const rel = path.replace(/^uploads\//, '');
      return `/api/files/${rel}`;
    }
    if (!path.includes('/')) {
      return `/api/files/profiles/${path}`;
    }
    return `/${path}`.replace(/\/\/+/, '/');
  }

  onRemoveProfilePicture(): void {
    if (!this.employee || !this.employee.id) return;
    if (!confirm('¿Eliminar la foto de perfil?')) return;
    this.loading = true;
    this.employeeService.deleteEmployeePhoto(this.employee.id).subscribe({
      next: (updated) => {
        // Limpiar selección local y actualizar modelo
        this.selectedProfilePicture = null;
        this.selectedProfilePicturePreview = null;
        (this.employee as any).imagePath = null;
        this.loading = false;
        this.onPhotoUpdated.emit();
      },
      error: (err) => {
        console.error('Error al eliminar foto:', err);
        this.error = 'No se pudo eliminar la foto de perfil';
        this.loading = false;
      }
    });
  }

  closeModal(): void {
    this.onClose.emit();
  }

  private onlyDate(value: unknown): string {
    if (value === null || value === undefined || value === '') return '';
    return String(value).split('T')[0].split(' ')[0];
  }

  /** Campo inválido: se subraya aunque todavía no se haya tocado. */
  isFieldMissing(fieldName: string): boolean {
    const field = this.employeeForm.get(fieldName);
    return !!(this.employeeLoaded && field && field.enabled && field.invalid);
  }

  getInvalidFields(): { key: string; label: string }[] {
    const labels: Record<string, string> = {
      name: 'Nombre Completo',
      phone: 'Teléfono',
      email: 'Email',
      birthdate: 'Fecha de Nacimiento',
      address: 'Dirección',
      contact_name: 'Nombre del Contacto',
      contact_kinship: 'Parentesco',
      contact_phone: 'Teléfono del Contacto',
      cedula: 'Cédula',
    };
    return Object.keys(this.employeeForm.controls)
      .filter(k => {
        const ctrl = this.employeeForm.get(k);
        return ctrl && ctrl.enabled && ctrl.invalid;
      })
      .map(k => ({ key: k, label: labels[k] || k }));
  }

  focusMissingField(fieldName: string): void {
    const el = document.getElementById(fieldName);
    if (!el) return;
    el.scrollIntoView({ behavior: 'smooth', block: 'center' });
    if (el instanceof HTMLElement) el.focus();
  }

  private markFormGroupTouched(): void {
    Object.keys(this.employeeForm.controls).forEach(key => {
      const control = this.employeeForm.get(key);
      control?.markAsTouched();
    });
  }

  getInvalidFieldLabels(): string {
    return this.getInvalidFields().map(f => f.label).join(', ');
  }

  getFieldError(fieldName: string): string {
    const field = this.employeeForm.get(fieldName);
    if (field?.errors && (field.touched || this.isFieldMissing(fieldName))) {
      if (field.errors['required']) return `${fieldName} es requerido`;
      if (field.errors['email']) return 'Email inválido';
        if (field.errors['pattern']) {
        if (fieldName === 'cedula') return 'Cédula debe tener 10 dígitos';
        if (fieldName === 'phone' || fieldName === 'contact_phone') return 'Teléfono inválido (ej: 0993456789 o +593993456789)';
      }
      if (field.errors['minlength']) return `Mínimo ${field.errors['minlength'].requiredLength} caracteres`;
      if (field.errors['maxlength']) return `Máximo ${field.errors['maxlength'].requiredLength} caracteres`;
    }
    return '';
  }

  isFieldInvalid(fieldName: string): boolean {
    const field = this.employeeForm.get(fieldName);
    return !!((field?.invalid && field?.touched) || this.isFieldMissing(fieldName));
  }

  private loadConfigurations(): void {
    if (!this.businessId) {
      return;
    }
    forkJoin({
      genders: this.configurationService.getGenders(),
      civil: this.configurationService.getCivilStatuses(),
      etnias: this.configurationService.getEtnias(),
      positions: this.configurationService.getPositionsByCompany(this.businessId),
      departments: this.configurationService.getDepartmentsByCompany(this.businessId),
      typeContracts: this.configurationService.getTypeContractsByCompany(this.businessId),
      degrees: this.configurationService.getDegrees(),
      iessCodes: this.configurationService.getIessCodesByBusiness(this.businessId),
      workSchedules: this.configurationService.getWorkSchedulesByCompany(this.businessId),
      workShifts: this.configurationService.getWorkShiftsByCompany(this.businessId),
      bloodTypes: this.configurationService.getBloodTypesByCompany(this.businessId)
    }).subscribe({
      next: (res) => {
        this.genders = res.genders || [];
        this.civilStatuses = res.civil || [];
        this.etnias = res.etnias || [];
        this.positions = res.positions || [];
        this.departments = res.departments || [];
        this.typeContracts = res.typeContracts || [];
        this.degrees = res.degrees || [];
        this.workSchedules = res.workSchedules || [];
        this.workShifts = res.workShifts || [];
        this.bloodTypes = res.bloodTypes || [];
        const currentBlood = (this as any).employee?.tipoSangre;
        if (currentBlood && !this.bloodTypes.some(item => item.name === currentBlood)) {
          this.bloodTypes = [{ id: 0, name: currentBlood }, ...this.bloodTypes];
        }
        this.iessCodes = (res.iessCodes || []).map((it: any) => ({
          ...it,
          code: String(it.code || it.codigoSectorial || it.codigo || it.codigo_iess || it.codigoIess || it.id || '')
        }));
        // Marcar catálogos listos y re-aplicar selecciones
        this.catalogsLoaded = true;
        if (this.employeeLoaded) {
          this.tryReapplySelections();
        }
        // Cargar empresas contratistas disponibles para esta empresa
        this.loadContractorCompanies();
      },
      error: (err) => {
        console.error('Error cargando catálogos de configuración:', err);
      }
    });
  }

  // === MÉTODOS PARA EMPRESAS CONTRATISTAS ===
  private async loadContractorCompanies(): Promise<void> {
    try {
      if (!this.businessId) {
        this.contractorCompanies = [];
        this.availableContractorBlocks = [];
        return;
      }
      const business: any = await this.businessService.getDetails(this.businessId).toPromise();
      let contractorCompanies = [] as any[];
      if (business?.contractor_companies && Array.isArray(business.contractor_companies)) {
        contractorCompanies = business.contractor_companies;
      } else if (business?.contractorCompanies && Array.isArray(business.contractorCompanies)) {
        contractorCompanies = business.contractorCompanies;
      } else if (business?.contractor_company) {
        contractorCompanies = [business.contractor_company];
      } else if (business?.contractorCompany) {
        contractorCompanies = [business.contractorCompany];
      }
      this.contractorCompanies = contractorCompanies as any;

      // Si el empleado ya tenía empresa contratista, disparar carga de bloques y preseleccionar
      const emp: any = this.employee || {};
      let ccId: any = this.getId(emp, 'contractor_company_id', 'contractorCompanyId', 'contractorCompany');
      if (ccId === '' || ccId == null) {
        // Fallback por nombre si no vino id en el empleado
        const ccName = emp.contractor_company_name || emp.contractorCompanyName || emp.contractor_company?.name || emp.contractorCompany?.name;
        ccId = this.resolveIdByName(this.contractorCompanies as any[], ccName);
      }
      const ccIdNum = Number(ccId);
      if (!isNaN(ccIdNum) && ccIdNum) {
        this.employeeForm.patchValue({ contractor_company_id: String(ccIdNum) });
        this.loadContractorBlocksForBusiness(ccIdNum, () => {
          // Preseleccionar bloque del empleado por id o por nombre
          const currentBlockVal = this.employeeForm.get('contractor_block_id')?.value;
          if (!currentBlockVal) {
            let cbId: any = this.getId(emp, 'contractor_block_id', 'contractorBlockId', 'contractorBlock');
            let toSet = cbId ? String(cbId) : '';
            if (!toSet) {
              const cbName = emp.contractor_block_name || emp.contractorBlockName || emp.contractor_block?.name || emp.contractorBlock?.name;
              toSet = this.resolveIdByName(this.availableContractorBlocks as any[], cbName);
            }
            if (toSet) this.employeeForm.patchValue({ contractor_block_id: toSet });
          }
        });
      }
    } catch (error) {
      console.error('Error al cargar empresas contratistas:', error);
      this.contractorCompanies = [];
      this.availableContractorBlocks = [];
    }
  }

  onContractorCompanyChange(): void {
    const contractorCompanyId = this.employeeForm.get('contractor_company_id')?.value;
    this.employeeForm.patchValue({ contractor_block_id: '' });
    this.availableContractorBlocks = [];
    const idNum = Number(contractorCompanyId);
    if (!isNaN(idNum) && idNum) {
      this.loadContractorBlocksForBusiness(idNum, () => {
        if (this.availableContractorBlocks.length === 1) {
          const only = this.availableContractorBlocks[0];
          if (only && only.id != null) {
            this.employeeForm.patchValue({ contractor_block_id: String(only.id) });
          }
        }
      });
    }
  }

  private loadContractorBlocksForBusiness(contractorCompanyId: number, afterLoad?: () => void): void {
    if (!contractorCompanyId) {
      this.availableContractorBlocks = [];
      if (afterLoad) afterLoad();
      return;
    }
    // Preferir API directa de bloques por empresa contratista
    this.contractorBlockService.getActiveBlocksByCompanyId(contractorCompanyId).subscribe({
      next: (blocks) => {
        this.availableContractorBlocks = blocks || [];
        if (afterLoad) afterLoad();
      },
      error: () => {
        // Fallback a todos los bloques por empresa
        this.contractorBlockService.getBlocksByCompanyId(contractorCompanyId).subscribe({
          next: (blocks) => {
            this.availableContractorBlocks = blocks || [];
            if (afterLoad) afterLoad();
          },
          error: () => {
            // Último fallback: derivar desde detalles de empresa
            this.businessService.getDetails(this.businessId).subscribe({
              next: (business: any) => {
                let configuredBlocks = business?.contractor_blocks || business?.contractorBlocks || [];
                if (!configuredBlocks || configuredBlocks.length === 0) {
                  const companies = business?.contractor_companies || business?.contractorCompanies || [];
                  const aggregated: any[] = [];
                  for (const c of companies) {
                    const cId = c?.id != null ? Number(c.id) : null;
                    const cBlocks = c?.blocks || c?.contractor_blocks || c?.contractorBlocks || [];
                    for (const b of cBlocks) {
                      if (cId != null && (b.contractor_company_id == null) && (!b.contractorCompany || !b.contractor_company)) {
                        b.contractor_company_id = cId;
                      }
                      aggregated.push(b);
                    }
                  }
                  configuredBlocks = aggregated;
                }
                const blocksForSelectedCompany = configuredBlocks.filter((block: any) => {
                  let blockContractorId = null;
                  if (block.contractor_company_id) blockContractorId = Number(block.contractor_company_id);
                  else if (block.contractorCompany?.id) blockContractorId = Number(block.contractorCompany.id);
                  else if (block.contractor_company?.id) blockContractorId = Number(block.contractor_company.id);
                  return blockContractorId === Number(contractorCompanyId);
                });
                this.availableContractorBlocks = blocksForSelectedCompany;
                if (afterLoad) afterLoad();
              },
              error: () => {
                this.availableContractorBlocks = [];
                if (afterLoad) afterLoad();
              }
            });
          }
        });
      }
    });
  }
}