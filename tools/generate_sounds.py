#!/usr/bin/env python3
"""Procedural horror audio pipeline for the Skinwalker mod (Forge 1.19.2).

Synthesizes dark organic vocalizations, bone snaps, claw swooshes, heavy steps,
and warped howls, then passes them through cascaded biquad low-pass / band-pass
filters, subtle soft saturation, and short dark-forest slap reverb before
exporting mono OGG Vorbis assets compatible with Minecraft OpenAL 3D audio.

Dependencies: numpy, soundfile (with Vorbis support).
"""
import math
import os
import sys

if os.path.isdir("/tmp/pydeps") and "/tmp/pydeps" not in sys.path:
    sys.path.insert(0, "/tmp/pydeps")

import numpy as np
import soundfile as sf

SR = 22050
OUT_DIR = os.path.join("src", "main", "resources", "assets", "skinwalker", "sounds", "entity", "skinwalker")


def biquad_lowpass(x: np.ndarray, cutoff_hz: float, q: float = 0.707, sr: int = SR) -> np.ndarray:
    """Direct Form II Transposed 2nd-order Butterworth/resonant low-pass filter."""
    fc = float(np.clip(cutoff_hz, 25.0, sr * 0.45))
    w0 = 2.0 * math.pi * fc / sr
    cos_w0 = math.cos(w0)
    alpha = math.sin(w0) / (2.0 * q)

    b0 = (1.0 - cos_w0) * 0.5
    b1 = 1.0 - cos_w0
    b2 = (1.0 - cos_w0) * 0.5
    a0 = 1.0 + alpha
    a1 = -2.0 * cos_w0
    a2 = 1.0 - alpha

    b0, b1, b2, a1, a2 = b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0

    y = np.empty_like(x, dtype=np.float64)
    z1 = 0.0
    z2 = 0.0
    for i in range(len(x)):
        xi = float(x[i])
        yi = b0 * xi + z1
        z1 = b1 * xi - a1 * yi + z2
        z2 = b2 * xi - a2 * yi
        y[i] = yi
    return y.astype(np.float32)


def biquad_bandpass(x: np.ndarray, center_hz, q: float = 2.0, sr: int = SR) -> np.ndarray:
    if np.ndim(center_hz) > 0:
        fc_arr = np.clip(np.asarray(center_hz, dtype=np.float64), 40.0, sr * 0.45)
        w0_arr = 2.0 * math.pi * fc_arr / sr
        y = np.empty_like(x, dtype=np.float64)
        z1 = 0.0
        z2 = 0.0
        b0 = b2 = a1 = a2 = 0.0
        for i in range(len(x)):
            if (i & 63) == 0:
                w0 = w0_arr[i]
                cos_w0 = math.cos(w0)
                alpha = math.sin(w0) / (2.0 * q)
                a0 = 1.0 + alpha
                b0 = alpha / a0
                b2 = -alpha / a0
                a1 = (-2.0 * cos_w0) / a0
                a2 = (1.0 - alpha) / a0
            xi = float(x[i])
            yi = b0 * xi + z1
            z1 = -a1 * yi + z2
            z2 = b2 * xi - a2 * yi
            y[i] = yi
        return y.astype(np.float32)

    fc = float(np.clip(center_hz, 40.0, sr * 0.45))
    w0 = 2.0 * math.pi * fc / sr
    cos_w0 = math.cos(w0)
    alpha = math.sin(w0) / (2.0 * q)

    b0 = alpha
    b1 = 0.0
    b2 = -alpha
    a0 = 1.0 + alpha
    a1 = -2.0 * cos_w0
    a2 = 1.0 - alpha

    b0, b1, b2, a1, a2 = b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0

    y = np.empty_like(x, dtype=np.float64)
    z1 = 0.0
    z2 = 0.0
    for i in range(len(x)):
        xi = float(x[i])
        yi = b0 * xi + z1
        z1 = b1 * xi - a1 * yi + z2
        z2 = b2 * xi - a2 * yi
        y[i] = yi
    return y.astype(np.float32)


def highpass_one_pole(x: np.ndarray, cutoff_hz: float, sr: int = SR) -> np.ndarray:
    return (x - biquad_lowpass(x, cutoff_hz, 0.707, sr)).astype(np.float32)


def soft_clip(x: np.ndarray, drive: float = 1.8) -> np.ndarray:
    return np.tanh(x * drive).astype(np.float32)


