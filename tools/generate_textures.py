#!/usr/bin/env python3
"""Canonical 3D geometry spec, 128x128 UV packer, and pixel-art texture generator
for the Skinwalker mod (Forge 1.19.2).

Outputs:
  - src/main/resources/assets/skinwalker/textures/entity/skinwalker.png (128x128)
  - src/main/resources/assets/skinwalker/textures/entity/skinwalker_eyes.png (128x128)
  - src/main/resources/assets/skinwalker/textures/mob_effect/bleeding.png (18x18)
  - src/main/resources/skinwalker_logo.png (128x128)
  - /tmp/skinwalker_model_spec.json (exact UV offsets for SkinwalkerModel.java)
"""
import json
import math
import os
import random
import sys

if os.path.isdir("/tmp/pydeps") and "/tmp/pydeps" not in sys.path:
    sys.path.insert(0, "/tmp/pydeps")

import numpy as np
from PIL import Image, ImageDraw

TEX_W = 128
TEX_H = 128

# Helper to define boxes: (name, x, y, z, dx, dy, dz, deform, mat, blood, eyes_face)
# Minecraft box UV footprint size: w = 2*(dz + dx), h = dz + dy
def box(name, x, y, z, dx, dy, dz, mat, deform=0.0, blood=0.0, eyes=None, rot=None):
    return {
        "name": name,
        "x": x, "y": y, "z": z,
        "dx": dx, "dy": dy, "dz": dz,
        "deform": deform,
        "mat": mat,
        "blood": blood,
        "eyes": eyes,
    }


