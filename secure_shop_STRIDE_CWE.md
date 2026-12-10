

| DEPARTAMENTO: | Ciencias de la Computación | CARRERA: | SOFTWARE |  |  |
| :---- | :---- | :---- | :---- | :---- | :---- |
| **ASIGNATURA:** | Software Seguro | **NIVEL:** | 7mo | **FECHA:** | 08/12/2026 |
| **DOCENTE:** | Ing. Ángel Cudco | **EXAMEN N°:** | 1 P2 | **CALIFICACIÓN:** |  |

**EXAMEN SEGUNDO PARCIAL**

Zaith Alejandro Manangón Vinueza  
Erick Alejandro Tufiño Ortiz

**Antecedentes**  

**SecureShop** es una empresa ***ficticia*** dedicada a la comercialización de productos tecnológicos a través de Internet. Debido al crecimiento de sus operaciones, requiere desarrollar una nueva plataforma web que permita administrar usuarios, productos y pedidos.

La empresa ha decidido construir la solución utilizando una arquitectura basada en microservicios, debido a que desea que sus componentes puedan desarrollarse, desplegarse y evolucionar independientemente.

El equipo de desarrollo deberá construir progresivamente una primera versión de la aplicación SecureShop, compuesta por servicios independientes para la administración de usuarios, productos y pedidos, una base de datos para cada dominio y un punto de entrada común para las solicitudes de los clientes.

Paralelamente al desarrollo funcional, el equipo deberá analizar los aspectos de seguridad que aparecen durante el ciclo de vida del software, identificando activos, vulnerabilidades potenciales, amenazas, riesgos, propiedades de seguridad, puntos de exposición y dependencias entre los diferentes componentes.

**Desarrollo**

# Modelado de amenazas STRIDE

## Alcance

Se analiza el microservicio de Órdenes (crear, consultar, cambiar de estado, cancelar y eliminar pedidos) y las partes de SecureShop de las que depende: API Gateway, servicio de Usuarios, servicio de Productos y las tres bases de datos. Queda fuera el frontend.

| Actor | Qué puede hacer |
| :---- | :---- |
| Anónimo | Iniciar sesión, registrarse y consultar la salud de los servicios |
| CLIENTE | Crear, ver y cancelar sus propias órdenes |
| OPERADOR | Ver todas las órdenes y cambiar el estado de las ajenas; escribir productos |
| ADMIN | Lo del operador, eliminar órdenes y gestionar usuarios y roles |
| Atacante externo | Solo alcanza el gateway |
| Atacante interno | Ya está dentro de la red de Compose o ha comprometido un servicio |

| Activo | Propiedad que se protege |
| :---- | :---- |
| Órdenes e ítems (MySQL `order_db`) | Integridad, confidencialidad entre clientes y no repudio |
| Precios, stock y catálogo (`product_db`) | Integridad |
| Cuentas, hashes y roles (`users_db`) | Confidencialidad e integridad |
| Tokens, `JWT_SECRET` y claves de BD | Confidencialidad |
| Registros de auditoría | Integridad y disponibilidad |

| Punto de entrada | Protección de entrada |
| :---- | :---- |
| `POST /api/v1/auth/login`, `POST /api/v1/users/register` | Público, con límite de intentos y lista blanca de campos |
| `/api/v1/orders` y sus subrutas | Token Bearer y rol |
| `/api/v1/products`, `/api/v1/users`, `/api/v1/roles` | Token Bearer y rol |
| `/api/v1/health/*`, Swagger (`/swagger-ui`, `/docs/*`) | Público |

| Dependencia de Órdenes | Para qué | Si falla o responde mal |
| :---- | :---- | :---- |
| Usuarios, `GET /api/v1/auth/me` | Identidad y roles en cada petición | 503; no se atiende la petición |
| Productos, `GET /api/v1/products/{id}` | Existencia, estado, stock y precio | 503 (422 si no existe); no se guarda nada |
| MySQL `order_db` | Persistencia | 500 genérico; la transacción se revierte |

