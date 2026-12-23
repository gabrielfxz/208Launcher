package br.gabriel.p208launcher;

import org.json.JSONObject;

import java.util.Base64;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Servidor HTTP + SSE mínimo sobre ServerSocket para o controle remoto web.
 * Sem dependências externas, faz bind apenas no IP da interface Wi-Fi,
 * exige token de sessão de 128 bits comparado em tempo constante e aplica
 * limites de tamanho, timeout e rate limit por IP.
 */
final class RemoteServer {

    private static final int PORT_MIN = 8080;
    private static final int PORT_MAX = 8085;
    private static final int SOCKET_READ_TIMEOUT_MS = 5000;
    private static final int MAX_HEADER_BYTES = 8192;
    private static final int MAX_BODY_BYTES = 8192;
    private static final int MAX_SSE_CLIENTS = 12;
    private static final long RATE_WINDOW_MS = 2000L;
    private static final int RATE_MAX_COMMANDS = 30;
    private static final long KEEPALIVE_INTERVAL_SEC = 15L;

    interface Callback {
        String getStateJson();
        void onCommand(String cmd, JSONObject payload);
        void onClientJoined(String ip);
        void onClientsChanged();
    }

    static final class ClientInfo {
        final String ip;
        final long connectedAtMs;

        ClientInfo(String ip, long connectedAtMs) {
            this.ip = ip;
            this.connectedAtMs = connectedAtMs;
        }
    }

    private static final class SseClient {
        final String ip;
        final Socket socket;
        final OutputStream out;

        SseClient(String ip, Socket socket, OutputStream out) {
            this.ip = ip;
            this.socket = socket;
            this.out = out;
        }
    }

    private static final class RateBucket {
        long windowStartMs;
        int count;
    }

    private final byte[] htmlBytes;
    private final SecureRandom random = new SecureRandom();
    private final CopyOnWriteArrayList<SseClient> sseClients = new CopyOnWriteArrayList<SseClient>();
    private final ConcurrentHashMap<String, ClientInfo> connectedClients = new ConcurrentHashMap<String, ClientInfo>();
    private final ConcurrentHashMap<String, RateBucket> rateBuckets = new ConcurrentHashMap<String, RateBucket>();

    private volatile Callback callback;
    private volatile boolean running = false;
    private volatile String token;
    private volatile String hostIp;
    private volatile int port = -1;

    private ServerSocket serverSocket;
    private Thread acceptThread;
    private ExecutorService requestPool;
    private ScheduledExecutorService keepAliveScheduler;

    RemoteServer(byte[] htmlBytes, Callback callback) {
        this.htmlBytes = htmlBytes;
        this.callback = callback;
        this.token = generateToken();
    }

    void setCallback(Callback callback) {
        this.callback = callback;
    }

    boolean isRunning() {
        return running;
    }

    String getHostIp() {
        return hostIp;
    }

    int getPort() {
        return port;
    }

    String getToken() {
        return token;
    }

    String getBaseUrl() {
        if (hostIp == null || port <= 0) return "";
        return "http://" + hostIp + ":" + port;
    }

    String getPairUrl() {
        if (hostIp == null || port <= 0) return "";
        return "http://" + hostIp + ":" + port + "/?t=" + token;
    }

    List<ClientInfo> getConnectedClients() {
        List<ClientInfo> list = new ArrayList<ClientInfo>(connectedClients.values());
        Collections.sort(list, (a, b) -> Long.compare(b.connectedAtMs, a.connectedAtMs));
        return list;
    }

