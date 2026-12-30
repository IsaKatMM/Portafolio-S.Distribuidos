import socket, json, time, random, threading

NODOS = {f"pc{i}": f"192.168.1.{9+i}" for i in range(1, 6)}
yo = socket.gethostname()
L = 0
candado = threading.Lock()

s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
s.bind(("0.0.0.0", 5002))

def recibir():
    global L
    while True:
        m = json.loads(s.recvfrom(1024)[0])
        with candado:
            antes = L
            L = max(L, m["L"]) + 1
            print(f"L={L:02d} {yo} RECIBE {m['id']} de {m['de']} "
                  f"(recibido={m['L']}, tenia={antes})", flush=True)

threading.Thread(target=recibir, daemon=True).start()
time.sleep(5)

destinos = random.sample([n for n in NODOS if n != yo], 3)
for k, d in enumerate(destinos, 1):
    time.sleep(random.uniform(0.2, 2))
    with candado:
        L += 1
        m = {"L": L, "texto": f"Hola {d}, soy {yo}", "de": yo, "id": f"{yo}-m{k}"}
        s.sendto(json.dumps(m).encode(), (NODOS[d], 5002))
        print(f"L={L:02d} {yo} ENVIA  {m['id']} a {d}", flush=True)

time.sleep(6)
print(f"FINAL {yo}: L={L}")
