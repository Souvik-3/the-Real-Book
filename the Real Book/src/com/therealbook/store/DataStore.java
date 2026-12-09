package com.therealbook.store;

import com.therealbook.json.Json;
import com.therealbook.model.Models;
import com.therealbook.model.Models.*;
import com.therealbook.security.Security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Thread-safe persistent repository for The Real Book educational platform.
 */
public final class DataStore {
    public static final double PER_VIEW_TEACHER_REVENUE = 0.10;
    public static final double TEACHER_SALE_SHARE = 0.85;

    private static final DateTimeFormatter ISO_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final Path dataDir;
    private final Path storeFile;
    private final Path uploadsDir;

    private long nextUserId = 1;
    private long nextPostId = 1;
    private long nextMediaId = 1;
    private long nextCommentId = 1;
    private long nextTxId = 1;
    private long nextExamId = 1;
    private long nextQuestionId = 1;
    private long nextAttemptId = 1;

    private final Map<Long, User> users = new LinkedHashMap<>();
    private final Map<Long, Post> posts = new LinkedHashMap<>();
    private final Map<Long, MediaAsset> mediaAssets = new LinkedHashMap<>();
    private final List<Comment> comments = new ArrayList<>();
    private final List<PostLike> likes = new ArrayList<>();
    private final List<VideoUnlock> unlocks = new ArrayList<>();
    private final List<EarningsTx> transactions = new ArrayList<>();
    private final Map<Long, Exam> exams = new LinkedHashMap<>();
    private final List<ExamAttempt> attempts = new ArrayList<>();

    public DataStore(Path baseDir) throws IOException {
        this.dataDir = baseDir.resolve("data");
        this.storeFile = this.dataDir.resolve("store.json");
        this.uploadsDir = baseDir.resolve("uploads");
        Files.createDirectories(this.dataDir);
        Files.createDirectories(this.uploadsDir);
        loadOrSeed();
    }

    public Path getUploadsDir() {
        return uploadsDir;
    }

    public static String nowIso() {
        return ISO_FMT.format(Instant.now());
    }

    private synchronized void loadOrSeed() throws IOException {
        if (Files.exists(storeFile)) {
            String raw = Files.readString(storeFile, StandardCharsets.UTF_8);
            Map<String, Object> root = Json.parseObject(raw);
            readFromMap(root);
            ensureSampleMediaFiles();
        } else {
            seedInitialData();
            save();
        }
    }

    @SuppressWarnings("unchecked")
    private void readFromMap(Map<String, Object> root) {
        nextUserId = Json.lng(root, "nextUserId", 1);
        nextPostId = Json.lng(root, "nextPostId", 1);
        nextMediaId = Json.lng(root, "nextMediaId", 1);
        nextCommentId = Json.lng(root, "nextCommentId", 1);
        nextTxId = Json.lng(root, "nextTxId", 1);
        nextExamId = Json.lng(root, "nextExamId", 1);
        nextQuestionId = Json.lng(root, "nextQuestionId", 1);
        nextAttemptId = Json.lng(root, "nextAttemptId", 1);

        users.clear();
        for (Object o : listOrEmpty(root.get("users"))) {
            User u = User.fromMap((Map<String, Object>) o);
            users.put(u.id, u);
        }
        posts.clear();
        for (Object o : listOrEmpty(root.get("posts"))) {
            Post p = Post.fromMap((Map<String, Object>) o);
            posts.put(p.id, p);
        }
        mediaAssets.clear();
        for (Object o : listOrEmpty(root.get("mediaAssets"))) {
            MediaAsset a = MediaAsset.fromMap((Map<String, Object>) o);
            mediaAssets.put(a.id, a);
        }
        comments.clear();
        for (Object o : listOrEmpty(root.get("comments"))) {
            comments.add(Comment.fromMap((Map<String, Object>) o));
        }
        likes.clear();
        for (Object o : listOrEmpty(root.get("likes"))) {
            likes.add(PostLike.fromMap((Map<String, Object>) o));
        }
        unlocks.clear();
        for (Object o : listOrEmpty(root.get("unlocks"))) {
            unlocks.add(VideoUnlock.fromMap((Map<String, Object>) o));
        }
        transactions.clear();
        for (Object o : listOrEmpty(root.get("transactions"))) {
            transactions.add(EarningsTx.fromMap((Map<String, Object>) o));
        }
        exams.clear();
        for (Object o : listOrEmpty(root.get("exams"))) {
            Exam e = Exam.fromMap((Map<String, Object>) o);
            exams.put(e.id, e);
        }
        attempts.clear();
        for (Object o : listOrEmpty(root.get("attempts"))) {
            attempts.add(ExamAttempt.fromMap((Map<String, Object>) o));
        }
    }

    private static List<?> listOrEmpty(Object o) {
        return (o instanceof List<?> l) ? l : Collections.emptyList();
    }

    private synchronized void save() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("nextUserId", nextUserId);
        root.put("nextPostId", nextPostId);
        root.put("nextMediaId", nextMediaId);
        root.put("nextCommentId", nextCommentId);
        root.put("nextTxId", nextTxId);
        root.put("nextExamId", nextExamId);
        root.put("nextQuestionId", nextQuestionId);
        root.put("nextAttemptId", nextAttemptId);

        root.put("users", users.values().stream().map(User::toStorageMap).toList());
        root.put("posts", posts.values().stream().map(Post::toMap).toList());
        root.put("mediaAssets", mediaAssets.values().stream().map(MediaAsset::toMap).toList());
        root.put("comments", comments.stream().map(Comment::toMap).toList());
        root.put("likes", likes.stream().map(PostLike::toMap).toList());
        root.put("unlocks", unlocks.stream().map(VideoUnlock::toMap).toList());
        root.put("transactions", transactions.stream().map(EarningsTx::toMap).toList());
        root.put("exams", exams.values().stream().map(e -> e.toMap(true)).toList());
        root.put("attempts", attempts.stream().map(ExamAttempt::toMap).toList());

