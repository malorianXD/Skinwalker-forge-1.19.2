#!/usr/bin/env python3
"""Procedural horror audio pipeline for the Skinwalker mod (Forge 1.19.2).

Revision 0.2:
  - Leaves existing disguise click sound (`twitch_1.ogg`), `growl_*`, and `pounce_1`
    untouched on disk by default (use `--all` to also synthesize them).
  - Raises low-pass cutoff to 3000 Hz across reworked true-form sounds to remove
    the muffled "underwater diver" tone while keeping organic, dry horror grit.
  - Synthesizes broken/warped animal mimicry calls for disguised Skinwalkers
    (`mimic_wolf`, `mimic_sheep`, `mimic_cow`, `mimic_fox`).

Dependencies: numpy, soundfile (with Vorbis support).
"""
import argparse
import math
import os
import sys

if os.path.isdir("/tmp/pydeps") and "/tmp/pydeps" not in sys.path:
    sys.path.insert(0, "/tmp/pydeps")

import numpy as np
import soundfile as sf

SR = 22050
TRUE_FORM_LPF_HZ = 3000.0
OUT_DIR = os.path.join("src", "main", "resources", "assets", "skinwalker", "sounds", "entity", "skinwalker")


def biquad_lowpass(x: np.ndarray, cutoff_hz: float, q: float = 0.707, sr: int = SR) -> np.ndarray:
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


def light_forest_air(x: np.ndarray, mix: float = 0.16, sr: int = SR) -> np.ndarray:
    """Short, dry open-woods early reflections without heavy underwater tail."""
    out = x.copy().astype(np.float32)
    taps = [(0.037, 0.24), (0.089, 0.16), (0.149, 0.09)]
    wet = np.zeros_like(out)
    for delay_s, gain in taps:
        d = int(delay_s * sr)
        if d < len(out):
            wet[d:] += out[:-d] * gain
    wet = biquad_lowpass(wet, TRUE_FORM_LPF_HZ, 0.707, sr)
    return (out * (1.0 - mix * 0.25) + wet * mix).astype(np.float32)


def normalize(x: np.ndarray, peak: float = 0.90) -> np.ndarray:
    m = float(np.max(np.abs(x)))
    if m < 1e-6:
        return x
    return (x / m * peak).astype(np.float32)


def apply_fade(x: np.ndarray, fade_in_s: float = 0.006, fade_out_s: float = 0.06, sr: int = SR) -> np.ndarray:
    y = x.copy()
    fi = min(int(fade_in_s * sr), len(y) // 3)
    fo = min(int(fade_out_s * sr), len(y) // 2)
    if fi > 0:
        y[:fi] *= np.linspace(0.0, 1.0, fi, dtype=np.float32)
    if fo > 0:
        y[-fo:] *= np.linspace(1.0, 0.0, fo, dtype=np.float32) ** 1.4
    return y


def saw_phase(freq_curve: np.ndarray) -> np.ndarray:
    ph = np.cumsum(freq_curve / SR)
    return (2.0 * (ph - np.floor(ph + 0.5))).astype(np.float32)


def dry_click(rng: np.random.Generator, dur_s: float = 0.055, center_hz: float = 1750.0) -> np.ndarray:
    """Dry brittle twig snap or joint pop with zero sub-bass hum."""
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    noise = rng.normal(0.0, 1.0, n).astype(np.float32)
    env = np.exp(-t * rng.uniform(75.0, 130.0))
    snap = np.exp(-np.maximum(0.0, t - rng.uniform(0.008, 0.018)) * 140.0) * (t > 0.008)
    raw = noise * (env + 0.65 * snap)
    hi = biquad_bandpass(raw, center_hz, q=2.1) * 1.4
    mid = biquad_bandpass(raw, center_hz * 0.48, q=1.8) * 0.75
    return normalize(highpass_one_pole(soft_clip(hi + mid, 2.0), 220.0), 0.9)


def bone_crack(rng: np.random.Generator, dur_s: float = 0.09, center_hz: float = 1450.0) -> np.ndarray:
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    noise = rng.normal(0.0, 1.0, n).astype(np.float32)
    env = np.exp(-t * rng.uniform(65.0, 105.0))
    snap2 = np.exp(-np.maximum(0.0, t - rng.uniform(0.011, 0.025)) * 130.0) * (t > 0.011)
    sig = noise * (env + 0.8 * snap2)
    body = biquad_bandpass(sig, center_hz, q=1.9) * 1.5
    crack_hi = biquad_bandpass(sig, min(2800.0, center_hz * 1.65), q=2.3) * 0.9
    click = np.sin(2.0 * math.pi * (center_hz * 0.55) * t * (1.0 - 0.5 * t / dur_s)) * env * 0.3
    return normalize(highpass_one_pole(soft_clip(body + crack_hi + click, 2.2), 180.0), 0.92)


def tendon_stretch(rng: np.random.Generator, dur_s: float = 0.38, start_hz: float = 280.0, end_hz: float = 780.0) -> np.ndarray:
    """Taut creaking sinew/tendon stretch using stick-slip impulses."""
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    rate = np.linspace(14.0, 42.0, n, dtype=np.float32)
    phase = np.cumsum(rate / SR)
    impulses = (np.abs(np.sin(math.pi * phase)) > 0.96).astype(np.float32) * rng.uniform(0.4, 1.0, n).astype(np.float32)
    fc = np.linspace(start_hz, end_hz, n, dtype=np.float32)
    creak = biquad_bandpass(impulses, fc, q=3.2) * 3.2
    scrape = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), fc * 1.35, q=2.0) * 0.25
    env = np.sin(np.pi * np.clip(t / dur_s, 0.0, 1.0)) ** 0.8
    return normalize(highpass_one_pole((creak + scrape) * env, 160.0), 0.85)


