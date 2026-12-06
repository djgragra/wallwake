package io.github.djgragra.wallwake;

/**
 * Rilevatore di movimento a differenza di fotogrammi (solo luminanza), senza dipendenze Android.
 * Divide il fotogramma in una griglia GW x GH, confronta la luminanza media di ogni cella con
 * quella del fotogramma precedente e restituisce la frazione di celle cambiate (0..1).
 * La variazione globale di luminosita' (esposizione automatica, luci accese/spente) viene tolta,
 * cosi' non conta come movimento. Con poca luce le differenze sono piccole: la soglia di cella scende
 * in proporzione al disturbo misurato nel fotogramma.
 */
final class MotionDetector {
    static final int GW = 32;
    static final int GH = 24;
    /** differenza minima (0..255) per considerare "cambiata" una cella, con luce sufficiente */
    static final int CELL_THRESHOLD = 10;
    /** luminanza media sotto cui la scena e' "con poca luce" */
    static final float LUCE_PIENA = 70f;
    /** con poca luce: soglia di cella = disturbo (mediana delle differenze) per questo fattore */
    static final float FATTORE_RUMORE = 5f;
    /** valore predefinito della soglia di cella minima con poca luce */
    static final int SOGLIA_BUIO = 3;

    private final float[] cur = new float[GW * GH];
    private final float[] prev = new float[GW * GH];
    private final float[] sorted = new float[GW * GH];
    private boolean hasPrev;
    private int sogliaBuio = SOGLIA_BUIO;
    private float luce;
    private float rumore;
    private float sogliaCella = CELL_THRESHOLD;

    /**
     * @param y           piano di luminanza (byte 0..255)
     * @param rowStride   byte per riga
     * @param pixelStride byte tra due pixel adiacenti
     * @return frazione di celle cambiate; 0 sul primo fotogramma
     */
    float process(byte[] y, int width, int height, int rowStride, int pixelStride) {
        final int cw = width / GW;
        final int ch = height / GH;
        if (cw < 1 || ch < 1) {
            return 0f;
        }
        float somma = 0f;
        for (int gy = 0; gy < GH; gy++) {
            for (int gx = 0; gx < GW; gx++) {
                final int x0 = gx * cw;
                final int y0 = gy * ch;
                long acc = 0;
                int n = 0;
                // tutti i pixel della cella: la media toglie il disturbo, che al buio e' forte
                for (int yy = y0; yy < y0 + ch; yy++) {
                    final int row = yy * rowStride;
                    for (int xx = x0; xx < x0 + cw; xx++) {
                        final int idx = row + xx * pixelStride;
                        if (idx >= 0 && idx < y.length) {
                            acc += y[idx] & 0xFF;
                            n++;
                        }
                    }
                }
                final float v = n > 0 ? (float) acc / n : 0f;
                cur[gy * GW + gx] = v;
                somma += v;
            }
        }
        luce = somma / (GW * GH);
        float score = 0f;
        if (hasPrev) {
            // variazione globale = mediana delle differenze (la media verrebbe spostata da un oggetto grande)
            for (int i = 0; i < GW * GH; i++) {
                sorted[i] = cur[i] - prev[i];
            }
            java.util.Arrays.sort(sorted);
            final float shift = sorted[sorted.length / 2];
            for (int i = 0; i < GW * GH; i++) {
                sorted[i] = Math.abs(cur[i] - prev[i] - shift);
            }
            java.util.Arrays.sort(sorted);
            // il disturbo e' la differenza tipica: il movimento occupa meno di meta' delle celle
            rumore = sorted[sorted.length / 2];
            sogliaCella = luce >= LUCE_PIENA ? CELL_THRESHOLD
                    : Math.min(CELL_THRESHOLD, Math.max(sogliaBuio, FATTORE_RUMORE * rumore));
            int changed = 0;
            for (int i = 0; i < GW * GH; i++) {
                if (sorted[i] > sogliaCella) {
                    changed++;
                }
            }
            score = changed / (float) (GW * GH);
        }
        System.arraycopy(cur, 0, prev, 0, cur.length);
        hasPrev = true;
        return score;
    }

    /** soglia di cella minima con poca luce (1..10; 10 = come con luce piena) */
    void setSogliaBuio(int soglia) {
        sogliaBuio = Math.max(1, Math.min(CELL_THRESHOLD, soglia));
    }

    /** luminanza media (0..255) dell'ultimo fotogramma */
    float luce() {
        return luce;
    }

    /** differenza tipica tra gli ultimi due fotogrammi (disturbo) */
    float rumore() {
        return rumore;
    }

    /** soglia di cella usata nell'ultimo confronto */
    float sogliaCella() {
        return sogliaCella;
    }

    void reset() {
        hasPrev = false;
    }

    /** sensibilita' 1..100 -> frazione minima di celle cambiate (alta sensibilita' = soglia bassa) */
    static float minScoreForSensitivity(int sensitivity) {
        final int s = Math.max(1, Math.min(100, sensitivity));
        return 0.12f - 0.001f * s;
    }
}
