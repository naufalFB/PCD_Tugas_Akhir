import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

/**
 * Friendly Secret Sharing Using Integer Number Representation
 * (Prasetyo, Chamnongthai, Intyanto - APICS 2022)
 * + pengujian ketahanan terhadap noise salt-and-pepper.
 *
 * Pembuatan share : Iq = I div Q,  Ir = I mod Q,  F1 = Iq XOR C,  F2 = Ir XOR C
 * Pemulihan       : I~ = (F1 XOR C) * Q + (F2 XOR C)
 *
 * Cara pakai:
 *   javac FriendlySecretSharing.java
 *   java FriendlySecretSharing data/secret/baboon.png data/cover/panda.jpg
 */
public class FriendlySecretSharing {

    static final int Q = 16;                                    // konstanta pembagi
    static final double[] DENSITY = {0.01, 0.05, 0.10, 0.20, 0.50}; // tingkat noise
    static final String OUT = "output/";                        // folder hasil

    // ================== 1. BACA & SIMPAN GAMBAR ==================

    /** Membaca gambar menjadi array [channel][y][x] (R, G, B). Ukuran disesuaikan bila w > 0. */
    static int[][][] readRGB(String path, int w, int h) throws Exception {
        BufferedImage img = ImageIO.read(new File(path));
        if (img == null) throw new IllegalArgumentException("Tidak bisa membaca: " + path);
        if (w > 0 && (img.getWidth() != w || img.getHeight() != h)) {
            BufferedImage r = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = r.createGraphics();
            g.drawImage(img, 0, 0, w, h, null);
            g.dispose();
            img = r;
        }
        int W = img.getWidth(), H = img.getHeight();
        int[][][] px = new int[3][H][W];
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                int rgb = img.getRGB(x, y);
                px[0][y][x] = (rgb >> 16) & 0xFF;
                px[1][y][x] = (rgb >> 8) & 0xFF;
                px[2][y][x] = rgb & 0xFF;
            }
        return px;
    }

    /** Menyimpan array [channel][y][x] sebagai PNG (lossless). */
    static void writeRGB(int[][][] px, String path) throws Exception {
        int H = px[0].length, W = px[0][0].length;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++)
                img.setRGB(x, y, (px[0][y][x] << 16) | (px[1][y][x] << 8) | px[2][y][x]);
        ImageIO.write(img, "png", new File(path));
    }

    // ================== 2. FRIENDLY SECRET SHARING ==================

    /** Membuat share F1 dan F2 dari secret I dan cover C. */
    static int[][][][] makeShares(int[][][] I, int[][][] C) {
        int H = I[0].length, W = I[0][0].length;
        int[][][] F1 = new int[3][H][W], F2 = new int[3][H][W];
        for (int c = 0; c < 3; c++)
            for (int y = 0; y < H; y++)
                for (int x = 0; x < W; x++) {
                    int Iq = I[c][y][x] / Q;          // hasil bagi
                    int Ir = I[c][y][x] % Q;          // sisa bagi
                    F1[c][y][x] = Iq ^ C[c][y][x];
                    F2[c][y][x] = Ir ^ C[c][y][x];
                }
        return new int[][][][]{F1, F2};
    }

    /** Memulihkan secret dari F1, F2, dan cover C. */
    static int[][][] recover(int[][][] F1, int[][][] F2, int[][][] C) {
        int H = F1[0].length, W = F1[0][0].length;
        int[][][] R = new int[3][H][W];
        for (int c = 0; c < 3; c++)
            for (int y = 0; y < H; y++)
                for (int x = 0; x < W; x++) {
                    int Iq = F1[c][y][x] ^ C[c][y][x];
                    int Ir = F2[c][y][x] ^ C[c][y][x];
                    R[c][y][x] = Math.min(255, Iq * Q + Ir); // dibatasi 255 jika share rusak
                }
        return R;
    }

    // ================== 3. NOISE SALT-AND-PEPPER ==================

    /** Piksel menjadi 0 jika r < d/2, menjadi 255 jika r < d, selain itu tetap. */
    static int[][][] saltPepper(int[][][] img, double d, long seed) {
        Random rnd = new Random(seed);
        int H = img[0].length, W = img[0][0].length;
        int[][][] out = new int[3][H][W];
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                double r = rnd.nextDouble();
                for (int c = 0; c < 3; c++)
                    out[c][y][x] = r < d / 2 ? 0 : r < d ? 255 : img[c][y][x];
            }
        return out;
    }

    // ================== 4. METRIK: MSE, PSNR, SSIM ==================

    static double mse(int[][][] A, int[][][] B) {
        double sum = 0;
        long n = 0;
        for (int c = 0; c < 3; c++)
            for (int y = 0; y < A[0].length; y++)
                for (int x = 0; x < A[0][0].length; x++) {
                    double e = A[c][y][x] - B[c][y][x];
                    sum += e * e;
                    n++;
                }
        return sum / n;
    }

    static double psnr(double mse) {
        return mse == 0 ? Double.POSITIVE_INFINITY : 10 * Math.log10(255.0 * 255.0 / mse);
    }

    /** SSIM jendela 8x8 (geser 4 piksel), dirata-rata untuk semua jendela dan 3 channel. */
    static double ssim(int[][][] A, int[][][] B) {
        final double C1 = Math.pow(0.01 * 255, 2), C2 = Math.pow(0.03 * 255, 2);
        final int win = 8, step = 4, n = win * win;
        double total = 0;
        long count = 0;
        for (int c = 0; c < 3; c++)
            for (int y = 0; y + win <= A[0].length; y += step)
                for (int x = 0; x + win <= A[0][0].length; x += step) {
                    double ma = 0, mb = 0, va = 0, vb = 0, cov = 0;
                    for (int j = 0; j < win; j++)
                        for (int i = 0; i < win; i++) {
                            ma += A[c][y + j][x + i];
                            mb += B[c][y + j][x + i];
                        }
                    ma /= n;
                    mb /= n;
                    for (int j = 0; j < win; j++)
                        for (int i = 0; i < win; i++) {
                            double da = A[c][y + j][x + i] - ma, db = B[c][y + j][x + i] - mb;
                            va += da * da;
                            vb += db * db;
                            cov += da * db;
                        }
                    va /= n - 1;
                    vb /= n - 1;
                    cov /= n - 1;
                    total += ((2 * ma * mb + C1) * (2 * cov + C2))
                           / ((ma * ma + mb * mb + C1) * (va + vb + C2));
                    count++;
                }
        return total / count;
    }

    static String fmt(double v) {
        return Double.isInfinite(v) ? "inf" : String.format("%.4f", v);
    }

    // ================== 5. MAIN ==================

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("Pakai: java FriendlySecretSharing <secret> <cover>");
            return;
        }
        new File(OUT).mkdirs();
        int[][][] I = readRGB(args[0], -1, -1);
        int H = I[0].length, W = I[0][0].length;
        int[][][] C = readRGB(args[1], W, H);

        // Pembuatan share dan pemulihan tanpa noise
        int[][][][] F = makeShares(I, C);
        int[][][] R = recover(F[0], F[1], C);
        writeRGB(F[0], OUT + "F1.png");
        writeRGB(F[1], OUT + "F2.png");
        writeRGB(R, OUT + "recovered.png");

        System.out.println("Ukuran gambar: " + W + " x " + H + ", Q = " + Q);
        System.out.println();
        System.out.println("Density\tMSE\t\tPSNR (dB)\tSSIM");
        double m = mse(I, R);
        System.out.println("0.00\t" + fmt(m) + "\t\t" + fmt(psnr(m)) + "\t\t" + fmt(ssim(I, R)));

        // Pengujian noise salt-and-pepper pada F1 dan F2
        for (double d : DENSITY) {
            int[][][] F1n = saltPepper(F[0], d, 1);
            int[][][] F2n = saltPepper(F[1], d, 2);
            int[][][] Rn = recover(F1n, F2n, C);
            String tag = String.format("%.2f", d);
            writeRGB(F1n, OUT + "F1_noise_" + tag + ".png");
            writeRGB(F2n, OUT + "F2_noise_" + tag + ".png");
            writeRGB(Rn, OUT + "recovered_noise_" + tag + ".png");
            m = mse(I, Rn);
            System.out.println(tag + "\t" + fmt(m) + "\t" + fmt(psnr(m)) + "\t\t" + fmt(ssim(I, Rn)));
        }
        System.out.println();
        System.out.println("Semua gambar hasil tersimpan di folder " + OUT);
    }
}