# --- REWORKED TRUE-FORM SOUNDS (LPF 3000 Hz, dry & visceral) ---

def make_ambient(seed: int, dur_s: float = 3.2) -> np.ndarray:
    """Drawn-out 'lanky' distorted moan-howl with drifting pitch glide, sharp vocal-cord
    breaks mimicking a shattered voice, and sparse dry joint clicks.
    """
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    out = np.zeros(n, dtype=np.float32)

    # Smooth stretched moan contour with abrupt falsetto/croak voice breaks
    u = t / dur_s
    env = (1.0 - np.exp(-t * 4.8)) * (1.0 - np.clip((u - 0.72) / 0.28, 0.0, 1.0)) ** 1.3
    pitch = (
        165.0
        + 195.0 * np.exp(-((u - 0.34) ** 2) / 0.045)
        - 65.0 * u
        + 26.0 * np.sin(2.0 * math.pi * 1.35 * t)
        + 9.0 * np.sin(2.0 * math.pi * 6.4 * t)
    )
    # Sharp vocal-cord breaks (sudden octave/fifth jumps and dropouts)
    for bt, width, jump in [(0.31, 0.035, 1.48), (0.56, 0.028, 0.62), (0.74, 0.022, 1.36)]:
        mask = np.exp(-((u - bt) ** 2) / (width * width))
        pitch = pitch * (1.0 + (jump - 1.0) * mask)
        env = env * (1.0 - 0.55 * np.exp(-((u - (bt - 0.01)) ** 2) / 0.0005))

    pitch = np.maximum(65.0, biquad_lowpass(pitch.astype(np.float32), 28.0))
    voice_main = saw_phase(pitch) * 0.62
    voice_crack = saw_phase(pitch * 1.028) * 0.32
    sub_throat = np.sin(2.0 * math.pi * np.cumsum(pitch * 0.5 / SR)) * 0.28
    breath = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), pitch * 2.7 + 420.0, q=1.5) * 0.52

    formant = (
        biquad_bandpass(voice_main + voice_crack, 640.0 + 380.0 * np.sin(u * math.pi), q=1.35) * 1.25
        + biquad_bandpass(voice_main + voice_crack, 1650.0, q=1.9) * 0.62
        + sub_throat
        + breath
    )
    out += soft_clip(formant, 2.35) * env

    # Sparse dry joint clicks layered behind the wail
    for ct in [0.18, 0.92, 1.74, 2.48]:
        ct_j = ct + rng.uniform(-0.08, 0.08)
        if 0.05 < ct_j < dur_s - 0.08:
            c = dry_click(rng, dur_s=rng.uniform(0.04, 0.065), center_hz=rng.uniform(1350.0, 2400.0))
            s = int(ct_j * SR)
            e = min(n, s + len(c))
            out[s:e] += c[: e - s] * 0.52

    out = highpass_one_pole(out, 110.0)
    out = light_forest_air(out, mix=0.18)
    out = biquad_lowpass(out, TRUE_FORM_LPF_HZ, 0.72)
    return normalize(apply_fade(out, 0.03, 0.22), 0.86)


