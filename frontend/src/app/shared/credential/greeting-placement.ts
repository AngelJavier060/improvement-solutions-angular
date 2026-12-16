import { CredentialBox } from './credential-placement';

export type GreetingKind = 'birthday' | 'anniversary';

export function defaultGreetingBoxes(kind: GreetingKind): CredentialBox[] {
  if (kind === 'anniversary') {
    return [
      box('photo', 'Foto', 6, 16, 24, 46, { shape: 'rounded', kind: 'photo' }),
      box('years', 'Años', 12, 50, 13, 18.4, {
        fontSize: 16, bold: true, color: '#ffffff', align: 'center',
        backgroundColor: '#1d4ed8', framed: true, borderColor: '#f59e0b', frame: 'pill', sample: 'Años'
      }),
      box('titleLine', 'Reconocimiento', 42, 6, 28, 4, {
        fontSize: 11, bold: true, color: '#c2410c', align: 'left', sample: 'RECONOCIMIENTO'
      }),
      box('logo', 'Logo', 78, 4, 16, 8, { kind: 'logo' }),
      box('title', 'Años de servicio', 42, 12, 50, 10, {
        fontSize: 34, bold: true, color: '#1d4ed8', align: 'left', sample: 'Años de servicio'
      }),
      box('extra3', 'Introducción', 42, 24, 50, 5, {
        fontSize: 13, color: '#334155', align: 'left', sample: 'Se otorga el presente reconocimiento a'
      }),
      box('name', 'Nombre', 42, 30, 50, 7, { fontSize: 20, bold: true, color: '#0f172a', align: 'left' }),
      box('role', 'Cargo', 42, 38, 28, 4, { fontSize: 12, bold: true, color: '#ea580c', align: 'left', sample: 'Cargo' }),
      box('message', 'Mensaje', 42, 44, 50, 16, {
        fontSize: 13, color: '#334155', align: 'left',
        sample: 'Por cumplir [años] de trabajo en [Nombre de la empresa]. Agradecemos tu compromiso, esfuerzo y dedicación.'
      }),
      box('company', 'Empresa', 42, 62, 40, 5, { fontSize: 13, bold: true, color: '#1d4ed8', align: 'left' }),
      box('extra1', 'Gerente', 42, 74, 22, 10, {
        fontSize: 12, color: '#0f172a', align: 'center', sample: '[Nombre del representante]\nGerente General'
      }),
      box('extra2', 'Talento Humano', 68, 74, 24, 10, {
        fontSize: 12, color: '#0f172a', align: 'center', sample: '[Nombre de talento humano]\nTalento Humano'
      }),
      box('date', 'Ciudad y fecha', 42, 88, 50, 5, {
        fontSize: 12, color: '#64748b', align: 'center', sample: '[Ciudad], [día] de [mes] de [año]'
      })
    ];
  }
  return [
    box('logo', 'Logo', 4, 4, 14, 8, { kind: 'logo' }),
    box('title', '¡Feliz', 4, 13, 40, 8, {
      fontSize: 40, bold: false, color: '#f59e0b', align: 'left',
      fontFamily: '"Great Vibes", cursive', sample: '¡Feliz'
    }),
    box('titleLine', 'Cumpleaños', 4, 21, 44, 10, {
      fontSize: 36, bold: true, color: '#1d4ed8', align: 'left',
      fontFamily: '"Poppins", sans-serif', sample: 'Cumpleaños!'
    }),
    box('name', 'Nombre', 4, 34, 42, 7, { fontSize: 18, bold: true, color: '#0f172a', align: 'left' }),
    box('role', 'Cargo', 4, 42, 42, 5, { fontSize: 12, bold: true, color: '#ea580c', align: 'left', sample: 'Cargo' }),
    box('message', 'Mensaje', 4, 50, 42, 20, {
      fontSize: 13, color: '#334155', align: 'left',
      sample: 'En este día especial te deseamos un año lleno de salud, éxitos y alegrías. Gracias por ser parte de nuestro equipo.'
    }),
    box('company', 'Empresa', 4, 76, 40, 12, { fontSize: 14, bold: true, color: '#1d4ed8', align: 'left' }),
    box('photo', 'Foto', 66, 16, 18, 25.5, { shape: 'circle', kind: 'photo' }),
    box('date', 'Fecha', 58, 46, 32, 12, {
      fontSize: 16, bold: true, color: '#ffffff', align: 'center',
      backgroundColor: '#f59e0b', frame: 'pill', sample: '15 de diciembre\n32 años'
    })
  ];
}

