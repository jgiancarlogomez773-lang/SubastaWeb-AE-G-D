# Informe consolidado de pruebas y estabilizacion

Fecha: 15/12/2026.

## Alcance

SubastaWeb, Sprints 1 a 4.
Integracion local: 3236a630cc3bf0491f4cf1dfafc7bc4574439e9d.

Las ejecuciones corresponden a distintas etapas de integracion.
No se suman como cobertura unica ni se atribuyen todas al HEAD final.

## Resultados tecnicos registrados

| Ejecucion | Resultado | Alcance |
| --- | --- | --- |
| 284.4 | 170 pruebas backend satisfactorias | Maven |
| 286.4.13 | 82 pruebas frontend satisfactorias | Vue |
| 285.2 | 69/69 | API real PostgreSQL |
| 285.3 | 19/19 | Navegador |
| 285.4.4.7 | 118 comprobaciones satisfactorias | Regresion SQL |
| 285.4.4.7 | 100/100 y 30/30 transacciones | Concurrencia y cierre |
| 285.4.5.7 | 20/20 controles en origen y restauracion | Integridad |
| 285.4.5.7 y 285.5 | 8 tablas comparadas | Restauracion |
| 286.4.4 | 15/15 | Recorrido integrado S1-S3 |
| 286.4.5 | 6/6 | Vencimiento y cierre real |
| 286.4.10 | 4/4 | Permisos de historial |
| 286.4.13 | 8/8 | Responsive y accesibilidad |

## Trazabilidad

- S1: registro, autenticacion, roles y solicitud privada.
- S2: moderacion, rechazo, edicion, sustitucion de imagen y reenvio.
- S3: pujas, conflictos, sincronizacion, concurrencia y cierre.
- S4: resultado publico, privacidad, accesibilidad, extras y restauracion.

## Limitaciones

- Las pruebas historicas se conservan como antecedentes.
- Las ejecuciones intermedias con fallos no se presentan como satisfactorias.
- Los fixtures de cierre no acreditan una aprobacion administrativa real.
- El respaldo PostgreSQL no incluye por si solo los archivos fisicos de imagen.
- La accesibilidad comprobada no equivale a una certificacion WCAG completa.
- Los manifiestos tecnicos identifican originales conservados localmente.
- La inclusion de HU-15 a HU-18 fue autorizada de forma condicionada.
- La aceptacion formal de Producto no se infiere de los resultados tecnicos.
- La integracion local no equivale a un merge en main.

## Evidencias

- INDICE_VISUAL.md: asociaciones de capturas con issues.
- manifest-capturas.csv: integridad SHA256 de las capturas.
- manifest-tecnico.csv: identificacion de resultados originales.
- resultados-navegador.csv: resultados recuperados de los archivos JSON.

## Verificacion final

- Paso 286.17: frontend 82/82 y compilacion correcta.
- Paso 286.18: backend 170/170, sin fallos, errores ni omitidos.
- Paso 286.19: historial mock 6/6, frontend 82/82 y compilacion correcta.
- Paso 287.1: incorporacion de la prueba permanente del historial mock.

El bloqueo inicial del JAR en Windows se resolvio compilando
una copia aislada del mismo commit, sin detener el servidor.

Las ejecuciones de navegador incluyen cuatro comprobaciones
fallidas en etapas intermedias. Se conservan sin alterar
los resultados originales. Las correcciones posteriores
se documentan por separado.

## Reconciliacion del PR 127

Se conserva la implementacion integrada de HU-14 y se
reconcilian las aportaciones del PR 127 relativas a:

- FormularioPuja.vue.
- router/index.js.
- services/pujas.js.
- DetalleSubastaView.vue.
- ResultadoSubasta.vue.

No se incorpora directamente la rama antigua porque existen
implementaciones posteriores de conflictos, recibos,
paginacion, cierre persistido y control de respuestas obsoletas.

El cierre administrativo del PR requiere comprobar la
integracion definitiva y documentar esta reconciliacion.

## Aceptacion

La evidencia tecnica no sustituye la validacion de Producto.
La aceptacion formal y el cierre de milestones se registraran
cuando se cumplan sus condiciones correspondientes.


## Regresion final consolidada

- Backend: 170/170 pruebas aprobadas.
- Frontend: 83/83 pruebas aprobadas.
- Historial mock: seis comprobaciones dirigidas aprobadas.
- Compilacion backend y frontend: correcta.
- Capturas seleccionadas: 76, verificadas por SHA-256.
- Resultados de navegador indeterminados: cero.

Las seis comprobaciones del historial mock estan incluidas
en la prueba permanente del frontend. No se contabilizan
como seis pruebas independientes adicionales.

Las ejecuciones historicas e intermedias no deben sumarse
como cobertura unica del producto.

Pendiente: integracion remota, publicacion en issues,
validacion de Producto y cierre formal.


## Certificacion complementaria movil - pasos 288.10 y 288.10.1

Sobre el contenido integrado mediante PR #139 se completo
el recorrido P0 a 360 x 800 px:

- Recorrido integral: 15/15.
- Vencimiento y cierre automatico: 6/6.
- Total complementario: 21/21.
- 24 capturas revisadas visualmente y verificadas por SHA256.

El intento integral inicial fallo por un selector de prueba
que localizaba un elemento oculto. El reintento corrigio
exclusivamente ese selector.

El recorrido integral y el vencimiento utilizaron subastas
ficticias distintas (14 y 13 respectivamente).

Consultar [evidencias moviles](movil/README.md) y
[resultados normalizados](movil/resultados-movil.csv).

Esta certificacion complementa las pruebas anteriores y
no constituye una firma formal de aceptacion.