def make_step(seed: int, dur_s: float = 0.28) -> np.ndarray:
    """Dry asymmetric twig snap + claws scraping earth + dry joint click (no metallic boom)."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    out = np.zeros(n, dtype=np.float32)

    # 1) Dry earth crunch (strictly high-passed above 170 Hz -> zero bass hum!)
    grit_env = np.exp(-((t - 0.05) ** 2) / 0.0022) + 0.55 * np.exp(-((t - 0.12) ** 2) / 0.0014)
    grit = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), rng.uniform(820.0, 1180.0), q=0.95) * grit_env * 0.72
    out += grit

    # 2) Claw scrape across dirt/bark
    scrape_env = np.exp(-((t - 0.095) ** 2) / 0.0016)
    scrape_fc = np.linspace(rng.uniform(1650.0, 2100.0), rng.uniform(2300.0, 2750.0), n, dtype=np.float32)
    out += biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), scrape_fc, q=1.8) * scrape_env * 0.65

    # 3) Asymmetric dry twig crack + joint tick
    twig = dry_click(rng, dur_s=0.05, center_hz=rng.uniform(1650.0, 2450.0))
    joint = dry_click(rng, dur_s=0.038, center_hz=rng.uniform(980.0, 1380.0))
    s1 = int(rng.uniform(0.015, 0.04) * SR)
    out[s1 : min(n, s1 + len(twig))] += twig[: min(len(twig), n - s1)] * 0.78
    s2 = int(rng.uniform(0.11, 0.16) * SR)
    out[s2 : min(n, s2 + len(joint))] += joint[: min(len(joint), n - s2)] * 0.52

    out = highpass_one_pole(out, 175.0)
    out = biquad_lowpass(soft_clip(out, 1.6), TRUE_FORM_LPF_HZ, 0.707)
    return normalize(apply_fade(out, 0.002, 0.04), 0.84)


def make_transform(seed: int, dur_s: float = 2.2) -> np.ndarray:
    """Sharp cracking bones + stretching tendons transitioning into a breaking beast-human screech."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    out = np.zeros(n, dtype=np.float32)

    # 1) Bone fractures escalating rapidly during the first 1.1s
    crack_times = [0.02, 0.08, 0.16, 0.27, 0.36, 0.48, 0.60, 0.73, 0.88, 1.04]
    for idx, ct in enumerate(crack_times):
        s = int(max(0.0, ct + rng.uniform(-0.015, 0.02)) * SR)
        c = bone_crack(rng, dur_s=rng.uniform(0.055, 0.11), center_hz=rng.uniform(950.0, 2450.0))
        e = min(n, s + len(c))
        out[s:e] += c[: e - s] * (0.7 + 0.45 * (idx / len(crack_times)))

    # 2) Stretching sinew/tendons layered between snaps
    for st, sd, f0, f1 in [(0.12, 0.42, 320.0, 880.0), (0.45, 0.48, 420.0, 1280.0), (0.76, 0.38, 600.0, 1520.0)]:
        ts = tendon_stretch(rng, sd, f0, f1)
        s = int(st * SR)
        e = min(n, s + len(ts))
        out[s:e] += ts[: e - s] * 0.68

    # 3) Breaking beast-human screech erupting from 0.45s to end
    st_t = np.maximum(0.0, t - 0.42)
    env = (t > 0.42).astype(np.float32) * (1.0 - np.exp(-st_t * 10.0)) * np.exp(-np.maximum(0.0, st_t - 0.85) * 2.2)
    pitch = (
        240.0
        + 460.0 * np.exp(-((st_t - 0.46) ** 2) / 0.11)
        - 160.0 * np.clip((st_t - 0.9) / 0.9, 0.0, 1.0)
        + 34.0 * np.sin(2.0 * math.pi * 11.5 * st_t)
        + rng.normal(0.0, 12.0, n).astype(np.float32)
    )
    # Vocal-cord tear crack midway through the scream
    tear_mask = np.exp(-((st_t - 0.68) ** 2) / 0.004)
    pitch = pitch * (1.0 + 0.42 * tear_mask)
    pitch = np.maximum(85.0, biquad_lowpass(pitch.astype(np.float32), 34.0))

    v1 = saw_phase(pitch)
    v2 = saw_phase(pitch * 1.06)
    v3 = saw_phase(pitch * 0.505)
    rasp = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1850.0, q=1.2) * 0.68
    screech = (
        biquad_bandpass(v1 * 0.55 + v2 * 0.42 + v3 * 0.35, 1180.0, q=1.05) * 1.25
        + biquad_bandpass(v1 + v2, 2250.0, q=1.7) * 0.72
        + rasp
    ) * env
    out += soft_clip(screech, 2.55) * 0.95

    out = highpass_one_pole(out, 105.0)
    out = light_forest_air(out, mix=0.22)
    out = biquad_lowpass(out, TRUE_FORM_LPF_HZ, 0.72)
    return normalize(apply_fade(out, 0.004, 0.16), 0.94)