def dark_reverb(x: np.ndarray, mix: float = 0.25, sr: int = SR) -> np.ndarray:
    """Sparse forest/cavern multi-tap feedback delay with low-pass damping."""
    out = x.copy().astype(np.float32)
    taps = [(0.043, 0.34), (0.097, 0.26), (0.163, 0.19), (0.241, 0.13), (0.357, 0.09)]
    wet = np.zeros_like(out)
    for delay_s, gain in taps:
        d = int(delay_s * sr)
        if d < len(out):
            wet[d:] += out[:-d] * gain
    wet = biquad_lowpass(wet, 1600.0, 0.75, sr)
    return (out * (1.0 - mix * 0.4) + wet * mix).astype(np.float32)


def normalize(x: np.ndarray, peak: float = 0.88) -> np.ndarray:
    m = float(np.max(np.abs(x)))
    if m < 1e-6:
        return x
    return (x / m * peak).astype(np.float32)


def apply_fade(x: np.ndarray, fade_in_s: float = 0.01, fade_out_s: float = 0.06, sr: int = SR) -> np.ndarray:
    y = x.copy()
    fi = min(int(fade_in_s * sr), len(y) // 3)
    fo = min(int(fade_out_s * sr), len(y) // 2)
    if fi > 0:
        y[:fi] *= np.linspace(0.0, 1.0, fi, dtype=np.float32)
    if fo > 0:
        y[-fo:] *= np.linspace(1.0, 0.0, fo, dtype=np.float32) ** 1.5
    return y


def bone_crack(rng: np.random.Generator, dur_s: float = 0.085, center_hz: float = 1150.0) -> np.ndarray:
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    noise = rng.normal(0.0, 1.0, n).astype(np.float32)
    env = np.exp(-t * rng.uniform(55.0, 95.0))
    # Double micro-snap transient for authentic brittle bone fracture
    snap2 = np.exp(-np.maximum(0.0, t - rng.uniform(0.012, 0.028)) * 110.0) * (t > 0.012)
    sig = noise * (env + 0.7 * snap2)
    body = biquad_bandpass(sig, center_hz, q=1.9) * 1.4
    low = biquad_lowpass(sig, 380.0, q=0.9) * 0.9
    click = np.sin(2.0 * math.pi * (center_hz * 0.55) * t * (1.0 - 0.5 * t / dur_s)) * env * 0.35
    return normalize(soft_clip(body + low + click, 2.2), 0.9)


def saw_phase(freq_curve: np.ndarray) -> np.ndarray:
    ph = np.cumsum(freq_curve / SR)
    return (2.0 * (ph - np.floor(ph + 0.5))).astype(np.float32)


def make_ambient(seed: int, dur_s: float = 2.6) -> np.ndarray:
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    env = np.sin(np.pi * np.clip(t / dur_s, 0.0, 1.0)) ** 1.4
    f0 = 72.0 + 14.0 * np.sin(2.0 * math.pi * 0.7 * t) + rng.normal(0.0, 1.2, n).astype(np.float32)
    f0 = biquad_lowpass(f0, 8.0)
    carrier = saw_phase(np.maximum(35.0, f0))
    breath = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 480.0 + 110.0 * np.sin(t * 2.1), 1.7)
    rattle = np.maximum(0.0, np.sin(2.0 * math.pi * 17.0 * t + rng.uniform(0, 6))) ** 3
    sig = (carrier * (0.28 + 0.35 * rattle) + breath * 0.85) * env
    sig = biquad_bandpass(sig, 380.0, 1.2) * 1.6 + biquad_lowpass(sig, 220.0, 0.9) * 1.2
    sig = dark_reverb(soft_clip(sig, 1.9), mix=0.38)
    sig = biquad_lowpass(sig, 1800.0, 0.72)
    return normalize(apply_fade(sig, 0.08, 0.25), 0.78)


def make_growl(seed: int, dur_s: float = 1.45) -> np.ndarray:
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    env = (1.0 - np.exp(-t * 14.0)) * np.exp(-np.maximum(0.0, t - dur_s * 0.45) * 3.1)
    flutter = 0.55 + 0.45 * np.sin(2.0 * math.pi * rng.uniform(22.0, 31.0) * t)
    f_curve = np.linspace(rng.uniform(86.0, 102.0), rng.uniform(52.0, 64.0), n, dtype=np.float32)
    f_curve += 6.0 * np.sin(2.0 * math.pi * 5.2 * t)
    sub = np.sin(2.0 * math.pi * np.cumsum(f_curve * 0.5 / SR))
    rasp = saw_phase(f_curve)
    noise = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 620.0, 1.5)
    sig = (rasp * 0.65 * flutter + sub * 0.55 + noise * 0.42 * flutter) * env
    sig = biquad_lowpass(biquad_lowpass(soft_clip(sig, 2.6), 920.0, 0.85), 1150.0, 0.7)
    sig = dark_reverb(sig, mix=0.22)
    return normalize(apply_fade(sig, 0.02, 0.14), 0.88)


