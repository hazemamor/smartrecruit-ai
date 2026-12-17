import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { DOCUMENT_CATEGORY_LABEL } from '../../core/labels';
import { HrDocument, RagAnswer } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage, fileSize } from '../../core/util';
import { EmptyStateComponent } from '../../shared/empty-state.component';

@Component({
  selector: 'app-hr-documents',
  standalone: true,
  imports: [FormsModule, DatePipe, MatButtonModule, MatIconModule, MatProgressSpinnerModule, EmptyStateComponent],
  template: `
    <div class="page" style="max-width:980px">
      <header class="page-head">
        <div>
          <span class="eyebrow">BASE DE CONNAISSANCES</span>
          <h1>Documents RH</h1>
          <p>Base de connaissances de l'assistant : politiques, guides d'entretien, procédures et référentiels de compétences.</p>
        </div>
      </header>

      <section class="panel panel-pad">
        <h3 class="sec">Interroger les documents</h3>
        <form class="row ask" (ngSubmit)="ask()">
          <input name="q" [(ngModel)]="question" maxlength="2000" placeholder="Ex. : combien de temps dure un entretien technique ?" aria-label="Question sur les documents RH">
          <button mat-flat-button color="primary" [disabled]="asking() || !question.trim()"><mat-icon>search</mat-icon>Rechercher</button>
        </form>
        @if (asking()) { <div class="loading" style="padding:20px"><mat-spinner diameter="28" /></div> }
        @if (answer(); as a) {
          <div class="answer" [class.nogrounded]="!a.grounded">
            <div class="txt">{{ a.answer }}</div>
            @if (a.sources.length) {
              <div class="srcs"><mat-icon>menu_book</mat-icon>
                @for (s of a.sources; track s.documentId) { <span class="tag" [title]="s.excerpt">{{ s.title }}</span> }
              </div>
            }
          </div>
        }
      </section>

      <section class="panel panel-pad" style="margin-top:20px">
        <h3 class="sec">Ajouter un document</h3>
        <form class="grid" (ngSubmit)="upload()">
          <label>Titre
            <input name="title" [(ngModel)]="title" maxlength="200" required placeholder="Ex. : Guide d'entretien technique 2026">
          </label>
          <label>Catégorie
            <select name="cat" [(ngModel)]="category">
              @for (c of categories; track c) { <option [value]="c">{{ catLabel(c) }}</option> }
            </select>
          </label>
          <label>Visibilité
            <select name="vis" [(ngModel)]="visibility">
              <option value="STAFF">Administrateurs et recruteurs</option>
              @if (auth.role() === 'ADMIN') { <option value="ADMIN">Administrateurs uniquement</option> }
            </select>
          </label>
          <label>Fichier (PDF, TXT ou MD — 5 Mo max)
            <input type="file" accept=".pdf,.txt,.md,application/pdf,text/plain,text/markdown" (change)="pick($event)">
          </label>
          <div class="row" style="grid-column:1/-1">
            <button mat-flat-button color="primary" [disabled]="uploading() || !file || !title.trim()"><mat-icon>upload_file</mat-icon>Indexer le document</button>
            @if (uploading()) { <mat-spinner diameter="22" /><span class="muted">Découpage et calcul des embeddings…</span> }
          </div>
        </form>
        <p class="muted small" style="margin:10px 0 0">Les documents sont contrôlés à l'indexation : un fichier contenant des instructions destinées à une IA est refusé.</p>
      </section>

      <section class="panel" style="margin-top:20px">
        @if (loading()) {
          <div class="loading"><mat-spinner diameter="32" /></div>
        } @else if (docs().length === 0) {
          <app-empty-state icon="library_books" title="Aucun document" text="Ajoutez un premier document pour que l'assistant puisse s'y référer." />
        } @else {
          @for (d of docs(); track d.id) {
            <div class="doc">
              <mat-icon>description</mat-icon>
              <div style="min-width:0">
                <span class="cell-main">{{ d.title }}</span>
                <div class="muted small">{{ catLabel(d.category) }} · {{ d.originalName }} · {{ size(d.sizeBytes) }} · {{ d.chunkCount }} passages · {{ d.uploadedByName }} · {{ d.createdAt | date:'d MMM y' }}</div>
              </div>
              @if (d.visibility === 'ADMIN') { <span class="tag tag--soft">Admins</span> }
              <button mat-icon-button (click)="remove(d)" aria-label="Supprimer le document"><mat-icon>delete_outline</mat-icon></button>
            </div>
          }
        }
      </section>
    </div>`,
  styles: [`
    .sec { font-size: 17px; margin-bottom: 12px; }
    .small { font-size: 13px; }
    .ask input, .grid input:not([type=file]), .grid select { border: 1px solid var(--line); border-radius: 10px; padding: 10px 12px; font: inherit; background: #fff; width: 100%; }
    .ask input { flex: 1; min-width: 240px; }
    .grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
    .grid label { display: grid; gap: 6px; font-weight: 500; font-size: 13.5px; }
    .answer { margin-top: 14px; padding: 14px 16px; border-radius: var(--r-s); background: #eef3f6; }
    .answer.nogrounded { background: #fdf0dc; }
    .txt { white-space: pre-wrap; overflow-wrap: anywhere; }
    .srcs { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; margin-top: 10px; color: var(--muted); }
    .srcs mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .doc { display: flex; align-items: center; gap: 14px; padding: 14px 18px; border-bottom: 1px solid var(--line); }
    .doc:last-child { border-bottom: 0; }
    .doc > div { flex: 1; }
    @media (max-width: 700px) { .grid { grid-template-columns: 1fr; } }
  `]
})
export class HrDocumentsComponent implements OnInit {
  auth = inject(AuthService);
  private api = inject(ApiService);
  private snack = inject(MatSnackBar);

