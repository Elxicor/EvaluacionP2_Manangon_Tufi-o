# SecureShop — Evaluación conjunta de Desarrollo de Software Seguro

Backend de SecureShop compuesto por tres microservicios independientes, sus bases de datos y un API Gateway. El objetivo de la evaluación es implementar el microservicio de Órdenes, modelar sus amenazas mediante STRIDE/CWE y verificar los controles de seguridad e integridad mediante pruebas reproducibles.

## 1. Integrantes y aportes

| Integrante | Aportes |
|---|---|
| Zaith Alejandro Manangón Vinueza | Microservicio de Órdenes: modelo y restricciones de integridad, creación y consulta con cálculo en el servidor, pruebas unitarias y matriz STRIDE/CWE. |
| Erick Alejandro Tufiño Ortiz | API Gateway, autenticación y roles en Órdenes, amenazas de repudio, pruebas de seguridad, integración continua (CI) y entorno Docker. |

## 2. Arquitectura y componentes

| Componente | Tecnología | Puerto interno | Base de datos |
|---|---|---:|---|
| API Gateway | Traefik | 8088 | — |
| Usuarios | NestJS | 3001 | PostgreSQL `users_db` |
| Productos | FastAPI | 8000 | PostgreSQL `product_db` |
| Órdenes | Spring Boot / Java 21 | 8001 | MySQL `order_db` |

El único puerto publicado por Docker Compose es el del Gateway, `127.0.0.1:8088` por defecto. Los microservicios y las bases de datos se comunican mediante la red interna de Compose. No se requiere frontend, Postman ni instalar Java, Node.js o Python para ejecutar los servicios dentro de Docker.

| Ruta del repositorio | Contenido |
|---|---|
| [`compose.yaml`](compose.yaml) | Orquestación de servicios, bases de datos y Gateway. |
| [`api-gateway/`](api-gateway/) | Configuración de Traefik y rutas de API y Swagger. |
| [`ms-users-nestjs/`](ms-users-nestjs/) | Usuarios, autenticación JWT, roles y seed. |
| [`product-service/`](product-service/) | Catálogo, categorías y seed de productos. |
| [`order-service/`](order-service/) | API de Órdenes, persistencia, seguridad, Swagger y seed de ejemplo. |
| [`secure_shop_STRIDE_CWE.md`](secure_shop_STRIDE_CWE.md) | Modelado de amenazas, CWE, controles y pruebas. |
| [`pruebas/`](pruebas/) | Pruebas de seguridad, integración y evidencias. |
| [`.github/workflows/ci.yml`](.github/workflows/ci.yml) | Integración continua. |

## 3. Requisitos previos

- Git.
- Docker Desktop en Windows/macOS, o Docker Engine con Docker Compose v2 en Linux (compatible con `--wait`).
- Git Bash en Windows, o Bash en Linux/macOS, para ejecutar los scripts de seed y pruebas.
- `curl` y Python 3, disponible con el comando `python`, para dichos scripts.
- JDK 21 únicamente si se desea ejecutar Maven directamente fuera de Docker. También se proporciona una alternativa con Docker.

Iniciar Docker y verificar desde la terminal:

```bash
git --version
docker --version
docker compose version
docker info
```

## 4. Instalación desde una base vacía

### 4.1. Clonar el repositorio

```bash
git clone https://github.com/Elxicor/EvaluacionP2_Manangon_Tufi-o.git
cd EvaluacionP2_Manangon_Tufi-o
```

Ejecutar los siguientes comandos desde la raíz del repositorio, donde está `compose.yaml`.

### 4.2. Configurar variables de entorno

En Git Bash o Linux/macOS:

```bash
cp .env.example .env
```

En CMD de Windows, el comando equivalente es:

```cmd
copy .env.example .env
```

En PowerShell: `Copy-Item .env.example .env`.

Editar `.env` y sustituir los valores de ejemplo de las contraseñas y `JWT_SECRET` por valores locales propios. La clave JWT debe tener al menos 32 caracteres. Mantener el puerto `GATEWAY_PORT=8088` para reproducir los ejemplos y el entorno de Usuarios en desarrollo (`USERS_NODE_ENV=development`, valor predeterminado) para habilitar su Swagger.

