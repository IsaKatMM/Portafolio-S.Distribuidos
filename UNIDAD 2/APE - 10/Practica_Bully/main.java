import java.util.*;

public class main {
    static List<proceso> procesos = new ArrayList<>();
    static Set<Integer> enEleccion = new HashSet<>();
    static proceso coordinador;

    public static void main(String[] args) {
        List<String> bitacora = new ArrayList<>();
        for (int i = 1; i <= 5; i++) procesos.add(new proceso(i, bitacora));

        coordinador = procesos.get(4); // P5
        System.out.println("Coordinador inicial: " + coordinador);

        // falla del coordinador 
        System.out.println("\n---- Falla de P5");
        coordinador.setActivo(false);

        //P2 detecta la falla
        proceso p2 = procesos.get(1);
        long inicio = System.nanoTime();
        if (!p2.enviarMensaje(coordinador, "PING")) {
            System.out.println("P2 detectó que el coordinador cayó");
            iniciarEleccion(p2);
        }
        long fin = System.nanoTime();

        // Resultados para el análisis 
        System.out.println("\nNuevo coordinador: " + coordinador);
        System.out.println("Mensajes intercambiados: " + bitacora.size());
        System.out.println("Tiempo de elección: " + (fin - inicio) / 1_000_000.0 + " ms");
        System.out.println("\n--- Bitácora completa ---");
        bitacora.forEach(System.out::println);
    }

    static void iniciarEleccion(proceso iniciador) {
        if (!enEleccion.add(iniciador.getId())) return; // ya inició
        System.out.println("\nP" + iniciador.getId() + " inicia elección");

        List<proceso> respondieron = new ArrayList<>();
        for (proceso p : procesos) {
            if (p.getId() > iniciador.getId()
                    && iniciador.enviarMensaje(p, "ELECCION")) {
                p.enviarMensaje(iniciador, "OK");
                respondieron.add(p);
            }
        }

        if (respondieron.isEmpty()) {
            // Nadie mayor está vivo: gana
            coordinador = iniciador;
            System.out.println("P" + iniciador.getId() + " es el nuevo coordinador");
            for (proceso p : procesos) {
                if (p.getId() < iniciador.getId() && p.isActivo())
                    iniciador.enviarMensaje(p, "COORDINADOR");
            }
        } else {
            for (proceso p : respondieron) iniciarEleccion(p);
        }
    }
}