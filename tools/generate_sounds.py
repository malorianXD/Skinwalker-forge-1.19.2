#!/usr/bin/env python3
"""Procedural horror audio pipeline for the Skinwalker mod (Forge 1.19.2).

Revision 0.3 — Pure organic noise synthesis (ZERO tonal oscillators!):
  - Completely eliminates sine, saw, square, and triangle oscillators from the
    6 true-form sound sets (`ambient`, `step`, `transform/reveal`, `hurt`,
    `death`, `attack`) so there is no electronic/robotic timbre.
  - Uses FFT-shaped pink noise (1/f) and brown noise (1/f^2) passed through
    parallel resonant bandpass formant filters at 180 Hz, 420 Hz, and 850 Hz
    for deep, cavernous, breathy beast growls and rasps.
  - Uses short shaped broadband noise impulses for snapping dry twigs,
    cracking wood/bone, tearing hide, and rushing air.
  - Deliberately leaves `twitch_1.ogg` (`skinwalker_disguise_tick`), `growl_*`,
    `pounce_1.ogg`, and `mimic_*` untouched on disk.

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

# Resonant animal throat / chest formant frequencies requested for v0.3
FORMANT_FREQS = (180.0, 420.0, 850.0)


def pink_noise(rng: np.random.Generator, n: int) -> np.ndarray:
    """Authentic 1/f spectral pink noise normalized to unit std."""
    white = rng.normal(0.0, 1.0, n)
    spec = np.fft.rfft(white)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    scale = np.where(freqs > 0.0, 1.0 / np.sqrt(np.maximum(freqs, 1.0)), 0.0)
    out = np.fft.irfft(spec * scale, n=n).astype(np.float32)
    std = float(np.std(out))
    return (out / std) if std > 1e-6 else out


def brown_noise(rng: np.random.Generator, n: int) -> np.ndarray:
    """Authentic leaky-integrated 1/f^2 brown noise normalized to unit std."""
    white = rng.normal(0.0, 1.0, n)
    spec = np.fft.rfft(white)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    scale = np.where(freqs > 0.0, 1.0 / np.maximum(freqs, 18.0), 0.0)
    out = np.fft.irfft(spec * scale, n=n).astype(np.float32)
    std = float(np.std(out))
    return (out / std) if std > 1e-6 else out


def smooth_noise_env(rng: np.random.Generator, n: int, cutoff_hz: float = 5.0) -> np.ndarray:
    """Organic drifting modulation envelope derived strictly from filtered white noise."""
    raw = biquad_lowpass(rng.normal(0.0, 1.0, n).astype(np.float32), cutoff_hz, q=0.707)
    mx = float(np.max(np.abs(raw)))
    if mx > 1e-6:
        raw = raw / mx
    return np.clip(0.5 + 0.5 * raw, 0.0, 1.0).astype(np.float32)


def biquad_lowpass(x: np.ndarray, cutoff_hz: float, q: float = 0.707, sr: int = SR) -> np.ndarray:
    fc = float(np.clip(cutoff_hz, 25.0, sr * 0.45))
    w0 = 2.0 * math.pi * fc / sr
    cos_w0 = math.cos(w0)
    alpha = math.sin(w0) / (2.0 * q)
    a0 = 1.0 + alpha
    b0 = ((1.0 - cos_w0) * 0.5) / a0
    b1 = (1.0 - cos_w0) / a0
    b2 = b0
    a1 = (-2.0 * cos_w0) / a0
    a2 = (1.0 - alpha) / a0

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
        fc_arr = np.clip(np.asarray(center_hz, dtype=np.float64), 35.0, sr * 0.45)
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

    fc = float(np.clip(center_hz, 35.0, sr * 0.45))
    w0 = 2.0 * math.pi * fc / sr
    cos_w0 = math.cos(w0)
    alpha = math.sin(w0) / (2.0 * q)
    a0 = 1.0 + alpha
    b0 = alpha / a0
    b2 = -alpha / a0
    a1 = (-2.0 * cos_w0) / a0
    a2 = (1.0 - alpha) / a0

    y = np.empty_like(x, dtype=np.float64)
    z1 = 0.0
    z2 = 0.0
    for i in range(len(x)):
        xi = float(x[i])
        yi = b0 * xi + z1
        z1 = -a1 * yi + z2
        z2 = b2 * xi - a2 * yi
        y[i] = yi
    return y.astype(np.float32)


def highpass_one_pole(x: np.ndarray, cutoff_hz: float, sr: int = SR) -> np.ndarray:
    return (x - biquad_lowpass(x, cutoff_hz, 0.707, sr)).astype(np.float32)


def resonant_growl_bank(
    source: np.ndarray,
    gains=(1.15, 0.85, 0.48),
    qs=(3.6, 3.2, 2.8),
    drift: np.ndarray | None = None,
) -> np.ndarray:
    """Parallel resonant bandpass formant bank centered at 180 Hz, 420 Hz, and 850 Hz."""
    out = np.zeros_like(source, dtype=np.float32)
    for freq, gain, q in zip(FORMANT_FREQS, gains, qs):
        fc = freq if drift is None else (freq * (0.86 + 0.28 * drift))
        out += biquad_bandpass(source, fc, q=q) * gain
    return out


def soft_clip(x: np.ndarray, drive: float = 1.65) -> np.ndarray:
    return np.tanh(x * drive).astype(np.float32)


def wood_forest_tail(x: np.ndarray, mix: float = 0.14) -> np.ndarray:
    """Subtle dry open-woods early reflections (no cavernous metallic ring)."""
    out = x.copy().astype(np.float32)
    wet = np.zeros_like(out)
    for delay_s, gain in [(0.041, 0.22), (0.097, 0.14), (0.163, 0.07)]:
        d = int(delay_s * SR)
        if d < len(out):
            wet[d:] += out[:-d] * gain
    wet = biquad_lowpass(wet, 2400.0, 0.707)
    return (out * (1.0 - mix * 0.25) + wet * mix).astype(np.float32)


def normalize(x: np.ndarray, peak: float = 0.90) -> np.ndarray:
    m = float(np.max(np.abs(x)))
    if m < 1e-6:
        return x
    return (x / m * peak).astype(np.float32)


def apply_fade(x: np.ndarray, fade_in_s: float = 0.006, fade_out_s: float = 0.06) -> np.ndarray:
    y = x.copy()
    fi = min(int(fade_in_s * SR), len(y) // 3)
    fo = min(int(fade_out_s * SR), len(y) // 2)
    if fi > 0:
        y[:fi] *= np.linspace(0.0, 1.0, fi, dtype=np.float32)
    if fo > 0:
        y[-fo:] *= np.linspace(1.0, 0.0, fo, dtype=np.float32) ** 1.35
    return y


def wood_snap_impulse(rng: np.random.Generator, dur_s: float = 0.065, brightness: float = 1.0) -> np.ndarray:
    """Pure noise-burst dry twig / wood / bone fracture impulse (ZERO oscillators)."""
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    burst = rng.normal(0.0, 1.0, n).astype(np.float32) * 0.75 + pink_noise(rng, n) * 0.45

    # Primary sharp fracture + tiny asymmetric secondary splinter
    e1 = np.exp(-t * rng.uniform(95.0, 165.0))
    dt2 = rng.uniform(0.009, 0.022)
    e2 = np.exp(-np.maximum(0.0, t - dt2) * rng.uniform(115.0, 190.0)) * (t > dt2)
    dt3 = rng.uniform(0.020, 0.036)
    e3 = np.exp(-np.maximum(0.0, t - dt3) * 210.0) * (t > dt3) * 0.45
    raw = burst * (e1 + 0.72 * e2 + e3)

    low_wood = biquad_bandpass(raw, 420.0 * brightness, q=1.6) * 0.95
    mid_crack = biquad_bandpass(raw, 1180.0 * brightness, q=1.9) * 1.45
    dry_splinter = biquad_bandpass(raw, min(2850.0, 2150.0 * brightness), q=2.1) * 1.15
    return normalize(highpass_one_pole(soft_clip(low_wood + mid_crack + dry_splinter, 1.9), 150.0), 0.92)


def air_whoosh_impulse(rng: np.random.Generator, dur_s: float = 0.24, fc_start: float = 2500.0, fc_end: float = 480.0) -> np.ndarray:
    """Filtered pink-noise air rush mimicking claws whipping past the ear."""
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    env = (u ** 0.7) * ((1.0 - u) ** 1.8) * 3.8
    fc = np.linspace(fc_start, fc_end, n, dtype=np.float32)
    src = pink_noise(rng, n) * 0.7 + rng.normal(0.0, 1.0, n).astype(np.float32) * 0.4
    whoosh = biquad_bandpass(src, fc, q=1.15) * env
    return normalize(highpass_one_pole(whoosh, 160.0), 0.90)


def gutteral_breath_layer(rng: np.random.Generator, n: int, intensity: float = 1.0) -> np.ndarray:
    """Deep animal chest rattle and ragged breath strictly from pink/brown noise."""
    pink = pink_noise(rng, n)
    brown = brown_noise(rng, n)
    drift = smooth_noise_env(rng, n, cutoff_hz=2.8)
    # Irregular noisy throat flutter (bandpassed turbulence around 18-32 Hz envelope)
    flutter_raw = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 23.0, q=1.1)
    flutter = np.clip(0.55 + 2.2 * flutter_raw, 0.15, 1.35).astype(np.float32)

    chest = resonant_growl_bank(brown * flutter, gains=(1.45, 0.92, 0.38), qs=(4.0, 3.4, 2.8), drift=drift)
    breath = resonant_growl_bank(pink * (0.65 + 0.35 * flutter), gains=(0.45, 0.85, 0.95), qs=(2.0, 2.2, 1.8), drift=drift)
    air = biquad_bandpass(pink, 1450.0, q=1.2) * 0.35
    return (chest + breath * 0.78 + air) * intensity


# --- 6 TRUE-FORM SOUND SETS (ZERO PURE OSCILLATORS!) ---

def make_ambient(seed: int, dur_s: float = 3.2) -> np.ndarray:
    """Deep hollow beast growl + drifting raspy exhalation + dry distant twig/joint snaps."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s

    # Slow organic inhale -> drawn-out ragged growl/exhale swell
    env = ((np.clip(u / 0.25, 0.0, 1.0)) ** 1.3) * (1.0 - np.clip((u - 0.65) / 0.35, 0.0, 1.0)) ** 1.4
    breath_mod = 0.55 + 0.45 * smooth_noise_env(rng, n, cutoff_hz=3.2)
    out = gutteral_breath_layer(rng, n, intensity=1.0) * env * breath_mod

    # Occasional dry wood/joint cracks in the dark
    for ct in [0.42, 1.48, 2.38]:
        s = int(max(0.05, ct + rng.uniform(-0.12, 0.12)) * SR)
        snap = wood_snap_impulse(rng, dur_s=rng.uniform(0.045, 0.075), brightness=rng.uniform(0.85, 1.25))
        e = min(n, s + len(snap))
        if s < n:
            out[s:e] += snap[: e - s] * 0.48

    out = highpass_one_pole(soft_clip(out, 1.6), 75.0)
    out = wood_forest_tail(out, mix=0.18)
    out = biquad_lowpass(out, 2700.0, 0.707)
    return normalize(apply_fade(out, 0.08, 0.28), 0.86)


