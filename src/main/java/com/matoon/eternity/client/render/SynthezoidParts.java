package com.matoon.eternity.client.render;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The synthezoids' bodies as written in {@code assets/eternity/models/entity/synthezoid.parts}: their bones and every
 * box on them, which {@link ModelSynthezoid} builds from, and where on the 256x256 sheet each box's skin lies
 * ({@link #pack}, done exactly as tools/SynthezoidBodies.java does it, so the painting always fits).
 */
@SideOnly(Side.CLIENT)
public final class SynthezoidParts {

    public static final int SHEET = 256;
    private static final String PATH = "/assets/eternity/models/entity/synthezoid.parts", CRADLE = "/assets/eternity/models/entity/regeneration_cradle.parts";

    public static final class Bone {
        private final String name, parent;
        private final float px, py, pz, rx, ry, rz;

        Bone(String name, String parent, float px, float py, float pz, float rx, float ry, float rz) {
            this.name = name;
            this.parent = parent;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.rx = rx;
            this.ry = ry;
            this.rz = rz;
        }

        public String name() {
            return name;
        }

        public String parent() {
            return parent;
        }

        public float px() {
            return px;
        }

        public float py() {
            return py;
        }

        public float pz() {
            return pz;
        }

        public float rx() {
            return rx;
        }

        public float ry() {
            return ry;
        }

        public float rz() {
            return rz;
        }
    }

    public static final class Box {
        public final String id, bone, bodies, material;
        public final float x, y, z, inflate;
        public final int w, h, d;
        public final boolean turned;
        public final float px, py, pz, rx, ry, rz;
        public int u, v;

        Box(String[] t) {
            id = t[1];
            bone = t[2];
            bodies = t[3];
            x = f(t[4]);
            y = f(t[5]);
            z = f(t[6]);
            w = Integer.parseInt(t[7]);
            h = Integer.parseInt(t[8]);
            d = Integer.parseInt(t[9]);
            inflate = f(t[10]);
            material = t[11];
            turned = t.length >= 18;
            px = turned ? f(t[12]) : 0F;
            py = turned ? f(t[13]) : 0F;
            pz = turned ? f(t[14]) : 0F;
            rx = turned ? f(t[15]) : 0F;
            ry = turned ? f(t[16]) : 0F;
            rz = turned ? f(t[17]) : 0F;
        }

        /** Whether it is part of a body: V, W or U. */
        public boolean on(char body) {
            return bodies.indexOf(body) >= 0;
        }
    }

    public final Map<String, Bone> bones = new LinkedHashMap<>();
    public final List<Box> boxes = new ArrayList<>();

    private static SynthezoidParts loaded, cradle;

    private SynthezoidParts() {
    }

    public static synchronized SynthezoidParts get() {
        if (loaded == null) {
            loaded = read(PATH);
        }
        return loaded;
    }

    /** The Regeneration Cradle's parts, in the same format. */
    public static synchronized SynthezoidParts cradle() {
        if (cradle == null) {
            cradle = read(CRADLE);
        }
        return cradle;
    }

    private static SynthezoidParts read(String path) {
        SynthezoidParts parts = new SynthezoidParts();
        try (InputStream in = SynthezoidParts.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("missing " + path);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] t = line.split("\\s+");
                if (t[0].equals("bone")) {
                    boolean turned = t.length >= 9;
                    parts.bones.put(t[1], new Bone(t[1], t[2], f(t[3]), f(t[4]), f(t[5]),
                            turned ? f(t[6]) : 0F, turned ? f(t[7]) : 0F, turned ? f(t[8]) : 0F));
                } else if (t[0].equals("box")) {
                    parts.boxes.add(new Box(t));
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Couldn't read the synthezoids' parts", e);
        }
        pack(parts.boxes);
        return parts;
    }

    /** Lays the boxes out on the sheet in order, in rows, each box's unfolded skin beside the last. */
    public static void pack(List<Box> boxes) {
        int x = 0, y = 0, row = 0;
        for (Box b : boxes) {
            int fw = 2 * (b.w + b.d), fh = b.h + b.d;
            if (x + fw > SHEET) {
                x = 0;
                y += row;
                row = 0;
            }
            b.u = x;
            b.v = y;
            x += fw;
            row = Math.max(row, fh);
        }
    }

    private static float f(String s) {
        return Float.parseFloat(s);
    }
}
