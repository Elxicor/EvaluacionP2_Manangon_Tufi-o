# SecureShop - Backend (Usuarios, Productos y Órdenes)

Solo backend. Un `docker compose` levanta los tres microservicios, una base de datos por servicio y el API Gateway.

| Servicio | Tecnología | Puerto interno | Base de datos |
|---|---|---|---|
| API Gateway | Traefik | 8088 (único publicado) | - |
| Servicio de usuarios | NestJS | 3001 | PostgreSQL `users_db` |
| Servicio de productos | FastAPI | 8000 | PostgreSQL `product_db` |
| Servicio de órdenes | Spring Boot | 8001 | MySQL `order_db` |

## Integrantes y aportes

| Integrante | Aportes |
|---|---|
| Zaith Alejandro Manangón Vinueza | Microservicio de Órdenes: modelo y restricciones de integridad, creación y consulta con cálculo en el servidor, pruebas unitarias y matriz STRIDE/CWE |
| Erick Alejandro Tufiño Ortiz | API Gateway, autenticación y roles en Órdenes, amenazas de repudio, pruebas de seguridad, CI y entorno Docker |

Matriz de amenazas: [secure_shop_STRIDE_CWE.md](secure_shop_STRIDE_CWE.md)

## Ejecutar desde una base vacía

Requisitos: Docker con Compose; para el seed de órdenes y las pruebas, además `bash` (Git Bash en Windows), `curl` y `python`.

```bash
cp .env.example .env                       # en Windows: copy .env.example .env
docker compose down -v                     # solo si ya existían datos: los borra
docker compose up -d --build --wait users products orders gateway   # 1. bases y servicios; Productos carga su catálogo
docker compose run --rm users-seed         # 2. roles y usuarios de prueba
bash order-service/seed/seed-ordenes.sh    # 3. órdenes de ejemplo (necesita 1 y 2)
```

Respete ese orden: las órdenes de ejemplo se crean por la API, con usuarios y productos ya existentes. Los esquemas y las cuentas de ejecución (sin permisos para cambiar la estructura) los crean los scripts versionados de `order-service/db/`, `ms-users-nestjs/db/` y `product-service/db/`, que cada base ejecuta solo con el volumen vacío. Si ya tenía volúmenes de una versión anterior, bórrelos con `docker compose down -v`. Un cambio de modelo requiere actualizar el script correspondiente.

Comprobación: `curl http://localhost:8088/api/v1/health/orders` → `{"status":"ok"}`

## Pruebas y evidencias

```bash
bash pruebas/pruebas-seguridad.sh          # integración, seguridad, restricciones y reversión (P01 a P47)
cd order-service && ./mvnw test            # unitarias; requiere JDK 21
```

Las pruebas de integración consultan MySQL, detienen Productos un momento, crean disparadores temporales y agotan el límite de login, así que úselas en un entorno de pruebas. Si se repiten, empiece desde una base vacía: cada cliente admite como máximo 10 órdenes pendientes.

La salida de la última ejecución está en [pruebas/evidencias](pruebas/evidencias). GitHub Actions ejecuta las pruebas unitarias, los seeds y las de seguridad en cada push y pull request a `main`.

Para apagar y borrar los datos: `docker compose down -v`

## Usuarios de prueba (clave: `ClaveSegura2026!`)

| Usuario | Roles | Qué puede hacer en órdenes |
|---|---|---|
| `jperez` | ADMIN | Ver todas, cambiar estado, eliminar |
| `mgomez`, `lcastro` | CLIENTE | Crear, ver y cancelar las suyas |
| `amendoza` | OPERADOR | Ver todas y cambiar estado. **No tiene acceso al servicio de usuarios** |
| `cvega` | CLIENTE + OPERADOR | Las dos cosas, pero no puede cambiar el estado de sus propias órdenes |

Cada respuesta de Órdenes incluye `X-Request-ID`, que también aparece en los logs de Órdenes, Usuarios y Productos.

## Cómo se conectan los servicios

1. El cliente inicia sesión: `POST /api/v1/auth/login` → `accessToken`.
2. En cada petición a órdenes, el servicio de órdenes envía el token a `GET /api/v1/auth/me` del servicio de usuarios. Así sabe que el usuario existe, sigue activo y qué roles tiene. El `clienteId` de la orden sale del token, nunca del cuerpo de la petición.
3. Por cada producto de la orden consulta `GET /api/v1/products/{id}` al servicio de productos (otra base de datos). Así comprueba que existe, que está activo y que hay stock, y toma nombre, SKU y precio. El cliente solo envía `productoId` y `cantidad`, y el total lo calcula el servidor.

## Endpoints de órdenes (pasan por el gateway, `http://localhost:8088`)

| Método | Ruta | Rol |
|---|---|---|
| POST | `/api/v1/orders` | CLIENTE |
| GET | `/api/v1/orders?page=0&size=20` | CLIENTE (solo las suyas), OPERADOR y ADMIN (todas) |
| GET | `/api/v1/orders/{id}` | CLIENTE (solo la suya), OPERADOR, ADMIN |
| PATCH | `/api/v1/orders/{id}/status` | OPERADOR, ADMIN |
| POST | `/api/v1/orders/{id}/cancel` | CLIENTE (solo si está en PENDING) |
| DELETE | `/api/v1/orders/{id}` | ADMIN (eliminación lógica) |

Estados posibles: `PENDING → CONFIRMED → COMPLETED`, y desde `PENDING` o `CONFIRMED` también `→ CANCELLED`.

Ejemplo para crear una orden:

```bash
TOKEN=$(curl -s -X POST http://localhost:8088/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"identifier":"mgomez","password":"ClaveSegura2026!"}' | python -c "import sys,json;print(json.load(sys.stdin)['accessToken'])")

curl -s "http://localhost:8088/api/v1/products/?limit=5" -H "Authorization: Bearer $TOKEN"   # copiar un id

curl -s -X POST http://localhost:8088/api/v1/orders -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"observaciones":"entrega rápida","items":[{"productoId":"<ID>","cantidad":2}]}'
```

Respuesta esperada (`201 Created`, abreviada). El precio, el total, el estado y el cliente los pone el servidor:

```json
{"id":"<uuid>","clienteId":"<uuid del token>","estado":"PENDING","total":2400.00,
 "detalles":[{"productoId":"<ID>","nombre":"Laptop Lenovo ThinkPad","precioUnitario":1200.00,"cantidad":2,"subtotal":2400.00}]}
```

| Caso | Respuesta |
|---|---|
| Sin token o token inválido | 401 |
| Rol no autorizado | 403 |
| Orden inexistente o de otro cliente | 404 |
| Campo no permitido o cantidad fuera de 1 a 100 | 400 |
| Sin stock o transición de estado inválida | 409 |
| Producto inexistente | 422 |
| Más de 10 órdenes pendientes | 429 |
| Usuarios o Productos no disponibles | 503 |
