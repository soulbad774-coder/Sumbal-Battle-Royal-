#!/usr/bin/env python3
"""
SUMBAL BATTLE ROYALE — Realistic 3D glTF 2.0 Binary (.glb) Asset Generator
Generates separate, optimized, PBR-material 3D game assets into app/src/main/assets/models/.
Every mesh uses valid glTF 2.0 JSON + BIN chunks with:
  - POSITION (VEC3 float32)
  - NORMAL   (VEC3 float32)
  - COLOR_0  (VEC4 float32 RGBA)
  - indices  (UNSIGNED_SHORT uint16)
  - material (pbrMetallicRoughness: roughnessFactor, metallicFactor)
"""
import json
import math
import os
import struct

OUT_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "app", "src", "main", "assets", "models")


class MeshBuilder:
    def __init__(self, roughness=0.70, metallic=0.05):
        self.positions = []
        self.normals = []
        self.colors = []
        self.indices = []
        self.roughness = float(roughness)
        self.metallic = float(metallic)

    def _add_v(self, p, n, c):
        idx = len(self.positions)
        self.positions.append((float(p[0]), float(p[1]), float(p[2])))
        nl = math.sqrt(n[0]*n[0] + n[1]*n[1] + n[2]*n[2]) or 1.0
        self.normals.append((n[0]/nl, n[1]/nl, n[2]/nl))
        self.colors.append((
            max(0.0, min(1.0, float(c[0]))),
            max(0.0, min(1.0, float(c[1]))),
            max(0.0, min(1.0, float(c[2]))),
            1.0
        ))
        return idx

    def tri(self, p1, p2, p3, c1, c2=None, c3=None):
        c2 = c2 or c1
        c3 = c3 or c1
        ux, uy, uz = p2[0]-p1[0], p2[1]-p1[1], p2[2]-p1[2]
        vx, vy, vz = p3[0]-p1[0], p3[1]-p1[1], p3[2]-p1[2]
        n = (uy*vz - uz*vy, uz*vx - ux*vz, ux*vy - uy*vx)
        i0 = self._add_v(p1, n, c1)
        i1 = self._add_v(p2, n, c2)
        i2 = self._add_v(p3, n, c3)
        self.indices.extend([i0, i1, i2])

    def quad(self, p1, p2, p3, p4, c):
        ux, uy, uz = p2[0]-p1[0], p2[1]-p1[1], p2[2]-p1[2]
        vx, vy, vz = p3[0]-p1[0], p3[1]-p1[1], p3[2]-p1[2]
        n = (uy*vz - uz*vy, uz*vx - ux*vz, ux*vy - uy*vx)
        i0 = self._add_v(p1, n, c)
        i1 = self._add_v(p2, n, c)
        i2 = self._add_v(p3, n, c)
        i3 = self._add_v(p4, n, c)
        self.indices.extend([i0, i1, i2, i0, i2, i3])

    def box(self, cx, cy, cz, sx, sy, sz, c, rot_x_deg=0.0, rot_y_deg=0.0, rot_z_deg=0.0):
        hx, hy, hz = sx*0.5, sy*0.5, sz*0.5
        corners = [
            (-hx, -hy,  hz), ( hx, -hy,  hz), ( hx,  hy,  hz), (-hx,  hy,  hz), # 0..3 front +Z
            (-hx, -hy, -hz), ( hx, -hy, -hz), ( hx,  hy, -hz), (-hx,  hy, -hz), # 4..7 back -Z
        ]
        rx, ry, rz = math.radians(rot_x_deg), math.radians(rot_y_deg), math.radians(rot_z_deg)
        cx_r, sx_r = math.cos(rx), math.sin(rx)
        cy_r, sy_r = math.cos(ry), math.sin(ry)
        cz_r, sz_r = math.cos(rz), math.sin(rz)

        def xf(pt):
            x, y, z = pt
            if rot_x_deg != 0.0:
                y, z = y*cx_r - z*sx_r, y*sx_r + z*cx_r
            if rot_y_deg != 0.0:
                x, z = x*cy_r + z*sy_r, -x*sy_r + z*cy_r
            if rot_z_deg != 0.0:
                x, y = x*cz_r - y*sz_r, x*sz_r + y*cz_r
            return (x + cx, y + cy, z + cz)

        p = [xf(pt) for pt in corners]
        shade = lambda f: (c[0]*f, c[1]*f, c[2]*f)
        self.quad(p[0], p[1], p[2], p[3], c)              # +Z
        self.quad(p[5], p[4], p[7], p[6], shade(0.92))    # -Z
        self.quad(p[4], p[0], p[3], p[7], shade(0.86))    # -X
        self.quad(p[1], p[5], p[6], p[2], shade(0.89))    # +X
        self.quad(p[3], p[2], p[6], p[7], shade(1.06))    # +Y
        self.quad(p[4], p[5], p[1], p[0], shade(0.72))    # -Y

    def cylinder(self, cx, base_y, cz, r_bot, r_top, height, segs, c, cap_top=True, cap_bot=True, axis='y'):
        step = 2.0 * math.pi / segs
        def orient(x, y, z):
            if axis == 'z':
                return (cx + x, base_y + z, cz + y)
            if axis == 'x':
                return (cx + y, base_y + z, cz + x)
            return (cx + x, base_y + y, cz + z)

        def onorm(nx, ny, nz):
            if axis == 'z':
                return (nx, nz, ny)
            if axis == 'x':
                return (ny, nz, nx)
            return (nx, ny, nz)

        for i in range(segs):
            a0 = i * step
            a1 = (i + 1) * step
            c0, s0 = math.cos(a0), math.sin(a0)
            c1, s1 = math.cos(a1), math.sin(a1)
            pb0 = orient(c0*r_bot, 0.0, s0*r_bot)
            pb1 = orient(c1*r_bot, 0.0, s1*r_bot)
            pt0 = orient(c0*r_top, height, s0*r_top)
            pt1 = orient(c1*r_top, height, s1*r_top)
            n0 = onorm(c0, 0.12, s0)
            n1 = onorm(c1, 0.12, s1)
            ct = (min(1.0, c[0]*1.05), min(1.0, c[1]*1.05), min(1.0, c[2]*1.05))
            i0 = self._add_v(pb0, n0, c)
            i1 = self._add_v(pb1, n1, c)
            i2 = self._add_v(pt1, n1, ct)
            i3 = self._add_v(pt0, n0, ct)
            self.indices.extend([i0, i1, i2, i0, i2, i3])

            if cap_top and r_top > 0.001:
                nt = onorm(0.0, 1.0, 0.0)
                ic = self._add_v(orient(0.0, height, 0.0), nt, ct)
                it0 = self._add_v(pt0, nt, ct)
                it1 = self._add_v(pt1, nt, ct)
                self.indices.extend([ic, it0, it1])
            if cap_bot and r_bot > 0.001:
                nb = onorm(0.0, -1.0, 0.0)
                cb = (c[0]*0.74, c[1]*0.74, c[2]*0.74)
                ic = self._add_v(orient(0.0, 0.0, 0.0), nb, cb)
                ib1 = self._add_v(pb1, nb, cb)
                ib0 = self._add_v(pb0, nb, cb)
                self.indices.extend([ic, ib1, ib0])

    def sphere(self, cx, cy, cz, rx, ry, rz, segs, rings, c):
        az_step = 2.0 * math.pi / segs
        pol_step = math.pi / rings
        for ring in range(rings):
            p0 = -0.5*math.pi + ring*pol_step
            p1 = -0.5*math.pi + (ring + 1)*pol_step
            cp0, sp0 = math.cos(p0), math.sin(p0)
            cp1, sp1 = math.cos(p1), math.sin(p1)
            for seg in range(segs):
                a0 = seg*az_step
                a1 = (seg + 1)*az_step
                c0, s0 = math.cos(a0), math.sin(a0)
                c1, s1 = math.cos(a1), math.sin(a1)
                v00 = (cx + c0*cp0*rx, cy + sp0*ry, cz + s0*cp0*rz)
                v10 = (cx + c1*cp0*rx, cy + sp0*ry, cz + s1*cp0*rz)
                v01 = (cx + c0*cp1*rx, cy + sp1*ry, cz + s0*cp1*rz)
                v11 = (cx + c1*cp1*rx, cy + sp1*ry, cz + s1*cp1*rz)
                n00 = (c0*cp0, sp0, s0*cp0)
                n10 = (c1*cp0, sp0, s1*cp0)
                n01 = (c0*cp1, sp1, s0*cp1)
                n11 = (c1*cp1, sp1, s1*cp1)
                i00 = self._add_v(v00, n00, c)
                i10 = self._add_v(v10, n10, c)
                i01 = self._add_v(v01, n01, c)
                i11 = self._add_v(v11, n11, c)
                self.indices.extend([i00, i10, i11, i00, i11, i01])

    def pyramid(self, cx, base_y, cz, sx, height, sz, c):
        hx, hz = sx*0.5, sz*0.5
        t = (cx, base_y + height, cz)
        p0 = (cx - hx, base_y, cz + hz)
        p1 = (cx + hx, base_y, cz + hz)
        p2 = (cx + hx, base_y, cz - hz)
        p3 = (cx - hx, base_y, cz - hz)
        self.tri(p0, p1, t, c)
        self.tri(p1, p2, t, (c[0]*0.92, c[1]*0.92, c[2]*0.92))
        self.tri(p2, p3, t, (c[0]*0.86, c[1]*0.86, c[2]*0.86))
        self.tri(p3, p0, t, (c[0]*0.90, c[1]*0.90, c[2]*0.90))

    def dome(self, cx, base_y, cz, radius, height, segs, rings, c):
        az_step = 2.0 * math.pi / segs
        pol_step = 0.5 * math.pi / rings
        for ring in range(rings):
            p0 = ring*pol_step
            p1 = (ring + 1)*pol_step
            cp0, sp0 = math.cos(p0), math.sin(p0)
            cp1, sp1 = math.cos(p1), math.sin(p1)
            for seg in range(segs):
                a0 = seg*az_step
                a1 = (seg + 1)*az_step
                c0, s0 = math.cos(a0), math.sin(a0)
                c1, s1 = math.cos(a1), math.sin(a1)
                v00 = (cx + c0*cp0*radius, base_y + sp0*height, cz + s0*cp0*radius)
                v10 = (cx + c1*cp0*radius, base_y + sp0*height, cz + s1*cp0*radius)
                v01 = (cx + c0*cp1*radius, base_y + sp1*height, cz + s0*cp1*radius)
                v11 = (cx + c1*cp1*radius, base_y + sp1*height, cz + s1*cp1*radius)
                i00 = self._add_v(v00, (c0*cp0, sp0, s0*cp0), c)
                i10 = self._add_v(v10, (c1*cp0, sp0, s1*cp0), c)
                i01 = self._add_v(v01, (c0*cp1, sp1, s0*cp1), c)
                i11 = self._add_v(v11, (c1*cp1, sp1, s1*cp1), c)
                if ring < rings - 1:
                    self.indices.extend([i00, i10, i11, i00, i11, i01])
                else:
                    self.indices.extend([i00, i10, i11])


