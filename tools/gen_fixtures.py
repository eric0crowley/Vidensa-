#!/usr/bin/env python3
"""Generates golden FFmpeg commands from proton_sim.py (the Proton 3.4.1 reference) for Lumi's unit tests."""
import sys, re, itertools
sys.path.insert(0, "/home/user/Proton-RE")
import proton_sim as P

DIMS = [(1920,1080),(1080,1920),(1280,720),(720,1280),(3840,2160),(854,480),(480,854),(1279,719),(640,360),(400,300),(2560,1440),(1440,2560),(720,720),(352,288)]
SIZES = [5000, 15999, 16000, 24999, 25000, 57300, 300000]   # KB
DURS = [0, 1, 15, 74, 600, 3601]
EXTS = ["mp4", "webm", "mpeg", "mov"]
FLAGS = [dict(), dict(copy_meta=True), dict(remove_audio=True), dict(volume=1.5), dict(volume=0.37), dict(odd_retry=True)]

def norm(cmd): return re.sub(r"\s+", " ", cmd.replace('"', "")).strip()

out = []
for (w, h), kb, dur, ext in itertools.product(DIMS, SIZES[::3] + [57300], DURS[::2] + [74], EXTS):
    info = {"w": w, "h": h, "duration": float(dur) + 0.4, "size": kb * 1000, "ext": ext}
    for lbl, z, A, extra in P.resolution_options(w, h):
        B = extra.get("B", False); C = extra.get("C", -1)
        if lbl == "Custom File Size": C = 20 * 8000
        for fi, fl in enumerate(FLAGS):
            if fi and lbl not in ("Original Resolution", "Gmail 25 MB"): continue
            cmd, _ = P.build_command("IN", "OUT", info, z, A, B, C, **fl)
            out.append("\t".join(map(str, [w, h, kb, dur, ext, lbl, fi, norm(cmd)])))
open(sys.argv[1], "w").write("\n".join(out) + "\n")
print(len(out), "fixtures")
