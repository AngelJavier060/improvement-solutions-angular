import { Vehicle } from '../../../../../models/vehicle.model';
import { FichaTipoProfile, resolveFichaProfile } from '../nueva-ficha/ficha-tipo-profile.util';

export interface FichaField {
  label: string;
  value: string;
}

export interface FichaSection {
  title: string;
  fields: FichaField[];
}

export interface FichaCheckItem {
  label: string;
  on: boolean;
}

const VALUE_LABELS: Record<string, string> = {
  horometro: 'Horómetro (horas)',
  horometro_km: 'Horómetro + kilometraje',
  km_horometro: 'Kilometraje + horómetro de bomba',
  km: 'Solo kilometraje',
  odometro_cubo: 'Kilometraje (odómetro de cubo)',
  gps: 'Kilometraje (GPS)',
  articulada_camion: 'Articulada (brazo hidráulico) sobre camión',
  telescopica_camion: 'Telescópica sobre camión',
  todo_terreno: 'Grúa todo terreno (RT / AT)',
  orugas: 'Orugas',
  puente: 'Puente grúa / Pórtico',
  neumaticos_camion: 'Neumáticos (camión)',
  neumaticos_todo_terreno: 'Neumáticos (todo terreno)',
  rieles: 'Rieles / Fija',
  neumaticos: 'Neumáticos',
  triple_garra: 'Triple garra',
  simple_garra: 'Simple garra',
  caucho: 'Caucho',
  si: 'Sí',
  no: 'No',
  si_eje1: 'Sí · Eje 1',
  plana: 'Plana',
  cama_baja: 'Cama baja (Lowboy)',
  extensible: 'Extensible',
  cuello_ganso: 'Cuello de ganso',
  madera_acero: 'Madera dura sobre estructura de acero',
  lamina_alfajor: 'Lámina antideslizante (alfajor)',
  acero_liso: 'Acero estructural',
  neumatica: 'Neumática',
  mecanica: 'Mecánica (ballestas)',
  aire_abs: 'Aire, con ABS',
  aire: 'Aire estándar',
  mecanicas_2v: 'Mecánicas, 2 velocidades',
  hidraulicas: 'Hidráulicas',
  removibles: 'Removibles',
  fijos: 'Fijos',
  no_tiene: 'No tiene',
  manuales: 'Manuales',
  diesel: 'Diésel',
  electrico: 'Eléctrico (batería)',
  glp: 'GLP / gas',
  dual: 'Dual GLP / gasolina',
  maciza: 'Maciza / sólida',
  poliuretano: 'Poliuretano',
  bandaje: 'Bandaje',
  '6_doble': '6 (delantera doble)',
  '4_sencilla': '4 (sencilla)',
  '3_triciclo': '3 (triciclo)',
  triplex: 'Tríplex',
  duplex: 'Dúplex',
  simple: 'Simple',
  cuadruple: 'Cuádruple',
  no_aplica: 'No aplica',
  lateral: 'Extracción lateral',
  superior: 'Extracción superior',
  remolque: 'Remolque / semirremolque (enganche)',
  camion: 'Camión vacuum (unidad tractora)',
  no_aplica_remolque: 'No aplica (remolque)',
  '2_traseros': '2 traseros (camión 6x4)',
  acero_carbono: 'Acero al carbono',
  acero_inox: 'Acero inoxidable',
  hidraulico: 'Hidráulico (wet kit)',
  motor_auxiliar: 'Motor auxiliar diésel',
  pto: 'Toma de fuerza (PTO)',
  epoxico: 'Epóxico',
  fenolico: 'Fenólico',
  sin_recubrimiento: 'Sin recubrimiento'
};

export function dash(value: unknown): string {
  if (value == null) return '—';
  const text = String(value).trim();
  return text === '' ? '—' : text;
}

export function prettyValue(value: unknown): string {
  if (value == null) return '—';
  if (typeof value === 'boolean') return value ? 'Sí' : 'No';
  const raw = String(value).trim();
  if (!raw) return '—';
  return VALUE_LABELS[raw] || raw;
}

export function parseEspecificaciones(raw: string | undefined): Record<string, unknown> {
  if (!raw?.trim()) return {};
  try {
    const data = JSON.parse(raw);
    return data && typeof data === 'object' ? (data as Record<string, unknown>) : {};
  } catch {
    return {};
  }
}

export function resolveVehicleProfile(vehicle: Vehicle): FichaTipoProfile {
  const specs = parseEspecificaciones(vehicle.especificaciones);
  const fromJson = String(specs['profile'] || '');
  if (
    fromJson === 'grua' ||
    fromJson === 'excavadora' ||
    fromJson === 'maquinaria' ||
    fromJson === 'montacargas' ||
    fromJson === 'vacuum' ||
    fromJson === 'plataforma'
  ) {
    return fromJson;
  }
  return resolveFichaProfile(vehicle.tipoVehiculo, vehicle.clase);
}

export function profileTitle(profile: FichaTipoProfile): string {
  switch (profile) {
    case 'grua':
      return 'Grúa';
    case 'excavadora':
      return 'Excavadora';
    case 'maquinaria':
      return 'Maquinaria';
    case 'montacargas':
      return 'Montacargas';
    case 'vacuum':
      return 'Vacuum';
    case 'plataforma':
      return 'Plataforma';
    default:
      return 'Vehículo';
  }
}

export function interiorPhotoLabel(profile: FichaTipoProfile): string {
  if (profile === 'grua') return 'Cabina / mandos';
  if (profile === 'montacargas') return 'Puesto de operador';
  return 'Interior / cabina';
}

function field(label: string, value: unknown): FichaField {
  return { label, value: prettyValue(value) };
}

function spec(specs: Record<string, unknown>, key: string): unknown {
  return specs[key];
}

function checksFromMap(
  map: Record<string, boolean> | undefined,
  labels: Array<[string, string]>
): FichaCheckItem[] {
  if (!map) return [];
  return labels.map(([key, label]) => ({ label, on: !!map[key] }));
}

