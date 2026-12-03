# PoC: plan mensual con IA

Esta prueba ejecuta AI Agent, Finances, Savings y Communications en procesos independientes, detrás de Spring Cloud Gateway. Los servicios comparten un artefacto Spring Boot para simplificar la compilación local, pero cada proceso activa solo su perfil y usa su propia base PostgreSQL. El backend anterior mantiene login, cuentas, categorías y registro manual mientras se migran esos contextos.

## Ejecutar en local

1. Instalar y arrancar [Docker Desktop](https://docs.docker.com/desktop/setup/install/windows-install/). Desde la raíz, ejecutar `pwsh -File poc/Initialize-LocalEnvironment.ps1` para crear `.env.poc` con claves locales distintas. Crear una [clave de Gemini](https://ai.google.dev/gemini-api/docs/api-key) y completar `GEMINI_API_KEY` en ese archivo. No copiar el archivo al repositorio ni pegar claves en el chat.
2. Ejecutar `docker compose --env-file .env.poc -f compose.poc.yml up --build`. El Gateway escucha en `127.0.0.1:8080`. Los demás servicios no publican puertos. El perfil local deja desactivados FCM y el uso de Cloudinary sin credenciales; la prueba utiliza correo y contraseña y avisos dentro de la app.
3. Consultar `GET /health`. En Android, el emulador usa `http://10.0.2.2:8080/api/v1/`. Entrar con una cuenta de prueba y registrar al menos un gasto personal en PEN, con una categoría activa, en alguno de los tres meses anteriores al plan.
4. En Inicio, abrir **Agente · Plan mensual**. Generar el borrador, editar el límite y, si deseas, añadir un aporte previsto y un recordatorio. Guarda los cambios y aprueba esa versión. Para probar el aporte, crea previamente una meta personal activa en PEN. Consultar el estado y el aviso: el outbox publica el evento después de la persistencia y Communications lo registra de forma asíncrona.
5. Probar la categorización en el registro de gastos personales. Si Gemini no devuelve una categoría válida, el usuario puede continuar manualmente.

Si el puerto 8080 ya está ocupado, define `INTIVA_GATEWAY_PORT=18080` en `.env.poc` y vuelve a ejecutar Compose. Compila Android con `./gradlew :app:assembleDebug -PintivaDebugGateway=http://10.0.2.2:18080/api/v1/` para usar ese puerto desde el emulador.

## Contrato

Todos los endpoints del Gateway requieren el token de la sesión para acceder a datos del agente y avisos. El servidor resuelve el titular a partir del token y nunca lo toma del cuerpo de la solicitud.

| Método y ruta | Solicitud | Respuesta |
| --- | --- | --- |
| POST /api/v1/category-suggestions | `description`, `amount`, `currency=PEN` | `SUGGESTED` con ID y nombre del catálogo activo, o `UNAVAILABLE`. No registra un gasto. |
| GET /api/v1/financial-insights?month=AAAA-MM | Mes | Cantidad y total de gastos de hasta S/ 10 y `categories` con `categoryId`, `label` y `total`. |
| POST /api/v1/monthly-plans | `month` y `expectedIncome` opcional en PEN | Borrador con ID, versión, explicación, ingreso declarado y propuesta de límite. |
| GET /api/v1/planning-goals | — | Metas personales activas en PEN. |
| PATCH /api/v1/monthly-plans/{id} | `version`, `proposedLimit` y, opcionalmente, `goalId` con `contribution`, o `reminderDate` con `reminderLabel` | Borrador con nueva versión, o 409 si la versión no coincide. |
| POST /api/v1/monthly-plans/{id}/approve | `version` | Estado de aplicación. Repetir la aprobación de la misma versión es seguro. |
| POST /api/v1/monthly-plans/{id}/discard | `version` | Estado `DISCARDED` para un borrador propio. Repetir el descarte es seguro. Un plan aplicado o en aplicación devuelve 409. |
| GET /api/v1/plan-limits?month=AAAA-MM | Mes | Límites del titular con `planId`, `month`, `categoryId`, `categoryLabel`, `amount`, `spent`, `remaining` y `currency`. |
| GET /api/v1/monthly-plans/{id} | — | Estado y resultado del límite. |
| GET /api/v1/plan-notifications | — | Avisos del titular, cada uno con el ID del plan. |

El agente usa una herramienta de lectura con proyecciones agregadas y valida la salida de Gemini. La aprobación de Android ejecuta la operación de escritura determinista, mediante la API privada de Finances. La clave del servicio no se distribuye al cliente. El guardado y el outbox quedan en la misma transacción; la publicación espera confirmación y Communications descarta duplicados por ID.

La PoC persiste un límite mensual por categoría en Finances. Android consulta estos presupuestos mediante /plan-limits y permite elegir el mes en la pantalla de límites. El consumo corresponde a gastos personales nuevos enviados por el puente. Savings registra aportes previstos asociados a una meta personal, sin modificar el saldo ni contabilizar un aporte real. Communications programa recordatorios en la zona de Lima y crea un aviso al vencer. El puente de transacciones del backend anterior reenvía gastos personales nuevos en PEN; Finances evita procesarlos dos veces y emite un aviso al alcanzar el límite. El seguimiento no importa ni recalcula gastos anteriores, ediciones o anulaciones. Los avisos se consultan en la app. El envío push por FCM se habilita con la configuración indicada más abajo. La generación automática de un nuevo plan al cierre queda pendiente. La proyección lee gastos personales autorizados del backend anterior hasta extraer Analytics.

## Pruebas

`mvn -f poc/pom.xml test` compila el módulo. Para ejecutar la prueba de persistencia, definir `INTIVA_TEST_DB` con una URL JDBC de una base PostgreSQL exclusiva para pruebas, y `INTIVA_TEST_DB_USER` y `INTIVA_TEST_DB_PASSWORD`. La prueba simula pérdida de confirmación después de guardar y una entrega repetida al consumidor, sin llamar a Gemini ni requerir RabbitMQ.


## Configuración de Android y publicación

- En el proyecto Firebase de Intiva, registrar o seleccionar `com.resolum.intiva` y descargar [google-services.json](https://firebase.google.com/docs/android/setup). Colocarlo en `app/` del repositorio móvil. Para local, usar el emulador y compilar `assembleDebug`.
- Para distribuir una versión, configurar la variable `INTIVA_GATEWAY_URL` con la dirección HTTPS del Gateway y los secretos de firma y Firebase ya referenciados por el workflow de App Distribution. La aplicación debe pasar primero la prueba local.
- El entorno publicado del equipo utiliza una VM existente de **AWS**, Docker Compose, PostgreSQL, RabbitMQ y Redis; Caddy termina HTTPS y reenvía al Gateway. La actualización de la VM queda a cargo del responsable de infraestructura. Conservar los volúmenes y configurar los secretos fuera de Git. Azure fue una alternativa de diseño anterior y no es un requisito para esta entrega. Este documento no aprovisiona recursos ni ejecuta despliegues.
- Si ya existe un volumen de la versión anterior de la PoC, el script de inicialización del contenedor no vuelve a ejecutarse. Provisionar `savings_db` y su rol en ese servidor antes de iniciar Savings, o usar un volumen nuevo para pruebas. No borrar el volumen anterior para actualizar.

Para verificar localmente: confirmar que repetir la aprobación no duplica límite, aporte ni recordatorio; registrar un gasto nuevo que cruce el límite y comprobar un solo aviso; probar además una meta que no pertenezca al usuario y un plan con versión obsoleta.

## Modelo Gemini y actualización del despliegue en AWS

El modelo por defecto es `gemini-3.1-flash-lite`, con identificador fijo, sin alias `latest` ni sufijo `preview`. Compose, el inicializador, la plantilla de entorno y el fallback de Java usan el mismo valor. Se puede sobrescribir mediante `GEMINI_MODEL` para una versión fija validada con la cuenta de despliegue.

Un `.env.poc` existente conserva sus valores: actualizar explícitamente `GEMINI_MODEL=gemini-3.1-flash-lite` si todavía contiene el modelo anterior. No regenerar el archivo, porque contiene las credenciales de las bases y otros servicios. Después de integrar el PR, actualizar la VM desde `main` y reconstruir:

```bash
git switch main
git pull --ff-only origin main
docker compose --env-file .env.poc -f compose.poc.yml up -d --build
python3 poc/verify_local_flow.py --gateway http://127.0.0.1:8080 --compose-project intiva-poc --restart-broker
```

Usar el puerto y el nombre de proyecto Compose que ya tenga la VM; conservar ese nombre mantiene los volúmenes existentes. La comprobación interrumpe brevemente RabbitMQ y debe ejecutarse durante la validación coordinada del despliegue.

Para habilitar el push en la VM, transferir por un canal privado el JSON de cuenta de servicio de Firebase Admin del proyecto **Intiva Emergentes** (`intiva-emergentes`). No es el `google-services.json` de Android. Configurar en el entorno del servidor `INTIVA_PLAN_PUSH_ENABLED=true`, `FIREBASE_PROJECT_ID=intiva-emergentes` y `FIREBASE_CREDENTIALS_BASE64` con la codificación Base64 del archivo JSON completo. El helper `Configure-FirebasePush.ps1` realiza esta configuración donde esté disponible PowerShell. Recrear `legacy` y `communications` después de cambiar estas variables. Mantener el JSON y `.env.poc` fuera de Git y con permisos restringidos. La verificación del flujo backend no confirma por sí sola la recepción push: hace falta una sesión móvil con token de dispositivo registrado.

Esta migración no cambia el esquema, los usuarios ni los datos de PostgreSQL, ni las claves de Gemini/RabbitMQ. No se deben regenerar las contraseñas ni eliminar los volúmenes. El APK nuevo conserva `com.resolum.intiva`, usa la configuración Android del proyecto nuevo y vuelve a registrar su token al iniciar sesión. Los tokens antiguos pueden devolver `SENDER_ID_MISMATCH`; tanto el puente de planes como el proveedor general desactivan esos registros y los no registrados, conservando los datos del usuario. Los fallos transitorios mantienen el token activo y, en el puente de planes, el aviso pendiente de reintento. La VM debe desplegar este código además de actualizar sus variables; el cambio local no modifica AWS automáticamente.

## Contratos de integración con Android

El descarte usa `POST /api/v1/monthly-plans/{id}/discard` con la versión vigente. La transición solo acepta borradores del titular y devuelve `DISCARDED`; una aprobación o edición posterior se rechaza con 409. El Gateway mantiene las rutas internas fuera del acceso de la app.

La pantalla de presupuestos consulta `GET /api/v1/plan-limits?month=AAAA-MM`. El servidor obtiene el titular de la sesión. Una persona sin límites en ese mes recibe una lista vacía. Los importes `spent` y `remaining` corresponden al seguimiento de gastos personales nuevos en PEN del puente.

`financial-insights.categories` contiene el desglose de los gastos de hasta S/ 10, con el mismo alcance que `smallExpenseTotal`. Las categorías históricas que ya no están activas conservan su ID y una etiqueta de respaldo.

El registro de transacciones acepta `aiCategorized` opcional. Android lo envía al aceptar una sugerencia y lo limpia si la persona cambia la categoría manualmente. Las respuestas individuales y agrupadas devuelven el indicador para mostrar «(IA)». Los registros anteriores se interpretan como manuales.

`expectedIncome` es un importe opcional en PEN declarado por el usuario al generar el plan. Se valida, se guarda y se envía a Gemini como contexto para limitar la propuesta. El modelo sigue usando el historial autorizado de gastos. Este dato representa una previsión y no crea ingresos ni cambia el saldo.

## Envío push de los avisos del plan

Communications conserva cada aviso en `plan_notices`. Cuando se habilita el push, un publicador llama a la ruta privada `/internal/plan-push` del backend anterior. Ese puente reutiliza los dispositivos activos y la configuración Firebase del legacy. Cada envío confirmado deja un recibo por evento y token. Los tokens que Firebase marca como no registrados se desactivan.

Configurar la cuenta de servicio de Firebase localmente con:

```powershell
pwsh -File poc/Configure-FirebasePush.ps1 -ServiceAccountPath "C:/ruta/intiva-adminsdk.json"
docker compose --env-file .env.poc -f compose.poc.yml up -d --build legacy communications
```

El helper guarda `INTIVA_PLAN_PUSH_ENABLED=true`, `FIREBASE_PROJECT_ID` y `FIREBASE_CREDENTIALS_BASE64` en el archivo local de entorno. La app debe registrar su token en una sesión y tener permiso para mostrar notificaciones.

Los errores de Firebase y la ausencia de dispositivos conservan el aviso para reintentar después de 60 segundos. La entrega externa es al menos una vez. Los recibos evitan repetir envíos confirmados y el identificador estable del evento agrupa un reenvío en la misma notificación de Android. El intervalo entre enviar a FCM y guardar el recibo puede producir un reenvío si el proceso se interrumpe.

## Verificación del frente backend

Con el entorno de demostración levantado y Python 3 instalado:

```powershell
python poc/verify_local_flow.py --gateway http://127.0.0.1:8080 --compose-project intiva-poc --restart-broker
```

El script crea usuarios y datos de prueba. Comprueba ingresos previstos, descarte, versiones obsoletas, aislamiento entre titulares, metadatos IA, barras por categoría y lectura del límite. Detiene solo el RabbitMQ del proyecto elegido, aprueba con el broker detenido, confirma el evento pendiente y lo reinicia. Después espera los avisos de aplicación, límite alcanzado y recordatorio del día de Lima. El bloque `finally` reinicia el broker también ante un fallo.

Las pruebas de `PlanPushControllerTest` simulan Firebase para comprobar autenticación, recibos y tokens inválidos. `PlanPushDeliveryTest` usa PostgreSQL y un servidor HTTP de prueba para comprobar los reintentos. Verificar la recepción en un celular requiere ejecutar la prueba con una cuenta de servicio válida y un dispositivo registrado.

### Resultado local del 26 de noviembre de 2026

El recorrido `verify_local_flow.py --gateway http://127.0.0.1:18080 --compose-project intiva-tb2 --restart-broker` terminó en `PASS` contra los servicios Docker y Gemini reales. Se verificaron el descarte repetido, el aislamiento entre usuarios, las versiones obsoletas, los ingresos previstos, el desglose por categoría y la marca IA persistida. Aprobar dos veces con RabbitMQ detenido dejó un solo límite, aporte previsto y recordatorio; al reiniciarlo se publicaron los eventos pendientes sin duplicar avisos. El límite de S/ 60.25 quedó consultable y un gasto nuevo de S/ 62 dejó S/ -1.75 restantes y un solo aviso. El recordatorio del día de Lima también se entregó al buzón del plan.

Pasaron las tres pruebas del módulo PoC con PostgreSQL de prueba y las cinco pruebas nuevas del backend anterior (`PlanPushControllerTest` y `TransactionAiCategorizationTest`). El APK debug también compiló. Posteriormente se corrigieron los tres fallos detectados en `TransactionTests`: el caso de propietario inválido usaba un ID válido y los casos de edición no preparaban la fecha de auditoría; además, restar días sin asignar el resultado no modificaba la fecha. El constructor ahora rechaza propietarios nulos o no positivos y los tests preparan fechas recientes o de hace cuatro días. La ejecución conjunta de esas tres clases terminó con 17 pruebas aprobadas, sin fallos ni errores; no representa una ejecución de toda la suite del repositorio.

La cuenta de servicio Firebase quedó configurada solo en el entorno local ignorado por Git y se comprobó su autenticación. La recepción de una notificación en un Android físico continúa sin verificarse; los reintentos y los recibos de envío sí tienen pruebas automatizadas. El despliegue público y la distribución del APK corresponden a los otros frentes.