El archivo `.env.example` contiene valores de demostración, no secretos de producción. No publicar `.env`, tokens, contraseñas reales ni credenciales privadas. Si ya existe una instalación que se desea conservar, no sobrescribir su `.env` ni cambiar las contraseñas sin actualizar las cuentas de las bases correspondientes.

### 4.3. Construir y levantar los servicios

```bash
docker compose config --quiet
docker compose up -d --build --wait users products orders gateway
docker compose ps -a
```

Los scripts SQL de `ms-users-nestjs/db/`, `product-service/db/` y `order-service/db/` crean los esquemas y las cuentas de ejecución al inicializar volúmenes vacíos. Productos carga automáticamente su catálogo de demostración con la configuración predeterminada.

### 4.4. Ejecutar los seeds en orden

Primero se cargan los roles y usuarios:

```bash
docker compose run --rm users-seed
```

Después, desde Git Bash o Bash, comprobar `python --version` y `curl --version`, y cargar las órdenes de ejemplo:

```bash
bash order-service/seed/seed-ordenes.sh
```

El seed crea órdenes por la API para `mgomez` y `lcastro` con identificadores de usuarios y productos reales de la instalación. Si el cliente ya tiene órdenes, no crea otras. Los UUID generados pueden variar entre instalaciones.

**Orden obligatorio:** inicialización de las bases y servicios (incluido el catálogo de Productos) → seed de Usuarios → seed de Órdenes.

### 4.5. Verificar disponibilidad

```bash
curl -f http://localhost:8088/ping
curl -f http://localhost:8088/api/v1/health
curl -f http://localhost:8088/api/v1/health/products
curl -f http://localhost:8088/api/v1/health/orders
```

Las cuatro peticiones deben responder HTTP 200. Órdenes devuelve un JSON con `status: "ok"` y `service: "order-service"`.

## 5. Documentación interactiva de las API — Swagger UI

Swagger está integrado en las imágenes de los tres microservicios. No requiere instalación ni comandos adicionales una vez levantado Docker Compose. Las interfaces se acceden a través de Traefik.

