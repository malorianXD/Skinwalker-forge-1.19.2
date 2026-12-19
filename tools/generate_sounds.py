#!/usr/bin/env python3
"""Procedural horror audio pipeline for the Skinwalker mod (Forge 1.19.2).

Revision 0.4 — Biological glottal vocal synthesis & dull organic impacts:
  - Completely eliminates broadband noise hiss (noise strictly < 8% of signal RMS).
  - Completely avoids metallic/iron-golem ringing resonances.
  - Uses an asymmetric Rosenberg glottal pulse train (65 - 140 Hz) with organic
    cycle-to-cycle pitch drift, jitter, shimmer, and guttural period-doubled
    vocal fry, filtered through narrow vocal-tract formants (220 Hz, 540 Hz)
    for living beast-human roars, groans, and howls:
      * ambient_1/2  (skinwalker_ambient)
      * reveal_1/2   (skinwalker_transform / entity.skinwalker.reveal)
      * death_1      (skinwalker_death)
  - Uses dull organic flesh/wood thuds (80 -> 35 Hz damped pitch drop) paired
    with a brief non-metallic dry bone/wood click (and short guttural grunt on hurt):
      * hurt_1/2     (skinwalker_hurt)
      * attack_1/2   (skinwalker_attack)
      * step_1/2     (skinwalker_step — padded forest thump + dry twig click)
  - Deliberately leaves `twitch_1.ogg` (`skinwalker_disguise_tick`), `growl_*`,
    `pounce_1.ogg`, and `mimic_*` untouched byte-for-byte on disk.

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

# Narrow vocal tract formant targets requested for v0.4
VOCAL_F1_HZ = 220.0
VOCAL_F2_HZ = 540.0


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


def biquad_bandpass(x: np.ndarray, center_hz, q: float = 5.5, sr: int = SR) -> np.ndarray:
    if np.ndim(center_hz) > 0:
        fc_arr = np.clip(np.asarray(center_hz, dtype=np.float64), 35.0, sr * 0.45)
        w0_arr = 2.0 * math.pi * fc_arr / sr
        y = np.empty_like(x, dtype=np.float64)
        z1 = 0.0
        z2 = 0.0
        b0 = b2 = a1 = a2 = 0.0
        for i in range(len(x)):
            if (i & 31) == 0:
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


def normalize(x: np.ndarray, peak: float = 0.88) -> np.ndarray:
    m = float(np.max(np.abs(x)))
    return (x / m * peak).astype(np.float32) if m > 1e-6 else x


def soft_clip(x: np.ndarray, drive: float = 1.45) -> np.ndarray:
    return np.tanh(x * drive).astype(np.float32)


def apply_fade(x: np.ndarray, fade_in_s: float = 0.008, fade_out_s: float = 0.08) -> np.ndarray:
    y = x.copy()
    fi = min(int(fade_in_s * SR), len(y) // 3)
    fo = min(int(fade_out_s * SR), len(y) // 2)
    if fi > 0:
        y[:fi] *= np.linspace(0.0, 1.0, fi, dtype=np.float32)
    if fo > 0:
        y[-fo:] *= np.linspace(1.0, 0.0, fo, dtype=np.float32) ** 1.35
    return y


def smooth_drift(rng: np.random.Generator, n: int, cutoff_hz: float = 2.6) -> np.ndarray:
    """Slow organic biological drift in [-1, 1] used to avoid robotic flatness."""
    raw = biquad_lowpass(rng.normal(0.0, 1.0, n).astype(np.float32), cutoff_hz, 0.707)
    mx = float(np.max(np.abs(raw)))
    return (raw / mx).astype(np.float32) if mx > 1e-6 else raw


def rosenberg_glottal_source(
    rng: np.random.Generator,
    f0_curve: np.ndarray,
    jitter_depth: float = 0.032,
    shimmer_depth: float = 0.16,
    fry_depth: float = 0.28,
    open_quotient: float = 0.62,
) -> np.ndarray:
    """Asymmetric Rosenberg glottal pulse train mimicking living mammalian vocal cords.

    Generates rounded glottal opening + crisp vocal-fold closure + closed glottis rest,
    with cycle-to-cycle pitch jitter, amplitude shimmer, and period-doubled creaky fry
    (for a deep guttural beast-human growl without synth buzz or broadband hiss).
    """
    n = len(f0_curve)
    out = np.zeros(n, dtype=np.float32)
    phase = 0.0
    cycle_idx = 0
    cycle_freq_mul = 1.0
    cycle_amp = 1.0
    cycle_oq = open_quotient

    t1_frac = 0.82 * open_quotient
    t2_frac = open_quotient

    for i in range(n):
        f_inst = max(48.0, float(f0_curve[i]) * cycle_freq_mul)
        phase += f_inst / SR
        if phase >= 1.0:
            phase -= 1.0
            cycle_idx += 1
            # Cycle-to-cycle biological jitter & shimmer
            cycle_freq_mul = 1.0 + float(rng.uniform(-jitter_depth, jitter_depth))
            # Subtle period-doubled alternating vocal-fold weight (guttural animal fry)
            fry_mul = (1.0 - fry_depth) if (cycle_idx & 1) == 0 else (1.0 + fry_depth * 0.45)
            cycle_amp = fry_mul * (1.0 + float(rng.uniform(-shimmer_depth, shimmer_depth)))
            cycle_oq = float(np.clip(open_quotient + rng.uniform(-0.06, 0.05), 0.42, 0.72))
            t1_frac = 0.82 * cycle_oq
            t2_frac = cycle_oq

        if phase < t1_frac:
            val = 0.5 * (1.0 - math.cos(math.pi * phase / t1_frac))
        elif phase < t2_frac:
            val = math.cos(0.5 * math.pi * (phase - t1_frac) / max(1e-4, t2_frac - t1_frac))
        else:
            val = 0.0
        out[i] = val * cycle_amp

    # Remove DC offset so resonators stay warm and centered
    return highpass_one_pole(out - float(np.mean(out)), 42.0)


def vocal_tract_filter(
    glottal: np.ndarray,
    f1_curve,
    f2_curve,
    noise_mix: float = 0.04,
    rng: np.random.Generator | None = None,
) -> np.ndarray:
    """Filters glottal pulses through narrow vocal formants (220 Hz, 540 Hz).

    Noise aspiration is strictly capped (< 8% of RMS) to completely eliminate hiss.
    """
    f1 = biquad_bandpass(glottal, f1_curve, q=4.8) * 1.35
    f2 = biquad_bandpass(glottal, f2_curve, q=5.2) * 2.15
    f3 = biquad_bandpass(glottal, 1080.0, q=4.4) * 0.42
    chest = biquad_lowpass(glottal, 145.0, q=0.8) * 0.16
    voiced = f1 + f2 + f3 + chest

    if noise_mix > 0.0 and rng is not None:
        raw_n = biquad_bandpass(rng.normal(0.0, 1.0, len(glottal)).astype(np.float32), 480.0, q=1.8)
        v_rms = float(np.sqrt(np.mean(voiced ** 2) + 1e-12))
        n_rms = float(np.sqrt(np.mean(raw_n ** 2) + 1e-12))
        # Clamp strictly below 8% of voiced RMS
        safe_mix = min(noise_mix, 0.075)
        breath = raw_n * (v_rms * safe_mix / n_rms)
        out = voiced + breath
    else:
        out = voiced

    # Smooth gentle top roll-off removes any shrillness or residual static
    return biquad_lowpass(soft_clip(out, 1.48), 1650.0, q=0.707)


def organic_flesh_thud(
    rng: np.random.Generator,
    dur_s: float = 0.22,
    f_start: float = 80.0,
    f_end: float = 35.0,
) -> np.ndarray:
    """Dull heavy impact on flesh/wood (80 -> 35 Hz damped pulse, zero metal ring)."""
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    # Smooth exponential pitch drop from 80 Hz -> 35 Hz
    f_curve = f_end + (f_start - f_end) * np.exp(-t * 28.0)
    phase = np.cumsum(2.0 * math.pi * f_curve / SR)
    body = np.sin(phase).astype(np.float32) * np.exp(-t * 20.0) * (1.0 - np.exp(-t * 180.0))
    # Subtle warm 2nd harmonic quickly damped for woody meaty thickness (no metal!)
    wood_body = np.sin(phase * 1.98).astype(np.float32) * np.exp(-t * 52.0) * 0.28
    thud = body + wood_body
    return biquad_lowpass(soft_clip(thud, 1.45), 340.0, q=0.75)


def dry_wood_click(rng: np.random.Generator, dur_s: float = 0.032, fc_hz: float = 760.0) -> np.ndarray:
    """Ultra-short deadened dry bone/wood click (zero ringing iron resonance)."""
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    # Two-cycle heavily damped woody impulse + tiny low-pass noise transient (< 5% energy)
    p = 2.0 * math.pi * (fc_hz * (1.0 - 0.35 * (t / dur_s))) * t
    imp = np.sin(p).astype(np.float32) * np.exp(-t * 185.0) * (1.0 - np.exp(-t * 800.0))
    tap = biquad_lowpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1150.0, 0.8) * np.exp(-t * 260.0) * 0.14
    return biquad_lowpass(highpass_one_pole(imp + tap, 120.0), 1350.0, 0.707)


def measure_noise_floor_note(label: str, audio: np.ndarray, hf_cutoff: float = 2000.0):
    spec = np.abs(np.fft.rfft(audio))
    freqs = np.fft.rfftfreq(len(audio), 1.0 / SR)
    hf_pct = float(np.sum(spec[freqs >= hf_cutoff] ** 2) / (np.sum(spec ** 2) + 1e-12) * 100.0)
    print(f"  [{label:11s}] dur={len(audio)/SR:.2f}s hf>{int(hf_cutoff)}Hz={hf_pct:.2f}%")


# --- 6 TRUE-FORM SOUND SETS ---

def make_ambient(seed: int, dur_s: float = 3.1) -> np.ndarray:
    """Drawn-out low beast-human moan/groan (68 - 118 Hz glottal pulse, 220/540 Hz formants)."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    drift = smooth_drift(rng, n, cutoff_hz=1.8)

    # Low brooding inhale -> rising uneasy moan -> drooping exhausted tail
    f0 = 76.0 + 36.0 * np.exp(-((u - 0.36) ** 2) / 0.045) - 10.0 * u + 11.0 * drift
    f0 = np.clip(f0, 65.0, 132.0)

    env = (np.clip(u / 0.18, 0.0, 1.0) ** 1.25) * (1.0 - np.clip((u - 0.62) / 0.38, 0.0, 1.0)) ** 1.3
    # Hoarse irregular throat amplitude wobble (organic breathing strain)
    rasp = 0.72 + 0.28 * smooth_drift(rng, n, cutoff_hz=11.0)

    glottal = rosenberg_glottal_source(rng, f0, jitter_depth=0.036, shimmer_depth=0.18, fry_depth=0.34, open_quotient=0.60)
    f1 = VOCAL_F1_HZ + 26.0 * drift
    f2 = VOCAL_F2_HZ + 58.0 * smooth_drift(rng, n, cutoff_hz=2.3)
    out = vocal_tract_filter(glottal, f1, f2, noise_mix=0.045, rng=rng) * env * rasp

    out = highpass_one_pole(out, 50.0)
    return normalize(apply_fade(out, 0.08, 0.24), 0.86)


