# Portafolio - Sistemas Distribuidos

**Universidad Nacional de Loja (UNL)** 
**Facultad:** FEIRNNR - Carrera de Computación 
**Asignatura:** Sistemas Distribuidos 
**Ciclo:** 6to | **Unidad:** Dos 
**Docente:** José O. Guamán Q. 
**Estudiante:** Isabel Katherine Morocho Marizaca 

---

## Descripción

Este repositorio recopila las **Actividades Práctico-Experimentales (APE)** de la **Unidad 2** de Sistemas Distribuidos, abarcando el análisis teórico y la implementación práctica de algoritmos de sincronización, relojes físicos y lógicos, exclusión mutua distribuida, elección de coordinador y tolerancia a fallas bizantinas.

---

## Estructura del Repositorio

```text
UNIDAD 1/
├── APE - 01/   
├── APE - 02/   
├── APE - 03/   
├── APE - 04/   
├── APE - 05/  
├── APE - 06/   

UNIDAD 2/
├── APE - 07/   # Análisis Comparativo de Algoritmos de Sincronización
├── APE - 08/   # Sincronización de Relojes 
├── APE - 09/   # Implementación de Algoritmos de Exclusión Mutua
├── APE - 10/   # Algoritmo de Elección de Coordinador (Bully)
├── APE - 11/   # Tolerancia a Fallas Bizantinas (BFT)
└── README.md
```

---

## Resumen de Prácticas

| Práctica | Título | Tecnologías | Estado |
| :--- | :--- | :--- | :---: |
| **APE - 07** | Análisis Comparativo de Algoritmos de Sincronización | Investigación teórica | Completado |
| **APE - 08** | Sincronización de Relojes: Cristian, Berkeley, Lamport y Vectores de Tiempo | VirtualBox, Alpine Linux, Python 3, Wireshark | Completado|
| **APE - 09** | Implementación de Algoritmos de Exclusión Mutua | Python 3 (`multiprocessing`, `Queue`) | Completado |
| **APE - 10** | Algoritmo de Elección de Coordinador (Bully Algorithm) | Java (OpenJDK) | Completado |
| **APE - 11** | Tolerancia a Fallas Bizantinas (BFT) | Java, Docker, Docker Compose, Bash, Web | Completado |

---

## Detalle y Cómo Ejecutar Cada APE

### APE - 07: Análisis Comparativo de Algoritmos de Sincronización
* **Resumen:** Investigación teórica sobre concurrencia, exclusión mutua, sección crítica, espera activa y *deadlock*. Comparación entre algoritmos clásicos (**Peterson** y **Dekker**), mecanismos modernos (**semáforos**, **monitores**, **mutex** y **spinlocks**) y algoritmos distribuidos (**Lamport** y **Ricart-Agrawala**).
* **Ejecución:** Esta práctica es únicamente documental/teórica (no requiere ejecución de código)

---

### APE - 08: Sincronización de Relojes en Sistemas Distribuidos *(En progreso)*
* **Resumen:** Despliegue de 5 máquinas virtuales **Alpine Linux 3.25** en VirtualBox (`pc1` a `pc5`, red *host-only* `192.168.1.10`–`.14`) con captura de tráfico en **Wireshark**. Ya se completaron las Fases 1 a 3:
  * **Cristian (UDP 5000):** Ajuste de clientes con 5 min de atraso a diferencias menores de `3 ms` (`RTT` entre `2.589` y `3.983 ms`).
  * **Berkeley (UDP 5001):** Sincronización democrática al promedio (`+35.694 s`), dejando a los 5 nodos con diferencias menores a `0.1 ms`.
  * Fases 4 y 5 (Relojes Lógicos de Lamport y Vectores de Tiempo).

---

### APE - 09: Implementación de Algoritmos de Exclusión Mutua
* **Resumen:** Simulación en Python (`multiprocessing` y `Queue`) de **Servidor Centralizado** (3 mensajes, con SPOF), **Ricart-Agrawala** (`2(N-1)` mensajes con relojes lógicos de Lamport) y **Anillo de Token** (1 a `N` mensajes, equitativo). Incluye experimento de inanición forzando al `Nodo 0` a solicitar la sección crítica sin pausas.
* **Cómo ejecutar:**
  ```bash
  cd "APE - 09"
  python3 algoritmos_exclusion.py
  ```
  Al iniciar, selecciona en consola el algoritmo que deseas probar: `1` (Servidor Centralizado), `2` (Ricart y Agrawala) o `3` (Anillo de Token).

---

### APE - 10: Algoritmo de Elección de Coordinador (Bully Algorithm)
* **Resumen:** Implementación en Java (`proceso.java`, `main.java`, `comparacion.java`) que simula la caída del coordinador `P5`, la detección por `P2` mediante `PING` y la elección de `P4` como nuevo líder (`13` mensajes). Incluye tabla comparativa para `3`, `5`, `10` y `20` procesos (`O(N²)` en el peor caso y lineal en el mejor caso).
* **Cómo ejecutar:**
  ```bash
  cd "APE - 10"

  # Simulación básica (5 procesos)
  javac proceso.java main.java
  java main

  # Tabla comparativa (3, 5, 10 y 20 procesos)
  javac proceso.java comparacion.java
  java comparacion
  ```

---

### APE - 11: Tolerancia a Fallas Bizantinas (BFT)
* **Resumen:** Módulo independiente de consenso en Java desplegado con **Docker Compose** (`N=7` y `N=4` nodos), con elección de coordinador mediante Bully, votación por mayoría simple y nodos bizantinos (`3` y `5`) que envían votos contradictorios. Incluye script automatizado (`parte4.sh`) y panel web que validan la cota `N >= 3f + 1`.
* **Cómo ejecutar:**
  ```bash
  cd "APE - 11"

  # Construir y levantar 7 nodos
  docker compose -f docker-compose.consenso.yml build
  docker compose -f docker-compose.consenso.yml up -d

  # Verificar coordinador activo
  for i in {1..7}; do curl -s "localhost:900$i/estado"; echo; done

  # Ejecutar ronda de consenso simple / BFT
  curl -s "localhost:9001/consenso?tx=TX-001"; echo
  curl -s "localhost:9005/bizantino?set=true"; echo
  curl -s "localhost:9001/bft?tx=TX-001"; echo

  # Evaluación automatizada (N=7 con 5 rondas por caso)
  ./parte4.sh 7 5
  ```
  *(Para el escenario de 4 nodos, usa `docker compose -f docker-compose.consenso4.yml up -d` y ejecuta `./parte4.sh 4 10`).*

---

## Requisitos
* **Python 3.x** (librerías estándar `multiprocessing`, `socket`, `json`, `time`, `datetime`)
* **Java (OpenJDK)**
* **Docker y Docker Compose**
* **VirtualBox** y **Wireshark** (para APE - 08)
