# Referencia de la API

Endpoints principales del backend. Todos (salvo `/api/auth/login`, `/api/health` y `/api/demo/acceso`, que solo existe con el perfil demo) piden un token JWT en `Authorization: Bearer <token>`.

---

## Módulos implementados

- Autenticación con JWT
- Empresas
- Roles
- Usuarios
- Trabajadores
- Conceptos de planilla
- Periodos de planilla
- Detalles de planilla
- Generación automática de planilla
- Cierre y bloqueo de planilla
- Boleta individual PDF
- Reporte general PDF
- Reporte general Excel
- Auditoría de acciones
- Dashboard de planillas

---

## Autenticación

```http
POST /api/auth/login
```

Ejemplo de login:

```json
{
  "email": "usuario@empresa.com",
  "password": "tu-contraseña"
}
```

### Códigos de error de acceso

Todos responden JSON con `status`, `error`, `message`, `path` y `timestamp`.

| Código | Cuándo |
|---|---|
| `401` | No hay sesión válida: sin token, token vencido o inválido, emitido antes de un cambio de contraseña, usuario desactivado o empresa suspendida. Hay que volver a iniciar sesión. |
| `403` | Hay sesión, pero el rol no puede usar esa ruta, o el dato es de otra empresa. También `DEBE_CAMBIAR_PASSWORD`. |
| `404` | Con sesión válida, la ruta o el registro no existe. Sin sesión, una ruta inexistente responde 401 (no se revela qué rutas existen). |

---

## Mi cuenta

```http
PUT /api/cuenta/password   # {"passwordActual": "...", "passwordNueva": "..."}  → {"token": "...", "mensaje": "..."}
```

Cualquier usuario conectado. Seguridad:

- Exige la contraseña actual. Tras 5 fallos en 15 minutos se bloquea 15 minutos (contador en memoria, por instancia).
- Política para **toda** contraseña que se guarda (alta de usuario, alta de empresa, restablecimiento y cambio propio):
  10 caracteres o más, máximo 72 bytes (límite de BCrypt), letras y números, sin espacios en los extremos,
  sin caracteres de control, sin el nombre ni el email del usuario y fuera de una lista de contraseñas comunes.
- Cierra las demás sesiones: los JWT emitidos antes del cambio dejan de valer (`usuario.password_cambiado_at`).
  La respuesta trae un token nuevo para la sesión actual.
- Queda en la auditoría como `CAMBIAR_MI_PASSWORD`, sin la contraseña.
- Las cuentas públicas de la demo no se pueden cambiar.

**Cambio obligatorio.** Si la contraseña la asignó otra persona (alta de usuario, alta de empresa o
restablecimiento), `login` devuelve `debeCambiarPassword: true` y el servidor responde
`403 {"error": "DEBE_CAMBIAR_PASSWORD"}` a todo lo que no sea `/api/cuenta/password` hasta que la cambie.
Restablecer la contraseña de alguien también cierra sus sesiones abiertas.

**Límite de intentos del login** (`429 Too Many Requests` con cabecera `Retry-After`):

- Por cuenta: 10 fallos en 15 minutos bloquean ese email desde cualquier IP. Un email inexistente se cuenta igual,
  así el bloqueo no revela qué cuentas existen. Las cuentas públicas de la demo no se bloquean por cuenta
  (su contraseña es pública; bloquearlas solo permitiría dejar la demo inutilizable).
- Por IP: 30 fallos en 15 minutos bloquean esa IP para cualquier email. La IP se toma de `CF-Connecting-IP`,
  luego del primer valor de `X-Forwarded-For` y, si no hay, de la conexión.
- Mientras está bloqueado no se revisa la contraseña. Un ingreso correcto limpia el contador de la cuenta,
  no el de la IP. Contadores en memoria, con un tope de 50.000 claves.

**Login.** El email se compara en minúsculas y sin espacios. Una contraseña de más de 72 bytes responde
"Credenciales incorrectas" (antes era un error 500), y un email inexistente tarda lo mismo que uno existente.

**Errores de entrada.** JSON mal formado, tipos o parámetros incorrectos → 400; método no permitido → 405;
tipo de contenido no JSON → 415; dato rechazado por la base de datos → 409, sin detalles SQL.

**Base de datos (V35).** `usuario.email` en minúsculas y sin espacios, único sin distinguir mayúsculas;
`estado` solo `ACTIVO` o `INACTIVO`; nombres y apellidos no vacíos.

