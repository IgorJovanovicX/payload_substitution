package com.example.vcam;

import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.nio.ByteBuffer;
import java.util.Random;

import de.robv.android.xposed.XposedBridge;

/**
 * One-shot video decoder that extracts NV21 frames directly from MediaCodec's YUV output.
 * No JPEG, no Bitmap, no RGB conversion — pure YUV → NV21.
 *
 * The video is decoded WITHOUT a Surface (so we get access to raw Image data).
 * Frames are rotated 90° CW if needed (landscape video → portrait NV21).
 * Results are saved to disk as video_nv21_N.nv21 files.
 */
public class VideoNv21Extractor {
    private static final String TAG = "Logitech C920";
    private static final long TIMEOUT_US = 10000;

    // Lookup tables for full-range (0-255) → limited-range YUV conversion
    // Camera sensors produce limited-range; video codecs (yuvj420p) produce full-range
    private static final byte[] Y_LUT = new byte[256];   // Y: 16-235
    private static final byte[] UV_LUT = new byte[256];  // UV: 16-240
    static {
        for (int i = 0; i < 256; i++) {
            Y_LUT[i]  = (byte) Math.min(235, Math.max(16, (i * 219 + 128) / 255 + 16));
            UV_LUT[i] = (byte) Math.min(240, Math.max(16, (i * 224 + 128) / 255 + 16));
        }
    }

    /**
     * Extract NV21 frames from a video file and save to disk.
     * Auto-detects rotation from video metadata and applies the correct rotation
     * to produce portrait (1080x1920) output.
     *
     * @param videoPath   Path to the video file
     * @param outputDir   Directory to save NV21 files (e.g., .../frames/)
     * @param maxFrames   Maximum number of frames to extract
     * @return true if extraction succeeded
     */
    public static boolean extract(String videoPath, String outputDir, int maxFrames) {
        MediaExtractor extractor = null;
        MediaCodec decoder = null;

        try {
            File videoFile = new File(videoPath);
            if (!videoFile.exists()) {
                XposedBridge.log(TAG + ": [NV21-EXT] Video file not found: " + videoPath);
                return false;
            }

            extractor = new MediaExtractor();
            extractor.setDataSource(videoPath);

            // Find video track
            int trackIndex = -1;
            MediaFormat mediaFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    trackIndex = i;
                    mediaFormat = fmt;
                    break;
                }
            }
            if (trackIndex < 0) {
                XposedBridge.log(TAG + ": [NV21-EXT] No video track found");
                return false;
            }

            extractor.selectTrack(trackIndex);
            String mime = mediaFormat.getString(MediaFormat.KEY_MIME);
            int videoWidth = mediaFormat.getInteger(MediaFormat.KEY_WIDTH);
            int videoHeight = mediaFormat.getInteger(MediaFormat.KEY_HEIGHT);

            // Auto-detect rotation from video metadata
            int rotation = 0;
            if (mediaFormat.containsKey("rotation-degrees")) {
                rotation = mediaFormat.getInteger("rotation-degrees");
            }

            XposedBridge.log(TAG + ": [NV21-EXT] Video: " + videoWidth + "x" + videoHeight +
                    " mime=" + mime + " rotation=" + rotation);

            // Configure decoder WITHOUT a Surface — this gives us access to raw Image
            decoder = MediaCodec.createDecoderByType(mime);
            mediaFormat.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            decoder.configure(mediaFormat, null, null, 0);  // NO SURFACE
            decoder.start();

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            int frameCount = 0;
            int outputWidth, outputHeight;

            // Determine if rotation swaps dimensions
            boolean needsRotation = (rotation == 90 || rotation == 270);

            if (needsRotation) {
                outputWidth = videoHeight;   // 1080
                outputHeight = videoWidth;   // 1920
            } else {
                outputWidth = videoWidth;
                outputHeight = videoHeight;
            }

            // Ensure output directory exists
            new File(outputDir).mkdirs();

            // Spread frame extraction across the video for diversity
            // Get video duration to calculate frame spacing
            long durationUs = mediaFormat.containsKey(MediaFormat.KEY_DURATION) ?
                    mediaFormat.getLong(MediaFormat.KEY_DURATION) : 0;
            long frameIntervalUs = durationUs > 0 && maxFrames > 1 ?
                    durationUs / maxFrames : 0;
            int decodedCount = 0;
            int savedCount = 0;
            // We'll save every Nth frame to spread across the video
            // For 388 frames and maxFrames=30, save every ~13th frame
            int totalFramesEstimate = durationUs > 0 ? (int)(durationUs / 33444) : 300; // ~29.9fps
            int skipInterval = Math.max(1, totalFramesEstimate / maxFrames);

