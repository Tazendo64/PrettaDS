#!/usr/bin/env python3
import subprocess, sys, time, os

start_all = time.perf_counter()

suites = [
    ("Bateria 01 (Ecosistema, 66 JNI, Servidor HTTP y UDP Relay)", ["python3", "scripts/prettads_full_benchmark.py"]),
    ("Bateria 02 (Estres Extremo, Concurrencia y C++20)", ["python3", "scripts/prettads_stress_and_compile_bench.py"]),
    ("Bateria 03 (Ejecucion Binaria ARM64 Nativa -O3)", ["bash", "-c", "clang++ -std=c++20 -O3 scripts/prettads_native_cpp_bench.cpp -o $PREFIX/tmp/b3 && $PREFIX/tmp/b3 && rm -f $PREFIX/tmp/b3"]),
    ("Bateria 04 (Auditoria XML, Gradle y CI/CD)", ["python3", "scripts/prettads_exam_bateria4.py"]),
    ("Bateria 05 (Examen de Fuego: JoyBus y Pantalla Wi-Fi)", ["python3", "scripts/prettads_exam_bateria5.py"]),
    ("Bateria 06 (Auditoria Anti-Conflictos y Repositorio)", ["python3", "scripts/prettads_exam_bateria6.py"]),
    ("Bateria 07 (Cabeceras Binarias 4 Consolas y Seguridad)", ["python3", "scripts/prettads_exam_bateria7.py"]),
    ("Bateria 08 (Entorno NDK, Activities y Java Legacy)", ["python3", "scripts/prettads_exam_bateria8.py"]),
    ("Bateria 09 (Auditoria Release v1.0.0 y Working Tree)", ["python3", "scripts/prettads_exam_bateria9.py"]),
    ("Bateria 10 (Auditoria Cruzada Kotlin->Bridge y Objeto .o)", ["python3", "scripts/prettads_exam_bateria10.py"]),
    ("Bateria 11 (Simulador de BIOS en Accion 4 Consolas)", ["python3", "scripts/prettads_exam_bateria11.py"]),
    ("Bateria 12 (Multimedia, Gestos, MP4, QR, .pretta)", ["python3", "scripts/prettads_exam_bateria12.py"])
]

print("==================================================================")
print("  PRETTADS MASTER RUNNER — EJECUTANDO LAS 12 BATERIAS (80/80)")
print("==================================================================")

for idx, (label, cmd) in enumerate(suites, 1):
    t0 = time.perf_counter()
    res = subprocess.run(cmd, capture_output=True, text=True)
    dt = time.perf_counter() - t0
    if res.returncode == 0:
        print(f"[OK {idx:02d}/12] {label} ({dt:.2f}s)")
    else:
        print(f"[FAIL {idx:02d}/12] {label}\n{res.stdout}\n{res.stderr}")
        sys.exit(1)

total_dt = time.perf_counter() - start_all
print("==================================================================")
print(f"  EXAMEN MAESTRO COMPLETADO: 12/12 BATERIAS (80/80 PRUEBAS) EN {total_dt:.2f}s")
print("==================================================================")