def make_hurt(seed: int, dur_s: float = 0.56) -> np.ndarray:
    """Choking dry rasp + fractured throat snap."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    env = (1.0 - np.exp(-t * 60.0)) * np.exp(-t * 4.8)
    # Sputtering cough/choke modulation
    choke = 0.45 + 0.55 * np.maximum(0.0, np.sin(2.0 * math.pi * 24.0 * t))
    pitch = np.linspace(rng.uniform(480.0, 620.0), rng.uniform(175.0, 235.0), n, dtype=np.float32)
    pitch += 32.0 * np.sin(2.0 * math.pi * 27.0 * t)
    voice = saw_phase(pitch) * 0.6 + saw_phase(pitch * 1.07) * 0.35
    dry_air = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1650.0, q=1.15) * 0.95
    crack = np.zeros(n, dtype=np.float32)
    c = dry_click(rng, 0.06, 1750.0)
    crack[: len(c)] = c * 0.78

    sig = (biquad_bandpass(voice, 1050.0, q=1.1) * choke + dry_air * choke) * env + crack
    sig = highpass_one_pole(soft_clip(sig, 2.2), 160.0)
    sig = light_forest_air(sig, mix=0.14)
    sig = biquad_lowpass(sig, TRUE_FORM_LPF_HZ, 0.72)
    return normalize(apply_fade(sig, 0.004, 0.07), 0.90)


def make_death(seed: int, dur_s: float = 2.3) -> np.ndarray:
    """Choking dry rasp fading into a broken, wheezing last exhale."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    env = (1.0 - np.exp(-t * 24.0)) * np.exp(-t * 1.35)
    # Wheezing catch/sputter near start, fading into hollow dry exhale
    sputter = 0.5 + 0.5 * np.maximum(0.0, np.cos(2.0 * math.pi * (16.0 - 9.0 * u) * t)) * (1.0 - u)
    pitch = 380.0 * np.exp(-t * 1.25) + 72.0 + 18.0 * np.sin(2.0 * math.pi * 8.0 * t)
    voice = saw_phase(pitch) * 0.52 + saw_phase(pitch * 1.035) * 0.30
    exhale_fc = np.linspace(1800.0, 520.0, n, dtype=np.float32)
    exhale = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), exhale_fc, q=1.35) * 1.15
    out = (biquad_bandpass(voice, 880.0, q=1.2) * sputter + exhale) * env

    for ct in [0.12, 0.58, 1.28]:
        c = dry_click(rng, 0.065, rng.uniform(1100.0, 1850.0))
        s = int(ct * SR)
        e = min(n, s + len(c))
        out[s:e] += c[: e - s] * 0.55

    out = highpass_one_pole(soft_clip(out, 2.0), 135.0)
    out = light_forest_air(out, mix=0.20)
    out = biquad_lowpass(out, TRUE_FORM_LPF_HZ, 0.72)
    return normalize(apply_fade(out, 0.008, 0.24), 0.88)


