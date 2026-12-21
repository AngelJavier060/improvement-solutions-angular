import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { map, distinctUntilChanged, switchMap, tap } from 'rxjs/operators';
import { of } from 'rxjs';
import {
  compareCatalogId,
  coerceCatalogId,
  ensureCatalogItem,
  resolveCatalogIdByName
} from './ficha-catalog-select.util';
import { FleetService } from '../../../../../services/fleet.service';
import {
  CreateVehicleRequest,
  FichaCatalogsResponse,
  MaintenanceCatalogItem
} from '../../../../../models/vehicle.model';
import {
  FichaTipoProfile,
  isMaquinariaProfile,
  isMontacargasProfile,
  isPlataformaProfile,
  isVacuumProfile,
  resolveFichaProfile
} from './ficha-tipo-profile.util';
import { NuevaFichaVacuumSectionComponent } from './nueva-ficha-vacuum-section.component';
import { NuevaFichaGruaSectionComponent } from './nueva-ficha-grua-section.component';
import { NuevaFichaMaquinariaSectionComponent } from './nueva-ficha-maquinaria-section.component';
import { NuevaFichaPlataformaSectionComponent } from './nueva-ficha-plataforma-section.component';
import { NuevaFichaMontacargasSectionComponent } from './nueva-ficha-montacargas-section.component';

@Component({
  selector: 'app-nueva-ficha',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    NuevaFichaGruaSectionComponent,
    NuevaFichaMaquinariaSectionComponent,
    NuevaFichaPlataformaSectionComponent,
    NuevaFichaMontacargasSectionComponent,
    NuevaFichaVacuumSectionComponent
  ],
  templateUrl: './nueva-ficha.component.html',
  styleUrls: ['./nueva-ficha.component.scss']
})
export class NuevaFichaComponent implements OnInit {
  vehicleForm!: FormGroup;
  businessRuc: string = '';
  /** Si no es null, estamos editando una ficha existente */
  editingVehicleId: number | null = null;
  loading = false;
  catalogsLoading = true;
  error = '';
  catalogs: FichaCatalogsResponse | null = null;

  fotoPrincipalPreview = '';
  fotoLateralPreview = '';
  fotoInteriorPreview = '';

  readonly compareCatalogId = compareCatalogId;

  constructor(
    private fb: FormBuilder,
    private route: ActivatedRoute,
    private router: Router,
    private fleetService: FleetService
  ) {}

  ngOnInit(): void {
    this.createForm();
    const parent = this.route.parent;
    if (!parent) {
      this.catalogsLoading = false;
      this.error = 'Ruta inválida: falta el contexto de empresa.';
      return;
    }
    parent.paramMap.pipe(
      map(pm => (pm.get('ruc') || '').trim()),
      distinctUntilChanged(),
      switchMap(ruc => {
        if (!ruc) {
          this.businessRuc = '';
          this.catalogsLoading = false;
          this.catalogs = null;
          this.error = 'No se encontró el RUC en la URL.';
          return of(null);
        }
        this.businessRuc = ruc;
        this.error = '';
        if (!this.catalogs) {
          this.catalogsLoading = true;
        }
        return this.fleetService.getFichaCatalogs(ruc).pipe(
          tap(cats => {
            this.catalogs = cats;
            this.catalogsLoading = false;
          }),
          switchMap(cats =>
            this.route.paramMap.pipe(
              map(cpm => {
                const vid = cpm.get('vehicleId');
                return vid != null && vid !== '' ? +vid : null;
              }),
              distinctUntilChanged(),
              switchMap(vehicleId => {
                this.editingVehicleId = vehicleId;
                if (vehicleId == null) {
                  return of({ cats, vehicle: null as Record<string, unknown> | null });
                }
                return this.fleetService.getVehicleById(ruc, vehicleId).pipe(
                  map(vehicle => ({ cats, vehicle: vehicle as unknown as Record<string, unknown> }))
                );
              })
            )
          )
        );
      })
    ).subscribe({
      next: result => {
        if (!result) return;
        this.catalogsLoading = false;
        if (result.vehicle) {
          this.patchFormFromVehicle(result.vehicle);
        }
      },
      error: err => {
        console.error(err);
        this.catalogsLoading = false;
        this.error =
          this.editingVehicleId != null
            ? 'No se pudo cargar la ficha o los catálogos.'
            : 'No se pudieron cargar los catálogos de la empresa. Verifique el RUC y la configuración de mantenimiento.';
      }
    });
  }

  private resolvePropietarioId(v: Record<string, unknown>): number | null {
    return resolveCatalogIdByName(
      this.catalogs?.propietarioVehiculos,
      v['propietarioVehiculoId'],
      v['propietario']
    );
  }

  private enrichCatalogsFromVehicle(v: Record<string, unknown>): void {
    if (!this.catalogs) return;
    const pairs: Array<{ key: keyof FichaCatalogsResponse; id: number | null; name: unknown }> = [
      { key: 'claseVehiculos', id: coerceCatalogId(v['claseVehiculoId']), name: v['clase'] },
      { key: 'tipoVehiculos', id: coerceCatalogId(v['tipoVehiculoId']), name: v['tipoVehiculo'] },
      { key: 'marcaVehiculos', id: coerceCatalogId(v['marcaVehiculoId']), name: v['marca'] },
      { key: 'colorVehiculos', id: coerceCatalogId(v['colorVehiculoId']), name: v['color'] },
      { key: 'paisOrigenes', id: coerceCatalogId(v['paisOrigenId']), name: v['paisOrigen'] },
      { key: 'tipoCombustibles', id: coerceCatalogId(v['tipoCombustibleId']), name: v['tipoCombustible'] },
      { key: 'estadoUnidades', id: coerceCatalogId(v['estadoUnidadId']), name: v['estadoUnidad'] },
      { key: 'transmisiones', id: coerceCatalogId(v['transmisionId']), name: v['transmision'] },
      { key: 'propietarioVehiculos', id: coerceCatalogId(v['propietarioVehiculoId']), name: v['propietario'] },
      { key: 'numeroEjes', id: coerceCatalogId(v['numeroEjeId']), name: v['numeroEjesLabel'] },
      { key: 'configuracionEjes', id: coerceCatalogId(v['configuracionEjeId']), name: v['configuracionEjes'] }
    ];
    for (const p of pairs) {
      const list = ensureCatalogItem(this.catalogs[p.key] as MaintenanceCatalogItem[], p.id, String(p.name || ''));
      (this.catalogs as unknown as Record<string, unknown>)[p.key] = list;
    }
  }