export function buildFichaSections(vehicle: Vehicle, profile: FichaTipoProfile): FichaSection[] {
  const specs = parseEspecificaciones(vehicle.especificaciones);
  const sections: FichaSection[] = [];

  const identificacion: FichaField[] = [
    field('Código de equipo', vehicle.codigoEquipo),
    field(profile === 'vehiculo' || profile === 'vacuum' || profile === 'plataforma' ? 'Placa' : 'N° de matrícula', vehicle.placa),
    field('Tipo', vehicle.tipoVehiculo),
    field('Clase', vehicle.clase),
    field('Marca', vehicle.marca),
    field('Modelo', vehicle.modelo),
    field('Año', vehicle.anio),
    field(profile === 'vehiculo' ? 'Serie chasis' : 'N° serie fabricante (PIN)', vehicle.serieChasis),
    field('Serie motor', vehicle.serieMotor),
    field('Color', profile === 'grua' ? spec(specs, 'gruaColorTexto') || vehicle.color : vehicle.color),
    field('País de origen', vehicle.paisOrigen),
    field('Propietario', vehicle.propietario),
    field('Estado de la unidad', vehicle.estadoUnidad),
    field('Estado del activo', statusLabel(vehicle.estadoActivo)),
    field('Proyecto asignado', vehicle.proyectoAsignado)
  ];

  if (profile === 'vacuum') {
    identificacion.splice(3, 0, field('Modalidad', spec(specs, 'vacModalidadUnidad')));
  }
  if (profile === 'grua') {
    identificacion.splice(4, 0, field('Medición de uso', spec(specs, 'gruaMedicionUso')));
  }
  if (profile === 'excavadora' || profile === 'maquinaria') {
    identificacion.splice(4, 0, field('Medición de uso', spec(specs, 'maqMedicionUso')));
  }
  if (profile === 'plataforma') {
    identificacion.splice(4, 0, field('Medición de uso', spec(specs, 'platMedicionUso')));
  }
  if (profile === 'montacargas') {
    identificacion.splice(4, 0, field('Tipo de energía', spec(specs, 'mcTipoEnergia')));
    identificacion.splice(5, 0, field('Medición de uso', spec(specs, 'mcMedicionUso')));
  }
  if (profile === 'vacuum') {
    identificacion.push(field('Medición de uso', spec(specs, 'vacMedicionUso')));
    identificacion.push(field('King pin', spec(specs, 'vacKingPin')));
  }

  sections.push({ title: '1. Identificación', fields: identificacion });

  const tecnicos: FichaField[] = [
    field('Peso / tonelaje', vehicle.tonelaje),
    field('Capacidad', vehicle.capacidad),
    field('Potencia', vehicle.potencia),
    field('Cilindraje', vehicle.cilindraje),
    field('Combustible', vehicle.tipoCombustible),
    field('Transmisión', vehicle.transmision),
    field('Km inicio', vehicle.kmInicio),
    field('Largo', vehicle.largo),
    field('Ancho', vehicle.ancho),
    field('Alto', vehicle.alto)
  ];

  if (profile === 'grua') {
    tecnicos.push(field('Horómetro inicial (H)', spec(specs, 'gruaHorometroInicial')));
    tecnicos.push(field('Mantenimiento cada (H)', spec(specs, 'gruaMantenimientoHoras')));
  }
  if (profile === 'excavadora' || profile === 'maquinaria') {
    tecnicos.push(field('Horómetro inicial (H)', spec(specs, 'maqHorometroInicial')));
    tecnicos.push(field('Mantenimiento cada (H)', spec(specs, 'maqMantenimientoHoras')));
  }
  if (profile === 'montacargas') {
    tecnicos.push(field('Horómetro inicial (H)', spec(specs, 'mcHorometroInicial')));
    tecnicos.push(field('Mantenimiento cada (H)', spec(specs, 'mcMantenimientoHoras')));
  }
  if (profile === 'plataforma') {
    tecnicos.push(field('Peso bruto (T)', spec(specs, 'platPesoBruto')));
  }
  if (profile === 'vacuum') {
    tecnicos.push(field('Peso bruto (T)', spec(specs, 'vacPesoBruto')));
    tecnicos.push(field('Horómetro bomba (H)', spec(specs, 'vacHorometroBomba')));
  }

  sections.push({ title: '2. Datos técnicos', fields: tecnicos });

  if (profile === 'vehiculo' || profile === 'plataforma' || profile === 'vacuum') {
    const ejes: FichaField[] = [
      field('Número de ejes', vehicle.numeroEjesLabel || vehicle.numeroEjes || spec(specs, profile === 'vacuum' ? 'vacNumeroEjes' : 'platNumeroEjes')),
      field('Configuración de ejes', vehicle.configuracionEjes),
      field('Medida de neumáticos', vehicle.medidaNeumaticos),
      field('Marca de neumático', vehicle.marcaNeumatico),
      field('Km reencauche', vehicle.kmReencauche),
      field('N° de repuestos', vehicle.numeroRepuestos)
    ];
    if (profile === 'plataforma') {
      ejes.push(field('Eje levantable', spec(specs, 'platEjeLevantable')));
    }
    if (profile === 'vacuum') {
      ejes.push(field('Ejes motrices', spec(specs, 'vacEjesMotrices')));
      ejes.push(field('Eje levantable', spec(specs, 'vacEjeLevantable')));
      ejes.push(field('Suspensión', spec(specs, 'vacSuspension')));
      ejes.push(field('Frenos', spec(specs, 'vacFrenos')));
      ejes.push(field('Patas de apoyo', spec(specs, 'vacPatasApoyo')));
    }
    sections.push({ title: '3. Ejes y neumáticos', fields: ejes });
  }

  if (profile === 'excavadora' || profile === 'maquinaria') {
    const rodaje = String(spec(specs, 'maqTrenRodaje') || 'orugas');
    const tren: FichaField[] = [field('Tren de rodaje', rodaje === 'neumaticos' ? 'Neumáticos' : 'Orugas')];
    if (rodaje === 'neumaticos') {
      tren.push(field('Medida de neumáticos', vehicle.medidaNeumaticos));
      tren.push(field('Marca de neumático', vehicle.marcaNeumatico));
    } else {
      tren.push(field('Tipo de zapata', spec(specs, 'maqTipoZapata')));
      tren.push(field('Ancho zapata (mm)', spec(specs, 'maqAnchoZapataMm')));
      tren.push(field('Zapatas por lado', spec(specs, 'maqZapatasPorLado')));
      tren.push(field('Longitud de oruga (m)', spec(specs, 'maqLongitudOruga')));
      tren.push(field('Horas por cambio de rodaje', spec(specs, 'maqHorasCambioRodaje')));
    }
    sections.push({ title: '3. Tren de rodaje', fields: tren });
  }

  if (profile === 'montacargas') {
    sections.push({
      title: '3. Llantas',
      fields: [
        field('Tipo de llanta', spec(specs, 'mcTipoLlanta')),
        field('Medida delantera', spec(specs, 'mcMedidaDelantera')),
        field('Medida trasera', spec(specs, 'mcMedidaTrasera')),
        field('Marca', vehicle.marcaNeumatico),
        field('Llantas montadas', spec(specs, 'mcLlantasMontadas')),
        field('N° de repuestos', vehicle.numeroRepuestos)
      ]
    });
  }

  if (profile === 'grua') {
    sections.push({
      title: '4. Especificaciones de grúa',
      fields: [
        field('Tipo de grúa', spec(specs, 'gruaTipo')),
        field('Capacidad máx. izaje (T)', vehicle.capacidad),
        field('N° secciones de pluma', spec(specs, 'gruaSeccionesPluma')),
        field('Pluma mínima (m)', spec(specs, 'gruaPlumaMin')),
        field('Pluma máxima (m)', spec(specs, 'gruaPlumaMax')),
        field('Jib / plumín (m)', spec(specs, 'gruaJibPlumin')),
        field('Radio máx. trabajo (m)', spec(specs, 'gruaRadioMaxTrabajo')),
        field('Altura máx. izaje (m)', spec(specs, 'gruaAlturaMaxIzaje')),
        field('Contrapeso (T)', spec(specs, 'gruaContrapeso')),
        field('Estabilizadores', spec(specs, 'gruaEstabilizadores')),
        field('Apertura máx. (m)', spec(specs, 'gruaAperturaEstabilizadores')),
        field('Rodaje', spec(specs, 'gruaRodaje'))
      ]
    });
  }

  if (profile === 'excavadora') {
    sections.push({
      title: '4. Especificaciones de excavación',
      fields: [
        field('Profundidad máx. excavación', spec(specs, 'excProfMaxExcavacion')),
        field('Alcance máximo', spec(specs, 'excAlcanceMax')),
        field('Altura máx. descarga', spec(specs, 'excAlturaMaxDescarga'))
      ]
    });
  }

  if (profile === 'plataforma') {
    sections.push({
      title: '4. Especificaciones de plataforma',
      fields: [
        field('Tipo de plataforma', spec(specs, 'platTipoPlataforma')),
        field('Tipo de piso', spec(specs, 'platTipoPiso')),
        field('Suspensión', spec(specs, 'platSuspension')),
        field('Frenos', spec(specs, 'platFrenos')),
        field('King pin', spec(specs, 'platKingPin')),
        field('Patas de apoyo', spec(specs, 'platPatasApoyo')),
        field('Twistlocks', spec(specs, 'platTwistlocks')),
        field('Puntos de amarre', spec(specs, 'platPuntosAmarre')),
        field('Malacates', spec(specs, 'platMalacates')),
        field('Estacas', spec(specs, 'platEstacas')),
        field('Rampas', spec(specs, 'platRampas')),
        field('Caja de herramientas', spec(specs, 'platCajaHerramientas'))
      ]
    });
  }

  if (profile === 'montacargas') {
    sections.push({
      title: '4. Especificaciones de montacargas',
      fields: [
        field('Capacidad nominal (kg)', spec(specs, 'mcCapacidadNominalKg')),
        field('Centro de carga (mm)', spec(specs, 'mcCentroCargaMm')),
        field('Altura máx. elevación', spec(specs, 'mcAlturaMaxElevacion')),
        field('Tipo de mástil', spec(specs, 'mcTipoMastil')),
        field('Largo de uñas (mm)', spec(specs, 'mcLargoUnasMm')),
        field('Desplazador lateral', spec(specs, 'mcDesplazadorLateral')),
        field('Voltaje batería', spec(specs, 'mcVoltajeBateria')),
        field('Cambio de batería', spec(specs, 'mcCambioBateria'))
      ]
    });
  }

  if (profile === 'vacuum') {
    sections.push({
      title: '4. Tanque y bomba vacuum',
      fields: [
        field('N° compartimentos', spec(specs, 'vacNumeroCompartimentos')),
        field('Capacidad tanque', spec(specs, 'vacCapacidadTanqueBbl')),
        field('Material del tanque', spec(specs, 'vacMaterialTanque')),
        field('Espesor de pared (mm)', spec(specs, 'vacEspesorParedMm')),
        field('Fluidos autorizados', spec(specs, 'vacFluidosAutorizados')),
        field('Presión / vacío máx.', spec(specs, 'vacPresionVacioMax')),
        field('Marca / modelo bomba', spec(specs, 'vacMarcaModeloBomba')),
        field('Caudal bomba (CFM)', spec(specs, 'vacCaudalBombaCfm')),
        field('Accionamiento bomba', spec(specs, 'vacAccionamientoBomba')),
        field('Mangueras', spec(specs, 'vacMangueras')),
        field('Válvula de descarga', spec(specs, 'vacValvulaDescarga')),
        field('Tapa de inspección', spec(specs, 'vacTapaInspeccion')),
        field('Recubrimiento interno', spec(specs, 'vacRecubrimientoInterno'))
      ]
    });
  }

  return sections;
}