---

## Plataforma (empresas clientes)

Solo SUPER_ADMIN. La empresa del propio operador no aparece en la lista.

```http
GET   /api/plataforma/empresas
POST  /api/plataforma/empresas
PATCH /api/plataforma/empresas/{id}/estado
PATCH /api/plataforma/empresas/{id}/pago
```

`GET` devuelve `{ "empresas": [...], "maxEmpresas": 11 }` (`maxEmpresas` es `null` si no hay tope). Cada empresa trae RUC, razón social, régimen, estado, trabajadores activos, usuarios, email del primer administrador y `protegida`.

`POST` crea la empresa y su primer administrador (rol ADMIN_EMPRESA) en una sola operación:

```json
{
  "ruc": "20555666777",
  "razonSocial": "TEXTILES DEL SUR S.A.C.",
  "nombreComercial": "Textiles del Sur",
  "regimenLaboral": "PEQUENA_EMPRESA",
  "adminNombres": "Carla",
  "adminApellidos": "Ruiz",
  "adminEmail": "admin@textiles.pe",
  "adminPassword": "minimo-10-caracteres"
}
```

`PATCH` recibe `{ "estado": "SUSPENDIDA" }` o `{ "estado": "ACTIVA" }`. Con la empresa suspendida, sus usuarios no pueden iniciar sesión y las sesiones abiertas reciben 401. Los datos no se borran. No se puede suspender la empresa del operador ni una empresa protegida.

| Propiedad | Default | Uso |
|---|---|---|
| `app.plataforma.max-empresas` (`PLATAFORMA_MAX_EMPRESAS`) | `0` (sin tope) | Máximo de empresas clientes |
| `app.plataforma.rucs-protegidos` | vacío | RUCs que no se pueden suspender |
| `app.plataforma.permitir-crear-super-admin` | `true` | `false` impide crear SUPER_ADMIN por la API |

### Suscripción y corte por falta de pago

Cada empresa tiene una fecha `pagadoHasta` (último día pagado). Una empresa nueva empieza con 30 días de prueba; el operador registra cada pago con `PATCH /api/plataforma/empresas/{id}/pago` y `{ "pagadoHasta": "2027-02-28" }` (`null` quita el control de pago). La empresa del operador, las protegidas y las que existían antes de esta función no tienen fecha y nunca vencen.

El estado se calcula con la fecha de hoy en Lima:

| Estado | Cuándo | Efecto |
|---|---|---|
| `SIN_CONTROL` | sin fecha | ninguno |
| `AL_DIA` | faltan 7 días o más | ninguno |
| `POR_VENCER` | faltan menos de 7 días | aviso en la aplicación |
| `EN_GRACIA` | venció hace 5 días o menos | aviso; sigue con acceso completo |
| `SOLO_LECTURA` | pasada la gracia | puede consultar y descargar todo; cualquier `POST/PUT/PATCH/DELETE` responde 403 `SUSCRIPCION_VENCIDA` (salvo cambiar la propia contraseña) |

El corte nunca bloquea la consulta: el cliente debe poder ver y descargar sus planillas y boletas pasadas. Suspender la empresa por completo sigue siendo una decisión manual del operador. Al registrar el pago, el acceso se restablece en la siguiente petición, sin volver a iniciar sesión.

`GET /api/suscripcion` (cualquier usuario autenticado) devuelve el estado de su empresa:

```json
{ "estado": "POR_VENCER", "pagadoHasta": "2027-01-18", "diasRestantes": 3,
  "soloLecturaDesde": "2027-01-24", "mensaje": "Tu suscripción vence el 18/01/2027 (en 3 días). ..." }
```

| Propiedad | Default |
|---|---|
| `app.suscripcion.dias-aviso` | `7` |
| `app.suscripcion.dias-gracia` | `5` |
| `app.suscripcion.dias-prueba` | `30` |

#### Avisos por correo

Cada hora (mientras el servidor está despierto) se revisan las empresas con fecha de pago. A los administradores activos de cada empresa les llega **un** correo cuando pasa a `POR_VENCER`, otro al vencer (`EN_GRACIA`) y otro al pasar a `SOLO_LECTURA`. Cada aviso se registra en `aviso_suscripcion` (empresa, tipo y fecha "pagado hasta"), así no se repite tras un reinicio; al renovar el pago, el ciclo empieza de nuevo. Si el proveedor falla, el aviso se reintenta en la siguiente revisión. Si el servidor estuvo dormido el día exacto, el aviso sale en la siguiente revisión según el estado de ese momento.

