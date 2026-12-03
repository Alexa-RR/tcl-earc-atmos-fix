package com.local.earcfix;

import android.util.Log;
import java.io.*;
import java.net.*;

/**
 * Tiny loopback HTTP server that answers every request with "204 No Content".
 * Android's network validation can be pointed at it (captive_portal_http_url) so an
 * intentionally offline network is still marked as having internet.
 */
public class CheckServer extends Thread {
    static final int PORT = 8204;
    private ServerSocket ss;

    CheckServer() { super("CheckServer"); setDaemon(true); }

    @Override public void run() {
        try {
            ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT));
            Log.i(FixService.TAG, "check server listening on 127.0.0.1:" + PORT);
            while (!isInterrupted()) {
                try (Socket s = ss.accept()) {
                    s.setSoTimeout(3000);
                    BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream()));
                    String line;
                    while ((line = r.readLine()) != null && !line.isEmpty()) { /* drain headers */ }
                    OutputStream o = s.getOutputStream();
                    o.write("HTTP/1.1 204 No Content\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes());
                    o.flush();
                } catch (IOException e) { /* ignore bad client */ }
            }
        } catch (IOException e) {
            Log.e(FixService.TAG, "check server failed", e);
        }
    }

    void close() { interrupt(); try { if (ss != null) ss.close(); } catch (IOException ignored) {} }
}
