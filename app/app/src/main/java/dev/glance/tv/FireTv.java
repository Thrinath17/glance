package dev.glance.tv;

import android.content.Context;
import android.util.Base64;
import java.io.*;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.*;
import javax.crypto.Cipher;

/**
 * Fire TV over the ADB wire protocol (port 5555), with the frame's own RSA key. The first command
 * shows "Allow USB debugging?" on the TV once; after "Always allow" it just works.
 */
public class FireTv {
    private static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f, CLSE = 0x45534c43, WRTE = 0x45545257;
    private final Context ctx; private final String ip;
    private KeyPair keys;
    private Socket s; private DataInputStream in; private OutputStream out; private int localId = 1;
    public FireTv(Context c, String ip) { ctx = c; this.ip = ip; }

    public synchronized void key(int code) throws Exception { shell("input keyevent " + code); }
    public synchronized void launch(String pkg) throws Exception { shell("monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1"); }

    public synchronized void shell(String cmd) throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            try { if (s == null || s.isClosed()) connect(); run("shell:" + cmd); return; }
            catch (Exception e) { close(); if (attempt == 1) throw e; }
        }
    }

    private void run(String service) throws IOException {
        int id = localId++;
        send(OPEN, id, 0, (service + "\0").getBytes("UTF-8"));
        long until = System.currentTimeMillis() + 4000;
        while (System.currentTimeMillis() < until) {
            Msg m = read();
            if (m.cmd == WRTE) send(OKAY, id, m.a0, null);
            if (m.cmd == CLSE) { send(CLSE, id, m.a0, null); return; }
        }
    }

    private void connect() throws Exception {
        if (keys == null) keys = loadKeys();
        s = new Socket(); s.connect(new InetSocketAddress(ip, 5555), 4000); s.setSoTimeout(20000);
        in = new DataInputStream(new BufferedInputStream(s.getInputStream())); out = s.getOutputStream();
        send(CNXN, 0x01000000, 256 * 1024, "host::glance\0".getBytes("UTF-8"));
        boolean signed = false;
        while (true) {
            Msg m = read();
            if (m.cmd == CNXN) return;
            if (m.cmd == AUTH && m.a0 == 1) {
                if (!signed) { send(AUTH, 2, 0, sign(m.data)); signed = true; }
                else { send(AUTH, 3, 0, (pubKey() + "\0").getBytes("UTF-8")); s.setSoTimeout(60000); } // TV shows the prompt
            }
        }
    }

    private static final byte[] SHA1_PREFIX = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};
    private byte[] sign(byte[] token) throws Exception {
        byte[] pad = new byte[256 - SHA1_PREFIX.length - token.length];
        pad[0] = 0; pad[1] = 1; for (int i = 2; i < pad.length - 1; i++) pad[i] = (byte) 0xFF; pad[pad.length - 1] = 0;
        Cipher c = Cipher.getInstance("RSA/ECB/NoPadding"); c.init(Cipher.ENCRYPT_MODE, keys.getPrivate());
        c.update(pad); c.update(SHA1_PREFIX); return c.doFinal(token);
    }
    /** Android's mincrypt public key format, base64 + name. */
    private String pubKey() {
        RSAPublicKey k = (RSAPublicKey) keys.getPublic();
        BigInteger n = k.getModulus(), r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger n0inv = n.remainder(r32).modInverse(r32).negate().mod(r32);
        BigInteger rr = BigInteger.ONE.shiftLeft(4096).mod(n);
        ByteBuffer b = ByteBuffer.allocate(4 + 4 + 256 + 256 + 4).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64); b.putInt(n0inv.intValue());
        for (int i = 0; i < 64; i++) { b.putInt(n.remainder(r32).intValue()); n = n.shiftRight(32); }
        for (int i = 0; i < 64; i++) { b.putInt(rr.remainder(r32).intValue()); rr = rr.shiftRight(32); }
        b.putInt(k.getPublicExponent().intValue());
        return Base64.encodeToString(b.array(), Base64.NO_WRAP) + " glance@frame";
    }
    private KeyPair loadKeys() throws Exception {
        File pub = new File(ctx.getFilesDir(), "adb.pub"), pri = new File(ctx.getFilesDir(), "adb.key");
        KeyFactory f = KeyFactory.getInstance("RSA");
        if (pub.exists() && pri.exists())
            return new KeyPair(f.generatePublic(new X509EncodedKeySpec(readAll(pub))), f.generatePrivate(new PKCS8EncodedKeySpec(readAll(pri))));
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048);
        KeyPair kp = g.generateKeyPair();
        write(pub, kp.getPublic().getEncoded()); write(pri, kp.getPrivate().getEncoded());
        return kp;
    }

    private static class Msg { int cmd, a0, a1; byte[] data; }
    private void send(int cmd, int a0, int a1, byte[] data) throws IOException {
        int len = data == null ? 0 : data.length, sum = 0;
        if (data != null) for (byte x : data) sum += x & 0xFF;
        ByteBuffer b = ByteBuffer.allocate(24 + len).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(cmd).putInt(a0).putInt(a1).putInt(len).putInt(sum).putInt(cmd ^ 0xFFFFFFFF);
        if (data != null) b.put(data);
        out.write(b.array()); out.flush();
    }
    private Msg read() throws IOException {
        byte[] h = new byte[24]; in.readFully(h);
        ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        Msg m = new Msg(); m.cmd = b.getInt(); m.a0 = b.getInt(); m.a1 = b.getInt(); int len = b.getInt();
        m.data = new byte[len]; in.readFully(m.data); return m;
    }
    private void close() { try { if (s != null) s.close(); } catch (IOException ignored) {} s = null; }
    private static byte[] readAll(File f) throws IOException { byte[] d = new byte[(int) f.length()]; DataInputStream i = new DataInputStream(new FileInputStream(f)); i.readFully(d); i.close(); return d; }
    private static void write(File f, byte[] d) throws IOException { FileOutputStream o = new FileOutputStream(f); o.write(d); o.close(); }
}