  readonly categories = Object.keys(DOCUMENT_CATEGORY_LABEL);
  docs = signal<HrDocument[]>([]);
  loading = signal(true);
  uploading = signal(false);
  asking = signal(false);
  answer = signal<RagAnswer | null>(null);

  title = '';
  category = 'POLICY';
  visibility = 'STAFF';
  question = '';
  file: File | null = null;

  ngOnInit(): void { this.load(); }

  catLabel(c: string): string { return DOCUMENT_CATEGORY_LABEL[c] ?? c; }
  size(b: number): string { return fileSize(b); }

  pick(ev: Event): void {
    const input = ev.target as HTMLInputElement;
    this.file = input.files?.[0] ?? null;
  }

  load(): void {
    this.api.hrDocuments().subscribe({
      next: d => { this.docs.set(d); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  upload(): void {
    if (!this.file || !this.title.trim()) return;
    this.uploading.set(true);
    this.api.uploadHrDocument(this.file, this.title.trim(), this.category, this.visibility).subscribe({
      next: () => {
        this.uploading.set(false); this.title = ''; this.file = null;
        this.snack.open('Document indexé', 'OK');
        this.load();
      },
      error: e => { this.uploading.set(false); this.snack.open(errorMessage(e), 'OK', { duration: 7000 }); }
    });
  }

  remove(d: HrDocument): void {
    if (!confirm(`Supprimer « ${d.title} » et ses passages indexés ?`)) return;
    this.api.deleteHrDocument(d.id).subscribe({
      next: () => { this.snack.open('Document supprimé', 'OK'); this.load(); },
      error: e => this.snack.open(errorMessage(e), 'OK')
    });
  }

  ask(): void {
    const q = this.question.trim();
    if (!q) return;
    this.asking.set(true);
    this.answer.set(null);
    this.api.ragQuery(q).subscribe({
      next: r => { this.answer.set(r); this.asking.set(false); },
      error: e => { this.asking.set(false); this.snack.open(errorMessage(e), 'OK', { duration: 6000 }); }
    });
  }
}
