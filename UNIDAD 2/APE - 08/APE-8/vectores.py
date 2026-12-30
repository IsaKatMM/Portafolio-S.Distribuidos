import socket, json, time, sys, threading

NODOS = {f"pc{i}": (f"192.168.1.{9+i}", i - 1) for i in range(1, 6)}
yo = socket.gethostname()
mi_ip, idx = NODOS[yo]
V = [0, 0, 0, 0, 0]
candado = threading.Lock()

s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
s.bind(("0.0.0.0", 5003))

def recibir():
    while True:
        m = json.loads(s.recvfrom(1024)[0])
        with candado:
            antes = V.copy()
            for i in range(5):
                V[i] = max(V[i], m["V"][i])
            V[idx] += 1
            print(f"{yo} RECIBE {m['id']} de {m['de']} | "
                  f"V_rec={m['V']} | antes={antes} -> ahora={V}", flush=True)

threading.Thread(target=recibir, daemon=True).start()
time.sleep(3)

if yo == "pc2":
    # Evento de envío concurrente hacia pc3
    time.sleep(1.0)
    with candado:
        V[idx] += 1
        m = {"V": V.copy(), "texto": "Mensaje desde pc2", "de": yo, "id": "pc2->pc3"}
        s.sendto(json.dumps(m).encode(), (NODOS["pc3"][0], 5003))
        print(f"{yo} ENVIA  {m['id']} | V={V}", flush=True)

elif yo == "pc1":
    # Evento de envío concurrente hacia pc3 (sin haber recibido nada de pc2)
    time.sleep(1.05)
    with candado:
        V[idx] += 1
        m = {"V": V.copy(), "texto": "Mensaje desde pc1", "de": yo, "id": "pc1->pc3"}
        s.sendto(json.dumps(m).encode(), (NODOS["pc3"][0], 5003))
        print(f"{yo} ENVIA  {m['id']} | V={V}", flush=True)

time.sleep(5)
print(f"FINAL {yo}: V={V}")
