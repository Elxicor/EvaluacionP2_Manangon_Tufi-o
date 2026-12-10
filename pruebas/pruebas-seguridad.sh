#!/usr/bin/env bash
# Pruebas de integracion y seguridad contra el stack levantado con `docker compose up -d --build`.
# Uso: bash pruebas/pruebas-seguridad.sh      (requiere curl, python y docker compose)
# Las pruebas P25-P47 consultan MySQL, detienen productos un momento y agotan el limite de login.
# Cada linea muestra: numero de prueba, descripcion, codigo esperado y codigo obtenido.

cd "$(dirname "$0")/.." || exit 1
G=${GATEWAY:-http://localhost:8088}/api/v1
R=$(mktemp)
FALLOS=0

login() { # el login admite 5 intentos por minuto: ante un 429 espera y reintenta
  local cuerpo
  for _ in 1 2 3; do
    cuerpo=$(curl -s -X POST "$G/auth/login" -H 'Content-Type: application/json' \
      -d "{\"identifier\":\"$1\",\"password\":\"ClaveSegura2026!\"}")
    case $cuerpo in *accessToken*) break ;; esac
    echo "      login de $1 limitado, esperando 61 s" >&2; sleep 61
  done
  echo "$cuerpo" | python -c "import sys,json;print(json.load(sys.stdin)['accessToken'])"
}
sql() { echo "$1" | docker compose exec -T order-db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N order_db' 2>&1 | tr -d '\r'; }
sql_app() { echo "$1" | docker compose exec -T order-db sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" -N order_db' 2>&1 | tr -d '\r'; }
conteo() { sql "SELECT CONCAT((SELECT COUNT(*) FROM orders),'/',(SELECT COUNT(*) FROM order_items),'/',(SELECT COALESCE(SUM(CRC32(CONCAT(HEX(id),status,version,total,IFNULL(deleted_at,'')))),0) FROM orders))"; }
rechazar() { # rechazar "P01" "descripcion" esperado argumentos-de-curl...  (ademas exige que la BD no cambie)
  local antes; antes=$(conteo)
  probar "$1" "$2" "$3" "$(pedir "${@:4}")"
  probar "$1" "      la BD no cambia" "$antes" "$(conteo)"
}
pg_sql() { echo "$2" | docker compose exec -T "$1-db" sh -c 'PGPASSWORD="${APP_PASSWORD:-$POSTGRES_PASSWORD}" psql -h 127.0.0.1 -U "$1" -d "$2" -tA' _ "$1_app" "$1_db" 2>&1 | tr -d '\r'; }
contiene() { case $1 in *"$2"*) echo si ;; *) echo "no: $1" ;; esac; }
pedir() { curl -s -o "$R" -w '%{http_code}' "$@"; }
campo() { python -c "import sys,json;d=json.load(open(sys.argv[1]));print(eval(sys.argv[2]))" "$R" "$1"; }
probar() { # probar "P01" "descripcion" esperado obtenido
  if [ "$3" = "$4" ]; then echo "OK    $1 $2 (esperado $3)"; else echo "FALLO $1 $2 (esperado $3, obtenido $4)"; cat "$R"; echo; FALLOS=$((FALLOS+1)); fi
}
orden() { echo "{\"items\":[{\"productoId\":\"$1\",\"cantidad\":$2}]}"; }
JSON=(-H 'Content-Type: application/json')

CLIENTE=$(login mgomez); CLIENTE2=$(login lcastro); OPERADOR=$(login amendoza)
MIXTO=$(login cvega); ADMIN=$(login jperez)

pedir "$G/products/?limit=5" -H "Authorization: Bearer $CLIENTE" >/dev/null
P1=$(campo "d[0]['id']"); P2=$(campo "d[1]['id']")

rechazar P01 "Sin token no se accede a ordenes" 401 "$G/orders"
rechazar P02 "Token con firma alterada" 401 "$G/orders" -H "Authorization: Bearer ${CLIENTE}x"

probar P03 "Cliente crea orden (precio y total los pone el servidor)" 201 \
  "$(pedir -X POST $G/orders -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" \
     -d "{\"observaciones\":\"prueba\",\"items\":[{\"productoId\":\"$P1\",\"cantidad\":2},{\"productoId\":\"$P2\",\"cantidad\":1}]}")"
ORDEN=$(campo "d['id']"); echo "      total calculado: $(campo "d['total']")  clienteId: $(campo "d['clienteId']")"

