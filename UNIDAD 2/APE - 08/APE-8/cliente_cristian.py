import socket, json, time
from datetime import datetime

def hora(t):
    return datetime.fromtimestamp(t).strftime("%H:%M:%S.%f")

nodo = socket.gethostname()
s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
s.settimeout(3)

def consultar():
    t1 = time.time()
    s.sendto(json.dumps({"nodo": nodo, "t1": t1}).encode(), ("192.168.1.10", 5000))
    data, _ = s.recvfrom(1024)
    t3 = time.time()
    return t1, json.loads(data)["t2"], t3

try:
    t1, t2, t3 = consultar()
    rtt = t3 - t1
    nuevo = t2 + rtt / 2
    time.clock_settime(time.CLOCK_REALTIME, nuevo)

    # Segunda consulta: mide la diferencia que queda
    a, b, c = consultar()
    dif = b + (c - a) / 2 - c

    print(f"[{nodo}] t1={hora(t1)} t2={hora(t2)} t3={hora(t3)}")
    print(f"[{nodo}] RTT={rtt*1000:.3f} ms  Delay={rtt*500:.3f} ms")
    print(f"[{nodo}] Hora ajustada={hora(nuevo)}  Diferencia restante={dif*1000:.3f} ms")
except socket.timeout:
    print(f"[{nodo}] El servidor no responde; se conserva la hora local")
