import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Analytics, AiStatus, Application, ApplicationStatus, ChatMessage, ChatResponse, ChatSession, Dashboard, HrDocument, PendingAction, RagAnswer, Interview, InterviewStatus, Job, JobMatching, JobRequest, MatchingResult, MlStatus, Page, Resume, Role, User } from '../models';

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

  // IA : agent, confirmation humaine, RAG (administrateurs et recruteurs)
  aiStatus() { return this.http.get<AiStatus>('/api/ai/status'); }
  aiChat(body: { sessionId: number | null; message: string }) { return this.http.post<ChatResponse>('/api/ai/chat', body); }
  aiSessions() { return this.http.get<ChatSession[]>('/api/ai/sessions'); }
  aiMessages(id: number) { return this.http.get<ChatMessage[]>(`/api/ai/sessions/${id}/messages`); }
  aiDeleteSession(id: number) { return this.http.delete<void>(`/api/ai/sessions/${id}`); }
  aiPendingActions() { return this.http.get<PendingAction[]>('/api/ai/actions'); }
  aiConfirmAction(id: number) { return this.http.post<PendingAction>(`/api/ai/actions/${id}/confirm`, {}); }
  aiCancelAction(id: number) { return this.http.post<PendingAction>(`/api/ai/actions/${id}/cancel`, {}); }
  ragQuery(question: string) { return this.http.post<RagAnswer>('/api/ai/rag/query', { question }); }
  hrDocuments() { return this.http.get<HrDocument[]>('/api/ai/documents'); }
  uploadHrDocument(file: File, title: string, category: string, visibility: string) {
    const fd = new FormData();
    fd.append('file', file); fd.append('title', title); fd.append('category', category); fd.append('visibility', visibility);
    return this.http.post<HrDocument>('/api/ai/documents', fd);
  }
  deleteHrDocument(id: number) { return this.http.delete<void>(`/api/ai/documents/${id}`); }

  // Tableau de bord avancé (administrateurs et recruteurs)
  analytics(days: number) { return this.http.get<Analytics>('/api/dashboard/analytics', { params: { days } }); }

  // Matching CV / offre (service ML, administrateurs et recruteurs)
  mlStatus() { return this.http.get<MlStatus>('/api/ai/ml/status'); }
  matchJob(jobId: number) { return this.http.post<JobMatching>(`/api/ai/match/job/${jobId}`, {}); }
  jobRanking(jobId: number) { return this.http.get<JobMatching>(`/api/ai/matching/job/${jobId}`); }
  matchApplication(applicationId: number) { return this.http.post<MatchingResult>('/api/ai/match', { applicationId }); }
}