        try {
            Path tmp = dataDir.resolve("store.json.tmp");
            Files.writeString(tmp, Json.stringify(root), StandardCharsets.UTF_8);
            Files.move(tmp, storeFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                Files.writeString(storeFile, Json.stringify(root), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new RuntimeException("Failed to persist store", ex);
            }
        }
    }

    private void ensureSampleMediaFiles() throws IOException {
        SampleMediaGenerator.ensureSampleWebm(uploadsDir.resolve("sample_calculus_lecture.webm"));
        SampleMediaGenerator.ensureSampleWebm(uploadsDir.resolve("sample_physics_solving.webm"));
        SampleMediaGenerator.ensureSampleWebm(uploadsDir.resolve("sample_algorithms_masterclass.webm"));
        SampleMediaGenerator.ensureSamplePdf(
                uploadsDir.resolve("sample_calculus_notes.pdf"),
                "Calculus I: Derivatives & Chain Rule Cheat Sheet",
                "Prof. Elena Vance",
                "Mathematics",
                List.of(
                        "1. Power Rule: d/dx [x^n] = n * x^(n-1)",
                        "2. Product Rule: (f*g)' = f'*g + f*g'",
                        "3. Quotient Rule: (f/g)' = (f'*g - f*g') / g^2",
                        "4. Chain Rule: d/dx [f(g(x))] = f'(g(x)) * g'(x)",
                        "5. Exponential: d/dx [e^x] = e^x, d/dx [ln(x)] = 1/x",
                        "Practice Problem: Differentiate y = sin(3x^2 + 1) -> y' = 6x * cos(3x^2 + 1)."
                )
        );
        SampleMediaGenerator.ensureSamplePdf(
                uploadsDir.resolve("sample_algorithms_guide.pdf"),
                "Graph Algorithms & Big-O Complexity Workbook",
                "Dr. Marcus Sterling",
                "Computer Science",
                List.of(
                        "1. BFS (Breadth-First Search): O(V + E), shortest path in unweighted graphs.",
                        "2. DFS (Depth-First Search): O(V + E), cycle detection & topological sort.",
                        "3. Dijkstra's Algorithm: O((V + E) log V) with min-heap, non-negative weights.",
                        "4. Dynamic Programming: Optimal substructure + overlapping subproblems.",
                        "5. Merge Sort & Quick Sort: O(n log n) average runtime."
                )
        );
    }