El envío usa la API HTTPS de [Brevo](https://www.brevo.com) (no SMTP). Sin clave o sin remitente no se envía nada.

| Variable | Uso |
|---|---|
| `BREVO_API_KEY` | Clave de la API de Brevo (solo en las variables de Render, nunca en el repositorio) |
| `CORREO_REMITENTE` | Email remitente, verificado en Brevo |
| `CORREO_HABILITADO` | `true` por defecto; en el perfil `demo` es `false` (las empresas de prueba suelen tener emails inventados) |

---

## Empresas

```http
GET /api/empresas
GET /api/empresas/{id}
POST /api/empresas
PUT /api/empresas/{id}
DELETE /api/empresas/{id}
```

Permisos:

- SUPER_ADMIN
- ADMIN_EMPRESA

### Horario semanal

```http
GET    /api/empresas/{id}/horario
PUT    /api/empresas/{id}/horario
DELETE /api/empresas/{id}/horario/versiones/{vigenteDesde}
```

Jornada (horas) y refrigerio (minutos) de cada día, de lunes (1) a domingo (7).
Una jornada de 0 horas es día de descanso. Si la empresa no lo configuró se usa
lunes a sábado 8 h con 60 min de refrigerio y domingo de descanso.

```json
{
  "dias": [
    { "diaSemana": 1, "horasJornada": 9, "minutosRefrigerio": 60 },
    { "diaSemana": 6, "horasJornada": 3, "minutosRefrigerio": 0 },
    { "diaSemana": 7, "horasJornada": 0, "minutosRefrigerio": 0 }
  ]
}
```

(el PUT exige los 7 días).

**Historial con fecha de vigencia.** Cada cambio es una versión que rige desde `vigenteDesde`, y cada
asistencia se calcula con la versión que regía en su fecha: editar una asistencia antigua no usa el
horario de hoy.

- Sin `vigenteDesde`, el cambio rige desde hoy. El primer horario de la empresa rige desde lo más antiguo
  posible, para que también valga en las asistencias ya registradas o importadas.
- Se puede poner una fecha pasada, pero no dentro de una planilla cerrada: sus horas ya se pagaron con el
  horario de entonces. `vigenciaMinima` indica el primer día permitido (null = sin límite).
- Se puede programar un cambio hasta con 12 meses de anticipación. Mientras no empiece se cancela con el
  `DELETE`; uno que ya empezó se corrige guardando otra versión.
- Guardar de nuevo con la misma fecha reemplaza esa versión.

La respuesta trae el horario que rige hoy (`dias`, `horasSemanales`, `vigenteDesde`, donde null = desde el
inicio), `personalizado`, `advertencia` cuando la suma pasa de 48 horas, `hoy` (la fecha en Perú, para no depender
de la zona horaria del navegador) y `versiones`: el historial con
`vigenteDesde`, `vigenteHasta`, `estado` (`ANTERIOR`, `VIGENTE` o `PROGRAMADO`), `porDefecto`, `horasSemanales`
y `dias`.

Al guardar o cancelar, las asistencias de las fechas que cubre esa versión se recalculan
(`asistenciasRecalculadas` dice cuántas cambiaron). Si ya se calculó la planilla abierta de esas fechas,
hay que volver a calcularla. Además, si un día libre a cambio (`fechaDescansoSustitutorio`) desde la vigencia
cae en un día que el nuevo horario deja como descanso, se quita (ya no compensa nada) y el día trabajado
vuelve a pagarse con la sobretasa del 100 %. La respuesta lo lista en `descansosQuitados`.

Las horas extra de asistencia se calculan con este horario: horas trabajadas
(salida − entrada − refrigerio del día) menos la jornada de ese día. Lo trabajado
en un día de descanso no es hora extra: se guarda en `horasDescanso` y la planilla
mensual lo paga con el concepto `TRABAJO_DESCANSO` (PLAME 0107) con sobretasa del
100 % (D.Leg. 713, art. 3; parámetro `DESCANSO_SOBRETASA`): horas × valor hora × 2,
con valor hora = remuneración / 30 / jornada diaria. Paga AFP/ONP, EsSalud y renta
de quinta. Si el trabajador recibió otro día de descanso a cambio (descanso
sustitutorio), se indica en la asistencia con `fechaDescansoSustitutorio`: esas horas
quedan registradas pero no se pagan con sobretasa. Reglas:

- Solo si ese día hubo horas en descanso o feriado, y en una fecha distinta.
- **Descanso semanal trabajado:** el día libre va en la misma semana, de lunes a domingo
  (art. 3: "sin sustituirlo por otro día en la misma semana"). Si el día era a la vez
  descanso y feriado, se aplica esta regla.
- **Feriado trabajado:** la ley no fija plazo (art. 9); el sistema acepta hasta 90 días
  antes o después para evitar errores de fecha.
- El día libre debe ser laborable (no otro día de descanso ni un feriado), sin horas
  trabajadas registradas, y compensa un solo día trabajado (índice único en la base, V36).
- Si ese día libre se vuelve feriado después, se quita y vuelve el recargo del 100 %.

**Trabajadores exceptuados** (D.S. 012-92-TR, art. 5): campo `excepcionDescanso` del trabajador
(`FAMILIAR`, `DIRECCION`, `SIN_FISCALIZACION`, `PARTICIPACION_TARIFA`; vacío = régimen normal).
Lo que trabajan en su descanso semanal no lleva `TRABAJO_DESCANSO`. Los feriados sí se pagan, aunque
coincidan con su descanso: el art. 5 solo habla del descanso semanal. La asistencia devuelve
`descansoExceptuado: true` en esos días.

**Fuera de la jornada máxima** (sin horas extra): campo `exclusionJornada` del trabajador
(`DIRECCION`, `CONFIANZA`, `SIN_FISCALIZACION`, `INTERMITENTE`; vacío = jornada normal).
D.S. 007-2002-TR, art. 5 y D.S. 008-2002-TR, arts. 10-11. Sus horas extra no entran a la planilla,
al PLAME ni a la boleta. El personal de confianza solo se excluye si no tiene control efectivo de su
horario. Es independiente de `excepcionDescanso`: cada uno tiene su propia base legal.

**Auditoría de datos de pago**: al crear o editar un trabajador, si cambia el sueldo, la asignación familiar,
la pensión, `excepcionDescanso` o `exclusionJornada`, se guarda `CAMBIAR_DATOS_PAGO` (categoría `trabajadores`)
con el antes y el después. También cuentan la fecha de ingreso y la de cese, porque definen la
liquidación. Una edición que no toca esos datos no genera registro. La baja (`DAR_DE_BAJA_TRABAJADOR`)
y la reactivación (`REACTIVAR_TRABAJADOR`) también quedan, en la misma categoría.

`GET /api/trabajadores/{id}/planillas-cerradas`: planillas cerradas en las que aparece el trabajador
(`periodoId`, `nombre`, `tipo`, `fechaFin`), de la más reciente a la más antigua. El formulario avisa si se cambia
la fecha de ingreso de alguien que ya tiene planillas cerradas, porque esas planillas no se recalculan. Si se cambia
igual, la auditoría lo registra: `(ya tenía N planillas cerradas, que no se recalculan)`.

### Feriados

```http
GET    /api/empresas/{id}/feriados?anio=2026
POST   /api/empresas/{id}/feriados
DELETE /api/empresas/{id}/feriados/{feriadoId}
```

Los feriados nacionales de 2026 y 2027 vienen cargados (`nacional: true`, fuente
gob.pe/feriados) y no se pueden borrar. Cada empresa agrega los suyos (regionales o
locales) con `{ "fecha": "2026-10-18", "nombre": "Aniversario de la ciudad" }`.

Un feriado cuenta como día con jornada 0: lo trabajado ese día va a `horasDescanso`
y se paga con `TRABAJO_DESCANSO` al 100 % (D.Leg. 713, art. 9). Los "días no
laborables" decretados no son feriados (se compensan) y no deben registrarse aquí.
Al agregar o borrar un feriado se recalculan las asistencias ya registradas en esa
fecha; la respuesta trae `asistenciasRecalculadas`. Si la planilla del mes ya estaba
calculada, hay que volver a calcularla.

---

## Usuarios

```http
GET   /api/usuarios                 # usuarios de la empresa del usuario conectado
GET   /api/usuarios/{id}
POST  /api/usuarios                 # alta (contraseña de 10 a 72 caracteres)
PUT   /api/usuarios/{id}            # nombres, apellidos y rol (el email no cambia)
PATCH /api/usuarios/{id}/estado     # {"estado": "ACTIVO" | "INACTIVO"}
PUT   /api/usuarios/{id}/password   # el administrador asigna una contraseña nueva
```

Permisos:

- SUPER_ADMIN
- ADMIN_EMPRESA

Reglas:

- Un ADMIN_EMPRESA asigna los roles ADMIN_EMPRESA, RRHH y CONTADOR. SUPER_ADMIN no.
- Nadie se desactiva ni se cambia el rol a sí mismo.
- Cada empresa conserva siempre al menos un ADMIN_EMPRESA activo.
- Un usuario desactivado no puede ingresar y su sesión abierta deja de funcionar (401).
- Cada cambio queda en la auditoría de la empresa: CREAR_USUARIO, ACTUALIZAR_USUARIO, CAMBIAR_ROL_USUARIO,
  DESACTIVAR_USUARIO, ACTIVAR_USUARIO y RESTABLECER_PASSWORD (sin la contraseña, solo quién la cambió).
- En la demo, las cuentas públicas (`app.usuarios.protegidos`) no se desactivan ni cambian de rol o contraseña,
  y cada empresa tiene un tope de usuarios (`app.usuarios.max-por-empresa`, 15).

---

## Trabajadores

```http
GET /api/trabajadores
GET /api/trabajadores/{id}
POST /api/trabajadores
PUT /api/trabajadores/{id}
DELETE /api/trabajadores/{id}
```

Permisos:

- SUPER_ADMIN
- ADMIN_EMPRESA
- RRHH

---

### Vacaciones

GET/POST `/api/trabajadores/{trabajadorId}/vacaciones` · DELETE `/api/trabajadores/{trabajadorId}/vacaciones/{vacacionId}`

En el régimen general, al registrar se valida el fraccionamiento (D.S. 002-2019-TR, art. 8). De los 30 días de cada año de servicio, debe quedar posible un bloque de 15 días seguidos, o dos tramos de al menos 7 y 8 días. El resto se puede tomar en tramos de 1 día o más, y el orden es libre. Si un periodo deja ese bloque imposible con los días que quedan del año, se responde 400. La MYPE no se valida, porque el reglamento no aplica a los regímenes especiales (art. 3.2). El acuerdo escrito previo (art. 9) queda a cargo de la empresa.

**Acumulación (DL 713, art. 18).** POST `/api/trabajadores/{trabajadorId}/vacaciones/acumulaciones` recibe `{ anioServicio, fechaAcuerdo, observacion }` y DELETE `.../acumulaciones/{id}` lo quita. El acuerdo hace que el descanso de ese año se goce junto con el del siguiente: su plazo se extiende un año y no genera indemnización vacacional en el plazo normal.
- Surte efecto solo si de ese año se goza al menos un descanso de 7 días seguidos dentro del plazo normal. Cuentan también los periodos ya programados. El GET de vacaciones devuelve `acumulaciones[].estado`: VIGENTE, PENDIENTE o SIN_EFECTO.
- El acuerdo se firma antes de que venza el plazo normal.
- No se aceptan acuerdos para dos años seguidos ("hasta dos descansos").
- No se cambia si la planilla mensual del vencimiento ya está cerrada.

## Conceptos de planilla

```http
GET /api/conceptos-planilla
GET /api/conceptos-planilla/activos
GET /api/conceptos-planilla/tipo/{tipo}
GET /api/conceptos-planilla/{id}
GET /api/conceptos-planilla/codigo/{codigo}
```

- Un concepto de otra empresa (por id o por código) responde **404**, igual que uno que no existe.
- Si un concepto propio ya se usó en una planilla **cerrada**, editarlo responde **400** cuando cambia si es remunerativo,
  variable, afecto a quinta o su código PLAME: eso alteraría lo que esa planilla declara a AFPnet y PLAME. El nombre y la
  descripción sí se pueden cambiar. Para otro tratamiento, se crea un concepto nuevo y se desactiva el anterior.

Conceptos principales:

- SUELDO_BASICO
- ASIGNACION_FAMILIAR
- HORAS_EXTRA
- BONIFICACION
- DESCUENTO_TARDANZA
- ADELANTO
- AFP
- ONP
- ESSALUD

---

## Periodos de planilla

```http
POST /api/periodos-planilla
GET /api/periodos-planilla
GET /api/periodos-planilla/{id}
GET /api/periodos-planilla/empresa/{empresaId}
GET /api/periodos-planilla/empresa/{empresaId}/abiertos
PATCH /api/periodos-planilla/{id}/cerrar
```

Estados:

- ABIERTO
- CERRADO

Reglas:

- Una planilla cerrada no permite crear, actualizar ni eliminar detalles.
- Al cerrar una planilla se registra auditoría.
- **Planilla desactualizada** (V41): si después de calcular una planilla abierta cambia algo de sus fechas, la
  respuesta trae `desactualizadaDesde`, `cambiosPendientes` y `ultimoCambio` (por ejemplo, "se editó una asistencia
  del 10/11/2026"), y **cerrarla responde 400** hasta volver a calcularla. Qué marca qué:
  - asistencias (crear, editar si algo cambió, eliminar), importación de Zlink, horario (si cambian los días),
    feriados y vacaciones → la mensual y la liquidación de esas fechas;
  - datos de pago, ingreso, baja o reactivación de un trabajador → todas las planillas de sus fechas;
  - acuerdo de acumulación de vacaciones (registrar o eliminar) → la mensual y la liquidación del tramo cuyo
    vencimiento mueve (del fin del plazo normal al del año siguiente);
  - editar un concepto propio cambiando cómo se calcula (remunerativo, variable o afecto a quinta) → las planillas
    que lo usan y las que leen meses anteriores donde se usó (hasta 12 meses atrás: quinta, promedios,
    gratificación, CTS, liquidación). Cambiar solo el nombre, la descripción o el código PLAME no marca nada;
  - recalcular una mensual **con otros montos** → la liquidación que la usa; la gratificación y la CTS solo si
    cambiaron sus **ingresos variables**, que es lo único que leen de ella (recalcularla con los mismos montos
    no marca nada).
  - Las liquidaciones de otro trabajador no se marcan. Las cerradas y las que aún no se calcularon, tampoco.

---

## Detalles de planilla

```http
POST /api/detalles-planilla
PUT /api/detalles-planilla/{id}
DELETE /api/detalles-planilla/{id}
GET /api/detalles-planilla/periodo/{periodoPlanillaId}
GET /api/detalles-planilla/trabajador/{trabajadorId}
GET /api/detalles-planilla/periodo/{periodoPlanillaId}/trabajador/{trabajadorId}
```

Reglas:

- No se puede duplicar el mismo concepto para el mismo trabajador dentro del mismo periodo.
- El tipo del detalle se obtiene desde el concepto de planilla.
- Toda creación, actualización y eliminación registra auditoría.

---

## Resúmenes de planilla

### Resumen por trabajador

```http
GET /api/detalles-planilla/periodo/{periodoPlanillaId}/trabajador/{trabajadorId}/resumen
```

Devuelve:

- Total ingresos
- Total descuentos
- Neto a pagar

### Resumen por periodo

```http
GET /api/detalles-planilla/periodo/{periodoPlanillaId}/resumen
```

Devuelve:

- Total ingresos
- Total descuentos
- Total neto a pagar
- Cantidad de trabajadores
- Detalle por trabajador

---

## Generación automática de planilla

```http
POST /api/detalles-planilla/periodo/{periodoPlanillaId}/generar
```

Reglas:

- Procesa trabajadores activos.
- Crea automáticamente el concepto SUELDO_BASICO.
- No duplica conceptos ya existentes.
- Registra auditoría con la acción GENERAR_PLANILLA.
- En periodos de tipo `MENSUAL` además calcula (y recalcula si se vuelve a generar):
  - Asignación familiar (solo régimen general).
  - ONP, o AFP desglosada en aporte obligatorio, prima de seguro (con tope) y comisión.
  - EsSalud como aporte del empleador (base mínima: RMV).
- Los ingresos registrados a mano (horas extra, bonificaciones) entran en la base según los indicadores de su concepto.
- También calcula renta de 5ta categoría, vacaciones, horas extra, trabajo en día de descanso y los regímenes de micro y pequeña empresa. Gratificación, CTS y liquidación tienen sus propios tipos de planilla.

---

## Parámetros legales

Tasas, topes, RMV y UIT con fecha de vigencia. Cuando un valor cambia se registra una fila nueva; cada planilla usa los valores vigentes al cierre de su periodo.

```http
GET  /api/parametros-legales
POST /api/parametros-legales      (solo SUPER_ADMIN)
```

```json
{
  "codigo": "RMV",
  "valor": 1300.00,
  "vigenteDesde": "2027-03-01",
  "fuente": "Decreto Supremo ...",
  "verificado": true
}
```

Los valores iniciales tienen `verificado = false`: deben confirmarse con la fuente oficial (SBS, El Peruano) antes de usar el sistema en producción.

---

## Boleta individual PDF

```http
GET /api/detalles-planilla/periodo/{periodoPlanillaId}/trabajador/{trabajadorId}/boleta
GET /api/detalles-planilla/periodo/{periodoPlanillaId}/trabajador/{trabajadorId}/boleta/pdf
```

El PDF incluye:

- Datos de empresa
- Datos del trabajador
- Periodo de planilla
- Ingresos
- Descuentos
- Total ingresos
- Total descuentos
- Neto a pagar
- Firmas

Auditoría:

```text
DESCARGAR_BOLETA_PDF
```

---

## Reporte general PDF

```http
GET /api/detalles-planilla/periodo/{periodoPlanillaId}/reporte/pdf
```

Incluye:

- Periodo
- Tipo
- Estado
- Fecha de emisión
- Trabajadores
- Documento
- Ingresos
- Descuentos
- Neto a pagar
- Totales generales

Auditoría:

```text
DESCARGAR_REPORTE_PLANILLA_PDF
```

---

## Reporte general Excel

```http
GET /api/detalles-planilla/periodo/{periodoPlanillaId}/reporte/excel
```

Incluye:

- Periodo
- Tipo
- Estado
- Fecha de emisión
- Trabajadores
- Documento
- Ingresos
- Descuentos
- Neto a pagar
- Totales generales

Auditoría:

```text
DESCARGAR_REPORTE_PLANILLA_EXCEL
```

---

## Auditoría de planilla

Acciones registradas:

```text
CREAR_DETALLE
ACTUALIZAR_DETALLE
ELIMINAR_DETALLE
GENERAR_PLANILLA
DESCARGAR_BOLETA_PDF
DESCARGAR_REPORTE_PLANILLA_PDF
DESCARGAR_REPORTE_PLANILLA_EXCEL
CERRAR_PLANILLA
CREAR_USUARIO, ACTUALIZAR_USUARIO, CAMBIAR_ROL_USUARIO
DESACTIVAR_USUARIO, ACTIVAR_USUARIO, RESTABLECER_PASSWORD
```

Categorías (para filtrar): `calculo` (generar y cerrar), `manual` (detalles), `descarga` y `accesos` (usuarios).

Paginada y filtrada en la base de datos (la que usa la pantalla de Auditoría):

```http
GET /api/auditoria-planilla/empresa-actual/pagina?pagina=0&tamano=40
    &categoria=accesos&usuarioId=1&periodoId=3&q=pena&desde=2026-12-01&hasta=2026-12-31
GET /api/auditoria-planilla/empresa-actual/opciones   # totales por categoría, usuarios y periodos con registros
GET /api/auditoria-planilla/empresa-actual/csv?...    # mismos filtros, hasta 20 000 filas
```

- Todos los filtros son opcionales y combinables. `tamano` va de 1 a 100.
- `q` busca sin tildes en la descripción, el trabajador (nombre o documento) y el usuario que hizo la acción.
- Orden: del más reciente al más antiguo. Índice `(empresa_id, fecha_hora DESC, id DESC)` (V34).
- El CSV usa `;`, lleva BOM para Excel y antepone `'` a celdas que empiezan con `= + - @` (evita fórmulas).

- La categoría `accesos` (usuarios, roles y contraseñas) solo la ven `ADMIN_EMPRESA` y `SUPER_ADMIN`. Para RRHH y
  CONTADOR esos registros no aparecen en la lista, los totales, el filtro de usuarios ni el CSV, y pedir
  `categoria=accesos` responde 403.
- La categoría `asistencia` reúne lo que cambia horas pagables, con quién lo hizo y qué cambió (antes → después):
  `CREAR_ASISTENCIA`, `EDITAR_ASISTENCIA` (solo si algo cambió), `ELIMINAR_ASISTENCIA`, `IMPORTAR_ASISTENCIA`
  (un registro por importación de Zlink, con el resumen), `CAMBIAR_HORARIO` (desde cuándo rige, qué días
  cambiaron, cuántas asistencias se recalcularon y cuántos días libres a cambio se quitaron),
  `CANCELAR_HORARIO_PROGRAMADO`, `AGREGAR_FERIADO` y `QUITAR_FERIADO`. La ven todos los roles de la empresa.
- No hay otras rutas de auditoría. Las antiguas (`/periodo/{id}`, `/trabajador/{id}`, `/usuario/{id}`, `/accion/{a}`,
  `/empresa-actual`) se quitaron: las que buscaban por id no comprobaban la empresa.

---

## Dashboard de planillas

### Resumen general

```http
GET /api/dashboard/planillas
```

Devuelve:

- Total de planillas
- Planillas abiertas
- Planillas cerradas
- Total ingresos
- Total descuentos
- Total neto a pagar
- Última planilla registrada

### Últimas planillas

```http
GET /api/dashboard/planillas/ultimas
```

Devuelve las últimas planillas registradas, ordenadas desde la más reciente.

### Totales mensuales

```http
GET /api/dashboard/planillas/totales-mensuales
```

Devuelve:

- Año
- Mes
- Nombre del mes
- Total ingresos
- Total descuentos
- Total neto a pagar

---

## Roles del sistema

### SUPER_ADMIN

Es el operador del SaaS. Tiene acceso completo y es el único que usa el panel de empresas clientes (`/api/plataforma/**`).

### ADMIN_EMPRESA

Tiene acceso completo dentro de su empresa.

### RRHH

Puede gestionar trabajadores, planillas, detalles, reportes y dashboard.

### CONTADOR

Puede consultar información, descargar reportes PDF/Excel y ver dashboard.

No puede crear, actualizar ni eliminar detalles de planilla.

---

## Pruebas realizadas

Se validó correctamente:

- Login JWT
- Acceso por roles
- Acceso permitido para CONTADOR en consultas y reportes
- Creación de detalles
- Actualización de detalles
- Eliminación de detalles
- Generación automática de planilla
- Cierre de planilla
- Bloqueo de planilla cerrada
- Boleta individual PDF
- Reporte general PDF
- Reporte general Excel
- Auditoría de acciones
- Dashboard general
- Últimas planillas
- Totales mensuales

---

## Comandos útiles

Ejecutar proyecto:

```powershell
mvn spring-boot:run
```

Compilar:

```powershell
mvn clean compile
```

Guardar cambios en Git:

```powershell
git status
git add .
git commit -m "mensaje del cambio"
git push
```
## Cumpleaños

```
GET /api/cumpleanos?dias=7
```

Trabajadores activos de la empresa del usuario que cumplen años hoy o en los próximos `dias` (máximo 31), en hora de Perú. Solo para los roles `ADMIN_EMPRESA` y `RRHH`. Cada elemento trae nombres, apellidos, área, cargo, fecha, `diasFaltantes` (0 = hoy) y la edad que cumple.

## Importar marcaciones de ZKBio Zlink

```http
POST /api/asistencias/importar-zlink/vista-previa?empresaId={id}   (multipart, campo "archivo")
POST /api/asistencias/importar-zlink?empresaId={id}                (multipart, campo "archivo")
```

Lee el reporte **"Primero y último"** exportado desde ZKBio Zlink (.xlsx). Las columnas se
reconocen por su título: `ID de persona`, `Fecha`, `Primera perforación`, `Última perforación`
(y opcionalmente `Nombre de la persona` y `Número de perforaciones`).

Cada fila se une al trabajador cuyo **código de marcación** coincide con el `ID de persona`
(campo `codigoMarcacion` del trabajador, único por empresa). Estados por fila:

| Estado | Qué pasa al importar |
| --- | --- |
| `NUEVA` | Se guarda con horas calculadas según el horario de la empresa |
| `UNA_MARCA` | Se guarda solo la entrada, 0 horas, con observación para completar la salida |
| `YA_REGISTRADA` | Se omite: nunca se pisa una asistencia existente |
| `SIN_TRABAJADOR` | Se omite: ningún trabajador tiene ese código |
| `ERROR` | Se omite: fecha u hora ilegible, o fila repetida |

La vista previa no guarda nada. Máximo 5 MB y 10 000 filas. Permisos: SUPER_ADMIN, ADMIN_EMPRESA, RRHH.