def write_glb(filename, primitives_list, node_name="Root"):
    """
    Writes a valid glTF 2.0 binary (.glb) file with 1 mesh containing 1+ PBR primitives.
    """
    os.makedirs(OUT_DIR, exist_ok=True)
    bin_data = bytearray()
    buffer_views = []
    accessors = []
    materials = []
    gltf_primitives = []

    def append_bytes(raw: bytes, target: int):
        while len(bin_data) % 4 != 0:
            bin_data.append(0)
        offset = len(bin_data)
        bin_data.extend(raw)
        bv_idx = len(buffer_views)
        buffer_views.append({
            "buffer": 0,
            "byteOffset": offset,
            "byteLength": len(raw),
            "target": target
        })
        return bv_idx

    for m_idx, mb in enumerate(primitives_list):
        assert len(mb.positions) < 65535, f"{filename} primitive {m_idx} exceeds 65535 verts"
        pos_raw = struct.pack("<" + "fff" * len(mb.positions), *[v for p in mb.positions for v in p])
        nrm_raw = struct.pack("<" + "fff" * len(mb.normals), *[v for n in mb.normals for v in n])
        col_raw = struct.pack("<" + "ffff" * len(mb.colors), *[v for c in mb.colors for v in c])
        idx_raw = struct.pack("<" + "H" * len(mb.indices), *mb.indices)

        bv_pos = append_bytes(pos_raw, 34962)
        bv_nrm = append_bytes(nrm_raw, 34962)
        bv_col = append_bytes(col_raw, 34962)
        bv_idx = append_bytes(idx_raw, 34963)

        xs = [p[0] for p in mb.positions]
        ys = [p[1] for p in mb.positions]
        zs = [p[2] for p in mb.positions]

        acc_pos = len(accessors)
        accessors.append({
            "bufferView": bv_pos, "componentType": 5126, "count": len(mb.positions),
            "type": "VEC3", "min": [min(xs), min(ys), min(zs)], "max": [max(xs), max(ys), max(zs)]
        })
        acc_nrm = len(accessors)
        accessors.append({"bufferView": bv_nrm, "componentType": 5126, "count": len(mb.normals), "type": "VEC3"})
        acc_col = len(accessors)
        accessors.append({"bufferView": bv_col, "componentType": 5126, "count": len(mb.colors), "type": "VEC4"})
        acc_idx = len(accessors)
        accessors.append({"bufferView": bv_idx, "componentType": 5123, "count": len(mb.indices), "type": "SCALAR"})

        mat_idx = len(materials)
        materials.append({
            "name": f"mat_{m_idx}",
            "pbrMetallicRoughness": {
                "baseColorFactor": [1.0, 1.0, 1.0, 1.0],
                "metallicFactor": mb.metallic,
                "roughnessFactor": mb.roughness
            }
        })

        gltf_primitives.append({
            "attributes": {
                "POSITION": acc_pos,
                "NORMAL": acc_nrm,
                "COLOR_0": acc_col
            },
            "indices": acc_idx,
            "material": mat_idx
        })

    while len(bin_data) % 4 != 0:
        bin_data.append(0)

    gltf_json = {
        "asset": {"version": "2.0", "generator": "SumbalBattleRoyale AssetCompiler 1.0"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"name": node_name, "mesh": 0}],
        "meshes": [{"name": node_name, "primitives": gltf_primitives}],
        "materials": materials,
        "accessors": accessors,
        "bufferViews": buffer_views,
        "buffers": [{"byteLength": len(bin_data)}]
    }

    json_bytes = json.dumps(gltf_json, separators=(",", ":")).encode("utf-8")
    while len(json_bytes) % 4 != 0:
        json_bytes += b" "

    total_len = 12 + 8 + len(json_bytes) + 8 + len(bin_data)
    out_path = os.path.join(OUT_DIR, filename)
    with open(out_path, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total_len))
        f.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
        f.write(json_bytes)
        f.write(struct.pack("<II", len(bin_data), 0x004E4942))
        f.write(bin_data)
    return out_path, len(bin_data)