    private void seedInitialData() throws IOException {
        ensureSampleMediaFiles();

        // Users
        User teacher1 = createSeedUser("Prof. Elena Vance", "elena@therealbook.edu", "teacher123", "teacher",
                "PhD in Applied Mathematics. Sharing calculus, linear algebra, and exam prep masterclasses.",
                "Mathematics, Physics", "#1877f2", 25.0, 148.50, 248.50, 100.00);
        User teacher2 = createSeedUser("Dr. Marcus Sterling", "marcus@therealbook.edu", "teacher123", "teacher",
                "Senior CS Lecturer & Algorithms Mentor. Building intuitive visual walkthroughs.",
                "Computer Science, Mathematics", "#0f766e", 40.0, 92.00, 92.00, 0.00);
        User student1 = createSeedUser("Amina Rahman", "amina@student.edu", "student123", "student",
                "Undergraduate Engineering student. Love solving physics and calculus problems on video!",
                "Mathematics, Physics, Computer Science", "#7c3aed", 120.0, 0.0, 0.0, 0.0);
        User student2 = createSeedUser("Lucas Chen", "lucas@student.edu", "student123", "student",
                "Pre-med & CS double minor. Preparing for midterms and sharing study PDFs.",
                "Chemistry, Biology, Computer Science", "#ea580c", 85.0, 0.0, 0.0, 0.0);

        // Post 1: Teacher 1 Free Lecture Video + PDF
        Post p1 = createSeedPost(teacher1.id, "lecture_video", "Mathematics",
                "Chain Rule & Implicit Differentiation — Complete Visual Guide",
                "Welcome class! Watch this step-by-step lecture on the Chain Rule and download the attached formula sheet PDF before attempting the Calculus Quiz.",
                null, "2026-12-08T10:15:00Z");
        MediaAsset m1Vid = createSeedMedia(p1.id, teacher1.id, "video",
                "Chain Rule Visual Lecture (HD)", "chain_rule_lecture.webm",
                "sample_calculus_lecture.webm", "video/webm", 0.0, 240, 68, 24.00, "2026-12-08T10:15:00Z");
        createSeedMedia(p1.id, teacher1.id, "pdf",
                "Calculus I Formula & Chain Rule Cheat Sheet.pdf", "calculus_chain_rule_notes.pdf",
                "sample_calculus_notes.pdf", "application/pdf", 0.0, 0, 114, 0.0, "2026-12-08T10:15:00Z");

        // Post 2: Teacher 2 Paid Masterclass Video + PDF (Monetized!)
        Post p2 = createSeedPost(teacher2.id, "lecture_video", "Computer Science",
                "Graph Algorithms Masterclass: Dijkstra, BFS & Dynamic Programming",
                "Premium deep-dive lecture covering shortest path proofs, priority queue optimizations, and DP state transitions. Includes downloadable workbook PDF.",
                null, "2026-12-08T14:30:00Z");
        MediaAsset m2Vid = createSeedMedia(p2.id, teacher2.id, "video",
                "Graph Algorithms Masterclass (Premium)", "graph_algorithms_masterclass.webm",
                "sample_algorithms_masterclass.webm", "video/webm", 12.00, 85, 19, 92.00, "2026-12-08T14:30:00Z");
        createSeedMedia(p2.id, teacher2.id, "pdf",
                "Graph Algorithms & Big-O Workbook.pdf", "graph_algorithms_workbook.pdf",
                "sample_algorithms_guide.pdf", "application/pdf", 0.0, 0, 73, 0.0, "2026-12-08T14:30:00Z");

        // Post 3: Student 2 Question Post
        Post p3 = createSeedPost(student2.id, "question", "Physics",
                "Help needed: Projectile motion with air resistance vs ideal parabola?",
                "Can someone walk through how to find maximum height when a projectile is launched at 37 degrees with v0 = 25 m/s? Upload a solving video if possible!",
                null, "2026-12-08T17:00:00Z");

        // Post 4: Student 1 Solving Video replying to Post 3!
        Post p4 = createSeedPost(student1.id, "solving_video", "Physics",
                "Video Solution: Projectile Motion Max Height & Time of Flight",
                "Here is my whiteboard solving video for Lucas's projectile motion problem! Break v0 into vx = v0*cos(37) and vy = v0*sin(37), then use vy^2 = v0y^2 - 2gh.",
                p3.id, "2026-12-08T18:20:00Z");
        createSeedMedia(p4.id, student1.id, "video",
                "Projectile Motion Step-by-Step Solution", "projectile_solution.webm",
                "sample_physics_solving.webm", "video/webm", 0.0, 52, 14, 0.0, "2026-12-08T18:20:00Z");

        // Post 5: Student 2 Discussion
        Post p5 = createSeedPost(student2.id, "discussion", "Chemistry",
                "Study Group Thread: Organic Chemistry Reaction Mechanisms",
                "Drop your favorite mnemonics for SN1 vs SN2 reactions below! Remember: SN2 = Backside attack, inversion of configuration, strong nucleophile.",
                null, "2026-12-09T08:05:00Z");

        // Likes & Comments
        likes.add(makeLike(p1.id, student1.id));
        likes.add(makeLike(p1.id, student2.id));
        likes.add(makeLike(p2.id, student1.id));
        likes.add(makeLike(p4.id, student2.id));
        likes.add(makeLike(p4.id, teacher1.id));

        addSeedComment(p1.id, student1.id, "The chain rule visualization made u-substitution click immediately. Thank you Prof. Vance!", "2026-12-08T11:00:00Z");
        addSeedComment(p3.id, teacher1.id, "Great question Lucas! Check out Amina's solving video below — her decomposition of v0y is spot on.", "2026-12-08T18:45:00Z");
        addSeedComment(p4.id, student2.id, "Super clear walkthrough Amina, thank you so much!", "2026-12-08T19:02:00Z");

        // Seeded Teacher Earnings Transactions
        addSeedTx(teacher1.id, m1Vid.id, "view_revenue", 24.00, "240 lecture views on 'Chain Rule Visual Lecture (HD)' ($0.10/view)", "2026-12-08T20:00:00Z");
        addSeedTx(teacher1.id, null, "payout_withdrawal", -100.00, "Payout withdrawn via Bank Transfer", "2026-12-08T21:00:00Z");
        addSeedTx(teacher2.id, m2Vid.id, "video_sale", 83.50, "Student course unlocks on 'Graph Algorithms Masterclass' (85% creator share)", "2026-12-08T22:00:00Z");
        addSeedTx(teacher2.id, m2Vid.id, "view_revenue", 8.50, "85 views on 'Graph Algorithms Masterclass' ($0.10/view)", "2026-12-08T22:10:00Z");

        // Seeded Exams
        Exam exam1 = new Exam();
        exam1.id = nextExamId++;
        exam1.creatorId = teacher1.id;
        exam1.title = "Calculus I: Derivatives & Chain Rule Assessment";
        exam1.subject = "Mathematics";
        exam1.description = "Test your mastery of power, product, quotient, and chain rule differentiation.";
        exam1.durationMinutes = 10;
        exam1.passingPercent = 60;
        exam1.createdAt = "2026-12-08T10:30:00Z";
        exam1.questions.add(makeQ("What is the derivative of f(x) = 3x^4 - 5x + 7?",
                List.of("12x^3 - 5", "12x^4 - 5", "3x^3 - 5", "12x^3 + 7"), 0,
                "By the power rule, d/dx(3x^4) = 12x^3, d/dx(-5x) = -5, and constant 7 becomes 0."));
        exam1.questions.add(makeQ("Using the Chain Rule, what is d/dx [sin(2x)]?",
                List.of("cos(2x)", "2cos(2x)", "-2cos(2x)", "2sin(2x)"), 1,
                "Outer derivative cos(2x) multiplied by inner derivative d/dx(2x) = 2 gives 2cos(2x)."));
        exam1.questions.add(makeQ("What is the derivative of f(x) = e^(3x)?",
                List.of("e^(3x)", "3x * e^(3x-1)", "3e^(3x)", "ln(3) * e^(3x)"), 2,
                "d/dx[e^(kx)] = k * e^(kx), so k = 3 gives 3e^(3x)."));
        exam1.questions.add(makeQ("If f(x) = ln(x^2 + 1), what is f'(x)?",
                List.of("1 / (x^2 + 1)", "2x / (x^2 + 1)", "2x * ln(x^2 + 1)", "x / (x^2 + 1)"), 1,
                "Derivative of ln(u) is u'/u, where u = x^2 + 1 and u' = 2x."));
        exams.put(exam1.id, exam1);

        Exam exam2 = new Exam();
        exam2.id = nextExamId++;
        exam2.creatorId = teacher2.id;
        exam2.title = "Data Structures & Algorithms Checkpoint";
        exam2.subject = "Computer Science";
        exam2.description = "Evaluate time complexity, graph traversal, and sorting fundamentals.";
        exam2.durationMinutes = 12;
        exam2.passingPercent = 60;
        exam2.createdAt = "2026-12-08T15:00:00Z";
        exam2.questions.add(makeQ("Which data structure does Breadth-First Search (BFS) use to track frontier nodes?",
                List.of("Stack", "Queue (FIFO)", "Binary Search Tree", "Hash Set only"), 1,
                "BFS explores nodes level by level using a First-In-First-Out Queue."));
        exam2.questions.add(makeQ("What is the worst-case time complexity of Merge Sort on n elements?",
                List.of("O(n)", "O(n log n)", "O(n^2)", "O(log n)"), 1,
                "Merge Sort always divides the array in half and merges linearly: O(n log n)."));
        exam2.questions.add(makeQ("Which algorithm finds shortest paths in a graph with non-negative edge weights?",
                List.of("Dijkstra's Algorithm", "Kruskal's Algorithm", "Topological Sort", "Bubble Sort"), 0,
                "Dijkstra's greedy relaxation guarantees shortest paths when edge weights are >= 0."));
        exams.put(exam2.id, exam2);
    }

