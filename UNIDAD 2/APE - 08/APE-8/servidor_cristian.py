import socket, json, time
from datetime import datetime

def hora(t):
    return datetime.fromtimestamp(t).strftime("%H:%M:%S.%f")

s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
s.bind(("0.0.0.0", 5000))
print("Servidor de tiempo en UDP 5000", flush=True)

while True:
    data, addr = s.recvfrom(1024)
    pedido = json.loads(data)
    t2 = time.time()
    s.sendto(json.dumps({"t2": t2}).encode(), addr)
    print(f"{pedido['nodo']} pidió la hora -> t2={hora(t2)}", flush=True)
