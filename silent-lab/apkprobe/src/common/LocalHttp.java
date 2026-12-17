package com.yoki.silentprobe;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Minimal HTTP/1.x parser: no bodies, no remote hosts, no arbitrary paths. */
final class LocalHttp {
    static final int MAX_HEADERS = 8192;
    static final class BadRequest extends IOException {
        BadRequest(String message) { super(message); }
    }
    static String request(InputStream input) throws IOException {
        StringBuilder line = new StringBuilder();
        String route = null, host = null;
        int total = 0, lines = 0;
        while (++total <= MAX_HEADERS) {
            int c = input.read();
            if (c == -1) throw new BadRequest("incomplete headers");
            if (c == '\r') continue;
            if (c != '\n') {
                if (c < 32 || c > 126) throw new BadRequest("invalid header byte");
                line.append((char)c); continue;
            }
            String value = line.toString(); line.setLength(0);
            if (++lines > 64) throw new BadRequest("too many headers");
            if (lines == 1) {
                String[] parts = value.split(" ", -1);
                if (parts.length != 3 || !"GET".equals(parts[0]) || !parts[2].matches("HTTP/1\\.[01]")) throw new BadRequest("method/version");
                route = parts[1];
            } else if (value.isEmpty()) {
                if (host == null || !host.matches("(?i)(localhost|127\\.0\\.0\\.1|\\[::1\\])(:[0-9]{1,5})?")) throw new BadRequest("local host required");
                if (route.matches("/\\?offset=-?[0-9]{1,12}(\\.[0-9]{1,3})?")) return "/";
                if ("/".equals(route) || "/video".equals(route) || "/stream".equals(route) || "/player.js".equals(route)) return route;
                throw new BadRequest("unknown path");
            } else {
                int sep = value.indexOf(':');
                if (sep < 1) throw new BadRequest("invalid header");
                String key = value.substring(0,sep).toLowerCase(Locale.ROOT), val = value.substring(sep+1).trim();
                if ("host".equals(key)) { if (host != null) throw new BadRequest("duplicate host"); host=val; }
                if ("transfer-encoding".equals(key) || ("content-length".equals(key) && !"0".equals(val))) throw new BadRequest("body not allowed");
            }
        }
        throw new BadRequest("headers too large");
    }
    static void ascii(OutputStream out, String value) throws IOException { out.write(value.getBytes(StandardCharsets.US_ASCII)); }
    static void response(OutputStream out, String status, String type, byte[] body) throws IOException {
        ascii(out,"HTTP/1.1 "+status+"\r\nContent-Type: "+type+"\r\nContent-Length: "+body.length+"\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nCross-Origin-Resource-Policy: same-origin\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n");
        out.write(body); out.flush();
    }
}
