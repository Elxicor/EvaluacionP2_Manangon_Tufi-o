#!/usr/bin/env bash
# Ordenes de ejemplo creadas por la API: asi los ids de cliente y producto son los reales
# y precios y totales pasan por las mismas validaciones que cualquier pedido.
# Ejecutar despues de users-seed. Si el cliente ya tiene ordenes no crea mas.
set -euo pipefail
G=${GATEWAY:-http://localhost:8088}/api/v1

json() { python -c "import sys,json;d=json.load(sys.stdin);print($1)"; }

for usuario in mgomez lcastro; do
  token=$(curl -sf -X POST "$G/auth/login" -H 'Content-Type: application/json' \
    -d "{\"identifier\":\"$usuario\",\"password\":\"ClaveSegura2026!\"}" | json "d['accessToken']")
  auth="Authorization: Bearer $token"
  if [ "$(curl -sf "$G/orders" -H "$auth" | json "d['totalElementos']")" != 0 ]; then
    echo "$usuario ya tiene ordenes"; continue
  fi
  items=$(curl -sf "$G/products/?limit=2" -H "$auth" |
    json "json.dumps([{'productoId':p['id'],'cantidad':1} for p in d])")
  curl -sf -X POST "$G/orders" -H "$auth" -H 'Content-Type: application/json' \
    -d "{\"observaciones\":\"orden de ejemplo\",\"items\":$items}" | json "'orden %s total %s' % (d['id'], d['total'])"
done
