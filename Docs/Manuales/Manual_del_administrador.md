# Manual del administrador — SubastaWeb

Versión del 16/12/2026

## Introducción

El administrador decide qué subastas salen al público. Cada solicitud que publica un usuario queda privada hasta que un administrador la aprueba o la rechaza con un motivo. Este manual explica la bandeja de revisión, cómo decidir, cómo consultar el historial de decisiones y el listado de usuarios.

**Qué puede y qué no puede hacer el administrador**

| Puede | No puede |
| --- | --- |
| Ver las solicitudes pendientes y su detalle completo | Publicar subastas ni ofertar: esas acciones son solo de las cuentas de usuario |
| Aprobar o rechazar una solicitud | Decidir dos veces la misma ronda de una solicitud |
| Consultar el historial de decisiones de cualquier subasta | Editar el contenido de una solicitud: lo corrige su dueño |
| Ver el listado de cuentas registradas | Ver contraseñas: el sistema solo guarda su hash |

Las demás pantallas (catálogo, detalle, resultados) funcionan igual que para un visitante. Se explican en el manual de usuario.

## Acceso y menú del administrador

La cuenta de administrador no se crea desde la pantalla de registro. La crea el equipo técnico al instalar el sistema (ver el manual técnico), y entra igual que un usuario:

1. Entra a **Iniciar sesión**.
2. Escribe el correo y la contraseña de la cuenta de administrador.
3. Pulsa **Iniciar sesión**. En el menú lateral aparece la etiqueta **Administrador**.

El menú del administrador tiene tres entradas:

| Entrada | Para qué sirve |
| --- | --- |
| Catálogo | Ver las subastas públicas |
| Bandeja de revisión | Revisar las solicitudes pendientes y consultar el historial de moderación |
| Usuarios | Ver las cuentas registradas |

Si un usuario normal intenta abrir una página de administración ve “Acceso denegado: esta sección es solo para administradores”. Cierra la sesión con **Cerrar sesión** al terminar, sobre todo en equipos compartidos.

## Bandeja de revisión

En **Bandeja de revisión** ves las solicitudes privadas que esperan una decisión. Es una tabla con estas columnas:

| Columna | Contenido |
| --- | --- |
| Artículo | Título de la solicitud |
| Vendedor | Nombre de quien la publicó |
| Precio inicial | En COP |
| Duración | 24, 48 o 72 horas |
| Ronda | 1 la primera vez; sube en uno cada vez que el vendedor corrige y reenvía |
| Enviada | Fecha de envío |

Pulsa **Revisar** en una fila para abrir la solicitud. El botón **Actualizar** recarga la lista. Si no hay nada pendiente, aparece “No hay solicitudes pendientes”; no es un error.

Una solicitud reenviada vuelve a la bandeja con un número de ronda mayor.

## Revisar, aprobar o rechazar una solicitud

Al pulsar **Revisar** se abre la pantalla “Revisar solicitud”, con el estado “Pendiente de revisión”. Ahí ves la imagen y los datos completos: título, categoría, descripción, precio inicial, duración, vendedor, fecha de envío y número de ronda. Debajo está el **Historial de moderación** de esa subasta. Revisa todo antes de decidir. El botón **< Volver a la bandeja** te regresa sin decidir nada.

**Aprobar**

1. Pulsa **Aprobar subasta**.
2. Se abre el panel “¿Confirmas aprobar y publicar «título»?”. Pulsa **Confirmar aprobación**, o **Cancelar** para volver.
3. La subasta pasa a **Activa** y aparece en el catálogo. El reloj de 24, 48 o 72 horas empieza en ese momento, con la hora del servidor.
4. La bandeja muestra el aviso “La subasta «título» fue aprobada y ya está activa en el catálogo.”

**Rechazar**

1. Pulsa **Rechazar**.
2. En el panel “Rechazar solicitud” escribe el **Motivo del rechazo**. Es obligatorio y debe tener entre 10 y 500 caracteres. Un contador te muestra cuántos llevas.
3. Pulsa **Confirmar rechazo**.
4. La solicitud pasa a **Rechazada**. El vendedor ve tu motivo en **Mis subastas** y puede corregirla y reenviarla.