def make_step(seed: int, dur_s: float = 0.28) -> np.ndarray:
    """Pure dry asymmetric twig crunch, claw dirt scrape, and brittle wood snap."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    out = np.zeros(n, dtype=np.float32)

    # Dry leaves/dirt rustle from filtered pink noise
    crunch_env = np.exp(-((t - 0.048) ** 2) / 0.0018) + 0.6 * np.exp(-((t - 0.13) ** 2) / 0.0015)
    dirt = biquad_bandpass(pink_noise(rng, n), rng.uniform(760.0, 1120.0), q=0.95) * crunch_env * 0.78
    out += dirt

    # Brief claw drag on bark/gravel
    drag_env = np.exp(-((t - 0.095) ** 2) / 0.0014)
    drag_fc = np.linspace(1450.0, 2550.0, n, dtype=np.float32)
    out += biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), drag_fc, q=1.7) * drag_env * 0.58

    # Asymmetric snapping dry twigs
    t1 = wood_snap_impulse(rng, dur_s=0.052, brightness=rng.uniform(0.95, 1.3))
    t2 = wood_snap_impulse(rng, dur_s=0.040, brightness=rng.uniform(0.75, 1.05))
    s1 = int(rng.uniform(0.012, 0.036) * SR)
    s2 = int(rng.uniform(0.115, 0.155) * SR)
    out[s1 : min(n, s1 + len(t1))] += t1[: min(len(t1), n - s1)] * 0.85
    out[s2 : min(n, s2 + len(t2))] += t2[: min(len(t2), n - s2)] * 0.55

    out = highpass_one_pole(soft_clip(out, 1.55), 145.0)
    out = biquad_lowpass(out, 2900.0, 0.707)
    return normalize(apply_fade(out, 0.002, 0.035), 0.84)


def make_transform(seed: int, dur_s: float = 2.15) -> np.ndarray:
    """Violent cascade of snapping wood/bones, tearing hide noise bursts, and a deep
    cavernous pink/brown-noise beast roar (180/420/850 Hz formants) — ZERO oscillators.
    """
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    out = np.zeros(n, dtype=np.float32)

    # 1) Escalating dry bone/wood fracture bursts across 0.0 - 1.15s
    snap_times = [0.01, 0.07, 0.14, 0.23, 0.31, 0.42, 0.53, 0.65, 0.79, 0.94, 1.10]
    for idx, st in enumerate(snap_times):
        s = int(max(0.0, st + rng.uniform(-0.012, 0.018)) * SR)
        imp = wood_snap_impulse(rng, dur_s=rng.uniform(0.055, 0.115), brightness=rng.uniform(0.7, 1.35))
        e = min(n, s + len(imp))
        gain = 0.72 + 0.48 * (idx / len(snap_times))
        out[s:e] += imp[: e - s] * gain

    # 2) Hide / membrane tearing rushes between bone snaps
    for wt, wd in [(0.18, 0.30), (0.50, 0.34), (0.86, 0.28)]:
        tear = air_whoosh_impulse(rng, dur_s=wd, fc_start=850.0, fc_end=2650.0)
        s = int(wt * SR)
        e = min(n, s + len(tear))
        out[s:e] += tear[: e - s] * 0.58

    # 3) Deep roaring beast exhale erupting at 0.38s (pure filtered pink/brown noise)
    roar_t = np.maximum(0.0, t - 0.36)
    roar_env = (t > 0.36).astype(np.float32) * (1.0 - np.exp(-roar_t * 9.0)) * np.exp(-np.maximum(0.0, roar_t - 0.72) * 2.15)
    out += gutteral_breath_layer(rng, n, intensity=1.22) * roar_env

    out = highpass_one_pole(soft_clip(out, 1.85), 85.0)
    out = wood_forest_tail(out, mix=0.18)
    out = biquad_lowpass(out, 2900.0, 0.707)
    return normalize(apply_fade(out, 0.004, 0.16), 0.94)


def make_hurt(seed: int, dur_s: float = 0.55) -> np.ndarray:
    """Dry choking gasp/snarl from pink/brown noise formants + crisp bone crack."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    env = (1.0 - np.exp(-t * 55.0)) * np.exp(-t * 4.5)
    choke = 0.35 + 0.65 * smooth_noise_env(rng, n, cutoff_hz=18.0)

    snarl = gutteral_breath_layer(rng, n, intensity=1.15) * choke * env
    snap = wood_snap_impulse(rng, dur_s=0.065, brightness=1.1)
    out = snarl.copy()
    out[: len(snap)] += snap * 0.72

    out = highpass_one_pole(soft_clip(out, 1.8), 115.0)
    out = biquad_lowpass(out, 2850.0, 0.707)
    return normalize(apply_fade(out, 0.003, 0.07), 0.90)