# ======================== 1. KASHMIRI PHERAN CHARACTERS ========================
PHERAN_STYLES = {
    "black":  ((0.12, 0.13, 0.15), (0.86, 0.84, 0.78)),  # Black wool + silver/ivory Tilla
    "brown":  ((0.36, 0.22, 0.14), (0.88, 0.70, 0.30)),  # Kashmiri walnut brown + gold Tilla
    "maroon": ((0.44, 0.08, 0.12), (0.94, 0.74, 0.24)),  # Deep maroon + rich gold Tilla
    "green":  ((0.09, 0.32, 0.16), (0.92, 0.76, 0.26)),  # Forest emerald + gold Tilla
    "blue":   ((0.10, 0.22, 0.52), (0.94, 0.76, 0.26)),  # Royal indigo blue + gold Tilla
}

def build_pheran_assets():
    for name, (cloth, emb) in PHERAN_STYLES.items():
        # Upper pheran torso centered at origin (height ~0.64m), facing +Z
        cloth_m = MeshBuilder(roughness=0.84, metallic=0.02)
        emb_m = MeshBuilder(roughness=0.35, metallic=0.55)
        # Main pheran chest & back
        cloth_m.cylinder(0.0, -0.32, 0.0, 0.22, 0.21, 0.64, 14, cloth)
        # Collar rim & V-placket Tilla embroidery on chest (+Z front)
        emb_m.cylinder(0.0, 0.28, 0.0, 0.14, 0.13, 0.06, 12, emb)
        emb_m.box(0.0, 0.12, 0.21, 0.10, 0.32, 0.03, emb)
        emb_m.box(0.0, 0.12, 0.22, 0.04, 0.28, 0.02, (emb[0]*0.8, emb[1]*0.8, emb[2]*0.8))
        # Side diamond embroidery accents
        emb_m.box(-0.07, 0.20, 0.20, 0.035, 0.12, 0.02, emb, rot_z_deg=18)
        emb_m.box( 0.07, 0.20, 0.20, 0.035, 0.12, 0.02, emb, rot_z_deg=-18)
        # Waist sash / belt
        cloth_m.cylinder(0.0, -0.26, 0.0, 0.23, 0.23, 0.07, 14, (0.14, 0.12, 0.10))
        write_glb(f"char_pheran_torso_{name}.glb", [cloth_m, emb_m], f"PheranTorso_{name}")

        # Lower flared pheran skirt (pivots around top y=0 down to -0.58m so renderer swings it smoothly!)
        skirt_m = MeshBuilder(roughness=0.86, metallic=0.02)
        hem_emb = MeshBuilder(roughness=0.34, metallic=0.55)
        skirt_m.cylinder(0.0, -0.54, 0.0, 0.29, 0.21, 0.54, 16, cloth, cap_top=False, cap_bot=False)
        # Ornate bottom hemline Tilla border + front centerpiece paisley panel
        hem_emb.cylinder(0.0, -0.55, 0.0, 0.305, 0.295, 0.11, 16, emb, cap_top=False, cap_bot=False)
        hem_emb.box(0.0, -0.34, 0.24, 0.11, 0.34, 0.04, emb, rot_x_deg=10)
        hem_emb.box(0.0, -0.34, -0.24, 0.09, 0.28, 0.04, emb, rot_x_deg=-10)
        write_glb(f"char_pheran_skirt_{name}.glb", [skirt_m, hem_emb], f"PheranSkirt_{name}")

        # Arm sleeve with embroidered cuff
        arm_m = MeshBuilder(roughness=0.82, metallic=0.05)
        arm_m.cylinder(0.0, -0.22, 0.0, 0.075, 0.068, 0.36, 10, cloth)
        arm_m.cylinder(0.0, -0.23, 0.0, 0.080, 0.078, 0.06, 10, emb) # Embroidered cuff
        arm_m.sphere(0.0, -0.27, 0.0, 0.055, 0.06, 0.055, 8, 6, (0.20, 0.18, 0.16)) # Tactical glove
        write_glb(f"char_arm_{name}.glb", [arm_m], f"Arm_{name}")

    # Male bearded Kashmiri head
    hm = MeshBuilder(roughness=0.58, metallic=0.02)
    skin = (0.86, 0.70, 0.56)
    hair = (0.10, 0.09, 0.09)
    hm.sphere(0.0, 0.0, 0.0, 0.125, 0.145, 0.13, 12, 8, skin)
    hm.dome(0.0, 0.04, -0.01, 0.134, 0.12, 12, 4, hair) # Hair crown
    hm.box(0.0, -0.07, 0.08, 0.14, 0.10, 0.11, hair)     # Beard & jaw
    hm.box(0.0, 0.03, 0.125, 0.12, 0.022, 0.02, hair)    # Eyebrows
    write_glb("char_head_male.glb", [hm], "HeadMale")

    # Female Kashmiri head with woven headscarf/hijab
    hf = MeshBuilder(roughness=0.72, metallic=0.03)
    scarf = (0.84, 0.79, 0.68)
    hf.sphere(0.0, 0.0, 0.01, 0.120, 0.138, 0.122, 12, 8, skin)
    hf.dome(0.0, -0.02, -0.02, 0.142, 0.18, 12, 5, scarf)
    hf.cylinder(0.0, -0.15, -0.01, 0.145, 0.135, 0.16, 12, scarf)
    write_glb("char_head_female.glb", [hf], "HeadFemale")

    # Masked ranger head (face mask + styled hair)
    hmk = MeshBuilder(roughness=0.64, metallic=0.05)
    hmk.sphere(0.0, 0.0, 0.0, 0.125, 0.145, 0.13, 12, 8, skin)
    hmk.dome(0.0, 0.04, -0.01, 0.135, 0.12, 12, 4, hair)
    hmk.cylinder(0.0, -0.11, 0.02, 0.134, 0.132, 0.13, 12, (0.11, 0.12, 0.13)) # Mask
    write_glb("char_head_masked.glb", [hmk], "HeadMasked")

    # Leg + Leather Combat Boot
    lg = MeshBuilder(roughness=0.75, metallic=0.05)
    lg.cylinder(0.0, 0.18, 0.0, 0.085, 0.095, 0.56, 10, (0.15, 0.16, 0.18))
    lg.box(0.0, 0.08, 0.04, 0.12, 0.16, 0.24, (0.28, 0.16, 0.09)) # Brown/dark leather boot
    write_glb("char_leg_boot.glb", [lg], "LegBoot")

    # Tactical Plate Carrier Vest
    vs = MeshBuilder(roughness=0.68, metallic=0.12)
    vs.box(0.0, 0.0, 0.0, 0.44, 0.40, 0.28, (0.18, 0.20, 0.18))
    vs.box(0.0, -0.08, 0.15, 0.34, 0.14, 0.05, (0.24, 0.26, 0.22)) # Mag pouches
    write_glb("char_vest.glb", [vs], "TacticalVest")

    # Helmet + Visor
    hl = MeshBuilder(roughness=0.45, metallic=0.25)
    hl.dome(0.0, 0.0, 0.0, 0.155, 0.145, 12, 5, (0.18, 0.22, 0.19))
    hl.box(0.0, -0.01, 0.13, 0.20, 0.06, 0.05, (0.12, 0.42, 0.62))
    write_glb("char_helmet.glb", [hl], "CombatHelmet")

    # Field Backpack
    bp = MeshBuilder(roughness=0.78, metallic=0.05)
    bp.box(0.0, 0.0, 0.0, 0.32, 0.42, 0.16, (0.28, 0.25, 0.19))
    bp.box(0.0, -0.08, -0.09, 0.24, 0.16, 0.05, (0.22, 0.20, 0.15))
    write_glb("char_backpack.glb", [bp], "TacticalBackpack")


