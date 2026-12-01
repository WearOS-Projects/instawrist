package com.abdul.instawrist;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Experimental direct client for BenQ InstaShare 2 on a local network. */
public class MainActivity extends Activity {
    private static final int BG = 0xff000000, SURFACE = 0xff00535f, MINT = 0xffa5eeff, MUTED = 0xffaeb9bd;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, String> boards = new LinkedHashMap<>();
    private LinearLayout content;
    private TextView status;
    private Socket socket;
    private BufferedWriter writer;
    private DatagramSocket discovery;
    private WifiManager.MulticastLock multicastLock;
    private volatile boolean scanning;
    private String currentIp, currentName;
    private int volume = 50;
    private String clientId;
    private final ExecutorService outbound = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor();
    private volatile int connectionGeneration;
    private volatile boolean connected;
    private boolean touchpadOpen;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        clientId = getPreferences(MODE_PRIVATE).getString("client_uid", null);
        if (clientId == null) { clientId = UUID.randomUUID().toString(); getPreferences(MODE_PRIVATE).edit().putString("client_uid", clientId).apply(); }
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        showBoardList();
        startDiscovery();
        heartbeat.scheduleAtFixedRate(() -> outbound.execute(() -> {
            try { synchronized (this) { if (connected && writer != null) {
                writer.write("hi"); writer.newLine(); writer.flush();
            } } } catch (Exception ex) { android.util.Log.w("InstaWrist", "Heartbeat failed", ex);
                try { if (socket != null) socket.close(); } catch (Exception ignored) { }
            }
        }), 3, 3, TimeUnit.SECONDS);
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView label(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(color); t.setTextSize(size);
        t.setGravity(Gravity.CENTER); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private void pad(LinearLayout l, int top) { View v = new View(this); l.addView(v, new LinearLayout.LayoutParams(1, dp(top))); }
    private void base(String title, String subtitle) {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(24), dp(6), dp(24), dp(24)); scroll.addView(content); setContentView(scroll);
        TextView clock = label(new SimpleDateFormat("h:mm", Locale.getDefault()).format(new Date()), 20, 0xffd5d6dc, true);
        content.addView(clock); pad(content, title.isEmpty() ? 42 : 28);
        if (!title.isEmpty()) { content.addView(label(title, 23, Color.WHITE, true)); pad(content, 4); }
        status = label(subtitle, 13, MUTED, false);
        if (!title.isEmpty()) { content.addView(status); pad(content, 17); }
    }
    private Button button(String text, Runnable action) {
        Button b = new Button(this); b.setText(text); b.setTextSize(15); b.setTextColor(0xffd7f7ff);
        b.setAllCaps(false); b.setBackground(shape(SURFACE, 38)); b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(62)); p.bottomMargin = dp(8); content.addView(b, p);
        return b;
    }
    private void tile(LinearLayout row, boolean primary, Runnable action) {
        ImageView t = new ImageView(this);
        t.setImageResource(primary ? R.drawable.ic_board : R.drawable.ic_search);
        t.setScaleType(ImageView.ScaleType.CENTER);
        t.setBackground(shape(primary ? MINT : SURFACE, 38)); t.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(76), primary ? 2 : 1);
        p.setMargins(dp(3), 0, dp(3), 0); row.addView(t, p);
    }
    private void showBoardList() {
        base("", "");
        LinearLayout actions = new LinearLayout(this); content.addView(actions);
        tile(actions, true, this::showBoardList);
        tile(actions, false, this::showBoardList);
        pad(content, 27);
        content.addView(label("Boards", 23, Color.WHITE, true)); pad(content, 7);
        content.addView(status); pad(content, 14);
        status.setText(boards.isEmpty() ? "Looking for nearby boards" : boards.size() + " nearby");
        for (Map.Entry<String, String> e : boards.entrySet()) {
            button(e.getValue() + "  ›", () -> connect(e.getKey(), e.getValue()));
        }
        if (boards.isEmpty()) { pad(content, 6); content.addView(label("No boards yet", 18, Color.WHITE, true));
            pad(content, 7); content.addView(label("Open InstaShare 2 on the board.\nConnect to the same Wi-Fi.", 13, MUTED, false)); pad(content, 23); }
        button("Connect manually", () -> {
            EditText ip = new EditText(this); ip.setSingleLine(true); ip.setHint("Board IP address"); ip.setInputType(3);
            new AlertDialog.Builder(this).setTitle("Manual connection").setView(ip)
                    .setNegativeButton("Cancel", null).setPositiveButton("Connect", (dialog, which) -> {
                        String value = ip.getText().toString().trim(); if (!value.isEmpty()) connect(value, value);
                    }).show();
        });
    }
    private void startDiscovery() {
        scanning = true;
        new Thread(() -> {
            try {
                WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                if (wifi != null) { multicastLock = wifi.createMulticastLock("InstaWrist"); multicastLock.setReferenceCounted(false); multicastLock.acquire(); }
                discovery = new DatagramSocket(null); discovery.setReuseAddress(true); discovery.setBroadcast(true);
                discovery.bind(new java.net.InetSocketAddress(20002)); discovery.setSoTimeout(3000);
                long lastProbe = 0;
                while (scanning) {
                    if (System.currentTimeMillis() - lastProbe > 3000) {
                        byte[] probe = "InstaShare2InstaShare2InstaShare2".getBytes(StandardCharsets.UTF_8);
                        android.net.DhcpInfo dhcp = wifi == null ? null : wifi.getDhcpInfo();
                        int address = dhcp == null ? -1 : (dhcp.ipAddress & dhcp.netmask) | ~dhcp.netmask;
                        byte[] broadcast = new byte[]{(byte)address,(byte)(address>>8),(byte)(address>>16),(byte)(address>>24)};
                        discovery.send(new DatagramPacket(probe, probe.length, InetAddress.getByAddress(broadcast), 20002));
                        lastProbe = System.currentTimeMillis();
                    }
                    try {
                        byte[] buf = new byte[15000]; DatagramPacket packet = new DatagramPacket(buf, buf.length); discovery.receive(packet);
                        String raw = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8).trim();
                        if (!raw.startsWith("{")) continue; // Ignore our own discovery probe.
                        JSONObject message; try { message = new JSONObject(raw); } catch (Exception ignored) { continue; }
                        if (!"instashare2".equals(message.optString("type"))) continue;
                        String address = packet.getAddress().getHostAddress();
                        String name = message.optString("name", "BenQ Board");
                        ui.post(() -> { if (!boards.containsKey(address)) { boards.put(address, name); if (currentIp == null) showBoardList(); } });
                    } catch (java.net.SocketTimeoutException ignored) { }
                }
            } catch (Exception ex) { android.util.Log.e("InstaWrist", "Discovery failed", ex);
                ui.post(() -> { if (status != null) status.setText("Search: " + ex.getClass().getSimpleName()); }); }
        }, "board-discovery").start();
    }
    private void connect(String ip, String name) {
        closeConnection();
        currentIp = ip; currentName = name; base(name, "Connecting…"); status.setText("Connecting to " + ip + "…");
        button("‹ Boards", () -> { closeConnection(); showBoardList(); });
        int generation = ++connectionGeneration;
        new Thread(() -> {
            int attempts = 0;
            while (generation == connectionGeneration) {
                try {
                    Socket s = new Socket(); s.connect(new java.net.InetSocketAddress(ip, 8888), 5000);
                    s.setTcpNoDelay(true); s.setKeepAlive(true);
                    synchronized (this) { socket = s; writer = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8)); connected = true; }
                    boolean first = attempts == 0; attempts = 0;
                    ui.post(() -> { if (generation == connectionGeneration) {
                        if (first) showRemote(); else if (status != null) status.setText("Reconnected · request host if needed");
                    }});
                    BufferedReader reader = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    String line; while (generation == connectionGeneration && (line = reader.readLine()) != null) {
                        final String reply = line;
                        ui.post(() -> { if (generation == connectionGeneration && status != null) handleReply(reply); });
                    }
                } catch (Exception ex) { android.util.Log.w("InstaWrist", "Connection interrupted", ex); }
                finally {
                    synchronized (this) { connected = false; try { if (socket != null) socket.close(); } catch (Exception ignored) { } socket = null; writer = null; }
                }
                if (generation != connectionGeneration) break;
                attempts++;
                int delay = Math.min(12, attempts * 2);
                ui.post(() -> { if (status != null && generation == connectionGeneration) status.setText("Reconnecting in " + delay + "s…"); });
                try { Thread.sleep(delay * 1000L); } catch (InterruptedException ignored) { break; }
            }
        }, "board-connection").start();
    }
    private void handleReply(String reply) {
        if (reply.equals("hi")) return;
        try {
            JSONObject obj = new JSONObject(reply);
            if ("audio".equals(obj.optString("type")) && "volume".equals(obj.optString("cmd"))) volume = obj.optInt("value", volume);
            if ("transfer".equals(obj.optString("cmd"))) status.setText(obj.optString("action", "Host response"));
            if ("hostController".equals(obj.optString("type")) && "allApps".equals(obj.optString("cmd"))
                    && "response".equals(obj.optString("action"))) showApps(obj.optJSONArray("list"));
        } catch (Exception ignored) { }
    }
    private void send(JSONObject json) {
        outbound.execute(() -> {
            try { synchronized (this) { if (writer != null) { writer.write(json.toString()); writer.newLine(); writer.flush(); } } }
            catch (Exception ex) { ui.post(() -> { if (status != null) status.setText("Send failed"); }); }
        });
    }
    private void key(int code) { try { send(new JSONObject().put("type", "keyPress").put("keyCode", code)); } catch (Exception ignored) { } }
    private void host() {
        try { send(new JSONObject().put("type", "hostController").put("cmd", "transfer").put("action", "request")
                .put("ip", localIp()).put("name", "InstaWrist").put("uid", clientId));
            status.setText("Host request sent — approve on board");
        } catch (Exception ignored) { }
    }
    private String localIp() {
        try { java.util.Enumeration<java.net.NetworkInterface> all = java.net.NetworkInterface.getNetworkInterfaces();
            while (all.hasMoreElements()) { java.net.NetworkInterface iface = all.nextElement();
                java.util.Enumeration<InetAddress> addresses = iface.getInetAddresses();
                while (addresses.hasMoreElements()) { InetAddress a = addresses.nextElement();
                    if (a instanceof java.net.Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) { } return "";
    }
    private void touch(int x, int y, String action) {
        try { send(new JSONObject().put("type", "touch").put("mode", "mouse")
                .put("action", action).put("x", x).put("y", y)); } catch (Exception ignored) { }
    }
    private void showRemote() {
        touchpadOpen = false;
        base(currentName, "Remote"); status.setText("Connected · host access may be required");
        button("Become host", this::host);
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER); content.addView(row);
        addKey(row, "⌂", 3); addKey(row, "‹", 4); addKey(row, "▣", 1);
        pad(content, 7); button("Touchpad", this::showTouchpad);
        button("Settings", () -> key(2));
        button("Volume −", () -> volume(-1)); button("Volume +", () -> volume(1));
        button("Apps", this::requestApps);
        button("Keyboard", this::keyboard);
        button("‹ Boards", () -> { closeConnection(); showBoardList(); });
    }
    private void showTouchpad() {
        touchpadOpen = true;
        FrameLayout frame = new FrameLayout(this); frame.setBackgroundColor(Color.BLACK);
        frame.addView(new TouchpadView(this, this::touch), new FrameLayout.LayoutParams(-1, -1));
        Button back = new Button(this); back.setText("‹ Remote"); back.setTextSize(12); back.setAllCaps(false);
        back.setTextColor(0xffd7f7ff); back.setBackground(shape(SURFACE, 25));
        back.setOnClickListener(v -> showRemote());
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(120), dp(42), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        p.topMargin = dp(24); frame.addView(back, p); setContentView(frame);
    }
    @Override public void onBackPressed() { if (touchpadOpen) showRemote(); else super.onBackPressed(); }
    private void addKey(LinearLayout row, String title, int code) {
        Button b = new Button(this); b.setText(title); b.setTextSize(24); b.setTextColor(0xffd7f7ff); b.setBackground(shape(SURFACE, 38));
        b.setOnClickListener(v -> key(code)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1);
        p.setMargins(dp(3), 0, dp(3), 0); row.addView(b, p);
    }
    private void requestApps() {
        try { send(new JSONObject().put("type", "hostController").put("cmd", "allApps").put("action", "request"));
            status.setText("App list requested"); } catch (Exception ignored) { }
    }
    private void showApps(JSONArray apps) {
        if (apps == null || apps.length() == 0) { if (status != null) status.setText("No app list returned"); return; }
        base(currentName, "BOARD APPS"); status.setText(apps.length() + " apps");
        for (int i = 0; i < apps.length(); i++) {
            JSONObject app = apps.optJSONObject(i); if (app == null) continue;
            button(app.optString("appName", "App"), () -> {
                try { send(new JSONObject().put("type", "hostController").put("cmd", "allApps")
                        .put("action", "startApp").put("appName", app.optString("appName"))
                        .put("className", app.optString("className"))
                        .put("packageName", app.optString("packageName")));
                    showRemote(); } catch (Exception ignored) { }
            });
        }
        button("‹ Remote", this::showRemote);
    }
    private void keyboard() {
        EditText input = new EditText(this); input.setSingleLine(true); input.setHint("Text for board");
        new AlertDialog.Builder(this).setTitle("Keyboard").setView(input).setNegativeButton("Cancel", null)
                .setPositiveButton("Send", (dialog, which) -> {
                    try { send(new JSONObject().put("type", "textInput").put("text", input.getText().toString())); }
                    catch (Exception ignored) { }
                }).show();
    }
    private void volume(int direction) {
        volume = Math.max(0, Math.min(100, volume + direction * 10));
        try { send(new JSONObject().put("type", "audio").put("cmd", "volume").put("value", volume));
            status.setText("Volume " + volume); } catch (Exception ignored) { }
    }
    private void closeConnection() {
        connectionGeneration++;
        try { if (socket != null) socket.close(); } catch (Exception ignored) { }
        socket = null; writer = null; currentIp = null; connected = false;
    }
    @Override protected void onDestroy() {
        scanning = false; if (discovery != null) discovery.close();
        if (multicastLock != null && multicastLock.isHeld()) multicastLock.release();
        closeConnection(); super.onDestroy();
        outbound.shutdownNow(); heartbeat.shutdownNow();
    }
}