export function buildFichaChecks(vehicle: Vehicle, profile: FichaTipoProfile): { title: string; items: FichaCheckItem[] } | null {
  const specs = parseEspecificaciones(vehicle.especificaciones);
  const seguridad = specs['seguridad'] as Record<string, boolean> | undefined;
  const accesorios = specs['accesorios'] as Record<string, boolean> | undefined;

  if (profile === 'grua') {
    return {
      title: 'Dispositivos de seguridad',
      items: checksFromMap(seguridad, [
        ['lmi', 'Limitador de momento (LMI)'],
        ['anguloRadio', 'Indicador de ángulo / radio'],
        ['anemometro', 'Anemómetro'],
        ['antiTwoBlock', 'Anti two-block'],
        ['alarmaRetroceso', 'Alarma de retroceso'],
        ['pestilloGancho', 'Pestillo de gancho'],
        ['paroEmergencia', 'Paro de emergencia'],
        ['extintor', 'Extintor']
      ])
    };
  }
  if (profile === 'excavadora' || profile === 'maquinaria') {
    return {
      title: 'Accesorios',
      items: checksFromMap(accesorios, [
        ['martillo', 'Martillo hidráulico'],
        ['cucharonZanja', 'Cucharón de zanja'],
        ['acopleRapido', 'Acople rápido'],
        ['ripper', 'Ripper'],
        ['pinza', 'Pinza']
      ])
    };
  }
  if (profile === 'plataforma') {
    return {
      title: 'Dispositivos de seguridad',
      items: checksFromMap(seguridad, [
        ['guardachoques', 'Guardachoques'],
        ['cintaReflectiva', 'Cinta reflectiva'],
        ['luces', 'Luces'],
        ['loderas', 'Loderas'],
        ['cadenas', 'Cadenas'],
        ['conos', 'Conos'],
        ['banderolas', 'Banderolas'],
        ['extintor', 'Extintor']
      ])
    };
  }
  if (profile === 'montacargas') {
    return {
      title: 'Dispositivos de seguridad',
      items: checksFromMap(seguridad, [
        ['alarmaRetroceso', 'Alarma de retroceso'],
        ['luzRetroceso', 'Luz de retroceso'],
        ['luzAzul', 'Luz azul'],
        ['cinturon', 'Cinturón'],
        ['fops', 'FOPS'],
        ['extintor', 'Extintor'],
        ['placaCapacidad', 'Placa de capacidad'],
        ['bocina', 'Bocina']
      ])
    };
  }
  if (profile === 'vacuum') {
    return {
      title: 'Dispositivos de seguridad',
      items: checksFromMap(seguridad, [
        ['alivioPresion', 'Alivio de presión'],
        ['alivioVacio', 'Alivio de vacío'],
        ['rebosePrimario', 'Rebose primario'],
        ['reboseSecundario', 'Rebose secundario'],
        ['vacuometro', 'Vacuómetro'],
        ['arrestallamas', 'Arrestallamas'],
        ['puestaTierra', 'Puesta a tierra'],
        ['romboNfpa', 'Rombo NFPA'],
        ['kitAntiderrames', 'Kit antiderrames'],
        ['guardachoques', 'Guardachoques'],
        ['cintaReflectiva', 'Cinta reflectiva'],
        ['pasarelaBaranda', 'Pasarela / baranda']
      ])
    };
  }
  return null;
}