  private propietarioNameById(id: number | null | undefined): string {
    if (id == null) {
      return '';
    }
    return this.catalogs?.propietarioVehiculos?.find(x => x.id === id)?.name || '';
  }

  private patchFormFromVehicle(v: Record<string, unknown>): void {
    this.enrichCatalogsFromVehicle(v);
    this.vehicleForm.patchValue({
      codigoEquipo: v['codigoEquipo'] ?? '',
      placa: v['placa'] ?? '',
      claseVehiculoId: resolveCatalogIdByName(this.catalogs?.claseVehiculos, v['claseVehiculoId'], v['clase']),
      entidadRemitenteId: coerceCatalogId(v['entidadRemitenteId']),
      tipoVehiculoId: resolveCatalogIdByName(this.catalogs?.tipoVehiculos, v['tipoVehiculoId'], v['tipoVehiculo']),
      marcaVehiculoId: resolveCatalogIdByName(this.catalogs?.marcaVehiculos, v['marcaVehiculoId'], v['marca']),
      modelo: v['modelo'] ?? '',
      anio: v['anio'] ?? null,
      serieChasis: v['serieChasis'] ?? '',
      serieMotor: v['serieMotor'] ?? '',
      propietarioVehiculoId: this.resolvePropietarioId(v),
      colorVehiculoId: resolveCatalogIdByName(this.catalogs?.colorVehiculos, v['colorVehiculoId'], v['color']),
      paisOrigenId: resolveCatalogIdByName(this.catalogs?.paisOrigenes, v['paisOrigenId'], v['paisOrigen']),
      tipoCombustibleId: resolveCatalogIdByName(
        this.catalogs?.tipoCombustibles,
        v['tipoCombustibleId'],
        v['tipoCombustible']
      ),
      estadoUnidadId: resolveCatalogIdByName(this.catalogs?.estadoUnidades, v['estadoUnidadId'], v['estadoUnidad']),
      transmisionId: resolveCatalogIdByName(this.catalogs?.transmisiones, v['transmisionId'], v['transmision']),
      estadoActivo: v['estadoActivo'] ?? 'ACTIVO',
      cilindraje: v['cilindraje'] ?? '',
      pasajeros: v['pasajeros'] ?? null,
      tonelaje: v['tonelaje'] ?? '',
      capacidad: v['capacidad'] ?? '',
      potencia: v['potencia'] ?? '',
      kmInicio: v['kmInicio'] ?? null,
      largo: v['largo'] ?? '',
      ancho: v['ancho'] ?? '',
      alto: v['alto'] ?? '',
      proyectoAsignado: v['proyectoAsignado'] ?? '',
      numeroEjeId: resolveCatalogIdByName(this.catalogs?.numeroEjes, v['numeroEjeId'], v['numeroEjesLabel']),
      configuracionEjeId: resolveCatalogIdByName(
        this.catalogs?.configuracionEjes,
        v['configuracionEjeId'],
        v['configuracionEjes']
      ),
      medidaNeumaticos: v['medidaNeumaticos'] ?? '',
      marcaNeumatico: v['marcaNeumatico'] ?? '',
      kmReencauche: v['kmReencauche'] ?? '',
      numeroRepuestos: v['numeroRepuestos'] ?? 0,
      observaciones: v['observaciones'] ?? ''
    });
    this.patchEspecificacionesFromJson(v['especificaciones'] as string | undefined);
    this.fotoPrincipalPreview = (v['fotoPrincipal'] as string) || '';
    this.fotoLateralPreview = (v['fotoLateral'] as string) || '';
    this.fotoInteriorPreview = (v['fotoInterior'] as string) || '';
  }

