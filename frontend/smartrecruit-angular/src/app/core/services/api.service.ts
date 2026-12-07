import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Application, ApplicationStatus, Dashboard, Interview, InterviewStatus, Job, JobRequest, Page, Resume, Role, User } from '../models';

type Query = Record<string, string | number | null | undefined>;

/** Point d'entrée unique vers l'API REST Spring Boot. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private http = inject(HttpClient);

  private params(q: Query): HttpParams {
    let p = new HttpParams();
    for (const [k, v] of Object.entries(q)) if (v !== null && v !== undefined && v !== '') p = p.set(k, String(v));
    return p;
  }

  // Dashboard
  dashboard() { return this.http.get<Dashboard>('/api/dashboard/overview'); }

  // Offres
  jobs(q: Query) { return this.http.get<Page<Job>>('/api/jobs', { params: this.params(q) }); }
  job(id: number | string) { return this.http.get<Job>(`/api/jobs/${id}`); }
  createJob(body: JobRequest) { return this.http.post<Job>('/api/jobs', body); }
  updateJob(id: number | string, body: JobRequest) { return this.http.put<Job>(`/api/jobs/${id}`, body); }
  publishJob(id: number) { return this.http.patch<Job>(`/api/jobs/${id}/publish`, {}); }
  closeJob(id: number) { return this.http.patch<Job>(`/api/jobs/${id}/close`, {}); }

  // Candidatures
  applications(q: Query) { return this.http.get<Page<Application>>('/api/applications', { params: this.params(q) }); }
  apply(body: { jobId: number; resumeId: number; coverLetter?: string }) { return this.http.post<Application>('/api/applications', body); }
  setApplicationStatus(id: number, status: ApplicationStatus) {
    return this.http.patch<Application>(`/api/applications/${id}/status`, { status });
  }

  // CV
  resumes() { return this.http.get<Resume[]>('/api/resumes'); }
  uploadResume(file: File) {
    const fd = new FormData();
    fd.append('file', file);
    return this.http.post<Resume>('/api/resumes/upload', fd);
  }
  downloadResume(id: number, name: string) {
    this.http.get(`/api/resumes/${id}/download`, { responseType: 'blob' }).subscribe(blob => {
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url; a.download = name; a.click();
      URL.revokeObjectURL(url);
    });
  }

  // Entretiens
  interviews(q: Query = {}) { return this.http.get<Page<Interview>>('/api/interviews', { params: this.params(q) }); }
  scheduleInterview(body: { applicationId: number; scheduledAt: string; format: string; location?: string }) {
    return this.http.post<Interview>('/api/interviews', body);
  }
  evaluateInterview(id: number, body: { score: number; notes?: string; evaluation?: string }) {
    return this.http.post<Interview>(`/api/interviews/${id}/evaluation`, body);
  }
  setInterviewStatus(id: number, status: InterviewStatus) {
    return this.http.patch<Interview>(`/api/interviews/${id}/status`, { status });
  }

  // Utilisateurs (admin)
  users(q: Query = {}) { return this.http.get<Page<User>>('/api/users', { params: this.params(q) }); }
  createUser(body: { fullName: string; email: string; password: string; role: Role }) { return this.http.post<User>('/api/users', body); }
  updateUser(id: number, body: { fullName?: string; role?: Role; enabled?: boolean }) { return this.http.patch<User>(`/api/users/${id}`, body); }
}
