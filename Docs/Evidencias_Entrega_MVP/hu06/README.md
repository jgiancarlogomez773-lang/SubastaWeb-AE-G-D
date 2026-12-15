# Evidencia dirigida HU-06

Fecha: 15/12/2026.

Paso de validación: 288.48.3.

Entorno: laboratorio aislado de SubastaWeb.

## Objetivo

Verificar que el propietario autenticado de una subasta ACTIVA no puede editarla.

## Resultado

- Subasta ID 4.
- Propietario ID 3, rol USER.
- Estado anterior: ACTIVA.
- HTTP PATCH: 409.
- Código: AUCTION_CONFLICT.
- Mensaje: Solo se pueden editar subastas en estado RECHAZADA.
- Estado posterior: ACTIVA.
- Campos preservados: 12/12.
- Resultado: PASS.

## Archivos

- [Estado anterior](antes.json).
- [Solicitud PATCH](solicitud.json).
- [Respuesta HTTP](respuesta.json).
- [Estado posterior](despues.json).
- [Comparación de campos](comparacion.csv).
- [Resultado consolidado](resultado.json).

## Trazabilidad

- [T2-04](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/34).
- [T2-10](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/40).
- [Contrato Sprint 2](../../../contratos/sprint-2.md).

La prueba complementa las regresiones anteriores y no sustituye una demostración académica formal.