rechazar P04 "Campos extra estado/precio en el JSON" 400 \
  -X POST "$G"/orders -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" \
     -d "{\"estado\":\"COMPLETED\",\"items\":[{\"productoId\":\"$P1\",\"cantidad\":1,\"precio\":0.01}]}"
rechazar P05 "Cantidad negativa" 400 -X POST "$G"/orders -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" -d "$(orden $P1 -3)"
rechazar P06 "Producto que no existe en el servicio de productos" 422 \
  -X POST "$G"/orders -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" -d "$(orden 00000000-0000-4000-8000-000000000000 1)"
rechazar P07 "Stock insuficiente" 409 -X POST "$G"/orders -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" -d "$(orden $P1 100)"
rechazar P08 "Operador intenta crear una orden" 403 -X POST "$G"/orders -H "Authorization: Bearer $OPERADOR" "${JSON[@]}" -d "$(orden $P1 1)"
rechazar P09 "Cliente consulta la orden de otro cliente" 404 "$G"/orders/$ORDEN -H "Authorization: Bearer $CLIENTE2"
pedir "$G/orders" -H "Authorization: Bearer $CLIENTE2" >/dev/null
probar P10 "Listado del cliente no incluye ordenes ajenas" True "$(campo "all(o['id']!='$ORDEN' for o in d['contenido'])")"
rechazar P11 "Cliente intenta cambiar el estado" 403 \
  -X PATCH "$G"/orders/$ORDEN/status -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" -d '{"estado":"COMPLETED"}'
probar P12 "Operador confirma la orden (queda registrado quien)" 200 \
  "$(pedir -X PATCH $G/orders/$ORDEN/status -H "Authorization: Bearer $OPERADOR" "${JSON[@]}" -d '{"estado":"CONFIRMED"}')"
echo "      actualizadoPor: $(campo "d['actualizadoPor']")"
rechazar P13 "Transicion invalida CONFIRMED -> PENDING" 409 \
  -X PATCH "$G"/orders/$ORDEN/status -H "Authorization: Bearer $OPERADOR" "${JSON[@]}" -d '{"estado":"PENDING"}'

pedir -X POST $G/orders -H "Authorization: Bearer $MIXTO" "${JSON[@]}" -d "$(orden $P2 1)" >/dev/null
PROPIA=$(campo "d['id']")
rechazar P14 "Usuario cliente+operador aprueba su propia orden" 403 \
  -X PATCH "$G"/orders/$PROPIA/status -H "Authorization: Bearer $MIXTO" "${JSON[@]}" -d '{"estado":"CONFIRMED"}'

probar P15 "Operador lista usuarios" 403 "$(pedir $G/users -H "Authorization: Bearer $OPERADOR")"
probar P16 "Operador lista roles" 403 "$(pedir $G/roles -H "Authorization: Bearer $OPERADOR")"
probar P17 "Administrador lista usuarios" 200 "$(pedir $G/users -H "Authorization: Bearer $ADMIN")"
probar P18 "Cliente intenta crear un producto" 403 \
  "$(pedir -X POST $G/products/ -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" \
     -d '{"sku":"HACK-1","nombre":"Hack","precio_venta":1,"stock":1,"stock_minimo":0}')"
probar P19 "Registro enviando un rol en el JSON" 400 \
  "$(pedir -X POST $G/users/register "${JSON[@]}" -d '{"rol":"ADMIN","roleId":"00000000-0000-4000-8000-000000000000"}')"
probar P19 "El rechazo se debe al campo rol" si "$(contiene "$(cat "$R")" 'property rol should not exist')"
probar P20 "UUID invalido: error generico sin stack trace" 400 "$(pedir $G/orders/abc -H "Authorization: Bearer $CLIENTE")"
grep -qi "exception\|at ec\.\|hibernate" "$R" && { echo "FALLO P20 la respuesta expone detalles internos"; FALLOS=$((FALLOS+1)); }

probar P21 "Cliente cancela su propia orden PENDING" 200 "$(pedir -X POST $G/orders/$PROPIA/cancel -H "Authorization: Bearer $MIXTO")"
probar P22 "Administrador elimina (logico) la orden" 204 "$(pedir -X DELETE $G/orders/$PROPIA -H "Authorization: Bearer $ADMIN")"
probar P22 "La orden eliminada ya no se encuentra" 404 "$(pedir $G/orders/$PROPIA -H "Authorization: Bearer $ADMIN")"