    synchronized void start(InetAddress bindAddress) throws IOException {
        if (running) stop();
        ServerSocket ss = null;
        IOException lastError = null;
        for (int p = PORT_MIN; p <= PORT_MAX; p++) {
            try {
                ss = new ServerSocket(p, 16, bindAddress);
                port = p;
                break;
            } catch (IOException e) {
                lastError = e;
            }
        }
        if (ss == null) {
            throw lastError != null ? lastError : new IOException("Nenhuma porta livre entre 8080 e 8085");
        }
        serverSocket = ss;
        hostIp = bindAddress.getHostAddress();
        if (token == null || token.isEmpty()) token = generateToken();
        running = true;

        requestPool = Executors.newCachedThreadPool();
        keepAliveScheduler = Executors.newSingleThreadScheduledExecutor();
        keepAliveScheduler.scheduleAtFixedRate(this::sendKeepAlive,
                KEEPALIVE_INTERVAL_SEC, KEEPALIVE_INTERVAL_SEC, TimeUnit.SECONDS);

        acceptThread = new Thread(this::acceptLoop, "p208-remote-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    synchronized void stop() {
        running = false;
        closeQuietly(serverSocket);
        serverSocket = null;
        closeAllSseClients();
        connectedClients.clear();
        rateBuckets.clear();
        if (keepAliveScheduler != null) {
            keepAliveScheduler.shutdownNow();
            keepAliveScheduler = null;
        }
        if (requestPool != null) {
            requestPool.shutdownNow();
            requestPool = null;
        }
        if (acceptThread != null) {
            acceptThread.interrupt();
            acceptThread = null;
        }
        port = -1;
    }

    synchronized void rotateToken() {
        token = generateToken();
        closeAllSseClients();
        connectedClients.clear();
        rateBuckets.clear();
        Callback cb = callback;
        if (cb != null) cb.onClientsChanged();
    }

    void broadcastState(String stateJson) {
        if (!running || stateJson == null || sseClients.isEmpty()) return;
        byte[] payload = ("event: state\ndata: " + stateJson + "\n\n").getBytes(StandardCharsets.UTF_8);
        for (SseClient client : sseClients) {
            try {
                synchronized (client.out) {
                    client.out.write(payload);
                    client.out.flush();
                }
            } catch (IOException e) {
                removeSseClient(client);
            }
        }
    }

    private void sendKeepAlive() {
        if (!running || sseClients.isEmpty()) return;
        byte[] ping = ": keepalive\n\n".getBytes(StandardCharsets.UTF_8);
        for (SseClient client : sseClients) {
            try {
                synchronized (client.out) {
                    client.out.write(ping);
                    client.out.flush();
                }
            } catch (IOException e) {
                removeSseClient(client);
            }
        }
    }

    private void acceptLoop() {
        while (running) {
            ServerSocket ss = serverSocket;
            if (ss == null || ss.isClosed()) break;
            try {
                final Socket socket = ss.accept();
                ExecutorService pool = requestPool;
                if (pool != null && !pool.isShutdown()) {
                    pool.execute(() -> handleConnection(socket));
                } else {
                    closeQuietly(socket);
                }
            } catch (IOException e) {
                if (!running) break;
            }
        }
    }

    private void handleConnection(Socket socket) {
        boolean keepSocketOpen = false;
        try {
            socket.setSoTimeout(SOCKET_READ_TIMEOUT_MS);
            socket.setTcpNoDelay(true);
            BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
            OutputStream out = socket.getOutputStream();

            String requestLine = readLineLimited(in, 2048);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                sendSimple(out, 400, "Bad Request", "application/json", "{\"error\":\"bad_request\"}");
                return;
            }
            String method = parts[0].toUpperCase(Locale.ROOT);
            String rawTarget = parts[1];

            Map<String, String> headers = new HashMap<String, String>();
            int totalHeaderBytes = requestLine.length();
            while (true) {
                String line = readLineLimited(in, 2048);
                if (line == null || line.isEmpty()) break;
                totalHeaderBytes += line.length();
                if (totalHeaderBytes > MAX_HEADER_BYTES) {
                    sendSimple(out, 431, "Request Header Fields Too Large", "application/json",
                            "{\"error\":\"headers_too_large\"}");
                    return;
                }
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String name = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
                    String value = line.substring(colon + 1).trim();
                    headers.put(name, value);
                }
            }

            String path = rawTarget;
            String query = "";
            int qIdx = rawTarget.indexOf('?');
            if (qIdx >= 0) {
                path = rawTarget.substring(0, qIdx);
                query = rawTarget.substring(qIdx + 1);
            }

            String clientIp = socket.getInetAddress() != null
                    ? socket.getInetAddress().getHostAddress() : "desconhecido";

            if ("GET".equals(method) && ("/".equals(path) || "/index.html".equals(path))) {
                sendBytes(out, 200, "OK", "text/html; charset=utf-8", htmlBytes);
                return;
            }

            if ("GET".equals(method) && "/api/state".equals(path)) {
                if (!isAuthorized(headers.get("x-remote-token"))) {
                    sendSimple(out, 401, "Unauthorized", "application/json", "{\"error\":\"unauthorized\"}");
                    return;
                }
                recordClient(clientIp);
                Callback cb = callback;
                String json = cb != null ? cb.getStateJson() : "{}";
                sendSimple(out, 200, "OK", "application/json; charset=utf-8", json);
                return;
            }

            if ("GET".equals(method) && "/api/events".equals(path)) {
                String provided = headers.get("x-remote-token");
                if (provided == null || provided.isEmpty()) {
                    provided = extractQueryParam(query, "t");
                }
                if (!isAuthorized(provided)) {
                    sendSimple(out, 401, "Unauthorized", "application/json", "{\"error\":\"unauthorized\"}");
                    return;
                }
                if (sseClients.size() >= MAX_SSE_CLIENTS) {
                    sendSimple(out, 503, "Service Unavailable", "application/json", "{\"error\":\"too_many_clients\"}");
                    return;
                }
                recordClient(clientIp);
                socket.setSoTimeout(0);
                String sseHeaders = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: text/event-stream; charset=utf-8\r\n"
                        + "Cache-Control: no-cache, no-store\r\n"
                        + "Connection: keep-alive\r\n"
                        + "X-Accel-Buffering: no\r\n"
                        + "\r\n";
                out.write(sseHeaders.getBytes(StandardCharsets.UTF_8));
                Callback cb = callback;
                String initial = cb != null ? cb.getStateJson() : "{}";
                out.write(("event: state\ndata: " + initial + "\n\n").getBytes(StandardCharsets.UTF_8));
                out.flush();

                SseClient client = new SseClient(clientIp, socket, out);
                sseClients.add(client);
                keepSocketOpen = true;
                return;
            }

            if ("POST".equals(method) && "/api/command".equals(path)) {
                if (!isAuthorized(headers.get("x-remote-token"))) {
                    sendSimple(out, 401, "Unauthorized", "application/json", "{\"error\":\"unauthorized\"}");
                    return;
                }
                if (!allowRate(clientIp)) {
                    sendSimple(out, 429, "Too Many Requests", "application/json", "{\"error\":\"rate_limited\"}");
                    return;
                }
                int contentLength = parseContentLength(headers.get("content-length"));
                if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
                    sendSimple(out, 413, "Payload Too Large", "application/json", "{\"error\":\"payload_too_large\"}");
                    return;
                }
                byte[] body = readExact(in, contentLength);
                if (body == null) {
                    sendSimple(out, 400, "Bad Request", "application/json", "{\"error\":\"incomplete_body\"}");
                    return;
                }
                recordClient(clientIp);
                try {
                    JSONObject payload = new JSONObject(new String(body, StandardCharsets.UTF_8));
                    String cmd = payload.optString("cmd", "");
                    if (cmd.isEmpty()) {
                        sendSimple(out, 400, "Bad Request", "application/json", "{\"error\":\"missing_cmd\"}");
                        return;
                    }
                    Callback cb = callback;
                    if (cb != null) cb.onCommand(cmd, payload);
                    String state = cb != null ? cb.getStateJson() : "{}";
                    sendSimple(out, 200, "OK", "application/json; charset=utf-8", state);
                } catch (Exception e) {
                    sendSimple(out, 400, "Bad Request", "application/json", "{\"error\":\"invalid_json\"}");
                }
                return;
            }

