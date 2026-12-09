import { ApplicationStatus, Role } from './models';

export const ROLE_LABEL: Record<Role, string> = {
  ADMIN: 'Administrateur', RECRUITER: 'Recruteur', CANDIDATE: 'Candidat'
};

export const APPLICATION_LABEL: Record<ApplicationStatus, string> = {
  SUBMITTED: 'Reçue', UNDER_REVIEW: 'En revue', SHORTLISTED: 'Présélectionnée',
  INTERVIEW: 'Entretien', ACCEPTED: 'Acceptée', REJECTED: 'Refusée', WITHDRAWN: 'Retirée'
};

export const ALL_LABELS: Record<string, string> = {
  ...APPLICATION_LABEL,
  DRAFT: 'Brouillon', PUBLISHED: 'Publiée', CLOSED: 'Clôturée',
  SCHEDULED: 'Planifié', COMPLETED: 'Terminé', CANCELLED: 'Annulé'
};

/** Étapes ordonnées du parcours d'une candidature (REJECTED et WITHDRAWN en sont des issues). */
export const PIPELINE: ApplicationStatus[] = ['SUBMITTED', 'UNDER_REVIEW', 'SHORTLISTED', 'INTERVIEW', 'ACCEPTED'];

export const CONTRACT_TYPES = ['CDI', 'CDD', 'Stage', 'Alternance', 'Freelance'];
export const EXPERIENCE_LEVELS = ['Aucune', 'Débutant accepté', '1 à 2 ans', '2 à 4 ans', '5 ans et plus'];
export const EDUCATION_LEVELS = ['Bac+2/3', 'Bac+4/5', 'Bac+5', 'Doctorat'];
export const INTERVIEW_FORMATS = ['Visio', 'Présentiel', 'Téléphone'];

export const DOCUMENT_CATEGORY_LABEL: Record<string, string> = {
  POLICY: 'Politique de recrutement', JOB_DESCRIPTION: 'Description de poste', INTERVIEW_GUIDE: 'Guide d\'entretien',
  PROCEDURE: 'Procédure', SKILLS_FRAMEWORK: 'Référentiel de compétences', OTHER: 'Autre'
};
