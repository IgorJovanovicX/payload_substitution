package com.example.vcam;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.Arrays;

import de.robv.android.xposed.XposedBridge;

/**
 * Loads 2 JPEG frames from disk, decodes to NV21, and provides pre-allocated
 * direct ByteBuffers (Y, U, V planes) for injection into NativeImageProcessor.convertYuv420ToNv21().
 *
 * Frame 0 = "photo" (~1 second earlier), Frame 1 = "controlPhoto" (latest).
 * Two different frames are needed to simulate liveness (slight movement between them).
 */
public class IadFrameInjector {
    private static final String TAG = "Logitech C920";

    private final int width;
    private final int height;
    private boolean ready = false;

    // Pre-allocated direct ByteBuffers for each frame's Y, U, V planes
    // Index 0 = frame0, Index 1 = frame1
    private final ByteBuffer[] yBuffers = new ByteBuffer[2];
    private final ByteBuffer[] uBuffers = new ByteBuffer[2];
    private final ByteBuffer[] vBuffers = new ByteBuffer[2];

    // Full NV21 byte arrays for YuvImage construction
    private final byte[][] nv21Arrays = new byte[2][];

    /**
     * @param framesDir  Directory containing JPEG frames (e.g. /frames/)
     * @param width      Target width (1080)
     * @param height     Target height (1920)
     */
    public IadFrameInjector(String framesDir, int width, int height) {
        this.width = width;
        this.height = height;

        File dir = new File(framesDir);
        if (!dir.exists() || !dir.isDirectory()) {
            XposedBridge.log(TAG + ": [IAD-INJ] Directory not found: " + framesDir);
            return;
        }

        File[] files = dir.listFiles((d, name) -> name.endsWith(".jpg"));
        if (files == null || files.length < 2) {
            XposedBridge.log(TAG + ": [IAD-INJ] Need at least 2 JPEG files, found: " +
                    (files == null ? 0 : files.length));
            return;
        }
        Arrays.sort(files);

        // Load frame 0 (photo, ~1s earlier) and frame 1 (controlPhoto, latest)
        // Use frame_0001 and frame_0030 (~1 second apart at 30fps)
        File file0 = files[0];
        File file1 = files.length > 29 ? files[29] : files[files.length - 1];

        XposedBridge.log(TAG + ": [IAD-INJ] Loading frame0: " + file0.getName() +
                ", frame1: " + file1.getName());

        boolean ok0 = loadFrame(file0, 0);
        boolean ok1 = loadFrame(file1, 1);

        if (ok0 && ok1) {
            ready = true;
            XposedBridge.log(TAG + ": [IAD-INJ] Ready. 2 frames loaded as " + width + "x" + height +
                    " Y=" + yBuffers[0].capacity() + " U=" + uBuffers[0].capacity() +
                    " V=" + vBuffers[0].capacity());
        } else {
            XposedBridge.log(TAG + ": [IAD-INJ] Failed to load frames. ok0=" + ok0 + " ok1=" + ok1);
        }
    }

    private boolean loadFrame(File jpegFile, int index) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp = BitmapFactory.decodeFile(jpegFile.getAbsolutePath(), opts);
            if (bmp == null) {
                XposedBridge.log(TAG + ": [IAD-INJ] Failed to decode: " + jpegFile.getName());
                return false;
            }

            // Rotate landscape -> portrait if needed
            if (bmp.getWidth() > bmp.getHeight() && height > width) {
                Matrix matrix = new Matrix();
                matrix.postRotate(90);
                Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), matrix, true);
                bmp.recycle();
                bmp = rotated;
            }

            // Scale to target dimensions
            if (bmp.getWidth() != width || bmp.getHeight() != height) {
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, width, height, true);
                bmp.recycle();
                bmp = scaled;
            }

            // Convert to NV21
            int[] argb = new int[width * height];
            bmp.getPixels(argb, 0, width, 0, 0, width, height);
            bmp.recycle();

            byte[] nv21 = new byte[width * height * 3 / 2];
            argbToNv21(argb, nv21, width, height);

            // Store full NV21 for YuvImage construction
            nv21Arrays[index] = nv21;

            // Split NV21 into planar Y, U, V and copy into direct ByteBuffers
            int ySize = width * height;
            int uvSize = ySize / 4;  // number of U (or V) samples

            // Y plane: first ySize bytes of NV21
            yBuffers[index] = ByteBuffer.allocateDirect(ySize);
            yBuffers[index].put(nv21, 0, ySize);
            yBuffers[index].flip();

            // NV21 after Y: [V0 U0 V1 U1 V2 U2 ...]
            // De-interleave into separate U and V planes
            byte[] uPlane = new byte[uvSize];
            byte[] vPlane = new byte[uvSize];
            for (int i = 0; i < uvSize; i++) {
                vPlane[i] = nv21[ySize + i * 2];
                uPlane[i] = nv21[ySize + i * 2 + 1];
            }

            uBuffers[index] = ByteBuffer.allocateDirect(uvSize);
            uBuffers[index].put(uPlane);
            uBuffers[index].flip();

            vBuffers[index] = ByteBuffer.allocateDirect(uvSize);
            vBuffers[index].put(vPlane);
            vBuffers[index].flip();

            XposedBridge.log(TAG + ": [IAD-INJ] Frame " + index + " loaded: " +
                    jpegFile.getName() + " -> " + width + "x" + height + " NV21");
            return true;
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": [IAD-INJ] Error loading frame " + index + ": " + t);
            return false;
        }
    }

    public boolean isReady() {
        return ready;
    }

    /**
     * Returns {Y, U, V} direct ByteBuffers for the given frame index (0 or 1).
     * Resets buffer positions to 0 before returning.
     */
    public ByteBuffer[] getYuvBuffers(int frameIndex) {
        int idx = frameIndex % 2;
        yBuffers[idx].position(0);
        uBuffers[idx].position(0);
        vBuffers[idx].position(0);
        return new ByteBuffer[]{yBuffers[idx], uBuffers[idx], vBuffers[idx]};
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }

    /** Returns the full NV21 byte array for the given frame (for YuvImage construction). */
    public byte[] getNv21Bytes(int frameIndex) {
        return nv21Arrays[frameIndex % 2];
    }

    private static void argbToNv21(int[] argb, byte[] nv21, int w, int h) {
        int yIndex = 0;
        int uvIndex = w * h;
        for (int row = 0; row < h; row++) {
            for (int col = 0; col < w; col++) {
                int pixel = argb[row * w + col];
                int r = (pixel >> 16) & 0xFF;
                int g = (pixel >> 8) & 0xFF;
                int b = pixel & 0xFF;

                int y = ((66 * r + 129 * g + 25 * b + 128) >> 8) + 16;
                nv21[yIndex++] = (byte) Math.max(0, Math.min(255, y));

                if (row % 2 == 0 && col % 2 == 0) {
                    int v = ((112 * r - 94 * g - 18 * b + 128) >> 8) + 128;
                    int u = ((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128;
                    nv21[uvIndex++] = (byte) Math.max(0, Math.min(255, v));
                    nv21[uvIndex++] = (byte) Math.max(0, Math.min(255, u));
                }
            }
        }
    }
}