            XposedBridge.log(TAG + ": [NV21-EXT] Output: " + outputWidth + "x" + outputHeight +
                    " maxFrames=" + maxFrames + " skipInterval=" + skipInterval +
                    " duration=" + (durationUs / 1_000_000) + "s");

            while (savedCount < maxFrames) {
                // Feed input
                if (!inputDone) {
                    int inputId = decoder.dequeueInputBuffer(TIMEOUT_US);
                    if (inputId >= 0) {
                        ByteBuffer inputBuf = decoder.getInputBuffer(inputId);
                        int sampleSize = extractor.readSampleData(inputBuf, 0);
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inputId, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            long pts = extractor.getSampleTime();
                            decoder.queueInputBuffer(inputId, 0, sampleSize, pts, 0);
                            extractor.advance();
                        }
                    }
                }

                // Get output
                int outputId = decoder.dequeueOutputBuffer(info, TIMEOUT_US);
                if (outputId >= 0) {
                    if (info.size > 0) {
                        decodedCount++;

                        // Save every Nth frame for diversity
                        if ((decodedCount - 1) % skipInterval == 0 && savedCount < maxFrames) {
                            Image image = decoder.getOutputImage(outputId);
                            if (image != null) {
                                byte[] nv21 = imageToNv21(image);
                                image.close();

                                byte[] finalNv21;
                                if (needsRotation) {
                                    if (rotation == 270) {
                                        finalNv21 = rotateNv21CW270(nv21, videoWidth, videoHeight);
                                    } else {
                                        finalNv21 = rotateNv21CW90(nv21, videoWidth, videoHeight);
                                    }
                                } else {
                                    finalNv21 = nv21;
                                }

                                // Add Poisson noise to simulate camera sensor shot noise
                                addPoissonNoise(finalNv21, outputWidth, outputHeight);

                                // Save to disk
                                String filename = outputDir + "video_nv21_" + savedCount + ".nv21";
                                FileOutputStream fos = new FileOutputStream(filename);
                                fos.write(finalNv21);
                                fos.close();

                                if (savedCount < 3 || savedCount == maxFrames - 1) {
                                    XposedBridge.log(TAG + ": [NV21-EXT] Saved frame " + savedCount +
                                            " (decoded#" + decodedCount + "): " +
                                            outputWidth + "x" + outputHeight +
                                            " (" + finalNv21.length + " bytes)");
                                }
                                savedCount++;
                            }
                        }
                    }
                    decoder.releaseOutputBuffer(outputId, false);

                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break;
                    }
                } else if (outputId == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat newFormat = decoder.getOutputFormat();
                    XposedBridge.log(TAG + ": [NV21-EXT] Output format changed: " + newFormat);
                }
            }

            // Save dimensions file
            FileWriter fw = new FileWriter(outputDir + "video_nv21_dims.txt");
            fw.write(outputWidth + "x" + outputHeight);
            fw.close();

            XposedBridge.log(TAG + ": [NV21-EXT] Extraction complete: " + savedCount +
                    " frames saved (" + outputWidth + "x" + outputHeight + ")");
            return savedCount > 0;

        } catch (Throwable t) {
            XposedBridge.log(TAG + ": [NV21-EXT] Error: " + t);
            t.printStackTrace();
            return false;
        } finally {
            try {
                if (decoder != null) { decoder.stop(); decoder.release(); }
            } catch (Throwable ignored) {}
            try {
                if (extractor != null) { extractor.release(); }
            } catch (Throwable ignored) {}
        }
    }

    /**
     * Convert MediaCodec Image (YUV_420_888) to NV21 byte array.
     * This is a direct YUV → NV21 conversion with NO intermediate RGB step.
     */
    private static byte[] imageToNv21(Image image) {
        Rect crop = image.getCropRect();
        int width = crop.width();
        int height = crop.height();
        Image.Plane[] planes = image.getPlanes();

        int ySize = width * height;
        int uvSize = ySize / 2;  // NV21: VU interleaved = half of Y size
        byte[] nv21 = new byte[ySize + uvSize];

        // Y plane
        ByteBuffer yBuffer = planes[0].getBuffer();
        int yRowStride = planes[0].getRowStride();
        int yPixelStride = planes[0].getPixelStride(); // always 1 for Y

        // U plane (Cb)
        ByteBuffer uBuffer = planes[1].getBuffer();
        int uRowStride = planes[1].getRowStride();
        int uPixelStride = planes[1].getPixelStride();

        // V plane (Cr)
        ByteBuffer vBuffer = planes[2].getBuffer();
        int vRowStride = planes[2].getRowStride();
        int vPixelStride = planes[2].getPixelStride();

        // Copy Y plane
        if (yRowStride == width && yPixelStride == 1) {
            // Contiguous - fast copy
            yBuffer.position(crop.top * yRowStride + crop.left);
            yBuffer.get(nv21, 0, ySize);
        } else {
            // Row-by-row copy
            for (int row = 0; row < height; row++) {
                yBuffer.position((crop.top + row) * yRowStride + crop.left * yPixelStride);
                for (int col = 0; col < width; col++) {
                    nv21[row * width + col] = yBuffer.get();
                    if (col < width - 1 && yPixelStride > 1) {
                        yBuffer.position(yBuffer.position() + yPixelStride - 1);
                    }
                }
            }
        }

        // Copy UV planes into NV21 interleaved format: V, U, V, U, ...
        int uvWidth = width / 2;
        int uvHeight = height / 2;

        // Check if UV planes are already interleaved (common on many devices)
        // When pixelStride == 2 and V/U buffers overlap, they may already be NV21/NV12
        if (uPixelStride == 2 && vPixelStride == 2) {
            // Check if V and U buffers are interleaved as NV21 (V first)
            // NV21: VUVUVU... (V at even positions, U at odd positions)
            // The V buffer starts at the V position, U buffer at U position
            // If vBuffer.position is one byte before uBuffer, it's NV21 layout
            
            // Fast path: read directly from V buffer which contains interleaved VU
            for (int row = 0; row < uvHeight; row++) {
                int srcOffset = (crop.top / 2 + row) * vRowStride + (crop.left / 2) * vPixelStride;
                int dstOffset = ySize + row * width;  // width bytes per row in NV21 UV section
                // Read width bytes (VU pairs) directly
                for (int col = 0; col < uvWidth; col++) {
                    vBuffer.position(srcOffset + col * vPixelStride);
                    nv21[dstOffset + col * 2] = vBuffer.get();  // V
                    uBuffer.position((crop.top / 2 + row) * uRowStride + (crop.left / 2 + col) * uPixelStride);
                    nv21[dstOffset + col * 2 + 1] = uBuffer.get();  // U
                }
            }
        } else {
            // Generic path: read U and V separately and interleave
            for (int row = 0; row < uvHeight; row++) {
                for (int col = 0; col < uvWidth; col++) {
                    int uvDstOffset = ySize + row * width + col * 2;
                    // V (Cr) first in NV21
                    vBuffer.position((crop.top / 2 + row) * vRowStride + (crop.left / 2 + col) * vPixelStride);
                    nv21[uvDstOffset] = vBuffer.get();
                    // U (Cb) second
                    uBuffer.position((crop.top / 2 + row) * uRowStride + (crop.left / 2 + col) * uPixelStride);
                    nv21[uvDstOffset + 1] = uBuffer.get();
                }
            }
        }

        return nv21;
    }

    /**
     * Rotate NV21 data 90° clockwise.
     * Input:  srcWidth x srcHeight (landscape, e.g., 1920x1080)
     * Output: srcHeight x srcWidth (portrait, e.g., 1080x1920)
     */
    private static byte[] rotateNv21CW90(byte[] src, int srcWidth, int srcHeight) {
        int dstWidth = srcHeight;   // 1080
        int dstHeight = srcWidth;   // 1920

        int ySize = dstWidth * dstHeight;
        byte[] dst = new byte[ySize * 3 / 2];

        // Rotate Y plane
        // For 90° CW: dst[x, y] = src[srcHeight - 1 - y, x]
        // dst[dstRow * dstWidth + dstCol] = src[(srcHeight - 1 - dstCol) * srcWidth + dstRow]
        for (int dstRow = 0; dstRow < dstHeight; dstRow++) {
            for (int dstCol = 0; dstCol < dstWidth; dstCol++) {
                int srcRow = srcHeight - 1 - dstCol;
                int srcCol = dstRow;
                dst[dstRow * dstWidth + dstCol] = src[srcRow * srcWidth + srcCol];
            }
        }

        // Rotate UV plane (NV21: VU interleaved, 2x2 subsampling)
        int srcUvWidth = srcWidth / 2;
        int srcUvHeight = srcHeight / 2;
        int dstUvWidth = dstWidth / 2;    // 540
        int dstUvHeight = dstHeight / 2;  // 960

        int srcYSize = srcWidth * srcHeight;

        for (int dstUvRow = 0; dstUvRow < dstUvHeight; dstUvRow++) {
            for (int dstUvCol = 0; dstUvCol < dstUvWidth; dstUvCol++) {
                int srcUvRow = srcUvHeight - 1 - dstUvCol;
                int srcUvCol = dstUvRow;

                int srcIdx = srcYSize + (srcUvRow * srcUvWidth + srcUvCol) * 2;
                int dstIdx = ySize + (dstUvRow * dstUvWidth + dstUvCol) * 2;

                dst[dstIdx] = src[srcIdx];       // V
                dst[dstIdx + 1] = src[srcIdx + 1]; // U
            }
        }

        return dst;
    }

    /**
     * Rotate NV21 data 270° clockwise (= 90° counter-clockwise).
     * Input:  srcWidth x srcHeight (landscape, e.g., 1920x1080)
     * Output: srcHeight x srcWidth (portrait, e.g., 1080x1920)
     */
    private static byte[] rotateNv21CW270(byte[] src, int srcWidth, int srcHeight) {
        int dstWidth = srcHeight;   // 1080
        int dstHeight = srcWidth;   // 1920

        int ySize = dstWidth * dstHeight;
        byte[] dst = new byte[ySize * 3 / 2];

        // Rotate Y plane
        // For 270° CW: dst[x, y] = src[y, srcWidth - 1 - x]
        for (int dstRow = 0; dstRow < dstHeight; dstRow++) {
            for (int dstCol = 0; dstCol < dstWidth; dstCol++) {
                int srcRow = dstCol;
                int srcCol = srcWidth - 1 - dstRow;
                dst[dstRow * dstWidth + dstCol] = src[srcRow * srcWidth + srcCol];
            }
        }

        // Rotate UV plane (NV21: VU interleaved, 2x2 subsampling)
        int srcUvWidth = srcWidth / 2;
        int srcUvHeight = srcHeight / 2;
        int dstUvWidth = dstWidth / 2;
        int dstUvHeight = dstHeight / 2;

        int srcYSize = srcWidth * srcHeight;

        for (int dstUvRow = 0; dstUvRow < dstUvHeight; dstUvRow++) {
            for (int dstUvCol = 0; dstUvCol < dstUvWidth; dstUvCol++) {
                int srcUvRow = dstUvCol;
                int srcUvCol = srcUvWidth - 1 - dstUvRow;

                int srcIdx = srcYSize + (srcUvRow * srcUvWidth + srcUvCol) * 2;
                int dstIdx = ySize + (dstUvRow * dstUvWidth + dstUvCol) * 2;

                dst[dstIdx] = src[srcIdx];       // V
                dst[dstIdx + 1] = src[srcIdx + 1]; // U
            }
        }

        return dst;
    }

    /**
     * Add Poisson noise to NV21 data to simulate camera sensor photon shot noise.
     * Matches Python: np.random.poisson(pixel * scale) / scale with scale=1.0
     * Each pixel gets independent noise — variance equals pixel intensity.
     * Modifies the array in-place.
     */
    private static void addPoissonNoise(byte[] nv21, int width, int height) {
        Random rng = new Random();
        int totalBytes = nv21.length;  // Y + UV = width*height * 3/2

        for (int i = 0; i < totalBytes; i++) {
            int pixelVal = nv21[i] & 0xFF;
            int noisy = poissonSample(rng, pixelVal);
            nv21[i] = (byte) Math.min(255, Math.max(0, noisy));
        }
    }

    /**
     * Generate a Poisson-distributed random sample using Knuth's algorithm.
     * For lambda <= 30, uses the direct multiplication method.
     * For lambda > 30, uses Gaussian approximation (Poisson ~ Normal(lambda, sqrt(lambda))).
     */
    private static int poissonSample(Random rng, int lambda) {
        if (lambda == 0) return 0;

        if (lambda <= 30) {
            // Knuth's algorithm
            double L = Math.exp(-lambda);
            int k = 0;
            double p = 1.0;
            do {
                k++;
                p *= rng.nextDouble();
            } while (p > L);
            return k - 1;
        } else {
            // Gaussian approximation for large lambda
            double result = lambda + Math.sqrt(lambda) * rng.nextGaussian();
            return Math.max(0, (int) Math.round(result));
        }
    }
}