| Microservicio | Swagger UI |
|---|---|
| Usuarios | [http://localhost:8088/docs/users](http://localhost:8088/docs/users) |
| Productos | [http://localhost:8088/docs/products](http://localhost:8088/docs/products) |
| Órdenes | [http://localhost:8088/swagger-ui/index.html](http://localhost:8088/swagger-ui/index.html) |

La especificación OpenAPI de Productos está disponible en `/docs/products/openapi.json` y la de Órdenes en `/v3/api-docs`. Swagger de Usuarios se habilita únicamente fuera del entorno de producción.

### 5.1. Obtener un token JWT

1. Abrir Swagger de Usuarios.
2. Seleccionar `POST /api/v1/auth/login` y pulsar **Try it out**.
3. Introducir las credenciales de demostración:

```json
{
  "identifier": "mgomez",
  "password": "ClaveSegura2026!"
}
```

4. Pulsar **Execute**. Se espera HTTP 200 con `accessToken` en la configuración local predeterminada.
5. Copiar únicamente el valor de `accessToken`.
6. Abrir Swagger de Productos y pulsar **Authorize**. Pegar el JWT sin el prefijo `Bearer` cuando el esquema sea HTTP Bearer. Confirmar y cerrar la ventana.
7. Repetir la autorización en Swagger de Órdenes. Cada interfaz mantiene su propia autorización.

Las solicitudes protegidas envían `Authorization: Bearer <token>`. Si el token expira, iniciar sesión de nuevo. No compartir tokens reales ni conservarlos en el repositorio.

### 5.2. Consultar productos

En Swagger de Productos, ejecutar `GET /api/v1/products/` con `limit=5`. Se espera HTTP 200 con el catálogo. Copiar el `id` de un producto activo con stock suficiente; se usará para crear la orden.

### 5.3. Crear y consultar una orden

En Swagger de Órdenes, seleccionar `POST /api/v1/orders`, pulsar **Try it out** y enviar:

```json
{
  "observaciones": "Orden de demostración",
  "items": [
    {
      "productoId": "<UUID_REAL_DEL_PRODUCTO>",
      "cantidad": 2
    }
  ]
}
```

Sustituir el marcador por el UUID obtenido en el paso anterior. Se espera HTTP 201 con el identificador de la orden, el cliente autenticado, el estado `PENDING`, los detalles y el total calculado por el servidor.

Copiar el identificador y ejecutar `GET /api/v1/orders/{id}` para consultar la orden; también se puede ejecutar `GET /api/v1/orders` para listar las órdenes visibles para el usuario autenticado.

### 5.4. Demostrar controles de seguridad con Swagger

| Escenario | Procedimiento | Resultado esperado |
|---|---|---|
| Sin autenticación | Quitar la autorización y consultar órdenes. | 401 |
| Datos inválidos | Autenticarse como `mgomez` y crear una orden con cantidad 0 o negativa. | 400 |
| Manipulación | Agregar un campo `total` o `estado` al JSON de creación. | 400 |
| Acceso a una orden ajena | Autenticarse como `lcastro` y consultar la orden creada por `mgomez`. | 404 |
| Rol insuficiente | Como `mgomez`, intentar cambiar el estado de una orden. | 403 |
| Operación autorizada | Como `amendoza`, cambiar una orden pendiente ajena a `CONFIRMED` mediante PATCH. | 200 |

Para cambiar de usuario, retirar el JWT anterior mediante **Authorize → Logout**, obtener el nuevo JWT desde Usuarios y autorizar nuevamente la interfaz correspondiente. Para cambiar el estado, enviar `{"estado":"CONFIRMED"}` con el UUID de la orden. Las pruebas de restricciones SQL y rollback se ejecutan mediante el script del apartado 9, no mediante Swagger por sí solo.

## 6. Usuarios de demostración y reglas de acceso

Todos los usuarios del seed utilizan la contraseña de demostración `ClaveSegura2026!`. Estas cuentas son exclusivas del entorno académico y local.

| Usuario | Roles | Permisos sobre Órdenes |
|---|---|---|
| `jperez` | ADMIN | Consultar todas, cambiar estado y eliminar lógicamente. |
| `mgomez`, `lcastro` | CLIENTE | Crear, consultar y cancelar sus propias órdenes pendientes. |
| `amendoza` | OPERADOR | Consultar todas y cambiar estado; sin acceso administrativo a Usuarios. |
| `cvega` | CLIENTE + OPERADOR | Combina permisos; no puede gestionar el estado de sus propias compras como personal ni cancelar órdenes ajenas. |

## 7. API REST e integridad de Órdenes

Las rutas se consumen desde `http://localhost:8088`.

| Método | Ruta | Rol y acceso |
|---|---|---|
| POST | `/api/v1/orders` | CLIENTE; identidad del token. |
| GET | `/api/v1/orders?page=0&size=20` | CLIENTE (propias), OPERADOR y ADMIN (todas las no eliminadas). |
| GET | `/api/v1/orders/{id}` | CLIENTE (propia), OPERADOR y ADMIN. |
| PATCH | `/api/v1/orders/{id}/status` | OPERADOR y ADMIN; no pueden gestionar el estado de sus propias compras. |
| POST | `/api/v1/orders/{id}/cancel` | CLIENTE; exclusivamente propia y en `PENDING`. |
| DELETE | `/api/v1/orders/{id}` | ADMIN; eliminación lógica, HTTP 204. |

Transiciones permitidas: `PENDING → CONFIRMED → COMPLETED`; desde `PENDING` o `CONFIRMED` también se puede pasar a `CANCELLED` mediante las operaciones autorizadas.

Órdenes verifica el JWT y los roles mediante `GET /api/v1/auth/me` de Usuarios. Consulta cada producto mediante `GET /api/v1/products/{id}` de Productos, comprueba su disponibilidad y stock, y utiliza el precio real. Conserva nombre, SKU y precio unitario aplicados en la compra. El cliente solo proporciona observaciones opcionales, identificadores de productos y cantidades. Los importes se calculan mediante `BigDecimal`.

En MySQL se aplican claves primarias, clave foránea de ítems a órdenes, `NOT NULL`, `UNIQUE(order_id, product_id)` y restricciones `CHECK` sobre cantidades, precios, subtotales y totales. El esquema se encuentra en [`order-service/db/init.sql`](order-service/db/init.sql). La orden, los ítems y su auditoría se guardan en una misma transacción.

### 7.1. Ejemplos reproducibles con curl (Git Bash o Bash)

```bash
BASE=http://localhost:8088
TOKEN=$(curl -fsS -X POST "$BASE/api/v1/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"identifier":"mgomez","password":"ClaveSegura2026!"}' | \
  python -c "import sys,json;print(json.load(sys.stdin)['accessToken'])")

curl -fsS "$BASE/api/v1/products/?limit=5" -H "Authorization: Bearer $TOKEN"
```

Copiar el UUID de un producto activo con stock suficiente:

```bash
PRODUCTO_ID="REEMPLAZAR_CON_UUID_REAL"
RESPUESTA=$(curl -fsS -X POST "$BASE/api/v1/orders" \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"observaciones\":\"entrega rápida\",\"items\":[{\"productoId\":\"$PRODUCTO_ID\",\"cantidad\":2}]}")
echo "$RESPUESTA"
ORDEN_ID=$(printf '%s' "$RESPUESTA" | python -c "import sys,json;print(json.load(sys.stdin)['id'])")
curl -fsS "$BASE/api/v1/orders/$ORDEN_ID" -H "Authorization: Bearer $TOKEN"
curl -fsS "$BASE/api/v1/orders?page=0&size=20" -H "Authorization: Bearer $TOKEN"
```

Ejemplo abreviado de respuesta de creación (`201 Created`), para una laptop cuyo precio sea 1200.00:

```json
{
  "id": "<uuid de la orden>",
  "clienteId": "<uuid del usuario autenticado>",
  "estado": "PENDING",
  "total": 2400.00,
  "detalles": [
    {
      "productoId": "<uuid del producto>",
      "nombre": "Laptop Lenovo ThinkPad",
      "precioUnitario": 1200.00,
      "cantidad": 2,
      "subtotal": 2400.00
    }
  ]
}
```

Los importes e identificadores concretos dependen del catálogo y del entorno utilizado.

Prueba de rechazo sin token:

```bash
curl -i "$BASE/api/v1/orders"
```

Prueba de datos inválidos:

```bash
curl -i -X POST "$BASE/api/v1/orders" \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"items\":[{\"productoId\":\"$PRODUCTO_ID\",\"cantidad\":0}]}"
```

### 7.2. Respuestas HTTP esperadas

| Caso | Código |
|---|---:|
| Consulta o cambio de estado válido | 200 |
| Orden creada | 201 |
| Eliminación lógica | 204 |
| Campos no permitidos o cantidad fuera de 1 a 100 | 400 |
| Token ausente o inválido | 401 |
| Rol insuficiente, autoaprobación o cancelación ajena por usuario de rol mixto | 403 |
| Orden inexistente o ajena a un cliente sin permisos de personal | 404 |
| Stock insuficiente o transición inválida | 409 |
| Producto inexistente o no disponible | 422 |
| Límite de pendientes o frecuencia de peticiones superado | 429 |
| Dependencia no disponible | 503 |

## 8. Modelado STRIDE y controles de seguridad

Consultar la [matriz STRIDE/CWE](secure_shop_STRIDE_CWE.md) para conocer el alcance, los actores, activos, entradas, dependencias y límites de confianza, así como las amenazas, debilidades CWE, mitigaciones, ubicaciones de implementación y pruebas asociadas.

| Principio | Aplicación en el proyecto |
|---|---|
| Zero Trust | Verificación de identidad en cada solicitud protegida, roles, propiedad y referencias mediante los servicios correspondientes. |
| Mínimo privilegio | Roles diferenciados y cuentas SQL de ejecución separadas de las administrativas, sin permisos de modificación del esquema. |
| Shift Left | Modelado de amenazas, pruebas automatizadas y pipeline de GitHub Actions. |
| Defensa en profundidad | Aislamiento de servicios, autenticación, autorización, validaciones, restricciones SQL, transacciones y auditoría. |

Órdenes registra operaciones confirmadas en `audit_log`, con actor, orden e identificador de correlación. El usuario de ejecución dispone de permisos de consulta e inserción, no de modificación o eliminación de auditoría. Los eventos de éxito se registran en logs después del commit. El encabezado `X-Request-ID` permite seguir una petición en Órdenes, Usuarios y Productos.

El entorno se encuentra preparado para evaluación local. El Gateway utiliza HTTP y las comunicaciones internas no implementan TLS/mTLS en esta configuración; no debe exponerse directamente a Internet. La comprobación de stock no equivale a una reserva o descuento distribuido de inventario. Consultar en la matriz los controles parciales o limitaciones declarados.

## 9. Pruebas automatizadas y evidencias

### 9.1. Pruebas unitarias

Desde la raíz, con JDK 21 instalado:

```bash
cd order-service
bash ./mvnw test
cd ..
```

En CMD de Windows, el equivalente dentro de `order-service` es `mvnw.cmd test`. Alternativamente, en PowerShell desde la raíz y con Docker funcionando:

```powershell
docker run --rm -v "${PWD}/order-service:/app" -w /app maven:3.9-eclipse-temurin-21 mvn -B test
```

### 9.2. Pruebas de integración, seguridad e integridad SQL

Con el entorno iniciado y los seeds ejecutados en el orden del apartado 4, abrir Git Bash (Windows) o Bash (Linux/macOS) desde la raíz:

```bash
bash pruebas/pruebas-seguridad.sh
```

El script comprueba los escenarios P01 a P47. Entre ellos:

| Prueba | Resultado esperado |
|---|---|
| P01 — Sin token | 401 y ausencia de cambios en la BD. |
| P03 — Creación válida | 201, con cliente y total calculados por el servidor. |
| P05 — Cantidad negativa | 400 y ausencia de cambios en la BD. |
| P26/P27/P44 — Restricciones SQL | MySQL rechaza violaciones de CHECK, PK, FK, UNIQUE y NOT NULL, según el caso. |
| P28 — Fallo al persistir el segundo ítem | 500 y rollback; no quedan órdenes ni ítems parciales. |
| P38/P45 — Auditoría y rollback | Un cambio revertido no deja un evento de éxito persistido. |
| P43 — Cancelación ajena con doble rol | 403 y ausencia de cambios en la BD. |
| P29/P46 — Mínimo privilegio | Las cuentas de ejecución no pueden realizar las operaciones SQL no autorizadas que comprueban las pruebas. |
| P35/P47 — Dependencia no disponible | 503 sin persistencia de la solicitud rechazada. |

Las pruebas verifican el estado de la BD después de los rechazos contemplados en el script, mediante conteos y comprobaciones de registros. El script utiliza la cuenta administrativa de MySQL para preparar pruebas de fallo controlado y revertirlas; el microservicio continúa utilizando su cuenta restringida.

**Advertencia:** ejecutar solo sobre una instalación de pruebas. El script crea órdenes, realiza pruebas concurrentes, crea disparadores temporales, detiene temporalmente servicios y agota el límite de login. Para repetir toda la batería, iniciar con volúmenes de prueba vacíos. No ejecutar sobre datos que deban conservarse.

### 9.3. Evidencias registradas

| Evidencia | Contenido |
|---|---|
| [`pruebas-unitarias.txt`](pruebas/evidencias/pruebas-unitarias.txt) | 5 pruebas unitarias, 0 fallos, 0 errores y `BUILD SUCCESS`. |
| [`pruebas-seguridad.txt`](pruebas/evidencias/pruebas-seguridad.txt) | Resultados de los escenarios de seguridad e integridad; la ejecución registrada termina con `Todas las pruebas pasaron`. |
| [`seed-ordenes.txt`](pruebas/evidencias/seed-ordenes.txt) | Registro de creación de dos órdenes de ejemplo. |

Los resultados anteriores corresponden a las evidencias versionadas. Para verificar una nueva instalación, volver a ejecutar las pruebas. GitHub Actions está configurado para construir el entorno, ejecutar las pruebas unitarias, cargar seeds y ejecutar las pruebas de seguridad en pushes y pull requests a `main`: [ejecuciones del pipeline](https://github.com/Elxicor/EvaluacionP2_Manangon_Tufi-o/actions).

## 10. Inspección de la base de datos y auditoría

Desde la raíz, abrir el cliente MySQL con la cuenta de ejecución:

```bash
docker compose exec order-db mysql -u order_app -p order_db
```

Introducir el valor local de `ORDER_DB_PASSWORD` cuando se solicite. Para consultar la estructura y los datos:

```sql
SHOW TABLES;
SHOW CREATE TABLE orders;
SHOW CREATE TABLE order_items;
SELECT COUNT(*) FROM orders;
SELECT COUNT(*) FROM order_items;
SELECT action, BIN_TO_UUID(order_id) AS order_id,
       BIN_TO_UUID(actor_id) AS actor_id, request_id, created_at
FROM audit_log ORDER BY id DESC LIMIT 10;
```

Salir con `exit;`. Para consultar los registros de los servicios:

```bash
docker compose logs --tail 100 orders users products
```

## 11. Detener, reiniciar y solucionar problemas

Detener los contenedores conservando los volúmenes:

```bash
docker compose down
```

Para reiniciar conservando los datos:

```bash
docker compose up -d --wait users products orders gateway
```

Si se necesita repetir la evaluación desde cero o existen volúmenes incompatibles de una versión anterior, y **solo si se acepta perder todos los datos locales de este proyecto**, ejecutar:

```bash
docker compose down -v
```

Luego repetir los pasos 4.3 y 4.4. Los scripts SQL de inicialización solo se ejecutan automáticamente con volúmenes vacíos; un cambio de modelo requiere actualizar los scripts correspondientes. No eliminar volúmenes para una simple consulta de Swagger.

| Problema | Verificación |
|---|---|
| Docker no está disponible | Iniciar Docker Desktop o el servicio Docker. |
| Error de variables de entorno | Revisar `.env` y `docker compose config --quiet`. |
| Puerto 8088 ocupado | Liberar el puerto o cambiar `GATEWAY_PORT`; ajustar las URL y la variable `GATEWAY` de los scripts si se cambia. |
| Swagger devuelve 404 | Verificar la URL exacta del apartado 5 y que Usuarios esté en desarrollo. |
| HTTP 502 o 503 | Consultar `docker compose ps -a` y `docker compose logs --tail 100 gateway users products orders`. |
| HTTP 401 | Obtener un JWT válido; comprobar que se ejecutó `users-seed`. |
| HTTP 403 | Comprobar los roles y la propiedad del recurso. |
| HTTP 429 | Revisar el límite de login, las peticiones al Gateway o las órdenes pendientes según la operación. |
| `python` no se reconoce | Instalar Python 3 o agregarlo al PATH para los scripts. |

## 12. Correspondencia con la evaluación conjunta

| Criterio | Evidencia en el repositorio |
|---|---|
| Modelado STRIDE y CWE (5 puntos) | `secure_shop_STRIDE_CWE.md`. |
| Controles y principios de seguridad (5 puntos) | Código de los microservicios, scripts SQL, configuración del Gateway, matriz y CI. |
| Backend e integridad (5 puntos) | `order-service/src/main/` y `order-service/db/init.sql`. |
| Pruebas y evidencias (3 puntos) | `order-service/src/test/`, `pruebas/pruebas-seguridad.sh` y `pruebas/evidencias/`. |
| Entrega reproducible (2 puntos) | README, Dockerfiles, `compose.yaml`, `.env.example`, seeds e instrucciones de ejecución. |

Repositorio público: [Elxicor/EvaluacionP2_Manangon_Tufi-o](https://github.com/Elxicor/EvaluacionP2_Manangon_Tufi-o).
