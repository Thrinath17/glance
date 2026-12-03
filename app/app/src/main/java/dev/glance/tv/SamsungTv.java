package dev.glance.tv;

import android.util.Base64;
import dev.glance.data.Prefs;
import dev.glance.sys.Tls;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import org.json.JSONObject;

/** Samsung Tizen TV over its local WebSocket remote API (port 8002, self-signed TLS). */
public class SamsungTv {
    private final Prefs prefs;
    private Socket sock; private OutputStream out; private long lastUse;
    public SamsungTv(Prefs p) { prefs = p; }

    public synchronized void key(String key) throws IOException {
        send(new JSONObject(map("method", "ms.remote.control", "params",
                map("Cmd", "Click", "DataOfCmd", key, "Option", "false", "TypeOfRemote", "SendRemoteKey"))).toString());
    }
    public synchronized void launch(String appId) throws IOException {
        send(new JSONObject(map("method", "ms.channel.emit", "params",
                map("event", "ed.apps.launch", "to", "host", "data", map("appId", appId, "action_type", "DEEP_LINK")))).toString());
    }
    /** Wake-on-LAN (TV must have "Power on with mobile" enabled). */
    public void wake() throws IOException {
        String[] h = prefs.samsungMac().split(":"); byte[] mac = new byte[6];
        for (int i = 0; i < 6; i++) mac[i] = (byte) Integer.parseInt(h[i], 16);
        byte[] b = new byte[102]; for (int i = 0; i < 6; i++) b[i] = (byte) 0xFF;
        for (int i = 6; i < 102; i++) b[i] = mac[(i - 6) % 6];
        DatagramSocket s = new DatagramSocket(); s.setBroadcast(true);
        for (int port : new int[]{9, 7}) s.send(new DatagramPacket(b, b.length, InetAddress.getByName("255.255.255.255"), port));
        s.close();
    }

    private void send(String text) throws IOException {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                if (sock == null || sock.isClosed() || System.currentTimeMillis() - lastUse > 60_000) open();
                frame(text); lastUse = System.currentTimeMillis(); return;
            } catch (IOException e) { close(); if (attempt == 1) throw e; }
        }
    }
    private void open() throws IOException {
        close();
        String name = Base64.encodeToString(prefs.samsungName().getBytes("UTF-8"), Base64.NO_WRAP);
        String path = "/api/v2/channels/samsung.remote.control?name=" + URLEncoder.encode(name, "UTF-8") + (prefs.samsungToken().isEmpty() ? "" : "&token=" + prefs.samsungToken());
        Socket raw = new Socket(); raw.connect(new InetSocketAddress(prefs.samsungIp(), 8002), 4000);
        sock = Tls.trustAll().createSocket(raw, prefs.samsungIp(), 8002, true);
        sock.setSoTimeout(6000);
        byte[] k = new byte[16]; new SecureRandom().nextBytes(k);
        out = sock.getOutputStream();
        out.write(("GET " + path + " HTTP/1.1\r\nHost: " + prefs.samsungIp() + ":8002\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: " + Base64.encodeToString(k, Base64.NO_WRAP) + "\r\nSec-WebSocket-Version: 13\r\n\r\n").getBytes("UTF-8"));
        out.flush();
        InputStream in = sock.getInputStream();
        String status = line(in); while (!line(in).isEmpty()) {}
        if (!status.contains("101")) throw new IOException("TV refused: " + status);
        // The TV answers with ms.channel.connect (and a new token after first pairing).
        try { String first = readFrame(in); if (first != null && first.contains("\"token\"")) {
            String t = new JSONObject(first).optJSONObject("data").optString("token", ""); if (!t.isEmpty()) prefs.putToken(t); } } catch (Exception ignored) {}
    }
    private void frame(String text) throws IOException {
        byte[] p = text.getBytes("UTF-8"); ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(0x81);
        if (p.length < 126) b.write(0x80 | p.length); else { b.write(0x80 | 126); b.write(p.length >> 8); b.write(p.length & 0xFF); }
        byte[] m = new byte[4]; new SecureRandom().nextBytes(m); b.write(m);
        for (int i = 0; i < p.length; i++) b.write(p[i] ^ m[i % 4]);
        out.write(b.toByteArray()); out.flush();
    }
    private static String readFrame(InputStream in) throws IOException {
        int b0 = in.read(); if (b0 < 0) return null;
        int len = in.read() & 0x7F;
        if (len == 126) len = (in.read() << 8) | in.read(); else if (len == 127) { for (int i = 0; i < 4; i++) in.read(); len = 0; for (int i = 0; i < 4; i++) len = (len << 8) | in.read(); }
        byte[] d = new byte[len]; int r = 0; while (r < len) { int n = in.read(d, r, len - r); if (n < 0) break; r += n; }
        return new String(d, "UTF-8");
    }
    private static String line(InputStream in) throws IOException {
        StringBuilder s = new StringBuilder(); int c;
        while ((c = in.read()) >= 0) { if (c == '\n') break; if (c != '\r') s.append((char) c); }
        return s.toString();
    }
    private void close() { try { if (sock != null) sock.close(); } catch (IOException ignored) {} sock = null; }
    private static java.util.Map<String, Object> map(Object... kv) {
        java.util.LinkedHashMap<String, Object> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1] instanceof java.util.Map ? new JSONObject((java.util.Map<?, ?>) kv[i + 1]) : kv[i + 1]);
        return m;
    }
}
