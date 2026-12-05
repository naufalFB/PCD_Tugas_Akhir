import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

public class FriendlySecretSharing {

    static int Q = 16;   

    // 1. BACA & SIMPAN GAMBAR 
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

    static void writeRGB(int[][][] px, String path) throws Exception {
        int H = px[0].length, W = px[0][0].length;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++)
                img.setRGB(x, y, (px[0][y][x] << 16) | (px[1][y][x] << 8) | px[2][y][x]);
        ImageIO.write(img, "png", new File(path));
    }

    // 2. FRIENDLY SECRET SHARING 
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

    // 3. NOISE SALT-AND-PEPPER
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

    // 4. METRIK: MSE, PSNR, SSIM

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
        if (mse == 0)
            return Double.POSITIVE_INFINITY;
        else
            return 10 * Math.log10(255.0 * 255.0 / mse);
    }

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
        if (Double.isInfinite(v))
            return "inf";
        else
            return String.format("%.4f", v);
    }

    // 5. MAIN

    public static void main(String[] args) throws Exception {
        int[] qList = {2, 4, 8, 16, 32, 64, 128};
        double[] density = {0.00, 0.01, 0.05, 0.10, 0.20, 0.50};
        if (args.length < 2) {
            System.out.println("Pakai: java FriendlySecretSharing <secret> <cover>");
            return;
        }
        int[][][] I = readRGB(args[0], -1, -1);
        int H = I[0].length, W = I[0][0].length;
        int[][][] C = readRGB(args[1], W, H);
        System.out.println("Ukuran gambar: " + W + " x " + H);

        // TABEL 1: kemiripan share dengan cover untuk setiap Q
        System.out.println();
        System.out.println("TABEL 1 - Kemiripan share dengan cover");
        System.out.println("Q\tPSNR(C,F1)\tSSIM(C,F1)\tPSNR(C,F2)\tSSIM(C,F2)");
        for (int q : qList) {
            Q = q;
            int[][][][] F = makeShares(I, C);
            System.out.println(q + "\t" + fmt(psnr(mse(C, F[0]))) + "\t\t" + fmt(ssim(C, F[0]))
                    + "\t\t" + fmt(psnr(mse(C, F[1]))) + "\t\t" + fmt(ssim(C, F[1])));
        }

        // Pengujian noise salt-and-pepper untuk setiap Q, hasilnya disimpan dulu
        double[][] psnrTabel = new double[qList.length][density.length];
        double[][] ssimTabel = new double[qList.length][density.length];
        for (int i = 0; i < qList.length; i++) {
            Q = qList[i];
            int[][][][] F = makeShares(I, C);
            for (int j = 0; j < density.length; j++) {
                int[][][] F1n = saltPepper(F[0], density[j], 1);
                int[][][] F2n = saltPepper(F[1], density[j], 2);
                int[][][] Rn = recover(F1n, F2n, C);
                psnrTabel[i][j] = psnr(mse(I, Rn));
                ssimTabel[i][j] = ssim(I, Rn);
            }
        }

        // TABEL 2: PSNR hasil pemulihan (baris = Q, kolom = density)
        System.out.println();
        System.out.println("TABEL 2 - PSNR (dB) citra hasil pemulihan");
        System.out.print("Q");
        for (double d : density) System.out.print("\t" + String.format("%.2f", d));
        System.out.println();
        for (int i = 0; i < qList.length; i++) {
            System.out.print(qList[i]);
            for (int j = 0; j < density.length; j++) System.out.print("\t" + fmt(psnrTabel[i][j]));
            System.out.println();
        }

        // TABEL 3: SSIM hasil pemulihan (baris = Q, kolom = density)
        System.out.println();
        System.out.println("TABEL 3 - SSIM citra hasil pemulihan");
        System.out.print("Q");
        for (double d : density) System.out.print("\t" + String.format("%.2f", d));
        System.out.println();
        for (int i = 0; i < qList.length; i++) {
            System.out.print(qList[i]);
            for (int j = 0; j < density.length; j++) System.out.print("\t" + fmt(ssimTabel[i][j]));
            System.out.println();
        }
        System.out.println();
    }
}