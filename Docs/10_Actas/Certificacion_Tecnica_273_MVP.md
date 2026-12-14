# Certificación técnica del MVP combinado · Sprints 1–3

14/12/2026 · Paso 273, consolidado en 274 · SubastaWeb

**Dictamen técnico favorable** para el contenido validado de los Sprints 1–3. E16 se acepta bajo D09. EN-12 y G3-02 quedan cerrados documentalmente en esta propuesta local. E21, la presentación independiente del resultado, sigue pendiente en el Sprint 4. No se emiten firmas de terceros ni se modifican hitos, tarjetas o PR remotos.

## Producto y alcance de la decisión

Supervisión aportó el enlace de [D09 en #133](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7695306970). En el paso 274 se verificaron por la API de GitHub el texto, el autor Joseber32 (PO-02), la incidencia y la fecha del comentario (14/12/2026, 10:21 UTC). También se verificó la [ratificación previa de D01–D08](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/133#issuecomment-7686711115). La descripción siguiente resume la decisión.

La aplicación no reintenta automáticamente una oferta tras un fallo de transporte. Si no obtiene una respuesta utilizable, no confirma el registro y pide actualizar la subasta. PO-02 acepta el riesgo de repeticiones internas del transporte del navegador. Se mantienen la implementación actual y D03, sin idempotencia adicional. La primera oferta puede haberse registrado aunque una segunda transmisión devuelva 409. El comprador debe comprobar precio e historial.

## Trazabilidad de aceptación

| Alcance | Referencias | Resultado |
|---|---|---|
| S1 · HU-01–04 | [Contrato](../../contratos/sprint-1.md), G1-01 y G1-02, T1-03–12 | Registro, sesiones, roles, publicación privada e imagen. Se preservan los controles de acceso y CSRF. |
| S2 · HU-05–09 | [Contrato](../../contratos/sprint-2.md), G2-01 y G2-02, T2-03–14, S2-F08, D04, D06 y D08 | FL04 verificado en navegador y PostgreSQL. Versión opcional y control si se aporta, edición persistida, restauración, sustitución exclusiva de imagen y reenvío. V7 conserva una imagen. |
| S3 · HU-10–13 | [Contrato](../../contratos/sprint-3.md), G3-01, [G3-02](Acta_G3-02_Escenarios_Negativos_Pujas.md), T3-03–18, S3-F09, D03 y D07–D09 | Mínimo vigente, privacidad del historial, concurrencia, cierre y ganador interno. V8 corrige la precisión del cálculo. EN-12 aceptado según D09. |
| S4 · HU-14 | [Contrato](../../contratos/sprint-4.md) | E21 queda fuera de esta certificación. El cierre interno no acredita la pantalla pública. |

Evidencia de G3-02, sección 3 del acta: [reconciliación de pujas, importes, reloj, acceso, privacidad y cierre](../../base-de-datos/migraciones/evidencia_Reconciliacion_Sprint3.txt), [concurrencia PostgreSQL con 20 clientes](../../base-de-datos/pruebas/evidencia_T3-17.txt), [cierre con y sin ganador e idempotencia del cierre](../../base-de-datos/pruebas/evidencia_T3-18.txt) y [presentación móvil emulada a 360 px](../../base-de-datos/migraciones/evidencia_T3_Bloque_C_Navegadores.txt). La cobertura móvil se basa en evidencia histórica emulada.

Se comprobó que [#8](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/8) está cerrada y enlaza el acta. [#65](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/65) y [#66](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/issues/66) pertenecen al hito Sprint 3 y sus comentarios referencian los resultados. Esto acredita la trazabilidad por enlace. No se afirma una carga de adjuntos independiente. #66, #52, #118 y el hito seguían abiertos durante la consulta. Los comentarios de #118 concuerdan con 409 para EN-03 y EN-04 y 422 para importes inválidos. El cierre documental local no sustituye la gestión de estas tarjetas.

## Resultados y límites

Los registros de 273 acreditan 147 pruebas estándar, 7 IT PostgreSQL (1 Bloque B y 6 del trigger) y 69 de frontend, en total 223 aprobadas sin omisiones. Compilación del frontend y empaquetado Maven offline satisfactorios. El recorrido inicial obtuvo 21/23. Tras aceptar E16 se contabilizan 22/23 por dictamen, con E21 pendiente. No se ejecutó otra ronda en 274.

[Anexo experimental](../../base-de-datos/migraciones/evidencia_EN12_Sprint3.txt). En 04 y 06 se observaron dos POST sobre sockets distintos con una sola invocación de fetch. La evidencia respalda una repetición inferior a esa capa, sin identificar el algoritmo de Chrome. El error final del supervisor PowerShell se conserva como limitación instrumental. Los diez registros SQL y la secuencia de finalización están disponibles.

| Evidencia 273 | SHA-256 |
|---|---|
| JAR offline de 52 943 422 bytes | F0BFD00421EB6B94E98F9F44023274E02978D0505CFDA6F0812E9B74C0A92C1B |
| Matriz experimental original | 74090B61EDA3BBF377E855B252526060F0D08A7923BB7C19901DB75B6AAF0CB5 |
| Eventos originales antes de filtrar metadatos de procesos | AB01D9E34C720C789F536A7A2DD0345DB32D73930A24CF6BD3D73C5ED34A4646 |

La base validada era c162443 más 46 rutas locales. La propuesta se preparó sobre main 453736b9304f9ec86ffdd34d618e7d5b9897bfa3. Los 14 cambios remotos afectan documentación, reglas de exclusión y material de BD del Sprint 4. No se ejecutaron sus scripts. Se preservan las aportaciones de [#130](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/pull/130) y [#126](https://github.com/jgiancarlogomez773-lang/SubastaWeb-AE-G-D/pull/126) mediante el candidato conjunto validado. La certificación no cubre cambios posteriores a esta comparación ni autoriza una publicación.