    private User createSeedUser(String name, String email, String pass, String role, String bio, String subjects,
                                String color, double wallet, double earnBal, double totalEarned, double withdrawn) {
        User u = new User();
        u.id = nextUserId++;
        u.name = name;
        u.email = email.toLowerCase(Locale.ROOT);
        u.passwordHash = Security.hashPassword(pass);
        u.role = role;
        u.bio = bio;
        u.subjects = subjects;
        u.avatarColor = color;
        u.walletBalance = wallet;
        u.earningsBalance = earnBal;
        u.totalEarned = totalEarned;
        u.totalWithdrawn = withdrawn;
        u.createdAt = "2026-12-08T09:00:00Z";
        users.put(u.id, u);
        return u;
    }

    private Post createSeedPost(long userId, String type, String subject, String title, String content,
                                Long parentId, String createdAt) {
        Post p = new Post();
        p.id = nextPostId++;
        p.userId = userId;
        p.postType = type;
        p.subject = subject;
        p.title = title;
        p.content = content;
        p.parentPostId = parentId;
        p.createdAt = createdAt;
        posts.put(p.id, p);
        return p;
    }

    private MediaAsset createSeedMedia(long postId, long uploaderId, String kind, String title, String origName,
                                       String storedName, String mime, double price, long views, long downloads,
                                       double earned, String createdAt) throws IOException {
        MediaAsset m = new MediaAsset();
        m.id = nextMediaId++;
        m.postId = postId;
        m.uploaderId = uploaderId;
        m.kind = kind;
        m.title = title;
        m.originalName = origName;
        m.storedFileName = storedName;
        m.mimeType = mime;
        Path p = uploadsDir.resolve(storedName);
        m.sizeBytes = Files.exists(p) ? Files.size(p) : 0;
        m.price = price;
        m.viewsCount = views;
        m.downloadsCount = downloads;
        m.earningsTotal = earned;
        m.createdAt = createdAt;
        mediaAssets.put(m.id, m);
        return m;
    }

    private static PostLike makeLike(long postId, long userId) {
        PostLike l = new PostLike();
        l.postId = postId;
        l.userId = userId;
        return l;
    }

    private void addSeedComment(long postId, long userId, String content, String createdAt) {
        Comment c = new Comment();
        c.id = nextCommentId++;
        c.postId = postId;
        c.userId = userId;
        c.content = content;
        c.createdAt = createdAt;
        comments.add(c);
    }

    private void addSeedTx(long teacherId, Long mediaId, String type, double amount, String desc, String createdAt) {
        EarningsTx t = new EarningsTx();
        t.id = nextTxId++;
        t.teacherId = teacherId;
        t.mediaId = mediaId;
        t.txType = type;
        t.amount = amount;
        t.description = desc;
        t.createdAt = createdAt;
        transactions.add(t);
    }

    private ExamQuestion makeQ(String text, List<String> opts, int correctIdx, String explanation) {
        ExamQuestion q = new ExamQuestion();
        q.id = nextQuestionId++;
        q.questionText = text;
        q.options.addAll(opts);
        q.correctIndex = correctIdx;
        q.explanation = explanation;
        return q;
    }

    // ---- Public Repository Operations ----

    public synchronized User registerUser(String name, String email, String password, String role,
                                          String bio, String subjects) {
        return registerUser(name, email, password, role, bio, subjects, "");
    }

