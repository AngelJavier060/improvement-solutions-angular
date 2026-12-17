export interface CredentialBox {
  key: 'photo' | 'logo' | 'name' | 'role' | 'idNumber' | 'company' | 'website' | 'qr' | 'excelencia' | 'title' | 'titleLine' | 'message' | 'years' | 'date' | 'extra1' | 'extra2' | 'extra3' | 'extra4';
  label: string;
  kind: 'photo' | 'logo' | 'text' | 'qr';
  x: number;
  y: number;
  w: number;
  h: number;
  fontSize: number;
  color: string;
  bold: boolean;
  align: 'left' | 'center' | 'right';
  shape: 'circle' | 'square' | 'rounded';
  rotate: number;
  fontFamily: string;
  framed: boolean;
  borderColor: string;
  backgroundColor: string;
  frame: 'square' | 'rounded' | 'pill';
  sample: string;
}

export const CREDENTIAL_FONTS: Array<{ label: string; value: string }> = [
  { label: 'Montserrat', value: '"Montserrat", sans-serif' },
  { label: 'Poppins', value: '"Poppins", sans-serif' },
  { label: 'Oswald', value: '"Oswald", sans-serif' },
  { label: 'Playfair', value: '"Playfair Display", serif' },
  { label: 'Cinzel', value: '"Cinzel", serif' },
  { label: 'Libre Baskerville', value: '"Libre Baskerville", serif' },
  { label: 'Great Vibes', value: '"Great Vibes", cursive' },
  { label: 'Pacifico', value: '"Pacifico", cursive' }
];

export function defaultCredentialBoxes(): CredentialBox[] {
  return [
    box('excelencia', 'Excelencia', 'text', 0, 16, 12, 68, { fontSize: 13, bold: true, color: '#ffffff', rotate: 270, fontFamily: '"Cinzel", serif' }),
    box('logo', 'Logo de la empresa', 'logo', 8, 3, 24, 9),
    box('photo', 'Foto', 'photo', 30, 14, 40, 24, { shape: 'circle' }),
    box('name', 'Nombre', 'text', 8, 40, 84, 10, { fontSize: 16, bold: true, color: '#0f172a' }),
    box('role', 'Cargo', 'text', 22, 51, 56, 5, { fontSize: 11, color: '#475569' }),
    box('idNumber', 'Número ID', 'text', 12, 57, 76, 6, { fontSize: 12, bold: true, color: '#0f172a' }),
    box('company', 'Empresa', 'text', 10, 65, 80, 6, { fontSize: 13, bold: true, color: '#ffffff' }),
    box('website', 'Página web', 'text', 8, 73, 84, 4, { fontSize: 9, color: '#1d4ed8' }),
    box('qr', 'QR', 'qr', 32, 78, 36, 16)
  ];
}

export function parseCredentialBoxes(raw: string | null | undefined): CredentialBox[] {
  const defaults = defaultCredentialBoxes();
  if (!raw) return defaults;
  try {
    const parsed = JSON.parse(raw);
    const list = Array.isArray(parsed) ? parsed : parsed?.fields;
    if (!Array.isArray(list)) return defaults;
    return defaults.map(base => {
      const found = list.find((item: any) => item && item.key === base.key) || {};
      return {
        ...base,
        x: num(found.x, base.x, 0, 96),
        y: num(found.y, base.y, 0, 96),
        w: num(found.w, base.w, 4, 100),
        h: num(found.h, base.h, 3, 100),
        fontSize: num(found.fontSize, base.fontSize, 8, 36),
        color: letterColor(base.key, typeof found.color === 'string' && /^#[0-9a-fA-F]{6}$/.test(found.color) ? found.color : base.color),
        bold: typeof found.bold === 'boolean' ? found.bold : base.bold,
        align: found.align === 'left' || found.align === 'right' || found.align === 'center' ? found.align : base.align,
        shape: found.shape === 'circle' || found.shape === 'square' || found.shape === 'rounded' ? found.shape : base.shape,
        rotate: turn(found.rotate, base.rotate),
        fontFamily: fontName(found.fontFamily, base.fontFamily),
        framed: typeof found.framed === 'boolean' ? found.framed : base.framed,
        borderColor: hex(found.borderColor, base.borderColor),
        backgroundColor: found.backgroundColor === 'transparent' ? 'transparent' : hex(found.backgroundColor, base.backgroundColor),
        frame: found.frame === 'square' || found.frame === 'pill' || found.frame === 'rounded' ? found.frame : base.frame,
        sample: typeof found.sample === 'string' ? String(found.sample).slice(0, 500) : base.sample
      };
    });
  } catch {
    return defaults;
  }
}

function box(
  key: CredentialBox['key'],
  label: string,
  kind: CredentialBox['kind'],
  x: number,
  y: number,
  w: number,
  h: number,
  extra: Partial<CredentialBox> = {}
): CredentialBox {
  return {
    key,
    label,
    kind,
    x, y, w, h,
    fontSize: 12,
    color: '#ffffff',
    bold: false,
    align: 'center',
    shape: 'rounded',
    rotate: 0,
    fontFamily: '"Montserrat", sans-serif',
    framed: false,
    borderColor: '#ffffff',
    backgroundColor: 'transparent',
    frame: 'rounded',
    sample: '',
    ...extra
  };
}

export function boxRadius(field: CredentialBox): string {
  if (field.key === 'photo') {
    return field.shape === 'square' ? '0' : field.shape === 'rounded' ? '18px' : '50%';
  }
  if (field.frame === 'square') return '0';
  if (field.frame === 'pill') return '50%';
  return '12px';
}

function hex(value: unknown, fallback: string): string {
  return typeof value === 'string' && /^#[0-9a-fA-F]{6}$/.test(value) ? value : fallback;
}

function fontName(value: unknown, fallback: string): string {
  return CREDENTIAL_FONTS.some(font => font.value === value) ? String(value) : fallback;
}

function turn(value: unknown, fallback: number): number {
  const n = Number(value);
  if (!Number.isFinite(n)) return fallback;
  return ((n % 360) + 360) % 360;
}

function letterColor(key: CredentialBox['key'], color: string): string {
  const value = color.toLowerCase();
  if ((key === 'name' || key === 'idNumber') && value === '#ffffff') return '#0f172a';
  if (key === 'role' && value === '#fdba74') return '#475569';
  if (key === 'website' && value === '#dbeafe') return '#1d4ed8';
  return color;
}

function num(value: unknown, fallback: number, min: number, max: number): number {
  const n = Number(value);
  if (!Number.isFinite(n)) return fallback;
  return Math.min(max, Math.max(min, n));
}
