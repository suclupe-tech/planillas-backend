# Publicar la demo (Render + Neon, gratis)

La demo usa solo datos ficticios. Se carga sola la primera vez que arranca el backend con el perfil `demo`.

## 1. Base de datos en Neon

1. Crea un proyecto en https://neon.tech (plan Free).
2. En **Connection details**, copia el host, el nombre de la base, el usuario y la contraseña.
3. Arma la URL JDBC:
   `jdbc:postgresql://<host>/<base>?sslmode=require`

## 2. Backend en Render

1. En Render: **New → Blueprint** y elige el repositorio `planillas-backend`. Render lee `render.yaml`.
2. Completa las variables que pide:
   - `DB_URL`: la URL JDBC del paso 1.
   - `DB_USERNAME` y `DB_PASSWORD`: los de Neon.
   - `DEMO_PASSWORD`: la clave del usuario demo (mínimo 10 caracteres).
   - `CORS_ALLOWED_ORIGINS`: déjala vacía por ahora; la llenas en el paso 4.
3. Espera el despliegue y prueba `https://<backend>.onrender.com/api/health`.

## 3. Frontend en Render

1. **New → Blueprint** con el repositorio `planillapro-frontend`.
2. `API_URL`: `https://<backend>.onrender.com/api`

## 4. Conectar los dos

En el backend, pon `CORS_ALLOWED_ORIGINS` = `https://<frontend>.onrender.com` y vuelve a desplegar.

## Para entrar

- Usuario: `demo@planillapro.pe`
- Clave: la que pusiste en `DEMO_PASSWORD`.

## Qué esperar

- El plan gratuito apaga el backend tras 15 minutos sin uso. La primera visita después tarda cerca de un minuto.
- **Arranque con CDS:** la imagen guarda en `app.jsa` las clases que Spring carga al arrancar (se genera en el build,
  sin base de datos). Con la CPU del plan gratuito, abrir el puerto pasa de ~70 s a ~43 s (medido con `--cpus=0.2`).
  El check `imagen` de GitHub falla si el archivo no se genera. Si un despliegue queda "live" pero la API sigue con la
  versión anterior, reinicia el servicio en Render (Manual Deploy → Restart).
- La JWT_SECRET la genera Render. Si cambia, los usuarios solo tienen que volver a iniciar sesión.
