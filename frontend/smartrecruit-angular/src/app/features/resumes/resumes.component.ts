import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Resume } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { errorMessage, fileSize } from '../../core/util';

@Component({
  selector: 'app-resumes',
  standalone: true,
  imports: [DatePipe, MatButtonModule, MatIconModule, MatProgressBarModule, MatTooltipModule],
  template: `
    <div class="page" style="max-width:820px">
      <header class="page-head">
        <div>
          <span class="eyebrow">MON ESPACE</span>
          <h1>Mes CV</h1>
          <p>Déposez votre CV au format PDF (5 Mo maximum). Chaque dépôt crée une nouvelle version.</p>
        </div>
      </header>

      <div class="drop" [class.over]="over()" tabindex="0" role="button" aria-label="Déposer un CV PDF"
           (click)="input.click()" (keydown.enter)="input.click()"
           (dragover)="$event.preventDefault(); over.set(true)" (dragleave)="over.set(false)" (drop)="onDrop($event)">
        <mat-icon>upload_file</mat-icon>
        <p style="margin:8px 0 2px"><b>Glissez votre CV ici</b> ou cliquez pour parcourir</p>
        <span class="muted">PDF uniquement</span>
        <input #input type="file" accept="application/pdf,.pdf" hidden (change)="pick($event)">
      </div>
      @if (uploading()) { <mat-progress-bar mode="indeterminate" style="margin-top:12px" /> }

      <section class="panel" style="margin-top:24px">
        @for (r of resumes(); track r.id) {
          <div class="file-row">
            <span class="file-ico"><mat-icon>picture_as_pdf</mat-icon></span>
            <div style="min-width:0;flex:1">
              <span class="cell-main" style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap">{{ r.originalName }}</span>
              <span class="cell-sub">Version {{ r.version }} · {{ size(r.sizeBytes) }} · déposé le {{ r.uploadedAt | date:'d MMM yyyy' }}</span>
            </div>
            <button mat-icon-button matTooltip="Télécharger" aria-label="Télécharger ce CV" (click)="download(r)"><mat-icon>download</mat-icon></button>
          </div>
        } @empty {
          <div class="empty"><mat-icon>description</mat-icon><h3>Aucun CV déposé</h3><p>Ajoutez un CV pour pouvoir postuler aux offres.</p></div>
        }
      </section>
    </div>`
})
export class ResumesComponent implements OnInit {
  private api = inject(ApiService);
  private snack = inject(MatSnackBar);

  resumes = signal<Resume[]>([]);
  uploading = signal(false);
  over = signal(false);
  size = fileSize;

  ngOnInit(): void { this.api.resumes().subscribe(r => this.resumes.set(r)); }

  pick(e: Event): void {
    const el = e.target as HTMLInputElement;
    if (el.files?.[0]) this.upload(el.files[0]);
    el.value = '';
  }

  onDrop(e: DragEvent): void {
    e.preventDefault();
    this.over.set(false);
    const f = e.dataTransfer?.files?.[0];
    if (f) this.upload(f);
  }

  private upload(file: File): void {
    if (!file.name.toLowerCase().endsWith('.pdf')) { this.snack.open('Seuls les fichiers PDF sont acceptés.', 'OK'); return; }
    if (file.size > 5 * 1024 * 1024) { this.snack.open('Le fichier dépasse 5 Mo.', 'OK'); return; }
    this.uploading.set(true);
    this.api.uploadResume(file).subscribe({
      next: r => { this.resumes.update(l => [r, ...l]); this.uploading.set(false); this.snack.open('CV ajouté', 'OK'); },
      error: e => { this.uploading.set(false); this.snack.open(errorMessage(e), 'OK'); }
    });
  }

  download(r: Resume): void { this.api.downloadResume(r.id, r.originalName); }
}
