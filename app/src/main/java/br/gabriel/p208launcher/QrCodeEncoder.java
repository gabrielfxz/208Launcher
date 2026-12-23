package br.gabriel.p208launcher;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Gerador leve de QR Code (ISO/IEC 18004, modo Byte, EC Level L, versões 1–10)
 * em Java puro e sem dependências externas.
 *
 * Projetado pra URLs curtas do controle remoto (~50–80 bytes, versão 3–5),
 * executando em menos de 1 ms na central sem travar a UI.
 */
final class QrCodeEncoder {

    private static final int MAX_VERSION = 10;

    // Capacidade total de codewords (dados + EC) por versão (1..10).
    private static final int[] TOTAL_CODEWORDS = {
            0, 26, 44, 70, 100, 134, 172, 196, 242, 292, 346
    };
    // Codewords de EC por bloco para Level L (versões 1..10).
    private static final int[] EC_CODEWORDS_PER_BLOCK_L = {
            0, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18
    };
    // Número de blocos de EC para Level L (versões 1..10).
    private static final int[] NUM_BLOCKS_L = {
            0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4
    };
    // Posições dos padrões de alinhamento por versão (1..10).
    private static final int[][] ALIGNMENT_POS = {
            {},
            {},
            {6, 18},
            {6, 22},
            {6, 26},
            {6, 30},
            {6, 34},
            {6, 22, 38},
            {6, 24, 42},
            {6, 26, 46},
            {6, 28, 50}
    };

    private QrCodeEncoder() { }

    /**
     * Codifica texto UTF-8 em uma matriz quadrada de módulos (true = escuro)
     * e renderiza num Bitmap nítido com borda branca (quiet zone de 4 módulos).
     */
    static Bitmap encodeToBitmap(String text, int targetSizePx) {
        boolean[][] modules = encode(text);
        int count = modules.length;
        int quiet = 4;
        int totalModules = count + quiet * 2;
        int scale = Math.max(1, targetSizePx / totalModules);
        int bmpSize = totalModules * scale;

        int[] pixels = new int[bmpSize * bmpSize];
        Arrays.fill(pixels, Color.WHITE);
        for (int y = 0; y < count; y++) {
            int py0 = (y + quiet) * scale;
            for (int x = 0; x < count; x++) {
                if (!modules[y][x]) continue;
                int px0 = (x + quiet) * scale;
                for (int dy = 0; dy < scale; dy++) {
                    int rowOffset = (py0 + dy) * bmpSize + px0;
                    for (int dx = 0; dx < scale; dx++) {
                        pixels[rowOffset + dx] = Color.BLACK;
                    }
                }
            }
        }
        Bitmap bmp = Bitmap.createBitmap(bmpSize, bmpSize, Bitmap.Config.RGB_565);
        bmp.setPixels(pixels, 0, bmpSize, 0, 0, bmpSize, bmpSize);
        return bmp;
    }