def make_reveal(seed: int, dur_s: float = 2.15) -> np.ndarray:
    """Terrifying bone-crack cascade melting into a warped animal-human howl."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    out = np.zeros(n, dtype=np.float32)

    # 1) Bone cracking cascade (first 0.9s)
    crack_times = [0.02, 0.09, 0.19, 0.31, 0.42, 0.55, 0.69, 0.84]
    for idx, ct in enumerate(crack_times):
        jitter_t = max(0.0, ct + rng.uniform(-0.02, 0.025))
        c = bone_crack(rng, dur_s=rng.uniform(0.06, 0.12), center_hz=rng.uniform(750.0, 1900.0))
        start = int(jitter_t * SR)
        end = min(n, start + len(c))
        gain = 0.75 + 0.35 * (idx / len(crack_times))
        out[start:end] += c[: end - start] * gain

    # 2) Sub-bass skin-tearing swell
    sub_env = np.exp(-((t - 0.55) ** 2) / 0.14)
    sub = np.sin(2.0 * math.pi * np.cumsum(np.linspace(68.0, 38.0, n) / SR)) * sub_env * 0.55
    out += sub.astype(np.float32)

    # 3) Distorted shrieking howl (starts at 0.25s, peaks at 0.95s, drops eerily)
    howl_t = np.maximum(0.0, t - 0.22)
    howl_env = (t > 0.22).astype(np.float32) * (1.0 - np.exp(-howl_t * 6.5)) * np.exp(-np.maximum(0.0, howl_t - 0.75) * 2.1)
    pitch = (
        185.0
        + 265.0 * np.exp(-((howl_t - 0.58) ** 2) / 0.18)
        - 95.0 * np.clip((howl_t - 0.95) / 1.0, 0.0, 1.0)
        + 18.0 * np.sin(2.0 * math.pi * 6.8 * howl_t)
        + rng.normal(0.0, 6.0, n).astype(np.float32)
    )
    pitch = np.maximum(70.0, biquad_lowpass(pitch, 16.0))
    voice1 = saw_phase(pitch)
    voice2 = saw_phase(pitch * 1.045)  # unsettling dissonant chorus detune
    voice3 = saw_phase(pitch * 0.502)  # monstrous sub-octave throat layer
    shriek = voice1 * 0.5 + voice2 * 0.36 + voice3 * 0.45
    breath = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1100.0, 1.4) * 0.45
    howl = (biquad_bandpass(shriek, 680.0, 1.1) * 1.2 + biquad_bandpass(shriek, 1450.0, 1.8) * 0.55 + breath) * howl_env
    out += soft_clip(howl, 2.7) * 0.92

    # Warm dark low-pass ceiling so it sounds visceral, not harsh digital aliasing
    out = biquad_lowpass(out, 2600.0, 0.75)
    out = dark_reverb(out, mix=0.34)
    return normalize(apply_fade(out, 0.005, 0.18), 0.94)


def make_hurt(seed: int, dur_s: float = 0.55) -> np.ndarray:
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    env = (1.0 - np.exp(-t * 50.0)) * np.exp(-t * 5.2)
    pitch = np.linspace(rng.uniform(440.0, 560.0), rng.uniform(140.0, 190.0), n, dtype=np.float32)
    pitch += 24.0 * np.sin(2.0 * math.pi * 19.0 * t)
    voice = saw_phase(pitch) * 0.65 + saw_phase(pitch * 0.51) * 0.45
    crack = np.zeros(n, dtype=np.float32)
    c = bone_crack(rng, 0.09, 1300.0)
    crack[: len(c)] = c * 0.85
    sig = biquad_bandpass(voice, 920.0, 1.1) * env + crack
    sig = biquad_lowpass(soft_clip(sig, 2.5), 2400.0, 0.78)
    sig = dark_reverb(sig, mix=0.2)
    return normalize(apply_fade(sig, 0.004, 0.08), 0.88)


def make_death(seed: int, dur_s: float = 2.4) -> np.ndarray:
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    env = (1.0 - np.exp(-t * 16.0)) * np.exp(-t * 1.35)
    pitch = 290.0 * np.exp(-t * 1.15) + 38.0 + 10.0 * np.sin(2.0 * math.pi * 5.5 * t)
    voice = saw_phase(pitch) * 0.55 + saw_phase(pitch * 0.495) * 0.55
    rasp = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 540.0 * np.exp(-t * 0.5) + 160.0, 1.4)
    out = (voice * 0.75 + rasp * 0.65) * env
    # Collapsing bone snaps
    for ct in [0.15, 0.68, 1.24, 1.68]:
        c = bone_crack(rng, 0.09, rng.uniform(620.0, 1100.0))
        s = int(ct * SR)
        e = min(n, s + len(c))
        out[s:e] += c[: e - s] * 0.65
    out = biquad_lowpass(soft_clip(out, 2.3), 1900.0, 0.75)
    out = dark_reverb(out, mix=0.38)
    return normalize(apply_fade(out, 0.01, 0.25), 0.88)


def make_attack(seed: int, dur_s: float = 0.42) -> np.ndarray:
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    # Double claw swoosh + tear snap
    env1 = np.exp(-((t - 0.09) ** 2) / 0.0022)
    env2 = np.exp(-((t - 0.19) ** 2) / 0.0032)
    noise = rng.normal(0.0, 1.0, n).astype(np.float32)
    swoosh = biquad_bandpass(noise, 1400.0, 0.9) * env1 + biquad_bandpass(noise, 980.0, 0.85) * env2 * 0.85
    snarl = saw_phase(np.linspace(195.0, 92.0, n, dtype=np.float32)) * np.exp(-t * 8.0) * 0.45
    c = bone_crack(rng, 0.065, 1600.0)
    tear = np.zeros(n, dtype=np.float32)
    s = int(0.09 * SR)
    tear[s : min(n, s + len(c))] = c[: min(len(c), n - s)] * 0.65
    sig = biquad_lowpass(soft_clip(swoosh * 1.4 + snarl + tear, 2.4), 2900.0, 0.72)
    return normalize(apply_fade(sig, 0.004, 0.05), 0.9)


def make_pounce(seed: int, dur_s: float = 0.78) -> np.ndarray:
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    env = (1.0 - np.exp(-t * 28.0)) * np.exp(-t * 3.0)
    pitch = 120.0 + 290.0 * np.exp(-((t - 0.16) ** 2) / 0.015) - 65.0 * t
    voice = saw_phase(np.maximum(55.0, pitch)) * 0.7 + saw_phase(np.maximum(30.0, pitch * 0.51)) * 0.5
    wind = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 750.0, 0.8) * np.exp(-((t - 0.25) ** 2) / 0.04)
    sig = biquad_lowpass(soft_clip(voice * env + wind * 0.9, 2.7), 2400.0, 0.8)
    sig = dark_reverb(sig, mix=0.22)
    return normalize(apply_fade(sig, 0.006, 0.09), 0.9)


def make_step(seed: int, dur_s: float = 0.26) -> np.ndarray:
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    thud = np.sin(2.0 * math.pi * (82.0 * np.exp(-t * 14.0) + 34.0) * t) * np.exp(-t * 18.0)
    grit = biquad_lowpass(rng.normal(0.0, 1.0, n).astype(np.float32), 520.0, 0.8) * np.exp(-t * 26.0)
    scrape = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1850.0, 2.2) * np.exp(-((t - 0.04) ** 2) / 0.0012) * 0.35
    sig = biquad_lowpass(soft_clip(thud * 0.95 + grit * 0.65 + scrape, 1.7), 1600.0, 0.75)
    return normalize(apply_fade(sig, 0.003, 0.04), 0.82)


def make_twitch(seed: int, dur_s: float = 0.22) -> np.ndarray:
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    out = np.zeros(n, dtype=np.float32)
    c1 = bone_crack(rng, 0.055, 1450.0)
    c2 = bone_crack(rng, 0.065, 1080.0)
    out[: len(c1)] += c1 * 0.85
    s2 = int(0.075 * SR)
    out[s2 : min(n, s2 + len(c2))] += c2[: min(len(c2), n - s2)] * 0.65
    out = biquad_lowpass(out, 2100.0, 0.75)
    return normalize(apply_fade(out, 0.002, 0.03), 0.75)


def write_ogg(name: str, data: np.ndarray):
    path = os.path.join(OUT_DIR, f"{name}.ogg")
    sf.write(path, data.astype(np.float32), SR, format="OGG", subtype="VORBIS")
    size = os.path.getsize(path)
    print(f"Generated {path} ({len(data)/SR:.2f}s, {size} bytes)")


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    jobs = {
        "ambient_1": make_ambient(101, 2.8),
        "ambient_2": make_ambient(102, 2.4),
        "growl_1": make_growl(201, 1.5),
        "growl_2": make_growl(202, 1.35),
        "reveal_1": make_reveal(301, 2.2),
        "reveal_2": make_reveal(302, 2.0),
        "hurt_1": make_hurt(401, 0.55),
        "hurt_2": make_hurt(402, 0.48),
        "death_1": make_death(501, 2.4),
        "attack_1": make_attack(601, 0.42),
        "attack_2": make_attack(602, 0.38),
        "pounce_1": make_pounce(701, 0.78),
        "step_1": make_step(801, 0.25),
        "step_2": make_step(802, 0.23),
        "twitch_1": make_twitch(901, 0.22),
    }
    for name, audio in jobs.items():
        write_ogg(name, audio)


if __name__ == "__main__":
    main()
