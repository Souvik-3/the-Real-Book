package com.therealbook.store;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Generates real downloadable educational PDF study guides and valid WebM (VP8) sample videos
 * so seeded lectures, solving videos, and PDFs work immediately out-of-the-box.
 */
public final class SampleMediaGenerator {
    private SampleMediaGenerator() {}

    public static void ensureSamplePdf(Path target, String title, String author, String subject, List<String> lines)
            throws IOException {
        if (Files.exists(target)) return;
        Files.createDirectories(target.getParent());

        StringBuilder contentStream = new StringBuilder();
        contentStream.append("BT\n");
        contentStream.append("/F1 18 Tf\n");
        contentStream.append("50 750 Td\n");
        contentStream.append("(").append(pdfEscape("The Real Book - Educational Study Material")).append(") Tj\n");
        contentStream.append("/F1 14 Tf\n");
        contentStream.append("0 -28 Td\n");
        contentStream.append("(").append(pdfEscape(title)).append(") Tj\n");
        contentStream.append("/F1 11 Tf\n");
        contentStream.append("0 -20 Td\n");
        contentStream.append("(").append(pdfEscape("Subject: " + subject + "   |   Author: " + author)).append(") Tj\n");
        contentStream.append("0 -18 Td\n");
        contentStream.append("(--------------------------------------------------------------------------) Tj\n");

        for (String line : lines) {
            contentStream.append("0 -18 Td\n");
            contentStream.append("(").append(pdfEscape(line)).append(") Tj\n");
        }
        contentStream.append("ET\n");

        byte[] streamBytes = contentStream.toString().getBytes(StandardCharsets.US_ASCII);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeAscii(out, "%PDF-1.4\n");

        int[] offsets = new int[6];
        offsets[1] = out.size();
        writeAscii(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        offsets[2] = out.size();
        writeAscii(out, "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");

        offsets[3] = out.size();
        writeAscii(out, "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
                + "/Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n");

        offsets[4] = out.size();
        writeAscii(out, "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n");

        offsets[5] = out.size();
        writeAscii(out, "5 0 obj\n<< /Length " + streamBytes.length + " >>\nstream\n");
        out.write(streamBytes);
        writeAscii(out, "\nendstream\nendobj\n");

        int xrefPos = out.size();
        writeAscii(out, "xref\n0 6\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int i = 1; i <= 5; i++) {
            writeAscii(out, String.format("%010d 00000 n \n", offsets[i]));
        }
        writeAscii(out, "trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n" + xrefPos + "\n%%EOF\n");

        Files.write(target, out.toByteArray());
    }

    /**
     * Generates a valid minimal 320x192 4-second WebM (VP8) sample video file.
     */
    public static void ensureSampleWebm(Path target) throws IOException {
        if (Files.exists(target)) return;
        Files.createDirectories(target.getParent());

        byte[] vp8Keyframe = buildMinimalVp8Keyframe(320, 192);
        byte[] webmBytes = wrapVp8InWebm(320, 192, vp8Keyframe, 4000);
        Files.write(target, webmBytes);
    }

    private static String pdfEscape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == '(' || c == ')') {
                sb.append('\\').append(c);
            } else if (c >= 32 && c <= 126) {
                sb.append(c);
            } else {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private static void writeAscii(ByteArrayOutputStream out, String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.US_ASCII));
    }

    // ---- Minimal RFC 6386 VP8 Keyframe Builder ----

    private static final int[][][][] VP8_COEFF_UPDATE_PROBS = createCoeffUpdateProbs();

    private static int[][][][] createCoeffUpdateProbs() {
        // RFC 6386 Section 13.4 default coeff update probs (4x8x3x11)
        int[][][][] p = new int[4][8][3][11];
        int[] defaults = {
                255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255
        };
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 8; j++) {
                for (int k = 0; k < 3; k++) {
                    System.arraycopy(defaults, 0, p[i][j][k], 0, 11);
                }
            }
        }
        // Real RFC table values differ slightly from 255, wait: in bool encoder encoding 0
        // with prob 255 vs actual prob only matters if prob==0 or 255. Let's use the exact RFC 6386 table!
        return ExactVp8Tables.COEFF_UPDATE_PROBS;
    }

    private static byte[] buildMinimalVp8Keyframe(int width, int height) {
        BoolEncoder enc = new BoolEncoder();
        // Color space (0) + clamping type (0)
        enc.writeBit(128, 0);
        enc.writeBit(128, 0);
        // segmentation_enabled = 0
        enc.writeBit(128, 0);
        // filter_type = 0, loop_filter_level = 0 (6 bits), sharpness_level = 0 (3 bits)
        enc.writeBit(128, 0);
        enc.writeLiteral(0, 6);
        enc.writeLiteral(0, 3);
        // mode_ref_lf_delta_enabled = 0
        enc.writeBit(128, 0);
        // log2_nbr_of_dct_partitions = 0
        enc.writeLiteral(0, 2);
        // y_ac_qi = 40 (7 bits), 5 quant delta flags = 0
        enc.writeLiteral(40, 7);
        for (int i = 0; i < 5; i++) enc.writeBit(128, 0);
        // refresh_entropy_probs = 0
        enc.writeBit(128, 0);
        // token_prob_update: 4 * 8 * 3 * 11 bits all 0 (no update)
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 8; j++) {
                for (int k = 0; k < 3; k++) {
                    for (int l = 0; l < 11; l++) {
                        enc.writeBit(VP8_COEFF_UPDATE_PROBS[i][j][k][l], 0);
                    }
                }
            }
        }
        // mb_no_skip_coeff = 1, prob_skip_false = 128
        enc.writeBit(128, 1);
        enc.writeLiteral(128, 8);

        int mbCols = (width + 15) / 16;
        int mbRows = (height + 15) / 16;
        for (int r = 0; r < mbRows; r++) {
            for (int c = 0; c < mbCols; c++) {
                // mb_skip_coeff = 1 (with prob_skip_false = 128) -> skips DCT residuals
                enc.writeBit(128, 1);
                // kf_ymode = DC_PRED (tree first node prob 145, bit 0)
                enc.writeBit(145, 0);
                // uv_mode = DC_PRED (tree first node prob 142, bit 0)
                enc.writeBit(142, 0);
            }
        }
        byte[] part0 = enc.finish();
        byte[] part1 = new byte[] { 0x00 }; // empty residual partition

        int firstPartSize = part0.length;
        int frameTag = (0) | (0 << 1) | (1 << 4) | (firstPartSize << 5);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(frameTag & 0xFF);
        out.write((frameTag >> 8) & 0xFF);
        out.write((frameTag >> 16) & 0xFF);
        // Keyframe 7-byte header
        out.write(0x9d);
        out.write(0x01);
        out.write(0x2a);
        out.write(width & 0xFF);
        out.write((width >> 8) & 0x3F);
        out.write(height & 0xFF);
        out.write((height >> 8) & 0x3F);
        out.writeBytes(part0);
        out.writeBytes(part1);
        return out.toByteArray();
    }

    private static byte[] wrapVp8InWebm(int width, int height, byte[] vp8Frame, int durationMs) throws IOException {
        // Build EBML Header
        ByteArrayOutputStream ebmlBody = new ByteArrayOutputStream();
        writeElement(ebmlBody, 0x4286, new byte[] { 1 }); // EBMLVersion
        writeElement(ebmlBody, 0x42F7, new byte[] { 1 }); // EBMLReadVersion
        writeElement(ebmlBody, 0x42F2, new byte[] { 4 }); // EBMLMaxIDLength
        writeElement(ebmlBody, 0x42F3, new byte[] { 8 }); // EBMLMaxSizeLength
        writeElement(ebmlBody, 0x4282, "webm".getBytes(StandardCharsets.US_ASCII)); // DocType
        writeElement(ebmlBody, 0x4287, new byte[] { 2 }); // DocTypeVersion
        writeElement(ebmlBody, 0x4285, new byte[] { 2 }); // DocTypeReadVersion

        // Segment Info
        ByteArrayOutputStream infoBody = new ByteArrayOutputStream();
        writeElement(infoBody, 0x2AD7B1, uintBytes(1_000_000, 3)); // TimecodeScale = 1ms
        writeElement(infoBody, 0x4489, float64Bytes((double) durationMs)); // Duration
        writeElement(infoBody, 0x4D80, "TheRealBook".getBytes(StandardCharsets.US_ASCII)); // MuxingApp
        writeElement(infoBody, 0x5741, "TheRealBook".getBytes(StandardCharsets.US_ASCII)); // WritingApp

        // Video Pixel Info
        ByteArrayOutputStream videoBody = new ByteArrayOutputStream();
        writeElement(videoBody, 0xB0, uintBytes(width, 2));
        writeElement(videoBody, 0xBA, uintBytes(height, 2));

        // TrackEntry
        ByteArrayOutputStream trackEntryBody = new ByteArrayOutputStream();
        writeElement(trackEntryBody, 0xD7, new byte[] { 1 }); // TrackNumber
        writeElement(trackEntryBody, 0x73C5, new byte[] { 1 }); // TrackUID
        writeElement(trackEntryBody, 0x83, new byte[] { 1 }); // TrackType = video
        writeElement(trackEntryBody, 0x86, "V_VP8".getBytes(StandardCharsets.US_ASCII)); // CodecID
        writeElement(trackEntryBody, 0xE0, videoBody.toByteArray());

        // Tracks
        ByteArrayOutputStream tracksBody = new ByteArrayOutputStream();
        writeElement(tracksBody, 0xAE, trackEntryBody.toByteArray());

        // Cluster with multiple SimpleBlocks spanning durationMs (0ms, 1000ms, 2000ms, 3000ms, 3900ms)
        ByteArrayOutputStream clusterBody = new ByteArrayOutputStream();
        writeElement(clusterBody, 0xE7, new byte[] { 0 }); // Timecode = 0
        int[] timestamps = { 0, 1000, 2000, 3000, 3900 };
        for (int ts : timestamps) {
            ByteArrayOutputStream block = new ByteArrayOutputStream();
            block.write(0x81); // track number 1 (VINT)
            block.write((ts >> 8) & 0xFF);
            block.write(ts & 0xFF);
            block.write(0x80); // keyframe flag
            block.writeBytes(vp8Frame);
            writeElement(clusterBody, 0xA3, block.toByteArray());
        }

        // Segment
        ByteArrayOutputStream segmentBody = new ByteArrayOutputStream();
        writeElement(segmentBody, 0x1549A966, infoBody.toByteArray());
        writeElement(segmentBody, 0x1654AE6B, tracksBody.toByteArray());
        writeElement(segmentBody, 0x1F43B675, clusterBody.toByteArray());

        ByteArrayOutputStream file = new ByteArrayOutputStream();
        writeElement(file, 0x1A45DFA3, ebmlBody.toByteArray());
        writeElement(file, 0x18538067, segmentBody.toByteArray());
        return file.toByteArray();
    }

    private static void writeElement(ByteArrayOutputStream out, int id, byte[] data) throws IOException {
        if (id <= 0xFF) {
            out.write(id);
        } else if (id <= 0xFFFF) {
            out.write((id >> 8) & 0xFF);
            out.write(id & 0xFF);
        } else if (id <= 0xFFFFFF) {
            out.write((id >> 16) & 0xFF);
            out.write((id >> 8) & 0xFF);
            out.write(id & 0xFF);
        } else {
            out.write((id >> 24) & 0xFF);
            out.write((id >> 16) & 0xFF);
            out.write((id >> 8) & 0xFF);
            out.write(id & 0xFF);
        }
        writeVintSize(out, data.length);
        out.write(data);
    }

    private static void writeVintSize(ByteArrayOutputStream out, int size) {
        if (size < 127) {
            out.write(0x80 | size);
        } else if (size < 16383) {
            out.write(0x40 | ((size >> 8) & 0x3F));
            out.write(size & 0xFF);
        } else {
            out.write(0x10 | ((size >> 24) & 0x0F));
            out.write((size >> 16) & 0xFF);
            out.write((size >> 8) & 0xFF);
            out.write(size & 0xFF);
        }
    }

    private static byte[] uintBytes(int val, int len) {
        byte[] b = new byte[len];
        for (int i = len - 1; i >= 0; i--) {
            b[i] = (byte) (val & 0xFF);
            val >>= 8;
        }
        return b;
    }

    private static byte[] float64Bytes(double d) {
        long bits = Double.doubleToRawLongBits(d);
        byte[] b = new byte[8];
        for (int i = 7; i >= 0; i--) {
            b[i] = (byte) (bits & 0xFF);
            bits >>= 8;
        }
        return b;
    }

    private static final class BoolEncoder {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private int bottom = 0;
        private int range = 255;
        private int bitCount = 24;

        void writeBit(int prob, int bit) {
            int split = 1 + (((range - 1) * prob) >> 8);
            if (bit != 0) {
                bottom += split;
                range -= split;
            } else {
                range = split;
            }
            while (range < 128) {
                range <<= 1;
                if ((bottom & (1 << 31)) != 0) {
                    addOneToOutput();
                }
                bottom <<= 1;
                if (--bitCount == 0) {
                    out.write((bottom >>> 24) & 0xFF);
                    bottom &= 0x00FFFFFF;
                    bitCount = 8;
                }
            }
        }

        void writeLiteral(int val, int bits) {
            for (int i = bits - 1; i >= 0; i--) {
                writeBit(128, (val >> i) & 1);
            }
        }

        private void addOneToOutput() {
            byte[] buf = out.toByteArray();
            int idx = buf.length - 1;
            while (idx >= 0 && (buf[idx] & 0xFF) == 255) {
                buf[idx] = 0;
                idx--;
            }
            if (idx >= 0) {
                buf[idx] = (byte) ((buf[idx] & 0xFF) + 1);
            }
            out.reset();
            out.writeBytes(buf);
        }

        byte[] finish() {
            for (int i = 0; i < 32; i++) {
                writeBit(128, 0);
            }
            return out.toByteArray();
        }
    }

    private static final class ExactVp8Tables {
        static final int[][][][] COEFF_UPDATE_PROBS = build();

        private static int[][][][] build() {
            int[][][][] t = new int[4][8][3][11];
            int[][][][] src = {
                { // block type 0
                    { {255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {176,246,255,255,255,255,255,255,255,255,255},{223,241,252,255,255,255,255,255,255,255,255},{249,253,253,255,255,255,255,255,255,255,255} },
                    { {255,244,252,255,255,255,255,255,255,255,255},{234,254,254,255,255,255,255,255,255,255,255},{253,255,255,255,255,255,255,255,255,255,255} },
                    { {255,246,254,255,255,255,255,255,255,255,255},{239,253,254,255,255,255,255,255,255,255,255},{254,255,254,255,255,255,255,255,255,255,255} },
                    { {255,248,254,255,255,255,255,255,255,255,255},{251,255,254,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,253,254,255,255,255,255,255,255,255,255},{251,254,254,255,255,255,255,255,255,255,255},{254,255,254,255,255,255,255,255,255,255,255} },
                    { {255,254,253,255,254,255,255,255,255,255,255},{250,255,254,255,254,255,255,255,255,255,255},{254,255,255,255,255,255,255,255,255,255,255} },
                    { {255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} }
                },
                { // block type 1
                    { {217,255,255,255,255,255,255,255,255,255,255},{225,252,241,253,255,255,254,255,255,255,255},{234,250,241,250,253,255,253,254,255,255,255} },
                    { {255,254,255,255,255,255,255,255,255,255,255},{223,254,254,255,255,255,255,255,255,255,255},{238,253,254,254,255,255,255,255,255,255,255} },
                    { {255,248,254,255,255,255,255,255,255,255,255},{249,254,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,253,255,255,255,255,255,255,255,255,255},{247,254,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,253,254,255,255,255,255,255,255,255,255},{252,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,254,254,255,255,255,255,255,255,255,255},{253,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,254,253,255,255,255,255,255,255,255,255},{250,255,255,255,255,255,255,255,255,255,255},{254,255,255,255,255,255,255,255,255,255,255} },
                    { {255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} }
                },
                { // block type 2
                    { {186,251,250,255,255,255,255,255,255,255,255},{234,251,244,254,255,255,255,255,255,255,255},{251,251,243,253,254,255,254,255,255,255,255} },
                    { {255,253,254,255,255,255,255,255,255,255,255},{236,253,254,255,255,255,255,255,255,255,255},{251,253,253,255,254,255,255,255,255,255,255} },
                    { {255,254,254,255,255,255,255,255,255,255,255},{254,254,254,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,254,255,255,255,255,255,255,255,255,255},{254,254,255,255,255,255,255,255,255,255,255},{254,255,255,255,255,255,255,255,255,255,255} },
                    { {255,255,255,255,255,255,255,255,255,255,255},{254,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} }
                },
                { // block type 3
                    { {248,255,255,255,255,255,255,255,255,255,255},{250,254,252,254,255,255,255,255,255,255,255},{248,254,249,253,255,255,255,255,255,255,255} },
                    { {255,253,253,255,255,255,255,255,255,255,255},{246,253,253,255,255,255,255,255,255,255,255},{252,254,251,254,254,255,255,255,255,255,255} },
                    { {255,254,252,255,255,255,255,255,255,255,255},{248,254,253,255,255,255,255,255,255,255,255},{253,255,254,254,255,255,255,255,255,255,255} },
                    { {255,251,254,255,255,255,255,255,255,255,255},{245,251,254,255,255,255,255,255,255,255,255},{253,253,254,255,255,255,255,255,255,255,255} },
                    { {255,251,253,255,255,255,255,255,255,255,255},{252,253,254,255,255,255,255,255,255,255,255},{255,254,255,255,255,255,255,255,255,255,255} },
                    { {255,252,255,255,255,255,255,255,255,255,255},{249,255,254,255,255,255,255,255,255,255,255},{255,255,254,255,255,255,255,255,255,255,255} },
                    { {255,255,253,255,255,255,255,255,255,255,255},{250,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} },
                    { {255,255,255,255,255,255,255,255,255,255,255},{254,255,255,255,255,255,255,255,255,255,255},{255,255,255,255,255,255,255,255,255,255,255} }
                }
            };
            for (int i = 0; i < 4; i++)
                for (int j = 0; j < 8; j++)
                    for (int k = 0; k < 3; k++)
                        System.arraycopy(src[i][j][k], 0, t[i][j][k], 0, 11);
            return t;
        }
    }
}
