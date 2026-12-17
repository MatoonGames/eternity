package com.matoon.eternity.block;

import java.util.ArrayList;
import java.util.List;

/**
 * The synthezoid chamber's shape, voxel by voxel, a pixel each: one 48-pixel cube over its three blocks each way, each
 * voxel a material. Its faces are those between a solid voxel and air or glass (or, for glass, air), merged into as
 * few rectangles as they make, so no two faces ever lie in the same place.
 * <p>
 * The frame becomes its blocks' models ({@code tools/ChamberModels.java}: the chunk renderer draws it, built once);
 * the light along its strips and the turning door are drawn every frame ({@code client/render/RenderSynthChamber}).
 * No Minecraft classes, so the tool can build it alone.
 * <p>
 * Space: pixels; x and z from 0 to 48 with its middle at 24, y from 0 up from the foot; +z out of its opening, and an
 * angle round it runs from the front (0) toward +x.
 */
public final class SynthChamberShape {

    public static final byte EMPTY = 0, PANEL = 1, TRIM = 2, BAND_LAMP = 3, FLOOR_LAMP = 6, ROOF_LAMP = 7, GLASS = 8, MATERIALS = 9;

    public static final int SIZE = 48, HALF = 24;
    /** The bands' middles (each 5 pixels tall), and how far round from the front their opening reaches. */
    public static final int[] BANDS = {15, 24, 33};
    public static final float OPENING = 1.0F;
    public static final float GLASS_IN = 15.5F, GLASS_OUT = 17F, BAND_IN = 19F, BAND_OUT = 23F;
    public static final int FLOOR = 5, ROOF = 43;

    private SynthChamberShape() {
    }

    public static boolean lamp(byte m) {
        return m >= BAND_LAMP && m <= ROOF_LAMP;
    }

    /** The frame: plinth, roof, spine, bands, their light, and the fixed back of the glass. */
    public static byte[][][] frame() {
        byte[][][] g = new byte[SIZE][SIZE][SIZE];
        // Plinth and roof, each a drum with a steel lip, light set in the lips.
        fill(g, PANEL, 0F, 24F, 0, 3, -1F, 0F);
        fill(g, TRIM, 0F, 22F, 4, 4, -1F, 0F);
        fill(g, FLOOR_LAMP, 11F, 13F, 4, 4, -1F, 0F);
        fill(g, TRIM, 0F, 22F, ROOF, ROOF, -1F, 0F);
        fill(g, PANEL, 0F, 24F, ROOF + 1, 47, -1F, 0F);
        for (int k = -1; k <= 1; k++) {
            int w = 10 - Math.abs(k) * 3;
            for (int x = -w; x < w; x++) {
                for (int z = k * 6 - 1; z < k * 6 + 1; z++) {
                    g[x + HALF][ROOF][z + HALF] = ROOF_LAMP;
                }
            }
        }
        // The spine up its back, a seam of light up its innermost voxels.
        fill(g, PANEL, BAND_IN - 1F, BAND_OUT, FLOOR, ROOF - 1, (float) Math.PI - 0.45F, 0F);
        for (int y = FLOOR + 1; y <= ROOF - 2; y++) {
            for (int x = -1; x < 1; x++) {
                int inner = Integer.MIN_VALUE;
                for (int z = -HALF; z < 0; z++) {
                    if (g[x + HALF][y][z + HALF] == PANEL) {
                        inner = z;
                    }
                }
                if (inner != Integer.MIN_VALUE) {
                    g[x + HALF][y][inner + HALF] = ROOF_LAMP;
                }
            }
        }
        for (int i = 0; i < BANDS.length; i++) {
            int c = BANDS[i];
            fill(g, PANEL, BAND_IN, BAND_OUT, c - 2, c + 2, OPENING, 0F);
            // The seam round it: its outermost voxels at its middle.
            fill(g, TRIM, BAND_OUT - 1F, BAND_OUT, c, c, OPENING + 0.06F, 0F);
            fill(g, (byte) (BAND_LAMP + i), BAND_IN - 1F, BAND_IN, c - 1, c + 1, OPENING, 0F);
        }
        fill(g, GLASS, GLASS_IN, GLASS_OUT, FLOOR, ROOF - 1, OPENING, 0F);
        return g;
    }