def build_parts_spec():
    """Exact hierarchical parts for SkinwalkerModel.
    Ground plane: y = 24 in root space. Negative Y goes UP, negative Z is FRONT.
    Target skull crown height: ~45.5 units (~2.84 blocks), horn tips ~49.5 units (~3.09 blocks).
    """
    parts = [
        # --- ROOT / HIPS ---
        {
            "name": "root", "parent": None,
            "pivot": [0.0, 24.0, 0.0], "rot": [0.0, 0.0, 0.0],
            "boxes": []
        },
        {
            "name": "hips", "parent": "root",
            "pivot": [0.0, -21.5, 0.5], "rot": [0.0, 0.0, 0.0],
            "boxes": [
                box("pelvis_core", -4.0, -1.5, -2.0, 8, 4, 4, "skin", blood=0.2),
                box("pelvis_bone", -4.5, -1.0, -2.5, 9, 2, 5, "bone", deform=-0.1, blood=0.15),
                box("coccyx", -1.0, 1.0, 1.8, 2, 3, 2, "bone", deform=-0.15),
            ]
        },
        # --- WAIST PELT (swaying ragged loin strips) ---
        {
            "name": "waist_pelt", "parent": "hips",
            "pivot": [0.0, 0.5, 0.0], "rot": [0.0, 0.0, 0.0],
            "boxes": [
                box("waist_belt", -4.6, -1.5, -2.6, 9, 3, 5, "pelt", deform=0.15, blood=0.25),
                box("loin_front", -3.0, 1.0, -2.8, 6, 7, 1, "pelt", deform=0.05, blood=0.45),
                box("loin_back", -3.5, 1.0, 2.0, 7, 8, 1, "pelt", deform=0.05, blood=0.25),
                box("loin_right", -5.0, 1.0, -1.5, 1, 7, 4, "pelt", deform=0.05, blood=0.2),
                box("loin_left", 4.0, 1.0, -1.5, 1, 7, 4, "pelt", deform=0.05, blood=0.2),
            ]
        },
        # --- TORSO (emaciated abdomen -> hunched ribcage -> spine -> shoulder pelt) ---
        {
            "name": "torso", "parent": "hips",
            "pivot": [0.0, -1.0, 0.0], "rot": [0.34, 0.0, 0.0],
            "boxes": [
                # Sunken narrow waist / abdomen
                box("abdomen", -3.0, -7.5, -1.6, 6, 7, 3, "skin", blood=0.4),
                box("lumbar_1", -1.0, -2.5, 1.3, 2, 2, 2, "bone", deform=-0.15),
                box("lumbar_2", -1.0, -5.0, 1.4, 2, 2, 2, "bone", deform=-0.1),
                box("lumbar_3", -1.0, -7.5, 1.5, 2, 2, 2, "bone", deform=-0.1),
            ]
        },
        {
            "name": "ribs", "parent": "torso",
            "pivot": [0.0, -7.0, 0.0], "rot": [0.14, 0.0, 0.0],
            "boxes": [
                # Deep hollowed ribcage core
                box("chest_core", -4.5, -8.5, -2.0, 9, 9, 5, "dark_cavity", blood=0.35),
                # Sternum bone running down front center
                box("sternum", -1.0, -8.5, -3.1, 2, 8, 1, "bone", deform=0.05, blood=0.5),
                # 4 pairs of 3D protruding rib arches wrapping chest
                box("rib_r1", -5.2, -7.8, -3.2, 5, 1, 5, "bone", deform=0.1, blood=0.35),
                box("rib_l1", 0.2, -7.8, -3.2, 5, 1, 5, "bone", deform=0.1, blood=0.35),
                box("rib_r2", -5.1, -5.8, -3.1, 5, 1, 5, "bone", deform=0.05, blood=0.45),
                box("rib_l2", 0.1, -5.8, -3.1, 5, 1, 5, "bone", deform=0.05, blood=0.45),
                box("rib_r3", -4.7, -3.8, -2.9, 4, 1, 5, "bone", deform=0.05, blood=0.5),
                box("rib_l3", 0.7, -3.8, -2.9, 4, 1, 5, "bone", deform=0.05, blood=0.5),
                box("rib_r4", -4.1, -1.8, -2.6, 4, 1, 4, "bone", deform=0.0, blood=0.4),
                box("rib_l4", 0.1, -1.8, -2.6, 4, 1, 4, "bone", deform=0.0, blood=0.4),
                # Gaunt upper shoulders / clavicles
                box("clavicle", -6.0, -9.2, -2.2, 12, 2, 4, "skin", blood=0.25),
                # Raised sharp shoulder blades (scapulae)
                box("scapula_r", -5.0, -8.8, 2.3, 3, 5, 2, "bone", deform=-0.1),
                box("scapula_l", 2.0, -8.8, 2.3, 3, 5, 2, "bone", deform=-0.1),
                # 5 sharp protruding dorsal spine vertebrae arcing down the back
                box("spine_1", -1.0, -9.2, 2.6, 2, 2, 3, "bone", deform=-0.1),
                box("spine_2", -1.0, -7.2, 3.0, 2, 2, 3, "bone", deform=-0.05),
                box("spine_3", -1.0, -5.2, 3.2, 2, 2, 3, "bone", deform=0.0),
                box("spine_4", -1.0, -3.2, 2.9, 2, 2, 3, "bone", deform=-0.05),
                box("spine_5", -1.0, -1.2, 2.4, 2, 2, 2, "bone", deform=-0.1),
            ]
        },
        # --- TATTERED WOLF/BEAST PELT ON SHOULDERS ---
        {
            "name": "pelt", "parent": "ribs",
            "pivot": [0.0, -8.8, 0.2], "rot": [0.0, 0.0, 0.0],
            "boxes": [
                box("pelt_mantle", -7.0, -1.2, -3.0, 14, 3, 7, "pelt", deform=0.2, blood=0.15),
                box("pelt_back_l", -5.5, 1.5, 2.6, 5, 9, 1, "pelt", deform=0.15, blood=0.2),
                box("pelt_back_r", 0.5, 1.5, 2.6, 5, 11, 1, "pelt", deform=0.15, blood=0.2),
                box("pelt_back_mid", -2.5, 1.5, 3.3, 5, 7, 1, "pelt", deform=0.1, blood=0.1),
                box("pelt_shoulder_r", -8.0, -0.5, -2.5, 2, 6, 6, "pelt", deform=0.15, blood=0.2),
                box("pelt_shoulder_l", 6.0, -0.5, -2.5, 2, 6, 6, "pelt", deform=0.15, blood=0.2),
                box("pelt_chest_strap", -4.0, 0.5, -3.3, 2, 7, 1, "pelt", deform=0.05, blood=0.45),
                box("pelt_chest_tab", 2.0, 0.5, -3.3, 3, 4, 1, "pelt", deform=0.05, blood=0.3),
            ]
        },
        # --- LONG HUNCHED NECK WITH CERVICAL VERTEBRAE ---
        {
            "name": "neck", "parent": "ribs",
            "pivot": [0.0, -8.5, -0.2], "rot": [0.46, 0.0, 0.0],
            "boxes": [
                box("neck_column", -2.0, -7.8, -1.8, 4, 8, 4, "skin", blood=0.3),
                box("neck_tendon_r", -2.3, -7.0, -2.0, 1, 7, 1, "skin", deform=-0.1, blood=0.35),
                box("neck_tendon_l", 1.3, -7.0, -2.0, 1, 7, 1, "skin", deform=-0.1, blood=0.35),
                box("cerv_1", -1.0, -2.2, 1.6, 2, 2, 2, "bone", deform=-0.1),
                box("cerv_2", -1.0, -4.6, 1.7, 2, 2, 2, "bone", deform=-0.1),
                box("cerv_3", -1.0, -7.0, 1.6, 2, 2, 2, "bone", deform=-0.15),
            ]
        },
        # --- BEAST-HUMAN SKULL HEAD ---
        {
            "name": "head", "parent": "neck",
            "pivot": [0.0, -7.5, -0.4], "rot": [-0.90, 0.0, 0.0],
            "boxes": [
                # Main skull cranium
                box("cranium", -3.5, -5.8, -3.5, 7, 5, 7, "bone", blood=0.2),
                # Pronounced projecting brow ridge above empty sockets
                box("brow_ridge", -4.0, -4.8, -4.4, 8, 2, 2, "bone", deform=0.05, blood=0.15),
                # Hollowed dark eye sockets (left and right eye glowing pinpoints on front face!)
                box("socket_r", -3.2, -3.5, -3.8, 2, 2, 2, "socket", deform=-0.05, eyes="right"),
                box("socket_l", 1.2, -3.5, -3.8, 2, 2, 2, "socket", deform=-0.05, eyes="left"),
                # Deep gaunt cheekbones framing eye sockets
                box("cheek_r", -4.0, -2.2, -3.6, 2, 2, 4, "bone", deform=-0.1, blood=0.3),
                box("cheek_l", 2.0, -2.2, -3.6, 2, 2, 4, "bone", deform=-0.1, blood=0.3),
                # Elongated animal-human skull snout / muzzle
                box("snout_top", -2.0, -2.8, -8.5, 4, 2, 5, "bone", blood=0.55),
                box("snout_tip", -1.5, -2.6, -9.2, 3, 2, 1, "dark_cavity", blood=0.7),
                # Upper fangs / teeth row
                box("teeth_upper_front", -1.8, -1.0, -8.3, 4, 1, 1, "fang", deform=-0.15, blood=0.8),
                box("fang_ur", -1.9, -1.2, -7.2, 1, 2, 1, "fang", deform=-0.22, blood=0.85),
                box("fang_ul", 0.9, -1.2, -7.2, 1, 2, 1, "fang", deform=-0.22, blood=0.85),
                box("teeth_upper_r", -1.9, -1.0, -6.2, 1, 1, 3, "fang", deform=-0.18, blood=0.65),
                box("teeth_upper_l", 0.9, -1.0, -6.2, 1, 1, 3, "fang", deform=-0.18, blood=0.65),
                # Back scalp wolf-pelt shreds hanging down back of skull
                box("scalp_pelt", -3.8, -5.9, 1.2, 8, 5, 3, "pelt", deform=0.15, blood=0.1),
                box("scalp_drape", -3.0, -1.2, 2.8, 6, 5, 1, "pelt", deform=0.1, blood=0.2),
            ]
        },
        # --- CROOKED CURVED HORNS / ANTLERS (children of head) ---
        {
            "name": "right_horn", "parent": "head",
            "pivot": [-2.8, -5.2, 0.2], "rot": [-0.52, -0.22, -0.42],
            "boxes": [
                box("horn_r1", -1.0, -4.4, -1.0, 2, 4, 2, "horn", deform=-0.15),
                box("horn_r2", -1.3, -7.2, -0.4, 1, 3, 1, "horn", deform=0.1),
                box("horn_r_tine", -2.5, -5.0, -1.0, 2, 1, 1, "horn", deform=-0.1),
            ]
        },
        {
            "name": "left_horn", "parent": "head",
            "pivot": [2.8, -5.2, 0.2], "rot": [-0.52, 0.22, 0.42],
            "boxes": [
                box("horn_l1", -1.0, -4.4, -1.0, 2, 4, 2, "horn", deform=-0.15),
                box("horn_l2", 0.3, -7.2, -0.4, 1, 3, 1, "horn", deform=0.1),
                box("horn_l_tine", 0.5, -5.0, -1.0, 2, 1, 1, "horn", deform=-0.1),
            ]
        },
        # --- SEPARATELY ANIMATED LOWER JAW ---
        {
            "name": "jaw", "parent": "head",
            "pivot": [0.0, -0.6, -1.6], "rot": [0.18, 0.0, 0.0],
            "boxes": [
                box("jaw_back", -2.6, -0.4, -1.2, 5, 2, 2, "bone", deform=-0.1, blood=0.5),
                box("jaw_main", -1.8, 0.2, -6.6, 4, 2, 6, "bone", deform=-0.12, blood=0.72),
                box("jaw_throat", -1.5, -0.4, -4.5, 3, 1, 4, "dark_cavity", blood=0.85),
                box("teeth_lower", -1.6, -0.8, -6.4, 3, 1, 1, "fang", deform=-0.15, blood=0.85),
                box("fang_lr", -1.7, -1.0, -5.2, 1, 2, 1, "fang", deform=-0.24, blood=0.9),
                box("fang_ll", 0.7, -1.0, -5.2, 1, 2, 1, "fang", deform=-0.24, blood=0.9),
            ]
        },
        # --- RIGHT LONG JOINTED ARM (upper -> forearm -> hand -> 4 claws) ---
        {
            "name": "right_upper_arm", "parent": "ribs",
            "pivot": [-6.5, -7.8, 0.0], "rot": [-0.15, 0.0, 0.14],
            "boxes": [
                box("r_deltoid", -2.0, -1.5, -2.0, 4, 4, 4, "skin", blood=0.25),
                box("r_humerus", -1.5, 2.0, -1.5, 3, 9, 3, "skin", blood=0.35),
            ]
        },
        {
            "name": "right_forearm", "parent": "right_upper_arm",
            "pivot": [0.0, 10.6, 0.0], "rot": [-0.52, 0.0, 0.0],
            "boxes": [
                box("r_elbow_spur", -1.0, -1.0, 0.8, 2, 2, 2, "bone", deform=-0.1, blood=0.35),
                box("r_forearm", -1.4, 0.0, -1.4, 3, 11, 3, "skin", blood=0.72),
            ]
        },
        {
            "name": "right_hand", "parent": "right_forearm",
            "pivot": [0.0, 10.6, -0.2], "rot": [0.15, 0.0, 0.0],
            "boxes": [
                box("r_palm", -1.6, 0.0, -1.2, 3, 4, 2, "skin", blood=0.85),
                # 4 individual curved 3D claws!
                box("r_claw_1", -1.6, 3.6, -1.2, 1, 5, 1, "claw", deform=-0.1, blood=0.95),
                box("r_claw_2", -0.5, 3.6, -1.4, 1, 6, 1, "claw", deform=-0.08, blood=0.95),
                box("r_claw_3", 0.6, 3.6, -1.2, 1, 5, 1, "claw", deform=-0.1, blood=0.95),
                box("r_claw_thumb", 1.2, 1.5, -1.4, 1, 4, 1, "claw", deform=-0.12, blood=0.9),
            ]
        },
        # --- LEFT LONG JOINTED ARM (mirrored) ---
        {
            "name": "left_upper_arm", "parent": "ribs",
            "pivot": [6.5, -7.8, 0.0], "rot": [-0.15, 0.0, -0.14],
            "boxes": [
                box("l_deltoid", -2.0, -1.5, -2.0, 4, 4, 4, "skin", blood=0.25),
                box("l_humerus", -1.5, 2.0, -1.5, 3, 9, 3, "skin", blood=0.35),
            ]
        },
        {
            "name": "left_forearm", "parent": "left_upper_arm",
            "pivot": [0.0, 10.6, 0.0], "rot": [-0.52, 0.0, 0.0],
            "boxes": [
                box("l_elbow_spur", -1.0, -1.0, 0.8, 2, 2, 2, "bone", deform=-0.1, blood=0.35),
                box("l_forearm", -1.4, 0.0, -1.4, 3, 11, 3, "skin", blood=0.72),
            ]
        },
        {
            "name": "left_hand", "parent": "left_forearm",
            "pivot": [0.0, 10.6, -0.2], "rot": [0.15, 0.0, 0.0],
            "boxes": [
                box("l_palm", -1.4, 0.0, -1.2, 3, 4, 2, "skin", blood=0.85),
                box("l_claw_1", -1.6, 3.6, -1.2, 1, 5, 1, "claw", deform=-0.1, blood=0.95),
                box("l_claw_2", -0.5, 3.6, -1.4, 1, 6, 1, "claw", deform=-0.08, blood=0.95),
                box("l_claw_3", 0.6, 3.6, -1.2, 1, 5, 1, "claw", deform=-0.1, blood=0.95),
                box("l_claw_thumb", -2.2, 1.5, -1.4, 1, 4, 1, "claw", deform=-0.12, blood=0.9),
            ]
        },
        # --- RIGHT DIGITIGRADE LEG (thigh -> shin/hock -> elongated paw + 3 toe claws) ---
        {
            "name": "right_thigh", "parent": "hips",
            "pivot": [-3.6, 0.5, 0.0], "rot": [-0.38, 0.0, 0.0],
            "boxes": [
                box("r_thigh_core", -2.0, -1.0, -2.5, 4, 10, 5, "skin", blood=0.3),
                box("r_hip_bone", -2.5, -0.5, -2.0, 1, 3, 4, "bone", deform=-0.1),
            ]
        },
        {
            "name": "right_shin", "parent": "right_thigh",
            "pivot": [0.0, 8.6, 0.4], "rot": [0.92, 0.0, 0.0],
            "boxes": [
                box("r_knee_cap", -1.4, -1.2, -2.4, 3, 3, 2, "bone", deform=-0.12, blood=0.5),
                box("r_calf", -1.5, 0.0, -1.5, 3, 12, 3, "skin", blood=0.55),
                box("r_hock_spur", -1.0, 10.5, 1.0, 2, 2, 2, "bone", deform=-0.15),
            ]
        },
        {
            "name": "right_paw", "parent": "right_shin",
            "pivot": [0.0, 11.4, -0.4], "rot": [-0.54, 0.0, 0.0],
            "boxes": [
                box("r_foot", -1.8, -0.3, -4.5, 4, 2, 6, "skin", blood=0.7),
                box("r_toe_1", -1.8, 0.2, -6.5, 1, 1, 2, "claw", deform=0.05, blood=0.9),
                box("r_toe_2", -0.5, 0.2, -7.2, 1, 1, 3, "claw", deform=0.05, blood=0.9),
                box("r_toe_3", 0.9, 0.2, -6.5, 1, 1, 2, "claw", deform=0.05, blood=0.9),
            ]
        },
        # --- LEFT DIGITIGRADE LEG (mirrored) ---
        {
            "name": "left_thigh", "parent": "hips",
            "pivot": [3.6, 0.5, 0.0], "rot": [-0.38, 0.0, 0.0],
            "boxes": [
                box("l_thigh_core", -2.0, -1.0, -2.5, 4, 10, 5, "skin", blood=0.3),
                box("l_hip_bone", 1.5, -0.5, -2.0, 1, 3, 4, "bone", deform=-0.1),
            ]
        },
        {
            "name": "left_shin", "parent": "left_thigh",
            "pivot": [0.0, 8.6, 0.4], "rot": [0.92, 0.0, 0.0],
            "boxes": [
                box("l_knee_cap", -1.6, -1.2, -2.4, 3, 3, 2, "bone", deform=-0.12, blood=0.5),
                box("l_calf", -1.5, 0.0, -1.5, 3, 12, 3, "skin", blood=0.55),
                box("l_hock_spur", -1.0, 10.5, 1.0, 2, 2, 2, "bone", deform=-0.15),
            ]
        },
        {
            "name": "left_paw", "parent": "left_shin",
            "pivot": [0.0, 11.4, -0.4], "rot": [-0.54, 0.0, 0.0],
            "boxes": [
                box("l_foot", -2.2, -0.3, -4.5, 4, 2, 6, "skin", blood=0.7),
                box("l_toe_1", -1.9, 0.2, -6.5, 1, 1, 2, "claw", deform=0.05, blood=0.9),
                box("l_toe_2", -0.5, 0.2, -7.2, 1, 1, 3, "claw", deform=0.05, blood=0.9),
                box("l_toe_3", 0.8, 0.2, -6.5, 1, 1, 2, "claw", deform=0.05, blood=0.9),
            ]
        },
    ]
    return parts


