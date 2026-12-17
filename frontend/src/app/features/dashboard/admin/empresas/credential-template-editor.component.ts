import { Component, ElementRef, EventEmitter, Input, OnChanges, OnDestroy, Output, SimpleChanges, ViewChild } from '@angular/core';
import { CREDENTIAL_FONTS, CredentialBox, defaultCredentialBoxes, parseCredentialBoxes } from '../../../../shared/credential/credential-placement';
import { GreetingKind, defaultGreetingBoxes, greetingPalette, parseGreetingBoxes } from '../../../../shared/credential/greeting-placement';

@Component({
  selector: 'app-credential-template-editor',
  templateUrl: './credential-template-editor.component.html',
  styleUrls: ['./credential-template-editor.component.scss']
})
export class CredentialTemplateEditorComponent implements OnDestroy, OnChanges {
  @Input() imageUrl = '';
  @Input() companyName = '';
  @Input() logoUrl = '';
  @Input() website = '';
  @Input() profile: 'credential' | GreetingKind = 'credential';
  private placementRaw = '';
  @Input() set placement(value: string | null) {
    this.placementRaw = value || '';
    this.loadFields();
  }
  @Output() saved = new EventEmitter<string>();
  @Output() closed = new EventEmitter<void>();
  @Output() previewRequested = new EventEmitter<string>();
  @ViewChild('sheet') sheet?: ElementRef<HTMLElement>;

  fonts = CREDENTIAL_FONTS;
  fields: CredentialBox[] = defaultCredentialBoxes();
  selected: CredentialBox | null = this.fields[0];
  saving = false;
  previewOpen = false;