def make_transform(seed: int, dur_s: float = 2.15) -> np.ndarray:
    """Visceral bone/tendon clicks escalating into a guttural rising beast-human roar (70 -> 138 Hz)."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    drift = smooth_drift(rng, n, cutoff_hz=2.4)

    # Pitch sweeps brutally from deep 72 Hz chest rattle -> strained 138 Hz roar -> 86 Hz slump
    f0 = 72.0 + 66.0 * np.exp(-((u - 0.56) ** 2) / 0.065) + 12.0 * drift
    f0 = np.clip(f0, 65.0, 140.0)

    glottal = rosenberg_glottal_source(rng, f0, jitter_depth=0.045, shimmer_depth=0.22, fry_depth=0.38, open_quotient=0.58)
    roar_env = (np.clip((u - 0.14) / 0.24, 0.0, 1.0) ** 1.2) * (1.0 - np.clip((u - 0.72) / 0.28, 0.0, 1.0)) ** 1.25
    rasp = 0.68 + 0.32 * smooth_drift(rng, n, cutoff_hz=15.0)
    f1 = VOCAL_F1_HZ + 38.0 * np.exp(-((u - 0.55) ** 2) / 0.08) + 22.0 * drift
    f2 = VOCAL_F2_HZ + 85.0 * np.exp(-((u - 0.55) ** 2) / 0.08) + 45.0 * drift
    out = vocal_tract_filter(glottal, f1, f2, noise_mix=0.05, rng=rng) * roar_env * rasp

    # Crisp dull wooden/bone joint snaps during shell break (0.02 - 0.85s) — zero hiss/clang
    for st, fc, vol in [
        (0.02, 680.0, 0.62),
        (0.11, 820.0, 0.70),
        (0.22, 610.0, 0.65),
        (0.36, 910.0, 0.74),
        (0.51, 740.0, 0.60),
        (0.69, 860.0, 0.52),
    ]:
        s = int((st + rng.uniform(-0.015, 0.015)) * SR)
        click = dry_wood_click(rng, dur_s=0.036, fc_hz=fc) * vol
        e = min(n, s + len(click))
        out[s:e] += click[: e - s]

    # Single low chest-expansion thud at shell shed moment
    thud = organic_flesh_thud(rng, dur_s=0.26, f_start=82.0, f_end=36.0) * 0.68
    s_th = int(0.14 * SR)
    out[s_th : min(n, s_th + len(thud))] += thud[: min(len(thud), n - s_th)]

    out = highpass_one_pole(soft_clip(out, 1.42), 50.0)
    return normalize(apply_fade(out, 0.008, 0.18), 0.90)


def make_death(seed: int, dur_s: float = 2.35) -> np.ndarray:
    """Deep dying glottal moan descending 118 -> 65 Hz with failing vocal cords and soft collapse thud."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    drift = smooth_drift(rng, n, cutoff_hz=2.0)

    f0 = np.clip(116.0 - 52.0 * (u ** 0.72) + 8.0 * drift, 65.0, 128.0)
    env = (1.0 - np.exp(-t * 24.0)) * ((1.0 - u) ** 1.18)
    sputter = 0.58 + 0.42 * smooth_drift(rng, n, cutoff_hz=9.5)

    glottal = rosenberg_glottal_source(rng, f0, jitter_depth=0.048, shimmer_depth=0.25, fry_depth=0.45, open_quotient=0.66)
    f1 = VOCAL_F1_HZ - 35.0 * u + 16.0 * drift
    f2 = VOCAL_F2_HZ - 135.0 * u + 28.0 * drift
    out = vocal_tract_filter(glottal, f1, f2, noise_mix=0.055, rng=rng) * env * sputter

    # Soft heavy body collapse thud near the end
    thud = organic_flesh_thud(rng, dur_s=0.30, f_start=78.0, f_end=34.0) * 0.55
    s_th = int(1.38 * SR)
    out[s_th : min(n, s_th + len(thud))] += thud[: min(len(thud), n - s_th)]

    out = highpass_one_pole(out, 48.0)
    return normalize(apply_fade(out, 0.01, 0.28), 0.88)