def pack_uvs(parts):
    """Exact Minecraft box UV shelf packer with 1px padding where possible."""
    rects = []
    for p in parts:
        for b in p["boxes"]:
            w = 2 * (b["dz"] + b["dx"])
            h = b["dz"] + b["dy"]
            rects.append((h, w, b))
    rects.sort(key=lambda t: (-t[0], -t[1]))

    x = 0
    y = 0
    shelf_h = 0
    for h, w, b in rects:
        if x + w > TEX_W:
            x = 0
            y += shelf_h
            shelf_h = 0
        if y + h > TEX_H:
            raise RuntimeError(f"UV overflow at box {b['name']}: y={y}, h={h}, x={x}, w={w}")
        b["u"] = x
        b["v"] = y
        b["uw"] = w
        b["uh"] = h
        x += w
        shelf_h = max(shelf_h, h)

    used_h = y + shelf_h
    print(f"Packed {len(rects)} boxes cleanly inside {TEX_W}x{TEX_H} (used height: {used_h}px)")


def clamp_c(v):
    return int(max(0, min(255, round(v))))


def shade_pixel(mat, fx, fy, face, rng, blood_amt):
    """Procedural pixel-art color generator for each material."""
    n = rng.uniform(-1.0, 1.0)
    if mat == "skin":
        # Bleached, ash-smeared corpse skin with subtle sinew striations & dried blood
        base = np.array([154.0, 143.0, 134.0])
        ash = math.sin(fx * 5.3 + fy * 3.1) * 0.5 + 0.5
        sinew = math.sin(fx * 18.0 + fy * 1.4) * 0.5 + 0.5
        col = base - ash * np.array([34.0, 32.0, 29.0]) - sinew * np.array([14.0, 15.0, 14.0]) + n * 10.0
        if face in ("bottom", "back"):
            col *= 0.86
        if face == "top":
            col *= 1.06
        # Dark grime crevices near edges
        edge = min(fx, 1.0 - fx, fy, 1.0 - fy)
        if edge < 0.16:
            col *= 0.82
        # Dried crusted blood smears (heavier toward lower end fy -> 1)
        if blood_amt > 0.0 and (rng.random() < blood_amt * (0.28 + 0.55 * fy)):
            bcol = np.array([86.0 + n * 14.0, 24.0 + n * 6.0, 22.0 + n * 6.0])
            alpha_b = min(0.88, blood_amt * (0.45 + 0.5 * fy))
            col = col * (1.0 - alpha_b) + bcol * alpha_b
        return (clamp_c(col[0]), clamp_c(col[1]), clamp_c(col[2]), 255)

    if mat == "bone":
        base = np.array([208.0, 196.0, 174.0])
        mottle = math.sin(fx * 9.0 + fy * 7.0) * 0.5 + 0.5
        col = base - mottle * np.array([32.0, 30.0, 26.0]) + n * 11.0
        edge = min(fx, 1.0 - fx, fy, 1.0 - fy)
        if edge < 0.18:
            col -= np.array([28.0, 26.0, 22.0])
        if face == "bottom":
            col *= 0.82
        if blood_amt > 0.0 and rng.random() < blood_amt * (0.22 + 0.4 * fy):
            bcol = np.array([98.0, 26.0, 24.0]) + n * 8.0
            col = col * 0.42 + bcol * 0.58
        return (clamp_c(col[0]), clamp_c(col[1]), clamp_c(col[2]), 255)

    if mat == "pelt":
        # Dark tangled wolf/beast hide with vertical fur streaks & grizzled highlights
        streak = math.sin(fx * 24.0 + math.sin(fy * 5.0) * 1.4) * 0.5 + 0.5
        base = np.array([56.0, 48.0, 43.0])
        hi = np.array([94.0, 82.0, 72.0])
        col = base * (1.0 - streak) + hi * streak + n * 9.0
        # Darken ragged bottom edge
        if fy > 0.72:
            col *= 0.72
        if blood_amt > 0.0 and rng.random() < blood_amt * 0.25:
            col = col * 0.55 + np.array([72.0, 20.0, 18.0]) * 0.45
        return (clamp_c(col[0]), clamp_c(col[1]), clamp_c(col[2]), 255)

    if mat == "socket":
        edge = min(fx, 1.0 - fx, fy, 1.0 - fy)
        if face == "front":
            col = np.array([15.0, 11.0, 10.0]) + n * 4.0
        elif edge < 0.25:
            col = np.array([38.0, 30.0, 26.0]) + n * 6.0
        else:
            col = np.array([22.0, 16.0, 15.0]) + n * 4.0
        return (clamp_c(col[0]), clamp_c(col[1]), clamp_c(col[2]), 255)

    if mat == "dark_cavity":
        base = np.array([34.0, 24.0, 23.0]) + n * 8.0
        if blood_amt > 0.0 and rng.random() < blood_amt * 0.45:
            base = base * 0.5 + np.array([82.0, 20.0, 20.0]) * 0.5
        return (clamp_c(base[0]), clamp_c(base[1]), clamp_c(base[2]), 255)

    if mat == "horn":
        # Dark gnarled base rising to weathered bone tip
        base = np.array([62.0, 52.0, 44.0])
        tip = np.array([172.0, 156.0, 134.0])
        t = 1.0 - fy
        col = base * (1.0 - t) + tip * t + math.sin(fy * 28.0) * 10.0 + n * 7.0
        return (clamp_c(col[0]), clamp_c(col[1]), clamp_c(col[2]), 255)

    if mat == "claw":
        # Obsidian-bone talons caked in dark dried blood at tips
        base = np.array([66.0, 56.0, 50.0])
        tip = np.array([128.0, 26.0, 22.0])
        t = max(0.0, (fy - 0.15) / 0.85)
        col = base * (1.0 - t * 0.78) + tip * (t * 0.78) + n * 9.0
        if fx < 0.35:
            col += np.array([22.0, 20.0, 16.0])
        return (clamp_c(col[0]), clamp_c(col[1]), clamp_c(col[2]), 255)

    if mat == "fang":
        col = np.array([222.0, 208.0, 182.0]) + n * 10.0
        if fy < 0.35 and blood_amt > 0.3:
            col = col * 0.4 + np.array([112.0, 26.0, 24.0]) * 0.6
        return (clamp_c(col[0]), clamp_c(col[1]), clamp_c(col[2]), 255)

    return (160, 140, 130, 255)