  createForm(): void {
    this.vehicleForm = this.fb.group({
      codigoEquipo: ['', Validators.required],
      placa: ['', Validators.required],
      claseVehiculoId: [null as number | null],
      entidadRemitenteId: [null as number | null],
      tipoVehiculoId: [null as number | null],
      marcaVehiculoId: [null as number | null],
      modelo: [''],
      anio: [null as number | null],
      serieChasis: [''],
      serieMotor: [''],
      propietarioVehiculoId: [null as number | null],
      colorVehiculoId: [null as number | null],
      paisOrigenId: [null as number | null],
      tipoCombustibleId: [null as number | null],
      estadoUnidadId: [null as number | null],
      transmisionId: [null as number | null],
      estadoActivo: ['ACTIVO', Validators.required],
      cilindraje: [''],
      pasajeros: [null as number | null],
      tonelaje: [''],
      capacidad: [''],
      potencia: [''],
      kmInicio: [null as number | null],
      largo: [''],
      ancho: [''],
      alto: [''],
      proyectoAsignado: [''],
      numeroEjeId: [null as number | null],
      configuracionEjeId: [null as number | null],
      medidaNeumaticos: [''],
      marcaNeumatico: [''],
      kmReencauche: [''],
      numeroRepuestos: [0],
      observaciones: [''],
      gruaMedicionUso: ['horometro_km'],
      gruaColorTexto: [''],
      gruaHorometroInicial: [null as number | null],
      gruaMantenimientoHoras: [null as number | null],
      gruaTipo: ['articulada_camion'],
      gruaSeccionesPluma: [null as number | null],
      gruaPlumaMin: [''],
      gruaPlumaMax: [''],
      gruaJibPlumin: [''],
      gruaRadioMaxTrabajo: [''],
      gruaAlturaMaxIzaje: [''],
      gruaContrapeso: [''],
      gruaEstabilizadores: ['si'],
      gruaAperturaEstabilizadores: [''],
      gruaRodaje: ['neumaticos_camion'],
      gruaSegLmi: [true],
      gruaSegAnguloRadio: [true],
      gruaSegAnemometro: [false],
      gruaSegAntiTwoBlock: [true],
      gruaSegAlarmaRetroceso: [true],
      gruaSegPestilloGancho: [true],
      gruaSegParoEmergencia: [true],
      gruaSegExtintor: [true],
      maqMedicionUso: ['horometro'],
      maqHorometroInicial: [null as number | null],
      maqMantenimientoHoras: [null as number | null],
      maqTrenRodaje: ['orugas'],
      maqTipoZapata: ['triple_garra'],
      maqAnchoZapataMm: [null as number | null],
      maqZapatasPorLado: [null as number | null],
      maqLongitudOruga: [''],
      maqHorasCambioRodaje: [null as number | null],
      excProfMaxExcavacion: [''],
      excAlcanceMax: [''],
      excAlturaMaxDescarga: [''],
      maqAccMartillo: [true],
      maqAccCucharonZanja: [true],
      maqAccAcopleRapido: [true],
      maqAccRipper: [false],
      maqAccPinza: [false],
      platMedicionUso: ['odometro_cubo'],
      platEjeLevantable: ['si_eje1'],
      platNumeroEjes: [3],
      platPesoBruto: [''],
      platTipoPlataforma: ['plana'],
      platTipoPiso: ['madera_acero'],
      platSuspension: ['neumatica'],
      platFrenos: ['aire_abs'],
      platKingPin: ['2'],
      platPatasApoyo: ['mecanicas_2v'],
      platTwistlocks: [null as number | null],
      platPuntosAmarre: [null as number | null],
      platMalacates: [null as number | null],
      platEstacas: ['removibles'],
      platRampas: ['no_tiene'],
      platCajaHerramientas: ['si'],
      platSegGuardachoques: [true],
      platSegCintaReflectiva: [true],
      platSegLuces: [true],
      platSegLoderas: [true],
      platSegCadenas: [true],
      platSegConos: [true],
      platSegBanderolas: [true],
      platSegExtintor: [false],
      mcMedicionUso: ['horometro'],
      mcTipoEnergia: ['diesel'],
      mcHorometroInicial: [null as number | null],
      mcMantenimientoHoras: [null as number | null],
      mcTipoLlanta: ['neumatica'],
      mcMedidaDelantera: [''],
      mcMedidaTrasera: [''],
      mcLlantasMontadas: ['6_doble'],
      mcCapacidadNominalKg: [null as number | null],
      mcCentroCargaMm: [null as number | null],
      mcAlturaMaxElevacion: [''],
      mcTipoMastil: ['triplex'],
      mcLargoUnasMm: [null as number | null],
      mcDesplazadorLateral: ['si'],
      mcVoltajeBateria: [''],
      mcCambioBateria: ['no_aplica'],
      mcSegAlarmaRetroceso: [true],
      mcSegLuzRetroceso: [true],
      mcSegLuzAzul: [true],
      mcSegCinturon: [true],
      mcSegFops: [true],
      mcSegExtintor: [true],
      mcSegPlacaCapacidad: [true],
      mcSegBocina: [true],
      vacModalidadUnidad: ['remolque'],
      vacMedicionUso: ['km_horometro'],
      vacKingPin: ['2'],
      vacNumeroEjes: [3],
      vacEjesMotrices: ['no_aplica'],
      vacEjeLevantable: ['no'],
      vacHorometroBomba: [null as number | null],
      vacPesoBruto: [''],
      vacSuspension: ['neumatica'],
      vacFrenos: ['aire_abs'],
      vacPatasApoyo: ['mecanicas_2v'],
      vacNumeroCompartimentos: [1],
      vacCapacidadTanqueBbl: [''],
      vacMaterialTanque: ['acero_carbono'],
      vacEspesorParedMm: [null as number | null],
      vacFluidosAutorizados: [''],
      vacPresionVacioMax: [''],
      vacMarcaModeloBomba: [''],
      vacCaudalBombaCfm: [null as number | null],
      vacAccionamientoBomba: ['hidraulico'],
      vacMangueras: [''],
      vacValvulaDescarga: [''],
      vacTapaInspeccion: [''],
      vacRecubrimientoInterno: ['epoxico'],
      vacSegAlivioPresion: [true],
      vacSegAlivioVacio: [true],
      vacSegRebosePrimario: [true],
      vacSegReboseSecundario: [true],
      vacSegVacuometro: [true],
      vacSegArrestallamas: [true],
      vacSegPuestaTierra: [true],
      vacSegRomboNfpa: [true],
      vacSegKitAntiderrames: [true],
      vacSegGuardachoques: [true],
      vacSegCintaReflectiva: [true],
      vacSegPasarelaBaranda: [true]
    });
  }

  fichaProfile(): FichaTipoProfile {
    return resolveFichaProfile(this.selectedTipoVehiculoName(), this.selectedClaseVehiculoName());
  }

  isGruaFicha(): boolean {
    return this.fichaProfile() === 'grua';
  }

  isMaquinariaFicha(): boolean {
    return isMaquinariaProfile(this.fichaProfile());
  }

