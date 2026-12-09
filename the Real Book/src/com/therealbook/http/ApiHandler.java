package com.therealbook.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.therealbook.http.HttpUtils.MultipartData;
import com.therealbook.http.HttpUtils.UploadedFile;
import com.therealbook.json.Json;
import com.therealbook.model.Models.MediaAsset;
import com.therealbook.model.Models.User;
import com.therealbook.security.Security;
import com.therealbook.store.DataStore;
import com.therealbook.store.DataStore.PendingUpload;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Central REST API router for The Real Book educational social platform.
 */
public final class ApiHandler implements HttpHandler {
    private final DataStore store;

    public ApiHandler(DataStore store) {
        this.store = store;
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        String path = ex.getRequestURI().getPath();
        Map<String, String> query = HttpUtils.parseQuery(ex.getRequestURI().getRawQuery());

        try {
            if ("OPTIONS".equals(method)) {
                ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
                ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, OPTIONS");
                ex.sendResponseHeaders(204, -1);
                return;
            }

            User viewer = resolveUser(ex);

            if ("GET".equals(method) && "/api/health".equals(path)) {
                HttpUtils.sendJson(ex, 200, Map.of("ok", true, "platform", "The Real Book"));
                return;
            }

            // ---- Auth & Wallet ----
            if ("POST".equals(method) && "/api/auth/register".equals(path)) {
                handleRegister(ex);
                return;
            }
            if ("POST".equals(method) && "/api/auth/login".equals(path)) {
                handleLogin(ex);
                return;
            }
            if ("GET".equals(method) && "/api/auth/me".equals(path)) {
                if (viewer == null) {
                    HttpUtils.sendError(ex, 401, "Not authenticated.");
                    return;
                }
                HttpUtils.sendJson(ex, 200, Map.of("user", viewer.toPublicMap()));
                return;
            }
            if (("PUT".equals(method) || "POST".equals(method)) && "/api/auth/profile".equals(path)) {
                User u = requireAuth(viewer);
                handleUpdateProfile(ex, u);
                return;
            }
            if ("GET".equals(method) && path.startsWith("/api/avatars/")) {
                String rawName = path.substring("/api/avatars/".length());
                if (rawName.isBlank() || rawName.contains("/") || rawName.contains("\\") || rawName.contains("..")) {
                    HttpUtils.sendError(ex, 400, "Invalid avatar filename.");
                    return;
                }
                Path avatarFile = store.getUploadsDir().resolve("avatars").resolve(rawName).normalize();
                HttpUtils.sendFile(ex, avatarFile, HttpUtils.guessMime(rawName), false, null);
                return;
            }
            if ("POST".equals(method) && "/api/wallet/topup".equals(path)) {
                User u = requireAuth(viewer);
                Map<String, Object> body = HttpUtils.readJsonObject(ex);
                double amount = Json.dbl(body, "amount", 0.0);
                User updated = store.topUpWallet(u.id, amount);
                HttpUtils.sendJson(ex, 200, Map.of("user", updated.toPublicMap()));
                return;
            }
            if ("GET".equals(method) && "/api/teachers".equals(path)) {
                HttpUtils.sendJson(ex, 200, Map.of("teachers", store.getTopTeachers()));
                return;
            }

            // ---- Posts & Feed ----
            if ("GET".equals(method) && "/api/posts".equals(path)) {
                Long parentId = null;
                String pStr = query.get("parentPostId");
                if (pStr != null && !pStr.isBlank()) parentId = Long.parseLong(pStr);
                List<Map<String, Object>> posts = store.listPosts(
                        query.get("subject"), query.get("postType"), query.get("search"), parentId, viewer);
                HttpUtils.sendJson(ex, 200, Map.of("posts", posts));
                return;
            }
            if ("POST".equals(method) && "/api/posts".equals(path)) {
                User u = requireAuth(viewer);
                handleCreatePost(ex, u);
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/posts/\\d+/like$")) {
                User u = requireAuth(viewer);
                long postId = extractId(path, 3);
                HttpUtils.sendJson(ex, 200, store.toggleLike(postId, u.id));
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/posts/\\d+/comments$")) {
                User u = requireAuth(viewer);
                long postId = extractId(path, 3);
                Map<String, Object> body = HttpUtils.readJsonObject(ex);
                Map<String, Object> comment = store.addComment(postId, u.id, Json.str(body, "content", ""));
                HttpUtils.sendJson(ex, 201, Map.of("comment", comment));
                return;
            }

            // ---- Library & Media (Stream, View Revenue, Unlock, Download) ----
            if ("GET".equals(method) && "/api/library".equals(path)) {
                List<Map<String, Object>> items = store.listMediaLibrary(
                        query.get("kind"), query.get("subject"), query.get("search"), viewer);
                HttpUtils.sendJson(ex, 200, Map.of("items", items));
                return;
            }
            if ("GET".equals(method) && path.matches("^/api/media/\\d+/stream$")) {
                long mediaId = extractId(path, 3);
                MediaAsset m = store.getMedia(mediaId);
                if (m == null) {
                    HttpUtils.sendError(ex, 404, "Media not found.");
                    return;
                }
                if (!store.hasMediaAccess(m, viewer)) {
                    HttpUtils.sendError(ex, 403, "This premium lecture requires unlocking first.");
                    return;
                }
                Path file = store.getUploadsDir().resolve(m.storedFileName);
                HttpUtils.sendFile(ex, file, m.mimeType, false, m.originalName);
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/media/\\d+/view$")) {
                long mediaId = extractId(path, 3);
                HttpUtils.sendJson(ex, 200, store.recordVideoView(mediaId, viewer));
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/media/\\d+/unlock$")) {
                User u = requireAuth(viewer);
                long mediaId = extractId(path, 3);
                HttpUtils.sendJson(ex, 200, store.unlockPaidVideo(mediaId, u.id));
                return;
            }
            if ("GET".equals(method) && path.matches("^/api/media/\\d+/download$")) {
                long mediaId = extractId(path, 3);
                MediaAsset m = store.getMedia(mediaId);
                if (m == null) {
                    HttpUtils.sendError(ex, 404, "Media not found.");
                    return;
                }
                if (!store.hasMediaAccess(m, viewer)) {
                    HttpUtils.sendError(ex, 403, "Unlock this paid video before downloading.");
                    return;
                }
                store.recordDownload(mediaId);
                Path file = store.getUploadsDir().resolve(m.storedFileName);
                HttpUtils.sendFile(ex, file, m.mimeType, true, m.originalName);
                return;
            }

            // ---- Exams ----
            if ("GET".equals(method) && "/api/exams".equals(path)) {
                HttpUtils.sendJson(ex, 200, Map.of("exams", store.listExams(query.get("subject"), viewer)));
                return;
            }
            if ("POST".equals(method) && "/api/exams".equals(path)) {
                User u = requireAuth(viewer);
                handleCreateExam(ex, u);
                return;
            }
            if ("GET".equals(method) && "/api/exams/attempts/me".equals(path)) {
                User u = requireAuth(viewer);
                HttpUtils.sendJson(ex, 200, Map.of("attempts", store.getMyExamAttempts(u.id)));
                return;
            }
            if ("GET".equals(method) && path.matches("^/api/exams/\\d+$")) {
                long examId = extractId(path, 3);
                HttpUtils.sendJson(ex, 200, Map.of("exam", store.getExamForTaking(examId)));
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/exams/\\d+/submit$")) {
                User u = requireAuth(viewer);
                long examId = extractId(path, 3);
                Map<String, Object> body = HttpUtils.readJsonObject(ex);
                List<Integer> ans = new ArrayList<>();
                Object rawAns = body.get("answers");
                if (rawAns instanceof List<?> list) {
                    for (Object o : list) {
                        ans.add(o instanceof Number n ? n.intValue() : -1);
                    }
                }
                HttpUtils.sendJson(ex, 200, store.submitExamAttempt(examId, u.id, ans));
                return;
            }

            // ---- Teacher Studio ----
            if ("GET".equals(method) && "/api/teacher/dashboard".equals(path)) {
                User u = requireAuth(viewer);
                HttpUtils.sendJson(ex, 200, store.getTeacherDashboard(u.id));
                return;
            }
            if ("POST".equals(method) && "/api/teacher/withdraw".equals(path)) {
                User u = requireAuth(viewer);
                Map<String, Object> body = HttpUtils.readJsonObject(ex);
                double amount = Json.dbl(body, "amount", 0.0);
                String payoutMethod = Json.str(body, "method", "Bank Transfer");
                HttpUtils.sendJson(ex, 200, store.withdrawTeacherEarnings(u.id, amount, payoutMethod));
                return;
            }

            HttpUtils.sendError(ex, 404, "API route not found: " + method + " " + path);
        } catch (UnauthorizedException ue) {
            HttpUtils.sendError(ex, 401, ue.getMessage());
        } catch (IllegalArgumentException iae) {
            HttpUtils.sendError(ex, 400, iae.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            HttpUtils.sendError(ex, 500, "Server error: " + e.getMessage());
        }
    }

    private User resolveUser(HttpExchange ex) {
        String token = HttpUtils.extractBearerToken(ex);
        if (token == null || token.isBlank()) return null;
        Long userId = Security.verifyToken(token);
        if (userId == null) return null;
        return store.findUserById(userId);
    }

    private User requireAuth(User viewer) {
        if (viewer == null) {
            throw new UnauthorizedException("Please log in to continue.");
        }
        return viewer;
    }

    private void handleRegister(HttpExchange ex) throws IOException {
        String ct = ex.getRequestHeaders().getFirst("Content-Type");
        String name;
        String email;
        String password;
        String role;
        String bio;
        String subjects;
        String avatarUrl = "";

        if (ct != null && ct.toLowerCase(Locale.ROOT).contains("multipart/form-data")) {
            MultipartData mp = HttpUtils.parseMultipart(ex);
            name = mp.fields.getOrDefault("name", "");
            email = mp.fields.getOrDefault("email", "");
            password = mp.fields.getOrDefault("password", "");
            role = mp.fields.getOrDefault("role", "student");
            bio = mp.fields.getOrDefault("bio", "");
            subjects = mp.fields.getOrDefault("subjects", "General");
            for (UploadedFile uf : mp.files) {
                if ("avatar".equals(uf.fieldName)) {
                    avatarUrl = saveUploadedAvatar(uf);
                    break;
                }
            }
        } else {
            Map<String, Object> body = HttpUtils.readJsonObject(ex);
            name = Json.str(body, "name", "");
            email = Json.str(body, "email", "");
            password = Json.str(body, "password", "");
            role = Json.str(body, "role", "student");
            bio = Json.str(body, "bio", "");
            subjects = Json.str(body, "subjects", "General");
        }

        if (name.isBlank() || email.isBlank() || password.length() < 4) {
            throw new IllegalArgumentException("Name, valid email, and password (4+ chars) are required.");
        }
        User u = store.registerUser(name, email, password, role, bio, subjects, avatarUrl);
        String token = Security.createToken(u.id, u.role);
        HttpUtils.sendJson(ex, 201, Map.of("token", token, "user", u.toPublicMap()));
    }

    private void handleUpdateProfile(HttpExchange ex, User u) throws IOException {
        String ct = ex.getRequestHeaders().getFirst("Content-Type");
        String bio = null;
        String subjects = null;
        String avatarColor = null;
        String avatarUrl = null;

        if (ct != null && ct.toLowerCase(Locale.ROOT).contains("multipart/form-data")) {
            MultipartData mp = HttpUtils.parseMultipart(ex);
            if (mp.fields.containsKey("name")) {
                String requestedName = mp.fields.getOrDefault("name", "").trim();
                if (!requestedName.equals(u.name)) {
                    throw new IllegalArgumentException("Profile name cannot be changed.");
                }
            }
            if (mp.fields.containsKey("bio")) bio = mp.fields.get("bio");
            if (mp.fields.containsKey("subjects")) subjects = mp.fields.get("subjects");
            if (mp.fields.containsKey("avatarColor")) avatarColor = mp.fields.get("avatarColor");
            if ("true".equalsIgnoreCase(mp.fields.get("removeAvatar"))) {
                avatarUrl = "";
            }
            for (UploadedFile uf : mp.files) {
                if ("avatar".equals(uf.fieldName)) {
                    avatarUrl = saveUploadedAvatar(uf);
                    break;
                }
            }
        } else {
            Map<String, Object> body = HttpUtils.readJsonObject(ex);
            if (body.containsKey("name")) {
                String requestedName = Json.str(body, "name", "").trim();
                if (!requestedName.equals(u.name)) {
                    throw new IllegalArgumentException("Profile name cannot be changed.");
                }
            }
            bio = body.containsKey("bio") ? Json.str(body, "bio", "") : null;
            subjects = body.containsKey("subjects") ? Json.str(body, "subjects", "") : null;
            avatarColor = body.containsKey("avatarColor") ? Json.str(body, "avatarColor", "") : null;
            if (Json.bool(body, "removeAvatar", false)) {
                avatarUrl = "";
            }
        }

        User updated = store.updateProfile(u.id, bio, subjects, avatarColor, avatarUrl);
        HttpUtils.sendJson(ex, 200, Map.of("user", updated.toPublicMap()));
    }

    private String saveUploadedAvatar(UploadedFile uf) throws IOException {
        if (uf.bytes.length > 5 * 1024 * 1024) {
            throw new IllegalArgumentException("Profile picture must be 5 MB or smaller.");
        }
        String lower = uf.originalFilename.toLowerCase(Locale.ROOT);
        String ext = "";
        if (lower.endsWith(".png")) ext = ".png";
        else if (lower.endsWith(".jpg")) ext = ".jpg";
        else if (lower.endsWith(".jpeg")) ext = ".jpeg";
        else if (lower.endsWith(".webp")) ext = ".webp";
        else if (lower.endsWith(".gif")) ext = ".gif";
        else if (uf.contentType != null && uf.contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            ext = ".png";
        } else {
            throw new IllegalArgumentException("Profile picture must be an image (.png, .jpg, .jpeg, .webp, .gif).");
        }

        Path avatarsDir = store.getUploadsDir().resolve("avatars");
        Files.createDirectories(avatarsDir);
        String storedName = "avatar_" + UUID.randomUUID() + ext;
        Files.write(avatarsDir.resolve(storedName), uf.bytes);
        return "/api/avatars/" + storedName;
    }

    private void handleLogin(HttpExchange ex) throws IOException {
        Map<String, Object> body = HttpUtils.readJsonObject(ex);
        String email = Json.str(body, "email", "");
        String password = Json.str(body, "password", "");
        User u = store.authenticate(email, password);
        if (u == null) {
            HttpUtils.sendError(ex, 401, "Invalid email or password.");
            return;
        }
        String token = Security.createToken(u.id, u.role);
        HttpUtils.sendJson(ex, 200, Map.of("token", token, "user", u.toPublicMap()));
    }

    private void handleCreatePost(HttpExchange ex, User author) throws IOException {
        String ct = ex.getRequestHeaders().getFirst("Content-Type");
        String postType;
        String subject;
        String title;
        String content;
        Long parentPostId = null;
        List<PendingUpload> pending = new ArrayList<>();

        if (ct != null && ct.toLowerCase(Locale.ROOT).contains("multipart/form-data")) {
            MultipartData mp = HttpUtils.parseMultipart(ex);
            postType = mp.fields.getOrDefault("postType", "discussion");
            subject = mp.fields.getOrDefault("subject", "General");
            title = mp.fields.getOrDefault("title", "");
            content = mp.fields.getOrDefault("content", "");
            String pStr = mp.fields.get("parentPostId");
            if (pStr != null && !pStr.isBlank()) parentPostId = Long.parseLong(pStr.trim());
            double videoPrice = 0.0;
            String priceStr = mp.fields.get("videoPrice");
            if (priceStr != null && !priceStr.isBlank()) {
                videoPrice = Double.parseDouble(priceStr.trim());
            }
            String videoTitle = mp.fields.getOrDefault("videoTitle", title);

            for (UploadedFile uf : mp.files) {
                String lowerName = uf.originalFilename.toLowerCase(Locale.ROOT);
                String kind;
                String mime = uf.contentType;
                if ("video".equals(uf.fieldName) || lowerName.endsWith(".mp4") || lowerName.endsWith(".webm")
                        || lowerName.endsWith(".mov") || lowerName.endsWith(".mkv")
                        || (mime != null && mime.startsWith("video/"))) {
                    kind = "video";
                    if (mime == null || mime.equals("application/octet-stream")) {
                        mime = HttpUtils.guessMime(uf.originalFilename);
                    }
                } else if ("pdf".equals(uf.fieldName) || lowerName.endsWith(".pdf")
                        || "application/pdf".equals(mime)) {
                    kind = "pdf";
                    mime = "application/pdf";
                } else {
                    throw new IllegalArgumentException("Only educational Video (.mp4/.webm/.mov) or PDF (.pdf) files are allowed.");
                }

                String safeExt = lowerName.contains(".") ? lowerName.substring(lowerName.lastIndexOf('.')) : "";
                String storedName = UUID.randomUUID() + safeExt;
                Path target = store.getUploadsDir().resolve(storedName);
                Files.write(target, uf.bytes);

                double assetPrice = "video".equals(kind) ? videoPrice : 0.0;
                String assetTitle = "video".equals(kind) && !videoTitle.isBlank() ? videoTitle : uf.originalFilename;
                pending.add(new PendingUpload(kind, assetTitle, uf.originalFilename, storedName,
                        mime, uf.bytes.length, assetPrice));
            }
        } else {
            Map<String, Object> body = HttpUtils.readJsonObject(ex);
            postType = Json.str(body, "postType", "discussion");
            subject = Json.str(body, "subject", "General");
            title = Json.str(body, "title", "");
            content = Json.str(body, "content", "");
            Object pid = body.get("parentPostId");
            if (pid instanceof Number n) parentPostId = n.longValue();
        }

        if (content.isBlank() && pending.isEmpty()) {
            throw new IllegalArgumentException("Post content or a file attachment is required.");
        }
        if (content.isBlank()) {
            content = title.isBlank() ? "Shared educational resource." : title;
        }

        Map<String, Object> created = store.createPost(author.id, postType, subject, title, content, parentPostId, pending);
        HttpUtils.sendJson(ex, 201, Map.of("post", created));
    }

    @SuppressWarnings("unchecked")
    private void handleCreateExam(HttpExchange ex, User author) throws IOException {
        Map<String, Object> body = HttpUtils.readJsonObject(ex);
        String title = Json.str(body, "title", "");
        String subject = Json.str(body, "subject", "General");
        String description = Json.str(body, "description", "");
        int duration = Json.integer(body, "durationMinutes", 15);
        int passing = Json.integer(body, "passingPercent", 60);
        Object qObj = body.get("questions");
        List<Map<String, Object>> qs = new ArrayList<>();
        if (qObj instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) qs.add((Map<String, Object>) m);
            }
        }
        Map<String, Object> exam = store.createExam(author.id, title, subject, description, duration, passing, qs);
        HttpUtils.sendJson(ex, 201, Map.of("exam", exam));
    }

    private static long extractId(String path, int segmentIndex) {
        String[] parts = path.split("/");
        return Long.parseLong(parts[segmentIndex]);
    }

    private static final class UnauthorizedException extends RuntimeException {
        UnauthorizedException(String msg) {
            super(msg);
        }
    }
}
