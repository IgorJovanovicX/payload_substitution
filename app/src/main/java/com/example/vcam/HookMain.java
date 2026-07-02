package com.example.vcam;


import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.InputConfiguration;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Executor;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class HookMain implements IXposedHookLoadPackage {
    public static Surface mSurface;
    public static SurfaceTexture mSurfacetexture;
    public static MediaPlayer mMediaPlayer;
    public static SurfaceTexture fake_SurfaceTexture;
    public static Camera origin_preview_camera;

    public static Camera camera_onPreviewFrame;
    public static Camera start_preview_camera;
    public static volatile byte[] data_buffer = {0};
    public static byte[] input;
    public static int mhight;
    public static int mwidth;
    public static boolean is_someone_playing;
    public static boolean is_hooked;
    public static VideoToFrames hw_decode_obj;
    public static VideoToFrames c2_hw_decode_obj;
    public static VideoToFrames c2_hw_decode_obj_1;
    // Dedicated decoder for late-created analysis ImageReaders (480x640)
    public static VideoToFrames analysisDecoder;
    public static Surface analysisReaderSurface;
    // JPEG frame provider for codec-artifact-free injection
    public static JpegFrameProvider jpegFrameProvider;
    // IAD native NV21 injection
    public static IadFrameInjector iadFrameInjector;
    private static int iadConvertCallCount = 0;
    private static Method iadConvertMethod = null;
    private static Method iadFreeMethod = null;
    // Flag: is IAD injection active? (virtual.mp4 present)
    public static volatile boolean iadHookActive = false;
    // NV21 recording/replay
    private static final int MAX_RECORD_FRAMES = 30;
    private static int nv21RecordCount = 0;
    private static byte[][] recordedNv21Frames = null;
    private static int recordedNv21Width = 0;
    private static int recordedNv21Height = 0;
    private static int recordedNv21FrameCount = 0;
    // Video-extracted NV21 (direct from MediaCodec, no JPEG/RGB)
    private static byte[][] videoNv21Frames = null;
    private static int videoNv21Width = 0;
    private static int videoNv21Height = 0;
    private static int videoNv21FrameCount = 0;
    private static volatile boolean videoNv21Extracting = false;
    // Synth NV21 frames (pre-generated with Poisson noise on PC, no codec on device)
    private static byte[][] synthNv21Frames = null;
    private static int synthNv21Width = 0;
    private static int synthNv21Height = 0;
    private static int synthNv21FrameCount = 0;
    public static SurfaceTexture c1_fake_texture;
    public static Surface c1_fake_surface;
    public static SurfaceHolder ori_holder;
    public static MediaPlayer mplayer1;
    public static Camera mcamera1;
    public int imageReaderFormat = 0;
    public static boolean is_first_hook_build = true;

    public static int onemhight;
    public static int onemwidth;
    public static Class camera_callback_calss;

    public static String video_path = "/storage/emulated/0/Android/data/com.daon.fido.sdk.sample.kt/files/Camera1/";

    // QR Code Bypass variable
    private static Activity qrCaptureActivity;

    // Camera reinitialization debounce (prevent rapid reinitializations)
    private static long lastReinitializationTime = 0;
    private static final long REINIT_DEBOUNCE_MS = 500; // 500ms minimum between reinitializations

    // ========== Phase Detection & Video Segmentation ==========
    // Phase tracking for multi-step document capture
    public static final String PHASE_UNKNOWN = "UNKNOWN";
    public static final String PHASE_QR = "QR";
    public static final String PHASE_FRONT = "FRONT";
    public static final String PHASE_BACK = "BACK";
    public static String currentCapturePhase = PHASE_UNKNOWN;
    private static String lastDetectedActivityName = "";
    
    // Video segment boundaries (in microseconds)
    public static final long FRONT_SEGMENT_START_US = 0;
    public static final long FRONT_SEGMENT_END_US = 13_000_000;  // 13 seconds
    public static final long BACK_SEGMENT_START_US = 13_000_000; // 13 seconds  
    public static final long BACK_SEGMENT_END_US = 26_000_000;   // 26 seconds
    
    // Current segment boundaries (updated based on phase)
    public static long currentSegmentStart = FRONT_SEGMENT_START_US;
    public static long currentSegmentEnd = FRONT_SEGMENT_END_US;
    
    // Fallback: Camera session counter for phase detection
    public static int cameraSessionCount = 0;
    public static long lastCameraOpenTime = 0;
    public static String lastCameraId = ""; // Track camera ID to detect switches
    public static long lastSessionChangeTime = 0; // Track when session actually changed
    private static final long MIN_SESSION_DURATION_MS = 5000; // Minimum 5 seconds between phase changes

    public static Surface c2_preview_Surfcae;
    public static Surface c2_preview_Surfcae_1;
    public static Surface c2_reader_Surfcae;
    public static Surface c2_reader_Surfcae_1;
    public static MediaPlayer c2_player;
    public static MediaPlayer c2_player_1;
    public static Surface c2_virtual_surface;
    public static SurfaceTexture c2_virtual_surfaceTexture;
    public boolean need_recreate;
    public static CameraDevice.StateCallback c2_state_cb;
    public static CaptureRequest.Builder c2_builder;
    public static SessionConfiguration fake_sessionConfiguration;
    public static SessionConfiguration sessionConfiguration;
    public static OutputConfiguration outputConfiguration;
    public boolean need_to_show_toast = true;

    public int c2_ori_width = 1280;
    public int c2_ori_height = 720;

    // Per-ImageReader format/resolution tracking: Surface -> [format, width, height]
    // format 256 = JPEG, format 35 = YUV_420_888
    public static HashMap<Surface, int[]> imageReaderSurfaceInfo = new HashMap<>();

    public static Class c2_state_callback;
    public Context toast_content;

    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) throws Exception {
        // Setup phase detection hooks (activity logging, UI text analysis, etc.)
        setupPhaseDetectionHooks(lpparam);

        // ==================== DIAGNOSTIC: IAD Payload Interception ====================
        if (lpparam.packageName.equals("com.daon.fido.sdk.sample.kt")) {

            final String DIAG_PATH = "/storage/emulated/0/Android/data/com.daon.fido.sdk.sample.kt/files/Camera1/diag/";
            XposedBridge.log("Logitech C920: [DIAG] Installing diagnostic payload interception hooks");

            // Ensure diag directory exists
            new File(DIAG_PATH).mkdirs();

            // ===== CLASS NAME DISCOVERY =====
            // F6.I0, F6.u, F6.W0 all fail with ClassNotFoundException via Class.forName
            // Strategy: try multiple approaches, dump ALL dex classes, capture stack traces
            Class<?> i0Class = null;
            Class<?> uClass = null;
            Class<?> w0Class = null;

            // Approach 1: Try loadClass (different path than Class.forName)
            String[] targetNames = {"F6.I0", "F6.u", "F6.W0"};
            for (String name : targetNames) {
                try {
                    Class<?> c = lpparam.classLoader.loadClass(name);
                    XposedBridge.log("Logitech C920: [DIAG] loadClass SUCCESS: " + name + " -> " + c.getName());
                    if (name.equals("F6.I0")) i0Class = c;
                    else if (name.equals("F6.u")) uClass = c;
                    else if (name.equals("F6.W0")) w0Class = c;
                } catch (Throwable t) {
                    XposedBridge.log("Logitech C920: [DIAG] loadClass FAILED: " + name + " -> " + t.getClass().getSimpleName() + ": " + t.getMessage());
                }
            }

            // Approach 2: DEX enumeration - dump ALL classes to file (no filters)
            try {
                Object pathList = XposedHelpers.getObjectField(lpparam.classLoader, "pathList");
                Object[] dexElements = (Object[]) XposedHelpers.getObjectField(pathList, "dexElements");
                StringBuilder allClasses = new StringBuilder();
                int totalCount = 0;
                int f6Count = 0;
                for (Object element : dexElements) {
                    Object dexFile = XposedHelpers.getObjectField(element, "dexFile");
                    if (dexFile == null) continue;
                    java.util.Enumeration<?> entries = (java.util.Enumeration<?>) XposedHelpers.callMethod(dexFile, "entries");
                    while (entries.hasMoreElements()) {
                        String className = (String) entries.nextElement();
                        totalCount++;
                        // Log first 20 chars of every class starting with F6 or containing "I0" / "W0" / "idrnd"
                        if (className.startsWith("F6") || className.contains("I0") || className.contains("W0") || className.contains("idrnd")) {
                            allClasses.append(className).append("\n");
                            f6Count++;
                            if (f6Count <= 50) {
                                XposedBridge.log("Logitech C920: [DIAG-ENUM] " + className);
                            }
                        }
                    }
                }
                allClasses.insert(0, "Total classes: " + totalCount + ", Matching: " + f6Count + "\n\n");
                writeFile(DIAG_PATH + "class_enum.txt", allClasses.toString());
                XposedBridge.log("Logitech C920: [DIAG] DEX enum complete: " + totalCount + " total, " + f6Count + " matching");
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] DEX enumeration EXCEPTION: " + t.getClass().getSimpleName() + ": " + t.getMessage());
                // Log full stack trace
                java.io.StringWriter sw = new java.io.StringWriter();
                t.printStackTrace(new java.io.PrintWriter(sw));
                XposedBridge.log("Logitech C920: [DIAG] DEX enum stack: " + sw.toString());
            }

            // ===== HOOK A: t2 — Environment checker (all methods) =====
            // F6.I0 in jadx = net.idrnd.face.iad.capture.internal.t2 at runtime
            try {
                if (i0Class == null) i0Class = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal.t2");
                // Hook ALL methods on t2 to understand its API
                final Class<?> t2Final = i0Class;
                for (Method m : i0Class.getDeclaredMethods()) {
                    final String mName = m.getName();
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object result = param.getResult();
                                String resultStr = result == null ? "null" : result.toString();
                                if (result instanceof Boolean || result instanceof Integer || result instanceof String) {
                                    XposedBridge.log("Logitech C920: [DIAG-A] t2." + mName + "() = " + resultStr);
                                }
                                // Try to dump fields from thisObject
                                if (param.thisObject != null && (mName.equals("b") || mName.equals("c"))) {
                                    StringBuilder sb = new StringBuilder();
                                    sb.append("=== t2.").append(mName).append("() result=").append(resultStr).append(" ===\n");
                                    sb.append("Timestamp: ").append(System.currentTimeMillis()).append("\n");
                                    for (java.lang.reflect.Field f : t2Final.getDeclaredFields()) {
                                        f.setAccessible(true);
                                        Object val = f.get(param.thisObject);
                                        sb.append("  field ").append(f.getName()).append(" (").append(f.getType().getSimpleName()).append(") = ");
                                        if (val == null) sb.append("null");
                                        else if (val instanceof java.util.Collection) sb.append(val.getClass().getSimpleName()).append(" size=").append(((java.util.Collection<?>)val).size()).append(" ").append(val);
                                        else if (val instanceof String) sb.append("\"").append(val).append("\"");
                                        else sb.append(val);
                                        sb.append("\n");
                                    }
                                    String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                    appendFile(DIAG_PATH + prefix + "env_indicators.txt", sb.toString() + "\n");
                                    XposedBridge.log("Logitech C920: [DIAG-A] Dumped t2 fields after " + mName + "()");
                                }
                            } catch (Throwable t) {
                                XposedBridge.log("Logitech C920: [DIAG-A] t2." + mName + " error: " + t.getMessage());
                            }
                        }
                    });
                }
                XposedBridge.log("Logitech C920: [DIAG] Hook A installed - hooked " + i0Class.getDeclaredMethods().length + " methods on t2");
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] Hook A FAILED: " + t.getMessage());
            }

            // ===== HOOK A-LEGACY (disabled - kept for reference) =====
            if (false) {
                XposedBridge.hookAllMethods(i0Class, "b", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            boolean result = (boolean) param.getResult();
                            Object i0Instance = param.thisObject;

                            LinkedHashSet<?> setB = (LinkedHashSet<?>) XposedHelpers.getObjectField(i0Instance, "b");
                            LinkedHashSet<?> setC = (LinkedHashSet<?>) XposedHelpers.getObjectField(i0Instance, "c");

                            Object w0 = XposedHelpers.getObjectField(i0Instance, "d");
                            java.util.HashSet<?> w0SetB = null;
                            if (w0 != null) {
                                w0SetB = (java.util.HashSet<?>) XposedHelpers.getObjectField(w0, "b");
                            }

                            String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";

                            StringBuilder sb = new StringBuilder();
                            sb.append("=== Environment Check Result ===\n");
                            sb.append("Timestamp: ").append(System.currentTimeMillis()).append("\n");
                            sb.append("I0.b() returned: ").append(result).append("\n\n");

                            sb.append("--- I0.b (LinkedHashSet - primary indicators) ---\n");
                            sb.append("Size: ").append(setB != null ? setB.size() : "null").append("\n");
                            if (setB != null) {
                                for (Object item : setB) {
                                    sb.append("  [B] ").append(item != null ? item.toString() : "null").append("\n");
                                }
                            }

                            sb.append("\n--- I0.c (LinkedHashSet - additional checks) ---\n");
                            sb.append("Size: ").append(setC != null ? setC.size() : "null").append("\n");
                            if (setC != null) {
                                for (Object item : setC) {
                                    sb.append("  [C] ").append(item != null ? item.toString() : "null").append("\n");
                                }
                            }

                            sb.append("\n--- W0.b (HashSet - native checker results) ---\n");
                            sb.append("Size: ").append(w0SetB != null ? w0SetB.size() : "null").append("\n");
                            if (w0SetB != null) {
                                for (Object item : w0SetB) {
                                    sb.append("  [W0] ").append(item != null ? item.toString() : "null").append("\n");
                                }
                            }

                            String filename = prefix + "env_indicators.txt";
                            writeFile(DIAG_PATH + filename, sb.toString());

                            XposedBridge.log("Logitech C920: [DIAG-A] I0.b() = " + result +
                                " | setB.size=" + (setB != null ? setB.size() : 0) +
                                " | setC.size=" + (setC != null ? setC.size() : 0) +
                                " | W0.b.size=" + (w0SetB != null ? w0SetB.size() : 0));

                            if (setB != null && !setB.isEmpty()) {
                                XposedBridge.log("Logitech C920: [DIAG-A] *** ROOT INDICATORS DETECTED: " + setB.toString());
                            }
                            if (setC != null && !setC.isEmpty()) {
                                XposedBridge.log("Logitech C920: [DIAG-A] *** ADDITIONAL CHECKS: " + setC.toString());
                            }
                            if (w0SetB != null && !w0SetB.isEmpty()) {
                                XposedBridge.log("Logitech C920: [DIAG-A] *** W0 NATIVE CHECKS: " + w0SetB.toString());
                            }
                        } catch (Throwable t) {
                            XposedBridge.log("Logitech C920: [DIAG-A] Error: " + t.getMessage());
                        }
                    }
                });
            } // end if(false) legacy hook A

            // ===== HOOK E: BundleProcessor.process(byte[]) — intercept payload delivery =====
            // BundleProcessor is abstract/interface. Hook the actual method call site.
            // The payload is delivered via process(byte[]) to whatever implements BundleProcessor.
            // Strategy: hook the interface method invocation on any implementing class
            try {
                Class<?> bundleProcessorClass = lpparam.classLoader.loadClass("net.idrnd.android.idlive.face.iad.camera.process.BundleProcessor");
                // Find all classes that implement BundleProcessor by checking the IadCameraController callback
                // Alternative: hook IadCameraController's method that calls process()
                Class<?> iadControllerClass = lpparam.classLoader.loadClass("net.idrnd.android.idlive.face.iad.camera.controller.IadCameraController");
                for (Method m : iadControllerClass.getDeclaredMethods()) {
                    final String mName = m.getName();
                    // Hook all methods to find which delivers the payload
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            for (Object arg : param.args) {
                                if (arg instanceof byte[]) {
                                    byte[] payload = (byte[]) arg;
                                    if (payload.length > 100) {
                                        String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                        XposedBridge.log("Logitech C920: [DIAG-E] IadCameraController." + mName + " received byte[" + payload.length + "]");
                                        writeBinaryFile(DIAG_PATH + prefix + "iad_payload.bin", payload);
                                    }
                                }
                            }
                        }
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object result = param.getResult();
                            if (result instanceof byte[]) {
                                byte[] payload = (byte[]) result;
                                if (payload.length > 100) {
                                    String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                    XposedBridge.log("Logitech C920: [DIAG-E] IadCameraController." + mName + " returned byte[" + payload.length + "]");
                                    writeBinaryFile(DIAG_PATH + prefix + "iad_payload.bin", payload);
                                }
                            }
                        }
                    });
                }
                // Also hook the 'a' class in iad.camera.controller package (obfuscated implementation)
                try {
                    Class<?> iadA = lpparam.classLoader.loadClass("net.idrnd.android.idlive.face.iad.camera.controller.a");
                    for (Method m : iadA.getDeclaredMethods()) {
                        final String mName = m.getName();
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                for (Object arg : param.args) {
                                    if (arg instanceof byte[]) {
                                        byte[] payload = (byte[]) arg;
                                        if (payload.length > 100) {
                                            String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                            XposedBridge.log("Logitech C920: [DIAG-E] iad.controller.a." + mName + " received byte[" + payload.length + "]");
                                            writeBinaryFile(DIAG_PATH + prefix + "iad_payload.bin", payload);
                                        }
                                    }
                                }
                            }
                        });
                    }
                } catch (Throwable ignored) {}
                // Hook the Daon SDK side that receives the payload
                try {
                    Class<?> daonCameraController = lpparam.classLoader.loadClass("com.daon.sdk.face.capture.CameraController");
                    for (Method m : daonCameraController.getDeclaredMethods()) {
                        final String mName = m.getName();
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                for (Object arg : param.args) {
                                    if (arg instanceof byte[]) {
                                        byte[] payload = (byte[]) arg;
                                        if (payload.length > 1000) {
                                            String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                            XposedBridge.log("Logitech C920: [DIAG-E] DaonCameraController." + mName + " received byte[" + payload.length + "]");
                                            writeBinaryFile(DIAG_PATH + prefix + "daon_payload.bin", payload);
                                        }
                                    }
                                }
                            }
                        });
                    }
                } catch (Throwable ignored) {}
                XposedBridge.log("Logitech C920: [DIAG] Hook E installed (IadCameraController + Daon SDK)");
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] Hook E FAILED: " + t.getMessage());
            }

            // ===== HOOK F: Shotgun hook — ALL internal classes with byte[] methods =====
            try {
                String[] internalClasses = {"a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z",
                    "a0", "b0", "c0", "d0", "e0", "f0", "g0", "h0", "i0", "j0", "k0", "l0", "m0", "n0", "o0", "p0", "q0", "r0", "s0", "t0", "u0", "v0", "w0", "x0", "y0", "z0",
                    "a1", "b1", "c1", "d1", "e1", "f1", "g1", "h1", "i1", "j1", "k1", "l1", "m1", "n1", "o1", "p1", "q1", "r1", "s1", "t1", "u1", "v1", "w1", "x1", "y1", "z1",
                    "a2", "b2", "c2", "d2", "e2", "f2", "g2", "h2", "i2", "j2", "k2", "l2", "m2", "n2", "o2", "p2", "q2", "r2", "s2", "t2", "u2", "v2", "w2", "x2", "y2", "z2",
                    "a3", "b3", "c3"};
                int hookedCount = 0;
                for (String name : internalClasses) {
                    try {
                        Class<?> cls = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal." + name);
                        for (Method m : cls.getDeclaredMethods()) {
                            if (m.getReturnType() == byte[].class) {
                                final String fullName = name + "." + m.getName();
                                final int paramCount = m.getParameterTypes().length;
                                XposedBridge.hookMethod(m, new XC_MethodHook() {
                                    @Override
                                    protected void afterHookedMethod(MethodHookParam param) {
                                        try {
                                            byte[] result = (byte[]) param.getResult();
                                            if (result != null && result.length > 50) {
                                                String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                                XposedBridge.log("Logitech C920: [DIAG-F] " + fullName + "(" + paramCount + " params) -> byte[" + result.length + "]");
                                                appendFile(DIAG_PATH + prefix + "byte_array_methods.txt", fullName + "(" + paramCount + " params) -> byte[" + result.length + "]\n");
                                                if (result.length > 1000) {
                                                    writeBinaryFile(DIAG_PATH + prefix + "payload_" + fullName.replace(".", "_") + ".bin", result);
                                                }
                                            }
                                        } catch (Throwable t) {}
                                    }
                                });
                                hookedCount++;
                            }
                        }
                    } catch (ClassNotFoundException ignored) {}
                }
                XposedBridge.log("Logitech C920: [DIAG] Hook F installed - " + hookedCount + " byte[] methods across internal classes");
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] Hook F FAILED: " + t.getMessage());
            }

            // ===== HOOK G: Deep inspection of v.a(2 params) and c.a(8 params) =====
            // v = serializer, c = capture controller
            try {
                // Hook v (serializer) - dump inputs
                Class<?> vClass = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal.v");
                for (Method m : vClass.getDeclaredMethods()) {
                    if (m.getName().equals("a") && m.getParameterTypes().length == 2) {
                        final Class<?>[] paramTypes = m.getParameterTypes();
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                try {
                                    String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                    StringBuilder sb = new StringBuilder();
                                    sb.append("=== v.a(2 params) — Serializer Input ===\n");
                                    sb.append("Timestamp: ").append(System.currentTimeMillis()).append("\n");
                                    sb.append("Param types: ").append(paramTypes[0].getName()).append(", ").append(paramTypes[1].getName()).append("\n\n");

                                    for (int i = 0; i < 2; i++) {
                                        Object arg = param.args[i];
                                        sb.append("--- arg[").append(i).append("] ---\n");
                                        if (arg == null) { sb.append("null\n"); continue; }
                                        sb.append("Class: ").append(arg.getClass().getName()).append("\n");
                                        // Dump all fields
                                        for (java.lang.reflect.Field f : arg.getClass().getDeclaredFields()) {
                                            f.setAccessible(true);
                                            Object val = f.get(arg);
                                            sb.append("  ").append(f.getName()).append(" (").append(f.getType().getSimpleName()).append(") = ");
                                            if (val == null) sb.append("null");
                                            else if (val instanceof byte[]) sb.append("byte[").append(((byte[])val).length).append("]");
                                            else if (val instanceof java.util.Collection) sb.append(val.getClass().getSimpleName()).append(" size=").append(((java.util.Collection<?>)val).size()).append(" ").append(val);
                                            else if (val instanceof String) sb.append("\"").append(val).append("\"");
                                            else if (val instanceof Number || val instanceof Boolean) sb.append(val);
                                            else {
                                                sb.append(val.getClass().getSimpleName());
                                                // Try to recurse one level for important objects
                                                try {
                                                    java.lang.reflect.Field[] subFields = val.getClass().getDeclaredFields();
                                                    if (subFields.length > 0 && subFields.length < 20) {
                                                        sb.append(" {");
                                                        for (java.lang.reflect.Field sf : subFields) {
                                                            sf.setAccessible(true);
                                                            Object sv = sf.get(val);
                                                            sb.append("\n    ").append(sf.getName()).append("=");
                                                            if (sv == null) sb.append("null");
                                                            else if (sv instanceof byte[]) sb.append("byte[").append(((byte[])sv).length).append("]");
                                                            else if (sv instanceof String) sb.append("\"").append(sv).append("\"");
                                                            else if (sv instanceof Number || sv instanceof Boolean) sb.append(sv);
                                                            else if (sv instanceof java.util.Collection) sb.append(sv.getClass().getSimpleName()).append("[").append(((java.util.Collection<?>)sv).size()).append("] ").append(sv);
                                                            else sb.append(sv.getClass().getSimpleName());
                                                        }
                                                        sb.append("\n  }");
                                                    }
                                                } catch (Throwable ignored) {}
                                            }
                                            sb.append("\n");
                                        }
                                        sb.append("\n");
                                    }

                                    // Also dump 'this' fields (v instance = the serializer state)
                                    sb.append("--- v instance fields ---\n");
                                    for (java.lang.reflect.Field f : vClass.getDeclaredFields()) {
                                        f.setAccessible(true);
                                        Object val = f.get(param.thisObject);
                                        sb.append("  ").append(f.getName()).append(" (").append(f.getType().getSimpleName()).append(") = ");
                                        if (val == null) sb.append("null");
                                        else if (val instanceof byte[]) sb.append("byte[").append(((byte[])val).length).append("]");
                                        else if (val instanceof String) sb.append("\"").append(val).append("\"");
                                        else if (val instanceof Number || val instanceof Boolean) sb.append(val);
                                        else if (val instanceof java.util.Collection) sb.append(val.getClass().getSimpleName()).append(" size=").append(((java.util.Collection<?>)val).size()).append(" ").append(val);
                                        else if (val instanceof java.util.List) sb.append("List size=").append(((java.util.List<?>)val).size());
                                        else sb.append(val.getClass().getSimpleName()).append("@").append(Integer.toHexString(System.identityHashCode(val)));
                                        sb.append("\n");
                                    }

                                    writeFile(DIAG_PATH + prefix + "serializer_input.txt", sb.toString());
                                    XposedBridge.log("Logitech C920: [DIAG-G] v.a() input dumped to " + prefix + "serializer_input.txt");
                                } catch (Throwable t) {
                                    XposedBridge.log("Logitech C920: [DIAG-G] v.a before error: " + t.getMessage());
                                }
                            }
                        });
                        XposedBridge.log("Logitech C920: [DIAG] Hook G installed (v.a serializer, param types: " + paramTypes[0].getSimpleName() + ", " + paramTypes[1].getSimpleName() + ")");
                        break;
                    }
                }

                // Hook c.a(8 params) - capture controller
                Class<?> cClass = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal.c");
                for (Method m : cClass.getDeclaredMethods()) {
                    if (m.getName().equals("a") && m.getParameterTypes().length == 8) {
                        final Class<?>[] paramTypes = m.getParameterTypes();
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                try {
                                    String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                    StringBuilder sb = new StringBuilder();
                                    sb.append("=== c.a(8 params) — Capture Controller ===\n");
                                    sb.append("Timestamp: ").append(System.currentTimeMillis()).append("\n");
                                    sb.append("Param types: ");
                                    for (int i = 0; i < paramTypes.length; i++) {
                                        if (i > 0) sb.append(", ");
                                        sb.append(paramTypes[i].getSimpleName());
                                    }
                                    sb.append("\n\n");

                                    for (int i = 0; i < param.args.length; i++) {
                                        Object arg = param.args[i];
                                        sb.append("arg[").append(i).append("] = ");
                                        if (arg == null) sb.append("null");
                                        else if (arg instanceof byte[]) sb.append("byte[").append(((byte[])arg).length).append("]");
                                        else if (arg instanceof String) sb.append("\"").append(arg).append("\"");
                                        else if (arg instanceof Number || arg instanceof Boolean) sb.append(arg);
                                        else if (arg instanceof java.util.Collection) sb.append(arg.getClass().getSimpleName()).append(" size=").append(((java.util.Collection<?>)arg).size()).append(" ").append(arg);
                                        else {
                                            sb.append(arg.getClass().getName());
                                            // Dump fields of complex args
                                            try {
                                                java.lang.reflect.Field[] fields = arg.getClass().getDeclaredFields();
                                                if (fields.length < 15) {
                                                    sb.append(" {\n");
                                                    for (java.lang.reflect.Field f : fields) {
                                                        f.setAccessible(true);
                                                        Object val = f.get(arg);
                                                        sb.append("    ").append(f.getName()).append(" = ");
                                                        if (val == null) sb.append("null");
                                                        else if (val instanceof byte[]) sb.append("byte[").append(((byte[])val).length).append("]");
                                                        else if (val instanceof String) sb.append("\"").append(val).append("\"");
                                                        else if (val instanceof Number || val instanceof Boolean) sb.append(val);
                                                        else sb.append(val.getClass().getSimpleName());
                                                        sb.append("\n");
                                                    }
                                                    sb.append("  }");
                                                }
                                            } catch (Throwable ignored) {}
                                        }
                                        sb.append("\n");
                                    }

                                    writeFile(DIAG_PATH + prefix + "controller_input.txt", sb.toString());
                                    XposedBridge.log("Logitech C920: [DIAG-G] c.a(8) input dumped");
                                } catch (Throwable t) {
                                    XposedBridge.log("Logitech C920: [DIAG-G] c.a before error: " + t.getMessage());
                                }
                            }
                        });
                        XposedBridge.log("Logitech C920: [DIAG] Hook G installed (c.a capture controller, 8 params)");
                        break;
                    }
                }
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] Hook G FAILED: " + t.getMessage());
            }

            // ===== HOOK B: Payload serializer — hook all methods on y1 that return byte[] =====
            // F6.u in jadx = likely a class instantiated by y1. Hook y1.a() broadly to catch payload.
            try {
                Class<?> y1Class = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal.y1");
                // Hook ALL methods to find which one produces the payload byte[]
                for (Method m : y1Class.getDeclaredMethods()) {
                    if (m.getReturnType() == byte[].class) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    byte[] result = (byte[]) param.getResult();
                                    if (result != null && result.length > 1000) {
                                        String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                        XposedBridge.log("Logitech C920: [DIAG-B] y1 byte[] method returned " + result.length + " bytes, method: " + m.getName() + ", params: " + m.getParameterTypes().length);
                                        writeBinaryFile(DIAG_PATH + prefix + "encrypted_payload.bin", result);
                                    }
                                } catch (Throwable t) {
                                    XposedBridge.log("Logitech C920: [DIAG-B] error: " + t.getMessage());
                                }
                            }
                        });
                        XposedBridge.log("Logitech C920: [DIAG] Hooked y1." + m.getName() + " (returns byte[], " + m.getParameterTypes().length + " params)");
                    }
                }
                // Also hook methods that might delegate to the serializer — look for methods with many params
                for (Method m : y1Class.getDeclaredMethods()) {
                    if (m.getParameterTypes().length >= 5) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                StringBuilder sb = new StringBuilder();
                                sb.append("y1.").append(m.getName()).append("(");
                                for (int i = 0; i < param.args.length; i++) {
                                    if (i > 0) sb.append(", ");
                                    if (param.args[i] == null) sb.append("null");
                                    else sb.append(param.args[i].getClass().getSimpleName());
                                }
                                sb.append(")");
                                XposedBridge.log("Logitech C920: [DIAG-B] " + sb.toString());
                            }
                        });
                    }
                }
                XposedBridge.log("Logitech C920: [DIAG] Hook B installed (y1 payload methods)");
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] Hook B FAILED: " + t.getMessage());
            }

            // ===== HOOK B2: Try to find the actual serializer class =====
            // The serializer (F6.u/C0166u) has a constructor taking Context and method a() with 7 params returning byte[]
            // Enumerate internal classes to find it
            try {
                String[] candidates = {"a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z",
                    "a0", "b0", "c0", "d0", "e0", "f0", "g0", "h0", "i0", "j0", "k0", "l0", "m0", "n0", "o0", "p0", "q0", "r0", "s0", "t0", "u0", "v0", "w0", "x0", "y0", "z0",
                    "a1", "b1", "c1", "d1", "e1", "f1", "g1", "h1", "i1", "j1", "k1", "l1", "m1", "n1", "o1", "p1", "q1", "r1", "s1", "t1", "u1", "v1", "w1", "x1", "y1", "z1",
                    "a2", "b2", "c2", "d2", "e2", "f2", "g2", "h2", "i2", "j2", "k2", "l2", "m2", "n2", "o2", "p2", "q2", "r2", "s2", "t2", "u2", "v2", "w2", "x2", "y2", "z2",
                    "a3", "b3", "c3"};
                for (String name : candidates) {
                    try {
                        Class<?> cls = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal." + name);
                        for (Method m : cls.getDeclaredMethods()) {
                            // Look for method with 7 params returning byte[]
                            if (m.getReturnType() == byte[].class && m.getParameterTypes().length == 7) {
                                XposedBridge.log("Logitech C920: [DIAG-B2] FOUND SERIALIZER: net.idrnd.face.iad.capture.internal." + name + "." + m.getName() + " with 7 params returning byte[]");
                                uClass = cls;
                                // Hook it
                                XposedBridge.hookMethod(m, new XC_MethodHook() {
                                    @Override
                                    protected void beforeHookedMethod(MethodHookParam param) {
                                        try {
                                            String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                            StringBuilder sb = new StringBuilder();
                                            sb.append("=== Payload Serializer (B2) ===\n");
                                            sb.append("Timestamp: ").append(System.currentTimeMillis()).append("\n");
                                            for (int i = 0; i < param.args.length; i++) {
                                                Object arg = param.args[i];
                                                sb.append("arg[").append(i).append("] = ");
                                                if (arg == null) sb.append("null");
                                                else {
                                                    sb.append(arg.getClass().getName());
                                                    if (arg instanceof byte[]) sb.append(" len=").append(((byte[])arg).length);
                                                    else if (arg instanceof java.util.ArrayList) sb.append(" size=").append(((java.util.ArrayList<?>)arg).size());
                                                    else if (arg instanceof Long || arg instanceof Integer) sb.append(" val=").append(arg);
                                                }
                                                sb.append("\n");
                                            }
                                            // Dump environment state from thisObject
                                            sb.append("\n--- Serializer fields ---\n");
                                            for (java.lang.reflect.Field f : param.thisObject.getClass().getDeclaredFields()) {
                                                f.setAccessible(true);
                                                Object val = f.get(param.thisObject);
                                                sb.append("  ").append(f.getName()).append(" (").append(f.getType().getSimpleName()).append(") = ");
                                                if (val == null) sb.append("null");
                                                else if (val instanceof java.util.Collection) sb.append("Collection size=").append(((java.util.Collection<?>)val).size()).append(" ").append(val);
                                                else if (val instanceof String) sb.append("\"").append(val).append("\"");
                                                else sb.append(val.getClass().getSimpleName()).append("@").append(Integer.toHexString(val.hashCode()));
                                                sb.append("\n");
                                            }
                                            writeFile(DIAG_PATH + prefix + "payload_info.txt", sb.toString());
                                            XposedBridge.log("Logitech C920: [DIAG-B2] Serializer called! " + param.args.length + " args");
                                        } catch (Throwable t) {
                                            XposedBridge.log("Logitech C920: [DIAG-B2] before error: " + t.getMessage());
                                        }
                                    }
                                    @Override
                                    protected void afterHookedMethod(MethodHookParam param) {
                                        try {
                                            byte[] result = (byte[]) param.getResult();
                                            String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                            if (result != null) {
                                                XposedBridge.log("Logitech C920: [DIAG-B2] Payload produced: " + result.length + " bytes");
                                                writeBinaryFile(DIAG_PATH + prefix + "encrypted_payload.bin", result);
                                            } else if (param.getThrowable() != null) {
                                                XposedBridge.log("Logitech C920: [DIAG-B2] Serializer THREW: " + param.getThrowable());
                                                writeFile(DIAG_PATH + prefix + "payload_error.txt", param.getThrowable().toString());
                                            }
                                        } catch (Throwable t) {
                                            XposedBridge.log("Logitech C920: [DIAG-B2] after error: " + t.getMessage());
                                        }
                                    }
                                });
                                break;
                            }
                        }
                        if (uClass != null) break;
                    } catch (ClassNotFoundException ignored) {}
                }
                if (uClass == null) {
                    XposedBridge.log("Logitech C920: [DIAG-B2] Could not find serializer class with 7-param byte[] method");
                }
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG-B2] Search failed: " + t.getMessage());
            }

            // ===== HOOK C: NativeInterface.call — native environment checker bridge =====
            try {
                final Class<?> niClass = XposedHelpers.findClass(
                    "net.idrnd.face.iad.capture.checker.nativelib.NativeInterface", lpparam.classLoader);
                XposedBridge.hookAllMethods(niClass, "call", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            Object[] args = (Object[]) param.args[0];
                            StringBuilder sb = new StringBuilder();
                            sb.append("NativeInterface.call BEFORE: args=[");
                            if (args != null) {
                                for (int i = 0; i < args.length; i++) {
                                    if (i > 0) sb.append(", ");
                                    sb.append(args[i] != null ? args[i].toString() : "null");
                                }
                            }
                            sb.append("]");
                            XposedBridge.log("Logitech C920: [DIAG-C] " + sb.toString());

                            // Capture stack trace to find calling classes
                            StackTraceElement[] stack = Thread.currentThread().getStackTrace();
                            StringBuilder stackSb = new StringBuilder();
                            stackSb.append("Stack trace for call args=").append(sb).append(":\n");
                            for (int i = 0; i < Math.min(stack.length, 15); i++) {
                                stackSb.append("  ").append(stack[i].getClassName()).append(".").append(stack[i].getMethodName())
                                    .append("(").append(stack[i].getFileName()).append(":").append(stack[i].getLineNumber()).append(")\n");
                            }
                            XposedBridge.log("Logitech C920: [DIAG-C-STACK] " + stackSb.toString());
                            appendFile(DIAG_PATH + "native_call_stacks.txt", stackSb.toString() + "\n");
                        } catch (Throwable t) {
                            XposedBridge.log("Logitech C920: [DIAG-C] before error: " + t.getMessage());
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Object result = param.getResult();
                            String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";

                            String resultStr;
                            if (result == null) {
                                resultStr = "null";
                            } else if (result instanceof Object[]) {
                                resultStr = java.util.Arrays.deepToString((Object[]) result);
                            } else {
                                resultStr = result.toString();
                            }

                            Object[] args = (Object[]) param.args[0];
                            String argsStr = args != null ? java.util.Arrays.deepToString(args) : "null";

                            String logLine = "NativeInterface.call: args=" + argsStr + " -> result=" + resultStr + "\n";
                            XposedBridge.log("Logitech C920: [DIAG-C] AFTER: " + logLine.trim());
                            appendFile(DIAG_PATH + prefix + "native_calls.txt", logLine);
                        } catch (Throwable t) {
                            XposedBridge.log("Logitech C920: [DIAG-C] after error: " + t.getMessage());
                        }
                    }
                });
                XposedBridge.log("Logitech C920: [DIAG] Hook C installed (NativeInterface.call)");
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] Hook C FAILED: " + t.getMessage());
            }

            // ===== HOOK D: u2.a(int) — Decrypted string revealer =====
            // F6.W0 in jadx = net.idrnd.face.iad.capture.internal.u2 at runtime
            try {
                if (w0Class == null) w0Class = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal.u2");
                XposedBridge.hookAllMethods(w0Class, "a", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (param.args.length == 1 && param.args[0] instanceof Integer) {
                                int index = (int) param.args[0];
                                String decrypted = (String) param.getResult();
                                String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";

                                String logLine = "W0.a(" + index + ") = \"" + decrypted + "\"\n";
                                XposedBridge.log("Logitech C920: [DIAG-D] " + logLine.trim());
                                appendFile(DIAG_PATH + prefix + "decrypted_strings.txt", logLine);
                            }
                        } catch (Throwable t) {
                            XposedBridge.log("Logitech C920: [DIAG-D] error: " + t.getMessage());
                        }
                    }
                });
                XposedBridge.log("Logitech C920: [DIAG] Hook D installed (W0.a decrypted strings)");
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] Hook D FAILED: " + t.getMessage());
            }

            // ===== HOOK H: Deep dump of c.a(8 params) — t0 protobuf + f2 config =====
            // Replaces Hook G's c.a hook with deeper inspection
            try {
                Class<?> cClassH = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal.c");
                for (Method m : cClassH.getDeclaredMethods()) {
                    if (m.getName().equals("a") && m.getParameterTypes().length == 8) {
                        final Class<?>[] paramTypesH = m.getParameterTypes();
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                try {
                                    String prefix = new File(DIAG_PATH + "is_virtual.txt").exists() ? "virtual_" : "genuine_";
                                    StringBuilder sb = new StringBuilder();
                                    sb.append("=== HOOK H: c.a(8 params) DEEP DUMP ===\n");
                                    sb.append("Timestamp: ").append(System.currentTimeMillis()).append("\n\n");

                                    // arg[0] and arg[1] are g2 (frame wrappers) - dump key fields
                                    for (int idx = 0; idx < 2; idx++) {
                                        Object g2Obj = param.args[idx];
                                        sb.append("--- arg[").append(idx).append("] (g2 frame) ---\n");
                                        if (g2Obj != null) {
                                            for (java.lang.reflect.Field f : g2Obj.getClass().getDeclaredFields()) {
                                                f.setAccessible(true);
                                                Object val = f.get(g2Obj);
                                                sb.append("  ").append(f.getName()).append(" = ");
                                                if (val == null) sb.append("null");
                                                else if (val instanceof byte[]) sb.append("byte[").append(((byte[])val).length).append("]");
                                                else if (val instanceof Long) sb.append(val);
                                                else sb.append(val.toString());
                                                sb.append("\n");
                                            }
                                        }
                                        sb.append("\n");
                                    }

                                    // arg[2] = ArrayList<t0> — protobuf messages. Serialize each.
                                    Object listArg = param.args[2];
                                    sb.append("--- arg[2] (ArrayList<t0> protobuf) ---\n");
                                    if (listArg instanceof java.util.List) {
                                        java.util.List<?> list = (java.util.List<?>) listArg;
                                        sb.append("Size: ").append(list.size()).append("\n");
                                        ByteArrayOutputStream allProtos = new ByteArrayOutputStream();
                                        for (int i = 0; i < list.size(); i++) {
                                            Object item = list.get(i);
                                            sb.append("  [").append(i).append("] class=").append(item.getClass().getName());
                                            try {
                                                // Protobuf GeneratedMessageLite has toByteArray()
                                                Method toBytes = item.getClass().getMethod("toByteArray");
                                                byte[] protoBytes = (byte[]) toBytes.invoke(item);
                                                sb.append(" serialized=").append(protoBytes.length).append(" bytes");
                                                sb.append(" hex(first32)=");
                                                for (int b = 0; b < Math.min(32, protoBytes.length); b++) {
                                                    sb.append(String.format("%02x", protoBytes[b] & 0xFF));
                                                }
                                                // Write individual proto
                                                allProtos.write(protoBytes);
                                                allProtos.write(new byte[]{(byte)0xFF, (byte)0xFF}); // separator
                                            } catch (Throwable e) {
                                                sb.append(" (toByteArray failed: ").append(e.getMessage()).append(")");
                                                // Try field dump instead
                                                try {
                                                    for (java.lang.reflect.Field f : item.getClass().getDeclaredFields()) {
                                                        f.setAccessible(true);
                                                        Object val = f.get(item);
                                                        sb.append("\n    ").append(f.getName()).append("=");
                                                        if (val == null) sb.append("null");
                                                        else if (val instanceof byte[]) sb.append("byte[").append(((byte[])val).length).append("]");
                                                        else sb.append(val);
                                                    }
                                                } catch (Throwable ignored) {}
                                            }
                                            sb.append("\n");
                                        }
                                        if (allProtos.size() > 0) {
                                            writeBinaryFile(DIAG_PATH + prefix + "t0_protos.bin", allProtos.toByteArray());
                                        }
                                    }
                                    sb.append("\n");

                                    // arg[3] = f2 config — deep recursive dump
                                    Object f2Obj = param.args[3];
                                    sb.append("--- arg[3] (f2 config) DEEP ---\n");
                                    if (f2Obj != null) {
                                        dumpObjectDeep(sb, f2Obj, "  ", 3);
                                    }
                                    sb.append("\n");

                                    // arg[4] = long timestamp
                                    sb.append("arg[4] (long) = ").append(param.args[4]).append("\n");
                                    // arg[5] = Integer
                                    sb.append("arg[5] (Integer) = ").append(param.args[5]).append("\n");

                                    // arg[6] = r1 config
                                    Object r1Obj = param.args[6];
                                    sb.append("--- arg[6] (r1) ---\n");
                                    if (r1Obj != null) {
                                        dumpObjectDeep(sb, r1Obj, "  ", 2);
                                    }
                                    sb.append("\n");

                                    // arg[7] = i2 (nullable)
                                    sb.append("arg[7] = ").append(param.args[7] == null ? "null" : param.args[7].getClass().getName()).append("\n");

                                    writeFile(DIAG_PATH + prefix + "hook_h_deep.txt", sb.toString());
                                    XposedBridge.log("Logitech C920: [DIAG-H] Deep dump written to " + prefix + "hook_h_deep.txt");
                                } catch (Throwable t) {
                                    XposedBridge.log("Logitech C920: [DIAG-H] error: " + t.getMessage());
                                    java.io.StringWriter sw = new java.io.StringWriter();
                                    t.printStackTrace(new java.io.PrintWriter(sw));
                                    XposedBridge.log("Logitech C920: [DIAG-H] stack: " + sw.toString().substring(0, Math.min(500, sw.toString().length())));
                                }
                            }
                        });
                        XposedBridge.log("Logitech C920: [DIAG] Hook H installed (c.a deep dump)");
                        break;
                    }
                }
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [DIAG] Hook H FAILED: " + t.getMessage());
            }

            XposedBridge.log("Logitech C920: [DIAG] All diagnostic hooks installed. Output: " + DIAG_PATH);
            XposedBridge.log("Logitech C920: [DIAG] To mark as virtual run: adb shell touch " + DIAG_PATH + "is_virtual.txt");
        }
        // ==================== END DIAGNOSTIC ====================

        // ==================== FACE DETECTION BYPASS ====================
        // When virtual.mp4 is active, bypass face quality checks so IAD can submit
        try {
            Class<?> daonFaceDetectorClass = lpparam.classLoader.loadClass("com.daon.sdk.face.capture.DaonFaceDetector");
            XposedHelpers.findAndHookMethod(daonFaceDetectorClass, "isLastImageSuitableForCapturing",
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!iadHookActive) return;
                        boolean orig = (Boolean) param.getResult();
                        if (!orig) {
                            param.setResult(true);
                            if (iadConvertCallCount < 3) XposedBridge.log("Logitech C920: [FACE-BYPASS] isLastImageSuitableForCapturing: false -> true");
                        }
                    }
                });
            XposedBridge.log("Logitech C920: [FACE-BYPASS] Hooked isLastImageSuitableForCapturing");
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [FACE-BYPASS] Failed to hook isLastImageSuitableForCapturing: " + t.getMessage());
        }
        // ==================== END FACE DETECTION BYPASS ====================

        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "setPreviewTexture", SurfaceTexture.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log("Logitech C920: [Camera1] setPreviewTexture called - Camera: " + param.thisObject);
                File file = new File(video_path + "virtual.mp4");
                if (file.exists()) {
                    File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                    if (control_file.exists()){
                        XposedBridge.log("Logitech C920: [Camera1] Disabled by control file");
                        return;
                    }
                    if (is_hooked) {
                        is_hooked = false;
                        XposedBridge.log("Logitech C920: [Camera1] Already hooked, skipping");
                        return;
                    }
                    if (param.args[0] == null) {
                        XposedBridge.log("Logitech C920: [Camera1] Texture is null");
                        return;
                    }
                    if (param.args[0].equals(c1_fake_texture)) {
                        XposedBridge.log("Logitech C920: [Camera1] Already using fake texture");
                        return;
                    }
                    if (origin_preview_camera != null && origin_preview_camera.equals(param.thisObject)) {
                        param.args[0] = fake_SurfaceTexture;
                        XposedBridge.log("Logitech C920: [Camera1] 发现重复 - Reusing fake texture for: " + origin_preview_camera.toString());
                        return;
                    } else {
                        XposedBridge.log("Logitech C920: [Camera1] 创建预览 - Creating new camera hook");
                    }

                    origin_preview_camera = (Camera) param.thisObject;
                    mSurfacetexture = (SurfaceTexture) param.args[0];
                    if (fake_SurfaceTexture == null) {
                        fake_SurfaceTexture = new SurfaceTexture(10);
                    } else {
                        fake_SurfaceTexture.release();
                        fake_SurfaceTexture = new SurfaceTexture(10);
                    }
                    param.args[0] = fake_SurfaceTexture;
                } else {
                    File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                    need_to_show_toast = !toast_control.exists();
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "不存在替换视频\n" + lpparam.packageName + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.camera2.CameraManager", lpparam.classLoader, "openCamera", String.class, CameraDevice.StateCallback.class, Handler.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                XposedBridge.log("Logitech C920: [Camera2] openCamera called - Camera ID: " + param.args[0]);
                if (param.args[1] == null) {
                    XposedBridge.log("Logitech C920: [Camera2] StateCallback is null");
                    return;
                }
                if (param.args[1].equals(c2_state_cb)) {
                    long currentTime = System.currentTimeMillis();
                    long timeSinceLastReinit = currentTime - lastReinitializationTime;
                    
                    if (timeSinceLastReinit > REINIT_DEBOUNCE_MS) {
                        XposedBridge.log("Logitech C920: [Camera2] Same callback detected - forcing reinitialization (" + timeSinceLastReinit + "ms since last)");
                        is_first_hook_build = true;
                        lastReinitializationTime = currentTime;
                    } else {
                        XposedBridge.log("Logitech C920: [Camera2] Same callback detected but too soon (" + timeSinceLastReinit + "ms) - skipping reinitialization");
                    }
                } else {
                    c2_state_cb = (CameraDevice.StateCallback) param.args[1];
                    c2_state_callback = param.args[1].getClass();
                    lastReinitializationTime = System.currentTimeMillis();
                    
                    // Track camera sessions for phase detection
                    String currentCameraId = (String) param.args[0];
                    long currentTime = System.currentTimeMillis();
                    long timeSinceLastOpen = currentTime - lastCameraOpenTime;
                    long timeSinceLastSessionChange = currentTime - lastSessionChangeTime;
                    
                    // Only increment session on:
                    // 1. First camera open (cameraSessionCount == 0)
                    // 2. Camera ID changes AND enough time passed since last phase change (>5s)
                    // 3. Very long delay (>30s) indicating app restart
                    boolean isNewSession = false;
                    if (cameraSessionCount == 0) {
                        isNewSession = true;
                        XposedBridge.log("Logitech C920: [PHASE] First camera open - Session #1");
                    } else if (!currentCameraId.equals(lastCameraId) && timeSinceLastSessionChange >= MIN_SESSION_DURATION_MS) {
                        isNewSession = true;
                        XposedBridge.log("Logitech C920: [PHASE] Camera ID changed after " + (timeSinceLastSessionChange/1000) + "s: " + lastCameraId + " -> " + currentCameraId);
                    } else if (!currentCameraId.equals(lastCameraId) && timeSinceLastSessionChange < MIN_SESSION_DURATION_MS) {
                        // Camera ID changed but too soon - likely app opening both cameras for setup
                        XposedBridge.log("Logitech C920: [PHASE] Camera ID changed too soon (" + timeSinceLastSessionChange + "ms) - ignoring: " + lastCameraId + " -> " + currentCameraId);
                    } else if (timeSinceLastOpen > 30000) {
                        // App likely restarted after long gap - reset counter
                        isNewSession = true;
                        cameraSessionCount = 0;
                        XposedBridge.log("Logitech C920: [PHASE] Long gap detected (" + timeSinceLastOpen + "ms) - resetting session counter");
                    }
                    
                    if (isNewSession) {
                        cameraSessionCount++;
                        lastCameraOpenTime = currentTime;
                        lastSessionChangeTime = currentTime; // Track when phase actually changed
                        lastCameraId = currentCameraId;
                        
                        // Update phase based on session count
                        if (cameraSessionCount == 1) {
                            currentCapturePhase = PHASE_FRONT;
                            currentSegmentStart = FRONT_SEGMENT_START_US;
                            currentSegmentEnd = FRONT_SEGMENT_END_US;
                            XposedBridge.log("Logitech C920: [PHASE] ★★★ Camera Session #" + cameraSessionCount + 
                                " (ID: " + currentCameraId + ") -> FRONT (0-13s) ★★★");
                        } else if (cameraSessionCount >= 2) {
                            currentCapturePhase = PHASE_BACK;
                            currentSegmentStart = BACK_SEGMENT_START_US;
                            currentSegmentEnd = BACK_SEGMENT_END_US;
                            XposedBridge.log("Logitech C920: [PHASE] ★★★ Camera Session #" + cameraSessionCount + 
                                " (ID: " + currentCameraId + ") -> BACK (13-26s) ★★★");
                        }
                        
                        // Force reinitialization with new segment
                        is_first_hook_build = true;
                    }
                }
                File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                if (control_file.exists()) {
                    XposedBridge.log("Logitech C920: [Camera2] Disabled by control file");
                    return;
                }
                File file = new File(video_path + "virtual.mp4");
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                if (!file.exists()) {
                    XposedBridge.log("Logitech C920: [Camera2] Video file not found at: " + video_path + "virtual.mp4");
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "不存在替换视频\n" + lpparam.packageName + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    return;
                }
                XposedBridge.log("Logitech C920: [Camera2] 1位参数初始化相机，类：" + c2_state_callback.toString());
                iadHookActive = true;
                XposedBridge.log("Logitech C920: [HOOK-J] iadHookActive = true (virtual.mp4 exists)");
                is_first_hook_build = true;
                process_camera2_init(c2_state_callback);
            }
        });


        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            XposedHelpers.findAndHookMethod("android.hardware.camera2.CameraManager", lpparam.classLoader, "openCamera", String.class, Executor.class, CameraDevice.StateCallback.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    XposedBridge.log("Logitech C920: [Camera2-P+] openCamera called - Camera ID: " + param.args[0]);
                    if (param.args[2] == null) {
                        XposedBridge.log("Logitech C920: [Camera2-P+] StateCallback is null");
                        return;
                    }
                    if (param.args[2].equals(c2_state_cb)) {
                        long currentTime = System.currentTimeMillis();
                        long timeSinceLastReinit = currentTime - lastReinitializationTime;
                        
                        if (timeSinceLastReinit > REINIT_DEBOUNCE_MS) {
                            XposedBridge.log("Logitech C920: [Camera2-P+] Same callback detected - forcing reinitialization (" + timeSinceLastReinit + "ms since last)");
                            is_first_hook_build = true;
                            lastReinitializationTime = currentTime;
                        } else {
                            XposedBridge.log("Logitech C920: [Camera2-P+] Same callback detected but too soon (" + timeSinceLastReinit + "ms) - skipping reinitialization");
                        }
                    } else {
                        c2_state_cb = (CameraDevice.StateCallback) param.args[2];
                        lastReinitializationTime = System.currentTimeMillis();
                        
                        // Track camera sessions for phase detection
                        String currentCameraId = (String) param.args[0];
                        long currentTime = System.currentTimeMillis();
                        long timeSinceLastOpen = currentTime - lastCameraOpenTime;
                        long timeSinceLastSessionChange = currentTime - lastSessionChangeTime;
                        
                        // Only increment session on:
                        // 1. First camera open (cameraSessionCount == 0)
                        // 2. Camera ID changes AND enough time passed since last phase change (>5s)
                        // 3. Very long delay (>30s) indicating app restart
                        boolean isNewSession = false;
                        if (cameraSessionCount == 0) {
                            isNewSession = true;
                            XposedBridge.log("Logitech C920: [PHASE-P+] First camera open - Session #1");
                        } else if (!currentCameraId.equals(lastCameraId) && timeSinceLastSessionChange >= MIN_SESSION_DURATION_MS) {
                            isNewSession = true;
                            XposedBridge.log("Logitech C920: [PHASE-P+] Camera ID changed after " + (timeSinceLastSessionChange/1000) + "s: " + lastCameraId + " -> " + currentCameraId);
                        } else if (!currentCameraId.equals(lastCameraId) && timeSinceLastSessionChange < MIN_SESSION_DURATION_MS) {
                            // Camera ID changed but too soon - likely app opening both cameras for setup
                            XposedBridge.log("Logitech C920: [PHASE-P+] Camera ID changed too soon (" + timeSinceLastSessionChange + "ms) - ignoring: " + lastCameraId + " -> " + currentCameraId);
                        } else if (timeSinceLastOpen > 30000) {
                            // App likely restarted after long gap - reset counter
                            isNewSession = true;
                            cameraSessionCount = 0;
                            XposedBridge.log("Logitech C920: [PHASE-P+] Long gap detected (" + timeSinceLastOpen + "ms) - resetting session counter");
                        }
                        
                        if (isNewSession) {
                            cameraSessionCount++;
                            lastCameraOpenTime = currentTime;
                            lastSessionChangeTime = currentTime; // Track when phase actually changed
                            lastCameraId = currentCameraId;
                            
                            // Update phase based on session count
                            if (cameraSessionCount == 1) {
                                currentCapturePhase = PHASE_FRONT;
                                currentSegmentStart = FRONT_SEGMENT_START_US;
                                currentSegmentEnd = FRONT_SEGMENT_END_US;
                                XposedBridge.log("Logitech C920: [PHASE] ★★★ Camera Session #" + cameraSessionCount + 
                                    " (ID: " + currentCameraId + ") -> FRONT (0-13s) ★★★");
                            } else if (cameraSessionCount >= 2) {
                                currentCapturePhase = PHASE_BACK;
                                currentSegmentStart = BACK_SEGMENT_START_US;
                                currentSegmentEnd = BACK_SEGMENT_END_US;
                                XposedBridge.log("Logitech C920: [PHASE] ★★★ Camera Session #" + cameraSessionCount + 
                                    " (ID: " + currentCameraId + ") -> BACK (13-26s) ★★★");
                            }
                            
                            // Force reinitialization with new segment
                            is_first_hook_build = true;
                        }
                    }
                    File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                    if (control_file.exists()) {
                        XposedBridge.log("Logitech C920: [Camera2-P+] Disabled by control file");
                        return;
                    }
                    File file = new File(video_path + "virtual.mp4");
                    File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                    need_to_show_toast = !toast_control.exists();
                    if (!file.exists()) {
                        XposedBridge.log("Logitech C920: [Camera2-P+] Video file not found at: " + video_path + "virtual.mp4");
                        if (toast_content != null && need_to_show_toast) {
                            try {
                                Toast.makeText(toast_content, "不存在替换视频\n" + lpparam.packageName + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                            } catch (Exception ee) {
                                XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                            }
                        }
                        return;
                    }
                    c2_state_callback = param.args[2].getClass();
                    XposedBridge.log("Logitech C920: 2位参数初始化相机，类：" + c2_state_callback.toString());
                    iadHookActive = true;
                    XposedBridge.log("Logitech C920: [HOOK-J] iadHookActive = true (virtual.mp4 exists, P+)");
                    is_first_hook_build = true;
                    process_camera2_init(c2_state_callback);
                }
            });
        }


        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "setPreviewCallbackWithBuffer", Camera.PreviewCallback.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] != null) {
                    process_callback(param);
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "addCallbackBuffer", byte[].class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] != null) {
                    param.args[0] = new byte[((byte[]) param.args[0]).length];
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "setPreviewCallback", Camera.PreviewCallback.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] != null) {
                    process_callback(param);
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "setOneShotPreviewCallback", Camera.PreviewCallback.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] != null) {
                    process_callback(param);
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "takePicture", Camera.ShutterCallback.class, Camera.PictureCallback.class, Camera.PictureCallback.class, Camera.PictureCallback.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                XposedBridge.log("Logitech C920: 4参数拍照");
                if (param.args[1] != null) {
                    process_a_shot_YUV(param);
                }

                if (param.args[3] != null) {
                    process_a_shot_jpeg(param, 3);
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.media.MediaRecorder", lpparam.classLoader, "setCamera", Camera.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                super.beforeHookedMethod(param);
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                XposedBridge.log("Logitech C920: [record]" + lpparam.packageName);
                if (toast_content != null && need_to_show_toast) {
                    try {
                        Toast.makeText(toast_content, "应用：" + lpparam.appInfo.name + "(" + lpparam.packageName + ")" + "触发了录像，但目前无法拦截", Toast.LENGTH_SHORT).show();
                    }catch (Exception ee){
                        XposedBridge.log("Logitech C920: [toast]" + Arrays.toString(ee.getStackTrace()));
                    }
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.app.Instrumentation", lpparam.classLoader, "callApplicationOnCreate", Application.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                super.afterHookedMethod(param);
                if (param.args[0] instanceof Application) {
                    try {
                        toast_content = ((Application) param.args[0]).getApplicationContext();
                    } catch (Exception ee) {
                        XposedBridge.log("Logitech C920: " + ee.toString());
                    }
                    File force_private = new File(Environment.getExternalStorageDirectory().getAbsolutePath() + "/DCIM/Camera1/private_dir.jpg");
                    if (toast_content != null) {//后半段用于强制私有目录
                        int auth_statue = 0;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            try {
                                auth_statue += (toast_content.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) + 1);
                            } catch (Exception ee) {
                                XposedBridge.log("Logitech C920: [permission-check]" + ee.toString());
                            }
                            try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    auth_statue += (toast_content.checkSelfPermission(Manifest.permission.MANAGE_EXTERNAL_STORAGE) + 1);
                                }
                            } catch (Exception ee) {
                                XposedBridge.log("Logitech C920: [permission-check]" + ee.toString());
                            }
                        }else {
                            if (toast_content.checkCallingPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED ){
                                auth_statue = 2;
                            }
                        }
                        //权限判断完毕
                        if (auth_statue < 1 || force_private.exists()) {
                            File shown_file = new File(toast_content.getExternalFilesDir(null).getAbsolutePath() + "/Camera1/");
                            if ((!shown_file.isDirectory()) && shown_file.exists()) {
                                shown_file.delete();
                            }
                            if (!shown_file.exists()) {
                                shown_file.mkdir();
                            }
                            shown_file = new File(toast_content.getExternalFilesDir(null).getAbsolutePath() + "/Camera1/" + "has_shown");
                            File toast_force_file = new File(Environment.getExternalStorageDirectory().getPath()+ "/DCIM/Camera1/force_show.jpg");
                            if ((!lpparam.packageName.equals(BuildConfig.APPLICATION_ID)) && ((!shown_file.exists()) || toast_force_file.exists())) {
                                try {
                                    Toast.makeText(toast_content, lpparam.packageName+"未授予读取本地目录权限，请检查权限\nCamera1目前重定向为 " + toast_content.getExternalFilesDir(null).getAbsolutePath() + "/Camera1/", Toast.LENGTH_SHORT).show();
                                    FileOutputStream fos = new FileOutputStream(toast_content.getExternalFilesDir(null).getAbsolutePath() + "/Camera1/" + "has_shown");
                                    String info = "shown";
                                    fos.write(info.getBytes());
                                    fos.flush();
                                    fos.close();
                                } catch (Exception e) {
                                    XposedBridge.log("Logitech C920: [switch-dir]" + e.toString());
                                }
                            }
                            video_path = toast_content.getExternalFilesDir(null).getAbsolutePath() + "/Camera1/";
                            XposedBridge.log("Logitech C920: [PATH] Using private directory: " + video_path);
                            // Set iadHookActive if virtual.mp4 exists (enables Hook J injection)
                            File iadCheckFile = new File(video_path + "virtual.mp4");
                            if (iadCheckFile.exists()) {
                                iadHookActive = true;
                                XposedBridge.log("Logitech C920: [HOOK-J] iadHookActive = true (early init, virtual.mp4 exists)");
                                // Pre-initialize IadFrameInjector for Hook J (native NV21 replacement)
                                String framesDir = video_path + "frames/";
                                iadFrameInjector = new IadFrameInjector(framesDir, 1080, 1920);
                                if (iadFrameInjector.isReady()) {
                                    XposedBridge.log("Logitech C920: [HOOK-J] Pre-initialized IadFrameInjector: " + framesDir);
                                } else {
                                    XposedBridge.log("Logitech C920: [HOOK-J] Pre-init FAILED for IadFrameInjector");
                                }
                            }
                        }else {
                            video_path = Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/";
                            XposedBridge.log("Logitech C920: [PATH] Using public DCIM directory: " + video_path);
                        }
                    } else {
                        video_path = Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/";
                        XposedBridge.log("Logitech C920: [PATH] toast_content is null, using default: " + video_path);
                        File uni_DCIM_path = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/");
                        if (uni_DCIM_path.canWrite()) {
                            File uni_Camera1_path = new File(video_path);
                            if (!uni_Camera1_path.exists()) {
                                uni_Camera1_path.mkdir();
                            }
                        }
                    }
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "startPreview", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                File file = new File(video_path + "virtual.mp4");
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                if (!file.exists()) {
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "不存在替换视频\n" + lpparam.packageName + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    return;
                }
                File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                if (control_file.exists()) {
                    return;
                }
                is_someone_playing = false;
                XposedBridge.log("Logitech C920: 开始预览");
                start_preview_camera = (Camera) param.thisObject;
                if (ori_holder != null) {

                    if (mplayer1 == null) {
                        mplayer1 = new MediaPlayer();
                    } else {
                        mplayer1.release();
                        mplayer1 = null;
                        mplayer1 = new MediaPlayer();
                    }
                    if (!ori_holder.getSurface().isValid() || ori_holder == null) {
                        return;
                    }
                    mplayer1.setSurface(ori_holder.getSurface());
                    File sfile = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no-silent.jpg");
                    if (!(sfile.exists() && (!is_someone_playing))) {
                        mplayer1.setVolume(0, 0);
                        is_someone_playing = false;
                    } else {
                        is_someone_playing = true;
                    }
                    mplayer1.setLooping(true);

                    mplayer1.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                        @Override
                        public void onPrepared(MediaPlayer mp) {
                            mplayer1.start();
                        }
                    });

                    try {
                        mplayer1.setDataSource(video_path + "virtual.mp4");
                        mplayer1.prepare();
                    } catch (IOException e) {
                        XposedBridge.log("Logitech C920: " + e.toString());
                    }
                }


                if (mSurfacetexture != null) {
                    if (mSurface == null) {
                        mSurface = new Surface(mSurfacetexture);
                    } else {
                        mSurface.release();
                        mSurface = new Surface(mSurfacetexture);
                    }

                    if (mMediaPlayer == null) {
                        mMediaPlayer = new MediaPlayer();
                    } else {
                        mMediaPlayer.release();
                        mMediaPlayer = new MediaPlayer();
                    }

                    mMediaPlayer.setSurface(mSurface);

                    File sfile = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no-silent.jpg");
                    if (!(sfile.exists() && (!is_someone_playing))) {
                        mMediaPlayer.setVolume(0, 0);
                        is_someone_playing = false;
                    } else {
                        is_someone_playing = true;
                    }
                    mMediaPlayer.setLooping(true);

                    mMediaPlayer.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                        @Override
                        public void onPrepared(MediaPlayer mp) {
                            mMediaPlayer.start();
                        }
                    });

                    try {
                        mMediaPlayer.setDataSource(video_path + "virtual.mp4");
                        mMediaPlayer.prepare();
                    } catch (IOException e) {
                        XposedBridge.log("Logitech C920: " + e.toString());
                    }
                }
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "setPreviewDisplay", SurfaceHolder.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                XposedBridge.log("Logitech C920: 添加Surfaceview预览");
                File file = new File(video_path + "virtual.mp4");
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                if (!file.exists()) {
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "不存在替换视频\n" + lpparam.packageName + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    return;
                }
                File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                if (control_file.exists()) {
                    return;
                }
                mcamera1 = (Camera) param.thisObject;
                ori_holder = (SurfaceHolder) param.args[0];
                if (c1_fake_texture == null) {
                    c1_fake_texture = new SurfaceTexture(11);
                } else {
                    c1_fake_texture.release();
                    c1_fake_texture = null;
                    c1_fake_texture = new SurfaceTexture(11);
                }

                if (c1_fake_surface == null) {
                    c1_fake_surface = new Surface(c1_fake_texture);
                } else {
                    c1_fake_surface.release();
                    c1_fake_surface = null;
                    c1_fake_surface = new Surface(c1_fake_texture);
                }
                is_hooked = true;
                mcamera1.setPreviewTexture(c1_fake_texture);
                param.setResult(null);
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.camera2.CaptureRequest.Builder", lpparam.classLoader, "addTarget", Surface.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {

                if (param.args[0] == null) {
                    return;
                }
                if (param.thisObject == null) {
                    return;
                }
                File file = new File(video_path + "virtual.mp4");
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                if (!file.exists()) {
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "不存在替换视频\n" + lpparam.packageName + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    return;
                }
                if (param.args[0].equals(c2_virtual_surface)) {
                    return;
                }
                File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                if (control_file.exists()) {
                    return;
                }
                String surfaceInfo = param.args[0].toString();
                if (surfaceInfo.contains("Surface(name=null)")) {
                    // Check if this is a JPEG ImageReader — skip feeding it video
                    int[] readerInfo = imageReaderSurfaceInfo.get(param.args[0]);
                    if (readerInfo != null && readerInfo[0] == 256) {
                        XposedBridge.log("Logitech C920: [addTarget] SKIPPING JPEG ImageReader surface (format=256, " +
                            readerInfo[1] + "x" + readerInfo[2] + ") — will not feed video to it");
                        // Still replace with virtual surface so it doesn't reach the camera hardware
                        param.args[0] = c2_virtual_surface;
                        return;
                    }
                    // Non-JPEG (YUV) ImageReader — track as reader surface for video feed
                    if (readerInfo != null) {
                        XposedBridge.log("Logitech C920: [addTarget] YUV ImageReader surface (format=" + readerInfo[0] +
                            ", " + readerInfo[1] + "x" + readerInfo[2] + ") — will feed video");
                    }
                    if (c2_reader_Surfcae == null) {
                        c2_reader_Surfcae = (Surface) param.args[0];
                    } else {
                        if ((!c2_reader_Surfcae.equals(param.args[0])) && c2_reader_Surfcae_1 == null) {
                            c2_reader_Surfcae_1 = (Surface) param.args[0];
                        }
                    }
                } else {
                    if (c2_preview_Surfcae == null) {
                        c2_preview_Surfcae = (Surface) param.args[0];
                    } else {
                        if ((!c2_preview_Surfcae.equals(param.args[0])) && c2_preview_Surfcae_1 == null) {
                            c2_preview_Surfcae_1 = (Surface) param.args[0];
                        }
                    }
                }
                XposedBridge.log("Logitech C920: 添加目标：" + param.args[0].toString());
                param.args[0] = c2_virtual_surface;

            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.camera2.CaptureRequest.Builder", lpparam.classLoader, "removeTarget", Surface.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {

                if (param.args[0] == null) {
                    return;
                }
                if (param.thisObject == null) {
                    return;
                }
                File file = new File(video_path + "virtual.mp4");
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                if (!file.exists()) {
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "不存在替换视频\n" + lpparam.packageName + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    return;
                }
                File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                if (control_file.exists()) {
                    return;
                }
                Surface rm_surf = (Surface) param.args[0];
                if (rm_surf.equals(c2_preview_Surfcae)) {
                    c2_preview_Surfcae = null;
                }
                if (rm_surf.equals(c2_preview_Surfcae_1)) {
                    c2_preview_Surfcae_1 = null;
                }
                if (rm_surf.equals(c2_reader_Surfcae_1)) {
                    c2_reader_Surfcae_1 = null;
                }
                if (rm_surf.equals(c2_reader_Surfcae)) {
                    c2_reader_Surfcae = null;
                }

                XposedBridge.log("Logitech C920: 移除目标：" + param.args[0].toString());
            }
        });

        XposedHelpers.findAndHookMethod("android.hardware.camera2.CaptureRequest.Builder", lpparam.classLoader, "build", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                if (param.thisObject == null) {
                    return;
                }
                if (param.thisObject.equals(c2_builder)) {
                    return;
                }
                c2_builder = (CaptureRequest.Builder) param.thisObject;
                File file = new File(video_path + "virtual.mp4");
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                if (!file.exists() && need_to_show_toast) {
                    if (toast_content != null) {
                        try {
                            Toast.makeText(toast_content, "不存在替换视频\n" + lpparam.packageName + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    return;
                }

                File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                if (control_file.exists()) {
                    return;
                }
                XposedBridge.log("Logitech C920: 开始build请求");
                process_camera2_play();
            }
        });

/*        XposedHelpers.findAndHookMethod("android.hardware.Camera", lpparam.classLoader, "stopPreview", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.thisObject.equals(HookMain.origin_preview_camera) || param.thisObject.equals(HookMain.camera_onPreviewFrame) || param.thisObject.equals(HookMain.mcamera1)) {
                    if (hw_decode_obj != null) {
                        hw_decode_obj.stopDecode();
                    }
                    if (mplayer1 != null) {
                        mplayer1.release();
                        mplayer1 = null;
                    }
                    if (mMediaPlayer != null) {
                        mMediaPlayer.release();
                        mMediaPlayer = null;
                    }
                    is_someone_playing = false;

                    XposedBridge.log("Logitech C920: preview stopped");
                }
            }
        });*/

        XposedHelpers.findAndHookMethod("android.media.ImageReader", lpparam.classLoader, "newInstance", int.class, int.class, int.class, int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                XposedBridge.log("Logitech C920: 应用创建了渲染器：宽：" + param.args[0] + " 高：" + param.args[1] + "格式" + param.args[2]);
                c2_ori_width = (int) param.args[0];
                c2_ori_height = (int) param.args[1];
                imageReaderFormat = (int) param.args[2];
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                if (toast_content != null && need_to_show_toast) {
                    try {
                        Toast.makeText(toast_content, "应用创建了渲染器：\n宽：" + param.args[0] + "\n高：" + param.args[1] + "\n一般只需要宽高比与视频相同", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        XposedBridge.log("Logitech C920: [toast]" + e.toString());
                    }
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                // Track each ImageReader's Surface with its format and dimensions
                Object imageReader = param.getResult();
                if (imageReader != null) {
                    try {
                        Surface surface = (Surface) XposedHelpers.callMethod(imageReader, "getSurface");
                        int format = (int) param.args[2];
                        int width = (int) param.args[0];
                        int height = (int) param.args[1];
                        imageReaderSurfaceInfo.put(surface, new int[]{format, width, height});
                        XposedBridge.log("Logitech C920: [ImageReader] Tracked: surface=" + surface +
                            " format=" + format + " (" + (format == 256 ? "JPEG" : format == 35 ? "YUV_420_888" : "other") + ")" +
                            " size=" + width + "x" + height);

                        // Auto-start decoder for small YUV ImageReaders (the analysis pipeline)
                        // These are created AFTER camera session starts and never go through addTarget,
                        // so process_camera2_play() never feeds them. We must feed them directly.
                        if (format == 35 && width <= 640 && height <= 640) {
                            File file = new File(video_path + "virtual.mp4");
                            File control_file = new File(video_path + "disable.jpg");
                            if (file.exists() && !control_file.exists()) {
                                XposedBridge.log("Logitech C920: [ImageReader] Small YUV reader detected (" + width + "x" + height +
                                    ") — auto-starting analysis decoder (Surface mode)");

                                // Stop any existing analysis decoder
                                if (analysisDecoder != null) {
                                    analysisDecoder.stopDecode();
                                    analysisDecoder = null;
                                }
                                analysisReaderSurface = surface;

                                analysisDecoder = new VideoToFrames();
                                try {
                                    analysisDecoder.setSaveFrames("null", OutputImageFormat.NV21);
                                    analysisDecoder.set_surfcae(analysisReaderSurface);
                                    analysisDecoder.setSegmentBoundaries(currentSegmentStart, currentSegmentEnd);
                                    XposedBridge.log("Logitech C920: [ImageReader] Analysis decoder starting for " +
                                        width + "x" + height + " phase=" + currentCapturePhase);
                                    analysisDecoder.decode(video_path + "virtual.mp4");
                                } catch (Throwable throwable) {
                                    XposedBridge.log("Logitech C920: [ImageReader] Analysis decoder error: " + throwable);
                                }
                            }
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("Logitech C920: [ImageReader] Failed to track surface: " + t);
                    }
                }
            }
        });


        try {
            XposedHelpers.findAndHookMethod("android.hardware.camera2.CameraCaptureSession.CaptureCallback", lpparam.classLoader, "onCaptureFailed", CameraCaptureSession.class, CaptureRequest.class, CaptureFailure.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            XposedBridge.log("Logitech C920: onCaptureFailed" + "原因：" + ((CaptureFailure) param.args[2]).getReason());
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [onCaptureFailed hook] Failed: " + t.getMessage());
        }

        // ==================== HOOK J: Replace YuvImage at a0.a(ImageProxy) ====================
        // In iad-2.2.0_light, a0.a(ImageProxy) converts camera frames to NV21 YuvImage.
        // This YuvImage is then used for BOTH the main JPEG (photo/controlPhoto) AND the
        // 9 spatial crops. Hooking here replaces ALL image data in one shot.
        try {
            Class<?> a0Class = lpparam.classLoader.loadClass("net.idrnd.face.iad.capture.internal.a0");
            // a0.a is static, takes ImageProxy, returns YuvImage
            Method a0Method = null;
            for (Method m : a0Class.getDeclaredMethods()) {
                if (m.getReturnType().getName().equals("android.graphics.YuvImage") && m.getParameterTypes().length == 1) {
                    a0Method = m;
                    break;
                }
            }

            if (a0Method != null) {
                XposedBridge.log("Logitech C920: [HOOK-J] Found a0.a(ImageProxy)->YuvImage, hooking...");
                XposedBridge.hookMethod(a0Method, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            XposedBridge.log("Logitech C920: [HOOK-J] afterHookedMethod CALLED, iadHookActive=" + iadHookActive);
                            android.graphics.YuvImage result = (android.graphics.YuvImage) param.getResult();
                            if (result == null) return;

                            // === RECORDING MODE ===
                            // When virtual.mp4 absent + record_nv21.txt exists, save genuine NV21 frames
                            if (!iadHookActive) {
                                java.io.File recordFlag = new java.io.File(video_path + "frames/record_nv21.txt");
                                if (recordFlag.exists() && nv21RecordCount < MAX_RECORD_FRAMES) {
                                    try {
                                        byte[] nv21Data = result.getYuvData();
                                        int w = result.getWidth();
                                        int h = result.getHeight();
                                        String filename = video_path + "frames/recorded_" + nv21RecordCount + ".nv21";
                                        java.io.FileOutputStream fos = new java.io.FileOutputStream(filename);
                                        fos.write(nv21Data);
                                        fos.close();
                                        if (nv21RecordCount == 0) {
                                            // Save dimensions
                                            String dimFile = video_path + "frames/recorded_dims.txt";
                                            java.io.FileWriter fw = new java.io.FileWriter(dimFile);
                                            fw.write(w + "x" + h);
                                            fw.close();
                                        }
                                        nv21RecordCount++;
                                        XposedBridge.log("Logitech C920: [HOOK-J] RECORDED genuine NV21 frame " +
                                            (nv21RecordCount - 1) + ": " + w + "x" + h +
                                            " (" + nv21Data.length + " bytes)");
                                        if (nv21RecordCount >= MAX_RECORD_FRAMES) {
                                            XposedBridge.log("Logitech C920: [HOOK-J] Recording complete! " +
                                                MAX_RECORD_FRAMES + " frames saved. Remove record_nv21.txt and add virtual.mp4 to replay.");
                                        }
                                    } catch (Throwable t) {
                                        XposedBridge.log("Logitech C920: [HOOK-J] Record error: " + t);
                                    }
                                }
                                return;
                            }

                            // === REPLAY MODE ===
                            // Priority 1: Synth NV21 (pre-generated on PC with Poisson noise, no codec)
                            // Priority 2: Video-extracted NV21 (direct MediaCodec decode)
                            // Priority 3: JPEG-decoded fallback (IadFrameInjector)

                            // Load synth NV21 on first call (pre-loaded from disk, instant)
                            if (synthNv21Frames == null) {
                                loadSynthNv21Frames();
                            }

                            // Load video-extracted NV21 on first call (fallback)
                            if (videoNv21Frames == null && !videoNv21Extracting) {
                                loadVideoNv21Frames();
                            }

                            iadConvertCallCount++;

                            // Priority 1: Synth NV21 frames (round-robin cycling)
                            if (synthNv21Frames != null && synthNv21FrameCount > 0) {
                                int frameIdx = iadConvertCallCount % synthNv21FrameCount;
                                int[] strides = new int[]{synthNv21Width, synthNv21Width};
                                android.graphics.YuvImage replacement = new android.graphics.YuvImage(
                                    synthNv21Frames[frameIdx], android.graphics.ImageFormat.NV21,
                                    synthNv21Width, synthNv21Height, strides);
                                param.setResult(replacement);

                                if (iadConvertCallCount <= 10) {
                                    XposedBridge.log("Logitech C920: [HOOK-J] SYNTH-NV21 frame " + frameIdx +
                                        "/" + synthNv21FrameCount + ": " +
                                        synthNv21Width + "x" + synthNv21Height +
                                        " count=" + iadConvertCallCount);
                                }
                            } else if (videoNv21Frames != null && videoNv21FrameCount > 0) {
                                int frameIdx = iadConvertCallCount % videoNv21FrameCount;
                                int[] strides = new int[]{videoNv21Width, videoNv21Width};
                                android.graphics.YuvImage replacement = new android.graphics.YuvImage(
                                    videoNv21Frames[frameIdx], android.graphics.ImageFormat.NV21,
                                    videoNv21Width, videoNv21Height, strides);
                                param.setResult(replacement);

                                if (iadConvertCallCount <= 10) {
                                    XposedBridge.log("Logitech C920: [HOOK-J] VIDEO-NV21 frame " + frameIdx +
                                        "/" + videoNv21FrameCount + ": " +
                                        videoNv21Width + "x" + videoNv21Height +
                                        " count=" + iadConvertCallCount);
                                }
                            } else {
                                // Priority 3: Fallback to JPEG-decoded frames from IadFrameInjector
                                if (iadFrameInjector != null && iadFrameInjector.isReady()) {
                                    int frameIdx = (iadConvertCallCount % 2 == 0) ? 1 : 0;
                                    byte[] nv21 = iadFrameInjector.getNv21Bytes(frameIdx);
                                    int w = iadFrameInjector.getWidth();
                                    int h = iadFrameInjector.getHeight();
                                    int[] strides = new int[]{w, w};
                                    android.graphics.YuvImage replacement = new android.graphics.YuvImage(
                                        nv21, android.graphics.ImageFormat.NV21, w, h, strides);
                                    param.setResult(replacement);

                                    if (iadConvertCallCount <= 10) {
                                        XposedBridge.log("Logitech C920: [HOOK-J] FALLBACK JPEG frame " + frameIdx +
                                            ": " + w + "x" + h + " count=" + iadConvertCallCount);
                                    }
                                }
                            }
                        } catch (Throwable t) {
                            if (iadConvertCallCount <= 10) {
                                XposedBridge.log("Logitech C920: [HOOK-J] Error: " + t);
                            }
                        }
                    }
                });
                XposedBridge.log("Logitech C920: [HOOK-J] Hooked a0.a -> YuvImage replacement ready");
            } else {
                XposedBridge.log("Logitech C920: [HOOK-J] ERROR: a0.a(ImageProxy)->YuvImage method NOT FOUND");
            }
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [HOOK-J] Failed to set up Hook J: " + t);
        }

        // ==================== HOOK K: Fix ImageInfo.rotationDegrees for virtual camera ====================
        try {
            Class<?> immutableImageInfoClass = lpparam.classLoader.loadClass("androidx.camera.core.ImmutableImageInfo");
            XposedHelpers.findAndHookMethod(immutableImageInfoClass, "getRotationDegrees", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    if (iadHookActive) {
                        int original = (Integer) param.getResult();
                        if (original == 0) {
                            param.setResult(270);
                            XposedBridge.log("Logitech C920: [HOOK-K] Fixed rotationDegrees: 0 -> 270");
                        }
                    }
                }
            });
            XposedBridge.log("Logitech C920: [HOOK-K] Hooked ImmutableImageInfo.getRotationDegrees()");
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [HOOK-K] Failed: " + t);
        }

        // QR Code Bypass Hook
        hookZXingQRScanner(lpparam);

        // ==================== DIAGNOSTIC: Camera Resolution + Root Check ====================
        try {
            // Hook c.b(Context) - log front camera resolutions sent in payload
            XposedHelpers.findAndHookMethod("net.idrnd.face.iad.capture.internal.c", lpparam.classLoader,
                "b", android.content.Context.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        java.util.ArrayList<?> result = (java.util.ArrayList<?>) param.getResult();
                        StringBuilder sb = new StringBuilder("[DIAG-CAM] Front camera resolutions (");
                        sb.append(result != null ? result.size() : 0).append(" entries): [");
                        if (result != null) {
                            for (int i = 0; i < result.size(); i++) {
                                Object l1Obj = result.get(i);
                                java.lang.reflect.Field wField = l1Obj.getClass().getDeclaredField("width_");
                                java.lang.reflect.Field hField = l1Obj.getClass().getDeclaredField("height_");
                                wField.setAccessible(true);
                                hField.setAccessible(true);
                                if (i > 0) sb.append(", ");
                                sb.append(wField.getInt(l1Obj)).append("x").append(hField.getInt(l1Obj));
                            }
                        }
                        sb.append("]");
                        XposedBridge.log("Logitech C920: " + sb.toString());
                    }
                });
            XposedBridge.log("Logitech C920: [DIAG-CAM] Hooked c.b(Context) for resolution logging");
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [DIAG-CAM] Failed to hook c.b: " + t);
        }

        try {
            // Hook t2.c() - log root detection result
            XposedHelpers.findAndHookMethod("net.idrnd.face.iad.capture.internal.t2", lpparam.classLoader,
                "c", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        boolean result = (Boolean) param.getResult();
                        XposedBridge.log("Logitech C920: [DIAG-ROOT] t2.c() rootCheck = " + result);
                        if (result) {
                            // Force false if Shamiko failed
                            param.setResult(false);
                            XposedBridge.log("Logitech C920: [DIAG-ROOT] FORCED rootCheck to false!");
                        }
                    }
                });
            XposedBridge.log("Logitech C920: [DIAG-ROOT] Hooked t2.c() for root detection logging");
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [DIAG-ROOT] Failed to hook t2.c: " + t);
        }

        try {
            // Hook CameraManager.getCameraIdList() - log camera IDs
            XposedHelpers.findAndHookMethod("android.hardware.camera2.CameraManager", lpparam.classLoader,
                "getCameraIdList", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        String[] ids = (String[]) param.getResult();
                        XposedBridge.log("Logitech C920: [DIAG-CAM] getCameraIdList: " + java.util.Arrays.toString(ids));
                    }
                });
            XposedBridge.log("Logitech C920: [DIAG-CAM] Hooked CameraManager.getCameraIdList()");
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [DIAG-CAM] Failed to hook getCameraIdList: " + t);
        }
    }

    private static void loadRecordedNv21Frames() {
        try {
            String framesDir = video_path + "frames/";
            java.io.File dimFile = new java.io.File(framesDir + "recorded_dims.txt");
            if (!dimFile.exists()) {
                XposedBridge.log("Logitech C920: [HOOK-J] No recorded NV21 frames found (no recorded_dims.txt)");
                recordedNv21Frames = new byte[0][];
                return;
            }
            // Read dimensions
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(dimFile));
            String dims = br.readLine().trim();
            br.close();
            String[] parts = dims.split("x");
            recordedNv21Width = Integer.parseInt(parts[0]);
            recordedNv21Height = Integer.parseInt(parts[1]);

            // Count available frames
            int count = 0;
            while (new java.io.File(framesDir + "recorded_" + count + ".nv21").exists()) {
                count++;
            }
            if (count == 0) {
                XposedBridge.log("Logitech C920: [HOOK-J] No recorded NV21 frame files found");
                recordedNv21Frames = new byte[0][];
                return;
            }

            recordedNv21Frames = new byte[count][];
            int expectedSize = recordedNv21Width * recordedNv21Height * 3 / 2;
            for (int i = 0; i < count; i++) {
                java.io.File f = new java.io.File(framesDir + "recorded_" + i + ".nv21");
                java.io.FileInputStream fis = new java.io.FileInputStream(f);
                recordedNv21Frames[i] = new byte[(int) f.length()];
                fis.read(recordedNv21Frames[i]);
                fis.close();
            }
            recordedNv21FrameCount = count;
            XposedBridge.log("Logitech C920: [HOOK-J] Loaded " + count + " recorded NV21 frames (" +
                recordedNv21Width + "x" + recordedNv21Height + ", " + expectedSize + " bytes each)");
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [HOOK-J] Error loading recorded frames: " + t);
            recordedNv21Frames = new byte[0][];
        }
    }

    /**
     * Load video-extracted NV21 frames, or trigger extraction if not yet done.
     * These are decoded directly from MediaCodec's YUV output — no JPEG, no RGB.
     */
    private static void loadVideoNv21Frames() {
        String framesDir = video_path + "frames/";
        java.io.File dimFile = new java.io.File(framesDir + "video_nv21_dims.txt");

        if (dimFile.exists()) {
            // Already extracted — load from disk
            try {
                java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(dimFile));
                String dims = br.readLine().trim();
                br.close();
                String[] parts = dims.split("x");
                videoNv21Width = Integer.parseInt(parts[0]);
                videoNv21Height = Integer.parseInt(parts[1]);

                int count = 0;
                while (new java.io.File(framesDir + "video_nv21_" + count + ".nv21").exists()) {
                    count++;
                }
                if (count == 0) {
                    XposedBridge.log("Logitech C920: [HOOK-J] video_nv21_dims.txt exists but no frame files");
                    videoNv21Frames = new byte[0][];
                    return;
                }

                videoNv21Frames = new byte[count][];
                for (int i = 0; i < count; i++) {
                    java.io.File f = new java.io.File(framesDir + "video_nv21_" + i + ".nv21");
                    java.io.FileInputStream fis = new java.io.FileInputStream(f);
                    videoNv21Frames[i] = new byte[(int) f.length()];
                    fis.read(videoNv21Frames[i]);
                    fis.close();
                }
                videoNv21FrameCount = count;
                XposedBridge.log("Logitech C920: [HOOK-J] Loaded " + count + " video-extracted NV21 frames (" +
                    videoNv21Width + "x" + videoNv21Height + ")");
            } catch (Throwable t) {
                XposedBridge.log("Logitech C920: [HOOK-J] Error loading video NV21 frames: " + t);
                videoNv21Frames = new byte[0][];
            }
        } else {
            // Not yet extracted — trigger extraction in background
            videoNv21Extracting = true;
            XposedBridge.log("Logitech C920: [HOOK-J] Video NV21 frames not found, triggering extraction...");
            new Thread(() -> {
                try {
                    String videoFile = video_path + "virtual.mp4";
                    // Video is 1920x1080 with rotation metadata → auto-detected
                    boolean ok = VideoNv21Extractor.extract(videoFile, framesDir, 30);
                    if (ok) {
                        XposedBridge.log("Logitech C920: [HOOK-J] Video NV21 extraction complete, loading...");
                        loadVideoNv21Frames();  // Recursive call to load the now-existing files
                    } else {
                        XposedBridge.log("Logitech C920: [HOOK-J] Video NV21 extraction FAILED");
                        videoNv21Frames = new byte[0][];
                    }
                } catch (Throwable t) {
                    XposedBridge.log("Logitech C920: [HOOK-J] Extraction thread error: " + t);
                    videoNv21Frames = new byte[0][];
                } finally {
                    videoNv21Extracting = false;
                }
            }, "video-nv21-extract").start();
        }
    }

    /**
     * Load pre-generated synth NV21 frames (created on PC with Poisson noise, no codec on device).
     * These are raw NV21 byte arrays with per-pixel noise variation.
     */
    private static void loadSynthNv21Frames() {
        String framesDir = video_path + "frames/";
        java.io.File dimFile = new java.io.File(framesDir + "synth_nv21_dims.txt");

        if (!dimFile.exists()) {
            XposedBridge.log("Logitech C920: [HOOK-J] No synth NV21 frames found (no synth_nv21_dims.txt)");
            synthNv21Frames = new byte[0][];
            return;
        }

        try {
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(dimFile));
            String dims = br.readLine().trim();
            br.close();
            String[] parts = dims.split("x");
            synthNv21Width = Integer.parseInt(parts[0]);
            synthNv21Height = Integer.parseInt(parts[1]);

            int count = 0;
            while (new java.io.File(framesDir + "synth_nv21_" + count + ".nv21").exists()) {
                count++;
            }
            if (count == 0) {
                XposedBridge.log("Logitech C920: [HOOK-J] synth_nv21_dims.txt exists but no frame files");
                synthNv21Frames = new byte[0][];
                return;
            }

            synthNv21Frames = new byte[count][];
            for (int i = 0; i < count; i++) {
                java.io.File f = new java.io.File(framesDir + "synth_nv21_" + i + ".nv21");
                java.io.FileInputStream fis = new java.io.FileInputStream(f);
                synthNv21Frames[i] = new byte[(int) f.length()];
                fis.read(synthNv21Frames[i]);
                fis.close();
            }
            synthNv21FrameCount = count;
            XposedBridge.log("Logitech C920: [HOOK-J] Loaded " + count + " synth NV21 frames (" +
                synthNv21Width + "x" + synthNv21Height + ", " + synthNv21Frames[0].length + " bytes each)");
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [HOOK-J] Error loading synth NV21 frames: " + t);
            synthNv21Frames = new byte[0][];
        }
    }

    private void process_camera2_play() {

        if (c2_reader_Surfcae != null) {
            // Log which surface we're feeding
            int[] readerInfo = imageReaderSurfaceInfo.get(c2_reader_Surfcae);
            if (readerInfo != null) {
                XposedBridge.log("Logitech C920: [Camera2] Feeding reader surface: format=" + readerInfo[0] +
                    " (" + (readerInfo[0] == 35 ? "YUV_420_888" : "format_" + readerInfo[0]) + ")" +
                    " size=" + readerInfo[1] + "x" + readerInfo[2]);
            } else {
                XposedBridge.log("Logitech C920: [Camera2] Feeding reader surface (format unknown — not in tracking map)");
            }

            if (c2_hw_decode_obj != null) {
                c2_hw_decode_obj.stopDecode();
                c2_hw_decode_obj = null;
            }

            c2_hw_decode_obj = new VideoToFrames();
            try {
                if (imageReaderFormat == 256) {
                    c2_hw_decode_obj.setSaveFrames("null", OutputImageFormat.JPEG);
                } else {
                    c2_hw_decode_obj.setSaveFrames("null", OutputImageFormat.NV21);
                }
                c2_hw_decode_obj.set_surfcae(c2_reader_Surfcae);
                // Set segment boundaries based on current capture phase
                c2_hw_decode_obj.setSegmentBoundaries(currentSegmentStart, currentSegmentEnd);
                XposedBridge.log("Logitech C920: [Camera2] Starting video decode for phase: " + currentCapturePhase + 
                    " (segment: " + (currentSegmentStart / 1_000_000) + "s - " + (currentSegmentEnd / 1_000_000) + "s)");
                c2_hw_decode_obj.decode(video_path + "virtual.mp4");
            } catch (Throwable throwable) {
                XposedBridge.log("Logitech C920: " + throwable);
            }
        }

        if (c2_reader_Surfcae_1 != null) {
            if (c2_hw_decode_obj_1 != null) {
                c2_hw_decode_obj_1.stopDecode();
                c2_hw_decode_obj_1 = null;
            }

            c2_hw_decode_obj_1 = new VideoToFrames();
            try {
                if (imageReaderFormat == 256) {
                    c2_hw_decode_obj_1.setSaveFrames("null", OutputImageFormat.JPEG);
                } else {
                    c2_hw_decode_obj_1.setSaveFrames("null", OutputImageFormat.NV21);
                }
                c2_hw_decode_obj_1.set_surfcae(c2_reader_Surfcae_1);
                // Set segment boundaries based on current capture phase
                c2_hw_decode_obj_1.setSegmentBoundaries(currentSegmentStart, currentSegmentEnd);
                XposedBridge.log("Logitech C920: [Camera2] Starting video decode (instance 2) for phase: " + currentCapturePhase + 
                    " (segment: " + (currentSegmentStart / 1_000_000) + "s - " + (currentSegmentEnd / 1_000_000) + "s)");
                c2_hw_decode_obj_1.decode(video_path + "virtual.mp4");
            } catch (Throwable throwable) {
                XposedBridge.log("Logitech C920: " + throwable);
            }
        }


        if (c2_preview_Surfcae != null) {
            if (c2_player == null) {
                c2_player = new MediaPlayer();
            } else {
                c2_player.release();
                c2_player = new MediaPlayer();
            }
            c2_player.setSurface(c2_preview_Surfcae);
            File sfile = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no-silent.jpg");
            if (!sfile.exists()) {
                c2_player.setVolume(0, 0);
            }
            c2_player.setLooping(true);

            try {
                c2_player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                    public void onPrepared(MediaPlayer mp) {
                        // Seek to segment start before starting playback
                        int seekPositionMs = (int)(currentSegmentStart / 1000);
                        if (seekPositionMs > 0) {
                            c2_player.seekTo(seekPositionMs);
                            XposedBridge.log("Logitech C920: [MediaPlayer] Seeking to " + seekPositionMs + "ms for phase: " + currentCapturePhase);
                        }
                        c2_player.start();
                    }
                });
                c2_player.setDataSource(video_path + "virtual.mp4");
                c2_player.prepare();
            } catch (Exception e) {
                XposedBridge.log("Logitech C920: [c2player][" + c2_preview_Surfcae.toString() + "]" + e);
            }
        }

        if (c2_preview_Surfcae_1 != null) {
            if (c2_player_1 == null) {
                c2_player_1 = new MediaPlayer();
            } else {
                c2_player_1.release();
                c2_player_1 = new MediaPlayer();
            }
            c2_player_1.setSurface(c2_preview_Surfcae_1);
            File sfile = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no-silent.jpg");
            if (!sfile.exists()) {
                c2_player_1.setVolume(0, 0);
            }
            c2_player_1.setLooping(true);

            try {
                c2_player_1.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                    public void onPrepared(MediaPlayer mp) {
                        // Seek to segment start before starting playback
                        int seekPositionMs = (int)(currentSegmentStart / 1000);
                        if (seekPositionMs > 0) {
                            c2_player_1.seekTo(seekPositionMs);
                            XposedBridge.log("Logitech C920: [MediaPlayer_1] Seeking to " + seekPositionMs + "ms for phase: " + currentCapturePhase);
                        }
                        c2_player_1.start();
                    }
                });
                c2_player_1.setDataSource(video_path + "virtual.mp4");
                c2_player_1.prepare();
            } catch (Exception e) {
                XposedBridge.log("Logitech C920: [c2player1]" + "[ " + c2_preview_Surfcae_1.toString() + "]" + e);
            }
        }
        XposedBridge.log("Logitech C920: Camera2处理过程完全执行");
    }

    private Surface create_virtual_surface() {
        if (need_recreate) {
            if (c2_virtual_surfaceTexture != null) {
                c2_virtual_surfaceTexture.release();
                c2_virtual_surfaceTexture = null;
            }
            if (c2_virtual_surface != null) {
                c2_virtual_surface.release();
                c2_virtual_surface = null;
            }
            c2_virtual_surfaceTexture = new SurfaceTexture(15);
            c2_virtual_surface = new Surface(c2_virtual_surfaceTexture);
            need_recreate = false;
        } else {
            if (c2_virtual_surface == null) {
                need_recreate = true;
                c2_virtual_surface = create_virtual_surface();
            }
        }
        XposedBridge.log("Logitech C920: 【重建垃圾场】" + c2_virtual_surface.toString());
        return c2_virtual_surface;
    }

    private void process_camera2_init(Class hooked_class) {

        XposedHelpers.findAndHookMethod(hooked_class, "onOpened", CameraDevice.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                need_recreate = true;
                create_virtual_surface();
                if (c2_player != null) {
                    c2_player.stop();
                    c2_player.reset();
                    c2_player.release();
                    c2_player = null;
                }
                if (c2_hw_decode_obj_1 != null) {
                    c2_hw_decode_obj_1.stopDecode();
                    c2_hw_decode_obj_1 = null;
                }
                if (c2_hw_decode_obj != null) {
                    c2_hw_decode_obj.stopDecode();
                    c2_hw_decode_obj = null;
                }
                if (c2_player_1 != null) {
                    c2_player_1.stop();
                    c2_player_1.reset();
                    c2_player_1.release();
                    c2_player_1 = null;
                }
                c2_preview_Surfcae_1 = null;
                c2_reader_Surfcae_1 = null;
                c2_reader_Surfcae = null;
                c2_preview_Surfcae = null;
                is_first_hook_build = true;
                XposedBridge.log("Logitech C920: 打开相机C2");

                File file = new File(video_path + "virtual.mp4");
                File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                need_to_show_toast = !toast_control.exists();
                if (!file.exists()) {
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "不存在替换视频\n" + toast_content.getPackageName() + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    return;
                }
                XposedHelpers.findAndHookMethod(param.args[0].getClass(), "createCaptureSession", List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam paramd) throws Throwable {
                        if (paramd.args[0] != null) {
                            XposedBridge.log("Logitech C920: createCaptureSession创捷捕获，原始:" + paramd.args[0].toString() + "虚拟：" + c2_virtual_surface.toString());
                            paramd.args[0] = Arrays.asList(c2_virtual_surface);
                            if (paramd.args[1] != null) {
                                process_camera2Session_callback((CameraCaptureSession.StateCallback) paramd.args[1]);
                            }
                        }
                    }
                });