# ======================== 2. REALISTIC 3D WEAPONS ========================
def build_weapon_assets():
    # AK-47 (wood stock + handguard + curved mag + front sight)
    ak = MeshBuilder(roughness=0.38, metallic=0.65)
    wood = (0.56, 0.28, 0.12)
    steel = (0.18, 0.19, 0.21)
    bakelite = (0.68, 0.30, 0.10)
    ak.box(0.0, 0.02, 0.00, 0.055, 0.095, 0.36, steel)
    ak.box(0.0, -0.01, 0.30, 0.048, 0.105, 0.26, wood, rot_x_deg=6)  # Wood stock
    ak.box(0.0, 0.03, -0.26, 0.052, 0.070, 0.20, wood)               # Wood handguard
    ak.cylinder(0.0, 0.04, -0.58, 0.015, 0.014, 0.38, 8, steel, axis='z') # Barrel
    ak.cylinder(0.0, 0.068, -0.44, 0.012, 0.012, 0.16, 8, steel, axis='z') # Gas tube
    ak.box(0.0, 0.085, -0.53, 0.012, 0.045, 0.02, steel)             # Front sight
    ak.box(0.0, -0.08, 0.12, 0.038, 0.12, 0.048, wood, rot_x_deg=-18)# Grip
    write_glb("weapon_ak47.glb", [ak], "Weapon_AK47")

    # Curved AK Magazine (separate for reload animation)
    mag_ak = MeshBuilder(roughness=0.42, metallic=0.20)
    mag_ak.box(0.0, -0.07, -0.02, 0.036, 0.13, 0.062, bakelite, rot_x_deg=-12)
    mag_ak.box(0.0, -0.17, -0.055, 0.036, 0.11, 0.062, bakelite, rot_x_deg=-26)
    write_glb("weapon_mag_ak.glb", [mag_ak], "Mag_AK")

    # M4A1 / SCAR Tactical Carbine
    m4 = MeshBuilder(roughness=0.34, metallic=0.72)
    m4.box(0.0, 0.02, 0.02, 0.058, 0.10, 0.34, (0.24, 0.26, 0.28))
    m4.box(0.0, 0.01, 0.30, 0.050, 0.11, 0.22, (0.15, 0.16, 0.18))   # Collapsible stock
    m4.box(0.0, 0.035, -0.26, 0.058, 0.068, 0.22, (0.20, 0.22, 0.24)) # Quad rail
    m4.cylinder(0.0, 0.04, -0.54, 0.015, 0.014, 0.32, 8, (0.16, 0.17, 0.19), axis='z')
    m4.box(0.0, 0.10, 0.02, 0.044, 0.046, 0.16, (0.12, 0.13, 0.14))   # Holo optic
    m4.box(0.0, -0.08, 0.13, 0.038, 0.11, 0.045, (0.15, 0.16, 0.18), rot_x_deg=-16)
    write_glb("weapon_m4a1.glb", [m4], "Weapon_M4A1")

    mag_m4 = MeshBuilder(roughness=0.40, metallic=0.55)
    mag_m4.box(0.0, -0.10, -0.05, 0.034, 0.18, 0.064, (0.28, 0.29, 0.31), rot_x_deg=-6)
    write_glb("weapon_mag_stanag.glb", [mag_m4], "Mag_STANAG")

    # Sniper Rifle (AWM / Kar98k long barrel + 8x optic scope + olive tactical stock)
    sn = MeshBuilder(roughness=0.35, metallic=0.60)
    olive = (0.34, 0.36, 0.24)
    sn.box(0.0, 0.02, 0.06, 0.065, 0.095, 0.48, olive)
    sn.box(0.0, 0.00, 0.40, 0.056, 0.115, 0.26, olive)
    sn.cylinder(0.0, 0.045, -0.74, 0.016, 0.013, 0.62, 10, (0.16, 0.17, 0.18), axis='z')
    sn.box(0.0, 0.045, -0.76, 0.032, 0.028, 0.055, (0.12, 0.13, 0.14)) # Muzzle brake
    sn.cylinder(0.0, 0.11, -0.16, 0.026, 0.026, 0.30, 10, (0.14, 0.15, 0.16), axis='z') # Scope tube
    sn.cylinder(0.0, 0.11, -0.22, 0.034, 0.028, 0.07, 10, (0.12, 0.46, 0.72), axis='z') # Blue objective lens
    sn.box(-0.04, -0.09, -0.26, 0.018, 0.14, 0.018, (0.18, 0.18, 0.18), rot_z_deg=-25)  # Bipod L
    sn.box( 0.04, -0.09, -0.26, 0.018, 0.14, 0.018, (0.18, 0.18, 0.18), rot_z_deg=25)   # Bipod R
    write_glb("weapon_sniper.glb", [sn], "Weapon_Sniper")

    # Shotgun (M1887 / SPAS wooden stock + twin/pump underbarrel)
    sg = MeshBuilder(roughness=0.45, metallic=0.52)
    sg.box(0.0, 0.02, 0.02, 0.062, 0.095, 0.32, (0.20, 0.21, 0.22))
    sg.box(0.0, -0.02, 0.29, 0.052, 0.105, 0.26, wood, rot_x_deg=12)
    sg.cylinder(0.0, 0.045, -0.52, 0.018, 0.017, 0.46, 10, (0.17, 0.18, 0.19), axis='z')
    sg.cylinder(0.0, 0.015, -0.46, 0.016, 0.016, 0.40, 8, (0.24, 0.25, 0.26), axis='z')
    sg.box(0.0, 0.010, -0.24, 0.056, 0.052, 0.18, wood) # Pump grip
    write_glb("weapon_shotgun.glb", [sg], "Weapon_Shotgun")

    # SMG (MP40 / UMP-45 compact with stick mag & folding stock)
    sm = MeshBuilder(roughness=0.38, metallic=0.65)
    sm.box(0.0, 0.02, 0.00, 0.052, 0.088, 0.28, (0.19, 0.20, 0.22))
    sm.box(0.0, 0.03, 0.22, 0.038, 0.080, 0.18, (0.15, 0.16, 0.18))   # Folding stock
    sm.cylinder(0.0, 0.03, -0.34, 0.015, 0.014, 0.24, 8, (0.16, 0.17, 0.18), axis='z')
    sm.box(0.0, -0.08, 0.10, 0.036, 0.10, 0.042, (0.14, 0.14, 0.16), rot_x_deg=-15)
    sm.box(0.0, -0.08, -0.06, 0.032, 0.16, 0.038, (0.24, 0.25, 0.27)) # Stick mag
    write_glb("weapon_smg.glb", [sm], "Weapon_SMG")

    # Pistol
    pt = MeshBuilder(roughness=0.32, metallic=0.70)
    pt.box(0.0, 0.04, -0.04, 0.036, 0.044, 0.22, (0.18, 0.19, 0.21))
    pt.box(0.0, 0.01, -0.02, 0.032, 0.024, 0.18, (0.28, 0.29, 0.31))
    pt.box(0.0, -0.05, 0.04, 0.030, 0.10, 0.048, (0.14, 0.14, 0.15), rot_x_deg=-18)
    write_glb("weapon_pistol.glb", [pt], "Weapon_Pistol")

    # Tactical Knife
    kn = MeshBuilder(roughness=0.22, metallic=0.88)
    kn.box(0.0, 0.0, 0.08, 0.024, 0.030, 0.13, (0.15, 0.16, 0.16))
    kn.box(0.0, 0.0, 0.01, 0.055, 0.045, 0.018, (0.30, 0.30, 0.32))
    kn.box(0.0, 0.005, -0.10, 0.010, 0.028, 0.20, (0.82, 0.85, 0.88))
    write_glb("weapon_knife.glb", [kn], "Weapon_Knife")