def paint_box_faces(px, eyes_px, b, rng):
    u0, v0 = b["u"], b["v"]
    dx, dy, dz = b["dx"], b["dy"], b["dz"]
    mat = b["mat"]
    blood = b["blood"]

    # Standard Minecraft box UV face rectangles:
    faces = [
        ("top",    u0 + dz,            v0,      dx, dz),
        ("bottom", u0 + dz + dx,       v0,      dx, dz),
        ("right",  u0,                 v0 + dz, dz, dy),
        ("front",  u0 + dz,            v0 + dz, dx, dy),
        ("left",   u0 + dz + dx,       v0 + dz, dz, dy),
        ("back",   u0 + dz + dx + dz,  v0 + dz, dx, dy),
    ]
    for fname, rx, ry, rw, rh in faces:
        for iy in range(rh):
            fy = (iy + 0.5) / max(1, rh)
            for ix in range(rw):
                fx = (ix + 0.5) / max(1, rw)
                px[rx + ix, ry + iy] = shade_pixel(mat, fx, fy, fname, rng, blood)

    # Paint glowing dim yellow-white eye pinpoint inside front face of socket_r / socket_l
    if b.get("eyes") is not None:
        fx0, fy0 = u0 + dz, v0 + dz
        if b["eyes"] == "right":
            # Inner/center-right glowing pupil
            eyes_px[fx0 + max(0, dx - 1), fy0 + max(0, dy - 1)] = (255, 244, 186, 255)
            if dx >= 2:
                eyes_px[fx0 + dx - 2, fy0 + max(0, dy - 1)] = (212, 174, 82, 150)
            if dy >= 2:
                eyes_px[fx0 + max(0, dx - 1), fy0] = (212, 174, 82, 120)
        elif b["eyes"] == "left":
            eyes_px[fx0, fy0 + max(0, dy - 1)] = (255, 244, 186, 255)
            if dx >= 2:
                eyes_px[fx0 + 1, fy0 + max(0, dy - 1)] = (212, 174, 82, 150)
            if dy >= 2:
                eyes_px[fx0, fy0] = (212, 174, 82, 120)


