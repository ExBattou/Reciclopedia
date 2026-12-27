#!/usr/bin/env bash
# =============================================================================
# Reciclopedia UADE - CLD-03
# Verificacion de la API REST de Supabase (PostgREST + Leaderboard + Storage)
#
# Destino en el repo: supabase/verify_cld03.sh
# Uso:   bash supabase/verify_cld03.sh
#
# Credenciales: NO van hardcodeadas (el repo es publico). Se toman de:
#   1. Variables de entorno SUPABASE_URL y SUPABASE_KEY, o
#   2. local.properties, claves "supabase.url" y "supabase.key"
#
# Cubre el DoD de CLD-03: POST /rest/v1/waste_scans, GET /rest/v1/faculties,
# GET /rest/v1/v_faculty_leaderboard, POST /storage/v1/object/scan-images/{id}.jpg
# y la validacion de RLS + GRANT.
# =============================================================================

set -uo pipefail

PASS=0; FAIL=0
green() { printf '\033[32m%s\033[0m' "$1"; }
red()   { printf '\033[31m%s\033[0m' "$1"; }

ok()   { PASS=$((PASS+1)); printf '  [%s] %s\n' "$(green PASS)" "$1"; }
bad()  { FAIL=$((FAIL+1)); printf '  [%s] %s\n' "$(red FAIL)" "$1"; }
head_() { printf '\n\033[1m%s\033[0m\n' "$1"; }

# --- Credenciales -----------------------------------------------------------
PROPS="$(dirname "$0")/../local.properties"
if [[ -z "${SUPABASE_URL:-}" && -f "$PROPS" ]]; then
  SUPABASE_URL=$(grep -E '^[[:space:]]*supabase\.url[[:space:]]*=' "$PROPS" | head -1 | cut -d= -f2- | tr -d ' \r')
fi
if [[ -z "${SUPABASE_KEY:-}" && -f "$PROPS" ]]; then
  SUPABASE_KEY=$(grep -E '^[[:space:]]*supabase\.(anonKey|key|publishableKey)[[:space:]]*=' "$PROPS" | head -1 | cut -d= -f2- | tr -d ' \r')
fi
SUPABASE_URL="${SUPABASE_URL:-}"; SUPABASE_KEY="${SUPABASE_KEY:-}"
SUPABASE_URL="${SUPABASE_URL%/}"

if [[ -z "$SUPABASE_URL" || -z "$SUPABASE_KEY" ]]; then
  echo "ERROR: faltan credenciales."
  echo "  export SUPABASE_URL=https://<ref>.supabase.co"
  echo "  export SUPABASE_KEY=sb_publishable_..."
  echo "  (o agregar supabase.url / supabase.anonKey en local.properties)"
  exit 2
fi

H_KEY="apikey: $SUPABASE_KEY"
H_AUTH="Authorization: Bearer $SUPABASE_KEY"
REST="$SUPABASE_URL/rest/v1"
STORAGE="$SUPABASE_URL/storage/v1"

# code <method> <url> [extra curl args...]  -> imprime solo el HTTP status
code() { local m=$1 u=$2; shift 2; curl -s -o /dev/null -w '%{http_code}' -X "$m" "$u" -H "$H_KEY" -H "$H_AUTH" "$@"; }
# body <method> <url> [...] -> imprime el cuerpo
body() { local m=$1 u=$2; shift 2; curl -s -X "$m" "$u" -H "$H_KEY" -H "$H_AUTH" "$@"; }

# --- 0. Preflight -----------------------------------------------------------
head_ "0. Preflight"
HOST=$(printf '%s' "$SUPABASE_URL" | sed -E 's#^https?://##; s#/.*##')

# Un solo curl nos dice todo. No usamos nslookup: en Git Bash devuelve exit 0
# aunque el nombre no exista, y daba un PASS falso.
# Ojo: NO usar "$REST/" como health check. Supabase sirve ahi la spec OpenAPI
# y la tiene cerrada: devuelve 401 siempre, con o sin credenciales validas.
# Hay que pegarle a un endpoint real.
HTTP=$(curl -s -o /dev/null -w '%{http_code}' --max-time 20 \
         -H "$H_KEY" -H "$H_AUTH" "$REST/faculties?select=code&limit=1"); CURL_RC=$?

