import java.util.ArrayList;
import java.util.List;

public class proceso {
    private final int id;
    private boolean activo;
    private final List<String> bitacora;

    public proceso(int id, List<String> bitacora) {
        this.id = id;
        this.activo = true;
        this.bitacora = bitacora;
    }

    public int getId() { return id; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }

    // Envía un mensaje a otro proceso. Devuelve true si el destino está activo (lo recibe).
    public boolean enviarMensaje(proceso destino, String tipo) {
        boolean recibido = destino.isActivo();
        String estado = recibido ? "" : "  (sin respuesta: proceso caído)";
        bitacora.add("P" + id + " -> P" + destino.getId() + " : " + tipo + estado);
        System.out.println("P" + id + " -> P" + destino.getId() + " : " + tipo + estado);
        return recibido;
    }

    @Override
    public String toString() {
        return "P" + id + (activo ? " [ACTIVO]" : " [INACTIVO]");
    }
}