package com.therealbook.model;

import com.therealbook.json.Json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Domain models for The Real Book educational social platform.
 */
public final class Models {
    private Models() {}

    public static final class User {
        public long id;
        public String name;
        public String email;
        public String passwordHash;
        public String role; // "student" | "teacher"
        public String bio;
        public String subjects;
        public String avatarColor;
        public String avatarUrl = "";
        public double walletBalance;
        public double earningsBalance;
        public double totalEarned;
        public double totalWithdrawn;
        public String createdAt;

        public Map<String, Object> toPublicMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("name", name);
            m.put("email", email);
            m.put("role", role);
            m.put("bio", bio);
            m.put("subjects", subjects);
            m.put("avatarColor", avatarColor);
            m.put("avatarUrl", avatarUrl == null ? "" : avatarUrl);
            m.put("walletBalance", round2(walletBalance));
            m.put("earningsBalance", round2(earningsBalance));
            m.put("totalEarned", round2(totalEarned));
            m.put("totalWithdrawn", round2(totalWithdrawn));
            m.put("createdAt", createdAt);
            return m;
        }

        public Map<String, Object> toStorageMap() {
            Map<String, Object> m = toPublicMap();
            m.put("passwordHash", passwordHash);
            return m;
        }

        public static User fromMap(Map<String, Object> m) {
            User u = new User();
            u.id = Json.lng(m, "id", 0);
            u.name = Json.str(m, "name", "");
            u.email = Json.str(m, "email", "");
            u.passwordHash = Json.str(m, "passwordHash", "");
            u.role = Json.str(m, "role", "student");
            u.bio = Json.str(m, "bio", "");
            u.subjects = Json.str(m, "subjects", "General");
            u.avatarColor = Json.str(m, "avatarColor", "#1877f2");
            u.avatarUrl = Json.str(m, "avatarUrl", "");
            u.walletBalance = Json.dbl(m, "walletBalance", 50.0);
            u.earningsBalance = Json.dbl(m, "earningsBalance", 0.0);
            u.totalEarned = Json.dbl(m, "totalEarned", 0.0);
            u.totalWithdrawn = Json.dbl(m, "totalWithdrawn", 0.0);
            u.createdAt = Json.str(m, "createdAt", "");
            return u;
        }
    }

    public static final class Post {
        public long id;
        public long userId;
        public String postType; // "discussion", "question", "lecture_video", "solving_video", "study_material"
        public String subject;
        public String title;
        public String content;
        public Long parentPostId; // if solving_video answers a question post
        public String createdAt;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("userId", userId);
            m.put("postType", postType);
            m.put("subject", subject);
            m.put("title", title);
            m.put("content", content);
            m.put("parentPostId", parentPostId);
            m.put("createdAt", createdAt);
            return m;
        }

        public static Post fromMap(Map<String, Object> m) {
            Post p = new Post();
            p.id = Json.lng(m, "id", 0);
            p.userId = Json.lng(m, "userId", 0);
            p.postType = Json.str(m, "postType", "discussion");
            p.subject = Json.str(m, "subject", "General");
            p.title = Json.str(m, "title", "");
            p.content = Json.str(m, "content", "");
            Object pid = m.get("parentPostId");
            p.parentPostId = (pid instanceof Number n) ? n.longValue() : null;
            p.createdAt = Json.str(m, "createdAt", "");
            return p;
        }
    }

    public static final class MediaAsset {
        public long id;
        public long postId;
        public long uploaderId;
        public String kind; // "video" | "pdf"
        public String title;
        public String originalName;
        public String storedFileName;
        public String mimeType;
        public long sizeBytes;
        public double price; // > 0 for paid teacher videos
        public long viewsCount;
        public long downloadsCount;
        public double earningsTotal;
        public String createdAt;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("postId", postId);
            m.put("uploaderId", uploaderId);
            m.put("kind", kind);
            m.put("title", title);
            m.put("originalName", originalName);
            m.put("storedFileName", storedFileName);
            m.put("mimeType", mimeType);
            m.put("sizeBytes", sizeBytes);
            m.put("price", round2(price));
            m.put("viewsCount", viewsCount);
            m.put("downloadsCount", downloadsCount);
            m.put("earningsTotal", round2(earningsTotal));
            m.put("createdAt", createdAt);
            return m;
        }

        public static MediaAsset fromMap(Map<String, Object> m) {
            MediaAsset a = new MediaAsset();
            a.id = Json.lng(m, "id", 0);
            a.postId = Json.lng(m, "postId", 0);
            a.uploaderId = Json.lng(m, "uploaderId", 0);
            a.kind = Json.str(m, "kind", "pdf");
            a.title = Json.str(m, "title", "");
            a.originalName = Json.str(m, "originalName", "");
            a.storedFileName = Json.str(m, "storedFileName", "");
            a.mimeType = Json.str(m, "mimeType", "application/octet-stream");
            a.sizeBytes = Json.lng(m, "sizeBytes", 0);
            a.price = Json.dbl(m, "price", 0.0);
            a.viewsCount = Json.lng(m, "viewsCount", 0);
            a.downloadsCount = Json.lng(m, "downloadsCount", 0);
            a.earningsTotal = Json.dbl(m, "earningsTotal", 0.0);
            a.createdAt = Json.str(m, "createdAt", "");
            return a;
        }
    }

    public static final class Comment {
        public long id;
        public long postId;
        public long userId;
        public String content;
        public String createdAt;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("postId", postId);
            m.put("userId", userId);
            m.put("content", content);
            m.put("createdAt", createdAt);
            return m;
        }

        public static Comment fromMap(Map<String, Object> m) {
            Comment c = new Comment();
            c.id = Json.lng(m, "id", 0);
            c.postId = Json.lng(m, "postId", 0);
            c.userId = Json.lng(m, "userId", 0);
            c.content = Json.str(m, "content", "");
            c.createdAt = Json.str(m, "createdAt", "");
            return c;
        }
    }

    public static final class PostLike {
        public long postId;
        public long userId;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("postId", postId);
            m.put("userId", userId);
            return m;
        }

        public static PostLike fromMap(Map<String, Object> m) {
            PostLike l = new PostLike();
            l.postId = Json.lng(m, "postId", 0);
            l.userId = Json.lng(m, "userId", 0);
            return l;
        }
    }

    public static final class VideoUnlock {
        public long mediaId;
        public long studentId;
        public double amountPaid;
        public String createdAt;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("mediaId", mediaId);
            m.put("studentId", studentId);
            m.put("amountPaid", round2(amountPaid));
            m.put("createdAt", createdAt);
            return m;
        }

        public static VideoUnlock fromMap(Map<String, Object> m) {
            VideoUnlock u = new VideoUnlock();
            u.mediaId = Json.lng(m, "mediaId", 0);
            u.studentId = Json.lng(m, "studentId", 0);
            u.amountPaid = Json.dbl(m, "amountPaid", 0.0);
            u.createdAt = Json.str(m, "createdAt", "");
            return u;
        }
    }

    public static final class EarningsTx {
        public long id;
        public long teacherId;
        public Long mediaId;
        public String txType; // "view_revenue" | "video_sale" | "payout_withdrawal"
        public double amount;
        public String description;
        public String createdAt;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("teacherId", teacherId);
            m.put("mediaId", mediaId);
            m.put("txType", txType);
            m.put("amount", round2(amount));
            m.put("description", description);
            m.put("createdAt", createdAt);
            return m;
        }

        public static EarningsTx fromMap(Map<String, Object> m) {
            EarningsTx t = new EarningsTx();
            t.id = Json.lng(m, "id", 0);
            t.teacherId = Json.lng(m, "teacherId", 0);
            Object mid = m.get("mediaId");
            t.mediaId = (mid instanceof Number n) ? n.longValue() : null;
            t.txType = Json.str(m, "txType", "view_revenue");
            t.amount = Json.dbl(m, "amount", 0.0);
            t.description = Json.str(m, "description", "");
            t.createdAt = Json.str(m, "createdAt", "");
            return t;
        }
    }

    public static final class ExamQuestion {
        public long id;
        public String questionText;
        public List<String> options = new ArrayList<>();
        public int correctIndex;
        public String explanation;

        public Map<String, Object> toMap(boolean includeAnswer) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("questionText", questionText);
            m.put("options", options);
            if (includeAnswer) {
                m.put("correctIndex", correctIndex);
                m.put("explanation", explanation);
            }
            return m;
        }

        @SuppressWarnings("unchecked")
        public static ExamQuestion fromMap(Map<String, Object> m) {
            ExamQuestion q = new ExamQuestion();
            q.id = Json.lng(m, "id", 0);
            q.questionText = Json.str(m, "questionText", "");
            Object opts = m.get("options");
            if (opts instanceof List<?> list) {
                for (Object o : list) q.options.add(String.valueOf(o));
            }
            q.correctIndex = Json.integer(m, "correctIndex", 0);
            q.explanation = Json.str(m, "explanation", "");
            return q;
        }
    }

    public static final class Exam {
        public long id;
        public long creatorId;
        public String title;
        public String subject;
        public String description;
        public int durationMinutes;
        public int passingPercent;
        public List<ExamQuestion> questions = new ArrayList<>();
        public String createdAt;

        public Map<String, Object> toMap(boolean includeAnswers) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("creatorId", creatorId);
            m.put("title", title);
            m.put("subject", subject);
            m.put("description", description);
            m.put("durationMinutes", durationMinutes);
            m.put("passingPercent", passingPercent);
            m.put("questionCount", questions.size());
            List<Map<String, Object>> qList = new ArrayList<>();
            for (ExamQuestion q : questions) {
                qList.add(q.toMap(includeAnswers));
            }
            m.put("questions", qList);
            m.put("createdAt", createdAt);
            return m;
        }

        @SuppressWarnings("unchecked")
        public static Exam fromMap(Map<String, Object> m) {
            Exam e = new Exam();
            e.id = Json.lng(m, "id", 0);
            e.creatorId = Json.lng(m, "creatorId", 0);
            e.title = Json.str(m, "title", "");
            e.subject = Json.str(m, "subject", "General");
            e.description = Json.str(m, "description", "");
            e.durationMinutes = Json.integer(m, "durationMinutes", 15);
            e.passingPercent = Json.integer(m, "passingPercent", 60);
            Object qs = m.get("questions");
            if (qs instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> qm) {
                        e.questions.add(ExamQuestion.fromMap((Map<String, Object>) qm));
                    }
                }
            }
            e.createdAt = Json.str(m, "createdAt", "");
            return e;
        }
    }

    public static final class ExamAttempt {
        public long id;
        public long examId;
        public long studentId;
        public List<Integer> answers = new ArrayList<>();
        public int score;
        public int totalQuestions;
        public double percent;
        public boolean passed;
        public String createdAt;

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("examId", examId);
            m.put("studentId", studentId);
            m.put("answers", answers);
            m.put("score", score);
            m.put("totalQuestions", totalQuestions);
            m.put("percent", round2(percent));
            m.put("passed", passed);
            m.put("createdAt", createdAt);
            return m;
        }

        public static ExamAttempt fromMap(Map<String, Object> m) {
            ExamAttempt a = new ExamAttempt();
            a.id = Json.lng(m, "id", 0);
            a.examId = Json.lng(m, "examId", 0);
            a.studentId = Json.lng(m, "studentId", 0);
            Object ans = m.get("answers");
            if (ans instanceof List<?> list) {
                for (Object item : list) {
                    a.answers.add(item instanceof Number n ? n.intValue() : -1);
                }
            }
            a.score = Json.integer(m, "score", 0);
            a.totalQuestions = Json.integer(m, "totalQuestions", 0);
            a.percent = Json.dbl(m, "percent", 0.0);
            a.passed = Json.bool(m, "passed", false);
            a.createdAt = Json.str(m, "createdAt", "");
            return a;
        }
    }

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