  isVehiculoFicha(): boolean {
    return this.fichaProfile() === 'vehiculo';
  }

  isPlataformaFicha(): boolean {
    return isPlataformaProfile(this.fichaProfile());
  }

  isMontacargasFicha(): boolean {
    return isMontacargasProfile(this.fichaProfile());
  }

  isVacuumFicha(): boolean {
    return isVacuumProfile(this.fichaProfile());
  }

  selectedTipoVehiculoName(): string {
    const id = this.vehicleForm?.get('tipoVehiculoId')?.value;
    if (id == null || !this.catalogs?.tipoVehiculos) {
      return '';
    }
    return this.catalogs.tipoVehiculos.find(t => Number(t.id) === Number(id))?.name ?? '';
  }

  selectedClaseVehiculoName(): string {
    const id = this.vehicleForm?.get('claseVehiculoId')?.value;
    if (id == null || !this.catalogs?.claseVehiculos) {
      return '';
    }
    return this.catalogs.claseVehiculos.find(c => Number(c.id) === Number(id))?.name ?? '';
  }

  fichaTitleSuffix(): string {
    const profile = this.fichaProfile();
    if (profile === 'grua') {
      return ' — Grúa';
    }
    if (profile === 'excavadora') {
      return ' — Excavadora';
    }
    if (profile === 'maquinaria') {
      return ' — Maquinaria';
    }
    if (profile === 'plataforma') {
      return ' — Plataforma';
    }
    if (profile === 'montacargas') {
      return ' — Montacargas';
    }
    if (profile === 'vacuum') {
      return ' — Vacuum';
    }
    return '';
  }

  medicionBadgeLabel(): string {
    if (this.isGruaFicha()) {
      return this.vehicleForm.get('gruaMedicionUso')?.value === 'horometro_km'
        ? 'HORÓMETRO + KILOMETRAJE'
        : 'MANTENIMIENTO POR HORAS';
    }
    if (this.isMaquinariaFicha() || this.isMontacargasFicha()) {
      if (this.isMontacargasFicha()) {
        return 'MANTENIMIENTO POR HORAS';
      }
      return this.vehicleForm.get('maqMedicionUso')?.value === 'horometro_km'
        ? 'HORÓMETRO + KILOMETRAJE'
        : 'MANTENIMIENTO POR HORAS';
    }
    if (this.isPlataformaFicha()) {
      return this.vehicleForm.get('platMedicionUso')?.value === 'gps'
        ? 'KILOMETRAJE (GPS)'
        : 'KILOMETRAJE (ODÓMETRO DE CUBO)';
    }
    if (this.isVacuumFicha()) {
      return this.vehicleForm.get('vacMedicionUso')?.value === 'km'
        ? 'KILOMETRAJE'
        : 'KM + HORÓMETRO BOMBA';
    }
    return '';
  }

  saveButtonLabel(): string {
    if (this.loading) {
      return 'Guardando...';
    }
    const profile = this.fichaProfile();
    if (this.editingVehicleId != null) {
      if (profile === 'grua') return 'Actualizar grúa';
      if (profile === 'excavadora') return 'Actualizar excavadora';
      if (profile === 'maquinaria') return 'Actualizar maquinaria';
      if (profile === 'plataforma') return 'Actualizar plataforma';
      if (profile === 'montacargas') return 'Actualizar montacargas';
      if (profile === 'vacuum') return 'Actualizar vacuum';
      return 'Actualizar ficha';
    }
    if (profile === 'grua') return 'Guardar grúa';
    if (profile === 'excavadora') return 'Guardar excavadora';
    if (profile === 'maquinaria') return 'Guardar maquinaria';
    if (profile === 'plataforma') return 'Guardar plataforma';
    if (profile === 'montacargas') return 'Guardar montacargas';
    if (profile === 'vacuum') return 'Guardar vacuum';
    return 'Guardar Activo';
  }

  private patchEspecificacionesFromJson(raw: string | undefined): void {
    if (!raw?.trim()) {
      return;
    }
    try {
      const data = JSON.parse(raw) as Record<string, unknown>;
      const profile = data['profile'];
      if (profile === 'grua') {
        this.patchGruaFieldsFromJson(data);
      } else if (profile === 'excavadora' || profile === 'maquinaria') {
        this.patchMaquinariaFieldsFromJson(data);
      } else if (profile === 'plataforma') {
        this.patchPlataformaFieldsFromJson(data);
      } else if (profile === 'montacargas') {
        this.patchMontacargasFieldsFromJson(data);
      } else if (profile === 'vacuum') {
        this.patchVacuumFieldsFromJson(data);
      }
    } catch {
      // JSON inválido
    }
  }

  private patchGruaFieldsFromJson(data: Record<string, unknown>): void {
      const patch: Record<string, unknown> = {};
      const keys = [
        'gruaMedicionUso', 'gruaColorTexto',
        'gruaHorometroInicial', 'gruaMantenimientoHoras', 'gruaTipo', 'gruaSeccionesPluma', 'gruaPlumaMin',
        'gruaPlumaMax', 'gruaJibPlumin', 'gruaRadioMaxTrabajo', 'gruaAlturaMaxIzaje', 'gruaContrapeso',
        'gruaEstabilizadores', 'gruaAperturaEstabilizadores', 'gruaRodaje'
      ];
      for (const k of keys) {
        if (data[k] !== undefined) {
          patch[k] = data[k];
        }
      }
      const seg = data['seguridad'] as Record<string, boolean> | undefined;
      if (seg) {
        patch['gruaSegLmi'] = !!seg['lmi'];
        patch['gruaSegAnguloRadio'] = !!seg['anguloRadio'];
        patch['gruaSegAnemometro'] = !!seg['anemometro'];
        patch['gruaSegAntiTwoBlock'] = !!seg['antiTwoBlock'];
        patch['gruaSegAlarmaRetroceso'] = !!seg['alarmaRetroceso'];
        patch['gruaSegPestilloGancho'] = !!seg['pestilloGancho'];
        patch['gruaSegParoEmergencia'] = !!seg['paroEmergencia'];
        patch['gruaSegExtintor'] = !!seg['extintor'];
      }
    this.vehicleForm.patchValue(patch);
  }