| Límite de confianza | Qué cruza | Control |
| :---- | :---- | :---- |
| Internet → Gateway | Peticiones y tokens de cualquiera | Único puerto publicado y límite de peticiones |
| Gateway → microservicios | Peticiones sin verificar | Cada servicio valida el token y el rol |
| Órdenes → Usuarios y Productos | Token del cliente y respuestas | Tiempo límite y validación de la respuesta |
| Servicio → su base de datos | Consultas | Credencial propia, consultas parametrizadas y restricciones |

## Matriz

Cada fila parte del código real. **Implementado** significa que el control existe y tiene prueba; **Parcial**, que además queda una brecha, anotada en la fila. Las pruebas P01 a P47 están en `pruebas/pruebas-seguridad.sh`, su salida en `pruebas/evidencias/`, y las unitarias en `order-service/src/test/`. Tener dos o más roles está permitido; lo que se impide es aprobar los pedidos propios.

| ID | Categoría STRIDE | Activo u operación | Escenario e impacto | CWE y justificación | Control de mitigación y estado | Evidencia de implementación | Prueba y resultado esperado |
| :---- | :---- | :---- | :---- | :---- | :---- | :---- | :---- |
| S-01 | S · Suplantación | Creación de órdenes | Alguien crea un pedido a nombre de otro poniendo su id en el cuerpo; el pedido y el cobro se atribuyen a la víctima. | CWE-306: sin autenticación en una función crítica, el id enviado por el cliente se aceptaría como identidad. | El interceptor exige Bearer y lo valida contra `/auth/me`; el id del cliente sale del token. **Implementado.** | `AutenticacionInterceptor`; `OrdenService.crear` | P01: sin token, 401. P03: el `clienteId` es el del token. |
| S-02 | S · Suplantación | Emisión y verificación de tokens | Con el secreto de ejemplo de `.env.example` sin cambiar, cualquiera firma un token de administrador y toma el control. | CWE-798: un secreto conocido de antemano permite fabricar identidades válidas. | Secreto por variable de entorno, mínimo 32 caracteres y firma HS256 verificada. **Parcial:** no se rechaza el valor de ejemplo. | `env.schema.ts`; `jwt.strategy.ts` | P31: token firmado con otro secreto, 401. |
| S-03 | S · Suplantación | Inicio de sesión | Un bot prueba contraseñas filtradas hasta entrar en una cuenta ajena. | CWE-307: sin límite de intentos la fuerza bruta es viable. | 5 intentos por minuto y hash ficticio para no revelar si el usuario existe. **Parcial:** sin bloqueo de cuenta ni MFA activo. | `auth.controller.ts`; `auth.service.ts` | P37: tras 5 intentos, 429. |
| S-04 | S · Suplantación | Canal Gateway → Órdenes | Desde la red interna se llama directo a Órdenes haciéndose pasar por el gateway. | CWE-923: el canal no restringe quién es el extremo que llama. | Solo el gateway publica puerto y Órdenes valida el token venga de donde venga. **Parcial:** sin TLS mutuo. | `compose.yaml`; `OrdenesApplication` (registra el interceptor) | P34: solo el gateway publica puertos. P01: sin token, 401. |
| T-01 | T · Manipulación | Precio y total de la orden | El cliente edita el JSON y compra a 0,01; pérdida económica directa. | CWE-472: el precio se trataría como fijo cuando lo controla el cliente. | El cliente solo envía producto y cantidad; el precio viene del servicio de productos, cuya respuesta se valida (id solicitado, formato y límites); total en el servidor con decimales y `CHECK` de precio y subtotal en BD. **Implementado.** | `OrdenService.crear`; `ServiciosExternos.Producto.esValido`; `order-service/db/init.sql` | P03: total calculado. P04: campo `precio`, 400. P27 y P44: la BD rechaza total negativo, precio fuera de límite y subtotal inconsistente. Unitarias `ServiciosExternosTest`. |
| T-02 | T · Manipulación | Estado de la orden | El cliente envía `"estado":"COMPLETED"` y obtiene un pedido dado por pagado. | CWE-915: se modificarían atributos que el cliente no debe controlar. | DTO de lista blanca, estado inicial `PENDING` y máquina de estados. **Implementado.** | `Dtos`; `EstadoOrden` | P04: campo extra, 400. P13: transición inválida, 409. Unitaria `soloTransicionesValidas`. |
| T-03 | T · Manipulación | Cantidades | Cantidades negativas, cero o enormes alteran totales y stock. | CWE-1284: la cantidad no validada llega al cálculo. | Entre 1 y 100 en el DTO, comparación con el stock y `CHECK (quantity BETWEEN 1 AND 100)`. **Implementado.** | `Dtos`; `chk_order_items_quantity` | P05: negativa, 400. P07: sin stock, 409. P26 y P44: la BD rechaza 0 y 101. |
| T-04 | T · Manipulación | Consultas a las bases de datos | SQL en un parámetro lee, altera o borra registros. | CWE-89: la entrada concatenada se ejecutaría como SQL. | Consultas parametrizadas (JPA, SQLAlchemy, TypeORM), ids tipados como UUID y cuenta de Órdenes sin DELETE ni cambios de estructura. **Implementado.** | `OrdenRepository`; `crud/product.py`; `init.sql` | P20: id no UUID, 400. P29: la cuenta del servicio no borra filas ni tablas. |
| R-01 | R · Repudio | Creación de órdenes; auditoría | Un cliente niega haber creado una orden; sin evidencia no se le puede atribuir la compra. | CWE-778: un registro insuficiente de la acción y del actor impide reconstruir la operación. | Fila `ORDEN_CREADA` en `audit_log` (actor, orden, total, fecha y correlación), escrita en la misma transacción; la cuenta del servicio solo puede insertar y leer. Evento también en el log. **Implementado**; un administrador de la BD aún podría alterarla. | `OrdenService.registrar`; `init.sql` (`audit_log`) | P03 y P30: orden y evento con actor, fecha, id y correlación; ningún token en los logs. P45: fila persistida; UPDATE y DELETE denegados. |
| R-02 | R · Repudio | Cambio de estado y eliminación | Un operador o administrador niega una modificación, o queda registrado como hecho un cambio que se revirtió. | CWE-778: sin un historial fiable de cambios confirmados no se atribuye cada transición. | Historial en `audit_log` con estado anterior, nuevo y responsable, dentro de la transacción; el log se escribe **después del commit**; `updated_by` y borrado lógico. **Implementado.** | `OrdenService.registrar` y `auditarTrasCommit` | P12 y P22: cambio y eliminación con responsable. P38 y P45: si hay rollback no queda evento ni fila. |
| R-03 | R · Repudio | Trazabilidad entre Órdenes y sus dependencias | Una petición rechazada o fallida no se puede vincular con sus consultas de identidad y producto. | CWE-223: sin un identificador común se omite información necesaria para reconstruir el incidente. | `X-Request-ID` validado, propagado a Usuarios y Productos y escrito en sus logs; rechazos registrados sin secretos. **Parcial:** el gateway no lo genera ni registra. | `CorrelacionFilter`; `ServiciosExternos`; `ManejadorErrores`; `request-id.middleware.ts`; `main.py` | P30 y P40: mismo id en respuesta y logs. P39: rechazo registrado con su id. |
| I-01 | I · Divulgación | Consulta de órdenes | Un cliente cambia el id de la URL y ve la compra de otro. | CWE-639: autorización basada en una clave que controla el usuario. | Se comprueba el dueño; una orden ajena responde 404 como una inexistente; ids UUID. **Implementado.** | `OrdenService.buscarVisible` | P09: orden ajena, 404. P10: el listado no la incluye. |
| I-02 | I · Divulgación | Listado de usuarios y roles | Cualquiera descarga los datos de todos los clientes. | CWE-862: el recurso quedaría sin control de autorización. | Solo ADMIN, con paginación. **Implementado.** | `users.controller.ts`; `roles.controller.ts` | P15 y P16: operador, 403. P17: administrador, 200. |
| I-03 | I · Divulgación | Contraseñas | Una consulta de usuarios devuelve contraseñas y compromete todas las cuentas. | CWE-256: guardar la contraseña sin protección la expone con cualquier lectura. | Hash Argon2id, columna `select: false` y excluida de las respuestas. **Implementado.** | `user.entity.ts`; `users.service.ts` | P32: el listado no contiene contraseñas ni hashes. |
| I-04 | I · Divulgación | Respuestas de error | El stack trace revela tablas, clases y versiones para preparar el ataque. | CWE-209: el mensaje de error expone información interna. | Errores genéricos RFC 9457; el detalle solo en el log. **Implementado.** | `ManejadorErrores` | P20: respuesta sin trazas. |
| D-01 | D · Denegación de servicio | API Gateway | Un bot satura la única entrada y cae toda la tienda. | CWE-770: se asignan recursos sin límite ni control. | Límite por IP en el gateway (50/s, ráfaga 100) y 100/min en Usuarios, salvo la verificación interna `/auth/me`, para que no frene a todo el sistema. **Parcial:** una sola instancia. | `routes.yml` (`limite`); `traefik.yml`; `app.module.ts` | P36: una ráfaga recibe 429. P42: 120 consultas seguidas a Órdenes, todas atendidas. |
| D-02 | D · Denegación de servicio | Listados | Listados enormes repetidos leen tablas completas y agotan memoria y BD. | CWE-400: el consumo de recursos no está acotado. | Máximo 50 órdenes y 100 productos por página, con índices. **Implementado.** | `OrdenService.listar`; `endpoints/products.py`; `init.sql` | P33: `size=1000` devuelve 50; `limit=1000` en productos, 422. |
| D-03 | D · Denegación de servicio | Dependencias de Usuarios y Productos | Una dependencia se cae o se cuelga y Órdenes acumula peticiones en espera. | CWE-703: la condición excepcional no se manejaría. | Tiempo límite de 2 s al conectar y 4 s al leer, y 503 controlado. **Parcial:** sin circuit breaker. | `ServiciosExternos` | P35 y P47: con Productos o Usuarios detenidos, 503 y nada guardado. |
| D-04 | D · Denegación de servicio | Creación masiva de órdenes | Un bot crea cientos de pedidos sin pagar y bloquea la operación. | CWE-799: no se controla la frecuencia de interacción. | Máximo 10 órdenes pendientes por cliente; un cerrojo por cliente en la BD impide saltarlo con peticiones simultáneas. **Parcial:** sin reserva de stock con vencimiento. | `OrdenService.guardar`; `init.sql` (`order_locks`) | P23: la siguiente responde 429. P41: 20 creaciones simultáneas dejan 10. |
| E-01 | E · Elevación de privilegios | Operaciones de órdenes y productos | Un cliente cambia precios o estados; un operador crea pedidos. | CWE-863: la autorización por rol sería incorrecta. | Cada operación exige su rol, y cancelar es solo del dueño aunque el usuario también sea operador. **Implementado.** | `OrdenController.exigir`; `OrdenService.cancelarPropia`; `endpoints/products.py` | P08, P11, P18 y P43: 403. |
| E-02 | E · Elevación de privilegios | Gestión de usuarios y módulos | El operador gestiona usuarios y roles y se concede privilegios. | CWE-269: privilegios mal gestionados, mayores que los de su función. | Usuarios, roles, asignaciones, módulos y menús solo para ADMIN. **Implementado.** | Controladores de `ms-users-nestjs` | P15 y P16: 403. |
| E-03 | E · Elevación de privilegios | Registro | El atacante añade un rol de administrador al registrarse. | CWE-266: se asignaría un privilegio elegido por el solicitante. | Los campos no declarados se rechazan y el registro asigna siempre CLIENTE. **Implementado.** | `register-user.dto.ts`; `users.service.ts` | P19: campo `rol`, 400. |
| E-04 | E · Elevación de privilegios | Token de acceso | El atacante cambia datos del token para subir de privilegio. | CWE-347: una firma mal verificada permite aceptar el token alterado. | Firma HS256, emisor, audiencia, expiración, tipo y versión; los roles se leen de la BD. **Implementado.** | `jwt.strategy.ts` | P02: firma alterada, 401. P31: otro secreto, 401. |
| E-05 | E · Elevación de privilegios | Aprobación de órdenes | Un usuario cliente y operador aprueba sus propios pedidos sin pagar. | CWE-863: falta la comprobación de separación de funciones. | Nadie cambia el estado de una orden propia y queda quién la cambió. **Implementado.** | `OrdenService.cambiarEstado` | P14: autoaprobación, 403. |
| E-06 | E · Elevación de privilegios | Bases de datos | Al comprometer un servicio se leen o destruyen los datos de los demás. | CWE-653: sin compartimentos, una brecha alcanza todo. | Una BD por servicio, sin puertos publicados. En las tres, la cuenta que crea el esquema es distinta de la de ejecución; esta no es superusuario ni puede cambiar la estructura. **Implementado.** | `compose.yaml`; `*/db/` (esquema y permisos) | P34: sin puertos de BD. P29 y P46: sin DDL ni superusuario. |