export function statusLabel(status: string | undefined): string {
  switch (status) {
    case 'ACTIVO':
      return 'Operativo';
    case 'EN_TALLER':
      return 'Mantenimiento';
    case 'DADO_DE_BAJA':
      return 'Dado de baja';
    default:
      return dash(status);
  }
}

export function resolveLogoUrl(logoPath: string | undefined | null): string {
  const path = String(logoPath || '').trim();
  if (!path) return '';
  if (path.startsWith('data:') || path.startsWith('http://') || path.startsWith('https://') || path.startsWith('/api/')) {
    return path;
  }
  const fileOnly = path.split('/').pop() || path;
  if (path.includes('logos/') || !path.includes('/')) {
    return `/api/files/logos/${fileOnly}`;
  }
  return `/api/files/${path.replace(/^\/+/, '')}`;
}

export interface FichaKpi {
  label: string;
  value: string;
  mono?: boolean;
}

export interface FichaLegendItem {
  label: string;
  variant: 'steer' | 'drive' | 'track';
}

export interface FichaChassisSection {
  title: string;
  kpis: FichaKpi[];
  diagramTitle: string;
  diagramSubtitle: string;
  legend: FichaLegendItem[];
  svg: string;
}

export interface FichaDocRow {
  label: string;
  statusLabel: string;
  statusClass: 'ok' | 'warn' | 'danger' | 'muted';
  dateLabel: string;
}

export interface FichaExecutiveView {
  heroTitle: string;
  heroSubtitle: string;
  docNumber: string;
  updatedLabel: string;
  identSectionTitle: string;
  identification: FichaField[];
  chassis: FichaChassisSection | null;
  technical: FichaField[];
  detailTitle: string;
  detailFields: FichaField[];
}

export function statusBadgeLabel(status: string | undefined): string {
  switch (status) {
    case 'ACTIVO':
      return 'ACTIVO';
    case 'EN_TALLER':
      return 'EN TALLER';
    case 'DADO_DE_BAJA':
      return 'BAJA';
    default:
      return dash(status).toUpperCase();
  }
}

export function buildFichaDocNumber(vehicle: Vehicle): string {
  const year = new Date().getFullYear();
  const code = (vehicle.codigoEquipo || 'EQ').replace(/\s+/g, '');
  const idPart = vehicle.id != null ? String(vehicle.id).padStart(4, '0') : '0000';
  return `FT-${year}-${idPart}`;
}

export function formatFichaUpdatedAt(vehicle: Vehicle): string {
  const raw = vehicle.updatedAt || vehicle.createdAt;
  if (!raw) {
    return new Date().toLocaleDateString('es-EC');
  }
  const d = new Date(raw);
  if (isNaN(d.getTime())) return new Date().toLocaleDateString('es-EC');
  return d.toLocaleDateString('es-EC');
}

