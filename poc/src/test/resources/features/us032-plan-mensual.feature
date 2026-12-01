# language: es
@US032 @TS023 @US035 @sprint2 @db
Característica: US 032, US 035 y TS 023 · Plan mensual con aprobación idempotente
  Como persona con gastos registrados
  quiero revisar y aprobar un plan mensual propuesto por la IA
  para que los límites se apliquen una sola vez y me avisen al alcanzarlos

  Antecedentes:
    Dado un entorno con base de datos de prueba
    Y una persona con gastos de 580.00 en la categoría "Comida" (17) en 2026-11
    Y que Gemini propone un límite de 520.00 para la categoría 17

  Escenario: El borrador no aplica ningún límite hasta la aprobación
    Cuando la persona genera el plan de "2026-12"
    Entonces el plan queda en estado "DRAFT"
    Y no existe ningún límite mensual guardado

  Escenario: Editar el límite crea una nueva versión y una versión obsoleta no se aprueba
    Dado un plan generado para "2026-12"
    Cuando la persona edita el límite a 510.00
    Entonces el plan está en la versión 2
    Y aprobar la versión 1 se rechaza

  Escenario: Aprobar dos veces la misma versión aplica el límite una sola vez
    Dado un plan generado para "2026-12"
    Y el límite editado a 510.00
    Cuando la persona aprueba la versión 2 dos veces
    Entonces el plan queda en estado "ACTIVE"
    Y existe un solo límite mensual de 510.00
    Y la persona recibe un solo aviso de plan aplicado

  Escenario: Un gasto que alcanza el límite genera un solo aviso
    Dado un plan generado para "2026-12"
    Y el límite editado a 510.00
    Y la versión 2 aprobada
    Cuando se registra dos veces un gasto de 510.00 en la categoría 17
    Entonces se guarda un solo gasto seguido
    Y la persona recibe un solo aviso de límite alcanzado

  Escenario: Otra persona no puede ver el plan
    Dado un plan generado para "2026-12"
    Entonces otra persona no puede consultar el plan
