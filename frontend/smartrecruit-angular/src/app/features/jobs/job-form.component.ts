import { COMMA, ENTER } from '@angular/cdk/keycodes';
import { Component, Input, OnInit, WritableSignal, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatChipInputEvent, MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { CONTRACT_TYPES, EDUCATION_LEVELS, EXPERIENCE_LEVELS } from '../../core/labels';
import { ApiService } from '../../core/services/api.service';
import { errorMessage } from '../../core/util';

@Component({
  selector: 'app-job-form',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, MatButtonModule, MatChipsModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  template: `
    <div class="page" style="max-width:860px">
      <a routerLink="/jobs" class="muted"><mat-icon style="vertical-align:-6px">arrow_back</mat-icon> Retour aux offres</a>
      <header class="page-head" style="margin-top:12px">
        <div>
          <h1>{{ id ? 'Modifier l\\'offre' : 'Nouvelle offre' }}</h1>
          <p>{{ id ? 'Vos changements sont visibles immédiatement.' : 'L\\'offre est créée en brouillon, vous la publierez ensuite.' }}</p>
        </div>
      </header>

      <form [formGroup]="form" (ngSubmit)="save()" class="panel panel-pad stack" novalidate>
        <mat-form-field>
          <mat-label>Intitulé du poste</mat-label>
          <input matInput formControlName="title" maxlength="200">
          @if (form.controls.title.touched && form.controls.title.invalid) { <mat-error>L'intitulé est requis.</mat-error> }
        </mat-form-field>

        <div class="row">
          <mat-form-field style="flex:1;min-width:200px"><mat-label>Département</mat-label><input matInput formControlName="department"></mat-form-field>
          <mat-form-field style="flex:1;min-width:200px"><mat-label>Lieu</mat-label><input matInput formControlName="location"></mat-form-field>
        </div>

        <div class="row">
          <mat-form-field style="flex:1;min-width:160px"><mat-label>Type de contrat</mat-label>
            <mat-select formControlName="contractType"><mat-option [value]="''">Non précisé</mat-option>@for (c of contracts; track c) { <mat-option [value]="c">{{ c }}</mat-option> }</mat-select>
          </mat-form-field>
          <mat-form-field style="flex:1;min-width:160px"><mat-label>Expérience</mat-label>
            <mat-select formControlName="experienceLevel"><mat-option [value]="''">Non précisée</mat-option>@for (c of experiences; track c) { <mat-option [value]="c">{{ c }}</mat-option> }</mat-select>
          </mat-form-field>
          <mat-form-field style="flex:1;min-width:160px"><mat-label>Niveau d'études</mat-label>
            <mat-select formControlName="educationLevel"><mat-option [value]="''">Non précisé</mat-option>@for (c of educations; track c) { <mat-option [value]="c">{{ c }}</mat-option> }</mat-select>
          </mat-form-field>
        </div>

        <mat-form-field style="max-width:260px">
          <mat-label>Date limite</mat-label>
          <input matInput type="date" formControlName="deadline">
        </mat-form-field>

        <mat-form-field>
          <mat-label>Compétences obligatoires</mat-label>
          <mat-chip-grid #g1 aria-label="Compétences obligatoires">
            @for (s of required(); track s) {
              <mat-chip-row (removed)="remove(required, s)">{{ s }}<button matChipRemove [attr.aria-label]="'Retirer ' + s"><mat-icon>cancel</mat-icon></button></mat-chip-row>
            }
          </mat-chip-grid>
          <input placeholder="Tapez une compétence puis Entrée" [matChipInputFor]="g1" [matChipInputSeparatorKeyCodes]="sep" (matChipInputTokenEnd)="add($event, required)">
        </mat-form-field>

        <mat-form-field>
          <mat-label>Compétences souhaitées</mat-label>
          <mat-chip-grid #g2 aria-label="Compétences souhaitées">
            @for (s of nice(); track s) {
              <mat-chip-row (removed)="remove(nice, s)">{{ s }}<button matChipRemove [attr.aria-label]="'Retirer ' + s"><mat-icon>cancel</mat-icon></button></mat-chip-row>
            }
          </mat-chip-grid>
          <input placeholder="Tapez une compétence puis Entrée" [matChipInputFor]="g2" [matChipInputSeparatorKeyCodes]="sep" (matChipInputTokenEnd)="add($event, nice)">
        </mat-form-field>

        <mat-form-field>
          <mat-label>Description du poste</mat-label>
          <textarea matInput rows="9" formControlName="description" maxlength="10000"></textarea>
          @if (form.controls.description.touched && form.controls.description.invalid) { <mat-error>La description est requise.</mat-error> }
        </mat-form-field>

        <div class="row" style="justify-content:flex-end">
          <a mat-button routerLink="/jobs">Annuler</a>
          <button mat-flat-button color="primary" [disabled]="saving()">{{ id ? 'Enregistrer les modifications' : 'Enregistrer le brouillon' }}</button>
        </div>
      </form>
    </div>`
})
export class JobFormComponent implements OnInit {
  @Input() id?: string;

  private fb = inject(NonNullableFormBuilder);
  private api = inject(ApiService);
  private router = inject(Router);
  private snack = inject(MatSnackBar);

  contracts = CONTRACT_TYPES;
  experiences = EXPERIENCE_LEVELS;
  educations = EDUCATION_LEVELS;
  sep = [ENTER, COMMA];
  required = signal<string[]>([]);
  nice = signal<string[]>([]);
  saving = signal(false);

  form = this.fb.group({
    title: ['', [Validators.required, Validators.maxLength(200)]],
    department: [''], location: [''], contractType: [''], experienceLevel: [''], educationLevel: [''],
    deadline: [''],
    description: ['', Validators.required]
  });

  ngOnInit(): void {
    if (!this.id) return;
    this.api.job(this.id).subscribe({
      next: j => {
        this.form.patchValue({
          title: j.title, department: j.department ?? '', location: j.location ?? '', contractType: j.contractType ?? '',
          experienceLevel: j.experienceLevel ?? '', educationLevel: j.educationLevel ?? '', deadline: j.deadline ?? '', description: j.description
        });
        this.required.set(j.requiredSkills);
        this.nice.set(j.niceToHaveSkills);
      },
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.router.navigateByUrl('/jobs'); }
    });
  }

  add(e: MatChipInputEvent, list: WritableSignal<string[]>): void {
    const v = (e.value || '').trim();
    if (v && !list().some(x => x.toLowerCase() === v.toLowerCase())) list.update(l => [...l, v]);
    e.chipInput.clear();
  }

  remove(list: WritableSignal<string[]>, s: string): void { list.update(l => l.filter(x => x !== s)); }

  save(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    const body = { ...v, deadline: v.deadline || null, requiredSkills: this.required(), niceToHaveSkills: this.nice() };
    this.saving.set(true);
    const req = this.id ? this.api.updateJob(this.id, body) : this.api.createJob(body);
    req.subscribe({
      next: j => { this.snack.open('Offre enregistrée', 'OK'); this.router.navigate(['/jobs', j.id]); },
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.saving.set(false); }
    });
  }
}
