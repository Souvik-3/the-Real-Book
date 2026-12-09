package com.therealbook;

import com.therealbook.json.Json;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * End-to-end HTTP integration tests for The Real Book Java platform.
 */
public final class PlatformTest {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        Path tempBase = Files.createTempDirectory("therealbook-test-");
        Main app = new Main(tempBase, 0);
        app.start();
        String baseUrl = "http://localhost:" + app.getPort();
        System.out.println("Running PlatformTest against " + baseUrl);

        try {
            // 1. Health check & seeded data
            HttpResponse<String> health = get(baseUrl + "/api/health", null);
            assertEq(200, health.statusCode(), "Health endpoint should return 200");

            HttpResponse<String> seededPosts = get(baseUrl + "/api/posts", null);
            assertEq(200, seededPosts.statusCode(), "Seeded posts should load");
            List<?> initialPosts = (List<?>) Json.parseObject(seededPosts.body()).get("posts");
            assertTrue(initialPosts.size() >= 5, "Should have seeded educational posts");

            // 2. Teacher creates a new account
            Map<String, Object> teacherReg = postJson(baseUrl + "/api/auth/register", null, Map.of(
                    "name", "Prof. Newton",
                    "email", "newton@therealbook.edu",
                    "password", "pass1234",
                    "role", "teacher",
                    "subjects", "Physics, Calculus",
                    "bio", "Classical mechanics lecturer"
            ), 201);
            String teacherToken = (String) teacherReg.get("token");
            assertTrue(teacherToken != null && !teacherToken.isBlank(), "Teacher token returned");

            // 3. Student creates a new account
            Map<String, Object> studentReg = postJson(baseUrl + "/api/auth/register", null, Map.of(
                    "name", "Sara Student",
                    "email", "sara@student.edu",
                    "password", "pass1234",
                    "role", "student",
                    "subjects", "Physics, Calculus"
            ), 201);
            String studentToken = (String) studentReg.get("token");
            assertTrue(studentToken != null && !studentToken.isBlank(), "Student token returned");

            // 4. Teacher uploads a Paid Lecture Video + PDF via multipart/form-data
            byte[] fakeVideoBytes = new byte[] { 0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 1, 2, 3, 4, 5, 6, 7, 8 };
            byte[] fakePdfBytes = "%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF".getBytes(StandardCharsets.US_ASCII);
            Map<String, String> tFields = new LinkedHashMap<>();
            tFields.put("postType", "lecture_video");
            tFields.put("subject", "Physics");
            tFields.put("title", "Orbital Mechanics Paid Masterclass");
            tFields.put("content", "Full derivation of Kepler's laws with downloadable lecture notes.");
            tFields.put("videoTitle", "Kepler Laws HD");
            tFields.put("videoPrice", "20.00");

            Map<String, Object> teacherPostRes = postMultipart(baseUrl + "/api/posts", teacherToken, tFields,
                    List.of(
                            new FilePart("video", "kepler_lecture.webm", "video/webm", fakeVideoBytes),
                            new FilePart("pdf", "kepler_notes.pdf", "application/pdf", fakePdfBytes)
                    ), 201);
            @SuppressWarnings("unchecked")
            Map<String, Object> teacherPost = (Map<String, Object>) teacherPostRes.get("post");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> mediaList = (List<Map<String, Object>>) teacherPost.get("media");
            assertEq(2, mediaList.size(), "Teacher post should have video and PDF attached");
            long paidVideoId = ((Number) mediaList.get(0).get("id")).longValue();
            long pdfId = ((Number) mediaList.get(1).get("id")).longValue();

            // 5. Student cannot stream or download paid video before unlocking (403)
            HttpResponse<byte[]> lockedStream = getBytes(baseUrl + "/api/media/" + paidVideoId + "/stream", studentToken);
            assertEq(403, lockedStream.statusCode(), "Locked paid video must return 403 before unlock");
            HttpResponse<byte[]> lockedDl = getBytes(baseUrl + "/api/media/" + paidVideoId + "/download", studentToken);
            assertEq(403, lockedDl.statusCode(), "Locked paid video download must return 403 before unlock");

            // 6. Student unlocks paid video -> wallet drops $20, Teacher earns 85% = $17.00
            Map<String, Object> unlockRes = postJson(baseUrl + "/api/media/" + paidVideoId + "/unlock",
                    studentToken, Map.of(), 200);
            assertEq(true, unlockRes.get("unlocked"), "Unlock succeeds");
            assertEq(17.0, ((Number) unlockRes.get("teacherEarned")).doubleValue(), "Teacher gets 85% of $20 = $17");
            assertEq(80.0, ((Number) unlockRes.get("walletBalance")).doubleValue(), "Student wallet drops from $100 to $80");

            // 7. Student streams unlocked video with HTTP Range 206 & records view (+$0.10 for teacher)
            HttpRequest rangeReq = HttpRequest.newBuilder(URI.create(baseUrl + "/api/media/" + paidVideoId + "/stream"))
                    .header("Authorization", "Bearer " + studentToken)
                    .header("Range", "bytes=0-3")
                    .GET().build();
            HttpResponse<byte[]> rangeRes = HTTP.send(rangeReq, HttpResponse.BodyHandlers.ofByteArray());
            assertEq(206, rangeRes.statusCode(), "Unlocked video supports HTTP 206 Range streaming");
            assertEq(4, rangeRes.body().length, "Range bytes=0-3 returns 4 bytes");

            Map<String, Object> viewRes = postJson(baseUrl + "/api/media/" + paidVideoId + "/view",
                    studentToken, Map.of(), 200);
            assertEq(0.10, ((Number) viewRes.get("revenueGenerated")).doubleValue(), "Teacher earns $0.10 per student view");

            // 8. Student downloads video & PDF
            HttpResponse<byte[]> vidDl = getBytes(baseUrl + "/api/media/" + paidVideoId + "/download", studentToken);
            assertEq(200, vidDl.statusCode(), "Unlocked video downloads with 200");
            assertTrue(vidDl.headers().firstValue("Content-Disposition").orElse("").contains("attachment"),
                    "Video download has Content-Disposition attachment");

            HttpResponse<byte[]> pdfDl = getBytes(baseUrl + "/api/media/" + pdfId + "/download", studentToken);
            assertEq(200, pdfDl.statusCode(), "PDF downloads with 200");
            assertTrue(new String(pdfDl.body(), StandardCharsets.US_ASCII).startsWith("%PDF-1.4"), "Downloaded PDF is valid");

            // 9. Student asks a Question post, likes it, comments, and uploads a Solving Video reply
            long teacherPostId = ((Number) teacherPost.get("id")).longValue();
            Map<String, Object> likeRes = postJson(baseUrl + "/api/posts/" + teacherPostId + "/like", studentToken, Map.of(), 200);
            assertEq(true, likeRes.get("liked"), "Student liked post");
            postJson(baseUrl + "/api/posts/" + teacherPostId + "/comments", studentToken,
                    Map.of("content", "Crystal clear derivation, thanks Professor!"), 201);

            Map<String, Object> qPostRes = postJson(baseUrl + "/api/posts", studentToken, Map.of(
                    "postType", "question",
                    "subject", "Physics",
                    "title", "How to calculate escape velocity?",
                    "content", "Need help deriving v_esc = sqrt(2GM/R)."
            ), 201);
            @SuppressWarnings("unchecked")
            long qPostId = ((Number) ((Map<String, Object>) qPostRes.get("post")).get("id")).longValue();

            Map<String, String> solveFields = new LinkedHashMap<>();
            solveFields.put("postType", "solving_video");
            solveFields.put("subject", "Physics");
            solveFields.put("title", "Solution: Escape Velocity Derivation");
            solveFields.put("content", "Equate kinetic energy 1/2 mv^2 to gravitational potential GMm/R.");
            solveFields.put("parentPostId", String.valueOf(qPostId));

            Map<String, Object> solveRes = postMultipart(baseUrl + "/api/posts", studentToken, solveFields,
                    List.of(new FilePart("video", "escape_vel_solve.webm", "video/webm", fakeVideoBytes)), 201);
            @SuppressWarnings("unchecked")
            Map<String, Object> solvePost = (Map<String, Object>) solveRes.get("post");
            assertEq(qPostId, ((Number) solvePost.get("parentPostId")).longValue(), "Solving video links to question post");

            // 10. Teacher creates Exam -> Student gives Exam -> auto-graded
            Map<String, Object> examRes = postJson(baseUrl + "/api/exams", teacherToken, Map.of(
                    "title", "Gravitation Quick Quiz",
                    "subject", "Physics",
                    "description", "2 questions on orbital mechanics",
                    "durationMinutes", 10,
                    "passingPercent", 50,
                    "questions", List.of(
                            Map.of(
                                    "questionText", "Kepler's 1st law states orbits are:",
                                    "options", List.of("Circular", "Elliptical", "Parabolic", "Linear"),
                                    "correctIndex", 1,
                                    "explanation", "Planetary orbits are ellipses with the Sun at one focus."
                            ),
                            Map.of(
                                    "questionText", "Escape velocity depends on planet mass M as:",
                                    "options", List.of("sqrt(M)", "M^2", "1/M", "Independent of M"),
                                    "correctIndex", 0,
                                    "explanation", "v_esc = sqrt(2GM/R)."
                            )
                    )
            ), 201);
            @SuppressWarnings("unchecked")
            long examId = ((Number) ((Map<String, Object>) examRes.get("exam")).get("id")).longValue();

            Map<String, Object> gradeRes = postJson(baseUrl + "/api/exams/" + examId + "/submit",
                    studentToken, Map.of("answers", List.of(1, 0)), 200);
            assertEq(2, ((Number) gradeRes.get("score")).intValue(), "Student scored 2/2");
            assertEq(100.0, ((Number) gradeRes.get("percent")).doubleValue(), "Student got 100%");
            assertEq(true, gradeRes.get("passed"), "Student passed exam");

            // 11. Teacher Studio Dashboard & Payout Withdrawal
            Map<String, Object> dash = Json.parseObject(get(baseUrl + "/api/teacher/dashboard", teacherToken).body());
            assertEq(17.10, ((Number) dash.get("earningsBalance")).doubleValue(), "Teacher earned $17.00 sale + $0.10 view = $17.10");

            Map<String, Object> wdRes = postJson(baseUrl + "/api/teacher/withdraw", teacherToken,
                    Map.of("amount", 10.00, "method", "Bank Transfer"), 200);
            assertEq(7.10, ((Number) wdRes.get("earningsBalance")).doubleValue(), "Remaining teacher balance is $7.10");
            assertEq(10.00, ((Number) wdRes.get("totalWithdrawn")).doubleValue(), "Total withdrawn is $10.00");

            // 12. Profile editing (bio, subjects, avatarColor allowed; changing name rejected)
            Map<String, Object> profOk = putJson(baseUrl + "/api/auth/profile", studentToken, Map.of(
                    "bio", "Updated Physics & CS learner",
                    "subjects", "Physics, Computer Science",
                    "avatarColor", "#0f766e"
            ), 200);
            @SuppressWarnings("unchecked")
            Map<String, Object> updatedUser = (Map<String, Object>) profOk.get("user");
            assertEq("Sara Student", updatedUser.get("name"), "Name remains immutable");
            assertEq("Updated Physics & CS learner", updatedUser.get("bio"), "Bio updated");
            assertEq("Physics, Computer Science", updatedUser.get("subjects"), "Subjects updated");
            assertEq("#0f766e", updatedUser.get("avatarColor"), "Avatar color updated");

            putJson(baseUrl + "/api/auth/profile", studentToken, Map.of(
                    "name", "Hacked Name",
                    "bio", "Should fail"
            ), 400);

            // 13. Profile picture upload during account creation & profile editing
            byte[] pngBytes = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4 };
            byte[] jpgBytes = new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 5, 6, 7, 8 };
            Map<String, String> regFields = new LinkedHashMap<>();
            regFields.put("name", "Maya Avatar");
            regFields.put("email", "maya@student.edu");
            regFields.put("password", "pass1234");
            regFields.put("role", "student");
            regFields.put("subjects", "Biology");
            Map<String, Object> avatarReg = sendMultipart("POST", baseUrl + "/api/auth/register", null, regFields,
                    List.of(new FilePart("avatar", "maya.png", "image/png", pngBytes)), 201);
            String mayaToken = (String) avatarReg.get("token");
            @SuppressWarnings("unchecked")
            Map<String, Object> mayaUser = (Map<String, Object>) avatarReg.get("user");
            String regAvatarUrl = (String) mayaUser.get("avatarUrl");
            assertTrue(regAvatarUrl != null && regAvatarUrl.startsWith("/api/avatars/"), "Registration avatarUrl set");

            HttpResponse<byte[]> avGet1 = getBytes(baseUrl + regAvatarUrl, null);
            assertEq(200, avGet1.statusCode(), "Uploaded registration avatar is served");
            assertTrue(Arrays.equals(pngBytes, avGet1.body()), "Served registration avatar bytes match");

            Map<String, String> editFields = new LinkedHashMap<>();
            editFields.put("bio", "With updated photo");
            editFields.put("subjects", "Biology, Chemistry");
            Map<String, Object> avatarEdit = sendMultipart("PUT", baseUrl + "/api/auth/profile", mayaToken, editFields,
                    List.of(new FilePart("avatar", "maya_new.jpg", "image/jpeg", jpgBytes)), 200);
            @SuppressWarnings("unchecked")
            Map<String, Object> mayaEdited = (Map<String, Object>) avatarEdit.get("user");
            String newAvatarUrl = (String) mayaEdited.get("avatarUrl");
            assertTrue(newAvatarUrl != null && !newAvatarUrl.equals(regAvatarUrl) && newAvatarUrl.endsWith(".jpg"),
                    "Edited profile avatarUrl updated to new jpg");

            HttpResponse<byte[]> avGet2 = getBytes(baseUrl + newAvatarUrl, null);
            assertEq(200, avGet2.statusCode(), "Updated avatar image is served");
            assertTrue(Arrays.equals(jpgBytes, avGet2.body()), "Served updated avatar bytes match");

            // Invalid non-image file must be rejected
            sendMultipart("PUT", baseUrl + "/api/auth/profile", mayaToken, Map.of("bio", "Bad upload"),
                    List.of(new FilePart("avatar", "script.txt", "text/plain", "notanimage".getBytes(StandardCharsets.UTF_8))), 400);

            System.out.println("ALL " + passed + " ASSERTIONS PASSED!");
        } finally {
            app.stop();
            deleteRecursive(tempBase);
        }
    }

    private record FilePart(String field, String filename, String mime, byte[] bytes) {}

    private static HttpResponse<String> get(String url, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).GET();
        if (token != null) b.header("Authorization", "Bearer " + token);
        return HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<byte[]> getBytes(String url, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).GET();
        if (token != null) b.header("Authorization", "Bearer " + token);
        return HTTP.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static Map<String, Object> postJson(String url, String token, Map<String, Object> body, int expectedStatus)
            throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.stringify(body)));
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpResponse<String> res = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
        assertEq(expectedStatus, res.statusCode(), "POST " + url + " body=" + res.body());
        return Json.parseObject(res.body());
    }

    private static Map<String, Object> putJson(String url, String token, Map<String, Object> body, int expectedStatus)
            throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(Json.stringify(body)));
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpResponse<String> res = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
        assertEq(expectedStatus, res.statusCode(), "PUT " + url + " body=" + res.body());
        return Json.parseObject(res.body());
    }

    private static Map<String, Object> postMultipart(String url, String token, Map<String, String> fields,
                                                     List<FilePart> files, int expectedStatus) throws Exception {
        return sendMultipart("POST", url, token, fields, files, expectedStatus);
    }

    private static Map<String, Object> sendMultipart(String method, String url, String token, Map<String, String> fields,
                                                     List<FilePart> files, int expectedStatus) throws Exception {
        String boundary = "----TRBTestBoundary" + System.nanoTime();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Map.Entry<String, String> e : fields.entrySet()) {
            out.writeBytes(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.writeBytes(("Content-Disposition: form-data; name=\"" + e.getKey() + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.writeBytes(e.getValue().getBytes(StandardCharsets.UTF_8));
            out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        for (FilePart f : files) {
            out.writeBytes(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.writeBytes(("Content-Disposition: form-data; name=\"" + f.field + "\"; filename=\"" + f.filename + "\"\r\n").getBytes(StandardCharsets.UTF_8));
            out.writeBytes(("Content-Type: " + f.mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.writeBytes(f.bytes);
            out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .method(method, HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()));
        if (token != null) reqBuilder.header("Authorization", "Bearer " + token);
        HttpResponse<String> res = HTTP.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
        assertEq(expectedStatus, res.statusCode(), "Multipart " + method + " " + url + " body=" + res.body());
        return Json.parseObject(res.body());
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
        passed++;
    }

    private static void assertEq(Object expected, Object actual, String msg) {
        if (expected instanceof Number en && actual instanceof Number an) {
            if (Math.abs(en.doubleValue() - an.doubleValue()) > 0.001) {
                throw new AssertionError("FAILED: " + msg + " | expected=" + expected + " actual=" + actual);
            }
            passed++;
            return;
        }
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("FAILED: " + msg + " | expected=" + expected + " actual=" + actual);
        }
        passed++;
    }

    private static void deleteRecursive(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (IOException ignored) {}
            });
        }
    }
}
