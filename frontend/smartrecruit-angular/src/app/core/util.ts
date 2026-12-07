/** Extrait un message lisible d'une erreur HTTP renvoyée par l'API. */
export function errorMessage(e: any, fallback = 'Une erreur est survenue. Réessayez.'): string {
  const fields = e?.error?.errors;
  if (fields) return Object.values(fields).join(' ');
  return e?.error?.message ?? fallback;
}

export function fileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} o`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} Ko`;
  return `${(bytes / 1024 / 1024).toFixed(1)} Mo`;
}