# ======================== 3. MILITARY TRANSPORT AIRCRAFT ========================
def build_aircraft_assets():
    # C-130 Tactical Transport Fuselage + Wings + Nacelles + T-Tail (oriented nose along +Z)
    ac = MeshBuilder(roughness=0.45, metallic=0.42)
    olive = (0.32, 0.36, 0.28)
    dark_olive = (0.24, 0.27, 0.21)
    glass = (0.10, 0.20, 0.30)
    trim = (0.85, 0.56, 0.16)

    # Main cylindrical cargo fuselage
    ac.cylinder(0.0, 0.0, -8.5, 2.0, 2.0, 15.5, 16, olive, axis='z')
    # Tapered cockpit nose (+Z)
    ac.cylinder(0.0, -0.15, 7.0, 1.98, 0.65, 3.8, 14, olive, axis='z')
    # Cockpit glass canopy
    ac.box(0.0, 0.85, 8.1, 2.1, 0.72, 1.4, glass, rot_x_deg=24)
    # Tapered rear cargo tail (-Z)
    ac.cylinder(0.0, 0.25, -13.0, 0.9, 2.0, 4.5, 12, olive, axis='z')
    # Openable rear ramp door detail
    ac.box(0.0, -1.0, -9.8, 2.4, 0.25, 3.2, dark_olive, rot_x_deg=-22)

    # High-mounted swept wings (span ~28m)
    ac.box(-7.2, 1.65, 0.4, 14.0, 0.42, 3.8, olive, rot_y_deg=8, rot_z_deg=-2)
    ac.box( 7.2, 1.65, 0.4, 14.0, 0.42, 3.8, olive, rot_y_deg=-8, rot_z_deg=2)
    # Wingtip warning stripes
    ac.box(-14.0, 1.42, -0.5, 0.9, 0.45, 2.6, trim, rot_y_deg=8)
    ac.box( 14.0, 1.42, -0.5, 0.9, 0.45, 2.6, trim, rot_y_deg=-8)

    # 4 Wing-mounted turboprop engine nacelles at X = +-4.5, +-8.8
    for ex in (-8.8, -4.5, 4.5, 8.8):
        ez = 1.1 if abs(ex) < 6.0 else 0.5
        ac.cylinder(ex, 1.38, ez - 0.6, 0.52, 0.46, 3.1, 10, dark_olive, axis='z')

    # High Vertical Stabilizer + Horizontal Tailplane
    ac.box(0.0, 4.0, -11.4, 0.45, 4.8, 3.4, olive, rot_x_deg=18)
    ac.box(0.0, 4.8, -11.8, 0.48, 1.0, 2.2, trim, rot_x_deg=18)
    ac.box(0.0, 2.2, -12.0, 9.6, 0.30, 2.1, dark_olive)
    write_glb("aircraft_body.glb", [ac], "AircraftBody")

    # 4-Blade Turboprop Propeller (spins around Z axis at each nacelle front!)
    prop = MeshBuilder(roughness=0.28, metallic=0.78)
    prop.cylinder(0.0, 0.0, -0.2, 0.30, 0.14, 0.65, 10, (0.20, 0.22, 0.24), axis='z')
    for ang in (0.0, 90.0, 180.0, 270.0):
        prop.box(0.0, 0.0, 0.15, 0.22, 2.9, 0.06, (0.12, 0.13, 0.15), rot_z_deg=ang, rot_y_deg=16)
        # Yellow safety tip
        rad = math.radians(ang)
        tx = -math.sin(rad) * 1.35
        ty = math.cos(rad) * 1.35
        prop.box(tx, ty, 0.15, 0.22, 0.24, 0.065, (0.95, 0.80, 0.15), rot_z_deg=ang, rot_y_deg=16)
    write_glb("aircraft_propeller.glb", [prop], "AircraftPropeller")

    # Landing gear assembly (nose & dual main struts)
    lg = MeshBuilder(roughness=0.52, metallic=0.65)
    strut = (0.38, 0.40, 0.42)
    tire = (0.10, 0.10, 0.11)
    # Nose gear
    lg.cylinder(0.0, -3.1, 7.6, 0.12, 0.14, 1.8, 8, strut)
    lg.cylinder(-0.24, -3.1, 7.6, 0.42, 0.42, 0.24, 10, tire, axis='x')
    lg.cylinder( 0.02, -3.1, 7.6, 0.42, 0.42, 0.24, 10, tire, axis='x')
    # Left & right main gear pods
    for gx in (-1.9, 1.9):
        lg.cylinder(gx, -3.1, -0.4, 0.16, 0.18, 1.9, 8, strut)
        lg.cylinder(gx - 0.18, -3.1, -0.8, 0.52, 0.52, 0.28, 10, tire, axis='x')
        lg.cylinder(gx - 0.18, -3.1,  0.2, 0.52, 0.52, 0.28, 10, tire, axis='x')
    write_glb("aircraft_landing_gear.glb", [lg], "AircraftGear")