  private drag: { field: CredentialBox; mode: 'move' | 'resize'; ox: number; oy: number; startX: number; startY: number; startW: number; startH: number } | null = null;
  private readonly onMove = (event: MouseEvent) => this.move(event);
  private readonly onUp = () => this.stop();

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['profile'] && !changes['profile'].firstChange) this.loadFields();
  }

  ngOnDestroy(): void {
    this.stop();
  }

  private loadFields(): void {
    this.fields = this.profile === 'credential'
      ? parseCredentialBoxes(this.placementRaw)
      : parseGreetingBoxes(this.profile, this.placementRaw);
    const still = this.fields.find(item => item.key === this.selected?.key);
    this.selected = still || this.fields[0] || null;
  }

  missingBoxes(): CredentialBox[] {
    if (this.profile === 'credential') return [];
    const present = new Set(this.fields.map(item => item.key));
    return greetingPalette(this.profile).filter(item => !present.has(item.key) && !String(item.key).startsWith('extra'));
  }

  addBox(key: CredentialBox['key']): void {
    if (this.profile === 'credential' || this.fields.some(item => item.key === key)) return;
    const base = greetingPalette(this.profile).find(item => item.key === key);
    if (!base) return;
    const copy = { ...base };
    this.fields = [...this.fields, copy];
    this.selected = copy;
  }

  addExtraText(): void {
    if (this.profile === 'credential') return;
    const next = greetingPalette(this.profile).find(item => String(item.key).startsWith('extra') && !this.fields.some(field => field.key === item.key));
    if (!next) return;
    this.addBox(next.key);
  }

  removeSelected(): void {
    if (this.profile === 'credential' || !this.selected || this.selected.kind !== 'text') return;
    const key = this.selected.key;
    this.fields = this.fields.filter(item => item.key !== key);
    this.selected = this.fields[0] || null;
  }

  select(field: CredentialBox): void {
    this.selected = field;
  }

  startMove(field: CredentialBox, event: MouseEvent): void {
    event.preventDefault();
    this.selected = field;
    this.drag = {
      field, mode: 'move',
      ox: this.percentX(event) - field.x,
      oy: this.percentY(event) - field.y,
      startX: field.x, startY: field.y, startW: field.w, startH: field.h
    };
    document.addEventListener('mousemove', this.onMove);
    document.addEventListener('mouseup', this.onUp);
  }

  startResize(field: CredentialBox, event: MouseEvent): void {
    event.preventDefault();
    event.stopPropagation();
    this.selected = field;
    this.drag = {
      field, mode: 'resize',
      ox: 0, oy: 0,
      startX: field.x, startY: field.y, startW: field.w, startH: field.h
    };
    document.addEventListener('mousemove', this.onMove);
    document.addEventListener('mouseup', this.onUp);
  }

  labelStyle(field: CredentialBox): Record<string, string> {
    const style: Record<string, string> = {
      transform: 'rotate(' + field.rotate + 'deg)',
      color: field.color,
      fontFamily: field.fontFamily
    };
    if (this.profile !== 'credential') {
      style['fontSize'] = field.fontSize + 'px';
      style['fontWeight'] = field.bold ? '700' : '500';
      style['textAlign'] = field.align;
      style['width'] = '100%';
      style['whiteSpace'] = 'pre-wrap';
    }
    return style;
  }

  previewStyle(field: CredentialBox): Record<string, string> {
    const filled = !!field.backgroundColor && field.backgroundColor !== 'transparent';
    const shaped = filled || field.framed;
    const radius = field.key === 'photo'
      ? (field.shape === 'circle' ? '50%' : field.shape === 'square' ? '0' : '18px')
      : (!shaped ? '0' : field.frame === 'pill' ? '999px' : field.frame === 'square' ? '0' : '12px');
    return {
      background: filled ? field.backgroundColor : 'rgba(15,23,42,.28)',
      border: field.framed ? '2px solid ' + (field.borderColor || '#ffffff') : '1.5px dashed rgba(255,255,255,.9)',
      borderRadius: radius,
      overflow: 'hidden'
    };
  }

  setShape(shape: CredentialBox['shape']): void {
    const field = this.selected;
    if (!field) return;
    field.shape = shape;
    if (shape !== 'circle') return;
    const aspect = this.profile === 'credential' ? { w: 340, h: 540 } : { w: 297, h: 210 };
    const side = Math.min(field.w * aspect.w, field.h * aspect.h);
    const w = side / aspect.w;
    const h = side / aspect.h;
    field.x = field.x + (field.w - w) / 2;
    field.y = field.y + (field.h - h) / 2;
    field.w = w;
    field.h = h;
  }

  setFill(on: boolean): void {
    const field = this.selected;
    if (!field) return;
    field.backgroundColor = on ? '#1d4ed8' : 'transparent';
  }

  setRotate(value: number | string): void {
    const field = this.selected;
    if (!field) return;
    const n = Number(value);
    field.rotate = Number.isFinite(n) ? ((n % 360) + 360) % 360 : 0;
  }

  reset(): void {
    this.fields = this.profile === 'credential' ? defaultCredentialBoxes() : defaultGreetingBoxes(this.profile);
    this.selected = this.fields[0];
  }

  save(): void {
    this.saved.emit(JSON.stringify(this.fields));
  }

  requestPreview(): void {
    if (this.profile === 'credential') {
      this.previewOpen = true;
      return;
    }
    this.previewRequested.emit(JSON.stringify(this.fields));
  }

  previewText(field: CredentialBox): string {
    if (field.key === 'excelencia') return 'EXCELENCIA';
    if (field.key === 'name') return 'Nombre del trabajador';
    if (field.key === 'role') return 'Cargo';
    if (field.key === 'idNumber') return 'ID: 0102030405';
    if (field.key === 'company') return (this.companyName || 'EMPRESA').trim();
    if (field.key === 'website') return (this.website || 'www.empresa.com').trim();
    return field.sample || field.label;
  }

  finishedStyle(field: CredentialBox): Record<string, string> {
    const justify = field.align === 'left' ? 'flex-start' : field.align === 'right' ? 'flex-end' : 'center';
    const style: Record<string, string> = {
      left: field.x + '%',
      top: field.y + '%',
      width: field.w + '%',
      height: field.h + '%',
      color: field.color,
      fontSize: field.fontSize + 'px',
      fontWeight: field.bold ? '800' : '600',
      fontFamily: field.fontFamily || '"Montserrat", sans-serif',
      textAlign: field.align,
      justifyContent: justify,
      background: 'transparent',
      border: 'none',
      boxSizing: 'border-box'
    };
    if (field.key === 'photo') {
      const side = Math.min(field.w * 3.4, field.h * 5.4);
      const w = side / 3.4;
      const h = side / 5.4;
      style['width'] = w + '%';
      style['height'] = h + '%';
      style['left'] = (field.x + (field.w - w) / 2) + '%';
      style['top'] = (field.y + (field.h - h) / 2) + '%';
      style['borderRadius'] = field.shape === 'square' ? '0' : field.shape === 'rounded' ? '18px' : '50%';
      style['overflow'] = 'hidden';
      style['background'] = '#e2e8f0';
      style['color'] = '#64748b';
    }
    if (field.kind === 'text') {
      const filled = !!field.backgroundColor && field.backgroundColor !== 'transparent';
      if (filled) style['background'] = field.backgroundColor;
      if (field.framed) style['border'] = '2px solid ' + (field.borderColor || '#ffffff');
      if (filled || field.framed) {
        style['borderRadius'] = field.frame === 'pill' ? '999px' : field.frame === 'square' ? '0' : '12px';
      }
      if (field.key !== 'excelencia') style['overflow'] = 'hidden';
    }
    if (field.key === 'name' || field.key === 'company') {
      style['height'] = 'auto';
      style['minHeight'] = field.h + '%';
      style['whiteSpace'] = 'normal';
    }
    if (field.key === 'qr') {
      style['background'] = 'transparent';
      style['borderRadius'] = '0';
    }
    return style;
  }

  private move(event: MouseEvent): void {
    if (!this.drag) return;
    const field = this.drag.field;
    if (this.drag.mode === 'move') {
      field.x = clamp(this.percentX(event) - this.drag.ox, 0, 100 - field.w);
      field.y = clamp(this.percentY(event) - this.drag.oy, 0, 100 - field.h);
      return;
    }
    field.w = clamp(this.percentX(event) - field.x, 6, 100 - field.x);
    field.h = clamp(this.percentY(event) - field.y, 4, 100 - field.y);
  }

  private stop(): void {
    this.drag = null;
    document.removeEventListener('mousemove', this.onMove);
    document.removeEventListener('mouseup', this.onUp);
  }

  private percentX(event: MouseEvent): number {
    const rect = this.sheet?.nativeElement.getBoundingClientRect();
    if (!rect || !rect.width) return 0;
    return ((event.clientX - rect.left) / rect.width) * 100;
  }

  private percentY(event: MouseEvent): number {
    const rect = this.sheet?.nativeElement.getBoundingClientRect();
    if (!rect || !rect.height) return 0;
    return ((event.clientY - rect.top) / rect.height) * 100;
  }
}

function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}