ULTIMO=201
for _ in $(seq 1 11); do
  ULTIMO=$(pedir -X POST $G/orders -H "Authorization: Bearer $CLIENTE2" "${JSON[@]}" -d "$(orden $P2 1)")
  [ "$ULTIMO" = 429 ] && break
done
probar P23 "Limite de ordenes pendientes por cliente" 429 "$ULTIMO"

CODIGOS=$(curl -s -o /dev/null -w '%{http_code}\n' --parallel --parallel-max 20 -X POST -H "Authorization: Bearer $MIXTO" "${JSON[@]}" -d "$(orden $P2 1)" "$G/orders?n=[1-20]" 2>/dev/null)
probar P41 "20 creaciones simultaneas no superan las 10 pendientes" 10 \
  "$(sql "SELECT COUNT(*) FROM orders WHERE status='PENDING' AND deleted_at IS NULL AND user_id=(SELECT user_id FROM orders ORDER BY created_at DESC LIMIT 1)")"
CODIGOS=$(curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $ADMIN" "$G/orders?n=[1-120]")
probar P42 "Ordenes no queda bloqueado por el limite de Usuarios (120 consultas)" 120 "$(grep -c '^200' <<<"$CODIGOS")"
probar P24 "Health del servicio de ordenes por el gateway" 200 "$(pedir $G/health/orders)"

# --- Restricciones y transaccion en la base de datos
ANTES=$(conteo)
SALIDA=$(sql_app "INSERT INTO order_items (id,order_id,product_id,product_name,product_sku,unit_price,quantity,subtotal) SELECT UUID_TO_BIN(UUID()),id,UUID_TO_BIN(UUID()),'x','x',1,0,0 FROM orders LIMIT 1")
probar P26 "La BD rechaza cantidad 0 (CHECK)" si "$(contiene "$SALIDA" chk_order_items_quantity)"
SALIDA=$(sql_app "UPDATE orders SET total=-1 LIMIT 1")
probar P27 "La BD rechaza un total negativo (CHECK)" si "$(contiene "$SALIDA" chk_orders_total)"
probar P27 "Tras P26 y P27 no cambian las filas" "$ANTES" "$(conteo)"

# Un disparador temporal hace fallar el segundo item: la orden y el primero deben revertirse.
trap 'sql "DROP TRIGGER IF EXISTS t_falla" >/dev/null' EXIT
sql "DELIMITER //
CREATE TRIGGER t_falla BEFORE INSERT ON order_items FOR EACH ROW BEGIN IF NEW.quantity = 7 THEN SIGNAL SQLSTATE '45000'; END IF; END//"
ANTES=$(conteo)
probar P28 "Fallo al guardar el segundo item" 500 \
  "$(pedir -X POST $G/orders -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" \
     -d "{\"items\":[{\"productoId\":\"$P1\",\"cantidad\":1},{\"productoId\":\"$P2\",\"cantidad\":7}]}")"
probar P28 "La transaccion se revierte: ni orden ni items" "$ANTES" "$(conteo)"
sql "DROP TRIGGER t_falla" >/dev/null

probar P29 "La cuenta del servicio no puede borrar filas" si "$(contiene "$(sql_app 'DELETE FROM order_items WHERE 1=0')" denied)"
probar P29 "La cuenta del servicio no puede borrar tablas" si "$(contiene "$(sql_app 'DROP TABLE tabla_inexistente')" denied)"

# --- Auditoria, tokens, datos expuestos y limites
ID_PETICION=prueba-$RANDOM$RANDOM
CABECERAS=$(curl -s -D - -o "$R" -X POST $G/orders -H "Authorization: Bearer $CLIENTE" -H "X-Request-ID: $ID_PETICION" "${JSON[@]}" -d "$(orden $P1 1)" | tr -d '\r')
probar P30 "La respuesta devuelve el identificador de correlacion" si "$(contiene "$CABECERAS" "$ID_PETICION")"
probar P30 "La auditoria lo registra" si "$(contiene "$(docker compose logs orders 2>&1 | grep ORDEN_CREADA | tail -1)" "$ID_PETICION")"
EVENTO=$(docker compose logs orders 2>&1 | grep ORDEN_CREADA | tail -1)
NUEVA=$(campo "d['id']"); ACTOR=$(campo "d['clienteId']")
probar P30 "El evento identifica la orden creada" si "$(contiene "$EVENTO" "orden=$NUEVA")"
probar P30 "El evento identifica al cliente" si "$(contiene "$EVENTO" "cliente=$ACTOR")"
probar P30 "La BD conserva cliente y fecha de la orden" 1 \
  "$(sql "SELECT COUNT(*) FROM orders WHERE id=UUID_TO_BIN('$NUEVA') AND user_id=UUID_TO_BIN('$ACTOR') AND created_at IS NOT NULL")"
