package com.therealbook;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import com.therealbook.http.ApiHandler;
import com.therealbook.http.HttpUtils;
import com.therealbook.store.DataStore;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;

/**
 * Main entry point for The Real Book - Java Educational Social Platform.
 */
public final class Main {
    private final HttpServer server;
    private final DataStore store;
    private final Path publicDir;

    public Main(Path baseDir, int port) throws IOException {
        this.store = new DataStore(baseDir);
        this.publicDir = baseDir.resolve("public").toAbsolutePath().normalize();
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        this.server.createContext("/api", new ApiHandler(store));
        this.server.createContext("/", new StaticHandler(publicDir));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    public DataStore getStore() {
        return store;
    }

    public static void main(String[] args) throws IOException {
        int port = 8080;
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) {
            port = Integer.parseInt(envPort.trim());
        } else if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }

        Path baseDir = Path.of(".").toAbsolutePath().normalize();
        Main app = new Main(baseDir, port);
        app.start();
        System.out.println("====================================================");
        System.out.println("  The Real Book (Java 23 Educational Platform)");
        System.out.println("  Running at: http://localhost:" + app.getPort());
        System.out.println("====================================================");
    }

    private record StaticHandler(Path publicDir) implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            String reqPath = ex.getRequestURI().getPath();
            if (reqPath == null || "/".equals(reqPath)) {
                reqPath = "/index.html";
            }
            Path resolved = publicDir.resolve(reqPath.substring(1)).normalize();
            if (!resolved.startsWith(publicDir) || !Files.exists(resolved) || Files.isDirectory(resolved)) {
                // Fallback to index.html for client-side views
                resolved = publicDir.resolve("index.html");
            }
            if (!Files.exists(resolved)) {
                HttpUtils.sendError(ex, 404, "Frontend assets not found.");
                return;
            }
            String mime = HttpUtils.guessMime(resolved.getFileName().toString());
            HttpUtils.sendFile(ex, resolved, mime, false, null);
        }
    }
}
