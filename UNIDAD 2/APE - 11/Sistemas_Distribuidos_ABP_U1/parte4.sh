#!/bin/bash
# Uso: ./parte4.sh [N] [rondas]   (N = numero de nodos activos, por defecto 7)
N=${1:-7}
R=${2:-5}
ORDEN=(3 5 2 1 6)            # orden en que se vuelven bizantinos
VALIDOS=()
for b in "${ORDEN[@]}"; do [ "$b" -lt "$N" ] && VALIDOS+=("$b"); done

resetear() {
  for i in $(seq 1 "$N"); do
    curl -s "localhost:900$i/voto?set=SI" > /dev/null
    curl -s "localhost:900$i/bizantino?set=false" > /dev/null
  done
}

echo "N=$N nodos | coordinador: nodo $N | se aprueba con mas de $((N/2)) votos SI | rondas por caso: $R"
echo "Todos los nodos honestos votan SI (resultado esperado: APROBADA)"
printf "%-3s %-14s %-18s %-9s %-14s %-11s %-s\n" "f" "bizantinos" "N>=3f+1" "APROBADA" "desacuerdo" "SI minimo" "emisores inconsistentes (prom)"
for f in 0 1 2 3 4; do
  [ "$f" -gt "${#VALIDOS[@]}" ] && break
  resetear
  LISTA=""
  for ((k=0; k<f; k++)); do
    curl -s "localhost:900${VALIDOS[$k]}/bizantino?set=true" > /dev/null
    LISTA="$LISTA${VALIDOS[$k]} "
  done
  [ -z "$LISTA" ] && LISTA="ninguno"
  apr=0; des=0; inc=0; min=99
  for r in $(seq 1 "$R"); do
    resp=$(curl -s "localhost:9001/bft?tx=N$N-F$f-R$r")
    echo "$resp" | grep -q '"decision":"APROBADA"' && apr=$((apr+1))
    echo "$resp" | grep -q '"nodosEnDesacuerdo":true' && des=$((des+1))
    inc=$((inc + $(echo "$resp" | grep -o '"emisor"' | wc -l)))
    si=$(echo "$resp" | grep -o '"resueltos":{[^}]*}' | grep -o '"SI"' | wc -l)
    [ "$si" -lt "$min" ] && min=$si
  done
  if [ "$N" -ge $((3*f+1)) ]; then cumple="SI ($N>=$((3*f+1)))"; else cumple="NO ($N<$((3*f+1)))"; fi
  prom=$(awk "BEGIN{printf \"%.1f\", $inc/$R}")
  printf "%-3s %-14s %-18s %-9s %-14s %-11s %-s\n" "$f" "$LISTA" "$cumple" "$apr/$R" "$des/$R" "$min" "$prom"
done
resetear