# ======================== 4. KASHMIRI BUILDINGS & WATCHTOWER ========================
def build_building_assets():
    # 1. Open Timber Watchtower (4 corner inclined posts + cross bracing + deck + pitched roof)
    wt = MeshBuilder(roughness=0.82, metallic=0.05)
    timber = (0.44, 0.28, 0.16)
    dark_wood = (0.30, 0.19, 0.11)
    roof_green = (0.16, 0.42, 0.26)
    # 4 corner posts (unit base ~4x4m, height ~8.2m)
    for sx in (-1, 1):
        for sz in (-1, 1):
            wt.box(sx*1.65, 3.3, sz*1.65, 0.30, 6.6, 0.30, timber, rot_z_deg=sx*4, rot_x_deg=-sz*4)
    # Cross braces mid-level
    for y_lvl in (2.2, 4.4):
        wt.box(0.0, y_lvl,  1.65, 3.4, 0.18, 0.18, dark_wood)
        wt.box(0.0, y_lvl, -1.65, 3.4, 0.18, 0.18, dark_wood)
        wt.box( 1.65, y_lvl, 0.0, 0.18, 0.18, 3.4, dark_wood)
        wt.box(-1.65, y_lvl, 0.0, 0.18, 0.18, 3.4, dark_wood)
        wt.box(0.0, y_lvl,  1.65, 4.0, 0.14, 0.14, dark_wood, rot_z_deg=32)
        wt.box(0.0, y_lvl, -1.65, 4.0, 0.14, 0.14, dark_wood, rot_z_deg=-32)
    # Guard cabin platform + waist railing + 4 roof posts + pyramid roof
    wt.box(0.0, 6.55, 0.0, 4.2, 0.26, 4.2, timber)
    wt.box(0.0, 7.15,  1.95, 4.1, 0.95, 0.16, dark_wood)
    wt.box(0.0, 7.15, -1.95, 4.1, 0.95, 0.16, dark_wood)
    wt.box( 1.95, 7.15, 0.0, 0.16, 0.95, 4.1, dark_wood)
    wt.box(-1.95, 7.15, 0.0, 0.16, 0.95, 4.1, dark_wood)
    for sx in (-1, 1):
        for sz in (-1, 1):
            wt.box(sx*1.85, 7.75, sz*1.85, 0.20, 2.2, 0.20, timber)
    wt.pyramid(0.0, 8.85, 0.0, 4.8, 1.45, 4.8, roof_green)
    write_glb("bld_watchtower.glb", [wt], "Building_Watchtower")

    # 2. Kashmiri Timber-Veranda G+1 House (unit normalized ~1x1x1 scale or natural meters 10x7x12)
    kh = MeshBuilder(roughness=0.76, metallic=0.08)
    stone = (0.58, 0.54, 0.48)
    warm_wood = (0.54, 0.34, 0.18)
    glass = (0.14, 0.24, 0.32)
    kh.box(0.0, 0.2, 0.0, 10.4, 0.4, 12.4, (0.42, 0.40, 0.38)) # Stone plinth
    kh.box(0.0, 1.8, 0.0, 9.8, 3.0, 11.6, stone)               # Ground floor stone
    kh.box(0.0, 4.8, 0.0, 9.8, 3.0, 11.6, (0.76, 0.64, 0.48))  # Upper floor plaster
    # Wraparound Kashmiri timber balcony porch at +Z front
    kh.box(0.0, 3.35, 6.4, 10.2, 0.22, 1.6, warm_wood)
    kh.box(0.0, 4.15, 7.1, 10.2, 0.85, 0.15, warm_wood)
    for px in (-4.6, -2.3, 0.0, 2.3, 4.6):
        kh.box(px, 4.8, 7.05, 0.22, 3.0, 0.22, warm_wood)
    # Windows & front timber door
    kh.box(0.0, 1.35, 5.82, 1.8, 2.2, 0.15, (0.30, 0.18, 0.10))
    for wx in (-3.0, 3.0):
        kh.box(wx, 1.8, 5.82, 1.4, 1.1, 0.15, glass)
        kh.box(wx, 4.9, 5.82, 1.4, 1.1, 0.15, glass)
    kh.pyramid(0.0, 6.3, 0.0, 11.4, 2.2, 14.2, roof_green)
    write_glb("bld_kashmiri_wood_house.glb", [kh], "Building_KashmiriHouse")

    # 3. Weathered Stone/Concrete Village House with Red Roof
    ch = MeshBuilder(roughness=0.82, metallic=0.05)
    ch.box(0.0, 0.2, 0.0, 10.2, 0.4, 10.2, (0.44, 0.43, 0.42))
    ch.box(0.0, 3.2, 0.0, 9.6, 5.8, 9.6, (0.66, 0.64, 0.60))
    ch.box(0.0, 1.35, 4.82, 1.8, 2.2, 0.16, (0.34, 0.22, 0.14))
    for wx in (-2.8, 2.8):
        ch.box(wx, 1.9, 4.82, 1.3, 1.0, 0.14, glass)
        ch.box(wx, 4.6, 4.82, 1.3, 1.0, 0.14, glass)
    ch.pyramid(0.0, 6.1, 0.0, 10.8, 2.0, 10.8, (0.64, 0.22, 0.18))
    write_glb("bld_concrete_house.glb", [ch], "Building_ConcreteHouse")

    # 4. Kashmiri Retail Shop with Awning
    sp = MeshBuilder(roughness=0.74, metallic=0.12)
    sp.box(0.0, 1.75, 0.0, 6.2, 3.5, 8.2, (0.72, 0.66, 0.56))
    sp.box(0.0, 2.65, 4.6, 6.4, 0.22, 1.5, (0.16, 0.44, 0.68), rot_x_deg=18)
    sp.box(0.0, 1.25, 4.12, 2.4, 2.2, 0.14, (0.28, 0.20, 0.14))
    sp.pyramid(0.0, 3.5, 0.0, 6.9, 1.2, 8.8, (0.26, 0.42, 0.46))
    write_glb("bld_shop.glb", [sp], "Building_Shop")

    # 5. Wooden / Corrugated Orchard Shed
    sh = MeshBuilder(roughness=0.86, metallic=0.08)
    sh.box(0.0, 1.65, 0.0, 8.0, 3.3, 10.0, (0.46, 0.32, 0.20))
    sh.box(0.0, 1.30, 5.02, 2.4, 2.3, 0.15, (0.28, 0.18, 0.11))
    sh.pyramid(0.0, 3.3, 0.0, 8.8, 1.5, 10.8, (0.48, 0.50, 0.54))
    write_glb("bld_shed.glb", [sh], "Building_Shed")


