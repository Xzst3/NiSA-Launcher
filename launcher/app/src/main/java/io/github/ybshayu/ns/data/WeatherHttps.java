package io.github.ybshayu.ns.data;

import android.content.Context;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/** Weather-only TLS. Never alter Android's global trust store, verifier or socket settings. */
public final class WeatherHttps {
    private final Context context;
    private SSLSocketFactory legacy, rootX1;

    WeatherHttps(Context app) { context = app; }

    /** Check the same TLS path as forecasts, without looking up a location or downloading a body. */
    public static int probe(Context app) throws IOException, GeneralSecurityException {
        return new WeatherHttps(app).request("https://api.open-meteo.com/", null);
    }

    String get(String address) throws IOException, GeneralSecurityException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(2048);
        request(address, out);
        return out.toString("UTF-8");
    }

    private int request(String address, ByteArrayOutputStream out) throws IOException, GeneralSecurityException {
        URL url = new URL(address);
        String host = url.getHost();
        if (!"https".equals(url.getProtocol()) || !("api.open-meteo.com".equals(host)
                || "ipwho.is".equals(host) || "ipinfo.io".equals(host))) throw new IOException();
        int api = Build.VERSION.SDK_INT;
        if (api < 21 && legacy == null) legacy = factory(null);
        try {
            return read(url, legacy, out);
        } catch (SSLHandshakeException failure) {
            // API 16–24 can lack ISRG Root X1. Only retry certificate-chain failures,
            // still checking the entire chain and original HTTPS hostname.
            if (api > 24 || !certificateFailure(failure)) throw failure;
            if (rootX1 == null) rootX1 = factory(isrgRoot());
            return read(url, rootX1, out);
        }
    }

    private static boolean certificateFailure(Throwable t) {
        for (int depth = 0; depth < 8 && t != null; depth++, t = t.getCause())
            if (t instanceof CertificateException || t instanceof CertPathValidatorException) return true;
        return false;
    }

    private KeyStore isrgRoot() throws IOException, GeneralSecurityException {
        KeyStore roots = KeyStore.getInstance(KeyStore.getDefaultType());
        roots.load(null, null);
        InputStream in = context.getAssets().open("weather/isrg-root-x1.der");
        try {
            roots.setCertificateEntry("isrg-root-x1",
                    CertificateFactory.getInstance("X.509").generateCertificate(in));
        } finally { in.close(); }
        return roots;
    }

    private static SSLSocketFactory factory(KeyStore roots) throws GeneralSecurityException {
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(roots);
        SSLContext tls = SSLContext.getInstance("TLSv1.2");
        tls.init(null, trust.getTrustManagers(), null);
        SSLSocketFactory sockets = tls.getSocketFactory();
        return Build.VERSION.SDK_INT < 21 ? new Tls12(sockets) : sockets;
    }

    private static int read(URL url, SSLSocketFactory sockets, ByteArrayOutputStream out) throws IOException {
        HttpsURLConnection c = (HttpsURLConnection) url.openConnection();
        try {
            if (sockets != null) c.setSSLSocketFactory(sockets);
            if (out == null) {
                c.setRequestMethod("HEAD");
                c.setUseCaches(false);
            }
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(5500);
            c.setReadTimeout(6500);
            c.setRequestProperty("User-Agent", "NiSA-Launcher/Android");
            int code = c.getResponseCode();
            if (out == null) return code;
            if (code != 200) throw new IOException("Weather service unavailable");
            InputStream input = c.getInputStream();
            try {
                byte[] buf = new byte[2048];
                for (int n; (n = input.read(buf)) != -1; ) {
                    if (out.size() + n > 65536) throw new IOException("Weather response too large");
                    out.write(buf, 0, n);
                }
                return code;
            } finally { input.close(); }
        } finally { c.disconnect(); }
    }

    // Android 4.1–4.4 supports TLS 1.2 but often leaves it disabled by default.
    private static final class Tls12 extends SSLSocketFactory {
        private final SSLSocketFactory delegate;
        Tls12(SSLSocketFactory delegate) { this.delegate = delegate; }
        private Socket enable(Socket socket) {
            if (socket instanceof SSLSocket)
                ((SSLSocket) socket).setEnabledProtocols(new String[]{"TLSv1.2"});
            return socket;
        }
        public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
        public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }
        public Socket createSocket() throws IOException { return enable(delegate.createSocket()); }
        public Socket createSocket(Socket s, String h, int p, boolean close) throws IOException {
            return enable(delegate.createSocket(s, h, p, close));
        }
        public Socket createSocket(String h, int p) throws IOException { return enable(delegate.createSocket(h, p)); }
        public Socket createSocket(String h, int p, InetAddress a, int q) throws IOException {
            return enable(delegate.createSocket(h, p, a, q));
        }
        public Socket createSocket(InetAddress h, int p) throws IOException { return enable(delegate.createSocket(h, p)); }
        public Socket createSocket(InetAddress h, int p, InetAddress a, int q) throws IOException {
            return enable(delegate.createSocket(h, p, a, q));
        }
    }
}