def make_death(seed: int, dur_s: float = 2.35) -> np.ndarray:
    """Collapsing dry wood/bone snaps + deep chest growl fading into ragged last breath."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    env = (1.0 - np.exp(-t * 22.0)) * np.exp(-t * 1.32)

    # Gradual loss of high resonance as the creature collapses
    breath = gutteral_breath_layer(rng, n, intensity=1.15)
    air_tail = biquad_bandpass(pink_noise(rng, n), np.linspace(1450.0, 320.0, n, dtype=np.float32), q=1.2) * 0.95
    out = (breath * (1.0 - 0.55 * u) + air_tail * 0.75) * env

    for ct in [0.10, 0.56, 1.12, 1.62]:
        s = int(ct * SR)
        imp = wood_snap_impulse(rng, dur_s=rng.uniform(0.055, 0.09), brightness=rng.uniform(0.7, 1.1))
        e = min(n, s + len(imp))
        out[s:e] += imp[: e - s] * 0.58

    out = highpass_one_pole(soft_clip(out, 1.7), 85.0)
    out = wood_forest_tail(out, mix=0.20)
    out = biquad_lowpass(out, 2650.0, 0.707)
    return normalize(apply_fade(out, 0.008, 0.25), 0.88)


def make_attack(seed: int, dur_s: float = 0.44) -> np.ndarray:
    """Sharp rushing air swoosh of claws + dry snapping jaw clack + low breath snarl."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    out = np.zeros(n, dtype=np.float32)

    # Air whip #1 + trailing secondary swoosh
    w1 = air_whoosh_impulse(rng, dur_s=0.22, fc_start=2750.0, fc_end=620.0)
    out[: len(w1)] += w1 * 1.15
    w2 = air_whoosh_impulse(rng, dur_s=0.18, fc_start=2150.0, fc_end=520.0)
    s2 = int(0.075 * SR)
    out[s2 : min(n, s2 + len(w2))] += w2[: min(len(w2), n - s2)] * 0.72

    # Dry snapping jaw clack (double wood-like tooth impact)
    c1 = wood_snap_impulse(rng, dur_s=0.055, brightness=1.22)
    c2 = wood_snap_impulse(rng, dur_s=0.042, brightness=1.42)
    j1 = int(0.14 * SR)
    j2 = int(0.165 * SR)
    out[j1 : min(n, j1 + len(c1))] += c1[: min(len(c1), n - j1)] * 1.0
    out[j2 : min(n, j2 + len(c2))] += c2[: min(len(c2), n - j2)] * 0.75

    # Short guttural snarl exhale underneath
    t = np.arange(n, dtype=np.float32) / SR
    snarl_env = np.exp(-((t - 0.12) ** 2) / 0.008)
    out += resonant_growl_bank(brown_noise(rng, n), gains=(0.75, 0.45, 0.25)) * snarl_env

    out = highpass_one_pole(soft_clip(out, 1.75), 110.0)
    out = biquad_lowpass(out, 2950.0, 0.707)
    return normalize(apply_fade(out, 0.003, 0.05), 0.92)


def write_ogg(name: str, data: np.ndarray):
    path = os.path.join(OUT_DIR, f"{name}.ogg")
    sf.write(path, data.astype(np.float32), SR, format="OGG", subtype="VORBIS")
    print(f"Generated {path} ({len(data)/SR:.2f}s, {os.path.getsize(path)} bytes)")


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    # Regenerates ONLY the 6 true-form sound sets using pure pink/brown/white noise.
    # Deliberately preserves twitch_1.ogg (skinwalker_disguise_tick), growl_*, pounce_1, and mimic_*.
    jobs = {
        "ambient_1": make_ambient(3101, 3.2),
        "ambient_2": make_ambient(3102, 2.85),
        "step_1": make_step(3801, 0.28),
        "step_2": make_step(3802, 0.26),
        "reveal_1": make_transform(3301, 2.2),
        "reveal_2": make_transform(3302, 2.05),
        "hurt_1": make_hurt(3401, 0.56),
        "hurt_2": make_hurt(3402, 0.50),
        "death_1": make_death(3501, 2.35),
        "attack_1": make_attack(3601, 0.44),
        "attack_2": make_attack(3602, 0.40),
    }
    for name, audio in jobs.items():
        write_ogg(name, audio)


if __name__ == "__main__":
    main()