def make_hurt(seed: int, dur_s: float = 0.42) -> np.ndarray:
    """Dull organic flesh/wood impact (80 -> 35 Hz) + brief dry bone click + short chesty grunt.
    ZERO iron-golem metallic resonance, ZERO hiss.
    """
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    out = np.zeros(n, dtype=np.float32)

    # 1) Dull heavy body blow (80 -> 35 Hz)
    thud = organic_flesh_thud(rng, dur_s=0.20, f_start=80.0, f_end=35.0) * 0.82
    out[: len(thud)] += thud

    # 2) Dry short bone/hide knock (non-metallic)
    click = dry_wood_click(rng, dur_s=0.036, fc_hz=rng.uniform(540.0, 680.0)) * 0.95
    out[: len(click)] += click

    # 3) Brief deep guttural flinch grunt (70-98 Hz glottal pulse, no ringing!)
    u = t / dur_s
    f0 = np.clip(96.0 - 26.0 * u, 66.0, 108.0)
    grunt_env = (1.0 - np.exp(-t * 60.0)) * np.exp(-t * 8.2)
    glottal = rosenberg_glottal_source(rng, f0, jitter_depth=0.04, shimmer_depth=0.20, fry_depth=0.35, open_quotient=0.58)
    grunt = vocal_tract_filter(glottal, 220.0, 520.0, noise_mix=0.03, rng=rng) * grunt_env * 1.15
    out += grunt

    out = highpass_one_pole(soft_clip(out, 1.35), 42.0)
    out = biquad_lowpass(out, 1380.0, 0.707)
    return normalize(apply_fade(out, 0.002, 0.06), 0.88)


