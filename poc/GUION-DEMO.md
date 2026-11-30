# Guion de la demo: plan mensual con IA

Duración objetivo: 4 a 5 minutos. Se graba en el emulador o en el celular con el Gateway levantado y una cuenta con gastos de los dos meses anteriores.

## Preparación (antes de grabar)

- Servicios arriba y `GET /health` en `ok`.
- Sesión iniciada con una cuenta que tenga una billetera en PEN, la categoría «Alimentación», gastos personales previos (algunos de hasta S/ 10) y una meta personal activa en PEN.
- Notificaciones permitidas si se muestra el push en un dispositivo real.

## Escenas

| # | Tiempo | Pantalla | Qué se hace | Qué se dice |
| --- | --- | --- | --- | --- |
| 1 | 0:00 | Inicio | Mostrar el saldo y las actividades recientes. | «Intiva ayuda a controlar gastos y ahorro. Hoy veremos cómo una IA prepara el plan del mes, pero la decisión final siempre es de la persona.» |
| 2 | 0:30 | Transacciones, nuevo gasto | Escribir la descripción «Menú del día» y pulsar **Sugerir categoría con IA**. Aceptar la sugerencia y guardar. | «La IA propone una categoría. Puedo aceptarla o cambiarla, y el gasto solo se registra cuando yo guardo. Queda marcado con (IA).» |
| 3 | 1:15 | Inicio, Agente · Plan mensual | Pulsar **Generar plan**. | «El agente lee un resumen de mis gastos de los últimos meses, sin datos sueltos, y propone un límite de gasto.» |
| 4 | 1:50 | Borrador del plan | Editar el límite, añadir un aporte previsto a la meta y un recordatorio. Guardar. | «Puedo ajustar el límite, planificar un aporte a una meta y programar un recordatorio. El aporte es solo una previsión: no mueve dinero.» |
| 5 | 2:40 | Borrador del plan | Pulsar **Aprobar**. Mostrar el estado de aplicación. | «Al aprobar se aplica de forma segura: si se repite el toque, el límite, el aporte y el recordatorio no se duplican.» |
| 6 | 3:15 | Límites | Abrir la pantalla de límites del mes y mostrar el consumo. | «Aquí veo el límite por categoría, lo gastado y lo que me queda.» |
| 7 | 3:40 | Transacciones | Registrar un gasto que cruce el límite. Abrir los avisos. | «Al cruzar el límite recibo un solo aviso, en la app y como notificación push.» |
| 8 | 4:15 | Cierre | Volver a Inicio. | «Una IA que propone, una persona que decide, y un sistema que no repite ni oculta nada.» |

## Si algo falla durante la grabación

- Si Gemini no devuelve una propuesta válida, la app avisa y se puede reintentar. Es un resultado normal; no se oculta.
- Si no llega el push, mostrar el aviso dentro de la app. El push exige el proyecto Firebase de producción y un dispositivo con token registrado.

## Material de apoyo para mostrar (opcional)

Salida de `python poc/verify_local_flow.py` con resultado `PASS`: doble aprobación sin duplicados, un solo aviso al cruzar el límite, meta ajena rechazada y versión obsoleta rechazada (409).
