import { Routes } from '@angular/router';
import { authGuard, guestGuard, roleGuard } from './core/guards/auth.guard';

export const routes: Routes = [
  { path: 'login', canActivate: [guestGuard], loadComponent: () => import('./features/auth/login.component').then(m => m.LoginComponent) },
  { path: 'register', canActivate: [guestGuard], loadComponent: () => import('./features/auth/register.component').then(m => m.RegisterComponent) },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./features/layout/shell.component').then(m => m.ShellComponent),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      { path: 'dashboard', loadComponent: () => import('./features/dashboard/dashboard.component').then(m => m.DashboardComponent) },
      { path: 'jobs', loadComponent: () => import('./features/jobs/jobs-list.component').then(m => m.JobsListComponent) },
      { path: 'jobs/new', canActivate: [roleGuard('ADMIN', 'RECRUITER')], loadComponent: () => import('./features/jobs/job-form.component').then(m => m.JobFormComponent) },
      { path: 'jobs/:id/edit', canActivate: [roleGuard('ADMIN', 'RECRUITER')], loadComponent: () => import('./features/jobs/job-form.component').then(m => m.JobFormComponent) },
      { path: 'jobs/:id', loadComponent: () => import('./features/jobs/job-detail.component').then(m => m.JobDetailComponent) },
      { path: 'applications', loadComponent: () => import('./features/applications/applications.component').then(m => m.ApplicationsComponent) },
      { path: 'resumes', canActivate: [roleGuard('CANDIDATE')], loadComponent: () => import('./features/resumes/resumes.component').then(m => m.ResumesComponent) },
      { path: 'interviews', loadComponent: () => import('./features/interviews/interviews.component').then(m => m.InterviewsComponent) },
      { path: 'assistant', canActivate: [roleGuard('ADMIN', 'RECRUITER')], loadComponent: () => import('./features/ai-assistant/ai-assistant.component').then(m => m.AiAssistantComponent) },
      { path: 'analytics', canActivate: [roleGuard('ADMIN', 'RECRUITER')], loadComponent: () => import('./features/analytics/analytics.component').then(m => m.AnalyticsComponent) },
      { path: 'matching', canActivate: [roleGuard('ADMIN', 'RECRUITER')], loadComponent: () => import('./features/matching/matching.component').then(m => m.MatchingComponent) },
      { path: 'documents', canActivate: [roleGuard('ADMIN', 'RECRUITER')], loadComponent: () => import('./features/ai-documents/hr-documents.component').then(m => m.HrDocumentsComponent) },
      { path: 'users', canActivate: [roleGuard('ADMIN')], loadComponent: () => import('./features/users/users.component').then(m => m.UsersComponent) }
    ]
  },
  { path: '**', redirectTo: '' }
];
