# language: es
@US034 @sprint2
Característica: US 034 · Asistente financiero y gastos hormiga
  Como persona que revisa sus finanzas
  quiero ver cuántos gastos pequeños hice en el mes y cuánto suman
  para decidir si ajusto un límite

  Escenario: Resumen de gastos hormiga del mes
    Dado que la persona tiene las categorías de gasto "Comida" (17) y "Transporte" (18)
    Y los gastos personales de 2026-11:
      | categoria | monto |
      | 17        | 8.50  |
      | 17        | 4.00  |
      | 18        | 10.00 |
      | 18        | 50.00 |
    Cuando la persona consulta el resumen financiero de "2026-11"
    Entonces se cuentan 3 gastos hormiga por un total de 22.50
    Y la categoría con mayor total es "Comida" con 12.50

  Escenario: Mes sin gastos
    Dado que la persona tiene las categorías de gasto "Comida" (17) y "Transporte" (18)
    Y no tiene gastos registrados
    Cuando la persona consulta el resumen financiero de "2026-11"
    Entonces se rechaza la consulta con el código 422

  Escenario: Mes con formato inválido
    Dado que la persona tiene las categorías de gasto "Comida" (17) y "Transporte" (18)
    Cuando la persona consulta el resumen financiero de "noviembre"
    Entonces se rechaza la consulta con el código 400