/*                XposedHelpers.findAndHookMethod(param.args[0].getClass(), "close", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam paramd) throws Throwable {
                        XposedBridge.log("Logitech C920: C2 session ended");
                        if (c2_hw_decode_obj != null) {
                            c2_hw_decode_obj.stopDecode();
                            c2_hw_decode_obj = null;
                        }
                        if (c2_hw_decode_obj_1 != null) {
                            c2_hw_decode_obj_1.stopDecode();
                            c2_hw_decode_obj_1 = null;
                        }
                        if (c2_player != null) {
                            c2_player.release();
                            c2_player = null;
                        }
                        if (c2_player_1 != null){
                            c2_player_1.release();
                            c2_player_1 = null;
                        }
                        c2_preview_Surfcae_1 = null;
                        c2_reader_Surfcae_1 = null;
                        c2_reader_Surfcae = null;
                        c2_preview_Surfcae = null;
                        need_recreate = true;
                        is_first_hook_build= true;
                    }
                });*/

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    XposedHelpers.findAndHookMethod(param.args[0].getClass(), "createCaptureSessionByOutputConfigurations", List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                            super.beforeHookedMethod(param);
                            if (param.args[0] != null) {
                                outputConfiguration = new OutputConfiguration(c2_virtual_surface);
                                param.args[0] = Arrays.asList(outputConfiguration);

                                XposedBridge.log("Logitech C920: 执行了createCaptureSessionByOutputConfigurations-144777");
                                if (param.args[1] != null) {
                                    process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[1]);
                                }
                            }
                        }
                    });
                }


                    XposedHelpers.findAndHookMethod(param.args[0].getClass(), "createConstrainedHighSpeedCaptureSession", List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                            super.beforeHookedMethod(param);
                            if (param.args[0] != null) {
                                param.args[0] = Arrays.asList(c2_virtual_surface);
                                XposedBridge.log("Logitech C920: 执行了 createConstrainedHighSpeedCaptureSession -5484987");
                                if (param.args[1] != null) {
                                    process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[1]);
                                }
                            }
                        }
                    });


                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    XposedHelpers.findAndHookMethod(param.args[0].getClass(), "createReprocessableCaptureSession", InputConfiguration.class, List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                            super.beforeHookedMethod(param);
                            if (param.args[1] != null) {
                                param.args[1] = Arrays.asList(c2_virtual_surface);
                                XposedBridge.log("Logitech C920: 执行了 createReprocessableCaptureSession ");
                                if (param.args[2] != null) {
                                    process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[2]);
                                }
                            }
                        }
                    });
                }


                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    XposedHelpers.findAndHookMethod(param.args[0].getClass(), "createReprocessableCaptureSessionByConfigurations", InputConfiguration.class, List.class, CameraCaptureSession.StateCallback.class, Handler.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                            super.beforeHookedMethod(param);
                            if (param.args[1] != null) {
                                outputConfiguration = new OutputConfiguration(c2_virtual_surface);
                                param.args[0] = Arrays.asList(outputConfiguration);
                                XposedBridge.log("Logitech C920: 执行了 createReprocessableCaptureSessionByConfigurations");
                                if (param.args[2] != null) {
                                    process_camera2Session_callback((CameraCaptureSession.StateCallback) param.args[2]);
                                }
                            }
                        }
                    });
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    XposedHelpers.findAndHookMethod(param.args[0].getClass(), "createCaptureSession", SessionConfiguration.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                            super.beforeHookedMethod(param);
                            if (param.args[0] != null) {
                                XposedBridge.log("Logitech C920: 执行了 createCaptureSession -5484987");
                                sessionConfiguration = (SessionConfiguration) param.args[0];
                                outputConfiguration = new OutputConfiguration(c2_virtual_surface);
                                fake_sessionConfiguration = new SessionConfiguration(sessionConfiguration.getSessionType(),
                                        Arrays.asList(outputConfiguration),
                                        sessionConfiguration.getExecutor(),
                                        sessionConfiguration.getStateCallback());
                                param.args[0] = fake_sessionConfiguration;
                                process_camera2Session_callback(sessionConfiguration.getStateCallback());
                            }
                        }
                    });
                }
            }
        });


        XposedHelpers.findAndHookMethod(hooked_class, "onError", CameraDevice.class, int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                XposedBridge.log("Logitech C920: 相机错误onerror：" + (int) param.args[1]);
            }

        });


        XposedHelpers.findAndHookMethod(hooked_class, "onDisconnected", CameraDevice.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                XposedBridge.log("Logitech C920: 相机断开onDisconnected ：");
            }

        });


    }

    private void process_a_shot_jpeg(XC_MethodHook.MethodHookParam param, int index) {
        try {
            XposedBridge.log("Logitech C920: 第二个jpeg:" + param.args[index].toString());
        } catch (Exception eee) {
            XposedBridge.log("Logitech C920: " + eee);

        }
        Class callback = param.args[index].getClass();

        XposedHelpers.findAndHookMethod(callback, "onPictureTaken", byte[].class, android.hardware.Camera.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam paramd) throws Throwable {
                try {
                    Camera loaclcam = (Camera) paramd.args[1];
                    onemwidth = loaclcam.getParameters().getPreviewSize().width;
                    onemhight = loaclcam.getParameters().getPreviewSize().height;
                    XposedBridge.log("Logitech C920: JPEG拍照回调初始化：宽：" + onemwidth + "高：" + onemhight + "对应的类：" + loaclcam.toString());
                    File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                    need_to_show_toast = !toast_control.exists();
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "发现拍照\n宽：" + onemwidth + "\n高：" + onemhight + "\n格式：JPEG", Toast.LENGTH_SHORT).show();
                        } catch (Exception e) {
                            XposedBridge.log("Logitech C920: [toast]" + e.toString());
                        }
                    }
                    File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                    if (control_file.exists()) {
                        return;
                    }

                    Bitmap pict = getBMP(video_path + "1000.bmp");
                    ByteArrayOutputStream temp_array = new ByteArrayOutputStream();
                    pict.compress(Bitmap.CompressFormat.JPEG, 100, temp_array);
                    byte[] jpeg_data = temp_array.toByteArray();
                    paramd.args[0] = jpeg_data;
                } catch (Exception ee) {
                    XposedBridge.log("Logitech C920: " + ee.toString());
                }
            }
        });
    }

    private void process_a_shot_YUV(XC_MethodHook.MethodHookParam param) {
        try {
            XposedBridge.log("Logitech C920: 发现拍照YUV:" + param.args[1].toString());
        } catch (Exception eee) {
            XposedBridge.log("Logitech C920: " + eee);
        }
        Class callback = param.args[1].getClass();
        XposedHelpers.findAndHookMethod(callback, "onPictureTaken", byte[].class, android.hardware.Camera.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam paramd) throws Throwable {
                try {
                    Camera loaclcam = (Camera) paramd.args[1];
                    onemwidth = loaclcam.getParameters().getPreviewSize().width;
                    onemhight = loaclcam.getParameters().getPreviewSize().height;
                    XposedBridge.log("Logitech C920: YUV拍照回调初始化：宽：" + onemwidth + "高：" + onemhight + "对应的类：" + loaclcam.toString());
                    File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                    need_to_show_toast = !toast_control.exists();
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "发现拍照\n宽：" + onemwidth + "\n高：" + onemhight + "\n格式：YUV_420_888", Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
                    if (control_file.exists()) {
                        return;
                    }
                    input = getYUVByBitmap(getBMP(video_path + "1000.bmp"));
                    paramd.args[0] = input;
                } catch (Exception ee) {
                    XposedBridge.log("Logitech C920: " + ee.toString());
                }
            }
        });
    }

    private void process_callback(XC_MethodHook.MethodHookParam param) {
        Class preview_cb_class = param.args[0].getClass();
        int need_stop = 0;
        File control_file = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "disable.jpg");
        if (control_file.exists()) {
            need_stop = 1;
        }
        File file = new File(video_path + "virtual.mp4");
        File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
        need_to_show_toast = !toast_control.exists();
        if (!file.exists()) {
            if (toast_content != null && need_to_show_toast) {
                try {
                    Toast.makeText(toast_content, "不存在替换视频\n" + toast_content.getPackageName() + "当前路径：" + video_path, Toast.LENGTH_SHORT).show();
                } catch (Exception ee) {
                    XposedBridge.log("Logitech C920: [toast]" + ee);
                }
            }
            need_stop = 1;
        }
        int finalNeed_stop = need_stop;
        XposedHelpers.findAndHookMethod(preview_cb_class, "onPreviewFrame", byte[].class, android.hardware.Camera.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam paramd) throws Throwable {
                Camera localcam = (android.hardware.Camera) paramd.args[1];
                if (localcam.equals(camera_onPreviewFrame)) {
                    while (data_buffer == null) {
                    }
                    System.arraycopy(data_buffer, 0, paramd.args[0], 0, Math.min(data_buffer.length, ((byte[]) paramd.args[0]).length));
                } else {
                    camera_callback_calss = preview_cb_class;
                    camera_onPreviewFrame = (android.hardware.Camera) paramd.args[1];
                    mwidth = camera_onPreviewFrame.getParameters().getPreviewSize().width;
                    mhight = camera_onPreviewFrame.getParameters().getPreviewSize().height;
                    int frame_Rate = camera_onPreviewFrame.getParameters().getPreviewFrameRate();
                    XposedBridge.log("Logitech C920: 帧预览回调初始化：宽：" + mwidth + " 高：" + mhight + " 帧率：" + frame_Rate);
                    File toast_control = new File(Environment.getExternalStorageDirectory().getPath() + "/DCIM/Camera1/" + "no_toast.jpg");
                    need_to_show_toast = !toast_control.exists();
                    if (toast_content != null && need_to_show_toast) {
                        try {
                            Toast.makeText(toast_content, "发现预览\n宽：" + mwidth + "\n高：" + mhight + "\n" + "需要视频分辨率与其完全相同", Toast.LENGTH_SHORT).show();
                        } catch (Exception ee) {
                            XposedBridge.log("Logitech C920: [toast]" + ee.toString());
                        }
                    }
                    if (finalNeed_stop == 1) {
                        return;
                    }
                    if (hw_decode_obj != null) {
                        hw_decode_obj.stopDecode();
                    }
                    hw_decode_obj = new VideoToFrames();
                    hw_decode_obj.setSaveFrames("", OutputImageFormat.NV21);
                    hw_decode_obj.decode(video_path + "virtual.mp4");
                    while (data_buffer == null) {
                    }
                    System.arraycopy(data_buffer, 0, paramd.args[0], 0, Math.min(data_buffer.length, ((byte[]) paramd.args[0]).length));
                }

            }
        });

    }

    private void process_camera2Session_callback(CameraCaptureSession.StateCallback callback_calss){
        if (callback_calss == null){
            return;
        }
        XposedHelpers.findAndHookMethod(callback_calss.getClass(), "onConfigureFailed", CameraCaptureSession.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                XposedBridge.log("Logitech C920: onConfigureFailed ：" + param.args[0].toString());
            }

        });

        XposedHelpers.findAndHookMethod(callback_calss.getClass(), "onConfigured", CameraCaptureSession.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                XposedBridge.log("Logitech C920: onConfigured ：" + param.args[0].toString());
            }
        });

        XposedHelpers.findAndHookMethod( callback_calss.getClass(), "onClosed", CameraCaptureSession.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                XposedBridge.log("Logitech C920: onClosed ："+ param.args[0].toString());
            }
        });
    }



    //以下代码来源：https://blog.csdn.net/jacke121/article/details/73888732
    private Bitmap getBMP(String file) throws Throwable {
        return BitmapFactory.decodeFile(file);
    }

    private static byte[] rgb2YCbCr420(int[] pixels, int width, int height) {
        int len = width * height;
        // yuv格式数组大小，y亮度占len长度，u,v各占len/4长度。
        byte[] yuv = new byte[len * 3 / 2];
        int y, u, v;
        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                int rgb = (pixels[i * width + j]) & 0x00FFFFFF;
                int r = rgb & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = (rgb >> 16) & 0xFF;
                // 套用公式
                y = ((66 * r + 129 * g + 25 * b + 128) >> 8) + 16;
                u = ((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128;
                v = ((112 * r - 94 * g - 18 * b + 128) >> 8) + 128;
                y = y < 16 ? 16 : (Math.min(y, 255));
                u = u < 0 ? 0 : (Math.min(u, 255));
                v = v < 0 ? 0 : (Math.min(v, 255));
                // 赋值
                yuv[i * width + j] = (byte) y;
                yuv[len + (i >> 1) * width + (j & ~1)] = (byte) u;
                yuv[len + +(i >> 1) * width + (j & ~1) + 1] = (byte) v;
            }
        }
        return yuv;
    }

    private static byte[] getYUVByBitmap(Bitmap bitmap) {
        if (bitmap == null) {
            return null;
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int size = width * height;
        int[] pixels = new int[size];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        return rgb2YCbCr420(pixels, width, height);
    }

    // ========== Phase Detection Methods ==========
    
    private static void setupPhaseDetectionHooks(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedBridge.log("Logitech C920: [PHASE] Setting up phase detection hooks");
            
            // Hook Activity.onCreate to detect activity class names
            XposedHelpers.findAndHookMethod(
                "android.app.Activity",
                lpparam.classLoader,
                "onCreate",
                Bundle.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        Activity activity = (Activity) param.thisObject;
                        String className = activity.getClass().getName();
                        String simpleName = activity.getClass().getSimpleName();
                        
                        // Log all activity creations with timestamp
                        XposedBridge.log("Logitech C920: [PHASE] Activity.onCreate: " + className + 
                            " [" + System.currentTimeMillis() + "]");
                        
                        // Detect phase based on activity name patterns
                        detectPhaseFromActivityName(className, simpleName);
                    }
                }
            );
            
            // Hook Activity.onResume for lifecycle state changes
            XposedHelpers.findAndHookMethod(
                "android.app.Activity",
                lpparam.classLoader,
                "onResume",
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        Activity activity = (Activity) param.thisObject;
                        String className = activity.getClass().getName();
                        String simpleName = activity.getClass().getSimpleName();
                        
                        XposedBridge.log("Logitech C920: [PHASE] Activity.onResume: " + className + 
                            " [" + System.currentTimeMillis() + "]");
                        
                        // Re-detect phase on resume (app might have been backgrounded)
                        detectPhaseFromActivityName(className, simpleName);
                    }
                }
            );
            
            // Fallback: Hook Activity.setTitle for title-based detection
            XposedHelpers.findAndHookMethod(
                "android.app.Activity",
                lpparam.classLoader,
                "setTitle",
                CharSequence.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        Activity activity = (Activity) param.thisObject;
                        String title = param.args[0] != null ? param.args[0].toString() : "null";
                        String className = activity.getClass().getSimpleName();
                        
                        XposedBridge.log("Logitech C920: [PHASE] Activity.setTitle: " + title + 
                            " (Activity: " + className + ")");
                        
                        // Detect phase from title keywords
                        detectPhaseFromTitle(title);
                    }
                }
            );
            
            // Fallback: Hook TextView.setText for UI text analysis
            XposedHelpers.findAndHookMethod(
                "android.widget.TextView",
                lpparam.classLoader,
                "setText",
                CharSequence.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        CharSequence text = (CharSequence) param.args[0];
                        if (text != null && text.length() > 0) {
                            String textStr = text.toString();
                            
                            // Only log interesting text (potential capture instructions)
                            if (textStr.length() > 5 && textStr.length() < 100 &&
                                (textStr.contains("front") || textStr.contains("Front") ||
                                 textStr.contains("back") || textStr.contains("Back") ||
                                 textStr.contains("document") || textStr.contains("Document") ||
                                 textStr.contains("ID") || textStr.contains("card") ||
                                 textStr.contains("capture") || textStr.contains("Capture") ||
                                 textStr.contains("photo") || textStr.contains("Photo") ||
                                 textStr.contains("take") || textStr.contains("Take"))) {
                                
                                XposedBridge.log("Logitech C920: [PHASE] TextView.setText: \"" + textStr + "\"");
                                
                                // Detect phase from UI text
                                detectPhaseFromUIText(textStr);
                            }
                        }
                    }
                }
            );
            
            XposedBridge.log("Logitech C920: [PHASE] Phase detection hooks installed successfully");
            
        } catch (Throwable e) {
            XposedBridge.log("Logitech C920: [PHASE] Failed to setup phase detection: " + e);
        }
    }
    
    private static void detectPhaseFromActivityName(String fullClassName, String simpleName) {
        String oldPhase = currentCapturePhase;
        lastDetectedActivityName = simpleName;
        
        // Pattern matching for front-side capture
        if (fullClassName.contains("Front") || simpleName.contains("Front") ||
            fullClassName.contains("front") || simpleName.contains("front") ||
            fullClassName.toLowerCase().contains("frontside") ||
            fullClassName.toLowerCase().contains("front_side") ||
            fullClassName.toLowerCase().contains("frontdocument")) {
            
            updateCapturePhase(PHASE_FRONT, "Activity: " + simpleName);
        }
        // Pattern matching for back-side capture
        else if (fullClassName.contains("Back") || simpleName.contains("Back") ||
                 fullClassName.contains("back") || simpleName.contains("back") ||
                 fullClassName.toLowerCase().contains("backside") ||
                 fullClassName.toLowerCase().contains("back_side") ||
                 fullClassName.toLowerCase().contains("backdocument")) {
            
            updateCapturePhase(PHASE_BACK, "Activity: " + simpleName);
        }
        // Pattern matching for QR capture
        else if (fullClassName.contains("QR") || simpleName.contains("QR") ||
                 fullClassName.toLowerCase().contains("qrcode") ||
                 fullClassName.toLowerCase().contains("qrscan")) {
            
            updateCapturePhase(PHASE_QR, "Activity: " + simpleName);
        }
        // Generic camera/capture activity (might need refinement)
        else if (simpleName.contains("Camera") || simpleName.contains("Capture") ||
                 simpleName.contains("Document") || simpleName.contains("Photo")) {
            
            XposedBridge.log("Logitech C920: [PHASE] Generic capture activity detected: " + simpleName + 
                " (keeping phase: " + currentCapturePhase + ")");
        }
    }
    
    private static void detectPhaseFromTitle(String title) {
        if (title == null || title.isEmpty()) return;
        
        String titleLower = title.toLowerCase();
        
        if (titleLower.contains("front") && !titleLower.contains("back")) {
            updateCapturePhase(PHASE_FRONT, "Title: " + title);
        } else if (titleLower.contains("back") && !titleLower.contains("front")) {
            updateCapturePhase(PHASE_BACK, "Title: " + title);
        } else if (titleLower.contains("qr")) {
            updateCapturePhase(PHASE_QR, "Title: " + title);
        }
    }
    
    private static void detectPhaseFromUIText(String text) {
        if (text == null || text.isEmpty()) return;
        
        String textLower = text.toLowerCase();
        
        // More specific patterns to avoid false positives
        if ((textLower.contains("front") && textLower.contains("side")) ||
            (textLower.contains("front") && textLower.contains("document")) ||
            (textLower.contains("front") && textLower.contains("id"))) {
            
            updateCapturePhase(PHASE_FRONT, "UI Text: " + text);
        } else if ((textLower.contains("back") && textLower.contains("side")) ||
                   (textLower.contains("back") && textLower.contains("document")) ||
                   (textLower.contains("back") && textLower.contains("id"))) {
            
            updateCapturePhase(PHASE_BACK, "UI Text: " + text);
        }
    }
    
    private static void updateCapturePhase(String newPhase, String detectionSource) {
        if (!newPhase.equals(currentCapturePhase)) {
            String oldPhase = currentCapturePhase;
            currentCapturePhase = newPhase;
            
            // Update segment boundaries based on phase
            switch (newPhase) {
                case PHASE_FRONT:
                    currentSegmentStart = FRONT_SEGMENT_START_US;
                    currentSegmentEnd = FRONT_SEGMENT_END_US;
                    break;
                case PHASE_BACK:
                    currentSegmentStart = BACK_SEGMENT_START_US;
                    currentSegmentEnd = BACK_SEGMENT_END_US;
                    break;
                default:
                    // Keep current segments for unknown/QR phases
                    break;
            }
            
            XposedBridge.log("Logitech C920: [PHASE] ★★★ PHASE CHANGED: " + oldPhase + " → " + newPhase + 
                " (Source: " + detectionSource + ")");
            XposedBridge.log("Logitech C920: [PHASE] Video segment: " + 
                (currentSegmentStart / 1_000_000) + "s - " + (currentSegmentEnd / 1_000_000) + "s");
            
            // Mark that we need to reinitialize video with new segment
            is_first_hook_build = true;
        }
    }

    // ========== QR Code Bypass Methods ==========

    private static void hookZXingQRScanner(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            // Load the QR activity class
            Class<?> qrCaptureClass = XposedHelpers.findClass(
                "com.daon.trustsdk.activities.QRCaptureActivity",
                lpparam.classLoader
            );

            // Hook constructor to get activity reference
            XposedHelpers.findAndHookConstructor(
                qrCaptureClass,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        qrCaptureActivity = (Activity) param.thisObject;
                        XposedBridge.log("Logitech C920: [QR] QRCaptureActivity constructor called");
                    }
                }
            );

            // Hook parent class onResume for auto-injection
            Class<?> parentClass = qrCaptureClass.getSuperclass();
            for (Method method : parentClass.getDeclaredMethods()) {
                if (method.getName().equals("onResume")) {
                    XposedBridge.hookMethod(method, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                            Activity activity = (Activity) param.thisObject;

                            XposedBridge.log("Logitech C920: [QR] QRCaptureActivity.onResume called - " +
                                "will auto-inject QR in 2 seconds");

                            // Schedule injection after 2 second delay
                            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    injectFakeQRResult(activity);
                                }
                            }, 2000); // 2000ms = 2 seconds
                        }
                    });
                    break;
                }
            }

            // Hook setResult for verification
            XposedHelpers.findAndHookMethod(
                Activity.class,
                "setResult",
                int.class,
                Intent.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        Activity activity = (Activity) param.thisObject;

                        // Only log if it's our QR activity
                        if (activity.getClass().getName().contains("QRCaptureActivity")) {
                            int resultCode = (int) param.args[0];
                            Intent data = (Intent) param.args[1];

                            XposedBridge.log("Logitech C920: [QR] Activity.setResult called - resultCode: " +
                                resultCode);

                            // Log all Intent extras for verification
                            if (data != null) {
                                Bundle extras = data.getExtras();
                                if (extras != null) {
                                    for (String key : extras.keySet()) {
                                        XposedBridge.log("Logitech C920: [QR] Result extra: " + key +
                                            " = " + extras.get(key));
                                    }
                                }
                            }
                        }
                    }
                }
            );

        } catch (Throwable e) {
            XposedBridge.log("Logitech C920: [QR] QR hook failed: " + e);
        }
    }

    private static void injectFakeQRResult(Activity activity) {
        try {
            XposedBridge.log("Logitech C920: [QR] Auto-injecting QR result now");

            // Create result Intent (this is what ZXing normally returns)
            Intent resultIntent = new Intent();

            // The hardcoded QR code URL we want to inject
            String qrContent = "https://research.oak.trustx-preview.com/web/trustweb/?pt=UTCFQMEOTPH3CKA4CX7EHGLYY4";

            // Add ALL extras that ZXing library provides in a real scan
            resultIntent.putExtra("SCAN_RESULT", qrContent);              // The actual QR content
            resultIntent.putExtra("SCAN_RESULT_FORMAT", "QR_CODE");       // Format type
            resultIntent.putExtra("SCAN_RESULT_BYTES", qrContent.getBytes()); // Raw bytes
            resultIntent.putExtra("SCAN_RESULT_ORIENTATION", 0);          // Orientation
            resultIntent.putExtra("SCAN_RESULT_ERROR_CORRECTION_LEVEL", ""); // QR error correction

            // Set result code to OK (-1) and attach Intent
            activity.setResult(Activity.RESULT_OK, resultIntent);

            // Close the scanner activity (simulates successful scan)
            activity.finish();

            XposedBridge.log("Logitech C920: [QR] ✓ Auto-injected QR result: " + qrContent);
            XposedBridge.log("Logitech C920: [QR] ✓ Scanner closed automatically");

        } catch (Throwable e) {
            XposedBridge.log("Logitech C920: [QR] ✗ Auto-injection failed: " + e);
        }
    }

    // ===== Diagnostic File I/O Helpers =====
    private static void writeFile(String path, String content) {
        try {
            FileOutputStream fos = new FileOutputStream(path, false);
            fos.write(content.getBytes());
            fos.flush();
            fos.close();
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [DIAG] writeFile error: " + t.getMessage());
        }
    }

    private static void writeBinaryFile(String path, byte[] data) {
        try {
            FileOutputStream fos = new FileOutputStream(path, false);
            fos.write(data);
            fos.flush();
            fos.close();
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [DIAG] writeBinaryFile error: " + t.getMessage());
        }
    }

    private static void appendFile(String path, String content) {
        try {
            FileOutputStream fos = new FileOutputStream(path, true);
            fos.write(content.getBytes());
            fos.flush();
            fos.close();
        } catch (Throwable t) {
            XposedBridge.log("Logitech C920: [DIAG] appendFile error: " + t.getMessage());
        }
    }

    private static void dumpObjectDeep(StringBuilder sb, Object obj, String indent, int maxDepth) {
        if (obj == null) { sb.append(indent).append("null\n"); return; }
        if (maxDepth <= 0) { sb.append(indent).append(obj.getClass().getSimpleName()).append("@").append(Integer.toHexString(System.identityHashCode(obj))).append("\n"); return; }
        sb.append(indent).append("class: ").append(obj.getClass().getName()).append("\n");
        try {
            for (java.lang.reflect.Field f : obj.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                Object val = f.get(obj);
                sb.append(indent).append(f.getName()).append(" (").append(f.getType().getSimpleName()).append(") = ");
                if (val == null) sb.append("null\n");
                else if (val instanceof byte[]) sb.append("byte[").append(((byte[])val).length).append("]\n");
                else if (val instanceof String) sb.append("\"").append(val).append("\"\n");
                else if (val instanceof Number || val instanceof Boolean) sb.append(val).append("\n");
                else if (val instanceof android.util.Size) sb.append(val.toString()).append("\n");
                else if (val instanceof java.util.Collection) {
                    java.util.Collection<?> coll = (java.util.Collection<?>) val;
                    sb.append(val.getClass().getSimpleName()).append(" size=").append(coll.size()).append("\n");
                    int i = 0;
                    for (Object item : coll) {
                        if (i >= 3) { sb.append(indent).append("  ...(").append(coll.size() - 3).append(" more)\n"); break; }
                        dumpObjectDeep(sb, item, indent + "  [" + i + "] ", maxDepth - 1);
                        i++;
                    }
                } else if (val instanceof Enum) sb.append(val.toString()).append("\n");
                else {
                    sb.append("\n");
                    dumpObjectDeep(sb, val, indent + "  ", maxDepth - 1);
                }
            }
        } catch (Throwable t) {
            sb.append(indent).append("(reflection error: ").append(t.getMessage()).append(")\n");
        }
    }
}