    public synchronized User registerUser(String name, String email, String password, String role,
                                          String bio, String subjects, String avatarUrl) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        for (User existing : users.values()) {
            if (existing.email.equals(normalizedEmail)) {
                throw new IllegalArgumentException("An account with this email already exists.");
            }
        }
        if (!role.equals("student") && !role.equals("teacher")) {
            throw new IllegalArgumentException("Role must be 'student' or 'teacher'.");
        }
        String[] palette = { "#1877f2", "#0f766e", "#7c3aed", "#db2777", "#ea580c", "#0284c7" };
        User u = new User();
        u.id = nextUserId++;
        u.name = name.trim();
        u.email = normalizedEmail;
        u.passwordHash = Security.hashPassword(password);
        u.role = role;
        u.bio = bio == null ? "" : bio.trim();
        u.subjects = (subjects == null || subjects.isBlank()) ? "General" : subjects.trim();
        u.avatarColor = palette[(int) (u.id % palette.length)];
        u.avatarUrl = avatarUrl == null ? "" : avatarUrl.trim();
        u.walletBalance = role.equals("student") ? 100.0 : 25.0; // Welcome study credits
        u.earningsBalance = 0.0;
        u.totalEarned = 0.0;
        u.totalWithdrawn = 0.0;
        u.createdAt = nowIso();
        users.put(u.id, u);
        save();
        return u;
    }

    public synchronized User authenticate(String email, String password) {
        if (email == null || password == null) return null;
        String norm = email.trim().toLowerCase(Locale.ROOT);
        for (User u : users.values()) {
            if (u.email.equals(norm) && Security.verifyPassword(password, u.passwordHash)) {
                return u;
            }
        }
        return null;
    }

    public synchronized User findUserById(long id) {
        return users.get(id);
    }

    public synchronized List<Map<String, Object>> getTopTeachers() {
        return users.values().stream()
                .filter(u -> "teacher".equals(u.role))
                .sorted(Comparator.comparingDouble((User u) -> u.totalEarned).reversed())
                .map(u -> {
                    Map<String, Object> m = u.toPublicMap();
                    long videoCount = mediaAssets.values().stream()
                            .filter(a -> a.uploaderId == u.id && "video".equals(a.kind)).count();
                    long totalViews = mediaAssets.values().stream()
                            .filter(a -> a.uploaderId == u.id && "video".equals(a.kind))
                            .mapToLong(a -> a.viewsCount).sum();
                    m.put("videoCount", videoCount);
                    m.put("totalViews", totalViews);
                    return m;
                }).toList();
    }

    public synchronized User topUpWallet(long userId, double amount) {
        if (amount <= 0 || amount > 5000) {
            throw new IllegalArgumentException("Top-up amount must be between $1 and $5000.");
        }
        User u = users.get(userId);
        if (u == null) throw new IllegalArgumentException("User not found.");
        u.walletBalance = Models.round2(u.walletBalance + amount);
        save();
        return u;
    }

    public synchronized User updateProfile(long userId, String bio, String subjects, String avatarColor, String avatarUrl) {
        User u = users.get(userId);
        if (u == null) throw new IllegalArgumentException("User not found.");
        if (bio != null) {
            u.bio = bio.trim();
        }
        if (subjects != null && !subjects.isBlank()) {
            u.subjects = subjects.trim();
        }
        if (avatarColor != null && !avatarColor.isBlank()) {
            String color = avatarColor.trim();
            if (!color.matches("^#[0-9a-fA-F]{6}$")) {
                throw new IllegalArgumentException("Avatar color must be a valid hex color (e.g., #1877f2).");
            }
            u.avatarColor = color;
        }
        if (avatarUrl != null) {
            u.avatarUrl = avatarUrl.trim();
        }
        save();
        return u;
    }

    public synchronized Map<String, Object> createPost(long userId, String postType, String subject,
                                                       String title, String content, Long parentPostId,
                                                       List<PendingUpload> uploads) throws IOException {
        User author = users.get(userId);
        if (author == null) throw new IllegalArgumentException("User not found.");
        if (!List.of("discussion", "question", "lecture_video", "solving_video", "study_material").contains(postType)) {
            throw new IllegalArgumentException("Invalid postType: " + postType);
        }
        if ("lecture_video".equals(postType) && !"teacher".equals(author.role)) {
            // Teachers upload lecture videos; students can upload solving videos or study material
            throw new IllegalArgumentException("Only teachers can publish Lecture Videos. Students can upload Solving Videos!");
        }
        if (parentPostId != null && !posts.containsKey(parentPostId)) {
            throw new IllegalArgumentException("Parent question post not found.");
        }

        Post p = new Post();
        p.id = nextPostId++;
        p.userId = userId;
        p.postType = postType;
        p.subject = (subject == null || subject.isBlank()) ? "General" : subject.trim();
        p.title = title == null ? "" : title.trim();
        p.content = content.trim();
        p.parentPostId = parentPostId;
        p.createdAt = nowIso();
        posts.put(p.id, p);

        if (uploads != null) {
            for (PendingUpload up : uploads) {
                if ("video".equals(up.kind) && up.price > 0 && !"teacher".equals(author.role)) {
                    throw new IllegalArgumentException("Only teachers can monetize paid videos.");
                }
                MediaAsset m = new MediaAsset();
                m.id = nextMediaId++;
                m.postId = p.id;
                m.uploaderId = userId;
                m.kind = up.kind;
                m.title = (up.title == null || up.title.isBlank()) ? up.originalName : up.title.trim();
                m.originalName = up.originalName;
                m.storedFileName = up.storedFileName;
                m.mimeType = up.mimeType;
                m.sizeBytes = up.sizeBytes;
                m.price = Math.max(0.0, Models.round2(up.price));
                m.viewsCount = 0;
                m.downloadsCount = 0;
                m.earningsTotal = 0.0;
                m.createdAt = p.createdAt;
                mediaAssets.put(m.id, m);
            }
        }
        save();
        return enrichPost(p, author);
    }

    public synchronized List<Map<String, Object>> listPosts(String subject, String postType, String search,
                                                            Long parentPostId, User viewer) {
        String q = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        String subj = subject == null ? "" : subject.trim();
        String type = postType == null ? "" : postType.trim();

        List<Post> list = new ArrayList<>(posts.values());
        list.sort(Comparator.comparing((Post p) -> p.createdAt).reversed()
                .thenComparing(Comparator.comparingLong((Post p) -> p.id).reversed()));

        List<Map<String, Object>> result = new ArrayList<>();
        for (Post p : list) {
            if (!subj.isEmpty() && !"All".equalsIgnoreCase(subj) && !p.subject.equalsIgnoreCase(subj)) continue;
            if (!type.isEmpty() && !"all".equalsIgnoreCase(type) && !p.postType.equalsIgnoreCase(type)) continue;
            if (parentPostId != null && !Objects.equals(p.parentPostId, parentPostId)) continue;
            if (!q.isEmpty()) {
                User author = users.get(p.userId);
                String hay = (p.title + " " + p.content + " " + p.subject + " " + (author != null ? author.name : ""))
                        .toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            result.add(enrichPost(p, viewer));
        }
        return result;
    }

    public synchronized Map<String, Object> toggleLike(long postId, long userId) {
        if (!posts.containsKey(postId)) throw new IllegalArgumentException("Post not found.");
        PostLike found = null;
        for (PostLike l : likes) {
            if (l.postId == postId && l.userId == userId) {
                found = l;
                break;
            }
        }
        boolean liked;
        if (found != null) {
            likes.remove(found);
            liked = false;
        } else {
            likes.add(makeLike(postId, userId));
            liked = true;
        }
        save();
        long count = likes.stream().filter(l -> l.postId == postId).count();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("postId", postId);
        res.put("liked", liked);
        res.put("likesCount", count);
        return res;
    }

    public synchronized Map<String, Object> addComment(long postId, long userId, String content) {
        if (!posts.containsKey(postId)) throw new IllegalArgumentException("Post not found.");
        User author = users.get(userId);
        if (author == null) throw new IllegalArgumentException("User not found.");
        if (content == null || content.isBlank()) throw new IllegalArgumentException("Comment cannot be empty.");

        Comment c = new Comment();
        c.id = nextCommentId++;
        c.postId = postId;
        c.userId = userId;
        c.content = content.trim();
        c.createdAt = nowIso();
        comments.add(c);
        save();
        return enrichComment(c);
    }

    public synchronized MediaAsset getMedia(long mediaId) {
        return mediaAssets.get(mediaId);
    }

    public synchronized List<Map<String, Object>> listMediaLibrary(String kind, String subject, String search, User viewer) {
        String q = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<MediaAsset> list = new ArrayList<>(mediaAssets.values());
        list.sort(Comparator.comparingLong((MediaAsset m) -> m.id).reversed());

        List<Map<String, Object>> out = new ArrayList<>();
        for (MediaAsset m : list) {
            if (kind != null && !kind.isBlank() && !"all".equalsIgnoreCase(kind) && !m.kind.equalsIgnoreCase(kind)) {
                continue;
            }
            Post p = posts.get(m.postId);
            String postSubject = p != null ? p.subject : "General";
            if (subject != null && !subject.isBlank() && !"All".equalsIgnoreCase(subject)
                    && !postSubject.equalsIgnoreCase(subject)) {
                continue;
            }
            User uploader = users.get(m.uploaderId);
            if (!q.isEmpty()) {
                String hay = (m.title + " " + m.originalName + " " + postSubject + " "
                        + (uploader != null ? uploader.name : "")).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            Map<String, Object> item = enrichMedia(m, viewer);
            item.put("subject", postSubject);
            item.put("postType", p != null ? p.postType : "study_material");
            item.put("uploaderName", uploader != null ? uploader.name : "Unknown");
            item.put("uploaderRole", uploader != null ? uploader.role : "student");
            out.add(item);
        }
        return out;
    }

    public synchronized boolean hasMediaAccess(MediaAsset m, User viewer) {
        if (m.price <= 0.0) return true;
        if (viewer == null) return false;
        if (viewer.id == m.uploaderId) return true;
        for (VideoUnlock u : unlocks) {
            if (u.mediaId == m.id && u.studentId == viewer.id) return true;
        }
        return false;
    }

    public synchronized Map<String, Object> recordVideoView(long mediaId, User viewer) {
        MediaAsset m = mediaAssets.get(mediaId);
        if (m == null) throw new IllegalArgumentException("Media not found.");
        m.viewsCount++;

        double revenue = 0.0;
        User uploader = users.get(m.uploaderId);
        // Teachers earn per-view revenue when viewers (other than themselves) watch their videos
        if ("video".equals(m.kind) && uploader != null && "teacher".equals(uploader.role)
                && (viewer == null || viewer.id != uploader.id)) {
            revenue = PER_VIEW_TEACHER_REVENUE;
            m.earningsTotal = Models.round2(m.earningsTotal + revenue);
            uploader.earningsBalance = Models.round2(uploader.earningsBalance + revenue);
            uploader.totalEarned = Models.round2(uploader.totalEarned + revenue);

            EarningsTx tx = new EarningsTx();
            tx.id = nextTxId++;
            tx.teacherId = uploader.id;
            tx.mediaId = m.id;
            tx.txType = "view_revenue";
            tx.amount = revenue;
            tx.description = "Video watch revenue on '" + m.title + "'";
            tx.createdAt = nowIso();
            transactions.add(tx);
        }
        save();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("mediaId", m.id);
        res.put("viewsCount", m.viewsCount);
        res.put("revenueGenerated", revenue);
        return res;
    }

    public synchronized Map<String, Object> unlockPaidVideo(long mediaId, long buyerId) {
        MediaAsset m = mediaAssets.get(mediaId);
        if (m == null) throw new IllegalArgumentException("Video not found.");
        User buyer = users.get(buyerId);
        if (buyer == null) throw new IllegalArgumentException("User not found.");

        if (hasMediaAccess(m, buyer)) {
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("unlocked", true);
            res.put("walletBalance", buyer.walletBalance);
            res.put("alreadyUnlocked", true);
            return res;
        }

        if (buyer.walletBalance < m.price) {
            throw new IllegalArgumentException(
                    String.format("Insufficient wallet credits ($%.2f needed, $%.2f available). Top up your wallet first.",
                            m.price, buyer.walletBalance));
        }

        buyer.walletBalance = Models.round2(buyer.walletBalance - m.price);

        VideoUnlock u = new VideoUnlock();
        u.mediaId = m.id;
        u.studentId = buyer.id;
        u.amountPaid = m.price;
        u.createdAt = nowIso();
        unlocks.add(u);

        User teacher = users.get(m.uploaderId);
        double teacherShare = Models.round2(m.price * TEACHER_SALE_SHARE);
        if (teacher != null) {
            m.earningsTotal = Models.round2(m.earningsTotal + teacherShare);
            teacher.earningsBalance = Models.round2(teacher.earningsBalance + teacherShare);
            teacher.totalEarned = Models.round2(teacher.totalEarned + teacherShare);

            EarningsTx tx = new EarningsTx();
            tx.id = nextTxId++;
            tx.teacherId = teacher.id;
            tx.mediaId = m.id;
            tx.txType = "video_sale";
            tx.amount = teacherShare;
            tx.description = buyer.name + " unlocked '" + m.title + "' ($" + String.format("%.2f", m.price) + " x 85%)";
            tx.createdAt = nowIso();
            transactions.add(tx);
        }

        save();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("unlocked", true);
        res.put("amountPaid", m.price);
        res.put("teacherEarned", teacherShare);
        res.put("walletBalance", buyer.walletBalance);
        return res;
    }

    public synchronized void recordDownload(long mediaId) {
        MediaAsset m = mediaAssets.get(mediaId);
        if (m != null) {
            m.downloadsCount++;
            save();
        }
    }

    // ---- Exams ----

    public synchronized List<Map<String, Object>> listExams(String subject, User viewer) {
        List<Exam> list = new ArrayList<>(exams.values());
        list.sort(Comparator.comparingLong((Exam e) -> e.id).reversed());
        List<Map<String, Object>> res = new ArrayList<>();
        for (Exam e : list) {
            if (subject != null && !subject.isBlank() && !"All".equalsIgnoreCase(subject)
                    && !e.subject.equalsIgnoreCase(subject)) {
                continue;
            }
            Map<String, Object> m = e.toMap(false);
            User creator = users.get(e.creatorId);
            m.put("creatorName", creator != null ? creator.name : "Teacher");
            long attemptCount = attempts.stream().filter(a -> a.examId == e.id).count();
            m.put("attemptCount", attemptCount);
            if (viewer != null) {
                ExamAttempt latest = attempts.stream()
                        .filter(a -> a.examId == e.id && a.studentId == viewer.id)
                        .reduce((first, second) -> second).orElse(null);
                m.put("myLastAttempt", latest != null ? latest.toMap() : null);
            }
            res.add(m);
        }
        return res;
    }

    public synchronized Map<String, Object> getExamForTaking(long examId) {
        Exam e = exams.get(examId);
        if (e == null) throw new IllegalArgumentException("Exam not found.");
        Map<String, Object> m = e.toMap(false);
        User creator = users.get(e.creatorId);
        m.put("creatorName", creator != null ? creator.name : "Teacher");
        return m;
    }

    public synchronized Map<String, Object> createExam(long creatorId, String title, String subject,
                                                       String description, int durationMinutes, int passingPercent,
                                                       List<Map<String, Object>> rawQuestions) {
        User creator = users.get(creatorId);
        if (creator == null || !"teacher".equals(creator.role)) {
            throw new IllegalArgumentException("Only teachers can create exams.");
        }
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Exam title is required.");
        if (rawQuestions == null || rawQuestions.isEmpty()) {
            throw new IllegalArgumentException("At least one question is required.");
        }

        Exam e = new Exam();
        e.id = nextExamId++;
        e.creatorId = creatorId;
        e.title = title.trim();
        e.subject = (subject == null || subject.isBlank()) ? "General" : subject.trim();
        e.description = description == null ? "" : description.trim();
        e.durationMinutes = Math.max(1, durationMinutes);
        e.passingPercent = Math.min(100, Math.max(1, passingPercent));
        e.createdAt = nowIso();

        for (Map<String, Object> rq : rawQuestions) {
            ExamQuestion q = ExamQuestion.fromMap(rq);
            q.id = nextQuestionId++;
            if (q.questionText.isBlank() || q.options.size() < 2) {
                throw new IllegalArgumentException("Each question needs text and at least 2 options.");
            }
            if (q.correctIndex < 0 || q.correctIndex >= q.options.size()) {
                throw new IllegalArgumentException("Invalid correct option index.");
            }
            e.questions.add(q);
        }
        exams.put(e.id, e);
        save();
        Map<String, Object> res = e.toMap(false);
        res.put("creatorName", creator.name);
        return res;
    }

    public synchronized Map<String, Object> submitExamAttempt(long examId, long studentId, List<Integer> chosenAnswers) {
        Exam e = exams.get(examId);
        if (e == null) throw new IllegalArgumentException("Exam not found.");
        User student = users.get(studentId);
        if (student == null) throw new IllegalArgumentException("User not found.");

        int total = e.questions.size();
        int score = 0;
        List<Integer> normalizedAnswers = new ArrayList<>();
        List<Map<String, Object>> review = new ArrayList<>();

        for (int i = 0; i < total; i++) {
            ExamQuestion q = e.questions.get(i);
            int chosen = (chosenAnswers != null && i < chosenAnswers.size() && chosenAnswers.get(i) != null)
                    ? chosenAnswers.get(i) : -1;
            normalizedAnswers.add(chosen);
            boolean correct = chosen == q.correctIndex;
            if (correct) score++;

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("questionId", q.id);
            r.put("questionText", q.questionText);
            r.put("options", q.options);
            r.put("chosenIndex", chosen);
            r.put("correctIndex", q.correctIndex);
            r.put("isCorrect", correct);
            r.put("explanation", q.explanation);
            review.add(r);
        }

        double pct = total == 0 ? 0.0 : Models.round2((score * 100.0) / total);
        boolean passed = pct >= e.passingPercent;

        ExamAttempt attempt = new ExamAttempt();
        attempt.id = nextAttemptId++;
        attempt.examId = e.id;
        attempt.studentId = studentId;
        attempt.answers = normalizedAnswers;
        attempt.score = score;
        attempt.totalQuestions = total;
        attempt.percent = pct;
        attempt.passed = passed;
        attempt.createdAt = nowIso();
        attempts.add(attempt);
        save();

        Map<String, Object> res = attempt.toMap();
        res.put("examTitle", e.title);
        res.put("passingPercent", e.passingPercent);
        res.put("review", review);
        return res;
    }

    public synchronized List<Map<String, Object>> getMyExamAttempts(long studentId) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = attempts.size() - 1; i >= 0; i--) {
            ExamAttempt a = attempts.get(i);
            if (a.studentId == studentId) {
                Map<String, Object> m = a.toMap();
                Exam e = exams.get(a.examId);
                m.put("examTitle", e != null ? e.title : "Exam #" + a.examId);
                m.put("subject", e != null ? e.subject : "General");
                out.add(m);
            }
        }
        return out;
    }

    // ---- Teacher Studio & Earnings ----

    public synchronized Map<String, Object> getTeacherDashboard(long teacherId) {
        User teacher = users.get(teacherId);
        if (teacher == null || !"teacher".equals(teacher.role)) {
            throw new IllegalArgumentException("Teacher account required.");
        }

        List<Map<String, Object>> videos = new ArrayList<>();
        long totalViews = 0;
        long totalDownloads = 0;
        long totalSales = 0;

        for (MediaAsset m : mediaAssets.values()) {
            if (m.uploaderId == teacherId && "video".equals(m.kind)) {
                Post p = posts.get(m.postId);
                long sales = unlocks.stream().filter(u -> u.mediaId == m.id).count();
                totalViews += m.viewsCount;
                totalDownloads += m.downloadsCount;
                totalSales += sales;

                Map<String, Object> vm = m.toMap();
                vm.put("subject", p != null ? p.subject : "General");
                vm.put("salesCount", sales);
                videos.add(vm);
            }
        }
        Collections.reverse(videos);

        List<Map<String, Object>> ledger = new ArrayList<>();
        for (int i = transactions.size() - 1; i >= 0; i--) {
            EarningsTx tx = transactions.get(i);
            if (tx.teacherId == teacherId) {
                ledger.add(tx.toMap());
            }
        }

        Map<String, Object> dash = new LinkedHashMap<>();
        dash.put("teacher", teacher.toPublicMap());
        dash.put("earningsBalance", Models.round2(teacher.earningsBalance));
        dash.put("totalEarned", Models.round2(teacher.totalEarned));
        dash.put("totalWithdrawn", Models.round2(teacher.totalWithdrawn));
        dash.put("totalVideos", videos.size());
        dash.put("totalViews", totalViews);
        dash.put("totalDownloads", totalDownloads);
        dash.put("totalSales", totalSales);
        dash.put("perViewRate", PER_VIEW_TEACHER_REVENUE);
        dash.put("saleSharePercent", (int) (TEACHER_SALE_SHARE * 100));
        dash.put("videos", videos);
        dash.put("transactions", ledger);
        return dash;
    }

    public synchronized Map<String, Object> withdrawTeacherEarnings(long teacherId, double amount, String method) {
        User teacher = users.get(teacherId);
        if (teacher == null || !"teacher".equals(teacher.role)) {
            throw new IllegalArgumentException("Teacher account required.");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("Withdrawal amount must be greater than zero.");
        }
        if (amount > teacher.earningsBalance) {
            throw new IllegalArgumentException("Requested payout exceeds available earnings balance.");
        }
        String payoutMethod = (method == null || method.isBlank()) ? "Bank Transfer" : method.trim();
        teacher.earningsBalance = Models.round2(teacher.earningsBalance - amount);
        teacher.totalWithdrawn = Models.round2(teacher.totalWithdrawn + amount);

        EarningsTx tx = new EarningsTx();
        tx.id = nextTxId++;
        tx.teacherId = teacher.id;
        tx.mediaId = null;
        tx.txType = "payout_withdrawal";
        tx.amount = -Models.round2(amount);
        tx.description = "Payout withdrawn via " + payoutMethod;
        tx.createdAt = nowIso();
        transactions.add(tx);

        save();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("withdrawn", Models.round2(amount));
        res.put("earningsBalance", teacher.earningsBalance);
        res.put("totalWithdrawn", teacher.totalWithdrawn);
        res.put("transaction", tx.toMap());
        return res;
    }

    // ---- Enrichment Helpers ----

    private Map<String, Object> enrichPost(Post p, User viewer) {
        User author = users.get(p.userId);
        Map<String, Object> m = p.toMap();
        if (author != null) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("id", author.id);
            a.put("name", author.name);
            a.put("role", author.role);
            a.put("subjects", author.subjects);
            a.put("avatarColor", author.avatarColor);
            a.put("avatarUrl", author.avatarUrl == null ? "" : author.avatarUrl);
            m.put("author", a);
        }

        List<Map<String, Object>> postMedia = new ArrayList<>();
        for (MediaAsset asset : mediaAssets.values()) {
            if (asset.postId == p.id) {
                postMedia.add(enrichMedia(asset, viewer));
            }
        }
        m.put("media", postMedia);

        long likesCount = likes.stream().filter(l -> l.postId == p.id).count();
        boolean likedByMe = viewer != null && likes.stream().anyMatch(l -> l.postId == p.id && l.userId == viewer.id);
        m.put("likesCount", likesCount);
        m.put("likedByMe", likedByMe);

        List<Map<String, Object>> postComments = new ArrayList<>();
        for (Comment c : comments) {
            if (c.postId == p.id) {
                postComments.add(enrichComment(c));
            }
        }
        m.put("comments", postComments);

        // Count solving video replies attached to this question post
        long solvingCount = posts.values().stream()
                .filter(other -> Objects.equals(other.parentPostId, p.id))
                .count();
        m.put("solvingCount", solvingCount);
        if (p.parentPostId != null) {
            Post parent = posts.get(p.parentPostId);
            if (parent != null) {
                m.put("parentTitle", parent.title.isBlank() ? "Question #" + parent.id : parent.title);
            }
        }
        return m;
    }

    private Map<String, Object> enrichMedia(MediaAsset asset, User viewer) {
        Map<String, Object> m = asset.toMap();
        boolean accessible = hasMediaAccess(asset, viewer);
        m.put("hasAccess", accessible);
        m.put("streamUrl", "/api/media/" + asset.id + "/stream");
        m.put("downloadUrl", "/api/media/" + asset.id + "/download");
        return m;
    }

    private Map<String, Object> enrichComment(Comment c) {
        Map<String, Object> m = c.toMap();
        User u = users.get(c.userId);
        m.put("authorName", u != null ? u.name : "User");
        m.put("authorRole", u != null ? u.role : "student");
        m.put("authorColor", u != null ? u.avatarColor : "#1877f2");
        m.put("authorAvatarUrl", (u != null && u.avatarUrl != null) ? u.avatarUrl : "");
        return m;
    }

    public static final class PendingUpload {
        public final String kind;
        public final String title;
        public final String originalName;
        public final String storedFileName;
        public final String mimeType;
        public final long sizeBytes;
        public final double price;

        public PendingUpload(String kind, String title, String originalName, String storedFileName,
                             String mimeType, long sizeBytes, double price) {
            this.kind = kind;
            this.title = title;
            this.originalName = originalName;
            this.storedFileName = storedFileName;
            this.mimeType = mimeType;
            this.sizeBytes = sizeBytes;
            this.price = price;
        }
    }
}