probar P30 "Los registros no contienen tokens" 0 "$(docker compose logs orders users products 2>&1 | grep -c 'eyJ')"

# Un cambio de estado que se revierte no puede dejar un evento de exito.
sql "CREATE TRIGGER t_falla BEFORE UPDATE ON orders FOR EACH ROW SIGNAL SQLSTATE '45000'" >/dev/null
probar P38 "Fallo al confirmar la orden" 500 \
  "$(pedir -X PATCH $G/orders/$NUEVA/status -H "Authorization: Bearer $OPERADOR" "${JSON[@]}" -d '{"estado":"CONFIRMED"}')"
sql "DROP TRIGGER t_falla" >/dev/null
probar P38 "No queda evento de un cambio revertido" 0 "$(docker compose logs orders 2>&1 | grep -c "ORDEN_ESTADO orden=$NUEVA")"
probar P38 "La orden sigue en PENDING" PENDING "$(sql "SELECT status FROM orders WHERE id=UUID_TO_BIN('$NUEVA')")"

RECHAZO=rechazo-$RANDOM$RANDOM
pedir $G/orders -H "X-Request-ID: $RECHAZO" >/dev/null
sleep 1
probar P39 "La peticion rechazada se registra con su identificador" si \
  "$(contiene "$(docker compose logs orders 2>&1 | grep "$RECHAZO")" "PETICION_RECHAZADA status=401")"
probar P40 "El identificador de la orden llega a Usuarios" si \
  "$(docker compose logs users 2>&1 | grep -q "$ID_PETICION" && echo si || echo no)"
probar P40 "El identificador de la orden llega a Productos" si \
  "$(docker compose logs products 2>&1 | grep -q "$ID_PETICION" && echo si || echo no)"

# --- Cancelacion ajena con doble rol
pedir -X POST "$G/orders" -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" -d "$(orden $P1 1)" >/dev/null
AJENA=$(campo "d['id']")
rechazar P43 "Cliente+operador intenta cancelar la orden de otro cliente" 403 -X POST "$G/orders/$AJENA/cancel" -H "Authorization: Bearer $MIXTO"

# --- Restricciones PK, FK, NOT NULL, UNIQUE y limites
ANTES=$(conteo)
violar() { probar P44 "La BD rechaza $1" si "$(contiene "$(sql_app "$2")" "$3")"; }
COLS="order_items (id,order_id,product_id,product_name,product_sku,unit_price,quantity,subtotal)"
violar "una clave primaria repetida" "INSERT INTO orders SELECT * FROM orders LIMIT 1" "Duplicate entry"
violar "un item sin orden (FK)" "INSERT INTO $COLS VALUES (UUID_TO_BIN(UUID()),UUID_TO_BIN(UUID()),UUID_TO_BIN(UUID()),'x','x',1,1,1)" fk_order_items_order
violar "un producto repetido en la orden (UNIQUE)" "INSERT INTO $COLS SELECT UUID_TO_BIN(UUID()),order_id,product_id,'x','x',1,1,1 FROM order_items LIMIT 1" uq_order_items_product
violar "un item sin nombre (NOT NULL)" "INSERT INTO $COLS SELECT UUID_TO_BIN(UUID()),id,UUID_TO_BIN(UUID()),NULL,'x',1,1,1 FROM orders LIMIT 1" "cannot be null"
violar "cantidad 101" "INSERT INTO $COLS SELECT UUID_TO_BIN(UUID()),id,UUID_TO_BIN(UUID()),'x','x',1,101,101 FROM orders LIMIT 1" chk_order_items_quantity
violar "un precio fuera de limite" "INSERT INTO $COLS SELECT UUID_TO_BIN(UUID()),id,UUID_TO_BIN(UUID()),'x','x',1000001,1,1000001 FROM orders LIMIT 1" chk_order_items_price
violar "un subtotal inconsistente" "INSERT INTO $COLS SELECT UUID_TO_BIN(UUID()),id,UUID_TO_BIN(UUID()),'x','x',10,2,1 FROM orders LIMIT 1" chk_order_items_subtotal
probar P44 "Tras las violaciones no cambia la BD" "$ANTES" "$(conteo)"

