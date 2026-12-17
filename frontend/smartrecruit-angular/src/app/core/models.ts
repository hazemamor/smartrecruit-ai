export type Role = 'ADMIN' | 'RECRUITER' | 'CANDIDATE';
export type JobStatus = 'DRAFT' | 'PUBLISHED' | 'CLOSED';
export type ApplicationStatus = 'SUBMITTED' | 'UNDER_REVIEW' | 'SHORTLISTED' | 'INTERVIEW' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN';
export type InterviewStatus = 'SCHEDULED' | 'COMPLETED' | 'CANCELLED';

export interface Page<T> {
  content: T[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
}

export interface User { id: number; fullName: string; email: string; role: Role; enabled: boolean; createdAt: string; }
export interface AuthResponse { accessToken: string; refreshToken: string; user: User; }

export interface Job {
  id: number; title: string; description: string; department?: string; location?: string;
  contractType?: string; experienceLevel?: string; educationLevel?: string;
  requiredSkills: string[]; niceToHaveSkills: string[];
  publicationDate?: string; deadline?: string; status: JobStatus;
  createdById: number; createdByName: string; createdAt: string;
}
export interface JobRequest {
  title: string; description: string; department?: string; location?: string;
  contractType?: string; experienceLevel?: string; educationLevel?: string;
  requiredSkills: string[]; niceToHaveSkills: string[]; deadline?: string | null;
}

export interface Resume { id: number; originalName: string; sizeBytes: number; version: number; uploadedAt: string; }

export interface Application {
  id: number; jobId: number; jobTitle: string; candidateId: number; candidateName: string; candidateEmail: string;
  resumeId?: number; resumeName?: string; status: ApplicationStatus; coverLetter?: string; createdAt: string; updatedAt: string;
}

export interface Interview {
  id: number; applicationId: number; candidateName: string; jobTitle: string; scheduledAt: string;
  format: string; location?: string; status: InterviewStatus; score?: number; notes?: string; evaluation?: string;
}

export interface Dashboard {
  activeJobs: number; totalApplications: number; upcomingInterviews: number; resumes: number;
  usersCount?: number; applicationsByStatus: Record<string, number>;
}

// ---- Phase 7 : assistant IA et RAG ----
export interface AiStatus { configured: boolean; chatModel: string; embeddingModel: string; maxMessageChars: number; }
export interface AiSource { documentId: number; title: string; excerpt: string; score: number; }
export interface PendingAction {
  id: number; applicationId: number; candidateName: string; targetStatus: ApplicationStatus;
  reason?: string; status: 'PENDING' | 'CONFIRMED' | 'CANCELLED'; expiresAt: string;
}
export interface ChatResponse { sessionId: number | null; answer: string; sources: AiSource[]; pendingActions: PendingAction[]; blocked: boolean; }
export interface ChatSession { id: number; title: string; updatedAt: string; }
export interface ChatMessage { id: number; role: 'USER' | 'ASSISTANT'; content: string; sources?: AiSource[]; createdAt: string; }
export interface RagAnswer { answer: string; sources: AiSource[]; grounded: boolean; }
export type DocumentCategory = 'POLICY' | 'JOB_DESCRIPTION' | 'INTERVIEW_GUIDE' | 'PROCEDURE' | 'SKILLS_FRAMEWORK' | 'OTHER';
export interface HrDocument {
  id: number; title: string; category: DocumentCategory; visibility: 'STAFF' | 'ADMIN'; originalName: string;
  sizeBytes: number; chunkCount: number; uploadedByName: string; createdAt: string;
}

// ---- Phase 8 : matching CV / offre (service ML) ----
export interface MatchingCriterion {
  key: string; label: string; weight: number; effectiveWeight?: number | null; value?: number | null;
  contribution?: number | null; available: boolean; explanation: string;
}
export interface MatchingSkills { requiredMatched: string[]; requiredMissing: string[]; niceMatched: string[]; niceMissing: string[]; }
export interface MatchingResult {
  id: number; applicationId: number; candidateName: string; jobId: number; jobTitle: string;
  score?: number | null; engine: string; modelVersion: string; computedAt: string;
  criteria: MatchingCriterion[]; skills: MatchingSkills; textSimilarity?: number | null;
  experienceYears?: number | null; requiredExperienceYears?: number | null;
  educationDetected?: string | null; requiredEducation?: string | null;
  limits: string[]; parameters: Record<string, unknown>;
}
export interface JobMatching { jobId: number; jobTitle: string; totalApplications: number; analyzed: number; results: MatchingResult[]; }
export interface MlStatus {
  reachable: boolean; engine?: string; modelVersion?: string; similarityReference?: number; tfidfFitted: boolean;
  weights: Record<string, number>; metrics: Record<string, any>; notes: string[];
}

// ---- Tableau de bord avancé ----
export interface LabelValue { label: string; value: number; }
export interface TimePoint { label: string; value: number; }
export interface Kpi { value: number; previous: number; deltaPct?: number | null; }
export interface AnalyticsKpis {
  newApplications: Kpi; totalApplications: number; progressRatePct?: number | null; acceptanceRatePct?: number | null;
  interviewsPlanned: number; interviewsCompleted: number; averageInterviewScore?: number | null;
}
export interface MlAnalytics {
  analyzed: number; totalApplications: number; coveragePct: number; averageScore?: number | null; medianScore?: number | null;
  notEvaluable: number; distribution: { label: string; count: number }[]; averageByJob: LabelValue[];
  averageByStatus: LabelValue[]; modelVersions: LabelValue[];
}
export interface NotificationStats { sent: number; failed: number; skipped: number; byType: LabelValue[]; }
export interface Analytics {
  days: number; bucket: 'DAY' | 'WEEK'; generatedAt: string; kpis: AnalyticsKpis;
  applicationsOverTime: TimePoint[]; interviewsOverTime: TimePoint[]; funnel: LabelValue[];
  topJobs: LabelValue[]; topSkills: LabelValue[]; ml: MlAnalytics; notifications?: NotificationStats | null;
}