            sendSimple(out, 404, "Not Found", "application/json", "{\"error\":\"not_found\"}");
        } catch (IOException ignored) {
            // Timeout ou cliente fechou conexão normalmente.
        } finally {
            if (!keepSocketOpen) {
                closeQuietly(socket);
            }
        }
    }

    private void recordClient(String ip) {
        long now = System.currentTimeMillis();
        ClientInfo previous = connectedClients.putIfAbsent(ip, new ClientInfo(ip, now));
        Callback cb = callback;
        if (previous == null && cb != null) {
            cb.onClientJoined(ip);
            cb.onClientsChanged();
        }
    }

    private void removeSseClient(SseClient client) {
        sseClients.remove(client);
        closeQuietly(client.socket);
    }

    private void closeAllSseClients() {
        for (Iterator<SseClient> it = sseClients.iterator(); it.hasNext(); ) {
            SseClient c = it.next();
            closeQuietly(c.socket);
        }
        sseClients.clear();
    }

    private boolean isAuthorized(String provided) {
        String expected = token;
        if (expected == null || provided == null || provided.isEmpty()) return false;
        byte[] a = expected.getBytes(StandardCharsets.UTF_8);
        byte[] b = provided.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private boolean allowRate(String ip) {
        long now = System.currentTimeMillis();
        RateBucket bucket = rateBuckets.get(ip);
        if (bucket == null) {
            bucket = new RateBucket();
            bucket.windowStartMs = now;
            bucket.count = 0;
            RateBucket existing = rateBuckets.putIfAbsent(ip, bucket);
            if (existing != null) bucket = existing;
        }
        synchronized (bucket) {
            if (now - bucket.windowStartMs >= RATE_WINDOW_MS) {
                bucket.windowStartMs = now;
                bucket.count = 1;
                return true;
            }
            bucket.count++;
            return bucket.count <= RATE_MAX_COMMANDS;
        }
    }

    private String generateToken() {
        byte[] bytes = new byte[16]; // 128 bits
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static int parseContentLength(String header) {
        if (header == null || header.isEmpty()) return 0;
        try {
            return Integer.parseInt(header.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String extractQueryParam(String query, String key) {
        if (query == null || query.isEmpty()) return null;
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String k = pair.substring(0, eq);
            if (key.equals(k)) {
                try {
                    return URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                } catch (Exception e) {
                    return pair.substring(eq + 1);
                }
            }
        }
        return null;
    }

    private static String readLineLimited(InputStream in, int maxLen) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(128);
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') {
                buf.write(b);
                if (buf.size() > maxLen) throw new IOException("Linha excedeu o limite");
            }
        }
        if (b == -1 && buf.size() == 0) return null;
        return new String(buf.toByteArray(), StandardCharsets.UTF_8);
    }

    private static byte[] readExact(InputStream in, int length) throws IOException {
        byte[] data = new byte[length];
        int offset = 0;
        while (offset < length) {
            int r = in.read(data, offset, length - offset);
            if (r == -1) return null;
            offset += r;
        }
        return data;
    }

    private static void sendSimple(OutputStream out, int code, String reason,
                                   String contentType, String body) throws IOException {
        sendBytes(out, code, reason, contentType, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendBytes(OutputStream out, int code, String reason,
                                  String contentType, byte[] body) throws IOException {
        String header = "HTTP/1.1 " + code + " " + reason + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n"
                + "\r\n";
        out.write(header.getBytes(StandardCharsets.UTF_8));
        out.write(body);
        out.flush();
    }

    private static void closeQuietly(Socket s) {
        if (s != null) {
            try { s.close(); } catch (IOException ignored) { }
        }
    }

    private static void closeQuietly(ServerSocket s) {
        if (s != null) {
            try { s.close(); } catch (IOException ignored) { }
        }
    }
}