# --- Auditoria persistente y minimo privilegio en las tres bases
probar P45 "La auditoria queda en la BD con actor y correlacion" 1 \
  "$(sql "SELECT COUNT(*) FROM audit_log WHERE action='ORDEN_CREADA' AND order_id=UUID_TO_BIN('$NUEVA') AND actor_id=UUID_TO_BIN('$ACTOR') AND request_id='$ID_PETICION'")"
probar P45 "Un cambio revertido no deja auditoria" 0 "$(sql "SELECT COUNT(*) FROM audit_log WHERE action='ORDEN_ESTADO' AND order_id=UUID_TO_BIN('$NUEVA')")"
probar P45 "La cuenta del servicio no puede alterar la auditoria" si "$(contiene "$(sql_app 'UPDATE audit_log SET action=1 WHERE 1=0')" denied)"
probar P45 "La cuenta del servicio no puede borrar la auditoria" si "$(contiene "$(sql_app 'DELETE FROM audit_log WHERE 1=0')" denied)"
probar P45 "Los registros no contienen contrasenas ni claves" 0 "$(docker compose logs 2>&1 | grep -cE 'ClaveSegura|replace_with_|argon2id')"
for n in users product; do
  probar P46 "La cuenta de ejecucion de $n no es superusuario" f "$(pg_sql $n "SELECT rolsuper FROM pg_roles WHERE rolname=current_user")"
  probar P46 "La cuenta de ejecucion de $n no puede crear tablas" si "$(contiene "$(pg_sql $n 'CREATE TABLE intruso(x int)')" denied)"
done

FALSO=$(python -c "
import base64,hmac,hashlib,json,sys,time
b=lambda d:base64.urlsafe_b64encode(d).rstrip(b'=').decode()
h,p,_=sys.argv[1].split('.')
m=h+'.'+p
print(m+'.'+b(hmac.new(b'secreto-del-atacante-de-32-caracteres',m.encode(),hashlib.sha256).digest()))" "$ADMIN")
probar P31 "Token de administrador firmado con otro secreto" 401 "$(pedir $G/users -H "Authorization: Bearer $FALSO")"

pedir $G/users -H "Authorization: Bearer $ADMIN" >/dev/null
probar P32 "El listado de usuarios no expone contrasenas ni hashes" 0 "$(grep -ciE 'password|argon2' "$R")"

pedir "$G/orders?size=1000" -H "Authorization: Bearer $ADMIN" >/dev/null
probar P33 "El listado de ordenes se limita a 50 por pagina" 50 "$(campo "d['tamanio']")"
probar P33 "Productos rechaza limit=1000" 422 "$(pedir "$G/products/?limit=1000" -H "Authorization: Bearer $CLIENTE")"

probar P34 "Solo el gateway publica puertos" gateway \
  "$(docker compose config --format json | python -c "import sys,json;print(' '.join(n for n,s in json.load(sys.stdin)['services'].items() if s.get('ports')))")"

ANTES=$(conteo)
docker compose stop products >/dev/null 2>&1
probar P35 "Servicio de productos caido: 503 controlado" 503 \
  "$(pedir -X POST $G/orders -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" -d "$(orden $P1 1)")"
probar P35 "Sin dependencia no se guarda nada" "$ANTES" "$(conteo)"
docker compose up -d --wait products >/dev/null 2>&1

# --- Usuarios caido
ANTES=$(conteo)
docker compose stop users >/dev/null 2>&1
probar P47 "Servicio de usuarios caido: 503 controlado" 503 \
  "$(pedir -X POST $G/orders -H "Authorization: Bearer $CLIENTE" "${JSON[@]}" -d "$(orden $P1 1)")"
probar P47 "Sin identidad verificada no se guarda nada" "$ANTES" "$(conteo)"
docker compose up -d --wait users >/dev/null 2>&1

CODIGOS=$(curl -s -o /dev/null -w '%{http_code}\n' --parallel --parallel-max 150 "$G/health/orders?n=[1-600]" 2>/dev/null)
probar P36 "El gateway limita rafagas de peticiones" si "$(grep -q 429 <<<"$CODIGOS" && echo si || echo no)"
sleep 3

for _ in $(seq 1 6); do
  ULTIMO=$(pedir -X POST $G/auth/login "${JSON[@]}" -d '{"identifier":"mgomez","password":"incorrecta"}')
done
probar P37 "Fuerza bruta contra el login" 429 "$ULTIMO"

rm -f "$R"
echo; [ "$FALLOS" = 0 ] && echo "Todas las pruebas pasaron" || echo "$FALLOS prueba(s) fallaron"
exit "$FALLOS"