  private patchMaquinariaFieldsFromJson(data: Record<string, unknown>): void {
    const keys = [
      'maqMedicionUso', 'maqHorometroInicial', 'maqMantenimientoHoras', 'maqTrenRodaje', 'maqTipoZapata',
      'maqAnchoZapataMm', 'maqZapatasPorLado', 'maqLongitudOruga', 'maqHorasCambioRodaje',
      'excProfMaxExcavacion', 'excAlcanceMax', 'excAlturaMaxDescarga'
    ];
    const patch: Record<string, unknown> = {};
    for (const k of keys) {
      if (data[k] !== undefined) {
        patch[k] = data[k];
      }
    }
    const acc = data['accesorios'] as Record<string, boolean> | undefined;
    if (acc) {
      patch['maqAccMartillo'] = !!acc['martillo'];
      patch['maqAccCucharonZanja'] = !!acc['cucharonZanja'];
      patch['maqAccAcopleRapido'] = !!acc['acopleRapido'];
      patch['maqAccRipper'] = !!acc['ripper'];
      patch['maqAccPinza'] = !!acc['pinza'];
    }
    this.vehicleForm.patchValue(patch);
  }

  private patchPlataformaFieldsFromJson(data: Record<string, unknown>): void {
    const keys = [
      'platMedicionUso', 'platEjeLevantable', 'platNumeroEjes', 'platPesoBruto',
      'platTipoPlataforma', 'platTipoPiso', 'platSuspension', 'platFrenos', 'platKingPin', 'platPatasApoyo',
      'platTwistlocks', 'platPuntosAmarre', 'platMalacates', 'platEstacas', 'platRampas', 'platCajaHerramientas'
    ];
    const patch: Record<string, unknown> = {};
    for (const k of keys) {
      if (data[k] !== undefined) {
        patch[k] = data[k];
      }
    }
    const seg = data['seguridad'] as Record<string, boolean> | undefined;
    if (seg) {
      patch['platSegGuardachoques'] = !!seg['guardachoques'];
      patch['platSegCintaReflectiva'] = !!seg['cintaReflectiva'];
      patch['platSegLuces'] = !!seg['luces'];
      patch['platSegLoderas'] = !!seg['loderas'];
      patch['platSegCadenas'] = !!seg['cadenas'];
      patch['platSegConos'] = !!seg['conos'];
      patch['platSegBanderolas'] = !!seg['banderolas'];
      patch['platSegExtintor'] = !!seg['extintor'];
    }
    this.vehicleForm.patchValue(patch);
  }

  private patchMontacargasFieldsFromJson(data: Record<string, unknown>): void {
    const keys = [
      'mcMedicionUso', 'mcTipoEnergia', 'mcHorometroInicial', 'mcMantenimientoHoras', 'mcTipoLlanta',
      'mcMedidaDelantera', 'mcMedidaTrasera', 'mcLlantasMontadas', 'mcCapacidadNominalKg', 'mcCentroCargaMm',
      'mcAlturaMaxElevacion', 'mcTipoMastil', 'mcLargoUnasMm', 'mcDesplazadorLateral', 'mcVoltajeBateria',
      'mcCambioBateria'
    ];
    const patch: Record<string, unknown> = {};
    for (const k of keys) {
      if (data[k] !== undefined) {
        patch[k] = data[k];
      }
    }
    const seg = data['seguridad'] as Record<string, boolean> | undefined;
    if (seg) {
      patch['mcSegAlarmaRetroceso'] = !!seg['alarmaRetroceso'];
      patch['mcSegLuzRetroceso'] = !!seg['luzRetroceso'];
      patch['mcSegLuzAzul'] = !!seg['luzAzul'];
      patch['mcSegCinturon'] = !!seg['cinturon'];
      patch['mcSegFops'] = !!seg['fops'];
      patch['mcSegExtintor'] = !!seg['extintor'];
      patch['mcSegPlacaCapacidad'] = !!seg['placaCapacidad'];
      patch['mcSegBocina'] = !!seg['bocina'];
    }
    this.vehicleForm.patchValue(patch);
  }

  private buildEspecificacionesJson(v: Record<string, unknown>): string | undefined {
    const profile = this.fichaProfile();
    if (profile === 'grua') {
      return this.buildGruaEspecificacionesJson(v);
    }
    if (profile === 'excavadora' || profile === 'maquinaria') {
      return this.buildMaquinariaEspecificacionesJson(v, profile);
    }
    if (profile === 'plataforma') {
      return this.buildPlataformaEspecificacionesJson(v);
    }
    if (profile === 'montacargas') {
      return this.buildMontacargasEspecificacionesJson(v);
    }
    if (profile === 'vacuum') {
      return this.buildVacuumEspecificacionesJson(v);
    }
    return undefined;
  }

