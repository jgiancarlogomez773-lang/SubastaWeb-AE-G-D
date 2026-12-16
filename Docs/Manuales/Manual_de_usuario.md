# Manual de usuario — SubastaWeb

Versión del 16/12/2026

## Introducción

SubastaWeb es una plataforma web donde cualquier persona puede ver subastas, los usuarios registrados publican artículos y pujan, y un administrador revisa cada publicación antes de que salga al público. Este manual explica, paso a paso, cómo usar la aplicación como visitante y como usuario registrado. El manual del administrador es un documento aparte.

**Qué puede hacer cada persona**

| Quién | Qué puede hacer |
| --- | --- |
| Visitante (sin cuenta) | Ver el catálogo, el detalle de cada subasta, su historial de ofertas y los resultados. No puede ofertar ni publicar. |
| Usuario registrado | Todo lo anterior, y además publicar artículos, ver el estado de sus solicitudes, corregir las rechazadas, ofertar en subastas ajenas y consultar sus ofertas. |

**Qué necesitas**

- Un navegador actualizado (Chrome, Edge, Firefox o Safari), en computador o celular.
- Conexión a internet y la dirección de la aplicación que te entregue el equipo. En el entorno de demostración local es `http://localhost:5173`.
- Un correo electrónico propio para crear tu cuenta.

**Cómo se mueve una subasta**

1. Publicas el artículo. Queda como *Pendiente de revisión* y nadie más la ve.
2. Un administrador la aprueba o la rechaza con un motivo.
3. Si la aprueba, pasa a *Activa* y empieza a correr su plazo (24, 48 o 72 horas).
4. Los demás usuarios ofertan hasta que vence el plazo.
5. Al vencer, el sistema la cierra: queda *Finalizada* y se publica el ganador, o “Sin ofertas”.

## Registro e inicio de sesión

Necesitas una cuenta para publicar y ofertar. Ver el catálogo no la exige.

**Crear una cuenta**

1. Abre la aplicación y entra a **Crear cuenta** (enlace “¿No tienes cuenta?” de la pantalla de inicio de sesión).
2. Escribe tu **nombre completo** (entre 2 y 100 caracteres) y tu **correo electrónico**.
3. Elige una **contraseña** de al menos 8 caracteres (máximo 72 bytes) y repítela en **Confirmar contraseña**. Puedes marcar “Mostrar contraseñas” para comprobar lo que escribes.
4. Pulsa **Crear cuenta**.
5. Si todo está bien, la aplicación te lleva al inicio de sesión con el aviso “Cuenta creada. Ya puedes iniciar sesión.”

Toda cuenta nueva recibe el rol de usuario. No se puede registrar una cuenta de administrador desde la pantalla. Un correo ya registrado no se puede volver a usar.

**Iniciar sesión**

1. Entra a **Iniciar sesión**.
2. Escribe tu correo y tu contraseña y pulsa **Iniciar sesión**.
3. Tu nombre aparece abajo en el menú lateral. Si abriste una página privada sin sesión, la aplicación te trae de vuelta a ella después de entrar.

**Cerrar sesión**

Pulsa **Cerrar sesión** al final del menú lateral. En un celular, abre el menú con el botón ☰. Si tu sesión vence mientras usas la aplicación, te pedirá iniciar sesión de nuevo.

**Menú y apariencia**

- Con sesión de usuario, el menú tiene cuatro entradas: **Catálogo**, **Nueva subasta**, **Mis subastas** y **Mis ofertas**. Sin sesión solo aparece **Catálogo**.
- El botón **Modo oscuro / Modo claro** del menú cambia los colores de la pantalla.

## Explorar el catálogo y ver el detalle de una subasta

El **Catálogo** es la pantalla de inicio. Muestra solo subastas aprobadas: las activas y las finalizadas. Las que están en revisión o fueron rechazadas no aparecen aquí.

**Filtrar y buscar**

- **Todas / Activas / Finalizadas:** botones para ver el estado que te interesa.
- **Buscar por título:** escribe parte del nombre del artículo.
- **Todas las categorías:** lista desplegable para elegir una categoría.
- **Limpiar filtros:** aparece cuando ningún artículo coincide con lo que filtraste.

Cada tarjeta muestra la imagen, la categoría, el título, el precio (el precio inicial o la oferta líder, en COP), el tiempo restante y la cantidad de pujas. Pulsa una tarjeta para abrir su detalle.

**Detalle de una subasta**

En la ficha ves:

