package dev.glance.sys;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import javax.net.ssl.*;

/** Android 4.4 supports TLS 1.2 but leaves it off for clients. This factory turns it on. */
public final class Tls extends SSLSocketFactory {
    private final SSLSocketFactory d;
    private Tls(SSLSocketFactory d) { this.d = d; }
    private static Tls instance;

    public static synchronized void install() {
        if (instance != null) return;
        try {
            SSLContext ctx = SSLContext.getInstance("TLSv1.2");
            ctx.init(null, null, null);
            instance = new Tls(ctx.getSocketFactory());
            HttpsURLConnection.setDefaultSSLSocketFactory(instance);
        } catch (Exception ignored) {}
    }
    /** A factory that trusts any certificate. Only for the Samsung TV on the LAN (self-signed). */
    public static SSLSocketFactory trustAll() {
        try {
            SSLContext ctx = SSLContext.getInstance("TLSv1.2");
            ctx.init(null, new TrustManager[]{new X509TrustManager() {
                public void checkClientTrusted(java.security.cert.X509Certificate[] c, String a) {}
                public void checkServerTrusted(java.security.cert.X509Certificate[] c, String a) {}
                public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
            }}, null);
            return new Tls(ctx.getSocketFactory());
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private Socket on(Socket s) {
        if (s instanceof SSLSocket) {
            SSLSocket ss = (SSLSocket) s;
            java.util.List<String> want = new java.util.ArrayList<>();
            for (String p : ss.getSupportedProtocols()) if (p.equals("TLSv1.2") || p.equals("TLSv1.1") || p.equals("TLSv1")) want.add(p);
            ss.setEnabledProtocols(want.toArray(new String[0]));
        }
        return s;
    }
    @Override public String[] getDefaultCipherSuites() { return d.getDefaultCipherSuites(); }
    @Override public String[] getSupportedCipherSuites() { return d.getSupportedCipherSuites(); }
    @Override public Socket createSocket(Socket s, String h, int p, boolean a) throws IOException { return on(d.createSocket(s, h, p, a)); }
    @Override public Socket createSocket(String h, int p) throws IOException { return on(d.createSocket(h, p)); }
    @Override public Socket createSocket(String h, int p, InetAddress l, int lp) throws IOException { return on(d.createSocket(h, p, l, lp)); }
    @Override public Socket createSocket(InetAddress h, int p) throws IOException { return on(d.createSocket(h, p)); }
    @Override public Socket createSocket(InetAddress a, int p, InetAddress l, int lp) throws IOException { return on(d.createSocket(a, p, l, lp)); }
}