  private buildGruaEspecificacionesJson(v: Record<string, unknown>): string {
    return JSON.stringify({
      profile: 'grua',
      gruaMedicionUso: v['gruaMedicionUso'],
      gruaColorTexto: v['gruaColorTexto'],
      gruaHorometroInicial: v['gruaHorometroInicial'],
      gruaMantenimientoHoras: v['gruaMantenimientoHoras'],
      gruaTipo: v['gruaTipo'],
      gruaSeccionesPluma: v['gruaSeccionesPluma'],
      gruaPlumaMin: v['gruaPlumaMin'],
      gruaPlumaMax: v['gruaPlumaMax'],
      gruaJibPlumin: v['gruaJibPlumin'],
      gruaRadioMaxTrabajo: v['gruaRadioMaxTrabajo'],
      gruaAlturaMaxIzaje: v['gruaAlturaMaxIzaje'],
      gruaContrapeso: v['gruaContrapeso'],
      gruaEstabilizadores: v['gruaEstabilizadores'],
      gruaAperturaEstabilizadores: v['gruaAperturaEstabilizadores'],
      gruaRodaje: v['gruaRodaje'],
      seguridad: {
        lmi: !!v['gruaSegLmi'],
        anguloRadio: !!v['gruaSegAnguloRadio'],
        anemometro: !!v['gruaSegAnemometro'],
        antiTwoBlock: !!v['gruaSegAntiTwoBlock'],
        alarmaRetroceso: !!v['gruaSegAlarmaRetroceso'],
        pestilloGancho: !!v['gruaSegPestilloGancho'],
        paroEmergencia: !!v['gruaSegParoEmergencia'],
        extintor: !!v['gruaSegExtintor']
      }
    });
  }

  private buildMaquinariaEspecificacionesJson(
    v: Record<string, unknown>,
    profile: 'excavadora' | 'maquinaria'
  ): string {
    return JSON.stringify({
      profile,
      maqMedicionUso: v['maqMedicionUso'],
      maqHorometroInicial: v['maqHorometroInicial'],
      maqMantenimientoHoras: v['maqMantenimientoHoras'],
      maqTrenRodaje: v['maqTrenRodaje'],
      maqTipoZapata: v['maqTipoZapata'],
      maqAnchoZapataMm: v['maqAnchoZapataMm'],
      maqZapatasPorLado: v['maqZapatasPorLado'],
      maqLongitudOruga: v['maqLongitudOruga'],
      maqHorasCambioRodaje: v['maqHorasCambioRodaje'],
      excProfMaxExcavacion: v['excProfMaxExcavacion'],
      excAlcanceMax: v['excAlcanceMax'],
      excAlturaMaxDescarga: v['excAlturaMaxDescarga'],
      accesorios: {
        martillo: !!v['maqAccMartillo'],
        cucharonZanja: !!v['maqAccCucharonZanja'],
        acopleRapido: !!v['maqAccAcopleRapido'],
        ripper: !!v['maqAccRipper'],
        pinza: !!v['maqAccPinza']
      }
    });
  }

  private buildPlataformaEspecificacionesJson(v: Record<string, unknown>): string {
    return JSON.stringify({
      profile: 'plataforma',
      platMedicionUso: v['platMedicionUso'],
      platEjeLevantable: v['platEjeLevantable'],
      platNumeroEjes: v['platNumeroEjes'],
      platPesoBruto: v['platPesoBruto'],
      platTipoPlataforma: v['platTipoPlataforma'],
      platTipoPiso: v['platTipoPiso'],
      platSuspension: v['platSuspension'],
      platFrenos: v['platFrenos'],
      platKingPin: v['platKingPin'],
      platPatasApoyo: v['platPatasApoyo'],
      platTwistlocks: v['platTwistlocks'],
      platPuntosAmarre: v['platPuntosAmarre'],
      platMalacates: v['platMalacates'],
      platEstacas: v['platEstacas'],
      platRampas: v['platRampas'],
      platCajaHerramientas: v['platCajaHerramientas'],
      seguridad: {
        guardachoques: !!v['platSegGuardachoques'],
        cintaReflectiva: !!v['platSegCintaReflectiva'],
        luces: !!v['platSegLuces'],
        loderas: !!v['platSegLoderas'],
        cadenas: !!v['platSegCadenas'],
        conos: !!v['platSegConos'],
        banderolas: !!v['platSegBanderolas'],
        extintor: !!v['platSegExtintor']
      }
    });
  }

  private buildMontacargasEspecificacionesJson(v: Record<string, unknown>): string {
    return JSON.stringify({
      profile: 'montacargas',
      mcMedicionUso: v['mcMedicionUso'],
      mcTipoEnergia: v['mcTipoEnergia'],
      mcHorometroInicial: v['mcHorometroInicial'],
      mcMantenimientoHoras: v['mcMantenimientoHoras'],
      mcTipoLlanta: v['mcTipoLlanta'],
      mcMedidaDelantera: v['mcMedidaDelantera'],
      mcMedidaTrasera: v['mcMedidaTrasera'],
      mcLlantasMontadas: v['mcLlantasMontadas'],
      mcCapacidadNominalKg: v['mcCapacidadNominalKg'],
      mcCentroCargaMm: v['mcCentroCargaMm'],
      mcAlturaMaxElevacion: v['mcAlturaMaxElevacion'],
      mcTipoMastil: v['mcTipoMastil'],
      mcLargoUnasMm: v['mcLargoUnasMm'],
      mcDesplazadorLateral: v['mcDesplazadorLateral'],
      mcVoltajeBateria: v['mcVoltajeBateria'],
      mcCambioBateria: v['mcCambioBateria'],
      seguridad: {
        alarmaRetroceso: !!v['mcSegAlarmaRetroceso'],
        luzRetroceso: !!v['mcSegLuzRetroceso'],
        luzAzul: !!v['mcSegLuzAzul'],
        cinturon: !!v['mcSegCinturon'],
        fops: !!v['mcSegFops'],
        extintor: !!v['mcSegExtintor'],
        placaCapacidad: !!v['mcSegPlacaCapacidad'],
        bocina: !!v['mcSegBocina']
      }
    });
  }

