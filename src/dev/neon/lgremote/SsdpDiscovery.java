package dev.neon.lgremote;

import android.content.Context;
import android.net.wifi.WifiManager;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** SSDP LAN discovery for LG webOS TVs + Wake-on-LAN magic packet sender. */
public final class SsdpDiscovery {
    public static final class TvInfo {
        public final String ip;
        public final String udn;
        public final String name;
        public final String model;

        public TvInfo(String ip, String udn, String name, String model) {
            this.ip = ip;
            this.udn = udn != null ? udn : "";
            this.name = (name != null && !name.isEmpty()) ? name : ("LG TV (" + ip + ")");
            this.model = model != null ? model : "";
        }
    }

    private static final String[] SEARCH_TARGETS = {
        "urn:lge-com:service:webos-second-screen:1",
        "urn:schemas-upnp-org:device:MediaRenderer:1"
    };

    public static List<TvInfo> discover(Context ctx, int timeoutMs) {
        Map<String, TvInfo> found = new LinkedHashMap<>();
        WifiManager.MulticastLock lock = null;
        DatagramSocket sock = null;
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                lock = wm.createMulticastLock("lg-remote-ssdp");
                lock.setReferenceCounted(false);
                lock.acquire();
            }

            sock = new DatagramSocket();
            sock.setSoTimeout(350);
            InetAddress mcast = InetAddress.getByName("239.255.255.250");

            for (String st : SEARCH_TARGETS) {
                String msg = "M-SEARCH * HTTP/1.1\r\n"
                        + "HOST: 239.255.255.250:1900\r\n"
                        + "MAN: \"ssdp:discover\"\r\n"
                        + "MX: 2\r\n"
                        + "ST: " + st + "\r\n\r\n";
                byte[] bytes = msg.getBytes(StandardCharsets.US_ASCII);
                sock.send(new DatagramPacket(bytes, bytes.length, mcast, 1900));
            }

            long deadline = System.currentTimeMillis() + timeoutMs;
            byte[] buf = new byte[2048];
            while (System.currentTimeMillis() < deadline) {
                try {
                    DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                    sock.receive(pkt);
                    String resp = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                    String ip = pkt.getAddress().getHostAddress();
                    if (ip == null || found.containsKey(ip)) continue;

                    String upper = resp.toUpperCase(Locale.US);
                    boolean isWebOs = upper.contains("WEBOS") || upper.contains("LGE-COM") || upper.contains("LG ");
                    String location = extractHeader(resp, "LOCATION");
                    String usn = extractHeader(resp, "USN");
                    String udn = parseUdn(usn);
                    String name = null;
                    String model = null;

                    if (location != null) {
                        String xml = fetchUrl(location, 900);
                        if (xml != null) {
                            String xmlUpper = xml.toUpperCase(Locale.US);
                            if (xmlUpper.contains("LG ELECTRONICS") || xmlUpper.contains("WEBOS") || xmlUpper.contains("LGE")) {
                                isWebOs = true;
                            }
                            name = extractTag(xml, "friendlyName");
                            model = extractTag(xml, "modelName");
                            String xmlUdn = extractTag(xml, "UDN");
                            if (xmlUdn != null && !xmlUdn.isEmpty()) udn = xmlUdn;
                        }
                    }

                    if (isWebOs) {
                        found.put(ip, new TvInfo(ip, udn, name, model));
                    }
                } catch (java.net.SocketTimeoutException ignored) {
                    // keep polling until deadline
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (sock != null) sock.close();
            if (lock != null && lock.isHeld()) {
                try { lock.release(); } catch (Exception ignored) {}
            }
        }
        return new ArrayList<>(found.values());
    }

    public static boolean sendWol(String macStr, String lastIp) {
        if (macStr == null) return false;
        String hex = macStr.replaceAll("[^0-9A-Fa-f]", "");
        if (hex.length() != 12) return false;
        byte[] mac = new byte[6];
        for (int i = 0; i < 6; i++) {
            mac[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        byte[] packet = new byte[6 + 16 * 6];
        for (int i = 0; i < 6; i++) packet[i] = (byte) 0xFF;
        for (int i = 0; i < 16; i++) System.arraycopy(mac, 0, packet, 6 + i * 6, 6);

        boolean sent = false;
        try (DatagramSocket sock = new DatagramSocket()) {
            sock.setBroadcast(true);
            List<String> targets = new ArrayList<>();
            targets.add("255.255.255.255");
            if (lastIp != null) {
                int dot = lastIp.lastIndexOf('.');
                if (dot > 0) targets.add(lastIp.substring(0, dot) + ".255");
            }
            for (String target : targets) {
                InetAddress addr = InetAddress.getByName(target);
                for (int port : new int[]{9, 7}) {
                    sock.send(new DatagramPacket(packet, packet.length, addr, port));
                    sent = true;
                }
            }
        } catch (Exception ignored) {}
        return sent;
    }

    private static String extractHeader(String headers, String key) {
        Pattern p = Pattern.compile("(?im)^" + Pattern.quote(key) + "\\s*:\\s*(.+)$");
        Matcher m = p.matcher(headers);
        return m.find() ? m.group(1).trim() : null;
    }

    private static String parseUdn(String usn) {
        if (usn == null) return "";
        int idx = usn.indexOf("::");
        return idx > 0 ? usn.substring(0, idx).trim() : usn.trim();
    }

    private static String extractTag(String xml, String tag) {
        Pattern p = Pattern.compile("<" + tag + "[^>]*>([^<]+)</" + tag + ">", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(xml);
        return m.find() ? m.group(1).trim() : null;
    }

    private static String fetchUrl(String urlStr, int timeoutMs) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            if (conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[1024];
                int n;
                while ((n = in.read(buf)) != -1 && out.size() < 32768) {
                    out.write(buf, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
