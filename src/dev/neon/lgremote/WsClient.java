package dev.neon.lgremote;

import android.util.Log;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** Minimal RFC 6455 WebSocket client supporting ws:// and self-signed wss:// on LAN. */
public final class WsClient {
    public interface Listener {
        void onOpen();
        void onMessage(String text);
        void onClosed(String reason);
    }

    private static final String TAG = "LGRemote";
    private static final SecureRandom RNG = new SecureRandom();
    private final URI uri;
    private final Listener listener;
    private final Object writeLock = new Object();
    private final ScheduledExecutorService writer = Executors.newSingleThreadScheduledExecutor();
    private Socket socket;
    private OutputStream out;
    private volatile boolean open;
    private volatile boolean closedByClient;

    public WsClient(String url, Listener listener) {
        this.uri = URI.create(url);
        this.listener = listener;
    }

    public boolean isOpen() {
        return open;
    }

    public void connect(int timeoutMs) {
        Thread t = new Thread(() -> runLoop(timeoutMs), "ws-" + uri.getPort());
        t.setDaemon(true);
        t.start();
    }

    private void runLoop(int timeoutMs) {
        try {
            boolean tls = "wss".equalsIgnoreCase(uri.getScheme());
            String host = uri.getHost();
            if (host == null || host.isEmpty()) {
                throw new IOException("Invalid WebSocket host");
            }
            int port = uri.getPort() > 0 ? uri.getPort() : (tls ? 3001 : 3000);
            String path = uri.getRawPath();
            if (path == null || path.isEmpty()) path = "/";
            if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();

            Log.d(TAG, "WS connecting: " + uri);
            Socket raw = new Socket();
            raw.connect(new InetSocketAddress(host, port), timeoutMs);
            raw.setTcpNoDelay(true);
            raw.setKeepAlive(true);
            raw.setSoTimeout(0);

            if (tls) {
                SSLContext sc = SSLContext.getInstance("TLS");
                sc.init(null, new TrustManager[]{new X509TrustManager() {
                    public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    public void checkClientTrusted(X509Certificate[] c, String a) {}
                    public void checkServerTrusted(X509Certificate[] c, String a) {}
                }}, RNG);
                SSLSocket ssl = (SSLSocket) sc.getSocketFactory().createSocket(raw, host, port, true);
                ssl.setSoTimeout(timeoutMs);
                ssl.startHandshake();
                ssl.setSoTimeout(0);
                socket = ssl;
            } else {
                socket = raw;
            }

            out = socket.getOutputStream();
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));

            byte[] keyBytes = new byte[16];
            RNG.nextBytes(keyBytes);
            String secKey = Base64.getEncoder().encodeToString(keyBytes);

            String req = "GET " + path + " HTTP/1.1\r\n"
                    + "Host: " + host + ":" + port + "\r\n"
                    + "Upgrade: websocket\r\n"
                    + "Connection: Upgrade\r\n"
                    + "Sec-WebSocket-Key: " + secKey + "\r\n"
                    + "Sec-WebSocket-Version: 13\r\n\r\n";
            out.write(req.getBytes(StandardCharsets.US_ASCII));
            out.flush();

            String statusLine = readHeaderLine(in);
            if (statusLine == null || !statusLine.contains("101")) {
                throw new IOException("Handshake failed: " + statusLine);
            }
            while (true) {
                String line = readHeaderLine(in);
                if (line == null || line.isEmpty()) break;
            }

            open = true;
            Log.d(TAG, "WS open: " + uri);
            try {
                writer.scheduleWithFixedDelay(() -> {
                    if (open && !closedByClient) sendFrameAsync(0x9, new byte[0]);
                }, 20, 20, TimeUnit.SECONDS);
            } catch (RejectedExecutionException ignored) {}
            listener.onOpen();