  private patchVacuumFieldsFromJson(data: Record<string, unknown>): void {
    const keys = [
      'vacModalidadUnidad', 'vacMedicionUso', 'vacKingPin', 'vacNumeroEjes', 'vacEjesMotrices', 'vacEjeLevantable',
      'vacHorometroBomba', 'vacPesoBruto', 'vacSuspension', 'vacFrenos', 'vacPatasApoyo', 'vacNumeroCompartimentos',
      'vacCapacidadTanqueBbl', 'vacMaterialTanque', 'vacEspesorParedMm', 'vacFluidosAutorizados', 'vacPresionVacioMax',
      'vacMarcaModeloBomba', 'vacCaudalBombaCfm', 'vacAccionamientoBomba', 'vacMangueras', 'vacValvulaDescarga',
      'vacTapaInspeccion', 'vacRecubrimientoInterno'
    ];
    const patch: Record<string, unknown> = {};
    for (const k of keys) {
      if (data[k] !== undefined) {
        patch[k] = data[k];
      }
    }
    const seg = data['seguridad'] as Record<string, boolean> | undefined;
    if (seg) {
      patch['vacSegAlivioPresion'] = !!seg['alivioPresion'];
      patch['vacSegAlivioVacio'] = !!seg['alivioVacio'];
      patch['vacSegRebosePrimario'] = !!seg['rebosePrimario'];
      patch['vacSegReboseSecundario'] = !!seg['reboseSecundario'];
      patch['vacSegVacuometro'] = !!seg['vacuometro'];
      patch['vacSegArrestallamas'] = !!seg['arrestallamas'];
      patch['vacSegPuestaTierra'] = !!seg['puestaTierra'];
      patch['vacSegRomboNfpa'] = !!seg['romboNfpa'];
      patch['vacSegKitAntiderrames'] = !!seg['kitAntiderrames'];
      patch['vacSegGuardachoques'] = !!seg['guardachoques'];
      patch['vacSegCintaReflectiva'] = !!seg['cintaReflectiva'];
      patch['vacSegPasarelaBaranda'] = !!seg['pasarelaBaranda'];
    }
    this.vehicleForm.patchValue(patch);
  }

  private buildVacuumEspecificacionesJson(v: Record<string, unknown>): string {
    return JSON.stringify({
      profile: 'vacuum',
      vacModalidadUnidad: v['vacModalidadUnidad'],
      vacMedicionUso: v['vacMedicionUso'],
      vacKingPin: v['vacKingPin'],
      vacNumeroEjes: v['vacNumeroEjes'],
      vacEjesMotrices: v['vacEjesMotrices'],
      vacEjeLevantable: v['vacEjeLevantable'],
      vacHorometroBomba: v['vacHorometroBomba'],
      vacPesoBruto: v['vacPesoBruto'],
      vacSuspension: v['vacSuspension'],
      vacFrenos: v['vacFrenos'],
      vacPatasApoyo: v['vacPatasApoyo'],
      vacNumeroCompartimentos: v['vacNumeroCompartimentos'],
      vacCapacidadTanqueBbl: v['vacCapacidadTanqueBbl'],
      vacMaterialTanque: v['vacMaterialTanque'],
      vacEspesorParedMm: v['vacEspesorParedMm'],
      vacFluidosAutorizados: v['vacFluidosAutorizados'],
      vacPresionVacioMax: v['vacPresionVacioMax'],
      vacMarcaModeloBomba: v['vacMarcaModeloBomba'],
      vacCaudalBombaCfm: v['vacCaudalBombaCfm'],
      vacAccionamientoBomba: v['vacAccionamientoBomba'],
      vacMangueras: v['vacMangueras'],
      vacValvulaDescarga: v['vacValvulaDescarga'],
      vacTapaInspeccion: v['vacTapaInspeccion'],
      vacRecubrimientoInterno: v['vacRecubrimientoInterno'],
      seguridad: {
        alivioPresion: !!v['vacSegAlivioPresion'],
        alivioVacio: !!v['vacSegAlivioVacio'],
        rebosePrimario: !!v['vacSegRebosePrimario'],
        reboseSecundario: !!v['vacSegReboseSecundario'],
        vacuometro: !!v['vacSegVacuometro'],
        arrestallamas: !!v['vacSegArrestallamas'],
        puestaTierra: !!v['vacSegPuestaTierra'],
        romboNfpa: !!v['vacSegRomboNfpa'],
        kitAntiderrames: !!v['vacSegKitAntiderrames'],
        guardachoques: !!v['vacSegGuardachoques'],
        cintaReflectiva: !!v['vacSegCintaReflectiva'],
        pasarelaBaranda: !!v['vacSegPasarelaBaranda']
      }
    });
  }

  onProfileFileSelected(payload: { event: Event; type: 'principal' | 'lateral' | 'interior' }): void {
    this.onFileSelected(payload.event, payload.type);
  }


  schematicAxleCount(): number {
    const id = this.vehicleForm.get('numeroEjeId')?.value;
    const item = this.catalogs?.numeroEjes?.find(x => x.id === id);
    if (!item?.name) return 0;
    const m = String(item.name).match(/\d+/);
    if (!m) return 0;
    return Math.min(8, Math.max(1, parseInt(m[0], 10)));
  }

  schematicAxleIndexes(): number[] {
    const n = this.schematicAxleCount();
    return n > 0 ? Array.from({ length: n }, (_, i) => i) : [];
  }

  schematicCaption(): string {
    const cid = this.vehicleForm.get('configuracionEjeId')?.value;
    const cfg = this.catalogs?.configuracionEjes?.find(x => x.id === cid);
    const ne = this.catalogs?.numeroEjes?.find(x => x.id === this.vehicleForm.get('numeroEjeId')?.value);
    const parts: string[] = [];
    if (ne?.name) parts.push(`Ejes: ${ne.name}`);
    if (cfg?.name) parts.push(`Config. neumáticos: ${cfg.name}`);
    return parts.join(' · ') || 'Seleccione número de ejes y configuración';
  }

