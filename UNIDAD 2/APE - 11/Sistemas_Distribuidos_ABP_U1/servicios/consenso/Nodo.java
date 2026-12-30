import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Nodo validador con eleccion de coordinador mediante el algoritmo Bully. */
public class Nodo {
    static final int ID = Integer.parseInt(env("NODO_ID", "1"));
    static final int TOTAL = Integer.parseInt(env("TOTAL_NODOS", "7"));
    static final String HOST = env("HOST_PATTERN", "localhost"); // en Docker: nodo%d

    static volatile int coordinador = 0; // 0 = desconocido
    static volatile String voto = env("VOTO", "SI"); // voto de este nodo: SI o NO
    static volatile boolean bizantino = "true".equalsIgnoreCase(env("BIZANTINO", "false"));
    static final AtomicBoolean enEleccion = new AtomicBoolean();
    static final ExecutorService pool = Executors.newCachedThreadPool();
    static final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(1)).build();

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(9000 + ID), 0);
        server.setExecutor(pool);

        ruta(server, "/estado", q ->
                "{\"nodo\":" + ID + ",\"coordinador\":" + coordinador + "}");
        // ELECTION: respondo OK y lanzo mi propia eleccion
        ruta(server, "/eleccion", q -> {
            log("Recibe ELECTION del nodo " + valor(q) + " -> responde OK");
            pool.submit(Nodo::elegir);
            return "OK";
        });
        // COORDINATOR: acepto solo si su id no es menor que el mio
        ruta(server, "/coordinador", q -> {
            int nuevo = valor(q);
            if (nuevo < ID) {
                pool.submit(Nodo::elegir);
            } else if (nuevo != coordinador) {
                coordinador = nuevo;
                log("Nuevo coordinador: nodo " + nuevo);
            }
            return "OK";
        });
        // PARTE 2: votacion
        ruta(server, "/votar", q -> { // un nodo emite su voto a quien se lo pide (de=<id>)
            return votoPara(q);
        });
        ruta(server, "/bizantino", q -> { // /bizantino?set=true|false
            bizantino = Boolean.parseBoolean(q.split("=")[1]);
            log("Modo bizantino: " + bizantino);
            return String.valueOf(bizantino);
        });
        ruta(server, "/vista", q -> json(recolectar(q.split("=")[1]))); // votos que recibio este nodo
        ruta(server, "/bft", q -> { // /bft?tx=TX-001 (en cualquier nodo)
            if (coordinador == ID) return ejecutarBFT(q.split("=")[1]);
            String r = pedir(coordinador, "/bft?" + q, 8);
            return r != null ? r : "{\"error\":\"sin coordinador\"}";
        });
        ruta(server, "/voto", q -> { // cambia el voto del nodo: /voto?set=NO
            voto = q.split("=")[1].toUpperCase();
            log("Voto configurado: " + voto);
            return voto;
        });
        ruta(server, "/consenso", q -> { // /consenso?tx=TX-001 (en cualquier nodo)
            if (coordinador == ID) return ejecutarConsenso(q.split("=")[1]);
            String r = pedir(coordinador, "/consenso?" + q, 5);
            return r != null ? r : "{\"error\":\"sin coordinador\"}";
        });
        server.start();
        log("Iniciado en puerto " + (9000 + ID));

        // Latido: si no hay coordinador o no responde, inicia eleccion
        Executors.newSingleThreadScheduledExecutor().scheduleWithFixedDelay(() -> {
            int c = coordinador;
            if (c == ID) { // el coordinador reafirma su cargo
                anunciar();
                return;
            }
            if (c == 0 || !enviar(c, "/estado")) {
                if (c != 0) log("El coordinador " + c + " no responde");
                coordinador = 0;
                elegir();
            }
        }, 3, 3, TimeUnit.SECONDS);
    }

    static void elegir() {
        if (!enEleccion.compareAndSet(false, true)) return;
        try {
            log("Inicia ELECCION");
            boolean hayMayor = false;
            for (int i = ID + 1; i <= TOTAL; i++) {
                if (enviar(i, "/eleccion?de=" + ID)) hayMayor = true;
            }
            if (!hayMayor) {
                coordinador = ID;
                log("*** SOY EL COORDINADOR ***");
                anunciar();
            }
        } finally {
            enEleccion.set(false);
        }
    }

    /** El coordinador recopila los votos de todos los nodos y decide por mayoria. */
    static String ejecutarConsenso(String tx) {
        log("Inicia ronda de consenso: Aprobar Transaccion " + tx);
        Map<Integer, Future<String>> pendientes = new TreeMap<>();
        for (int i = 1; i <= TOTAL; i++) {
            final int n = i;
            pendientes.put(n, pool.submit(() -> n == ID ? voto : pedir(n, "/votar?tx=" + tx + "&de=" + ID, 1)));
        }
        int si = 0, no = 0, sinRespuesta = 0;
        StringBuilder detalle = new StringBuilder();
        for (var e : pendientes.entrySet()) {
            String v;
            try { v = e.getValue().get(); } catch (Exception ex) { v = null; }
            if ("SI".equals(v)) si++;
            else if ("NO".equals(v)) no++;
            else { sinRespuesta++; v = "SIN_RESPUESTA"; }
            if (detalle.length() > 0) detalle.append(",");
            detalle.append("\"").append(e.getKey()).append("\":\"").append(v).append("\"");
        }
        String decision = si > TOTAL / 2 ? "APROBADA" : "RECHAZADA";
        log("Votos: SI=" + si + " NO=" + no + " sin respuesta=" + sinRespuesta + " -> " + decision);
        return "{\"tx\":\"" + tx + "\",\"coordinador\":" + ID + ",\"votos\":{" + detalle
                + "},\"si\":" + si + ",\"no\":" + no + ",\"sinRespuesta\":" + sinRespuesta
                + ",\"decision\":\"" + decision + "\"}";
    }

    /** Voto que este nodo envia a quien lo pregunta. Un nodo bizantino responde distinto segun el nodo. */
    static String votoPara(String q) {
        String tx = param(q, "tx"), de = param(q, "de");
        if (!bizantino || de == null) {
            log("Vota " + voto + " (" + q + ")");
            return voto;
        }
        int h = (tx + ":" + de + ":" + ID).hashCode() * 0x9E3779B1; // mezcla para variar entre nodos y rondas
        String v = (h >>> 31) == 0 ? "SI" : "NO";
        log("BIZANTINO: envia " + v + " al nodo " + de + " (" + tx + ")");
        return v;
    }

    /** Pide el voto de todos los nodos (identificandose) y devuelve lo que este nodo recibio. */
    static Map<Integer, String> recolectar(String tx) {
        Map<Integer, Future<String>> pend = new TreeMap<>();
        for (int i = 1; i <= TOTAL; i++) {
            final int n = i;
            pend.put(n, pool.submit(() -> n == ID ? voto : pedir(n, "/votar?tx=" + tx + "&de=" + ID, 1)));
        }
        Map<Integer, String> vista = new TreeMap<>();
        for (var e : pend.entrySet()) {
            String v;
            try { v = e.getValue().get(); } catch (Exception ex) { v = null; }
            vista.put(e.getKey(), v == null ? "SIN_RESPUESTA" : v);
        }
        return vista;
    }

    /** Ronda BFT: cada nodo informa lo que recibio de los demas; el coordinador reconcilia por mayoria. */
    static String ejecutarBFT(String tx) {
        log("[BFT] ===== Ronda de consenso: Aprobar Transaccion " + tx + " =====");
        Map<Integer, Future<Map<Integer, String>>> pend = new TreeMap<>();
        for (int i = 1; i <= TOTAL; i++) {
            final int n = i;
            pend.put(n, pool.submit(() -> {
                if (n == ID) return recolectar(tx);
                String r = pedir(n, "/vista?tx=" + tx, 5);
                Map<Integer, String> m = new TreeMap<>();
                if (r != null) {
                    var mt = java.util.regex.Pattern.compile("\"(\\d+)\":\"([A-Z_]+)\"").matcher(r);
                    while (mt.find()) m.put(Integer.parseInt(mt.group(1)), mt.group(2));
                }
                return m;
            }));
        }
        Map<Integer, Map<Integer, String>> vistas = new TreeMap<>(); // receptor -> (emisor -> voto)
        for (var e : pend.entrySet()) {
            try { vistas.put(e.getKey(), e.getValue().get()); } catch (Exception ex) { vistas.put(e.getKey(), new TreeMap<>()); }
        }
        // Por cada emisor: que reporto cada receptor y cual es el voto resuelto (mayoria)
        Map<Integer, String> resueltos = new TreeMap<>();
        List<String> inconsistencias = new ArrayList<>();
        for (int emisor = 1; emisor <= TOTAL; emisor++) {
            int si = 0, no = 0;
            StringBuilder det = new StringBuilder();
            for (var r : vistas.entrySet()) {
                String v = r.getValue().getOrDefault(emisor, "SIN_RESPUESTA");
                if (v.equals("SI")) si++; else if (v.equals("NO")) no++;
                det.append(" n").append(r.getKey()).append("=").append(v);
            }
            String res = si > no ? "SI" : "NO"; // empate -> NO
            resueltos.put(emisor, res);
            boolean incons = si > 0 && no > 0;
            log("[BFT] Emisor " + emisor + ":" + det + " -> " + (incons ? "INCONSISTENTE" : "consistente") + ", resuelto=" + res);
            if (incons) inconsistencias.add("{\"emisor\":" + emisor + ",\"si\":" + si + ",\"no\":" + no + "}");
        }
        int totalSi = (int) resueltos.values().stream().filter("SI"::equals).count();
        String decision = totalSi > TOTAL / 2 ? "APROBADA" : "RECHAZADA";
        // Decision local de cada nodo si solo hubiera usado lo que el recibio
        Map<Integer, String> locales = new TreeMap<>();
        for (var r : vistas.entrySet()) {
            long s = r.getValue().values().stream().filter("SI"::equals).count();
            locales.put(r.getKey(), s > TOTAL / 2 ? "APROBADA" : "RECHAZADA");
        }
        boolean divergen = new HashSet<>(locales.values()).size() > 1;
        log("[BFT] Decisiones locales: " + locales + (divergen ? " -> NODOS EN DESACUERDO" : " -> coinciden"));
        log("[BFT] Votos resueltos SI=" + totalSi + " NO=" + (TOTAL - totalSi) + " -> DECISION FINAL: " + decision);
        StringBuilder vj = new StringBuilder();
        for (var e : vistas.entrySet()) {
            if (vj.length() > 0) vj.append(",");
            vj.append("\"").append(e.getKey()).append("\":").append(json(e.getValue()));
        }
        return "{\"tx\":\"" + tx + "\",\"coordinador\":" + ID + ",\"vistas\":{" + vj
                + "},\"resueltos\":" + json(resueltos) + ",\"inconsistencias\":" + inconsistencias
                + ",\"decisionesLocales\":" + json(locales) + ",\"nodosEnDesacuerdo\":" + divergen
                + ",\"decision\":\"" + decision + "\"}";
    }

    static String json(Map<Integer, String> m) {
        StringBuilder sb = new StringBuilder("{");
        for (var e : m.entrySet()) {
            if (sb.length() > 1) sb.append(",");
            sb.append("\"").append(e.getKey()).append("\":\"").append(e.getValue()).append("\"");
        }
        return sb.append("}").toString();
    }

    static String param(String query, String nombre) {
        if (query == null) return null;
        for (String kv : query.split("&")) {
            String[] p = kv.split("=");
            if (p.length == 2 && p[0].equals(nombre)) return p[1];
        }
        return null;
    }

    static String pedir(int destino, String ruta, int segundos) {
        try {
            URI uri = URI.create("http://" + String.format(HOST, destino) + ":" + (9000 + destino) + ruta);
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(segundos)).build();
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
            return r.statusCode() == 200 ? r.body() : null;
        } catch (Exception e) {
            return null;
        }
    }

    static void anunciar() {
        for (int i = 1; i < ID; i++) enviar(i, "/coordinador?id=" + ID);
    }

    static boolean enviar(int destino, String ruta) {
        try {
            URI uri = URI.create("http://" + String.format(HOST, destino) + ":" + (9000 + destino) + ruta);
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(1)).build();
            return http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    interface Manejador { String responder(String query); }

    static void ruta(HttpServer s, String path, Manejador m) {
        s.createContext(path, ex -> {
            byte[] body = m.responder(ex.getRequestURI().getQuery()).getBytes();
            ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");   // <-- NUEVA
            ex.sendResponseHeaders(200, body.length);
            try (var out = ex.getResponseBody()) { out.write(body); }
        });
    }

    static int valor(String query) { return Integer.parseInt(query.split("=")[1]); }

    static String env(String k, String def) { return System.getenv().getOrDefault(k, def); }

    static void log(String msg) {
        System.out.println(LocalTime.now().withNano(0) + " [Nodo " + ID + "] " + msg);
    }
}