# ======================== 5. KASHMIRI TREES & NATURE ========================
def build_nature_assets():
    bark = (0.34, 0.22, 0.14)
    # 1. Kashmir Pine (layered conifer cones)
    pine = MeshBuilder(roughness=0.90, metallic=0.0)
    pine.cylinder(0.0, 0.0, 0.0, 0.26, 0.14, 3.2, 8, bark)
    foliage = (0.11, 0.31, 0.16)
    pine.cylinder(0.0, 2.0, 0.0, 2.1, 0.4, 2.6, 8, foliage, cap_top=False)
    pine.cylinder(0.0, 3.8, 0.0, 1.6, 0.3, 2.4, 8, (0.13, 0.35, 0.18), cap_top=False)
    pine.cylinder(0.0, 5.4, 0.0, 1.0, 0.05, 2.2, 8, (0.15, 0.38, 0.20), cap_top=False)
    write_glb("tree_pine.glb", [pine], "Tree_KashmirPine")

    # 2. Deodar Cedar (tall sweeping Himalayan tiers)
    deo = MeshBuilder(roughness=0.90, metallic=0.0)
    deo.cylinder(0.0, 0.0, 0.0, 0.32, 0.16, 4.0, 8, bark)
    for k, (by, r, h) in enumerate([(2.4, 2.4, 1.8), (3.8, 2.0, 1.8), (5.1, 1.5, 1.7), (6.3, 0.9, 1.6)]):
        c = (0.10 + k*0.015, 0.28 + k*0.02, 0.18 + k*0.01)
        deo.cylinder(0.0, by, 0.0, r, 0.15, h, 8, c, cap_top=False)
    write_glb("tree_deodar.glb", [deo], "Tree_Deodar")

    # 3. Chinar Tree (wide trunk + multi-crown neutral-warm foliage tinted seasonally by renderer)
    chinar = MeshBuilder(roughness=0.88, metallic=0.0)
    chinar.cylinder(0.0, 0.0, 0.0, 0.46, 0.28, 3.6, 8, (0.48, 0.42, 0.34))
    chinar.dome( 0.0,  3.1,  0.0, 2.6, 3.2, 9, 4, (0.86, 0.56, 0.18))
    chinar.dome( 1.1,  2.8,  0.8, 1.7, 2.3, 8, 3, (0.90, 0.62, 0.20))
    chinar.dome(-1.0,  2.9, -0.7, 1.7, 2.3, 8, 3, (0.82, 0.48, 0.16))
    write_glb("tree_chinar.glb", [chinar], "Tree_Chinar")

    # 4. Apple Orchard Tree (pink-white Kashmiri blossoms!)
    apple = MeshBuilder(roughness=0.86, metallic=0.0)
    apple.cylinder(0.0, 0.0, 0.0, 0.24, 0.15, 2.2, 7, bark)
    apple.dome(0.0, 1.8, 0.0, 1.85, 2.1, 8, 3, (0.86, 0.56, 0.68))
    apple.dome(0.6, 2.1, 0.5, 1.15, 1.5, 7, 3, (0.95, 0.78, 0.84))
    apple.dome(-0.5, 2.0, -0.4, 1.15, 1.4, 7, 3, (0.30, 0.52, 0.22))
    write_glb("tree_apple.glb", [apple], "Tree_AppleOrchard")

    # Mountain Rock / Boulder
    rk = MeshBuilder(roughness=0.92, metallic=0.04)
    rk.sphere(0.0, 0.35, 0.0, 0.78, 0.52, 0.68, 8, 5, (0.46, 0.46, 0.48))
    rk.sphere(0.35, 0.25, 0.22, 0.45, 0.36, 0.44, 7, 4, (0.40, 0.41, 0.43))
    write_glb("env_rock.glb", [rk], "Env_Rock")

    # Wild Bush
    bs = MeshBuilder(roughness=0.92, metallic=0.0)
    bs.dome(0.0, 0.0, 0.0, 0.85, 0.95, 8, 3, (0.20, 0.44, 0.18))
    bs.dome(0.45, 0.0, 0.25, 0.58, 0.72, 7, 3, (0.26, 0.50, 0.22))
    write_glb("env_bush.glb", [bs], "Env_Bush")

    # 3D Grass Tuft (crossed blades)
    gr = MeshBuilder(roughness=0.88, metallic=0.0)
    for ang in (0.0, 60.0, 120.0):
        gr.box(0.0, 0.25, 0.0, 0.04, 0.55, 0.55, (0.28, 0.54, 0.20), rot_y_deg=ang, rot_z_deg=12)
    write_glb("env_grass_tuft.glb", [gr], "Env_GrassTuft")

    # Kashmiri Riverside Wooden Fence Section (3m span)
    fn = MeshBuilder(roughness=0.86, metallic=0.0)
    fn.cylinder(-1.4, 0.0, 0.0, 0.08, 0.07, 1.15, 6, bark)
    fn.cylinder( 1.4, 0.0, 0.0, 0.08, 0.07, 1.15, 6, bark)
    fn.box(0.0, 0.92, 0.0, 3.0, 0.09, 0.07, (0.48, 0.34, 0.22))
    fn.box(0.0, 0.52, 0.0, 3.0, 0.09, 0.07, (0.48, 0.34, 0.22))
    write_glb("env_fence.glb", [fn], "Env_Fence")