  schematicDriveAxleCount(): number {
    const cid = this.vehicleForm.get('configuracionEjeId')?.value;
    const cfg = this.catalogs?.configuracionEjes?.find(x => x.id === cid);
    if (!cfg?.name) return 0;
    const m = String(cfg.name).toLowerCase().replace(/\s/g, '').match(/(\d+)x(\d+)/);
    if (!m) return 0;
    const driven = parseInt(m[2], 10);
    return Math.min(this.schematicAxleCount(), Math.max(0, driven));
  }

  schematicFirstDriveIndex(): number {
    const total = this.schematicAxleCount();
    const drive = this.schematicDriveAxleCount();
    if (total <= 0 || drive <= 0) return total;
    return Math.max(0, total - drive);
  }

  isDriveAxle(axleIndex: number): boolean {
    const from = this.schematicFirstDriveIndex();
    return axleIndex >= from && this.schematicDriveAxleCount() > 0;
  }

  onFileSelected(event: Event, type: 'principal' | 'lateral' | 'interior'): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) {
      const reader = new FileReader();
      reader.onload = (e: ProgressEvent<FileReader>) => {
        const r = e.target?.result as string;
        switch (type) {
          case 'principal':
            this.fotoPrincipalPreview = r;
            break;
          case 'lateral':
            this.fotoLateralPreview = r;
            break;
          case 'interior':
            this.fotoInteriorPreview = r;
            break;
        }
      };
      reader.readAsDataURL(file);
    }
    input.value = '';
  }

  onSubmit(): void {
    if (this.vehicleForm.valid && !this.catalogsLoading) {
      this.loading = true;
      this.error = '';
      const v = this.vehicleForm.getRawValue();
      const vehicleData: CreateVehicleRequest = {
        codigoEquipo: v.codigoEquipo,
        placa: v.placa,
        claseVehiculoId: v.claseVehiculoId,
        entidadRemitenteId: this.editingVehicleId != null ? v.entidadRemitenteId : null,
        tipoVehiculoId: v.tipoVehiculoId,
        marcaVehiculoId: v.marcaVehiculoId,
        modelo: v.modelo || undefined,
        anio: v.anio,
        serieChasis: v.serieChasis || undefined,
        serieMotor: v.serieMotor || undefined,
        propietarioVehiculoId: v.propietarioVehiculoId,
        propietario: this.propietarioNameById(v.propietarioVehiculoId) || undefined,
        colorVehiculoId: v.colorVehiculoId,
        paisOrigenId: v.paisOrigenId,
        tipoCombustibleId: v.tipoCombustibleId,
        estadoUnidadId: v.estadoUnidadId,
        transmisionId: v.transmisionId,
        numeroEjeId: v.numeroEjeId,
        configuracionEjeId: v.configuracionEjeId,
        estadoActivo: v.estadoActivo,
        cilindraje: v.cilindraje || undefined,
        pasajeros: v.pasajeros,
        tonelaje: v.tonelaje || undefined,
        capacidad: v.capacidad || undefined,
        potencia: v.potencia || undefined,
        kmInicio: v.kmInicio,
        largo: v.largo || undefined,
        ancho: v.ancho || undefined,
        alto: v.alto || undefined,
        proyectoAsignado: v.proyectoAsignado || undefined,
        medidaNeumaticos: v.medidaNeumaticos || undefined,
        marcaNeumatico: v.marcaNeumatico || undefined,
        kmReencauche: v.kmReencauche || undefined,
        numeroRepuestos: v.numeroRepuestos,
        observaciones: v.observaciones || undefined,
        especificaciones: this.buildEspecificacionesJson(v),
        businessRuc: this.businessRuc
      };
      const payload = vehicleData as CreateVehicleRequest & {
        fotoPrincipal?: string;
        fotoLateral?: string;
        fotoInterior?: string;
      };
      if (this.fotoPrincipalPreview && this.fotoPrincipalPreview.startsWith('data:')) {
        payload.fotoPrincipal = this.fotoPrincipalPreview;
      }
      if (this.fotoLateralPreview && this.fotoLateralPreview.startsWith('data:')) {
        payload.fotoLateral = this.fotoLateralPreview;
      }
      if (this.fotoInteriorPreview && this.fotoInteriorPreview.startsWith('data:')) {
        payload.fotoInterior = this.fotoInteriorPreview;
      }

      const req$ =
        this.editingVehicleId != null
          ? this.fleetService.updateVehicle(this.businessRuc, this.editingVehicleId, payload)
          : this.fleetService.createVehicle(this.businessRuc, payload);

      req$.subscribe({
        next: () => {
          this.loading = false;
          this.router.navigate(['/usuario', this.businessRuc, 'mantenimiento']);
        },
        error: err => {
          console.error(err);
          const msg = err?.error?.message || err?.message || '';
          this.error = msg
            ? String(msg)
            : this.editingVehicleId != null
              ? 'Error al actualizar la ficha.'
              : 'Error al crear el vehículo. Revise los datos o la configuración de la empresa.';
          this.loading = false;
        }
      });
    } else {
      this.error = 'Por favor, complete todos los campos requeridos.';
      this.markFormGroupTouched(this.vehicleForm);
    }
  }

  onCancel(): void {
    this.router.navigate(['/usuario', this.businessRuc, 'mantenimiento']);
  }

  private markFormGroupTouched(formGroup: FormGroup): void {
    Object.keys(formGroup.controls).forEach(key => {
      formGroup.get(key)?.markAsTouched();
    });
  }

  isFieldInvalid(fieldName: string): boolean {
    const field = this.vehicleForm.get(fieldName);
    return !!(field && field.invalid && field.touched);
  }
}