function usageMetricLabel(profile: FichaTipoProfile, specs: Record<string, unknown>): string {
  if (profile === 'grua') return prettyValue(spec(specs, 'gruaMedicionUso'));
  if (profile === 'excavadora' || profile === 'maquinaria') return prettyValue(spec(specs, 'maqMedicionUso'));
  if (profile === 'montacargas') return prettyValue(spec(specs, 'mcMedicionUso'));
  if (profile === 'plataforma') return prettyValue(spec(specs, 'platMedicionUso'));
  if (profile === 'vacuum') return prettyValue(spec(specs, 'vacMedicionUso'));
  return 'Kilometraje';
}

function usageMetricValue(vehicle: Vehicle, profile: FichaTipoProfile, specs: Record<string, unknown>): string {
  const km = vehicle.kmInicio;
  if (profile === 'grua') {
    const h = spec(specs, 'gruaHorometroInicial');
    return h != null && String(h).trim() !== '' ? `${prettyValue(h)} H` : dash(km);
  }
  if (profile === 'excavadora' || profile === 'maquinaria' || profile === 'montacargas') {
    const key =
      profile === 'montacargas'
        ? 'mcHorometroInicial'
        : 'maqHorometroInicial';
    const h = spec(specs, key);
    return h != null && String(h).trim() !== '' ? `${prettyValue(h)} H` : dash(km);
  }
  if (profile === 'vacuum') {
    const hb = spec(specs, 'vacHorometroBomba');
    if (hb != null && String(hb).trim() !== '') return `${prettyValue(hb)} H bomba`;
  }
  if (km == null) return '—';
  return `${Number(km).toLocaleString('es-EC')} km`;
}

function placaLabel(profile: FichaTipoProfile): string {
  if (profile === 'vehiculo' || profile === 'vacuum' || profile === 'plataforma') return 'PLACA';
  return 'MATRÍCULA';
}

function identSectionTitle(profile: FichaTipoProfile): string {
  if (profile === 'vehiculo') return '1. Datos de identificación del vehículo';
  if (profile === 'grua') return '1. Datos de identificación de la grúa';
  return '1. Datos de identificación del activo';
}

export function buildHeroKpis(vehicle: Vehicle, profile: FichaTipoProfile): FichaKpi[] {
  const specs = parseEspecificaciones(vehicle.especificaciones);
  const usageLabel = usageMetricLabel(profile, specs);
  const usageShort =
    usageLabel.toLowerCase().includes('hora') || usageLabel.toLowerCase().includes('horó')
      ? 'HORÓMETRO'
      : usageLabel.toLowerCase().includes('km')
        ? 'ODÓMETRO'
        : 'MEDICIÓN';

  const fourth =
    profile === 'montacargas' || profile === 'grua'
      ? { label: 'CAPACIDAD', value: prettyValue(vehicle.capacidad) }
      : { label: 'POTENCIA', value: prettyValue(vehicle.potencia) };

  return [
    { label: 'CÓDIGO', value: dash(vehicle.codigoEquipo), mono: true },
    { label: placaLabel(profile), value: dash(vehicle.placa), mono: true },
    { label: usageShort, value: usageMetricValue(vehicle, profile, specs) },
    fourth
  ];
}

export function buildHeroTitle(vehicle: Vehicle): string {
  const marca = dash(vehicle.marca);
  const modelo = vehicle.modelo ? String(vehicle.modelo).trim() : '';
  const clase = vehicle.clase ? String(vehicle.clase).trim() : '';
  const left = modelo ? `${marca} ${modelo}`.trim() : marca;
  return clase && clase !== '—' ? `${left} — ${clase}` : left;
}

export function buildHeroSubtitle(vehicle: Vehicle): string {
  const tipo = dash(vehicle.tipoVehiculo);
  const codigo = dash(vehicle.codigoEquipo);
  const proyecto = dash(vehicle.proyectoAsignado);
  return `Tipo: ${tipo.toUpperCase()} · Código: ${codigo} · Proyecto: ${proyecto}`;
}

function serieChasisLabel(profile: FichaTipoProfile): string {
  return profile === 'vehiculo' || profile === 'vacuum' || profile === 'plataforma'
    ? 'SERIE CHASIS'
    : 'N° SERIE (PIN)';
}

export function buildExecutiveIdentification(vehicle: Vehicle, profile: FichaTipoProfile): FichaField[] {
  const specs = parseEspecificaciones(vehicle.especificaciones);
  const color =
    profile === 'grua' ? spec(specs, 'gruaColorTexto') || vehicle.color : vehicle.color;
  const rows: FichaField[] = [
    field('TIPO', vehicle.tipoVehiculo),
    field('CLASE', vehicle.clase),
    field('CÓDIGO EQUIPO', vehicle.codigoEquipo),
    field(placaLabel(profile), vehicle.placa),
    field('MARCA', vehicle.marca),
    field('MODELO', vehicle.modelo),
    field('AÑO', vehicle.anio),
    field('COLOR', color),
    field(serieChasisLabel(profile), vehicle.serieChasis),
    field('SERIE MOTOR', vehicle.serieMotor),
    field('PROPIETARIO', vehicle.propietario),
    field('PAÍS DE ORIGEN', vehicle.paisOrigen),
    field(
      profile === 'montacargas' ? 'TIPO DE ENERGÍA' : 'TIPO DE COMBUSTIBLE',
      profile === 'montacargas' ? spec(specs, 'mcTipoEnergia') : vehicle.tipoCombustible
    ),
    field('ESTADO DE LA UNIDAD', vehicle.estadoUnidad),
    field('TRANSMISIÓN', vehicle.transmision),
    field('MEDICIÓN DE USO', usageMetricLabel(profile, specs))
  ];
  if (profile === 'vacuum') {
    rows.splice(3, 0, field('MODALIDAD', spec(specs, 'vacModalidadUnidad')));
  }
  return rows;
}