def generate_bleeding_icon():
    img = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Dark outline blood drop
    drop_pts = [(9, 2), (12, 7), (14, 11), (13, 14), (9, 16), (5, 14), (4, 11), (6, 7)]
    d.polygon(drop_pts, fill=(64, 10, 10, 255))
    inner_pts = [(9, 4), (11, 8), (13, 11), (12, 13), (9, 15), (6, 13), (5, 11), (7, 8)]
    d.polygon(inner_pts, fill=(148, 22, 22, 255))
    # Specular highlight
    d.line([(7, 9), (6, 11)], fill=(235, 110, 100, 255), width=1)
    # Secondary small drip
    d.ellipse([13, 12, 15, 15], fill=(120, 16, 16, 255))
    out = os.path.join("src", "main", "resources", "assets", "skinwalker", "textures", "mob_effect", "bleeding.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out)
    print(f"Saved {out}")


def generate_logo():
    img = Image.new("RGBA", (128, 128), (18, 15, 16, 255))
    d = ImageDraw.Draw(img)
    # Dark atmospheric fog gradient
    rng = random.Random(42)
    for y in range(128):
        v = int(14 + 20 * math.sin(y / 128.0 * math.pi))
        d.line([(0, y), (127, y)], fill=(v + 4, v, v + 1, 255))
    # Crooked antlers
    d.line([(44, 48), (22, 16), (14, 10)], fill=(122, 108, 92, 255), width=6)
    d.line([(28, 26), (14, 30)], fill=(110, 96, 82, 255), width=4)
    d.line([(84, 48), (106, 16), (114, 10)], fill=(122, 108, 92, 255), width=6)
    d.line([(100, 26), (114, 30)], fill=(110, 96, 82, 255), width=4)
    # Tattered wolf pelt silhouette behind skull
    d.polygon([(18, 118), (30, 62), (64, 52), (98, 62), (110, 118)], fill=(46, 38, 34, 255))
    # Elongated skull
    d.polygon([(40, 42), (88, 42), (90, 74), (76, 88), (74, 110), (54, 110), (52, 88), (38, 74)], fill=(208, 196, 174, 255))
    d.polygon([(48, 86), (80, 86), (76, 108), (52, 108)], fill=(182, 168, 146, 255))
    # Hollow dark eye sockets
    d.polygon([(46, 56), (60, 58), (58, 72), (46, 70)], fill=(18, 13, 12, 255))
    d.polygon([(82, 56), (68, 58), (70, 72), (82, 70)], fill=(18, 13, 12, 255))
    # Glowing dim yellow-white eyes
    d.ellipse([51, 62, 56, 67], fill=(255, 240, 168, 255))
    d.ellipse([72, 62, 77, 67], fill=(255, 240, 168, 255))
    # Nasal cavity + blood smear
    d.polygon([(60, 80), (68, 80), (64, 90)], fill=(26, 18, 18, 255))
    d.rectangle([54, 96, 74, 100], fill=(78, 16, 16, 255))
    for fx in [56, 61, 66, 71]:
        d.polygon([(fx - 2, 96), (fx + 2, 96), (fx, 105)], fill=(228, 214, 188, 255))
    # Ash speckles
    for _ in range(180):
        px = rng.randint(0, 127)
        py = rng.randint(0, 127)
        if rng.random() < 0.15:
            img.putpixel((px, py), (130, 28, 26, 180))
    out = os.path.join("src", "main", "resources", "skinwalker_logo.png")
    img.save(out)
    print(f"Saved {out}")


def main():
    parts = build_parts_spec()
    pack_uvs(parts)

    tex = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    eyes_tex = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    px = tex.load()
    eyes_px = eyes_tex.load()
    rng = random.Random(19192)

    for p in parts:
        for b in p["boxes"]:
            paint_box_faces(px, eyes_px, b, rng)

    entity_dir = os.path.join("src", "main", "resources", "assets", "skinwalker", "textures", "entity")
    os.makedirs(entity_dir, exist_ok=True)
    main_path = os.path.join(entity_dir, "skinwalker.png")
    eyes_path = os.path.join(entity_dir, "skinwalker_eyes.png")
    tex.save(main_path)
    eyes_tex.save(eyes_path)
    print(f"Saved {main_path} ({TEX_W}x{TEX_H})")
    print(f"Saved {eyes_path} ({TEX_W}x{TEX_H})")

    spec_path = "/tmp/skinwalker_model_spec.json"
    with open(spec_path, "w") as f:
        json.dump(parts, f, indent=2)
    print(f"Saved {spec_path}")

    generate_bleeding_icon()
    generate_logo()


if __name__ == "__main__":
    main()
