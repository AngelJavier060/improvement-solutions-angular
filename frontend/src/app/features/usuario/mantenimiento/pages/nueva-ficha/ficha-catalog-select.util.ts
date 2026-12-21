import { MaintenanceCatalogItem } from '../../../../../models/vehicle.model';

/** Comparación estable para &lt;select [ngValue]&gt; (evita que quede en “Seleccionar…”). */
export function compareCatalogId(a: number | string | null | undefined, b: number | string | null | undefined): boolean {
  if (a == null && b == null) return true;
  if (a == null || b == null) return false;
  return Number(a) === Number(b);
}

export function coerceCatalogId(raw: unknown): number | null {
  if (raw == null || raw === '') return null;
  const n = Number(raw);
  return Number.isFinite(n) ? n : null;
}

export function resolveCatalogIdByName(
  items: MaintenanceCatalogItem[] | undefined,
  idRaw: unknown,
  nameRaw: unknown
): number | null {
  const coerced = coerceCatalogId(idRaw);
  const list = items || [];
  if (coerced != null && list.some(x => Number(x.id) === coerced)) {
    return coerced;
  }
  const name = String(nameRaw || '')
    .trim()
    .toLowerCase()
    .normalize('NFD')
    .replace(/\p{M}/gu, '');
  if (!name) return coerced;
  const found = list.find(
    x =>
      (x.name || '')
        .trim()
        .toLowerCase()
        .normalize('NFD')
        .replace(/\p{M}/gu, '') === name
  );
  return found?.id != null ? Number(found.id) : coerced;
}

export function ensureCatalogItem(
  items: MaintenanceCatalogItem[] | undefined,
  id: number | null,
  name?: string | null
): MaintenanceCatalogItem[] {
  const list = items ? [...items] : [];
  if (id == null) return list;
  if (list.some(x => Number(x.id) === id)) return list;
  list.push({ id, name: (name || '').trim() || `Registro #${id}` });
  return list;
}