export function buildExecutiveTechnical(vehicle: Vehicle, profile: FichaTipoProfile): FichaField[] {
  const specs = parseEspecificaciones(vehicle.especificaciones);
  const rows: FichaField[] = [
    field('CILINDRAJE', vehicle.cilindraje),
    field('PASAJEROS', vehicle.pasajeros),
    field('TONELAJE (PBV)', vehicle.tonelaje),
    field(
      profile === 'grua' || profile === 'montacargas' ? 'CAPACIDAD NOMINAL' : 'CAPACIDAD DE ARRASTRE / NOMINAL',
      vehicle.capacidad
    ),
    field('POTENCIA', vehicle.potencia),
    field(
      profile === 'grua' || profile === 'excavadora' || profile === 'maquinaria' || profile === 'montacargas'
        ? 'HORÓMETRO INICIO'
        : 'KM INICIO',
      profile === 'grua'
        ? spec(specs, 'gruaHorometroInicial') ?? vehicle.kmInicio
        : profile === 'montacargas'
          ? spec(specs, 'mcHorometroInicial') ?? vehicle.kmInicio
          : profile === 'excavadora' || profile === 'maquinaria'
            ? spec(specs, 'maqHorometroInicial') ?? vehicle.kmInicio
            : vehicle.kmInicio
    ),
    field('LARGO', vehicle.largo),
    field('ANCHO', vehicle.ancho),
    field('ALTO', vehicle.alto),
    field('PROYECTO ASIGNADO', vehicle.proyectoAsignado)
  ];

  if (profile === 'vehiculo') {
    rows.push(field('QUINTA RUEDA', spec(specs, 'quintaRueda')));
    rows.push(field('FRENO DE MOTOR', spec(specs, 'frenoMotor')));
  }
  if (profile === 'plataforma') {
    rows.push(field('PESO BRUTO (T)', spec(specs, 'platPesoBruto')));
    rows.push(field('KING PIN', spec(specs, 'platKingPin')));
  }
  if (profile === 'vacuum') {
    rows.push(field('PESO BRUTO (T)', spec(specs, 'vacPesoBruto')));
    rows.push(field('KING PIN', spec(specs, 'vacKingPin')));
  }
  if (profile === 'grua') {
    rows.push(field('MANTENIMIENTO CADA (H)', spec(specs, 'gruaMantenimientoHoras')));
    rows.push(field('RODAJE', spec(specs, 'gruaRodaje')));
  }
  return rows;
}

type WheelLayout = '4x2' | '6x2' | '6x4' | '8x4' | 'tracks' | 'forklift' | 'none';

function resolveWheelLayout(vehicle: Vehicle, profile: FichaTipoProfile, specs: Record<string, unknown>): WheelLayout {
  if (profile === 'excavadora' || profile === 'maquinaria') {
    const rodaje = String(spec(specs, 'maqTrenRodaje') || 'orugas').toLowerCase();
    return rodaje.includes('neumatic') ? '6x4' : 'tracks';
  }
  if (profile === 'montacargas') return 'forklift';
  if (profile === 'grua') {
    const r = String(spec(specs, 'gruaRodaje') || '').toLowerCase();
    if (r.includes('oruga')) return 'tracks';
    if (r.includes('puente') || r.includes('riel')) return 'none';
    return '6x4';
  }
  if (profile === 'vehiculo' || profile === 'vacuum' || profile === 'plataforma') {
    const cfg = String(vehicle.configuracionEjes || '').toLowerCase();
    if (cfg.includes('8x4')) return '8x4';
    if (cfg.includes('6x2')) return '6x2';
    if (cfg.includes('4x2')) return '4x2';
    if (cfg.includes('6x4')) return '6x4';
    const n = vehicle.numeroEjes ?? vehicle.numeroEjesLabel;
    if (String(n) === '2' || n === 2) return '4x2';
    return '6x4';
  }
  return 'none';
}

