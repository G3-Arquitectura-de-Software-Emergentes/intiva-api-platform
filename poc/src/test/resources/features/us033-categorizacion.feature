# language: es
@US033 @sprint2
Característica: US 033 · Categorización sugerida por IA
  Como persona que registra un gasto
  quiero que la IA sugiera una categoría
  para confirmarla antes de guardar el gasto

  Antecedentes:
    Dado que la persona tiene las categorías de gasto "Comida" (17) y "Transporte" (18)

  Escenario: La IA sugiere una categoría existente
    Dado que el modelo clasifica el gasto como la categoría 17
    Cuando la persona pide una sugerencia para "Almuerzo en el menú" por 12.50 PEN
    Entonces la respuesta tiene estado "SUGGESTED" y la categoría "Comida"
    Y no se guarda ningún dato hasta que la persona confirme

  Escenario: La IA devuelve una categoría que no pertenece a la persona
    Dado que el modelo clasifica el gasto como la categoría 999
    Cuando la persona pide una sugerencia para "Gasto raro" por 5.00 PEN
    Entonces la respuesta tiene estado "UNAVAILABLE" y no incluye categoría

  Esquema del escenario: Se rechazan solicitudes inválidas
    Cuando la persona pide una sugerencia para "<descripcion>" por <monto> <moneda>
    Entonces se rechaza la solicitud con el código <codigo>

    Ejemplos:
      | descripcion | monto | moneda | codigo |
      |             | 10.00 | PEN    | 400    |
      | Taxi        | 10.00 | USD    | 400    |
      | Taxi        | -5.00 | PEN    | 400    |
