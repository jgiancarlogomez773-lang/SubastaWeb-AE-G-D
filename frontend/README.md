# Frontend — Vue 3 + Vite

Responsables: D02, D03, D04 (diseño: D01).

Estructura prevista: `src/views`, `src/components`, `src/services`, `router`.
Las llamadas a la API usan el proxy `/api` del servidor de desarrollo (mismo origen en la demo).
Contratos de cada sprint: ver `../contratos/`.

## Ejecutar

```bash
cd frontend
npm install
npm run dev     # http://localhost:5173
npm test        # pruebas de guardas, validaciones y cliente de API
npm run build
```

### Datos simulados o API real

La API real está activa por defecto. Para usarla en desarrollo, sigue estos pasos.

1. Levanta el backend en `http://localhost:8080` (ver `../backend`).
2. Si tienes `frontend/.env.local`, comprueba que `VITE_USAR_MOCK=false`. El valor `true` activa la demo simulada.
3. Reinicia `npm run dev`. El proxy de Vite envía `/api` al backend, así que la cookie de sesión funciona en el mismo origen.

La sesión usa una cookie HttpOnly SameSite=Lax. Antes de cada escritura, incluido registro,
login y logout, el cliente obtiene un token con GET `/api/v1/auth/csrf` sin caché.
Envía el valor de `token` en `X-CSRF-TOKEN` con la misma sesión. El login rota
el token. Un fallo de transporte no provoca un reintento automático de la aplicación.

Para corregir una solicitud rechazada (FL04), PATCH `/api/v1/auctions/{id}` admite
JSON para los campos o multipart con la parte JSON `data` y una parte `image`.
El cliente envía `contentVersion` cuando está disponible. En PATCH y reenvío es
opcional y se comprueba si se recibe. Una versión obsoleta devuelve 409.
El servidor verifica propietario y estado. Una edición efectiva guardada cuenta
aunque después se restauren los valores anteriores (D04 y D06, #133).
El reenvío usa la versión devuelta por PATCH. Si el guardado fue confirmado pero
el reenvío falló, se puede solicitar de nuevo el reenvío sin repetir la modificación.
Tras recargar, GET `/api/v1/auctions/mine` devuelve `canResubmit` cuando la solicitud
está rechazada y la versión actual supera la rechazada. El servidor vuelve a
comprobar estado, propietario y versión bajo bloqueo al reenviar.

El servidor decodifica JPG, PNG y WebP de hasta 3 MiB. Como protección de memoria
limita cada dimensión a 16 384 píxeles y el área a 24 millones de píxeles.
Son límites técnicos de esta propuesta, pendientes de revisión de Producto.
