package io.github.djgragra.wallwake;

/**
 * Prova della logica di rilevamento su fotogrammi sintetici (senza Android).
 * Uso: vedi tools/prova.sh
 */
public class MotionDetectorCheck {
    static final int W = 320;
    static final int H = 240;

    static byte[] frame(int base, int sqX, int sqY, int sqSize, int sqValue, int noise, long seed) {
        final byte[] y = new byte[W * H];
        final java.util.Random rnd = new java.util.Random(seed);
        for (int j = 0; j < H; j++) {
            for (int i = 0; i < W; i++) {
                int v = base + (noise > 0 ? rnd.nextInt(2 * noise + 1) - noise : 0);
                if (sqSize > 0 && i >= sqX && i < sqX + sqSize && j >= sqY && j < sqY + sqSize) {
                    v = sqValue;
                }
                y[j * W + i] = (byte) Math.max(0, Math.min(255, v));
            }
        }
        return y;
    }

    /** disturbo "a chiazze": ogni blocco 10x10 sale o scende insieme, come dopo la riduzione del rumore */
    static byte[] chiazze(int base, int ampiezza, long seed) {
        final byte[] y = new byte[W * H];
        final java.util.Random rnd = new java.util.Random(seed);
        for (int j = 0; j < H; j += 10) {
            for (int i = 0; i < W; i += 10) {
                final int v = Math.max(0, base + rnd.nextInt(2 * ampiezza + 1) - ampiezza);
                for (int jj = j; jj < j + 10; jj++) {
                    for (int ii = i; ii < i + 10; ii++) {
                        y[jj * W + ii] = (byte) v;
                    }
                }
            }
        }
        return y;
    }

    static int failures = 0;

    static void check(String name, boolean ok, float score) {
        System.out.println((ok ? "OK   " : "FAIL ") + name + " (punteggio " + String.format("%.3f", score) + ")");
        if (!ok) {
            failures++;
        }
    }

    public static void main(String[] args) {
        final float soglia = MotionDetector.minScoreForSensitivity(50);
        System.out.println("soglia con sensibilita' 50: " + soglia);

        MotionDetector d = new MotionDetector();
        float s = d.process(frame(100, 0, 0, 0, 0, 0, 1), W, H, W, 1);
        check("primo fotogramma = 0", s == 0f, s);

        s = d.process(frame(100, 0, 0, 0, 0, 3, 2), W, H, W, 1);
        check("scena ferma con rumore +-3 sotto soglia", s < soglia, s);

        s = d.process(frame(130, 0, 0, 0, 0, 3, 3), W, H, W, 1);
        check("cambio globale di luminosita' (+30) ignorato", s < soglia, s);

        d = new MotionDetector();
        d.process(frame(100, 0, 0, 0, 0, 2, 4), W, H, W, 1);
        s = d.process(frame(100, 100, 60, 100, 220, 2, 5), W, H, W, 1);
        check("persona (quadrato 100x100) sopra soglia", s >= soglia, s);

        s = d.process(frame(100, 100, 60, 100, 220, 2, 6), W, H, W, 1);
        check("persona ferma nel fotogramma dopo: sotto soglia", s < soglia, s);

        s = d.process(frame(100, 160, 60, 100, 220, 2, 7), W, H, W, 1);
        check("persona che si sposta di 60 pixel sopra soglia", s >= soglia, s);

        d = new MotionDetector();
        d.process(frame(100, 0, 0, 0, 0, 2, 8), W, H, W, 1);
        s = d.process(frame(100, 150, 110, 12, 255, 2, 9), W, H, W, 1);
        check("oggetto minuscolo (12x12) sotto soglia", s < soglia, s);

        // layout con pixelStride 2 e rowStride maggiore della larghezza (come alcune camere)
        final int rs = W * 2 + 64;
        final byte[] a = new byte[rs * H];
        final byte[] b = new byte[rs * H];
        for (int j = 0; j < H; j++) {
            for (int i = 0; i < W; i++) {
                a[j * rs + i * 2] = 100;
                b[j * rs + i * 2] = (byte) ((i >= 100 && i < 200 && j >= 60 && j < 160) ? 220 : 100);
            }
        }
        d = new MotionDetector();
        d.process(a, W, H, rs, 2);
        s = d.process(b, W, H, rs, 2);
        check("stride diversi: movimento rilevato", s >= soglia, s);

        // ---- poca luce
        d = new MotionDetector();
        d.process(frame(8, 0, 0, 0, 0, 2, 10), W, H, W, 1);
        s = d.process(frame(8, 0, 0, 0, 0, 2, 11), W, H, W, 1);
        check("buio, scena ferma con rumore +-2 sotto soglia", s < soglia, s);
        s = d.process(frame(8, 100, 60, 100, 15, 2, 12), W, H, W, 1);
        check("buio, persona appena piu' chiara (+7) sopra soglia", s >= soglia, s);

        d = new MotionDetector();
        d.setSogliaBuio(10);
        d.process(frame(8, 0, 0, 0, 0, 2, 11), W, H, W, 1);
        s = d.process(frame(8, 100, 60, 100, 15, 2, 12), W, H, W, 1);
        check("buio con soglia_buio 10 (come la 0.9): stessa persona non vista", s < soglia, s);

        d = new MotionDetector();
        d.process(frame(20, 0, 0, 0, 0, 2, 13), W, H, W, 1);
        s = d.process(frame(28, 0, 0, 0, 0, 2, 14), W, H, W, 1);
        check("buio, cambio globale di luminosita' (+8) ignorato", s < soglia, s);

        d = new MotionDetector();
        d.process(frame(20, 0, 0, 0, 0, 12, 15), W, H, W, 1);
        s = d.process(frame(20, 0, 0, 0, 0, 12, 16), W, H, W, 1);
        check("buio, rumore forte +-12 per pixel sotto soglia", s < soglia, s);

        for (int ampiezza : new int[]{1, 3, 6}) {
            float massimo = 0f;
            d = new MotionDetector();
            for (int n = 0; n < 200; n++) {
                massimo = Math.max(massimo, d.process(chiazze(20, ampiezza, 100 + n), W, H, W, 1));
            }
            check("buio, rumore a chiazze +-" + ampiezza + " su 200 fotogrammi sotto soglia", massimo < soglia, massimo);
        }

        d = new MotionDetector();
        d.process(frame(0, 0, 0, 0, 0, 0, 17), W, H, W, 1);
        s = d.process(frame(0, 0, 0, 0, 0, 0, 18), W, H, W, 1);
        check("buio totale: punteggio 0", s == 0f, s);

        d = new MotionDetector();
        d.process(frame(100, 0, 0, 0, 0, 2, 19), W, H, W, 1);
        s = d.process(frame(100, 100, 60, 100, 107, 2, 20), W, H, W, 1);
        check("luce piena, differenza di 7: come prima, non vista", s < soglia && d.sogliaCella() == 10f, s);

        for (int sens : new int[]{1, 50, 100}) {
            System.out.println("sensibilita' " + sens + " -> soglia " + MotionDetector.minScoreForSensitivity(sens));
        }
        System.out.println(failures == 0 ? "TUTTO OK" : (failures + " PROVE FALLITE"));
        System.exit(failures == 0 ? 0 : 1);
    }
}
