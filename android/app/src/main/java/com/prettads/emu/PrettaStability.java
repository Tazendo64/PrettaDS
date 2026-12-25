package com.prettads.emu;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.net.Uri;
import android.widget.Toast;

import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Correcciones de estabilidad para el cambio de BIOS/ROM y enganche del editor de controles.
 * Compilado con javac + d8 e integrado en classes.dex.
 */
public final class PrettaStability {
    private static Activity sLastUnloaded;

    private PrettaStability() {}

    public static synchronized void installSafeHandler(Activity ctx) {
        final File log = new File(ctx.getFilesDir(), "last_boot.log");
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try {
                    FileOutputStream fos = new FileOutputStream(log, true);
                    fos.write(("JAVA_CRASH: " + t.getName() + " " + e + "\n").getBytes("UTF-8"));
                    fos.close();
                } catch (Throwable ignored) {}
                if (prev != null && prev != this) prev.uncaughtException(t, e);
                else Runtime.getRuntime().exit(1);
            }
        });
    }

    public static synchronized void unloadOnce(Activity ctx) {
        if (sLastUnloaded == ctx) return;
        sLastUnloaded = ctx;
        PrettaCoreBridge.INSTANCE.nativeUnload();
    }

    /** En vez de cerrar la Activity sola ante un fallo de BIOS/ROM, ofrece volver o reintentar. */
    public static void showLoadError(final Activity ctx, CharSequence err) {
        try {
            if (ctx == null || ctx.isFinishing() || ctx.isDestroyed()) return;
            final String msg = err == null ? "Error desconocido al cargar" : err.toString();
            new AlertDialog.Builder(ctx)
                    .setTitle("No se pudo cargar la BIOS/ROM")
                    .setMessage(msg + "\n\nLa aplicacion sigue abierta. Puedes volver a la biblioteca o reintentar.")
                    .setCancelable(true)
                    .setNegativeButton("Volver a la biblioteca", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) {
                            try { ctx.finish(); } catch (Throwable ignored) {}
                        }
                    })
                    .setPositiveButton("Reintentar", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) {
                            try {
                                android.content.Intent it = ctx.getIntent();
                                ctx.finish();
                                ctx.startActivity(it);
                            } catch (Throwable t) {
                                Toast.makeText(ctx, "No se pudo reintentar", Toast.LENGTH_SHORT).show();
                            }
                        }
                    })
                    .show();
        } catch (Throwable ignored) {}
    }

    public static void openControlEditor(Context ctx) {
        PrettaControlEditor.open(ctx);
    }

    private static void copyFresh(InputStream in, File dst) throws Exception {
        File parent = dst.getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(parent, ".tmp_" + dst.getName() + "_" + System.nanoTime());
        try {
            OutputStream out = new FileOutputStream(tmp);
            try {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
            } finally { out.close(); }
            if (!dst.exists() || !tmp.renameTo(dst)) {
                copyFile(tmp, dst);
                tmp.delete();
            }
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    private static void copyFile(File src, File dst) throws Exception {
        InputStream in = new FileInputStream(src);
        try { copyFresh(in, dst); } finally { in.close(); }
    }

    /** Reemplaza PrettaBiosManager.importSingleBiosUri: sin autocopia que corrompa la BIOS. */
    public static String importBiosSafely(Context ctx, Uri uri) {
        try {
            DocumentFile doc = DocumentFile.fromSingleUri(ctx, uri);
            if (doc == null || doc.getName() == null) return null;
            String rawName = doc.getName();
            File tmp = new File(ctx.getCacheDir(), "bios_tmp_" + System.currentTimeMillis());
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            try { copyFresh(in, tmp); } finally { in.close(); }
            PrettaBiosManager mgr = PrettaBiosManager.INSTANCE;
            String rel = mgr.classifyBiosBySizeAndName(rawName, tmp.length());
            if (rel == null) rel = mgr.resolveTargetRelativePath(rawName, tmp.length());
            if (rel == null) rel = rawName.toLowerCase(Locale.ROOT);
            File sysDir = mgr.getSystemDir(ctx);
            File out = new File(sysDir, rel);
            copyFile(tmp, out);
            if ("dsi_nand.bin".equals(out.getName())) {
                copyFile(out, new File(sysDir, "nand.bin"));
            }
            if ("aes_keys.txt".equals(out.getName())) {
                copyFile(out, new File(mgr.getCitraSysdataDir(ctx), "aes_keys.txt"));
            }
            if (rel.startsWith("sysdata/")) {
                copyFile(out, new File(mgr.getCitraSysdataDir(ctx), out.getName()));
            }
            try {
                File backup = new File(android.os.Environment.getExternalStorageDirectory(), "PrettaDS/system");
                File bdst = new File(backup, out.getName());
                if (!bdst.getCanonicalPath().equals(out.getCanonicalPath())) copyFile(out, bdst);
            } catch (Throwable ignored) {}
            tmp.delete();
            return out.exists() && out.length() > 0L ? out.getName().toLowerCase(Locale.ROOT) : null;
        } catch (Throwable e) {
            return null;
        }
    }

    /** Reemplaza PrettaCoreBridge.prepareLocalRom: siempre copia la ROM elegida, sin cache obsoleta. */
    public static File prepareLocalRomFresh(Context ctx, String uriStr, String consoleTag) {
        if (uriStr == null || uriStr.isEmpty()) return null;
        if (uriStr.startsWith("BIOS_BOOT_")) return new File(uriStr);
        try {
            File direct = new File(uriStr);
            if (direct.exists() && direct.length() > 0L) return direct;
            Uri uri = Uri.parse(uriStr);
            DocumentFile doc = DocumentFile.fromSingleUri(ctx, uri);
            String rawName = doc != null ? doc.getName() : uri.getLastPathSegment();
            if (rawName == null) rawName = "game_run.bin";
            rawName = rawName.substring(rawName.lastIndexOf('/') + 1);
            String ext = "";
            int dot = rawName.lastIndexOf('.');
            if (dot >= 0) ext = rawName.substring(dot + 1).toLowerCase(Locale.ROOT);
            if (ext.isEmpty()) {
                String tag = consoleTag == null ? "" : consoleTag.toUpperCase(Locale.ROOT);
                ext = "GBA".equals(tag) ? "gba" : "3DS".equals(tag) ? "3ds" : "DSI".equals(tag) ? "dsi" : "nds";
            }
            final String safeName = rawName.replaceAll("[^a-zA-Z0-9._-]", "_").toLowerCase(Locale.ROOT);
            final String finalName = safeName.contains(".") ? safeName : safeName + "." + ext;
            File base = ctx.getExternalFilesDir(null) != null ? ctx.getExternalFilesDir(null) : ctx.getFilesDir();
            File outDir = new File(base, "roms");
            outDir.mkdirs();
            File sysRoot = new File(base, "system");
            String[] dirs = {"Citra/nand", "Citra/sdmc", "Citra/sysdata", "Citra/config", "melonDS", "mGBA"};
            for (String d : dirs) new File(sysRoot, d).mkdirs();
            File out = new File(outDir, finalName);
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) return out.exists() && out.length() > 0L ? out : null;
            try { copyFresh(in, out); } finally { in.close(); }
            if (out.length() > 0 && finalName.endsWith(".zip")) {
                ZipInputStream zis = new ZipInputStream(new FileInputStream(out));
                try {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        if (entry.isDirectory()) continue;
                        String en = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
                        String el = en.toLowerCase(Locale.ROOT);
                        if (el.endsWith(".gba") || el.endsWith(".3ds") || el.endsWith(".cci") || el.endsWith(".cxi")
                                || el.endsWith(".3dsx") || el.endsWith(".nds") || el.endsWith(".dsi")) {
                            File extFile = new File(outDir, en.replaceAll("[^a-zA-Z0-9._-]", "_"));
                            copyFresh(zis, extFile);
                            if (extFile.length() > 0L) return extFile;
                        }
                    }
                } finally { zis.close(); }
            }
            return out.exists() && out.length() > 0L ? out : null;
        } catch (Throwable e) {
            return null;
        }
    }
}