function wheelSvg(layout: WheelLayout): { svg: string; legend: FichaLegendItem[]; title: string; subtitle: string } {
  const spine = `<rect x="108" y="10" width="44" height="100" rx="4" fill="#DEE2F5" stroke="#C2C6D8" stroke-width="1.5"/>`;
  if (layout === 'tracks') {
    return {
      title: 'Tren de oruga',
      subtitle: 'Esquema de rodaje bajo el equipo',
      legend: [
        { label: 'Oruga izquierda', variant: 'track' },
        { label: 'Oruga derecha', variant: 'track' }
      ],
      svg: `<svg width="260" height="120" viewBox="0 0 260 120" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Esquema de orugas">
        ${spine}
        <rect x="24" y="22" width="28" height="76" rx="6" fill="#727687"/>
        <rect x="208" y="22" width="28" height="76" rx="6" fill="#727687"/>
        <rect x="24" y="30" width="28" height="8" rx="2" fill="#0050CB"/>
        <rect x="24" y="46" width="28" height="8" rx="2" fill="#0050CB"/>
        <rect x="24" y="62" width="28" height="8" rx="2" fill="#0050CB"/>
        <rect x="24" y="78" width="28" height="8" rx="2" fill="#0050CB"/>
        <rect x="208" y="30" width="28" height="8" rx="2" fill="#0050CB"/>
        <rect x="208" y="46" width="28" height="8" rx="2" fill="#0050CB"/>
        <rect x="208" y="62" width="28" height="8" rx="2" fill="#0050CB"/>
        <rect x="208" y="78" width="28" height="8" rx="2" fill="#0050CB"/>
      </svg>`
    };
  }
  if (layout === 'forklift') {
    return {
      title: 'Distribución de llantas',
      subtitle: 'Montacargas · esquema simplificado',
      legend: [
        { label: 'Delanteras', variant: 'steer' },
        { label: 'Traseras motrices', variant: 'drive' }
      ],
      svg: `<svg width="260" height="120" viewBox="0 0 260 120" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Esquema montacargas">
        ${spine.replace('height="100"', 'height="80"').replace('y="10"', 'y="20"')}
        <line x1="70" y1="34" x2="190" y2="34" stroke="#424656" stroke-width="2.5"/>
        <rect x="58" y="24" width="12" height="20" rx="2" fill="#727687"/>
        <rect x="190" y="24" width="12" height="20" rx="2" fill="#727687"/>
        <line x1="70" y1="88" x2="190" y2="88" stroke="#191B24" stroke-width="2.5"/>
        <rect x="58" y="78" width="12" height="20" rx="2" fill="#0050CB"/>
        <rect x="190" y="78" width="12" height="20" rx="2" fill="#0050CB"/>
      </svg>`
    };
  }
  if (layout === '4x2') {
    return {
      title: 'Configuración 4x2',
      subtitle: 'Esquema de ejes direccionales y motrices',
      legend: [
        { label: 'Eje 1 · Direccional', variant: 'steer' },
        { label: 'Eje 2 · Motriz', variant: 'drive' }
      ],
      svg: `<svg width="260" height="120" viewBox="0 0 260 120" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Esquema 4x2">
        ${spine}
        <line x1="56" y1="40" x2="204" y2="40" stroke="#424656" stroke-width="2.5"/>
        <rect x="44" y="30" width="12" height="20" rx="2" fill="#727687"/>
        <rect x="204" y="30" width="12" height="20" rx="2" fill="#727687"/>
        <line x1="56" y1="88" x2="204" y2="88" stroke="#191B24" stroke-width="2.5"/>
        <rect x="44" y="78" width="12" height="20" rx="2" fill="#0050CB"/>
        <rect x="204" y="78" width="12" height="20" rx="2" fill="#0050CB"/>
      </svg>`
    };
  }
  if (layout === '6x2') {
    return {
      title: 'Configuración 6x2',
      subtitle: 'Esquema de ejes direccionales y motriz',
      legend: [
        { label: 'Eje 1 · Direccional', variant: 'steer' },
        { label: 'Eje 3 · Motriz', variant: 'drive' }
      ],
      svg: `<svg width="260" height="120" viewBox="0 0 260 120" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Esquema 6x2">
        ${spine}
        <line x1="56" y1="32" x2="204" y2="32" stroke="#424656" stroke-width="2.5"/>
        <rect x="44" y="22" width="12" height="20" rx="2" fill="#727687"/>
        <rect x="204" y="22" width="12" height="20" rx="2" fill="#727687"/>
        <line x1="56" y1="56" x2="204" y2="56" stroke="#C2C6D8" stroke-width="2"/>
        <line x1="56" y1="98" x2="204" y2="98" stroke="#191B24" stroke-width="2.5"/>
        <rect x="30" y="88" width="12" height="20" rx="2" fill="#0050CB"/>
        <rect x="44" y="88" width="12" height="20" rx="2" fill="#0050CB"/>
        <rect x="204" y="88" width="12" height="20" rx="2" fill="#0050CB"/>
        <rect x="218" y="88" width="12" height="20" rx="2" fill="#0050CB"/>
      </svg>`
    };
  }
  if (layout === '8x4') {
    return {
      title: 'Configuración 8x4',
      subtitle: 'Esquema de ejes direccionales y motrices',
      legend: [
        { label: 'Ejes 1-2 · Direccionales', variant: 'steer' },
        { label: 'Ejes 3-4 · Motrices', variant: 'drive' }
      ],
      svg: `<svg width="260" height="120" viewBox="0 0 260 120" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Esquema 8x4">
        ${spine}
        <line x1="56" y1="28" x2="204" y2="28" stroke="#424656" stroke-width="2"/>
        <line x1="56" y1="44" x2="204" y2="44" stroke="#424656" stroke-width="2"/>
        <rect x="44" y="18" width="12" height="16" rx="2" fill="#727687"/>
        <rect x="204" y="18" width="12" height="16" rx="2" fill="#727687"/>
        <line x1="56" y1="78" x2="204" y2="78" stroke="#191B24" stroke-width="2.5"/>
        <line x1="56" y1="98" x2="204" y2="98" stroke="#191B24" stroke-width="2.5"/>
        <rect x="30" y="68" width="12" height="16" rx="2" fill="#0050CB"/>
        <rect x="44" y="68" width="12" height="16" rx="2" fill="#0050CB"/>
        <rect x="204" y="68" width="12" height="16" rx="2" fill="#0050CB"/>
        <rect x="218" y="68" width="12" height="16" rx="2" fill="#0050CB"/>
      </svg>`
    };
  }
  return {
    title: 'Configuración 6x4 · 10 llantas',
    subtitle: 'Esquema de ejes direccionales y motrices',
    legend: [
      { label: 'Eje 1 · Direccional (2 llantas)', variant: 'steer' },
      { label: 'Eje 2 · Motriz (4 llantas)', variant: 'drive' },
      { label: 'Eje 3 · Motriz (4 llantas)', variant: 'drive' }
    ],
    svg: `<svg width="260" height="120" viewBox="0 0 260 120" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Esquema 6x4">
      ${spine}
      <line x1="56" y1="26" x2="204" y2="26" stroke="#424656" stroke-width="2.5"/>
      <rect x="44" y="16" width="12" height="20" rx="2" fill="#727687"/>
      <rect x="204" y="16" width="12" height="20" rx="2" fill="#727687"/>
      <line x1="56" y1="72" x2="204" y2="72" stroke="#191B24" stroke-width="2.5"/>
      <rect x="30" y="62" width="12" height="20" rx="2" fill="#0050CB"/>
      <rect x="44" y="62" width="12" height="20" rx="2" fill="#0050CB"/>
      <rect x="204" y="62" width="12" height="20" rx="2" fill="#0050CB"/>
      <rect x="218" y="62" width="12" height="20" rx="2" fill="#0050CB"/>
      <line x1="56" y1="98" x2="204" y2="98" stroke="#191B24" stroke-width="2.5"/>
      <rect x="30" y="88" width="12" height="20" rx="2" fill="#0050CB"/>
      <rect x="44" y="88" width="12" height="20" rx="2" fill="#0050CB"/>
      <rect x="204" y="88" width="12" height="20" rx="2" fill="#0050CB"/>
      <rect x="218" y="88" width="12" height="20" rx="2" fill="#0050CB"/>
    </svg>`
  };
}

function chassisSectionTitle(profile: FichaTipoProfile): string {
  if (profile === 'excavadora' || profile === 'maquinaria') return 'Tren de rodaje';
  if (profile === 'montacargas') return 'Llantas';
  if (profile === 'grua') return 'Rodaje y estabilización';
  return 'Propiedad / Ejes y neumáticos';
}

