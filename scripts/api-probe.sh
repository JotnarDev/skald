#!/usr/bin/env bash
# Pide tus credenciales con un prompt oculto, consulta las APIs de Navidrome y Audiobookshelf
# en modo solo lectura y guarda respuestas de ejemplo en docs/api-samples/ (en .gitignore).
# No guarda ni muestra contraseñas ni tokens: se borran de cada respuesta antes de escribirla.
# No crea sesiones de reproducción ni cambia nada en el servidor (cierra la sesión al terminar).
set -euo pipefail
# Direcciones de los servidores: variables ND y ABS, o se preguntan al empezar.
ND=${ND:-}
ABS=${ABS:-}
OUT="$(cd "$(dirname "$0")/.." && pwd)/docs/api-samples"
mkdir -p "$OUT/navidrome" "$OUT/audiobookshelf"; chmod 700 "$OUT"

# Pide un dato: en una terminal usa read; sin terminal (p. ej. "!" en Claude Code) abre una ventana de zenity.
ask() { # $1 = texto, $2 = "secret" para ocultar
  local v
  if [ -t 0 ]; then
    if [ "${2:-}" = secret ]; then read -rsp "$1: " v; echo >&2; else read -rp "$1: " v; fi
  else
    if [ "${2:-}" = secret ]; then v=$(zenity --password --title="Skald · $1" 2>/dev/null)
    else v=$(zenity --entry --title="Skald" --text="$1" 2>/dev/null); fi
  fi
  [ -n "$v" ] || { echo "Cancelado: $1 vacío" >&2; exit 1; }
  printf %s "$v"
}

redact() { python3 -c '
import json,sys
S={"token","accesstoken","refreshtoken","password","salt","subsonicsalt","subsonictoken","apikey","api_key"}
def r(o):
    if isinstance(o,dict): return {k:("<redacted>" if k.lower() in S else r(v)) for k,v in o.items()}
    if isinstance(o,list): return [r(x) for x in o]
    return o
try: d=json.load(sys.stdin)
except Exception: print("{\"error\":\"not json\"}"); sys.exit()
json.dump(r(d),sys.stdout,indent=1,ensure_ascii=False)'; }

[ -n "$ND" ] || ND=$(ask "URL del servidor de música (p. ej. http://192.168.1.10:4533)")
[ -n "$ABS" ] || ABS=$(ask "URL de Audiobookshelf (p. ej. http://192.168.1.10:13378)")
echo "== Navidrome ($ND)"
NDU=$(ask "Usuario Navidrome")
NDP=$(ask "Contraseña Navidrome" secret)
SALT=$(head -c 12 /dev/urandom | od -An -tx1 | tr -d ' \n')
TOK=$(printf %s "$NDP$SALT" | md5sum | cut -d' ' -f1); unset NDP
sub() { # $1 = método, $2 = parámetros extra; POST (extensión formPost) para no poner el token en la URL
  printf 'u=%s&t=%s&s=%s&v=1.16.1&c=skald-probe&f=json%s' "$NDU" "$TOK" "$SALT" "${2:-}" |
    curl -s -m 20 --data @- "$ND/rest/$1" | redact > "$OUT/navidrome/$1${3:-}.json"; }
first() { python3 -c "import json,sys;d=json.load(open('$1'));print(eval('d'+sys.argv[1]))" "$2" 2>/dev/null || true; }
sub ping; sub getUser "&username=$NDU"; sub getMusicFolders; sub getArtists; sub getPlaylists; sub getStarred2
sub getAlbumList2 "&type=newest&size=3"; sub getAlbumList2 "&type=recent&size=3" -recent; sub getScanStatus
AL=$(first "$OUT/navidrome/getAlbumList2.json" "['subsonic-response']['albumList2']['album'][0]['id']")
[ -n "$AL" ] && sub getAlbum "&id=$AL"
SO=$(first "$OUT/navidrome/getAlbum.json" "['subsonic-response']['album']['song'][0]['id']")
AR=$(first "$OUT/navidrome/getAlbum.json" "['subsonic-response']['album']['artistId']")
[ -n "$SO" ] && { sub getSong "&id=$SO"; sub getLyricsBySongId "&id=$SO"; }
[ -n "$AR" ] && { sub getArtist "&id=$AR"; sub getArtistInfo2 "&id=$AR"; }
PL=$(first "$OUT/navidrome/getPlaylists.json" "['subsonic-response']['playlists']['playlist'][0]['id']")
[ -n "$PL" ] && sub getPlaylist "&id=$PL"
sub getPlayQueue; unset TOK
echo "   Navidrome: $(ls "$OUT/navidrome" | wc -l) respuestas"

echo "== Audiobookshelf ($ABS)"
ABU=$(ask "Usuario Audiobookshelf")
ABP=$(ask "Contraseña Audiobookshelf" secret)
LOGIN=$(ABU="$ABU" ABP="$ABP" python3 -c 'import json,os;print(json.dumps({"username":os.environ["ABU"],"password":os.environ["ABP"]}))' |
  curl -s -m 20 -H 'Content-Type: application/json' -H 'x-return-tokens: true' --data @- "$ABS/login"); unset ABP
AT=$(printf %s "$LOGIN" | python3 -c 'import json,sys;u=json.load(sys.stdin)["user"];print(u.get("accessToken") or u["token"])')
RT=$(printf %s "$LOGIN" | python3 -c 'import json,sys;print(json.load(sys.stdin)["user"].get("refreshToken") or "")')
printf %s "$LOGIN" | redact > "$OUT/audiobookshelf/login.json"; unset LOGIN
get() { curl -s -m 20 -K - "$ABS$1" <<<"header = \"Authorization: Bearer $AT\"" | redact > "$OUT/audiobookshelf/$2.json"; }
get /api/me me; get /api/libraries libraries; get /api/me/items-in-progress items-in-progress
get "/api/me/listening-sessions?itemsPerPage=3" listening-sessions
for L in $(python3 -c "import json;[print(l['id']+':'+l['mediaType']) for l in json.load(open('$OUT/audiobookshelf/libraries.json'))['libraries']]"); do
  ID=${L%%:*}; T=${L##*:}
  get "/api/libraries/$ID/items?limit=3&sort=addedAt&desc=1" "items-$T"
  get "/api/libraries/$ID/personalized?limit=5" "personalized-$T"
  IT=$(first "$OUT/audiobookshelf/items-$T.json" "['results'][0]['id']")
  [ -n "$IT" ] && get "/api/items/$IT?expanded=1&include=progress" "item-$T"
done
[ -n "$RT" ] && curl -s -m 10 -o /dev/null -X POST -H "x-refresh-token: $RT" "$ABS/logout" || true
unset AT RT
echo "   Audiobookshelf: $(ls "$OUT/audiobookshelf" | wc -l) respuestas"
echo "Listo: $OUT (solo en tu PC, fuera de git). Avísale a Claude."
