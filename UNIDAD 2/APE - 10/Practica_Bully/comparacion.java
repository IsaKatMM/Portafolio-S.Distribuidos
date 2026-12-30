import java.io.*;
import java.util.*;

public class comparacion {
    static List<proceso> procesos;
    static Set<Integer> enEleccion;
    static proceso coordinador;

    public static void main(String[] args) {
        int[] tamanios = {3, 5, 10, 20};
        System.out.printf("%-4s %-9s %-6s %-9s %-4s %-12s %-6s %-12s %-10s%n",
                "N", "Detecta", "PING", "ELECCION", "OK", "COORDINADOR", "Total", "Coordinador", "Tiempo(ms)");

        for (int n : tamanios) {
            simular(n, 1);      // peor caso: detecta el de menor ID
            simular(n, n - 1);  // mejor caso: detecta el de mayor ID vivo
        }
    }

    static void simular(int n, int detector) {
        List<String> bitacora = new ArrayList<>();
        procesos = new ArrayList<>();
        enEleccion = new HashSet<>();
        for (int i = 1; i <= n; i++) procesos.add(new proceso(i, bitacora));

        coordinador = procesos.get(n - 1);
        coordinador.setActivo(false);

        PrintStream original = System.out;
        System.setOut(new PrintStream(OutputStream.nullOutputStream())); // silencia los prints internos

        long inicio = System.nanoTime();
        proceso det = procesos.get(detector - 1);
        if (!det.enviarMensaje(coordinador, "PING")) iniciarEleccion(det);
        long fin = System.nanoTime();

        System.setOut(original);

        System.out.printf("%-4d P%-8d %-6d %-9d %-4d %-12d %-6d P%-11d %-10.3f%n",
                n, detector,
                contar(bitacora, "PING"), contar(bitacora, "ELECCION"),
                contar(bitacora, "OK"), contar(bitacora, "COORDINADOR"),
                bitacora.size(), coordinador.getId(), (fin - inicio) / 1_000_000.0);
    }

    static long contar(List<String> bitacora, String tipo) {
        return bitacora.stream().filter(s -> s.contains(": " + tipo)).count();
    }

    static void iniciarEleccion(proceso iniciador) {
        if (!enEleccion.add(iniciador.getId())) return;

        List<proceso> respondieron = new ArrayList<>();
        for (proceso p : procesos) {
            if (p.getId() > iniciador.getId()
                    && iniciador.enviarMensaje(p, "ELECCION")) {
                p.enviarMensaje(iniciador, "OK");
                respondieron.add(p);
            }
        }

        if (respondieron.isEmpty()) {
            coordinador = iniciador;
            for (proceso p : procesos) {
                if (p.getId() < iniciador.getId() && p.isActivo())
                    iniciador.enviarMensaje(p, "COORDINADOR");
            }
        } else {
            for (proceso p : respondieron) iniciarEleccion(p);
        }
    }
}