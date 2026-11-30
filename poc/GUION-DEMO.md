# Guion de la demo: plan mensual con IA

Duración: unos 3 min 20 s con narración. Se graba en un celular real con la app de App Distribution y el Gateway en HTTPS, usando una cuenta nueva. La narración es voz sintética en español peruano (`es-PE-CamilaNeural`).

## Preparación (antes de grabar)

- Servicios arriba y `GET /health` en `ok`.
- Cuenta nueva sin movimientos (la app muestra una guía de bienvenida de 5 pasos).
- Notificaciones permitidas en el celular, para mostrar el push.
- El botón **Sugerir categoría con IA** solo se activa cuando ya hay un monto escrito.

## Escenas y narración

| # | Pantalla | Qué se hace | Narración |
| --- | --- | --- | --- |
| 1 | Inicio de sesión | Mostrar la pantalla de acceso. | «Hola. Esta es Intiva, una aplicación que ayuda a controlar los gastos y el ahorro. Hoy te muestro cómo una inteligencia artificial prepara el plan del mes, y cómo la decisión final siempre es de la persona.» |
| 2 | Guía de bienvenida | Registrar el primer ingreso: categoría Salario, S/ 3000. | «Entro con una cuenta nueva y la app me guía paso a paso. Registro mi primer ingreso: elijo la categoría Salario, escribo tres mil soles y confirmo.» |
| 3 | Inicio | Mostrar el ingreso registrado. | «Listo, el ingreso quedó registrado. Ahora voy a anotar un gasto pequeño.» |
| 4 | Nuevo gasto | «Menu del dia», S/ 8, Alimentación. | «Escribo la descripción, menú del día, pongo ocho soles y elijo la categoría Alimentación.» |
| 5 | Plan financiero | Pulsar **Generar plan**. | «Ahora viene lo importante: Intiva IA. Con mis gastos recientes, le pido que genere el plan del mes. El agente lee un resumen de lo que gasté, sin datos sueltos, y propone un límite de gasto.» |
| 6 | Borrador del plan | Subir el límite a S/ 12 y añadir un recordatorio de pago (5 de diciembre). | «Aquí propone diez soles para Alimentación. Pero es solo un borrador, y yo puedo ajustarlo. Lo subo a doce soles y programo un recordatorio de pago, por ejemplo, el alquiler, el cinco de diciembre. Nada se aplica todavía.» |
| 7 | Plan activo | Pulsar **Aprobar y aplicar plan**. | «Cuando estoy de acuerdo, apruebo y aplico el plan. Se aplica de forma segura: si se repite el toque, el límite y el recordatorio no se duplican.» |
| 8 | Avisos y push | Mostrar la notificación y el aviso dentro de la app. | «Y recibo el aviso, dentro de la app y también como notificación push en el celular: límite de Alimentación aplicado, doce soles.» |
| 9 | Inicio | Mostrar el saldo actualizado. | «El saldo se actualiza con mis movimientos: dos mil novecientos noventa y dos soles.» |
| 10 | Nuevo gasto con IA | «Cafe con leche», S/ 4. Pulsar **Sugerir categoría con IA** y usar la sugerencia. | «Registro otro gasto: un café con leche, cuatro soles. Aquí uso Sugerir categoría con IA. La IA propone Alimentación, pero yo decido si la uso, y el gasto no se guarda hasta que yo lo confirmo.» |
| 11 | Límites | Abrir Límites y pasar a diciembre. | «En la pantalla de límites veo el presupuesto del plan para diciembre: Alimentación, con un límite aprobado de doce soles, nada gastado todavía, y doce soles disponibles.» |
| 12 | Cierre | Volver a Inicio. | «Y las pruebas automáticas del sistema comprueban que, al cruzar un límite, el aviso llega una sola vez. Una IA que propone, una persona que decide, y un sistema que no repite ni oculta nada. Gracias.» |

## Pendiente de mostrar en vivo

- Un gasto que **cruce** el límite del plan, con su aviso único y su push. El límite es de diciembre, así que solo se puede probar a partir del 1 de diciembre. Hasta entonces el cierre se apoya en las pruebas automáticas.
- Un aporte previsto a una meta. La cuenta nueva no tiene metas.

## Si algo falla durante la grabación

- Si Gemini no devuelve una propuesta válida, la app avisa y se puede reintentar. Es un resultado normal; no se oculta.
- Si no llega el push, mostrar el aviso dentro de la app. El push exige el proyecto Firebase de producción y un dispositivo con token registrado.

## Material de apoyo para mostrar (opcional)

Salida de `python poc/verify_local_flow.py` con resultado `PASS`: doble aprobación sin duplicados, un solo aviso al cruzar el límite, meta ajena rechazada y versión obsoleta rechazada (409).
