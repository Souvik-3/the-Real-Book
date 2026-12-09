package com.therealbook.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.therealbook.json.Json;

import java.io.*;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * HTTP request/response utilities: JSON, multipart/form-data file uploads,
 * HTTP Range video streaming, and secure static/attachment serving.
 */
public final class HttpUtils {
    private static final int MAX_UPLOAD_BYTES = 120 * 1024 * 1024; // 120 MB

    private HttpUtils() {}

    public static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) return map;
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            } else if (!pair.isBlank()) {
                map.put(URLDecoder.decode(pair, StandardCharsets.UTF_8), "");
            }
        }
        return map;
    }

    public static byte[] readAllBytesLimited(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int total = 0;
        int n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > maxBytes) {
                throw new IllegalArgumentException("Payload exceeds maximum allowed size.");
            }
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    public static Map<String, Object> readJsonObject(HttpExchange ex) throws IOException {
        byte[] bytes = readAllBytesLimited(ex.getRequestBody(), 2 * 1024 * 1024);
        String body = new String(bytes, StandardCharsets.UTF_8);
        if (body.isBlank()) return new LinkedHashMap<>();
        return Json.parseObject(body);
    }

    public static void sendJson(HttpExchange ex, int status, Object payload) throws IOException {
        byte[] bytes = Json.stringify(payload).getBytes(StandardCharsets.UTF_8);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "application/json; charset=utf-8");
        h.set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    public static void sendError(HttpExchange ex, int status, String message) throws IOException {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("error", message);
        sendJson(ex, status, err);
    }

    public static String extractBearerToken(HttpExchange ex) {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        return q.get("token");
    }

    public static void sendFile(HttpExchange ex, Path file, String mimeType, boolean asAttachment, String downloadName)
            throws IOException {
        if (!Files.exists(file) || !Files.isRegularFile(file)) {
            sendError(ex, 404, "File not found.");
            return;
        }
        long fileSize = Files.size(file);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", mimeType != null ? mimeType : guessMime(file.getFileName().toString()));
        h.set("Accept-Ranges", "bytes");
        if (asAttachment) {
            String safeName = (downloadName != null && !downloadName.isBlank())
                    ? downloadName.replace("\"", "_")
                    : file.getFileName().toString();
            h.set("Content-Disposition", "attachment; filename=\"" + safeName + "\"");
        }

        String rangeHeader = ex.getRequestHeaders().getFirst("Range");
        if (!asAttachment && rangeHeader != null && rangeHeader.startsWith("bytes=") && fileSize > 0) {
            String spec = rangeHeader.substring(6).trim();
            int dash = spec.indexOf('-');
            if (dash >= 0) {
                String startStr = spec.substring(0, dash).trim();
                String endStr = spec.substring(dash + 1).trim();
                long start = startStr.isEmpty() ? 0 : Long.parseLong(startStr);
                long end = endStr.isEmpty() ? (fileSize - 1) : Math.min(fileSize - 1, Long.parseLong(endStr));
                if (start > end || start >= fileSize) {
                    h.set("Content-Range", "bytes */" + fileSize);
                    ex.sendResponseHeaders(416, -1);
                    return;
                }
                long len = end - start + 1;
                h.set("Content-Range", "bytes " + start + "-" + end + "/" + fileSize);
                ex.sendResponseHeaders(206, len);
                try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r");
                     OutputStream os = ex.getResponseBody()) {
                    raf.seek(start);
                    byte[] buf = new byte[32768];
                    long remaining = len;
                    while (remaining > 0) {
                        int read = raf.read(buf, 0, (int) Math.min(buf.length, remaining));
                        if (read == -1) break;
                        os.write(buf, 0, read);
                        remaining -= read;
                    }
                }
                return;
            }
        }

        ex.sendResponseHeaders(200, fileSize);
        try (InputStream is = Files.newInputStream(file);
             OutputStream os = ex.getResponseBody()) {
            is.transferTo(os);
        }
    }

    public static String guessMime(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html")) return "text/html; charset=utf-8";
        if (lower.endsWith(".css")) return "text/css; charset=utf-8";
        if (lower.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (lower.endsWith(".json")) return "application/json; charset=utf-8";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".mov")) return "video/quicktime";
        return "application/octet-stream";
    }

    // ---- Binary-Safe Multipart Form Parser ----

    public static final class MultipartData {
        public final Map<String, String> fields = new LinkedHashMap<>();
        public final List<UploadedFile> files = new ArrayList<>();
    }

    public static final class UploadedFile {
        public final String fieldName;
        public final String originalFilename;
        public final String contentType;
        public final byte[] bytes;

        public UploadedFile(String fieldName, String originalFilename, String contentType, byte[] bytes) {
            this.fieldName = fieldName;
            this.originalFilename = originalFilename;
            this.contentType = contentType;
            this.bytes = bytes;
        }
    }

    public static MultipartData parseMultipart(HttpExchange ex) throws IOException {
        String contentType = ex.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("multipart/form-data")) {
            throw new IllegalArgumentException("Expected multipart/form-data");
        }
        String boundary = extractBoundary(contentType);
        if (boundary == null || boundary.isEmpty()) {
            throw new IllegalArgumentException("Missing multipart boundary");
        }

        byte[] body = readAllBytesLimited(ex.getRequestBody(), MAX_UPLOAD_BYTES);
        byte[] boundaryBytes = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);

        MultipartData result = new MultipartData();
        int pos = indexOf(body, boundaryBytes, 0);
        if (pos < 0) return result;

        while (pos >= 0) {
            int afterBoundary = pos + boundaryBytes.length;
            if (afterBoundary + 1 < body.length && body[afterBoundary] == '-' && body[afterBoundary + 1] == '-') {
                break; // closing --boundary--
            }
            if (afterBoundary + 1 < body.length && body[afterBoundary] == '\r' && body[afterBoundary + 1] == '\n') {
                afterBoundary += 2;
            } else if (afterBoundary < body.length && body[afterBoundary] == '\n') {
                afterBoundary += 1;
            }

            int nextBoundary = indexOf(body, boundaryBytes, afterBoundary);
            if (nextBoundary < 0) break;

            int partEnd = nextBoundary;
            if (partEnd >= 2 && body[partEnd - 2] == '\r' && body[partEnd - 1] == '\n') {
                partEnd -= 2;
            } else if (partEnd >= 1 && body[partEnd - 1] == '\n') {
                partEnd -= 1;
            }

            int headerEnd = indexOf(body, new byte[] { '\r', '\n', '\r', '\n' }, afterBoundary);
            int headerLen = 4;
            if (headerEnd < 0 || headerEnd > partEnd) {
                headerEnd = indexOf(body, new byte[] { '\n', '\n' }, afterBoundary);
                headerLen = 2;
            }
            if (headerEnd >= 0 && headerEnd <= partEnd) {
                String headersStr = new String(body, afterBoundary, headerEnd - afterBoundary, StandardCharsets.UTF_8);
                int dataStart = headerEnd + headerLen;
                byte[] partData = Arrays.copyOfRange(body, dataStart, partEnd);

                String dispName = null;
                String filename = null;
                String partMime = "application/octet-stream";

                for (String line : headersStr.split("\r?\n")) {
                    String lower = line.toLowerCase(Locale.ROOT);
                    if (lower.startsWith("content-disposition:")) {
                        dispName = extractHeaderParam(line, "name");
                        filename = extractHeaderParam(line, "filename");
                    } else if (lower.startsWith("content-type:")) {
                        partMime = line.substring(line.indexOf(':') + 1).trim();
                    }
                }

                if (dispName != null) {
                    if (filename != null) {
                        if (!filename.isBlank() && partData.length > 0) {
                            String cleanName = Path.of(filename).getFileName().toString();
                            result.files.add(new UploadedFile(dispName, cleanName, partMime, partData));
                        }
                    } else {
                        result.fields.put(dispName, new String(partData, StandardCharsets.UTF_8));
                    }
                }
            }
            pos = nextBoundary;
        }
        return result;
    }

    private static String extractBoundary(String contentType) {
        for (String part : contentType.split(";")) {
            String trimmed = part.trim();
            if (trimmed.toLowerCase(Locale.ROOT).startsWith("boundary=")) {
                String b = trimmed.substring(9).trim();
                if (b.startsWith("\"") && b.endsWith("\"") && b.length() >= 2) {
                    b = b.substring(1, b.length() - 1);
                }
                return b;
            }
        }
        return null;
    }

    private static String extractHeaderParam(String headerLine, String param) {
        String target = param + "=\"";
        int idx = headerLine.indexOf(target);
        if (idx < 0) return null;
        int start = idx + target.length();
        int end = headerLine.indexOf('"', start);
        if (end < 0) return null;
        return headerLine.substring(start, end);
    }

    private static int indexOf(byte[] haystack, byte[] needle, int fromIndex) {
        outer:
        for (int i = fromIndex; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }
}