- **Oferta líder** (o **Precio inicial** si aún no hay ofertas) y el **Tiempo restante**, que cuenta hasta el cierre con la hora del servidor, no con la de tu equipo.
- El **Cronograma**: inicio, cierre y duración total.
- La **Descripción del artículo**. El vendedor aparece como “Vendedor verificado”; la aplicación no muestra su correo ni su nombre.
- El **Historial de ofertas**: importe, alias anónimo del postor (por ejemplo “Postor #2”) y fecha. La oferta más alta lleva la etiqueta **Líder**. Si hay más de cinco, un botón te deja ver las demás.
- Una subasta con estado **Cierre pendiente** ya venció y el sistema está por cerrarla. El botón **Comprobar resultado** te lleva a la pantalla de resultado.

La ficha se actualiza sola cada cierto tiempo. Si pierde la conexión, muestra un aviso y el botón **Reintentar**.

Si abres la dirección de una subasta que no es pública, ves “Subasta no disponible”.

## Publicar una solicitud de subasta

Solo las cuentas de usuario pueden publicar. Tu artículo no se muestra en el catálogo hasta que un administrador lo apruebe.

1. En el menú lateral entra a **Nueva subasta**.
2. Completa el formulario:

| Campo | Qué escribir | Regla |
| --- | --- | --- |
| Título del artículo | Un nombre corto y claro | De 5 a 120 caracteres |
| Categoría | Elige una de la lista | Obligatoria |
| Descripción | Estado, medidas y detalles que un comprador debería saber | De 20 a 2000 caracteres. Un contador te muestra cuántos llevas |
| Precio inicial (COP) | Un número entero, sin puntos ni decimales | Desde COP 1.000 hasta COP 1.000.000.000 |
| Duración | 24, 48 o 72 horas | El reloj empieza cuando un administrador aprueba la subasta, no cuando la envías |
| Imagen del artículo | Arrastra el archivo a la zona indicada o pulsa **Elegir archivo** | Una sola imagen JPG, PNG o WebP de hasta 3 MB |

3. Al elegir la imagen ves una vista previa. Puedes cambiarla con **Cambiar imagen**.
4. Envía el formulario. Aparece “Solicitud enviada a revisión.”

Si falta algo o un dato no cumple la regla, el campo se marca y debajo aparece el motivo. Corrígelo y vuelve a enviar. Para ver qué pasó con tu solicitud, entra a **Mis subastas**.

## Seguir, corregir y reenviar mis solicitudes

En **Mis subastas** ves todas tus publicaciones con su estado. Los botones **Todas, Pendientes, Activas y Rechazadas** filtran la lista y muestran cuántas hay en cada estado. Si aún no tienes ninguna, la pantalla te ofrece **Crear subasta**.

| Estado | Qué significa | Qué puedes hacer |
| --- | --- | --- |
| Pendiente de revisión | Un administrador todavía no la revisa. La pantalla indica desde qué día está enviada. | Esperar. No se puede editar. |
| Activa | Fue aprobada y está en el catálogo. | Ver su detalle. No se puede editar. |
| Rechazada | El administrador la devolvió con un motivo. | Corregirla y reenviarla. |
| Finalizada | Venció su plazo. | Ver el resultado. |

**Corregir una solicitud rechazada**

1. En la tarjeta rechazada lee el **Motivo del rechazo**. Indica qué debes cambiar.
2. Pulsa **Editar y reenviar**. Se abre el formulario “Corregir y reenviar solicitud”, con tus datos actuales.
3. Cambia lo que haga falta: título, categoría, descripción, precio inicial, duración o imagen. Para cambiar la imagen usa **Sustituir imagen (opcional)**; si no eliges otra, se conserva la actual.
4. Pulsa **Guardar y reenviar**. La solicitud vuelve a **Pendiente de revisión** en una nueva ronda.

Ten en cuenta:

- Para reenviar tiene que haber al menos un cambio guardado desde el rechazo. Si reenvías sin cambiar nada, el sistema lo rechaza.
- Si tus cambios ya quedaron guardados pero el reenvío falló (por ejemplo, por la conexión), el botón pasa a **Reenviar cambios guardados**. No tienes que editar de nuevo.
- Una subasta ya activa no se puede editar.
- Un administrador puede volver a rechazar la solicitud. Cada rechazo cuenta como una ronda nueva.

## Ofertar y seguir una subasta

Para ofertar necesitas iniciar sesión y que la subasta esté **Activa** y sea de otra persona.

**Reglas de una oferta**

- La primera oferta debe ser igual o mayor al precio inicial.
- Cada oferta siguiente debe superar a la oferta líder en al menos COP 1.000.
- El importe es un número entero en pesos colombianos (COP), sin decimales.
- No puedes ofertar en tu propia subasta.
- No se aceptan ofertas después de la hora de cierre. Esa hora la fija el servidor; cambiar el reloj de tu equipo no sirve.
- Una oferta aceptada no se puede retirar ni modificar.

**Hacer una oferta**

1. Abre la subasta desde el **Catálogo**.
2. Junto al campo **Tu oferta (COP)** lee la línea “Mínimo ... COP”, que te dice cuánto debes ofrecer como mínimo.
3. Escribe tu importe, o usa los atajos **Mínimo**, **+ $5.000** y **+ $10.000** para rellenarlo.
4. Pulsa **Ofertar**.
5. Si se acepta, ves el aviso “Oferta registrada por ... COP” y tu importe aparece en el **Historial de ofertas**, con la etiqueta **Líder** si es la más alta.

Si alguien ofertó casi al mismo tiempo, el sistema acepta solo la oferta válida y a la otra le avisa que el mínimo cambió. Revisa el nuevo mínimo y vuelve a ofertar.

**Cuando el formulario no te deja ofertar**

| Lo que ves | Por qué | Qué hacer |
| --- | --- | --- |
| “Debes iniciar sesión para enviar una oferta” | No tienes sesión | Pulsa **iniciar sesión** |
| “No puedes ofertar en tu propia subasta” | La publicaste tú | Nada: otra persona debe ofertar |
| “Subasta finalizada” o “Plazo terminado” | El plazo venció | Consulta el resultado |
| “Tu oferta debe ser de al menos ... COP” | El importe es menor que el mínimo | Sube el importe |
| “Ya registraste este importe” | Repetiste tu última oferta | Espera a que cambie el mínimo |

**Mis ofertas**

En **Mis ofertas** ves todas tus pujas, de la más reciente a la más antigua. Cada una muestra el artículo, el importe y la fecha, con una etiqueta de estado:

- **Oferta líder:** tu oferta es la más alta de una subasta activa.
- **Superada:** alguien ofertó más en una subasta activa. El botón **Ir a pujar** te lleva a la subasta.
- **Ganada:** la subasta terminó y tu oferta fue la mayor.
- **Finalizada · Superada:** la subasta terminó y ganó otra persona.

Los botones **Todas, Liderando, Superadas y Finalizadas** filtran la lista.

## Resultados y ganador

Cuando una subasta vence, el sistema la cierra de forma automática: pasa a **Finalizada** y se fija el resultado. El cierre puede tardar unos segundos después de la hora indicada.

Para verlo, abre la subasta y pulsa **Ver resultado de la subasta** (o **Comprobar resultado**, si el cierre está pendiente). Cualquier persona puede consultarlo, tenga o no sesión.

| Situación | Qué muestra la pantalla |
| --- | --- |
| Hubo ofertas | **Ganador**: el alias del postor (por ejemplo “Postor 1”), el importe ganador en COP y el total de pujas. Gana la oferta más alta. |
| No hubo ofertas | **Sin ofertas**: “Esta subasta terminó sin ofertas. No hay ganador.” |
| La subasta sigue activa | No declara ganador. Si el plazo ya terminó, avisa que falta confirmar el cierre. Vuelve a consultar en unos segundos. |

Por privacidad, el resultado y el historial solo muestran un alias. Nunca muestran correos, teléfonos ni nombres. El botón **Ver detalle** vuelve a la ficha de la subasta y **< Volver al catálogo** regresa a la lista.

## Problemas frecuentes y mensajes de error

| Mensaje o síntoma | Causa | Solución |
| --- | --- | --- |
| “Correo o contraseña incorrectos” | Datos mal escritos | Revisa el correo y la contraseña; marca “Mostrar contraseña” para verla |
| Error al crear la cuenta por correo repetido | Ese correo ya tiene cuenta | Inicia sesión o usa otro correo |
| “Las contraseñas no coinciden” | La confirmación es distinta | Escríbela igual que la contraseña |
| “La imagen debe ser JPG, PNG o WebP” | Formato no admitido | Convierte la imagen a uno de esos formatos |
| “La imagen supera el máximo de 3 MB” | Archivo muy pesado | Reduce su tamaño o elige otra imagen |
| “El precio inicial mínimo es COP 1.000” | Precio muy bajo | Escribe 1000 o más, sin puntos |
| “Acceso denegado” | Entraste a una página que no corresponde a tu rol (por ejemplo, la bandeja de administración) | Vuelve al catálogo |
| “Subasta no disponible” | La subasta no existe o aún no es pública | Vuelve al catálogo |
| “Página no encontrada” | La dirección es incorrecta | Vuelve al catálogo |
| “El importe ya no alcanza el mínimo vigente...” | Otra oferta subió el mínimo mientras escribías | Revisa el precio y el historial y ofrece más |
| “Esta subasta ya terminó; no se aceptan más ofertas” | Llegaste después del cierre | Consulta el resultado |
| “Tu sesión venció. Vuelve a iniciar sesión” | La sesión caducó | Inicia sesión de nuevo |
| “No pudimos confirmar si tu oferta se registró...” | Se perdió la conexión al enviar | Actualiza la subasta y mira el historial antes de volver a ofertar; así evitas ofertar dos veces |
| “Sin sincronizar” en el tiempo restante | No se pudo actualizar la hora del servidor | Pulsa **Reintentar** |
| “Cierre pendiente” | El plazo venció y el cierre aún no se ejecuta | Espera unos segundos y pulsa **Comprobar resultado** |

Si el problema continúa, comunica al equipo del proyecto el mensaje exacto que ves y la hora en que ocurrió.
