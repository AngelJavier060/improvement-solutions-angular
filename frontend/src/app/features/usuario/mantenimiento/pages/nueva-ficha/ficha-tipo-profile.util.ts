export type FichaTipoProfile =
  | 'vehiculo'
  | 'grua'
  | 'excavadora'
  | 'maquinaria'
  | 'montacargas'
  | 'vacuum'
  | 'plataforma';

function normalizeTipoName(name: string | null | undefined): string {
  return (name || '')
    .trim()
    .toLowerCase()
    .normalize('NFD')
    .replace(/\p{M}/gu, '');
}

/**
 * Perfil de ficha según el nombre del tipo en catálogo (Tipo vehículo / Maquinaria).
 * Tipos nuevos sin coincidencia usan el formulario de vehículo (cabezal, camión, etc.).
 */
export function resolveFichaProfileFromTipoName(name: string | null | undefined): FichaTipoProfile {
  const n = normalizeTipoName(name);

  if (/gr[uú]a/.test(n) || n.includes('grua')) {
    return 'grua';
  }

  if (
    n.includes('excavadora') ||
    n.includes('retroexcavadora') ||
    n.includes('retro excavadora')
  ) {
    return 'excavadora';
  }

  const vacuumKeywords = [
    'vacuum',
    'vacum',
    'vacio',
    'vacío',
    'vacio-tanque',
    'tanque vacuum',
    'vac-con',
    'vaccon',
    'super sucker',
    'sucker',
    'succion',
    'succión',
    'hidrovac'
  ];
  if (vacuumKeywords.some(k => n.includes(k))) {
    return 'vacuum';
  }

  const plataformaKeywords = [
    'plataforma',
    'semirremolque',
    'semi remolque',
    'remolque plataforma',
    'lowboy',
    'cama baja',
    'camabaja',
    'flatbed',
    'trailer plataforma',
    'volqueta remolque'
  ];
  if (plataformaKeywords.some(k => n.includes(k))) {
    return 'plataforma';
  }

  if (
    n.includes('montacargas') ||
    n.includes('montacarga') ||
    n.includes('monta cargas') ||
    n.includes('monta carga') ||
    n.includes('forklift')
  ) {
    return 'montacargas';
  }

  const maquinariaKeywords = [
    'maquinaria',
    'cargadora',
    'bulldozer',
    'bulldocer',
    'compactador',
    'manipulador',
    'minicargador',
    'pala',
    'tractor',
    'rodillo',
    'motoconformadora',
    'equipo pesado',
    'equipo de construccion',
    'equipo de construcción'
  ];
  if (maquinariaKeywords.some(k => n.includes(k))) {
    return 'maquinaria';
  }

  return 'vehiculo';
}

const PROFILE_PRIORITY: FichaTipoProfile[] = [
  'grua',
  'excavadora',
  'montacargas',
  'vacuum',
  'plataforma',
  'maquinaria',
  'vehiculo'
];

/**
 * Perfil según tipo y/o clase del catálogo. La clase define el formulario cuando el tipo es genérico
 * (ej. tipo Maquinaria + clase Montacargas → formulario montacargas).
 */
export function resolveFichaProfile(
  tipoName: string | null | undefined,
  claseName?: string | null | undefined
): FichaTipoProfile {
  const fromTipo = resolveFichaProfileFromTipoName(tipoName);
  const fromClase = resolveFichaProfileFromTipoName(claseName);
  for (const profile of PROFILE_PRIORITY) {
    if (fromTipo === profile || fromClase === profile) {
      return profile;
    }
  }
  return 'vehiculo';
}

export function isMaquinariaProfile(profile: FichaTipoProfile): boolean {
  return profile === 'excavadora' || profile === 'maquinaria';
}

export function isPlataformaProfile(profile: FichaTipoProfile): boolean {
  return profile === 'plataforma';
}

export function isMontacargasProfile(profile: FichaTipoProfile): boolean {
  return profile === 'montacargas';
}

export function isVacuumProfile(profile: FichaTipoProfile): boolean {
  return profile === 'vacuum';
}