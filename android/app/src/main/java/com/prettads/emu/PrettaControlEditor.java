package com.prettads.emu;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Editor visual de controles para teclado, mando fisico (USB/Bluetooth) y consolas reales
 * (3DSController :8889 / DS2Win :9000). Se compila con javac + d8 y se integra en classes.dex.
 */
public final class PrettaControlEditor {
    private static final String PREFS = "pretta_input_map";
    private static final String[] NAMES = {
            "A", "B", "X", "Y", "L", "R", "START", "SELECT",
            "ARRIBA", "ABAJO", "IZQUIERDA", "DERECHA"
    };
    private static final int[] BITS = {
            1 << 8, 1 << 0, 1 << 9, 1 << 1, 1 << 10, 1 << 11,
            1 << 3, 1 << 2, 1 << 4, 1 << 5, 1 << 6, 1 << 7
    };

    private PrettaControlEditor() {}

    public static void open(final Context ctx) {
        try {
            final SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            final ScrollView scroll = new ScrollView(ctx);
            final LinearLayout root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Color.parseColor("#0D0F14"));
            root.setPadding(24, 16, 24, 24);
            root.setFocusable(true);
            root.setFocusableInTouchMode(true);
            scroll.addView(root, new ViewGroup.LayoutParams(-1, -1));

            root.addView(title(ctx, "CONTROLES • TECLADO / MANDO / CONSOLA", "#E59A3C", 17f));

            final TextView captureBanner = new TextView(ctx);
            captureBanner.setText("Toca un boton de la lista para reasignarlo");
            captureBanner.setTextColor(Color.parseColor("#9AA0AB"));
            captureBanner.setTextSize(14f);
            captureBanner.setPadding(12, 8, 12, 10);
            root.addView(captureBanner);

            final TextView deviceStatus = new TextView(ctx);
            deviceStatus.setTextColor(Color.parseColor("#68D8FF"));
            deviceStatus.setTextSize(12f);
            deviceStatus.setPadding(12, 4, 12, 10);
            root.addView(deviceStatus);

            root.addView(title(ctx, "BOTONES (toca para mapear tecla o boton fisico)", "#FFFFFF", 14f));
            final List<TextView> rows = new ArrayList<>();
            final String[] capturing = {null};

            for (int i = 0; i < NAMES.length; i++) {
                final String name = NAMES[i];
                final int bit = BITS[i];
                TextView row = new TextView(ctx);
                row.setTextSize(15f);
                row.setPadding(20, 16, 20, 16);
                row.setTextColor(Color.WHITE);
                row.setTypeface(null, Typeface.BOLD);
                row.setBackgroundColor(Color.parseColor("#1A1D24"));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.setMargins(0, 0, 0, 6);
                row.setLayoutParams(lp);
                final int idx = i;
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        capturing[0] = name;
                        captureBanner.setText("Asignar " + name + ": pulsa una tecla o boton de mando (ATRAS cancela)");
                        captureBanner.setTextColor(Color.parseColor("#E59A3C"));
                        root.requestFocus();
                        refreshRows(ctx, rows, PrettaInputManager.getLiveMask());
                    }
                });
                rows.add(row);
                root.addView(row);
            }
            refreshRows(ctx, rows, PrettaInputManager.getLiveMask());

            root.addView(title(ctx, "PRUEBA EN VIVO", "#FFFFFF", 14f));
            final TextView liveStatus = new TextView(ctx);
            liveStatus.setTextColor(Color.parseColor("#68D8FF"));
            liveStatus.setTextSize(14f);
            liveStatus.setPadding(12, 8, 12, 12);
            liveStatus.setBackgroundColor(Color.parseColor("#151922"));
            root.addView(liveStatus);

            root.addView(title(ctx, "CONSOLA REAL / RECEPTORES UDP", "#FFFFFF", 14f));
            final boolean[] rx = {prefs.getBoolean("rx_3ds", false), prefs.getBoolean("rx_ds", false)};
            final String ip = PrettaInputManager.INSTANCE.getLocalIpAddress();
            LinearLayout consoleBox = new LinearLayout(ctx);
            consoleBox.setOrientation(LinearLayout.VERTICAL);
            root.addView(consoleBox);

            final Button[] b3ds = new Button[1];
            b3ds[0] = makeButton(ctx,
                    "Receptor 3DS (3DSController UDP :8889)  [" + (rx[0] ? "ACTIVO" : "OFF") + "]",
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            rx[0] = !rx[0];
                            prefs.edit().putBoolean("rx_3ds", rx[0]).apply();
                            PrettaInputManager.INSTANCE.startConsoleReceivers(ctx, rx[0], rx[1]);
                            b3ds[0].setText("Receptor 3DS (3DSController UDP :8889)  [" + (rx[0] ? "ACTIVO" : "OFF") + "]");
                            Toast.makeText(ctx, "3DS -> " + ip + ":8889 " + (rx[0] ? "ACTIVO" : "OFF"), Toast.LENGTH_SHORT).show();
                        }
                    });
            final Button[] bds = new Button[1];
            bds[0] = makeButton(ctx,
                    "Receptor DS/DSi (DS2Win UDP :9000)  [" + (rx[1] ? "ACTIVO" : "OFF") + "]",
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            rx[1] = !rx[1];
                            prefs.edit().putBoolean("rx_ds", rx[1]).apply();
                            PrettaInputManager.INSTANCE.startConsoleReceivers(ctx, rx[0], rx[1]);
                            bds[0].setText("Receptor DS/DSi (DS2Win UDP :9000)  [" + (rx[1] ? "ACTIVO" : "OFF") + "]");
                            Toast.makeText(ctx, "DS/DSi -> " + ip + ":9000 " + (rx[1] ? "ACTIVO" : "OFF"), Toast.LENGTH_SHORT).show();
                        }
                    });
            consoleBox.addView(b3ds[0]);
            consoleBox.addView(bds[0]);

            TextView hint = new TextView(ctx);
            hint.setText("IP de este dispositivo: " + ip + "\nMandos USB/Bluetooth y teclado detectados automaticamente; sticks y cruceta -> Direcciones.");
            hint.setTextColor(Color.parseColor("#9AA0AB"));
            hint.setTextSize(12f);
            hint.setPadding(12, 4, 12, 10);
            consoleBox.addView(hint);

            root.addView(makeButton(ctx, "Restaurar mapeo por defecto", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.edit().clear().apply();
                    PrettaInputManager.resetHwMask();
                    PrettaInputManager.INSTANCE.stopConsoleReceivers();
                    PrettaCoreBridge.INSTANCE.nativeSetPadMask(0);
                    rx[0] = false; rx[1] = false;
                    b3ds[0].setText("Receptor 3DS (3DSController UDP :8889)  [OFF]");
                    bds[0].setText("Receptor DS/DSi (DS2Win UDP :9000)  [OFF]");
                    refreshRows(ctx, rows, 0);
                    Toast.makeText(ctx, "Mapeo restaurado", Toast.LENGTH_SHORT).show();
                }
            }));

            final AlertDialog dialog = new AlertDialog.Builder(ctx)
                    .setTitle("Editor de Controles")
                    .setView(scroll)
                    .setCancelable(true)
                    .setPositiveButton("Cerrar", null)
                    .create();
            dialog.setCanceledOnTouchOutside(false);
            dialog.setOnShowListener(new DialogInterface.OnShowListener() {
                @Override public void onShow(DialogInterface d) {
                    root.requestFocus();
                    refreshDevices(ctx, deviceStatus);
                }
            });

            root.setOnKeyListener(new View.OnKeyListener() {
                @Override public boolean onKey(View v, int keyCode, KeyEvent ev) {
                    if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (capturing[0] != null) {
                        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
                            capturing[0] = null;
                            captureBanner.setText("Asignacion cancelada");
                            return true;
                        }
                        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return false;
                        final String name = capturing[0];
                        capturing[0] = null;
                        PrettaInputManager.INSTANCE.saveMappedKey(ctx, name, keyCode);
                        captureBanner.setText(name + " asignado a " + keyLabel(keyCode));
                        captureBanner.setTextColor(Color.parseColor("#68D8FF"));
                        refreshRows(ctx, rows, PrettaInputManager.getLiveMask());
                        Toast.makeText(ctx, name + " -> " + keyLabel(keyCode), Toast.LENGTH_SHORT).show();
                        return true;
                    }
                    PrettaInputManager.INSTANCE.handleKeyEvent(ctx, ev);
                    refreshLive(ctx, rows, liveStatus, PrettaInputManager.getLiveMask());
                    return false;
                }
            });
            root.setOnGenericMotionListener(new View.OnGenericMotionListener() {
                @Override public boolean onGenericMotion(View v, MotionEvent ev) {
                    PrettaInputManager.INSTANCE.handleGenericMotion(ev);
                    refreshLive(ctx, rows, liveStatus, PrettaInputManager.getLiveMask());
                    return false;
                }
            });
            dialog.show();
            refreshDevices(ctx, deviceStatus);
        } catch (Throwable t) {
            try { Toast.makeText(ctx, "No se pudo abrir el editor de controles", Toast.LENGTH_SHORT).show(); }
            catch (Throwable ignored) {}
        }
    }

    private static TextView title(Context ctx, String text, String color, float size) {
        TextView t = new TextView(ctx);
        t.setText(text);
        t.setTextColor(Color.parseColor(color));
        t.setTextSize(size);
        t.setTypeface(null, Typeface.BOLD);
        t.setPadding(12, 12, 12, 6);
        return t;
    }

    private static Button makeButton(Context ctx, String text, View.OnClickListener l) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor("#2A3142"));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, 8);
        b.setLayoutParams(lp);
        return b;
    }

    private static String keyLabel(int code) {
        if (code == 0) return "SIN ASIGNAR";
        try { return KeyEvent.keyCodeToString(code).replace("KEYCODE_", ""); }
        catch (Throwable t) { return "CODIGO " + code; }
    }

    private static void refreshRows(Context ctx, List<TextView> rows, int activeMask) {
        for (int i = 0; i < NAMES.length; i++) {
            int code = PrettaInputManager.INSTANCE.getMappedKey(ctx, NAMES[i]);
            boolean pressed = (activeMask & BITS[i]) != 0;
            TextView r = rows.get(i);
            r.setText((pressed ? "● " : "   ") + NAMES[i] + "   →   " + keyLabel(code));
            r.setBackgroundColor(Color.parseColor(pressed ? "#2E7D52" : "#1A1D24"));
        }
    }

    private static void refreshLive(Context ctx, List<TextView> rows, TextView liveStatus, int activeMask) {
        refreshRows(ctx, rows, activeMask);
        StringBuilder sb = new StringBuilder("Activos: ");
        boolean any = false;
        for (int i = 0; i < NAMES.length; i++) {
            if ((activeMask & BITS[i]) != 0) { sb.append(NAMES[i]).append(' '); any = true; }
        }
        if (!any) sb.append("(pulsa teclas o botones del mando)");
        liveStatus.setText(sb.toString());
    }

    private static void refreshDevices(Context ctx, TextView deviceStatus) {
        StringBuilder sb = new StringBuilder("Dispositivos detectados:\n");
        int found = 0;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null) continue;
            int src = d.getSources();
            boolean game = (src & (InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_JOYSTICK)) != 0;
            boolean kb = (src & InputDevice.SOURCE_KEYBOARD) != 0;
            if (!game && !kb) continue;
            sb.append("• ").append(d.getName()).append(game ? " [MANDO]" : "").append(kb ? " [TECLADO]" : "").append('\n');
            found++;
        }
        if (found == 0) sb.append("• Ninguno conectado (conecta mando USB/Bluetooth o teclado)\n");
        deviceStatus.setText(sb.toString());
    }
}