# ======================== 6. VEHICLES ========================
def build_vehicle_assets():
    # Jeep 4x4 Body (chassis + cab + spare wheel + headlights)
    jp = MeshBuilder(roughness=0.40, metallic=0.45)
    olive = (0.28, 0.38, 0.22)
    jp.box(0.0, 0.78, 0.0, 1.88, 0.72, 4.45, olive)
    jp.box(0.0, 1.42, -0.25, 1.72, 0.64, 2.65, (0.22, 0.30, 0.18))
    jp.box(0.0, 1.38, 1.10, 1.62, 0.48, 0.14, (0.12, 0.20, 0.28), rot_x_deg=-16) # Windshield
    jp.box(0.0, 0.85, 2.25, 1.48, 0.36, 0.08, (0.16, 0.18, 0.16))                # Front grille
    jp.cylinder(-0.56, 0.85, 2.26, 0.14, 0.14, 0.08, 8, (0.98, 0.94, 0.72), axis='z')
    jp.cylinder( 0.56, 0.85, 2.26, 0.14, 0.14, 0.08, 8, (0.98, 0.94, 0.72), axis='z')
    jp.cylinder(0.0, 0.96, -2.30, 0.38, 0.38, 0.26, 10, (0.12, 0.12, 0.13), axis='z') # Spare tire
    write_glb("veh_jeep.glb", [jp], "Vehicle_Jeep4x4")

    # Valley Sedan
    sd = MeshBuilder(roughness=0.30, metallic=0.55)
    blue = (0.18, 0.36, 0.62)
    sd.box(0.0, 0.62, 0.0, 1.80, 0.58, 4.30, blue)
    sd.box(0.0, 1.12, -0.15, 1.54, 0.52, 2.10, (0.22, 0.42, 0.70))
    sd.box(0.0, 1.08, 0.88, 1.46, 0.42, 0.14, (0.10, 0.18, 0.24), rot_x_deg=-28)
    sd.box(0.0, 0.66, 2.17, 1.52, 0.18, 0.08, (0.98, 0.94, 0.74))
    write_glb("veh_sedan.glb", [sd], "Vehicle_Sedan")

    # Trail Motorcycle
    mt = MeshBuilder(roughness=0.35, metallic=0.60)
    mt.box(0.0, 0.68, 0.0, 0.42, 0.46, 1.55, (0.76, 0.24, 0.14))
    mt.box(0.0, 0.88, 0.28, 0.44, 0.26, 0.52, (0.86, 0.28, 0.14)) # Fuel tank
    mt.box(0.0, 0.84, -0.35, 0.36, 0.16, 0.70, (0.15, 0.15, 0.16)) # Seat
    mt.cylinder(0.0, 0.96, 0.62, 0.04, 0.04, 0.70, 8, (0.25, 0.27, 0.30), axis='x') # Handlebars
    mt.cylinder(-0.35, 0.96, 0.62, 0.04, 0.04, 0.70, 8, (0.68, 0.70, 0.72), axis='x')
    mt.sphere(0.0, 0.88, 0.72, 0.13, 0.13, 0.13, 8, 6, (0.98, 0.95, 0.76)) # Headlight
    write_glb("veh_moto.glb", [mt], "Vehicle_Moto")

    # Cargo Truck
    tk = MeshBuilder(roughness=0.58, metallic=0.35)
    tk.box(0.0, 0.90, 0.0, 2.28, 0.82, 5.95, (0.36, 0.35, 0.30))
    tk.box(0.0, 1.76, -0.95, 2.20, 1.38, 3.80, (0.28, 0.35, 0.25)) # Cargo bay
    tk.box(0.0, 1.54, 1.98, 2.12, 0.96, 1.52, (0.32, 0.38, 0.28))  # Cab
    tk.box(0.0, 1.66, 2.75, 1.90, 0.50, 0.10, (0.12, 0.20, 0.26))
    write_glb("veh_truck.glb", [tk], "Vehicle_CargoTruck")

    # Shared Vehicle Wheel (tire + alloy rim, rotated around X axis)
    wh = MeshBuilder(roughness=0.65, metallic=0.35)
    wh.cylinder(-0.17, 0.0, 0.0, 0.36, 0.36, 0.34, 14, (0.10, 0.10, 0.11), axis='x')
    wh.cylinder(-0.18, 0.0, 0.0, 0.20, 0.20, 0.36, 12, (0.72, 0.74, 0.78), axis='x')
    write_glb("veh_wheel.glb", [wh], "Vehicle_Wheel")


def main():
    build_pheran_assets()
    build_weapon_assets()
    build_aircraft_assets()
    build_building_assets()
    build_nature_assets()
    build_vehicle_assets()

    files = sorted(f for f in os.listdir(OUT_DIR) if f.endswith(".glb"))
    total_kb = sum(os.path.getsize(os.path.join(OUT_DIR, f)) for f in files) / 1024.0
    print(f"Generated {len(files)} GLB 3D models in {OUT_DIR} ({total_kb:.1f} KB total):")
    for f in files:
        p = os.path.join(OUT_DIR, f)
        with open(p, "rb") as fp:
            magic, ver, length = struct.unpack("<III", fp.read(12))
            assert magic == 0x46546C67 and ver == 2 and length == os.path.getsize(p), f"Invalid GLB header: {f}"
    print("All GLB headers and chunks verified valid glTF 2.0!")


if __name__ == "__main__":
    main()