Escribe el motivo de forma que el vendedor sepa qué cambiar. Por ejemplo: “La foto no muestra el artículo completo. Sube una imagen más clara y vuelve a enviarla.”

**Reglas que aplica el sistema**

- Cada ronda se decide una sola vez. Si dos administradores deciden a la vez, solo vale la primera decisión; la segunda recibe un aviso.
- La decisión se asocia a la versión de la solicitud que viste. Si el vendedor la modificó mientras la revisabas, la aplicación te avisa y vuelve a la bandeja para que revises la versión nueva.
- Una decisión no se deshace desde la pantalla. Si rechazas, el vendedor puede reenviar y la solicitud vuelve a ti en una ronda nueva.

## Consultar el historial de moderación

El historial muestra todas las decisiones que se tomaron sobre una subasta, ronda por ronda. Solo lo ven los administradores. Hay dos formas de verlo:

1. **Desde una solicitud:** al abrirla con **Revisar**, el bloque “Historial de moderación” muestra las rondas anteriores. Si no hay ninguna, dice “Sin decisiones previas registradas para esta subasta.”
2. **Por número de subasta:** en la parte superior de la bandeja, en “Consultar historial de moderación”, escribe el **Identificador de subasta** (el número de la subasta) y pulsa **Consultar historial**. **Limpiar consulta** borra el resultado.

Cada registro indica:

| Dato | Contenido |
| --- | --- |
| Ronda | Número de la ronda decidida |
| Decisión | Aprobada o Rechazada |
| Moderador | Quien tomó la decisión |
| Fecha | Día y hora de la decisión |
| Causa / motivo | El motivo escrito al rechazar; “Sin observaciones adicionales” si no hay |

## Listado de usuarios

La entrada **Usuarios** del menú muestra las cuentas registradas en una tabla, de solo lectura:

| Columna | Contenido |
| --- | --- |
| ID | Número interno de la cuenta |
| Nombre | Nombre completo |
| Correo electrónico | Correo con el que se registró |
| Rol | Administrador o Usuario |
| Estado | Activo o Inactivo |
| Registro | Fecha de creación de la cuenta |

La lista es paginada. Abajo ves “Página X de Y” con el total de usuarios, y los botones **Anterior** y **Siguiente**. **Actualizar** recarga la lista.

Desde esta pantalla no se pueden crear, editar ni borrar cuentas, y el sistema nunca muestra contraseñas. Los correos son datos personales: no los copies ni los compartas fuera de la gestión del proyecto.

## Buenas prácticas y mensajes del sistema

**Buenas prácticas de moderación**

- Revisa que la imagen muestre el artículo y que la descripción coincida con él.
- Rechaza con un motivo concreto y que el vendedor pueda corregir. Evita “no cumple” sin más detalle.
- Revisa la ronda y el historial antes de decidir: te dicen qué se pidió corregir antes.
- Decide con la solicitud abierta recientemente. Si pasa mucho tiempo, pulsa **Actualizar** antes de decidir.

**Avisos que puede mostrar la bandeja**

| Aviso | Qué pasó | Qué hacer |
| --- | --- | --- |
| “La ronda o versión de «título» cambió. Revisa la solicitud actualizada.” | El vendedor modificó la solicitud mientras la revisabas | Abre la solicitud de nuevo y revísala |
| “«título» ya no está pendiente de revisión.” | Otro administrador ya decidió | Nada; consulta el historial para ver la decisión |
| “No se pudo confirmar la decisión sobre «título». Revisa la bandeja.” | Falló la confirmación | Pulsa **Actualizar** y comprueba el estado antes de repetir |
| “No tienes permiso para moderar solicitudes.” | La sesión no es de administrador o venció | Inicia sesión de nuevo con la cuenta de administrador |
| “No pudimos aprobar la subasta / rechazar la solicitud. Inténtalo de nuevo.” | Error temporal | Reintenta; si persiste, avisa al equipo técnico |

La sesión se cierra sola después de 30 minutos sin actividad.
