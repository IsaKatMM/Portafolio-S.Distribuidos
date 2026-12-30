import socket, json, time

nodo = socket.gethostname()
s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
s.bind(("0.0.0.0", 5001))

while True:
    data, addr = s.recvfrom(1024)
    m = json.loads(data)
    if m["tipo"] == "hora":
        r = {"nodo": nodo, "hora": time.time()}
    else:
        print(m["orden"], flush=True)
        time.clock_settime(time.CLOCK_REALTIME, time.time() + m["offset"])
        r = {"nodo": nodo, "estado": "ajustado"}
    s.sendto(json.dumps(r).encode(), addr)