case "$CURL_RC" in
  6)
    bad "DNS: $HOST no resuelve"
    echo
    echo "  Supabase retira el hostname cuando un proyecto del tier Free queda"
    echo "  pausado por inactividad (~7 dias), y tambien si fue borrado."
    echo "  Entra al dashboard y hace Restore project. Sin eso CLD-03 no se"
    echo "  puede verificar: no hay credencial que arregle un nombre que no existe."
    exit 1 ;;
  7)
    bad "$HOST resuelve pero rechaza la conexion"
    echo "  El proyecto puede estar arrancando todavia. Espera un minuto y reintenta."
    exit 1 ;;
  28)
    bad "timeout contra $HOST"; exit 1 ;;
  0) ok "$HOST alcanzable" ;;
  *)
    bad "curl fallo con codigo $CURL_RC"; exit 1 ;;
esac

if [[ "$HTTP" == "200" ]]; then
  ok "PostgREST responde (HTTP $HTTP)"
elif [[ "$HTTP" == "401" ]]; then
  bad "PostgREST responde 401: la key es invalida para este proyecto"; exit 1
else
  bad "PostgREST devolvio HTTP $HTTP"; exit 1
fi

# --- 1. Catalogo de facultades ----------------------------------------------
head_ "1. GET /rest/v1/faculties"
FAC=$(body GET "$REST/faculties?select=code,name&order=code")
[[ "$(code GET "$REST/faculties?select=code")" == "200" ]] && ok "HTTP 200" || bad "no devuelve 200"
N=$(printf '%s' "$FAC" | grep -o '"code"' | wc -l | tr -d ' ')
[[ "$N" == "7" ]] && ok "7 facultades cargadas" || bad "se esperaban 7 facultades, hay $N"
for C in FACE FADI FAEN FAIN FAJU FARU FASA; do
  printf '%s' "$FAC" | grep -q "\"$C\"" && ok "$C presente" || bad "$C falta"
done

# --- 2. Vistas ---------------------------------------------------------------
head_ "2. Vistas de ranking e impacto"
LB=$(body GET "$REST/v_faculty_leaderboard?select=*&order=position")
[[ "$(code GET "$REST/v_faculty_leaderboard?select=faculty_code")" == "200" ]] \
  && ok "v_faculty_leaderboard HTTP 200 (GRANT select OK)" || bad "v_faculty_leaderboard no accesible"
NLB=$(printf '%s' "$LB" | grep -o '"faculty_code"' | wc -l | tr -d ' ')
[[ "$NLB" == "7" ]] && ok "leaderboard lista las 7 facultades (left join OK)" \
                    || bad "leaderboard devuelve $NLB filas, se esperaban 7"
[[ "$(code GET "$REST/v_campus_impact?select=total_scans")" == "200" ]] \
  && ok "v_campus_impact HTTP 200" || bad "v_campus_impact no accesible"

# --- 3. Insert de un escaneo -------------------------------------------------
head_ "3. POST /rest/v1/waste_scans"
SCAN_ID=$(uuidgen 2>/dev/null | tr 'A-Z' 'a-z') || SCAN_ID=""
[[ -z "$SCAN_ID" ]] && SCAN_ID=$(python -c "import uuid;print(uuid.uuid4())" 2>/dev/null)
[[ -z "$SCAN_ID" ]] && { echo "no pude generar un UUID"; exit 2; }
echo "  scanId de prueba: $SCAN_ID"

# points_earned y co2 en 0: la tabla es append-only y esta fila NO se puede
# borrar despues, asi que no debe ensuciar los totales del ranking.
PAYLOAD=$(cat <<JSON
{"id":"$SCAN_ID","faculty_code":"FAIN","primary_material":"PLASTIC",
 "traffic_light":"GREEN","target_bin":"RECYCLABLES_GREEN","confidence_score":0.91,
 "co2_saved_grams":0,"points_earned":0,"inference_source":"EDGE_TFLITE",
 "image_path":"$SCAN_ID.jpg"}
JSON
)
C=$(code POST "$REST/waste_scans" -H "Content-Type: application/json" -H "Prefer: return=minimal" --data-binary "$PAYLOAD")
[[ "$C" == "201" ]] && ok "insert HTTP 201" || bad "insert devolvio $C (se esperaba 201)"

# --- 4. Idempotencia: el mismo id dos veces ----------------------------------
head_ "4. Reintento idempotente (cola offline)"
C=$(code POST "$REST/waste_scans" -H "Content-Type: application/json" -H "Prefer: return=minimal" --data-binary "$PAYLOAD")
[[ "$C" == "409" ]] && ok "id repetido rechazado con 409 (no duplica puntos)" \
                    || bad "id repetido devolvio $C (se esperaba 409)"
TOT=$(body GET "$REST/waste_scans?id=eq.$SCAN_ID&select=id" | grep -o '"id"' | wc -l | tr -d ' ')
[[ "$TOT" == "1" ]] && ok "existe exactamente 1 fila con ese id" || bad "hay $TOT filas con ese id"

