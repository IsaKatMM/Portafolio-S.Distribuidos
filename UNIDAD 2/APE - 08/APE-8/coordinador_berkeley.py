import socket, json, time

NODOS = {"pc2": "192.168.1.11", "pc3": "192.168.1.12",
         "pc4": "192.168.1.13", "pc5": "192.168.1.14"}

def pedir(ip, msg):
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.settimeout(2)
    t1 = time.time()
    s.sendto(json.dumps(msg).encode(), (ip, 5001))
    data = s.recv(1024)
    return json.loads(data), t1, time.time()

def medir(ip):
    r, t1, t3 = pedir(ip, {"tipo": "hora"})
    rtt = t3 - t1
    return rtt, r["hora"] + rtt / 2 - t3

difs = {"pc1": 0.0}
for nodo, ip in NODOS.items():
    try:
        rtt, difs[nodo] = medir(ip)
        print(f"{nodo}: RTT={rtt*1000:.3f} ms  diferencia con pc1={difs[nodo]:.3f} s")
    except OSError:
        print(f"{nodo}: no responde, queda fuera del promedio")

prom = sum(difs.values()) / len(difs)
print(f"Relojes promediados: {len(difs)}  Promedio={prom:.3f} s")

for nodo, dif in difs.items():
    off = prom - dif
    print(f"{nodo}: ajuste={off:+.3f} s")
    if nodo != "pc1":
        orden = f"Ajusta tu reloj sumando {off:.6f} segundos"
        try:
            pedir(NODOS[nodo], {"tipo": "ajuste", "offset": off, "orden": orden})
        except OSError:
            print(f"{nodo}: no confirmó el ajuste")

time.clock_settime(time.CLOCK_REALTIME, time.time() + prom)

print("--- Verificación ---")
for nodo in difs:
    if nodo != "pc1":
        try:
            _, dif = medir(NODOS[nodo])
            print(f"{nodo}: diferencia restante={dif*1000:.3f} ms")
        except OSError:
            print(f"{nodo}: no responde")