def make_attack(seed: int, dur_s: float = 0.44) -> np.ndarray:
    """Razor-sharp claw air-whip + dry snapping jaw clack."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    noise = rng.normal(0.0, 1.0, n).astype(np.float32)

    # Sweeping whip swoosh of claws cutting air (high velocity frequency sweep!)
    whip_env = np.exp(-((t - 0.11) ** 2) / 0.0020)
    whip_fc = np.linspace(2900.0, 720.0, n, dtype=np.float32)
    whip = biquad_bandpass(noise, whip_fc, q=1.15) * whip_env * 1.85

    # Secondary trailing claw hiss
    whip2_env = np.exp(-((t - 0.18) ** 2) / 0.0024)
    whip2 = biquad_bandpass(noise, 1850.0, q=1.35) * whip2_env * 0.9

    # Dry snapping jaw clack (double bone-tooth impact!)
    clack1 = bone_crack(rng, dur_s=0.055, center_hz=rng.uniform(1700.0, 2250.0))
    clack2 = dry_click(rng, dur_s=0.04, center_hz=rng.uniform(2100.0, 2700.0))
    jaw = np.zeros(n, dtype=np.float32)
    s1 = int(0.145 * SR)
    s2 = int(0.165 * SR)
    jaw[s1 : min(n, s1 + len(clack1))] += clack1[: min(len(clack1), n - s1)] * 1.05
    jaw[s2 : min(n, s2 + len(clack2))] += clack2[: min(len(clack2), n - s2)] * 0.85

    sig = highpass_one_pole(soft_clip(whip + whip2 + jaw, 2.0), 180.0)
    sig = biquad_lowpass(sig, TRUE_FORM_LPF_HZ, 0.707)
    return normalize(apply_fade(sig, 0.003, 0.05), 0.92)


# --- BROKEN / UNCANNY ANIMAL MIMICRY SOUNDS (Part 2) ---

def make_mimic_wolf(seed: int, dur_s: float = 0.92) -> np.ndarray:
    """Broken wolf bark-whine: starts like a bark/yelp, then stretches off-pitch into a dry rasp."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    env = (1.0 - np.exp(-t * 40.0)) * (
        0.95 * np.exp(-((u - 0.14) ** 2) / 0.012)
        + 0.72 * np.exp(-((u - 0.52) ** 2) / 0.065)
    )
    pitch = np.where(u < 0.25, 360.0 - 520.0 * u, 230.0 + 180.0 * np.sin((u - 0.25) * 7.0) - 165.0 * (u - 0.25))
    pitch = np.maximum(78.0, biquad_lowpass(pitch.astype(np.float32), 26.0))
    # Glitch voice-break stutter halfway
    pitch *= 1.0 + 0.35 * np.exp(-((u - 0.46) ** 2) / 0.0018)
    v = saw_phase(pitch) * 0.68 + saw_phase(pitch * 1.035) * 0.32
    rasp = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1450.0, q=1.4) * (0.25 + 0.75 * u)
    sig = (biquad_bandpass(v, 760.0, q=1.25) + rasp * 0.7) * env
    sig = light_forest_air(highpass_one_pole(soft_clip(sig, 2.2), 140.0), mix=0.16)
    return normalize(apply_fade(biquad_lowpass(sig, TRUE_FORM_LPF_HZ, 0.72), 0.005, 0.10), 0.86)


def make_mimic_sheep(seed: int, dur_s: float = 1.25) -> np.ndarray:
    """Uncanny sheep bleat: starts recognizable with fast vibrato, then sags into a ragged human-like rasp."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    env = (1.0 - np.exp(-t * 25.0)) * (1.0 - np.clip((u - 0.68) / 0.32, 0.0, 1.0)) ** 1.2
    bleat_vib = 1.0 + (0.095 * (1.0 - 0.5 * u)) * np.sin(2.0 * math.pi * (14.5 - 6.0 * u) * t)
    pitch = (285.0 * (1.0 - 0.56 * (u ** 1.5))) * bleat_vib
    pitch = np.maximum(82.0, pitch.astype(np.float32))
    v = saw_phase(pitch) * 0.6 + saw_phase(pitch * 1.028) * 0.4
    formant = biquad_bandpass(v, 680.0 - 180.0 * u, q=1.8) * 1.1 + biquad_bandpass(v, 1850.0, q=2.0) * 0.65
    rasp = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1300.0, q=1.3) * (u ** 1.4) * 0.75
    sig = light_forest_air(highpass_one_pole(soft_clip((formant + rasp) * env, 2.15), 140.0), mix=0.16)
    return normalize(apply_fade(biquad_lowpass(sig, TRUE_FORM_LPF_HZ, 0.72), 0.008, 0.14), 0.85)


def make_mimic_cow(seed: int, dur_s: float = 1.65) -> np.ndarray:
    """Broken hollow cow moo that stretches too long and cracks into a dry throat wheeze."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    env = (1.0 - np.exp(-t * 14.0)) * (1.0 - np.clip((u - 0.65) / 0.35, 0.0, 1.0)) ** 1.25
    pitch = 135.0 - 38.0 * u + 45.0 * np.exp(-((u - 0.58) ** 2) / 0.005)
    pitch = np.maximum(62.0, biquad_lowpass(pitch.astype(np.float32), 20.0))
    v = saw_phase(pitch) * 0.65 + saw_phase(pitch * 1.03) * 0.35
    formant = biquad_bandpass(v, 360.0 + 180.0 * np.sin(u * math.pi), q=1.5) * 1.3 + biquad_bandpass(v, 1020.0, q=1.7) * 0.45
    rasp = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1150.0, q=1.3) * (u ** 1.3) * 0.68
    sig = light_forest_air(highpass_one_pole(soft_clip((formant + rasp) * env, 2.25), 110.0), mix=0.18)
    return normalize(apply_fade(biquad_lowpass(sig, TRUE_FORM_LPF_HZ, 0.72), 0.015, 0.16), 0.86)


