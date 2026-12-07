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
