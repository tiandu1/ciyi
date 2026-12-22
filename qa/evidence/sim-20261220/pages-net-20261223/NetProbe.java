import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public class NetProbe {
    static long now() { return System.nanoTime() / 1000000L; }
    public static void main(String[] args) throws Exception {
        String url = args.length > 0 ? args[0] : "https://tiandu1.github.io/ciyi/";
        int attempts = args.length > 1 ? Integer.parseInt(args[1]) : 5;
        int interval = args.length > 2 ? Integer.parseInt(args[2]) : 1000;
        int timeoutMs = args.length > 3 ? Integer.parseInt(args[3]) : 8000;
        java.net.URI u = java.net.URI.create(url);
        String host = u.getHost();
        int port = u.getPort() > 0 ? u.getPort() : 443;
        System.out.println("probe url=" + url + " host=" + host + " port=" + port + " attempts=" + attempts + " intervalMs=" + interval + " timeoutMs=" + timeoutMs);
        System.out.println("dns_servers=" + java.util.Arrays.toString(new String[]{
            System.getProperty("sun.net.spi.nameservice.nameservers", "(n/a)")}));
        for (int i = 1; i <= attempts; i++) {
            String ip = "-";
            long t0 = now();
            String dnsErr = "";
            try {
                InetAddress[] addrs = InetAddress.getAllByName(host);
                StringBuilder sb = new StringBuilder();
                for (InetAddress a : addrs) { if (sb.length() > 0) sb.append(","); sb.append(a.getHostAddress()); }
                ip = sb.toString();
            } catch (Exception e) { dnsErr = e.getClass().getSimpleName() + ":" + e.getMessage(); }
            long dnsMs = now() - t0;

            long tcpMs = -1, tlsMs = -1, httpMs = -1;
            int code = -1, bytes = -1;
            String err = "";
            try {
                Socket raw = new Socket();
                long t1 = now();
                raw.connect(new InetSocketAddress(host, port), timeoutMs);
                tcpMs = now() - t1;
                SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                        .createSocket(raw, host, port, true);
                long t2 = now();
                ssl.startHandshake();
                tlsMs = now() - t2;
                ssl.close();
                raw.close();
            } catch (Exception e) { err += " tlsErr=" + e.getClass().getSimpleName() + ":" + e.getMessage(); }

            try {
                long t3 = now();
                HttpsURLConnection c = (HttpsURLConnection) new java.net.URL(url).openConnection();
                c.setConnectTimeout(timeoutMs);
                c.setReadTimeout(timeoutMs);
                c.setUseCaches(false);
                c.setRequestProperty("Cache-Control", "no-cache");
                c.setRequestProperty("Connection", "close");
                c.setInstanceFollowRedirects(false);
                code = c.getResponseCode();
                InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                int n = 0; if (in != null) { byte[] buf = new byte[8192]; int r; while ((r = in.read(buf)) > 0) n += r; in.close(); }
                bytes = n;
                httpMs = now() - t3;
                c.disconnect();
            } catch (Exception e) { err += " httpErr=" + e.getClass().getSimpleName() + ":" + e.getMessage(); }

            System.out.println("attempt=" + i + " dnsMs=" + dnsMs + " ip=" + ip + (dnsErr.isEmpty() ? "" : " dnsErr=" + dnsErr)
                    + " tcpMs=" + tcpMs + " tlsMs=" + tlsMs + " httpCode=" + code + " bytes=" + bytes + " httpMs=" + httpMs + err);
            if (i < attempts) Thread.sleep(interval);
        }
    }
}
