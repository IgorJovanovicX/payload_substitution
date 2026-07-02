package com.example.vcam;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import java.io.File;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.ArrayBlockingQueue;

import de.robv.android.xposed.XposedBridge;

/**
 * Loads JPEG frames from disk, decodes to NV21, applies real-time sensor noise.
 * Uses a background thread to pre-decode frames into a ring buffer for instant retrieval.
 */
public class JpegFrameProvider {
    private static final String TAG = "Logitech C920";
    private static final int RING_BUFFER_SIZE = 20;

    private File[] frameFiles;
    private int currentIndex = 0;
    private final int width;
    private final int height;

    // Background decode thread and ring buffer
    private final ArrayBlockingQueue<byte[]> ringBuffer = new ArrayBlockingQueue<>(RING_BUFFER_SIZE);
    private volatile boolean running = false;
    private Thread decodeThread;

    public JpegFrameProvider(String framesDir, int width, int height) {
        this.width = width;
        this.height = height;

        File dir = new File(framesDir);
        if (dir.exists() && dir.isDirectory()) {
            frameFiles = dir.listFiles((d, name) -> name.endsWith(".jpg"));
            if (frameFiles != null && frameFiles.length > 0) {
                Arrays.sort(frameFiles);
                XposedBridge.log(TAG + ": [JPEG] Loaded " + frameFiles.length + " frames from " + framesDir);
            } else {
                XposedBridge.log(TAG + ": [JPEG] No JPEG files found in " + framesDir);
                frameFiles = null;
            }
        } else {
            XposedBridge.log(TAG + ": [JPEG] Directory not found: " + framesDir);
            frameFiles = null;
        }

        // Start background decode thread
        if (isReady()) {
            startDecodeThread();
        }
    }

    public boolean isReady() {
        return frameFiles != null && frameFiles.length > 0;
    }

    private void startDecodeThread() {
        running = true;
        decodeThread = new Thread(() -> {
            Random noiseRng = new Random();
            int[] argbBuffer = new int[width * height];
            byte[] nv21Buffer = new byte[width * height * 3 / 2];

            XposedBridge.log(TAG + ": [JPEG] Background decode thread started (buffer=" + RING_BUFFER_SIZE + ")");

            while (running) {
                try {
                    // Decode next JPEG
                    File f = frameFiles[currentIndex];
                    currentIndex = (currentIndex + 1) % frameFiles.length;

                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);

                    if (bmp == null) continue;

                    // Rotate if JPEG is landscape but target is portrait (or vice versa)
                    boolean jpegIsLandscape = bmp.getWidth() > bmp.getHeight();
                    boolean targetIsPortrait = height > width;
                    if (jpegIsLandscape && targetIsPortrait) {
                        // Rotate 90° CW to convert landscape→portrait
                        Matrix matrix = new Matrix();
                        matrix.postRotate(90);
                        Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), matrix, true);
                        bmp.recycle();
                        bmp = rotated;
                    }

                    if (bmp.getWidth() != width || bmp.getHeight() != height) {
                        Bitmap scaled = Bitmap.createScaledBitmap(bmp, width, height, true);
                        bmp.recycle();
                        bmp = scaled;
                    }

                    bmp.getPixels(argbBuffer, 0, width, 0, 0, width, height);
                    bmp.recycle();

                    bitmapToNv21(argbBuffer, nv21Buffer, width, height);
                    addSensorNoise(nv21Buffer, width, height, noiseRng);

                    // Copy into a new array for the queue
                    byte[] frame = new byte[nv21Buffer.length];
                    System.arraycopy(nv21Buffer, 0, frame, 0, nv21Buffer.length);

                    // put() blocks if buffer is full — natural backpressure
                    ringBuffer.put(frame);
                } catch (InterruptedException e) {
                    break;
                } catch (Throwable t) {
                    // Skip bad frame, continue
                }
            }
            XposedBridge.log(TAG + ": [JPEG] Background decode thread stopped");
        }, "VCAM-JpegDecode");
        decodeThread.setDaemon(true);
        decodeThread.start();
    }

    /**
     * Get next pre-decoded frame instantly (non-blocking).
     * Returns null if no frame is ready yet.
     */
    public byte[] getNextFrame() {
        return ringBuffer.poll();
    }

    /**
     * Get next frame, waiting up to maxWaitMs if buffer is empty.
     */
    public byte[] getNextFrame(long maxWaitMs) {
        try {
            return ringBuffer.poll(maxWaitMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            return null;
        }
    }

    public void stop() {
        running = false;
        if (decodeThread != null) {
            decodeThread.interrupt();
        }
    }

    /**
     * Write JPEG-decoded NV21 data directly into the provided YUV plane buffers.
     */
    public synchronized boolean fillPlaneBuffers(
            java.nio.ByteBuffer yBuf, int yRowStride, int yPixelStride,
            java.nio.ByteBuffer uBuf, int uRowStride, int uPixelStride,
            java.nio.ByteBuffer vBuf, int vRowStride, int vPixelStride) {

        byte[] nv21 = getNextFrame();
        if (nv21 == null) return false;

        int ySize = width * height;

        // Write Y plane
        yBuf.clear();
        for (int row = 0; row < height; row++) {
            for (int col = 0; col < width; col++) {
                int pos = row * yRowStride + col * yPixelStride;
                if (pos < yBuf.capacity()) {
                    yBuf.position(pos);
                    yBuf.put(nv21[row * width + col]);
                }
            }
        }

        // Write UV planes from NV21 (V U V U ...)
        int uvHeight = height / 2;
        int uvWidth = width / 2;
        uBuf.clear();
        vBuf.clear();

        for (int row = 0; row < uvHeight; row++) {
            for (int col = 0; col < uvWidth; col++) {
                int nv21Pos = ySize + (row * uvWidth + col) * 2;
                byte vVal = nv21[nv21Pos];
                byte uVal = nv21[nv21Pos + 1];

                int pos = row * uRowStride + col * uPixelStride;
                if (pos < uBuf.capacity()) {
                    uBuf.position(pos);
                    uBuf.put(uVal);
                }
                if (pos < vBuf.capacity()) {
                    vBuf.position(pos);
                    vBuf.put(vVal);
                }
            }
        }

        return true;
    }

    private static void bitmapToNv21(int[] argb, byte[] nv21, int w, int h) {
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

    private static void addSensorNoise(byte[] nv21, int w, int h, Random rng) {
        int ySize = w * h;
        for (int i = 0; i < ySize; i++) {
            int val = (nv21[i] & 0xFF) + (int)(rng.nextGaussian() * 4.0);
            nv21[i] = (byte) Math.max(0, Math.min(255, val));
        }
        for (int i = ySize; i < nv21.length; i++) {
            int val = (nv21[i] & 0xFF) + (int)(rng.nextGaussian() * 2.0);
            nv21[i] = (byte) Math.max(0, Math.min(255, val));
        }
    }
}