    /** The door: the front of the glass, a little inside the rest of it so it can swing round behind. */
    public static byte[][][] door() {
        byte[][][] g = new byte[SIZE][SIZE][SIZE];
        fill(g, GLASS, GLASS_IN - 2F, GLASS_IN - 0.5F, FLOOR, ROOF - 1, -1F, OPENING);
        return g;
    }

    /**
     * Fills the voxels whose middles lie between radii {@code rIn} and {@code rOut} of the axis, from layer {@code y0}
     * to {@code y1}; only where the angle from the front is at least {@code from} (no limit if negative) and, if
     * {@code to} is above zero, under it.
     */
    private static void fill(byte[][][] g, byte material, float rIn, float rOut, int y0, int y1, float from, float to) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                float xc = x - HALF + 0.5F, zc = z - HALF + 0.5F;
                double d = Math.sqrt(xc * xc + zc * zc);
                double a = Math.abs(Math.atan2(xc, zc));
                if (d >= rIn && d <= rOut && (from < 0F || a >= from) && (to <= 0F || a < to)) {
                    for (int y = y0; y <= y1; y++) {
                        g[x][y][z] = material;
                    }
                }
            }
        }
    }

    private static boolean opaque(byte m) {
        return m != EMPTY && m != GLASS;
    }

    /**
     * One face: its material, the axis it faces along (0 x, 1 y, 2 z) and which way (+1, -1), the plane it lies on,
     * and its corners on the other two axes (u is the next axis round, v the one after), all in voxels of the whole.
     */
    public static final class Face {
        private final byte material;
        private final int axis, sign, plane, u0, v0, u1, v1;

        public Face(byte material, int axis, int sign, int plane, int u0, int v0, int u1, int v1) {
            this.material = material;
            this.axis = axis;
            this.sign = sign;
            this.plane = plane;
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
        }

        public byte material() {
            return material;
        }

        public int axis() {
            return axis;
        }

        public int sign() {
            return sign;
        }

        public int plane() {
            return plane;
        }

        public int u0() {
            return u0;
        }

        public int v0() {
            return v0;
        }

        public int u1() {
            return u1;
        }

        public int v1() {
            return v1;
        }
    }

    /**
     * The faces that can be seen: a solid voxel's wherever its neighbour is empty or glass, glass's only where its
     * neighbour is empty. Merged into rectangles of one material; with {@code perBlock}, none crossing a block's edge,
     * so each lies in one block.
     */
    public static List<Face> faces(byte[][][] g, boolean perBlock) {
        List<Face> out = new ArrayList<>();
        int[] c = new int[3];
        for (int axis = 0; axis < 3; axis++) {
            int ua = (axis + 1) % 3, va = (axis + 2) % 3;
            for (int sign = -1; sign <= 1; sign += 2) {
                byte[][] mask = new byte[SIZE][SIZE];
                for (int i = 0; i < SIZE; i++) {
                    for (int u = 0; u < SIZE; u++) {
                        for (int v = 0; v < SIZE; v++) {
                            c[axis] = i;
                            c[ua] = u;
                            c[va] = v;
                            byte m = g[c[0]][c[1]][c[2]];
                            c[axis] = i + sign;
                            byte next = c[axis] >= 0 && c[axis] < SIZE ? g[c[0]][c[1]][c[2]] : EMPTY;
                            boolean shows = m != EMPTY && (m == GLASS ? next == EMPTY : !opaque(next));
                            mask[u][v] = shows ? m : EMPTY;
                        }
                    }
                    for (int v = 0; v < SIZE; v++) {
                        for (int u = 0; u < SIZE; ) {
                            byte m = mask[u][v];
                            if (m == EMPTY) {
                                u++;
                                continue;
                            }
                            int w = 1;
                            while (u + w < SIZE && mask[u + w][v] == m && !(perBlock && (u + w) % 16 == 0)) {
                                w++;
                            }
                            int h = 1;
                            grow:
                            while (v + h < SIZE && !(perBlock && (v + h) % 16 == 0)) {
                                for (int k = 0; k < w; k++) {
                                    if (mask[u + k][v + h] != m) {
                                        break grow;
                                    }
                                }
                                h++;
                            }
                            for (int dv = 0; dv < h; dv++) {
                                for (int du = 0; du < w; du++) {
                                    mask[u + du][v + dv] = EMPTY;
                                }
                            }
                            out.add(new Face(m, axis, sign, i + (sign > 0 ? 1 : 0), u, v, u + w, v + h));
                            u += w;
                        }
                    }
                }
            }
        }
        return out;
    }
}
