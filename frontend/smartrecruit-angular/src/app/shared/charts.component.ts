import { Component, Input } from '@angular/core';

/** Graphiques SVG / CSS sans dépendance externe : légers, accessibles (role img + libellé) et aux couleurs de la charte. */

export interface Point { label: string; value: number; }

function shortDate(iso: string): string {
  const p = iso.split('-');
  return p.length === 3 ? `${p[2]}/${p[1]}` : iso;
}

// ------------------------------------------------------------------------------------------ courbe
@Component({
  selector: 'app-line-chart',
  standalone: true,
  template: `
    <figure class="lc" role="img" [attr.aria-label]="ariaLabel">
      <svg viewBox="0 0 640 220" preserveAspectRatio="none" width="100%" [style.height.px]="height">
        <defs>
          <linearGradient [attr.id]="gid" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" [attr.stop-color]="color" stop-opacity=".28" />
            <stop offset="100%" [attr.stop-color]="color" stop-opacity="0" />
          </linearGradient>
        </defs>
        @for (t of ticks; track t.y) {
          <line x1="36" [attr.x2]="620" [attr.y1]="t.y" [attr.y2]="t.y" stroke="#e8eeee" stroke-width="1" />
          <text x="30" [attr.y]="t.y + 4" text-anchor="end" class="axis">{{ t.v }}</text>
        }
        @if (area) { <path [attr.d]="area" [attr.fill]="'url(#' + gid + ')'" /> }
        @if (line) { <path [attr.d]="line" fill="none" [attr.stroke]="color" stroke-width="2.6" stroke-linejoin="round" stroke-linecap="round" vector-effect="non-scaling-stroke" /> }
        @for (d of dots; track d.i) {
          <circle [attr.cx]="d.x" [attr.cy]="d.y" [attr.r]="dots.length <= 40 ? 3.4 : 0" fill="#fff" [attr.stroke]="color" stroke-width="2" />
          <rect [attr.x]="d.x - hit / 2" y="10" [attr.width]="hit" height="180" fill="transparent"><title>{{ d.title }}</title></rect>
        }
        @for (l of xLabels; track l.x) { <text [attr.x]="l.x" y="212" text-anchor="middle" class="axis">{{ l.t }}</text> }
      </svg>
    </figure>`,
  styles: [`
    .lc { margin: 0; }
    svg { display: block; overflow: visible; }
    .axis { font: 500 11px 'DM Sans', sans-serif; fill: #8a9ba4; }
  `]
})
export class LineChartComponent {
  private static n = 0;
  gid = `lc-${LineChartComponent.n++}`;
  @Input() color = '#0c8f91';
  @Input() height = 220;
  @Input() ariaLabel = 'Courbe';
  @Input() set points(v: Point[] | null | undefined) { this.build(v ?? []); }

  line = ''; area = ''; hit = 10;
  ticks: { y: number; v: number }[] = [];
  dots: { i: number; x: number; y: number; title: string }[] = [];
  xLabels: { x: number; t: string }[] = [];

  private build(pts: Point[]): void {
    const left = 40, right = 620, top = 14, bottom = 190;
    const max = Math.max(1, ...pts.map(p => p.value));
    const niceMax = max <= 4 ? 4 : Math.ceil(max / 4) * 4;
    this.ticks = [0, 1, 2, 3, 4].map(k => ({ v: Math.round(niceMax * k / 4), y: bottom - (bottom - top) * k / 4 }));
    const n = pts.length;
    const x = (i: number) => n <= 1 ? (left + right) / 2 : left + (right - left) * i / (n - 1);
    const y = (v: number) => bottom - (bottom - top) * v / niceMax;
    this.dots = pts.map((p, i) => ({ i, x: x(i), y: y(p.value), title: `${shortDate(p.label)} : ${p.value}` }));
    this.hit = n <= 1 ? 40 : (right - left) / (n - 1);
    this.line = this.dots.length ? this.dots.map((d, i) => `${i ? 'L' : 'M'}${d.x.toFixed(1)} ${d.y.toFixed(1)}`).join(' ') : '';
    this.area = this.dots.length ? `${this.line} L${this.dots[n - 1].x.toFixed(1)} ${bottom} L${this.dots[0].x.toFixed(1)} ${bottom} Z` : '';
    const idx = n <= 3 ? pts.map((_, i) => i) : [0, Math.floor((n - 1) / 3), Math.floor(2 * (n - 1) / 3), n - 1];
    this.xLabels = [...new Set(idx)].map(i => ({ x: x(i), t: shortDate(pts[i].label) }));
  }
}