def make_mimic_fox(seed: int, dur_s: float = 1.05) -> np.ndarray:
    """Warped fox screech stretching off-pitch with a dry wheezing tail."""
    rng = np.random.default_rng(seed)
    n = int(dur_s * SR)
    t = np.arange(n, dtype=np.float32) / SR
    u = t / dur_s
    env = (1.0 - np.exp(-t * 36.0)) * np.exp(-np.maximum(0.0, u - 0.32) * 2.9)
    pitch = 740.0 - 520.0 * (u ** 1.2) + 85.0 * np.sin(2.0 * math.pi * 10.5 * t) * (1.0 - 0.6 * u)
    pitch = np.maximum(120.0, biquad_lowpass(pitch.astype(np.float32), 30.0))
    v = saw_phase(pitch) * 0.58 + saw_phase(pitch * 1.055) * 0.42
    wheeze = biquad_bandpass(rng.normal(0.0, 1.0, n).astype(np.float32), 1950.0 - 650.0 * u, q=1.6) * (0.25 + 0.85 * u)
    sig = light_forest_air(highpass_one_pole(soft_clip((biquad_bandpass(v, 1450.0, q=1.25) + wheeze * 0.65) * env, 2.2), 190.0), mix=0.15)
    return normalize(apply_fade(biquad_lowpass(sig, TRUE_FORM_LPF_HZ, 0.72), 0.005, 0.12), 0.85)


def write_ogg(name: str, data: np.ndarray):
    path = os.path.join(OUT_DIR, f"{name}.ogg")
    sf.write(path, data.astype(np.float32), SR, format="OGG", subtype="VORBIS")
    size = os.path.getsize(path)
    print(f"Generated {path} ({len(data)/SR:.2f}s, {size} bytes)")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--all", action="store_true", help="Unused reserved flag; never overwrites twitch_1.ogg")
    parser.parse_args()

    os.makedirs(OUT_DIR, exist_ok=True)
    # Regenerate ONLY true-form sounds + new broken-animal mimicry calls.
    # Deliberately preserves twitch_1.ogg, growl_1/2.ogg, and pounce_1.ogg untouched!
    jobs = {
        "ambient_1": make_ambient(1101, 3.3),
        "ambient_2": make_ambient(1102, 2.9),
        "step_1": make_step(1801, 0.28),
        "step_2": make_step(1802, 0.26),
        "reveal_1": make_transform(1301, 2.25),
        "reveal_2": make_transform(1302, 2.10),
        "hurt_1": make_hurt(1401, 0.56),
        "hurt_2": make_hurt(1402, 0.50),
        "death_1": make_death(1501, 2.30),
        "attack_1": make_attack(1601, 0.44),
        "attack_2": make_attack(1602, 0.40),
        "mimic_wolf_1": make_mimic_wolf(2101, 0.92),
        "mimic_wolf_2": make_mimic_wolf(2102, 0.85),
        "mimic_sheep_1": make_mimic_sheep(2201, 1.25),
        "mimic_sheep_2": make_mimic_sheep(2202, 1.15),
        "mimic_cow_1": make_mimic_cow(2301, 1.65),
        "mimic_fox_1": make_mimic_fox(2401, 1.05),
    }
    for name, audio in jobs.items():
        write_ogg(name, audio)


if __name__ == "__main__":
    main()