# --- 5. Append-only: update y delete bloqueados ------------------------------
head_ "5. Append-only (RLS + GRANT)"
C=$(code PATCH "$REST/waste_scans?id=eq.$SCAN_ID" -H "Content-Type: application/json" --data-binary '{"points_earned":999}')
[[ "$C" =~ ^(401|403|404|405)$ ]] && ok "UPDATE bloqueado (HTTP $C)" || bad "UPDATE devolvio $C: la tabla es editable"
C=$(code DELETE "$REST/waste_scans?id=eq.$SCAN_ID")
[[ "$C" =~ ^(401|403|404|405)$ ]] && ok "DELETE bloqueado (HTTP $C)" || bad "DELETE devolvio $C: la tabla es borrable"
PTS=$(body GET "$REST/waste_scans?id=eq.$SCAN_ID&select=points_earned")
printf '%s' "$PTS" | grep -q '999' && bad "el UPDATE se aplico igual" || ok "points_earned sigue intacto"

# --- 6. CHECKs del esquema ---------------------------------------------------
head_ "6. Restricciones del esquema"
chk() { # chk <descripcion> <json>
  local c; c=$(code POST "$REST/waste_scans" -H "Content-Type: application/json" --data-binary "$2")
  [[ "$c" =~ ^(400|409|422)$ ]] && ok "$1 rechazado (HTTP $c)" || bad "$1 ACEPTADO (HTTP $c)"
}
B='"faculty_code":"FAIN","primary_material":"PLASTIC","confidence_score":0.5'
chk "traffic_light invalido"  "{$B,\"traffic_light\":\"PURPLE\"}"
chk "target_bin invalido"     "{$B,\"traffic_light\":\"GREEN\",\"target_bin\":\"BIN_X\"}"
chk "inference_source invalido" "{$B,\"traffic_light\":\"GREEN\",\"inference_source\":\"MAGIC\"}"
chk "faculty_code inexistente" "{\"faculty_code\":\"XXXX\",\"primary_material\":\"PLASTIC\",\"confidence_score\":0.5,\"traffic_light\":\"GREEN\"}"
chk "confidence_score > 1"    "{\"faculty_code\":\"FAIN\",\"primary_material\":\"PLASTIC\",\"confidence_score\":1.5,\"traffic_light\":\"GREEN\"}"
chk "points_earned > 1000"    "{$B,\"traffic_light\":\"GREEN\",\"points_earned\":5000}"
chk "points_earned negativo"  "{$B,\"traffic_light\":\"GREEN\",\"points_earned\":-1}"

# --- 7. Storage --------------------------------------------------------------
head_ "7. POST /storage/v1/object/scan-images/{id}.jpg"
TMP=$(mktemp -t scanXXXXXX).jpg
printf '\xff\xd8\xff\xe0\x00\x10JFIF\x00\x01\x01\x00\x00\x01\x00\x01\x00\x00\xff\xd9' > "$TMP"
C=$(code POST "$STORAGE/object/scan-images/$SCAN_ID.jpg" -H "Content-Type: image/jpeg" --data-binary "@$TMP")
[[ "$C" == "200" ]] && ok "upload JPEG HTTP 200" || bad "upload devolvio $C (se esperaba 200)"

C=$(code GET "$STORAGE/object/scan-images/$SCAN_ID.jpg")
[[ "$C" =~ ^(400|401|403|404)$ ]] && ok "bucket privado: lectura bloqueada (HTTP $C)" \
                                  || bad "la imagen se puede descargar con la publishable key (HTTP $C)"

C=$(code POST "$STORAGE/object/scan-images/$SCAN_ID.txt" -H "Content-Type: text/plain" --data-binary "hola")
[[ "$C" =~ ^(400|415|422)$ ]] && ok "mime no permitido rechazado (HTTP $C)" \
                             || bad "acepto text/plain (HTTP $C): allowed_mime_types no aplica"
rm -f "$TMP"

# --- Resumen -----------------------------------------------------------------
head_ "Resumen"
printf '  %s  |  %s\n' "$(green "PASS: $PASS")" "$(red "FAIL: $FAIL")"
echo "  Fila de prueba insertada: $SCAN_ID (append-only, borrar desde el SQL Editor)"
echo
[[ "$FAIL" -eq 0 ]] && echo "CLD-03: endpoints verificados." || echo "CLD-03: hay checks en rojo."
exit $(( FAIL > 0 ? 1 : 0 ))