def make_attack(seed: int, dur_s: float = 0.34) -> np.ndarray:
    """Heavy dull flesh/wood strike (80 -> 35 Hz) + dry jaw/bone snap + short low snarl."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    out = np.zeros(n, dtype=np.float32)

    # 1) Meaty swipe impact (80 -> 35 Hz)
    thud = organic_flesh_thud(rng, dur_s=0.18, f_start=82.0, f_end=35.0) * 0.80
    s_th = int(0.03 * SR)
    out[s_th : min(n, s_th + len(thud))] += thud[: min(len(thud), n - s_th)]

    # 2) Crisp dry wooden/bone double jaw clack (non-metallic!)
    c1 = dry_wood_click(rng, dur_s=0.032, fc_hz=rng.uniform(680.0, 840.0)) * 1.05
    c2 = dry_wood_click(rng, dur_s=0.026, fc_hz=rng.uniform(520.0, 660.0)) * 0.82
    out[: len(c1)] += c1
    s2 = int(0.055 * SR)
    out[s2 : min(n, s2 + len(c2))] += c2[: min(len(c2), n - s2)]

    # 3) Very short guttural lunge bark
    u = t / dur_s
    f0 = np.clip(112.0 - 40.0 * u, 68.0, 120.0)
    snarl_env = np.exp(-((t - 0.06) ** 2) / 0.0045)
    glottal = rosenberg_glottal_source(rng, f0, jitter_depth=0.04, shimmer_depth=0.20, fry_depth=0.35, open_quotient=0.56)
    out += vocal_tract_filter(glottal, 235.0, 540.0, noise_mix=0.03, rng=rng) * snarl_env * 1.05

    out = highpass_one_pole(soft_clip(out, 1.38), 42.0)
    out = biquad_lowpass(out, 1480.0, 0.707)
    return normalize(apply_fade(out, 0.002, 0.045), 0.90)


def make_step(seed: int, dur_s: float = 0.22) -> np.ndarray:
    """Dull padded forest footstep (82 -> 38 Hz thump) + brief dry twig click (no hiss)."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    out = np.zeros(n, dtype=np.float32)

    thud = organic_flesh_thud(rng, dur_s=0.14, f_start=rng.uniform(76.0, 86.0), f_end=38.0) * 0.92
    out[: len(thud)] += thud

    snap = dry_wood_click(rng, dur_s=0.026, fc_hz=rng.uniform(620.0, 820.0)) * 0.72
    s_sn = int(rng.uniform(0.015, 0.045) * SR)
    out[s_sn : min(n, s_sn + len(snap))] += snap[: min(len(snap), n - s_sn)]

    out = highpass_one_pole(out, 42.0)
    out = biquad_lowpass(out, 1300.0, 0.707)
    return normalize(apply_fade(out, 0.002, 0.03), 0.80)


def write_ogg(name: str, data: np.ndarray):
    path = os.path.join(OUT_DIR, f"{name}.ogg")
    sf.write(path, data.astype(np.float32), SR, format="OGG", subtype="VORBIS")
    measure_noise_floor_note(name, data)


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    # Regenerates ONLY the 6 true-form sound sets.
    # Deliberately leaves twitch_1.ogg (skinwalker_disguise_tick), growl_*, pounce_1, and mimic_* untouched!
    jobs = {
        "ambient_1": make_ambient(4101, 3.15),
        "ambient_2": make_ambient(4102, 2.85),
        "reveal_1": make_transform(4301, 2.20),
        "reveal_2": make_transform(4302, 2.05),
        "death_1": make_death(4501, 2.35),
        "hurt_1": make_hurt(4401, 0.42),
        "hurt_2": make_hurt(4402, 0.39),
        "attack_1": make_attack(4601, 0.34),
        "attack_2": make_attack(4602, 0.32),
        "step_1": make_step(4801, 0.22),
        "step_2": make_step(4802, 0.21),
    }
    for name, audio in jobs.items():
        write_ogg(name, audio)


if __name__ == "__main__":
    main()