    static boolean[][] encode(String text) {
        byte[] dataBytes = text.getBytes(StandardCharsets.UTF_8);
        int version = pickVersion(dataBytes.length);
        int size = version * 4 + 17;

        int totalCodewords = TOTAL_CODEWORDS[version];
        int ecPerBlock = EC_CODEWORDS_PER_BLOCK_L[version];
        int numBlocks = NUM_BLOCKS_L[version];
        int dataCodewords = totalCodewords - ecPerBlock * numBlocks;

        byte[] dataStream = buildDataCodewords(dataBytes, version, dataCodewords);
        byte[] allCodewords = addErrorCorrectionAndInterleave(dataStream, numBlocks, ecPerBlock);

        boolean[][] isFunction = new boolean[size][size];
        boolean[][] base = new boolean[size][size];
        drawFunctionPatterns(base, isFunction, version);
        drawCodewords(base, isFunction, allCodewords);

        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        boolean[][] bestModules = null;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] candidate = copyMatrix(base);
            applyMask(candidate, isFunction, mask);
            drawFormatBits(candidate, mask);
            int penalty = computePenalty(candidate);
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                bestMask = mask;
                bestModules = candidate;
            }
        }
        return bestModules;
    }

    private static int pickVersion(int byteLen) {
        for (int v = 1; v <= MAX_VERSION; v++) {
            int dataCodewords = TOTAL_CODEWORDS[v] - EC_CODEWORDS_PER_BLOCK_L[v] * NUM_BLOCKS_L[v];
            int countBits = v <= 9 ? 8 : 16;
            int capacityBits = dataCodewords * 8;
            int neededBits = 4 + countBits + byteLen * 8;
            if (neededBits <= capacityBits) return v;
        }
        throw new IllegalArgumentException("Texto grande demais pro QR leve: " + byteLen + " bytes");
    }

    private static byte[] buildDataCodewords(byte[] dataBytes, int version, int dataCodewords) {
        int capacityBits = dataCodewords * 8;
        int[] bits = new int[capacityBits];
        int pos = 0;

        // Modo Byte = 0100
        pos = appendBits(bits, pos, 0x4, 4);
        int countBits = version <= 9 ? 8 : 16;
        pos = appendBits(bits, pos, dataBytes.length, countBits);
        for (byte b : dataBytes) {
            pos = appendBits(bits, pos, b & 0xFF, 8);
        }
        // Terminador (até 4 zeros)
        int term = Math.min(4, capacityBits - pos);
        pos += term;
        // Alinha no próximo múltiplo de 8
        while ((pos & 7) != 0) pos++;

        byte[] out = new byte[dataCodewords];
        int byteIdx = 0;
        for (int i = 0; i < pos; i += 8) {
            int val = 0;
            for (int j = 0; j < 8; j++) val = (val << 1) | bits[i + j];
            out[byteIdx++] = (byte) val;
        }
        int padToggle = 0;
        while (byteIdx < dataCodewords) {
            out[byteIdx++] = (byte) ((padToggle++ & 1) == 0 ? 0xEC : 0x11);
        }
        return out;
    }

    private static int appendBits(int[] bits, int pos, int val, int len) {
        for (int i = len - 1; i >= 0; i--) {
            bits[pos++] = (val >>> i) & 1;
        }
        return pos;
    }

    private static byte[] addErrorCorrectionAndInterleave(byte[] data, int numBlocks, int ecPerBlock) {
        int shortBlockDataLen = data.length / numBlocks;
        int numShortBlocks = numBlocks - (data.length % numBlocks);

        byte[][] dataBlocks = new byte[numBlocks][];
        byte[][] ecBlocks = new byte[numBlocks][];
        byte[] gen = reedSolomonGenerator(ecPerBlock);

        int offset = 0;
        for (int b = 0; b < numBlocks; b++) {
            int len = shortBlockDataLen + (b < numShortBlocks ? 0 : 1);
            byte[] block = Arrays.copyOfRange(data, offset, offset + len);
            offset += len;
            dataBlocks[b] = block;
            ecBlocks[b] = reedSolomonRemainder(block, gen);
        }

        byte[] result = new byte[data.length + numBlocks * ecPerBlock];
        int idx = 0;
        int maxDataLen = shortBlockDataLen + (numShortBlocks < numBlocks ? 1 : 0);
        for (int i = 0; i < maxDataLen; i++) {
            for (int b = 0; b < numBlocks; b++) {
                if (i < dataBlocks[b].length) result[idx++] = dataBlocks[b][i];
            }
        }
        for (int i = 0; i < ecPerBlock; i++) {
            for (int b = 0; b < numBlocks; b++) {
                result[idx++] = ecBlocks[b][i];
            }
        }
        return result;
    }

    private static byte[] reedSolomonGenerator(int degree) {
        byte[] poly = new byte[degree];
        poly[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                poly[j] = (byte) gfMul(poly[j] & 0xFF, root);
                if (j + 1 < degree) {
                    poly[j] ^= poly[j + 1];
                }
            }
            root = gfMul(root, 0x02);
        }
        return poly;
    }

    private static byte[] reedSolomonRemainder(byte[] data, byte[] gen) {
        int degree = gen.length;
        byte[] rem = new byte[degree];
        for (byte b : data) {
            int factor = (b ^ rem[0]) & 0xFF;
            System.arraycopy(rem, 1, rem, 0, degree - 1);
            rem[degree - 1] = 0;
            for (int i = 0; i < degree; i++) {
                rem[i] ^= (byte) gfMul(gen[i] & 0xFF, factor);
            }
        }
        return rem;
    }

    private static int gfMul(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    private static void drawFunctionPatterns(boolean[][] m, boolean[][] fn, int version) {
        int size = m.length;

        // Timing patterns
        for (int i = 0; i < size; i++) {
            setFn(m, fn, 6, i, (i & 1) == 0);
            setFn(m, fn, i, 6, (i & 1) == 0);
        }

        // Finder patterns + separators
        drawFinder(m, fn, 3, 3);
        drawFinder(m, fn, size - 4, 3);
        drawFinder(m, fn, 3, size - 4);

        // Alignment patterns
        int[] align = ALIGNMENT_POS[version];
        for (int i = 0; i < align.length; i++) {
            for (int j = 0; j < align.length; j++) {
                boolean isCorner = (i == 0 && j == 0)
                        || (i == 0 && j == align.length - 1)
                        || (i == align.length - 1 && j == 0);
                if (!isCorner) drawAlignment(m, fn, align[i], align[j]);
            }
        }

        // Reserve format info areas (filled after mask selection)
        for (int i = 0; i <= 5; i++) setFn(m, fn, 8, i, false);
        setFn(m, fn, 8, 7, false);
        setFn(m, fn, 8, 8, false);
        setFn(m, fn, 7, 8, false);
        for (int i = 9; i < 15; i++) setFn(m, fn, 14 - i, 8, false);
        for (int i = 0; i < 8; i++) setFn(m, fn, size - 1 - i, 8, false);
        for (int i = 8; i < 15; i++) setFn(m, fn, 8, size - 15 + i, false);
        // Dark module fixo
        setFn(m, fn, 8, size - 8, true);

        // Version info (versões >= 7)
        if (version >= 7) {
            int rem = version;
            for (int i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
            int bits = (version << 12) | rem;
            for (int i = 0; i < 18; i++) {
                boolean bit = ((bits >>> i) & 1) != 0;
                int a = size - 11 + (i % 3);
                int b = i / 3;
                setFn(m, fn, a, b, bit);
                setFn(m, fn, b, a, bit);
            }
        }
    }

    private static void drawFinder(boolean[][] m, boolean[][] fn, int cx, int cy) {
        int size = m.length;
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx, y = cy + dy;
                if (x < 0 || x >= size || y < 0 || y >= size) continue;
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                setFn(m, fn, x, y, dist != 2 && dist != 4);
            }
        }
    }

    private static void drawAlignment(boolean[][] m, boolean[][] fn, int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                setFn(m, fn, cx + dx, cy + dy, dist != 1);
            }
        }
    }

    private static void setFn(boolean[][] m, boolean[][] fn, int x, int y, boolean dark) {
        m[y][x] = dark;
        fn[y][x] = true;
    }

    private static void drawCodewords(boolean[][] m, boolean[][] fn, byte[] data) {
        int size = m.length;
        int bitIdx = 0;
        int totalBits = data.length * 8;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!fn[y][x] && bitIdx < totalBits) {
                        int b = data[bitIdx >>> 3] & 0xFF;
                        m[y][x] = ((b >>> (7 - (bitIdx & 7))) & 1) != 0;
                        bitIdx++;
                    }
                }
            }
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] fn, int mask) {
        int size = m.length;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (fn[y][x]) continue;
                boolean invert;
                switch (mask) {
                    case 0: invert = (x + y) % 2 == 0; break;
                    case 1: invert = y % 2 == 0; break;
                    case 2: invert = x % 3 == 0; break;
                    case 3: invert = (x + y) % 3 == 0; break;
                    case 4: invert = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: invert = (x * y) % 2 + (x * y) % 3 == 0; break;
                    case 6: invert = ((x * y) % 2 + (x * y) % 3) % 2 == 0; break;
                    default: invert = ((x + y) % 2 + (x * y) % 3) % 2 == 0; break;
                }
                if (invert) m[y][x] = !m[y][x];
            }
        }
    }

    private static void drawFormatBits(boolean[][] m, int mask) {
        int size = m.length;
        // EC Level L = 01
        int data = (1 << 3) | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        int bits = ((data << 10) | rem) ^ 0x5412;

        for (int i = 0; i <= 5; i++) m[i][8] = getBit(bits, i);
        m[7][8] = getBit(bits, 6);
        m[8][8] = getBit(bits, 7);
        m[8][7] = getBit(bits, 8);
        for (int i = 9; i < 15; i++) m[8][14 - i] = getBit(bits, i);

        for (int i = 0; i < 8; i++) m[8][size - 1 - i] = getBit(bits, i);
        for (int i = 8; i < 15; i++) m[size - 15 + i][8] = getBit(bits, i);
        m[size - 8][8] = true;
    }

    private static boolean getBit(int x, int i) {
        return ((x >>> i) & 1) != 0;
    }

    private static boolean[][] copyMatrix(boolean[][] src) {
        boolean[][] dst = new boolean[src.length][];
        for (int i = 0; i < src.length; i++) {
            dst[i] = Arrays.copyOf(src[i], src[i].length);
        }
        return dst;
    }

    private static int computePenalty(boolean[][] m) {
        int size = m.length;
        int penalty = 0;

        // Regra 1: corridas horizontais e verticais >= 5
        for (int y = 0; y < size; y++) {
            int runX = 1, runY = 1;
            for (int x = 1; x < size; x++) {
                if (m[y][x] == m[y][x - 1]) {
                    runX++;
                    if (runX == 5) penalty += 3;
                    else if (runX > 5) penalty += 1;
                } else {
                    runX = 1;
                }
                if (m[x][y] == m[x - 1][y]) {
                    runY++;
                    if (runY == 5) penalty += 3;
                    else if (runY > 5) penalty += 1;
                } else {
                    runY = 1;
                }
            }
        }

        // Regra 2: blocos 2x2 da mesma cor
        for (int y = 0; y < size - 1; y++) {
            for (int x = 0; x < size - 1; x++) {
                boolean c = m[y][x];
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) {
                    penalty += 3;
                }
            }
        }

        // Regra 4: proporção de módulos escuros perto de 50%
        int dark = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (m[y][x]) dark++;
            }
        }
        int total = size * size;
        int k = Math.abs(dark * 20 - total * 10) / total;
        penalty += k * 10;

        return penalty;
    }
}
