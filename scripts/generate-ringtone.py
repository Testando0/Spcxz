#!/usr/bin/env python3
"""Gera o toque de chamada do Redspace (res/raw/ringtone.wav).

Toque de telefone clássico: dois tons (440 + 480 Hz) em rajadas
(toca 0,4s, pausa 0,2s, toca 0,4s, silêncio 2s), repetido por 30s.
Usado pelo canal de notificações "redspace_calls" (importância máxima),
para a chamada tocar com som mesmo com o app fechado.

Uso: python3 scripts/generate-ringtone.py [saida.wav]
"""
import math
import struct
import sys
import wave

SR = 16000
DUR = 30.0


def burst(t: float) -> float:
    env = min(1.0, t / 0.02) * min(1.0, max(0.0, (0.4 - t) / 0.03) if t > 0.37 else 1.0)
    return env * 0.5 * (math.sin(2 * math.pi * 440 * t) + math.sin(2 * math.pi * 480 * t))


def main() -> None:
    out = sys.argv[1] if len(sys.argv) > 1 else "ringtone.wav"
    frames = []
    for i in range(int(SR * DUR)):
        t = i / SR
        cyc = t % 3.0
        if cyc < 0.4:
            v = burst(cyc)
        elif cyc < 1.0:
            v = burst(cyc - 0.6)
        else:
            v = 0.0
        frames.append(int(max(-1.0, min(1.0, v)) * 32767))
    with wave.open(out, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(b"".join(struct.pack("<h", f) for f in frames))
    print(f"ringtone gerado: {out} ({DUR:.0f}s, {SR} Hz mono)")


if __name__ == "__main__":
    main()
