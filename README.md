# JVM Memory & GC Benchmark: G1 GC vs. Generational ZGC (Java 21)

A hands-on benchmark lab comparing **G1 GC** and **Generational ZGC** in Java 21 under a dual-contour production workload: holding a large in-memory live set in Old Generation while simultaneously generating an intense Young Generation allocation storm inside a resource-constrained Docker container.

---

## 1. Benchmark Architecture & Workload Profile

The application (`gc-benchmark-lab`, Spring Boot 3.x, Java 21) runs inside a Docker container with strict resource limits (`4.0 vCPU`, `4 GB RAM`, fixed heap `-Xms3g -Xmx3g`) and executes two concurrent workloads within the same JVM:

1. **Old Generation Pressure (Live Set):**
   * `CatalogCacheService` warms up a `ConcurrentHashMap` with **1,000,000** `ProductItem` entries (~900 MB heap footprint) on startup and periodically refreshes random records to simulate heap fragmentation.
2. **Young Generation Allocation Storm (Allocation Rate):**
   * `POST /api/orders/batch` — background load contour (8 concurrent workers) parsing and processing batches of 500 JSON order events per request.
   * *Baseline implementation:* instantiates a new `ObjectMapper` per batch, formats strings via `String.format`, and allocates intermediate Stream collections.
   * *Optimized implementation:* reuses a singleton `ObjectMapper` and appends directly into a pre-sized `StringBuilder` with zero intermediate allocations.
3. **Target SLA Contour (Tail Latency):**
   * `GET /api/products/random` — synchronous client-facing read endpoint (32 concurrent clients over 60 seconds via `hey`), used to measure throughput (RPS) and tail latencies (`p95`, `p99`).

---

## 2. How to Reproduce (Commands)

### Step 1: Build the Docker Image
```bash
mkdir -p logs
docker build -t gc-benchmark-lab:latest .
```

### Step 2: Run with G1 GC (Baseline)
```bash
docker run --rm --name gc-lab \
  --cpus="4.0" -m 4g \
  -p 8080:8080 \
  -v "$(pwd)/logs:/app/logs" \
  -e JAVA_TOOL_OPTIONS="-Xms3g -Xmx3g -XX:+UseG1GC -Xlog:gc*:file=/app/logs/gc-g1-baseline.log:time,uptime,level,tags" \
  gc-benchmark-lab:latest
```

### Step 3: Run with Generational ZGC
*(Stop the previous container with `Ctrl+C` and start with ZGC flags — no image rebuild required)*
```bash
docker run --rm --name gc-lab \
  --cpus="4.0" -m 4g \
  -p 8080:8080 \
  -v "$(pwd)/logs:/app/logs" \
  -e JAVA_TOOL_OPTIONS="-Xms3g -Xmx3g -XX:+UseZGC -XX:+ZGenerational -Xlog:gc*:file=/app/logs/gc-zgc.log:time,uptime,level,tags" \
  gc-benchmark-lab:latest
```

### Step 4: Run the Dual-Contour Load Test (`hey`)
Execute both commands simultaneously so background batch allocations trigger GC cycles during synchronous user reads:
```bash
# Background worker: generates high Young Gen allocation rate (8 workers)
hey -z 60s -c 8 -m POST http://localhost:8080/api/orders/batch > /dev/null 2>&1 &

# Foreground worker: measures RPS and p99 tail latency on reads (32 clients)
hey -z 60s -c 32 -m GET http://localhost:8080/api/products/random
```

### Step 5: Inspect GC Logs & Capture JFR Profile
```bash
# Top-5 longest STW pauses in G1 GC
grep -E "Pause Young|Pause Full" logs/gc-g1-baseline.log | awk '{print $NF}' | sort -nr | head -n 5

# Top-5 longest STW pauses in Generational ZGC
grep "Pause " logs/gc-zgc.log | awk '{print $NF}' | sort -nr | head -n 5

# Record a 30-second Java Flight Recorder snapshot inside the running container (PID 1)
docker exec gc-lab jcmd 1 JFR.start duration=30s filename=/app/logs/alloc-profile.jfr
```

---

## 3. Benchmark Results

### Summary at `4.0 vCPU` and `3 GB` Heap (`-Xms3g -Xmx3g`)

| Metric | G1 GC (Baseline) | Generational ZGC (Baseline) | Generational ZGC (Optimized Code) | Optimization Impact |
| :--- | :--- | :--- | :--- | :--- |
| **Throughput (GET req/s)** | 10,671 req/s | 9,057 req/s | **12,858 req/s** | **+42%** vs. ZGC Baseline |
| **p50 Latency (Median)** | 2.5 ms | 2.2 ms | **2.2 ms** | Consistently minimal |
| **p95 Latency** | 5.5 ms | 6.5 ms | **4.3 ms** | **-34%** |
| **p99 Latency** | 17.5 ms | 48.8 ms | **8.3 ms** | **5.9x lower** (2.1x lower than G1) |
| **Max Request Latency** | 1,025.3 ms | 214.7 ms | **153.5 ms** | Eliminated 1s+ outliers |
| **Max JVM STW Pause** | **89.08 ms** | **0.142 ms** | **< 0.15 ms** | **600x+ shorter** |

### Comparison under Tight CPU Limits (`2.0 vCPU`, Baseline Code)

| Metric | G1 GC (`2.0 vCPU`) | Generational ZGC (`2.0 vCPU`) | Takeaway |
| :--- | :--- | :--- | :--- |
| **Throughput (GET req/s)** | **5,315 req/s** | 4,500 req/s | G1 is **15% faster** without Load Barrier overhead |
| **p99 Latency** | **54.7 ms** | 78.2 ms | On 2 vCPUs, concurrent ZGC threads starve app workers |

---

## 4. Key Engineering Takeaways

* **1. Reducing Allocation Rate Beats GC Flag Tuning:**
  No garbage collector can compensate for excessive object churn on a hot path. Instantiating `new ObjectMapper()` per batch and using `String.format` caused ZGC to throttle application threads via *Allocation Stalls* (`p99 = 48.8 ms`). Reusing a singleton `ObjectMapper` and switching to a pre-sized `StringBuilder` dropped p99 latency to **8.3 ms** and boosted throughput to **12,858 req/s**.
* **2. G1 GC vs. Generational ZGC Trade-offs (CPU & Barriers):**
   * **G1 GC** compacts regions during Stop-The-World evacuation pauses (up to `89 ms` in this test), but relies on cheap *Write Barriers* and requires minimal background CPU. Best suited for batch processing, Kafka consumers, and smaller pods (`1–2 vCPU`).
   * **Generational ZGC** relocates objects concurrently alongside application threads using *Colored Pointers* and *Load Barriers*, keeping JVM STW pauses below **0.15 ms**. Best suited for latency-critical APIs with strict p99 SLAs running on pods with `4+ vCPUs`.
* **3. Container Memory Headroom in Kubernetes / OpenShift (`OOMKilled`):**
  When running ZGC in containers, always leave 25–30% of container memory outside the heap (`-XX:MaxRAMPercentage=75.0`) for off-heap metadata, colored pointers, and concurrent relocation structures to prevent Linux `OOMKilled` (exit code `137`).

---