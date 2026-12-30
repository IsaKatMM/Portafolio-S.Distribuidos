import subprocess, re, time, json
from concurrent.futures import ThreadPoolExecutor
from flask import Flask, render_template, jsonify

app = Flask(__name__)

IPS = {
    "pc1": "192.168.1.10",
    "pc2": "192.168.1.11",
    "pc3": "192.168.1.12",
    "pc4": "192.168.1.13",
    "pc5": "192.168.1.14",
}

def ssh(ip, cmd, timeout=20):
    try:
        r = subprocess.run(
            ["ssh", "-o", "StrictHostKeyChecking=no", f"root@{ip}", cmd],
            capture_output=True, text=True, timeout=timeout
        )
        return r.stdout + r.stderr
    except subprocess.TimeoutExpired:
        return "[TIMEOUT]"

@app.route("/")
def index():
    return render_template("index.html")

# ── ESTADO DE LAS 5 MVs ──────────────────────────────────────
@app.route("/api/estado")
def estado():
    def check(item):
        nodo, ip = item
        out = ssh(ip, "date +%H:%M:%S", timeout=4).strip()
        return nodo, {"ip": ip, "hora": out if ":" in out else "OFFLINE", "online": ":" in out}
    with ThreadPoolExecutor(max_workers=5) as ex:
        res = dict(ex.map(check, IPS.items()))
    return jsonify(res)

# ── FASE 2: CRISTIAN ─────────────────────────────────────────
@app.route("/api/cristian/desincronizar", methods=["POST"])
def cristian_desync():
    for nodo in ["pc2", "pc3", "pc4", "pc5"]:
        ssh(IPS[nodo], 'date -s "@$(($(date +%s)-300))"')
    return jsonify({"ok": True, "msg": "pc2–pc5 atrasados 5 minutos respecto a pc1"})

@app.route("/api/cristian/ejecutar", methods=["POST"])
def cristian_run():
    # Asegura que el servidor esté corriendo en pc1
    srv = subprocess.Popen(
        ["ssh", "-o", "StrictHostKeyChecking=no", f"root@{IPS['pc1']}", "python3 -u servidor_cristian.py"],
        stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True
    )
    time.sleep(1.5)
    logs, resultados = [], {}
    def correr(nodo):
        out = ssh(IPS[nodo], "python3 cliente_cristian.py", timeout=10)
        return nodo, out
    with ThreadPoolExecutor(max_workers=4) as ex:
        for nodo, out in ex.map(correr, ["pc2", "pc3", "pc4", "pc5"]):
            logs.append(f"=== {nodo} ===\n{out.strip()}")
            rtt = re.search(r"RTT=([\d.]+)", out)
            delay = re.search(r"Delay=([\d.]+)", out)
            dif = re.search(r"Diferencia restante=([-\d.]+)", out)
            resultados[nodo] = {
                "rtt": rtt.group(1) if rtt else "-",
                "delay": delay.group(1) if delay else "-",
                "dif": dif.group(1) if dif else "-"
            }
    srv.terminate()
    return jsonify({"resultados": resultados, "log": "\n".join(logs)})

# ── FASE 3: BERKELEY ─────────────────────────────────────────
@app.route("/api/berkeley/ejecutar", methods=["POST"])
def berkeley_run():
    try:
        # 1. Cerrar cualquier esclavo viejo
        for nodo in ["pc2", "pc3", "pc4", "pc5"]:
            ssh(IPS[nodo], "killall python3 2>/dev/null || true", timeout=5)

        # 2. Lanzar los 4 esclavos en paralelo
        procs = []
        for nodo in ["pc2", "pc3", "pc4", "pc5"]:
            p = subprocess.Popen(
                ["ssh", "-o", "StrictHostKeyChecking=no", f"root@{IPS[nodo]}",
                 "python3 -u esclavo_berkeley.py"],
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL
            )
            procs.append(p)

        time.sleep(1.5)

        # 3. Ejecutar el coordinador en pc1
        out = ssh(IPS["pc1"], "python3 coordinador_berkeley.py", timeout=15)

        # 4. Terminar los esclavos
        for p in procs:
            p.terminate()

        prom = re.search(r"Promedio=([-\d.]+)", out)
        ajustes = {}
        for nodo in IPS:
            m = re.search(rf"{nodo}: ajuste=([+\-\d.]+)", out)
            d = re.search(rf"{nodo}: diferencia restante=([-\d.]+)", out)
            ajustes[nodo] = {
                "ajuste": m.group(1) if m else "-",
                "dif": d.group(1) if d else "0.000"
            }
        return jsonify({
            "promedio": prom.group(1) if prom else "-",
            "ajustes": ajustes,
            "log": out.strip()
        })
    except Exception as e:
        return jsonify({"promedio": "-", "ajustes": {}, "log": f"Error: {e}"}), 500