## Riesgos residuales (sin control implementado)

| Riesgo | CWE | Situación y siguiente paso |
| :---- | :---- | :---- |
| El tráfico viaja por HTTP y sin TLS hacia MySQL, así que un token puede capturarse | CWE-319 | Solo mitigan el token de 15 minutos y la revocación al cerrar sesión. Falta HTTPS en Traefik y TLS interno. |
| Dos pedidos simultáneos pasan la misma comprobación de stock y se vende de más | CWE-362 | El stock se consulta pero no se reserva ni se descuenta. Requiere que Productos ofrezca una reserva atómica. |
| Un servicio comprometido puede borrar sus propios registros | CWE-778 | Órdenes ya guarda auditoría de solo inserción; faltan los registros centralizados y la auditoría en los otros servicios. |
| Un cambio de precio no deja historial | CWE-778 | Falta auditoría en el servicio de Productos. |
| El login se limita por la IP que ve Usuarios, que es la del gateway: un atacante puede agotar los 5 intentos de todos | CWE-770 | Configurar el proxy de confianza para limitar por la IP real del cliente. |

## Anexo: análisis preliminar de diseño

Primera revisión, hecha solo a partir de la arquitectura y antes de mirar el código. Sus mitigaciones son **propuestas** y varias no se implementaron (por ejemplo triggers, Row Level Security o WAF); la matriz anterior es la que describe el sistema entregado. Riesgo = amenaza × vulnerabilidad, de 1 a 5: de 20 a 25 crítico, de 15 a 19 alto y 12 medio.

