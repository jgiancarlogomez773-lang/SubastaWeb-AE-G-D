export function mensajeConflicto(titulo, code) {
  if (code === 'STALE_REVIEW') return `La ronda o versión de «${titulo}» cambió. Revisa la solicitud actualizada.`
  if (code === 'MODERATION_CONFLICT') return `«${titulo}» ya no está pendiente de revisión.`
  return `No se pudo confirmar la decisión sobre «${titulo}». Revisa la bandeja.`
}