@app.route("/api/berkeley/desincronizar", methods=["POST"])
def berkeley_desync():
    try:
        horas = {
            "pc1": "10:00:00",
            "pc2": "10:05:00",
            "pc3": "09:55:00",
            "pc4": "10:04:00",
            "pc5": "09:59:00",
        }
        logs = []
        for nodo, h in horas.items():
            out = ssh(IPS[nodo], f"date -s {h} && date +%H:%M:%S", timeout=6).strip()
            logs.append(f"{nodo}: {out}")
        return jsonify({"ok": True, "horas": horas, "log": "\n".join(logs)})
    except Exception as e:
        return jsonify({"ok": False, "log": f"Error en backend: {e}"}), 500
        
# ── FASE 4: LAMPORT ──────────────────────────────────────────
@app.route("/api/lamport/ejecutar", methods=["POST"])
def lamport_run():
    ts = int(time.time())
    for ip in IPS.values():
        ssh(ip, f"date -s @{ts}")
    def correr(nodo):
        return nodo, ssh(IPS[nodo], "python3 lamport.py", timeout=25)
    with ThreadPoolExecutor(max_workers=5) as ex:
        salidas = dict(ex.map(correr, IPS.keys()))
    logs, finales, eventos = [], {}, []
    for nodo, out in sorted(salidas.items()):
        logs.append(f"=== {nodo} ===\n{out.strip()}")
        f = re.search(r"FINAL\s+\w+:\s+L=(\d+)", out)
        finales[nodo] = int(f.group(1)) if f else 0
        for line in out.splitlines():
            m = re.match(r"L=(\d+)\s+(\w+)\s+(ENVIA|RECIBE)\s+(\S+)\s+(?:a|de)\s+(\w+)", line)
            if m:
                eventos.append({
                    "L": int(m.group(1)),
                    "nodo": m.group(2),
                    "tipo": m.group(3),
                    "id": m.group(4),
                    "otro": m.group(5)
                })
    eventos.sort(key=lambda x: (x["L"], x["tipo"] == "RECIBE"))
    return jsonify({"finales": finales, "eventos": eventos, "log": "\n".join(logs)})

# ── FASE 5: VECTORES DE TIEMPO ───────────────────────────────
@app.route("/api/vectores/ejecutar", methods=["POST"])
def vectores_run():
    def correr(nodo):
        return nodo, ssh(IPS[nodo], "python3 vectores.py", timeout=20)
    with ThreadPoolExecutor(max_workers=3) as ex:
        salidas = dict(ex.map(correr, ["pc1", "pc2", "pc3"]))
    logs, finales = [], {}
    for nodo, out in sorted(salidas.items()):
        logs.append(f"=== {nodo} ===\n{out.strip()}")
        f = re.search(r"FINAL\s+\w+:\s+V=(\[[^\]]+\])", out)
        finales[nodo] = json.loads(f.group(1)) if f else [0, 0, 0, 0, 0]
    v1, v2 = finales.get("pc1", []), finales.get("pc2", [])
    concurrentes = False
    if len(v1) == 5 and len(v2) == 5:
        menor_igual_12 = all(a <= b for a, b in zip(v1, v2))
        menor_igual_21 = all(b <= a for a, b in zip(v1, v2))
        concurrentes = (not menor_igual_12) and (not menor_igual_21)
    return jsonify({
        "finales": finales,
        "concurrentes": concurrentes,
        "log": "\n".join(logs)
    })

if __name__ == "__main__":
    app.run(host="0.0.0.0", port=5050, debug=True)