| CATEGORÍA | AMENAZA | ESCENARIO | MEDIDA DE MITIGACIÓN | RIESGO (A × V) |
| :---- | :---- | :---- | :---- | :---- |
| **S (SPOOFING)** | Peticiones sin autenticación | Alguien crea un pedido poniendo el ID de otro cliente en la petición y Order Service le cree. | Autenticar con JWT en el API Gateway. El servicio toma el usuario del token, nunca del cuerpo de la petición. | **5 × 5 \= 25 (crítico)** No se comprueba quién envía la petición. |
| **S (SPOOFING)** | Robo del token de sesión | En una red Wi-Fi pública, un atacante captura el token que viaja por HTTP y entra como ese cliente. | HTTPS obligatorio. Tokens de pocos minutos y refresh tokens que se puedan revocar. | **4 × 5 \= 20 (crítico)** El tráfico va sin cifrar. |
| **S (SPOOFING)** | Fuerza bruta contra las cuentas | Un bot prueba contraseñas filtradas de otros sitios hasta entrar, incluso en la cuenta de un operador. | Límite de intentos en el gateway, bloqueo temporal y MFA para operadores y administradores. | **5 × 4 \= 20 (crítico)** Se permiten intentos ilimitados. |
| **S (SPOOFING)** | Alguien se hace pasar por el API Gateway | Desde la red interna, un atacante llama directo a Order Service como si fuera el gateway. | Servicios en una red privada y mTLS o token de servicio entre ellos. Cada servicio valida el JWT por su cuenta. | **3 × 5 \= 15 (alto)** Los servicios confían en cualquier llamada. |
| **T (TAMPERING)** | Precio o cantidad manipulados | El cliente edita el JSON del pedido y compra una laptop en 1 dólar, o envía cantidades negativas. | Order Service toma el precio de Product Service y calcula el total. En la BD: CHECK (cantidad \> 0\) y CHECK (total \> 0). | **5 × 5 \= 25 (crítico)** Se confía en los datos del cliente. |
| **T (TAMPERING)** | Estado del pedido alterado | Al crear el pedido, el cliente agrega "estado": "PAGADO" y el sistema lo guarda así. | El estado lo fija el servidor. En la BD: DEFAULT 'PENDIENTE' y un trigger que solo permita cambios de estado válidos. | **4 × 5 \= 20 (crítico)** Se aceptan campos que el cliente no debería enviar. |
| **T (TAMPERING)** | Inyección SQL | Al consultar productos o usuarios, alguien escribe SQL en el parámetro y modifica o borra registros. | Consultas parametrizadas u ORM, validación de entradas y un usuario de BD sin permiso para borrar tablas. | **4 × 5 \= 20 (crítico)** La entrada llega directo a la consulta. |
| **T (TAMPERING)** | Peticiones modificadas en el camino | Un intermediario cambia la cantidad o el producto mientras la petición viaja al gateway. | TLS 1.2 o superior con HSTS, y TLS también entre el gateway y los servicios. | **3 × 5 \= 15 (alto)** HTTP deja leer y editar el mensaje. |
| **R (REPUDIATION)** | Un cliente niega haber comprado | Reclama que nunca hizo el pedido y no hay cómo saber quién lo creó, desde qué IP ni a qué hora. | Tabla de auditoría con usuario, IP y fecha de cada pedido, más un correo de confirmación. | **4 × 4 \= 16 (alto)** No queda evidencia de la compra. |
| **R (REPUDIATION)** | Cambios de productos sin responsable | Un producto aparece a 10 dólares y nadie puede decir quién lo actualizó. | Trigger en la BD de productos que guarde valor anterior, valor nuevo, usuario y fecha en una tabla donde solo se pueda insertar. | **3 × 5 \= 15 (alto)** La actualización pisa el dato anterior. |
| **R (REPUDIATION)** | Borrado de logs | Después de entrar a un servicio, el atacante borra los registros locales para no dejar rastro. | Logs centralizados en otro servidor, con un ID por petición creado en el gateway y una alerta si un servicio deja de enviarlos. | **3 × 4 \= 12 (medio)** Los logs están en el mismo equipo atacado. |
| **I (INFORMATION DISCLOSURE)** | Listado de usuarios abierto | Cualquiera llama a listar usuarios y descarga los datos de todos los clientes. | Solo para administradores, con paginación y respuestas que traigan únicamente los campos necesarios (DTO). | **5 × 5 \= 25 (crítico)** El endpoint no tiene control de acceso. |
| **I (INFORMATION DISCLOSURE)** | Consulta de pedidos ajenos | Un cliente cambia /orders/15 por /orders/16 y ve qué compró otra persona. | Verificar que el pedido sea del usuario del token. En la BD: UUID como ID y Row Level Security. | **5 × 5 \= 25 (crítico)** No se revisa quién es el dueño del pedido. |
| **I (INFORMATION DISCLOSURE)** | Fuga de contraseñas | Consultar usuarios devuelve el campo de la contraseña, que además está guardada en texto plano. | Guardar solo el hash (Argon2 o bcrypt) y excluir ese campo de toda respuesta. | **4 × 5 \= 20 (crítico)** Un solo acceso expone todas las cuentas. |
| **I (INFORMATION DISCLOSURE)** | Errores con detalles internos | Una petición mal formada devuelve el stack trace con nombres de tablas y versiones. | Mensaje genérico para el cliente y el detalle solo en los logs. | **4 × 3 \= 12 (medio)** El error le da pistas al atacante. |
| **D (DENIAL OF SERVICE)** | Saturación del API Gateway | Un bot manda miles de peticiones por segundo. Como es la única entrada, se cae toda la tienda. | Rate limiting, WAF o CDN y más de una instancia del gateway. | **4 × 5 \= 20 (crítico)** Es un punto único de falla. |
| **D (DENIAL OF SERVICE)** | Listados sin límite | Alguien pide listar productos una y otra vez, y cada llamada lee la tabla completa. | Paginación con tope máximo, índices, caché y statement\_timeout en la BD. | **4 × 4 \= 16 (alto)** No hay tope de resultados ni de llamadas. |
| **D (DENIAL OF SERVICE)** | Fallo en cascada | Product Service se cuelga, Order Service se queda esperando y ya no se pueden crear pedidos. | Timeouts, circuit breaker y health checks. | **3 × 4 \= 12 (medio)** Order depende de Product sin tiempo límite. |
| **D (DENIAL OF SERVICE)** | Pedidos falsos en masa | Un bot genera cientos de pedidos sin pagar y el stock aparece agotado para los clientes reales. | Límite de pedidos por usuario y reserva de stock que venza si no llega el pago. | **3 × 4 \= 12 (medio)** Se puede reservar sin límite y sin pagar. |
| **E (ELEVATION OF PRIVILEGE)** | Usuario con dos roles (cliente y operador) | Como operador aprueba sus propios pedidos sin haberlos pagado. | En la BD: CHECK (aprobado\_por \<\> cliente\_id) y un trigger que impida pasar a APROBADO sin aprobador y sin pago confirmado. | **4 × 5 \= 20 (crítico)** No hay separación de funciones. |
| **E (ELEVATION OF PRIVILEGE)** | Registro como administrador | Al registrarse, el atacante agrega "rol": "admin" al JSON y la cuenta queda con ese rol. | DTO con lista blanca de campos. En la BD: rol con DEFAULT 'cliente' y GRANT por columnas, para que el servicio no pueda escribirlo. | **4 × 5 \= 20 (crítico)** El rol sale de lo que envía el cliente. |
| **E (ELEVATION OF PRIVILEGE)** | Cliente con funciones de administrador | Un cliente llama a registrar o actualizar productos y cambia los precios a su gusto. | Control de roles en el gateway y en cada servicio, negando todo lo que no esté permitido. | **5 × 5 \= 25 (crítico)** No se revisan los roles. |
| **E (ELEVATION OF PRIVILEGE)** | Token alterado | El atacante cambia el rol dentro del JWT y el servicio lo acepta sin revisar la firma. | Verificar firma y expiración en cada servicio y rechazar tokens con alg "none". | **3 × 5 \= 15 (alto)** La firma no se valida. |
| **E (ELEVATION OF PRIVILEGE)** | Salto de un servicio a las otras bases | Comprometen Product Service y, como todos usan el mismo usuario de BD, leen usuarios y pedidos. | Una base y un usuario por servicio, con GRANT solo sobre lo suyo. | **3 × 4 \= 12 (medio)** Una sola credencial abre todo. |