// ------------------------------------------------------------------------------------------ barres horizontales
@Component({
  selector: 'app-bar-list',
  standalone: true,
  template: `
    <div class="bl" role="list">
      @for (it of items; track it.label) {
        <div class="r" role="listitem">
          <span class="l" [title]="label(it)">{{ label(it) }}</span>
          <span class="t"><i [style.width.%]="pct(it.value)" [style.background]="color"></i></span>
          <b class="v">{{ it.value }}{{ unit }}</b>
        </div>
      } @empty {
        <p class="none">Aucune donnée sur la période.</p>
      }
    </div>`,
  styles: [`
    .bl { display: grid; gap: 13px; }
    .r { display: grid; grid-template-columns: minmax(90px, 38%) 1fr 48px; gap: 12px; align-items: center; font-size: 13.5px; color: #4b6270; }
    .l { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .t { height: 8px; background: #edf1f1; border-radius: 8px; overflow: hidden; }
    .t i { display: block; height: 100%; border-radius: 8px; min-width: 3px; transition: width .6s cubic-bezier(.2,.8,.2,1); }
    .v { text-align: right; font: 800 15px 'Manrope', sans-serif; color: #091c2c; }
    .none { margin: 0; color: #69808f; font-size: 13.5px; }
  `]
})
export class BarListComponent {
  @Input() items: Point[] = [];
  @Input() max?: number;
  @Input() unit = '';
  @Input() color = 'linear-gradient(90deg, #15989a, #4ebcb1)';
  @Input() labels: Record<string, string> = {};
  label(it: Point): string { return this.labels[it.label] ?? it.label; }
  pct(v: number): number {
    const m = this.max ?? Math.max(1, ...this.items.map(i => i.value));
    return Math.max(0, Math.min(100, 100 * v / m));
  }
}

// ------------------------------------------------------------------------------------------ colonnes
@Component({
  selector: 'app-column-chart',
  standalone: true,
  template: `
    <figure class="cc" role="img" [attr.aria-label]="ariaLabel">
      <div class="cols">
        @for (b of items; track b.label) {
          <div class="col" [title]="b.label + ' : ' + b.count">
            <b>{{ b.count }}</b>
            <span class="bar"><i [style.height.%]="pct(b.count)"></i></span>
            <small>{{ b.label }}</small>
          </div>
        }
      </div>
    </figure>`,
  styles: [`
    .cc { margin: 0; }
    .cols { display: grid; grid-template-columns: repeat(auto-fit, minmax(48px, 1fr)); gap: 12px; align-items: end; height: 190px; }
    .col { display: grid; grid-template-rows: auto 1fr auto; justify-items: center; gap: 6px; height: 100%; }
    .col b { font: 800 14px 'Manrope', sans-serif; color: #091c2c; }
    .bar { width: 100%; max-width: 54px; display: flex; align-items: flex-end; background: #f1f5f5; border-radius: 10px 10px 4px 4px; overflow: hidden; }
    .bar i { display: block; width: 100%; border-radius: 10px 10px 4px 4px; background: linear-gradient(180deg, #4ebcb1, #0c8f91); min-height: 3px; transition: height .6s cubic-bezier(.2,.8,.2,1); }
    small { color: #69808f; font-size: 11.5px; }
  `]
})
export class ColumnChartComponent {
  @Input() items: { label: string; count: number }[] = [];
  @Input() ariaLabel = 'Histogramme';
  pct(c: number): number { return 100 * c / Math.max(1, ...this.items.map(i => i.count)); }
}

// ------------------------------------------------------------------------------------------ anneau
@Component({
  selector: 'app-donut',
  standalone: true,
  template: `
    <div class="dn" role="img" [attr.aria-label]="ariaLabel + ' : ' + value + ' %'">
      <svg viewBox="0 0 120 120" width="132" height="132">
        <circle cx="60" cy="60" r="48" fill="none" stroke="#e8eeee" stroke-width="12" />
        <circle cx="60" cy="60" r="48" fill="none" [attr.stroke]="color" stroke-width="12" stroke-linecap="round"
                [attr.stroke-dasharray]="dash" transform="rotate(-90 60 60)" />
      </svg>
      <div class="c"><b>{{ value }}<small>%</small></b><span>{{ caption }}</span></div>
    </div>`,
  styles: [`
    .dn { position: relative; width: 132px; height: 132px; flex: none; }
    .c { position: absolute; inset: 0; display: grid; place-content: center; text-align: center; }
    .c b { font: 800 26px/1 'Manrope', sans-serif; color: #091c2c; }
    .c small { font-size: 14px; }
    .c span { font-size: 11px; color: #69808f; margin-top: 4px; }
  `]
})
export class DonutComponent {
  @Input() value = 0;
  @Input() caption = '';
  @Input() color = '#0c8f91';
  @Input() ariaLabel = 'Taux';
  get dash(): string {
    const c = 2 * Math.PI * 48;
    const v = Math.max(0, Math.min(100, this.value));
    return `${(c * v / 100).toFixed(1)} ${c.toFixed(1)}`;
  }
}