            ByteArrayOutputStream fragBuf = new ByteArrayOutputStream();
            while (!closedByClient) {
                int b0 = in.readUnsignedByte();
                int b1 = in.readUnsignedByte();
                boolean fin = (b0 & 0x80) != 0;
                int opcode = b0 & 0x0F;
                boolean masked = (b1 & 0x80) != 0;
                long len = b1 & 0x7F;
                if (len == 126) len = in.readUnsignedShort();
                else if (len == 127) len = in.readLong();

                byte[] mask = null;
                if (masked) {
                    mask = new byte[4];
                    in.readFully(mask);
                }
                if (len > 4_194_304) throw new IOException("Frame too large");
                byte[] payload = new byte[(int) len];
                in.readFully(payload);
                if (mask != null) {
                    for (int i = 0; i < payload.length; i++) {
                        payload[i] ^= mask[i & 3];
                    }
                }

                if (opcode == 0x8) {
                    break;
                } else if (opcode == 0x9) {
                    sendFrameAsync(0xA, payload);
                } else if (opcode == 0xA) {
                    // pong
                } else if (opcode == 0x1 || opcode == 0x0) {
                    fragBuf.write(payload);
                    if (fin) {
                        String msg = new String(fragBuf.toByteArray(), StandardCharsets.UTF_8);
                        fragBuf.reset();
                        listener.onMessage(msg);
                    }
                }
            }
            closeQuietly("closed");
        } catch (Exception e) {
            Log.d(TAG, "WS error " + uri + ": " + e);
            closeQuietly(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    private static String readHeaderLine(DataInputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(128);
        int prev = -1;
        while (true) {
            int b = in.read();
            if (b == -1) return buf.size() == 0 ? null : new String(buf.toByteArray(), StandardCharsets.US_ASCII);
            if (b == '\n') {
                byte[] arr = buf.toByteArray();
                int end = (prev == '\r' && arr.length > 0) ? arr.length - 1 : arr.length;
                return new String(arr, 0, end, StandardCharsets.US_ASCII);
            }
            buf.write(b);
            prev = b;
        }
    }

    /** Always dispatches socket writes off the caller thread (safe from Android Main Thread). */
    public boolean send(String text) {
        if (!open) return false;
        sendFrameAsync(0x1, text.getBytes(StandardCharsets.UTF_8));
        return true;
    }

    private void sendFrameAsync(int opcode, byte[] payload) {
        if (writer.isShutdown()) return;
        try {
            writer.execute(() -> {
                try {
                    sendFrame(opcode, payload);
                } catch (Exception e) {
                    if (!closedByClient) {
                        Log.d(TAG, "WS send failed " + uri + ": " + e);
                        closeQuietly(e.getMessage());
                    }
                }
            });
        } catch (RejectedExecutionException ignored) {}
    }

    private void sendFrame(int opcode, byte[] payload) throws IOException {
        synchronized (writeLock) {
            if (out == null) throw new IOException("Not connected");
            int len = payload.length;
            ByteArrayOutputStream frame = new ByteArrayOutputStream(len + 14);
            frame.write(0x80 | opcode);
            if (len < 126) {
                frame.write(0x80 | len);
            } else if (len < 65536) {
                frame.write(0x80 | 126);
                frame.write((len >> 8) & 0xFF);
                frame.write(len & 0xFF);
            } else {
                frame.write(0x80 | 127);
                for (int i = 7; i >= 0; i--) {
                    frame.write((int) ((len >> (8 * i)) & 0xFF));
                }
            }
            byte[] mask = new byte[4];
            RNG.nextBytes(mask);
            frame.write(mask);
            byte[] masked = new byte[len];
            for (int i = 0; i < len; i++) {
                masked[i] = (byte) (payload[i] ^ mask[i & 3]);
            }
            frame.write(masked);
            out.write(frame.toByteArray());
            out.flush();
        }
    }

    public void close() {
        closedByClient = true;
        closeQuietly("client closed");
    }

    private void closeQuietly(String reason) {
        boolean wasOpen = open || !closedByClient;
        open = false;
        try { if (socket != null) socket.close(); } catch (Exception ignored) {}
        writer.shutdown();
        if (wasOpen) {
            closedByClient = true;
            Log.d(TAG, "WS closed " + uri + ": " + reason);
            listener.onClosed(reason);
        }
    }
}