const EXTRA_KEYS: CredentialBox['key'][] = ['extra1', 'extra2', 'extra3', 'extra4'];

export function greetingPalette(kind: GreetingKind): CredentialBox[] {
  const extras = EXTRA_KEYS.map((key, index) => box(key, 'Texto ' + (index + 1), 6, 56 + index * 7, 36, 7, {
    align: 'left', fontSize: 18, color: '#0f172a', sample: 'Texto'
  }));
  return [...defaultGreetingBoxes(kind), ...extras];
}

export function parseGreetingBoxes(kind: GreetingKind, raw: string | null | undefined): CredentialBox[] {
  const defaults = defaultGreetingBoxes(kind);
  if (!raw) return defaults;
  try {
    const parsed = JSON.parse(raw);
    const list = Array.isArray(parsed) ? parsed : [];
    if (!list.length) return defaults;
    const palette = greetingPalette(kind);
    const seen = new Set<string>();
    const boxes = list.reduce((acc: CredentialBox[], item: any) => {
      const base = palette.find(entry => entry.key === item?.key);
      if (!base || seen.has(base.key)) return acc;
      seen.add(base.key);
      acc.push(applyBox(base, item));
      return acc;
    }, []);
    return boxes.length ? boxes : defaults;
  } catch {
    return defaults;
  }
}

function applyBox(base: CredentialBox, found: any): CredentialBox {
  return {
    ...base,
    x: clamp(found.x, base.x, 0, 96),
    y: clamp(found.y, base.y, 0, 96),
    w: clamp(found.w, base.w, 4, 100),
    h: clamp(found.h, base.h, 3, 100),
    fontSize: clamp(found.fontSize, base.fontSize, 8, 72),
    color: hex(found.color, base.color),
    bold: typeof found.bold === 'boolean' ? found.bold : base.bold,
    align: found.align === 'left' || found.align === 'right' || found.align === 'center' ? found.align : base.align,
    shape: found.shape === 'circle' || found.shape === 'square' || found.shape === 'rounded' ? found.shape : base.shape,
    rotate: Number.isFinite(Number(found.rotate)) ? ((Number(found.rotate) % 360) + 360) % 360 : base.rotate,
    fontFamily: typeof found.fontFamily === 'string' && found.fontFamily ? found.fontFamily : base.fontFamily,
    framed: typeof found.framed === 'boolean' ? found.framed : base.framed,
    borderColor: hex(found.borderColor, base.borderColor),
    backgroundColor: found.backgroundColor === 'transparent' ? 'transparent' : hex(found.backgroundColor, base.backgroundColor),
    frame: found.frame === 'square' || found.frame === 'pill' || found.frame === 'rounded' ? found.frame : base.frame,
    sample: typeof found.sample === 'string' ? found.sample.slice(0, 500) : base.sample
  };
}

function box(
  key: CredentialBox['key'],
  label: string,
  x: number,
  y: number,
  w: number,
  h: number,
  extra: Partial<CredentialBox> = {}
): CredentialBox {
  return {
    key,
    label,
    kind: extra.kind || 'text',
    x, y, w, h,
    fontSize: 14,
    color: '#0f172a',
    bold: false,
    align: 'center',
    shape: 'rounded',
    rotate: 0,
    fontFamily: '"Montserrat", sans-serif',
    framed: false,
    borderColor: '#1d4ed8',
    backgroundColor: 'transparent',
    frame: 'rounded',
    sample: '',
    ...extra
  };
}

function clamp(value: unknown, fallback: number, min: number, max: number): number {
  const n = Number(value);
  if (!Number.isFinite(n)) return fallback;
  return Math.min(max, Math.max(min, n));
}

function hex(value: unknown, fallback: string): string {
  return typeof value === 'string' && /^#[0-9a-fA-F]{6}$/.test(value) ? value : fallback;
}