export function buildExecutiveChassis(vehicle: Vehicle, profile: FichaTipoProfile): FichaChassisSection | null {
  const specs = parseEspecificaciones(vehicle.especificaciones);
  const layout = resolveWheelLayout(vehicle, profile, specs);
  if (layout === 'none') return null;

  const kpis: FichaKpi[] = [];
  if (profile === 'excavadora' || profile === 'maquinaria') {
    const rodaje = prettyValue(spec(specs, 'maqTrenRodaje'));
    kpis.push({ label: 'TREN DE RODAJE', value: rodaje });
    if (String(spec(specs, 'maqTrenRodaje') || 'orugas').includes('neumatic')) {
      kpis.push({ label: 'MEDIDA NEUMÁTICOS', value: prettyValue(vehicle.medidaNeumaticos) });
    } else {
      kpis.push({ label: 'ANCHO ZAPATA (MM)', value: prettyValue(spec(specs, 'maqAnchoZapataMm')) });
      kpis.push({ label: 'ZAPATAS POR LADO', value: prettyValue(spec(specs, 'maqZapatasPorLado')) });
    }
    kpis.push({ label: 'LONG. ORUGA (M)', value: prettyValue(spec(specs, 'maqLongitudOruga')) });
  } else if (profile === 'montacargas') {
    kpis.push({ label: 'TIPO LLANTA', value: prettyValue(spec(specs, 'mcTipoLlanta')) });
    kpis.push({ label: 'MEDIDA DELANTERA', value: prettyValue(spec(specs, 'mcMedidaDelantera')) });
    kpis.push({ label: 'MEDIDA TRASERA', value: prettyValue(spec(specs, 'mcMedidaTrasera')) });
    kpis.push({ label: 'LLANTAS MONTADAS', value: prettyValue(spec(specs, 'mcLlantasMontadas')) });
  } else if (profile === 'grua') {
    kpis.push({ label: 'RODAJE', value: prettyValue(spec(specs, 'gruaRodaje')) });
    kpis.push({ label: 'ESTABILIZADORES', value: prettyValue(spec(specs, 'gruaEstabilizadores')) });
    kpis.push({ label: 'APERTURA MÁX. (M)', value: prettyValue(spec(specs, 'gruaAperturaEstabilizadores')) });
    kpis.push({ label: 'CONTRAPESO (T)', value: prettyValue(spec(specs, 'gruaContrapeso')) });
  } else {
    kpis.push({
      label: 'NÚMERO DE EJES',
      value: prettyValue(vehicle.numeroEjesLabel || vehicle.numeroEjes)
    });
    kpis.push({ label: 'CONFIGURACIÓN', value: prettyValue(vehicle.configuracionEjes) });
    kpis.push({ label: 'N° REPUESTOS', value: prettyValue(vehicle.numeroRepuestos) });
    kpis.push({ label: 'MEDIDA NEUMÁTICOS', value: prettyValue(vehicle.medidaNeumaticos) });
  }

  const diagram = wheelSvg(layout);
  return {
    title: chassisSectionTitle(profile),
    kpis,
    diagramTitle: diagram.title,
    diagramSubtitle: diagram.subtitle,
    legend: diagram.legend,
    svg: diagram.svg
  };
}

export function buildExecutiveDetailPanel(
  vehicle: Vehicle,
  profile: FichaTipoProfile
): { title: string; fields: FichaField[] } {
  const specs = parseEspecificaciones(vehicle.especificaciones);
  const sections = buildFichaSections(vehicle, profile);
  const specSection = sections.find(s => /4\.|Especificaciones|Tanque/.test(s.title));
  if (specSection) {
    return { title: specSection.title.replace(/^\d+\.\s*/, ''), fields: specSection.fields };
  }
  if (profile === 'montacargas') {
    return {
      title: 'Llantas (detalle)',
      fields: [
        field('TIPO DE LLANTA', spec(specs, 'mcTipoLlanta')),
        field('MEDIDA DELANTERA', spec(specs, 'mcMedidaDelantera')),
        field('MEDIDA TRASERA', spec(specs, 'mcMedidaTrasera')),
        field('MARCA', vehicle.marcaNeumatico),
        field('N° DE REPUESTOS', vehicle.numeroRepuestos)
      ]
    };
  }
  return {
    title: 'Neumáticos (detalle)',
    fields: [
      field('MEDIDA DE NEUMÁTICOS', vehicle.medidaNeumaticos),
      field('MARCA NEUMÁTICO', vehicle.marcaNeumatico),
      field('KM POR REENCAUCHE', vehicle.kmReencauche),
      field('N° DE REPUESTOS', vehicle.numeroRepuestos)
    ]
  };
}

export function buildExecutiveView(vehicle: Vehicle, profile: FichaTipoProfile): FichaExecutiveView {
  const detail = buildExecutiveDetailPanel(vehicle, profile);
  return {
    heroTitle: buildHeroTitle(vehicle),
    heroSubtitle: buildHeroSubtitle(vehicle),
    docNumber: buildFichaDocNumber(vehicle),
    updatedLabel: formatFichaUpdatedAt(vehicle),
    identSectionTitle: identSectionTitle(profile),
    identification: buildExecutiveIdentification(vehicle, profile),
    chassis: buildExecutiveChassis(vehicle, profile),
    technical: buildExecutiveTechnical(vehicle, profile),
    detailTitle: `3. ${detail.title}`,
    detailFields: detail.fields
  };
}

export function complianceStatusUi(status: string): { label: string; className: FichaDocRow['statusClass'] } {
  switch (status) {
    case 'VIGENTE':
    case 'NO_CADUCA':
      return { label: 'Vigente', className: 'ok' };
    case 'PROXIMO':
      return { label: 'Próximo', className: 'warn' };
    case 'VENCIDO':
      return { label: 'Vencido', className: 'danger' };
    default:
      return { label: 'Sin vigencia', className: 'muted' };
  }
}
