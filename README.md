# PlanillaPro

Sistema web de planillas para empresas peruanas: calcula sueldos, aportes, gratificaciones, CTS y liquidaciones con la normativa laboral vigente, y genera los archivos para SUNAT (PLAME, T-Registro) y AFPnet.

Este repositorio es el **backend** (Spring Boot). El frontend (Angular) está en [planillapro-frontend](https://github.com/suclupe-tech/planillapro-frontend).

**Demo en vivo:** https://planillapro.onrender.com — usa solo datos ficticios. En la pantalla de login elige **Como empresa** (gestiona la planilla de una empresa ficticia) o **Como operador** (el dueño del SaaS: da de alta y suspende empresas clientes); no necesitas pedir acceso. Si nadie la usó en los últimos 15 minutos, la primera carga tarda cerca de un minuto (plan gratuito de Render) y los datos vuelven a su estado inicial.

> El plan gratuito de Render apaga el servidor tras 15 minutos sin uso: la primera carga puede tardar cerca de un minuto.

![Dashboard](docs/capturas/dashboard.png)

## Qué hace

**Cálculo de planilla**
- Planilla mensual: sueldo, asignación familiar, horas extra (25 % / 35 %), comisiones, bonos y descuentos.
- Pensiones: ONP, o AFP desglosada en aporte, prima de seguro (con tope) y comisión sobre flujo o mixta.
- Renta de 5ta categoría con proyección anual.
- EsSalud como aporte del empleador.
- Vacaciones: goce, saldos, vencimientos e indemnización vacacional.
- Gratificaciones de julio y diciembre, con su bonificación extraordinaria.
- CTS de mayo y noviembre.
- Liquidación de beneficios sociales, incluida la indemnización por despido arbitrario.
- Regímenes general, pequeña empresa y microempresa.

**Declaraciones**
- PLAME (SUNAT): archivos de remuneraciones y jornada.
- AFPnet: planilla de aportes por AFP.
- T-Registro: altas y bajas de trabajadores.

**Gestión**
- Varias empresas, con usuarios y roles (Super admin, Admin de empresa, RRHH, Contador, Lectura).
- Asistencia diaria.
- Boletas de pago en PDF.
- Reportes en PDF y Excel.
- Auditoría de cada acción sobre la planilla.
- Parámetros legales (RMV, UIT, tasas AFP) con fecha de vigencia: cada planilla usa los valores vigentes en su periodo.

| Planillas | Boleta de pago | Celular |
|---|---|---|
| ![Planillas](docs/capturas/planilla.png) | ![Boleta](docs/capturas/boleta.png) | ![Celular](docs/capturas/movil.png) |

## Cómo está hecho

- **Backend:** Java 21, Spring Boot 3, Spring Security con JWT, JPA/Hibernate, PostgreSQL y Flyway para las migraciones. OpenPDF para los PDF y Apache POI para Excel.
- **Frontend:** Angular 20, responsive, con modo oscuro.
- **Diseño:** cada tipo de planilla (mensual, gratificación, CTS, liquidación) es un generador que implementa la interfaz `GeneradorPlanilla`. Agregar un tipo nuevo no obliga a tocar los existentes (principio abierto/cerrado). Las reglas de cálculo viven en clases pequeñas y probadas por separado (`planilla/calculo`).
- **Pruebas:** más de 330 tests en el backend (JUnit 5, Mockito, AssertJ y MockMvc contra PostgreSQL real) y pruebas del frontend con Karma. Un test de caracterización compara un año completo de planillas contra un resultado guardado, para refactorizar sin cambiar montos. Otro pide, con el administrador de una empresa, cada dato de otra empresa por todas las rutas con id y comprueba que todo se rechace.
- **CI:** GitHub Actions corre las pruebas en cada PR; `main` está protegida y no acepta cambios con pruebas fallando.
- **Despliegue:** Docker en Render, con la base en Neon (PostgreSQL). Ver [DESPLIEGUE.md](DESPLIEGUE.md).

## Correr en local

Requisitos: Java 21 y PostgreSQL.

```bash
export DB_PASSWORD=tu_password
export JWT_SECRET=$(openssl rand -base64 48)
./mvnw spring-boot:run
```

Para tener datos de ejemplo, arranca con el perfil `demo` en una base vacía:

```bash
SPRING_PROFILES_ACTIVE=demo DEMO_PASSWORD=una-clave-de-10-o-mas ./mvnw spring-boot:run
```

Ese perfil crea una empresa ficticia con 6 trabajadores y planillas de setiembre a diciembre, más una CTS y una gratificación. El usuario es `demo@planillapro.pe`. También crea el operador del SaaS, `plataforma@planillapro.pe` (SUPER_ADMIN, misma contraseña), que entra al panel de empresas clientes.

Con ese perfil:
- `GET /api/demo/acceso` devuelve el usuario y la contraseña para que la pantalla de login los muestre. Sin el perfil, esa ruta no existe (404).
- Los datos de las empresas se borran y se vuelven a cargar en cada arranque, salvo que la base tenga empresas creadas antes que la demo (una base real). Las empresas que crean los visitantes desde el panel se borran con el reinicio. `DEMO_REINICIAR=false` lo apaga.
- El borrado y la carga van en una sola transacción, sin vaciar el esquema. Durante un despliegue, la versión anterior sigue atendiendo con los datos viejos hasta que la nueva termina; antes, ese minuto el login respondía 401.
- Como la demo es pública: hasta 11 empresas clientes, la empresa de la demo no se puede suspender, nadie crea otros SUPER_ADMIN y los parámetros legales no se modifican.

| Variable | Obligatoria | Default |
|---|---|---|
| `DB_PASSWORD` | Sí | — |
| `JWT_SECRET` | Sí (mín. 32 bytes) | — |
| `DB_URL` | No | `jdbc:postgresql://localhost:5432/db_planillapro` |
| `DB_USERNAME` | No | `postgres` |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:4200` (separar con comas) |
| `JWT_EXPIRATION_MS` | No | `28800000` (8 h) |
| `PORT` | No | `8080` |
| `SHOW_SQL` | No | `false` |

Tests:

```bash
./mvnw test
```

Los tests usan una base PostgreSQL real, configurada con las mismas variables.

## Seguridad y límites conocidos

Lo que hay:

- Cada empresa solo ve sus datos: el backend valida la empresa en cada consulta, no solo en el menú.
- Roles con permisos distintos (administrador, RRHH, contador y el operador del SaaS); la auditoría de usuarios y accesos solo la ve el administrador.
- Contraseñas con BCrypt; cambiar la contraseña invalida las sesiones abiertas.
- Respuestas claras: 401 sin sesión válida, 403 sin permiso, 404 si no existe.

Lo que **no** resuelve todavía, a propósito o por alcance:

- **Los límites de intentos viven en memoria.** El login se bloquea tras 10 fallos por cuenta o 30 por IP en 15 minutos, y el cambio de contraseña tras 5 fallos. Esos contadores se pierden con cada reinicio o despliegue y, con más de una instancia del backend, cada una cuenta por separado. Para varias instancias habría que llevarlos a Redis o a la base de datos.
- **La IP del cliente sale de las cabeceras del proxy** (`CF-Connecting-IP` o `X-Forwarded-For`). Detrás de Render son confiables; si el backend se expusiera sin proxy, se podrían falsificar y el límite por IP se eludiría (el límite por cuenta seguiría funcionando).
- **La auditoría no es a prueba de manipulación:** quien tenga acceso directo a la base de datos puede borrar registros.
- **La demo se reinicia en cada arranque:** todo lo que un visitante cambie desaparece, a propósito.
- **Los ids de otra empresa responden 403** (por ejemplo `/api/trabajadores/{id}`). Los ids son correlativos, así que confirmar que uno existe no revela nada útil. Los conceptos por código sí responden 404, igual que uno inexistente, porque el código (`BONO_GERENCIA`) diría qué usa otra empresa.
- **Los códigos de concepto son únicos entre todas las empresas:** si otra empresa ya creó "Bono gerencia", el tuyo recibe `BONO_GERENCIA_2`, y eso deja ver que el nombre ya se usa. Corregirlo exige códigos únicos por empresa en la base (el cálculo de planillas busca conceptos del sistema por código).

## API

Los endpoints principales están en [docs/API.md](docs/API.md).

## Aviso

Es un proyecto de portafolio. Los parámetros legales iniciales están marcados como no verificados (`verificado = false`): antes de usarlo con trabajadores reales hay que confirmarlos con la fuente oficial (SBS, El Peruano, SUNAT).
