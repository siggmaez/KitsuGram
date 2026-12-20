package app.kitsugram.update;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Random;
import java.util.zip.DeflaterOutputStream;

class PatchApplierTest {

    private static void le16(ByteArrayOutputStream o, int v) { o.write(v); o.write(v >> 8); }
    private static void le32(ByteArrayOutputStream o, long v) { for (int i = 0; i < 4; i++) o.write((int) (v >> (8 * i))); }
    private static void le64(ByteArrayOutputStream o, long v) { for (int i = 0; i < 8; i++) o.write((int) (v >> (8 * i))); }

    /** builds a patch by hand: copy the first half of old, insert text, copy the rest of old */
    private static byte[] makePatch(byte[] old, byte[] insert, byte[] expectedNew, byte[] oldShaOverride) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] oldSha = oldShaOverride != null ? oldShaOverride : md.digest(old);
        byte[] newSha = md.digest(expectedNew);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write("KGPATCH1".getBytes());
        o.write(1);
        byte[] f = "1".getBytes(), t = "2".getBytes();
        le16(o, f.length); o.write(f);
        le16(o, t.length); o.write(t);
        o.write(oldSha);
        o.write(newSha);
        le64(o, old.length);
        le64(o, expectedNew.length);
        le16(o, 0); // no signature (tests pass no key)
        ByteArrayOutputStream ops = new ByteArrayOutputStream();
        int half = old.length / 2;
        ops.write(1); le64(ops, 0); le32(ops, half);
        ops.write(2); le32(ops, insert.length); ops.write(insert);
        ops.write(1); le64(ops, half); le32(ops, old.length - half);
        ops.write(0);
        DeflaterOutputStream d = new DeflaterOutputStream(o);
        d.write(ops.toByteArray());
        d.finish();
        return o.toByteArray();
    }

    @Test
    void appliesPatchAndChecksResult() throws Exception {
        byte[] old = new byte[100_000];
        new Random(1).nextBytes(old);
        byte[] insert = "HELLO KITSU".getBytes();
        int half = old.length / 2;
        byte[] expected = new byte[old.length + insert.length];
        System.arraycopy(old, 0, expected, 0, half);
        System.arraycopy(insert, 0, expected, half, insert.length);
        System.arraycopy(old, half, expected, half + insert.length, old.length - half);

        File dir = Files.createTempDirectory("kgpatch").toFile();
        File oldFile = new File(dir, "old.bin");
        Files.write(oldFile.toPath(), old);
        File out = new File(dir, "new.bin");
        byte[] patch = makePatch(old, insert, expected, null);
        PatchApplier.apply(new java.io.ByteArrayInputStream(patch), oldFile, out, PatchApplier.PLATFORM_ANDROID, null);
        assertArrayEquals(expected, Files.readAllBytes(out.toPath()));
    }

    @Test
    void rejectsPatchForAnotherOldFile() throws Exception {
        byte[] old = new byte[5000];
        new Random(2).nextBytes(old);
        byte[] expected = old.clone();
        File dir = Files.createTempDirectory("kgpatch").toFile();
        File oldFile = new File(dir, "old.bin");
        Files.write(oldFile.toPath(), old);
        byte[] patch = makePatch(old, new byte[0], expected, new byte[32]);
        assertThrows(IOException.class, () -> PatchApplier.apply(
                new java.io.ByteArrayInputStream(patch), oldFile, new File(dir, "new.bin"), PatchApplier.PLATFORM_ANDROID, null));
    }

    @Test
    void rejectsWrongPlatformAndGarbage() throws Exception {
        File dir = Files.createTempDirectory("kgpatch").toFile();
        File oldFile = new File(dir, "old.bin");
        Files.write(oldFile.toPath(), new byte[10]);
        assertThrows(IOException.class, () -> PatchApplier.apply(
                new java.io.ByteArrayInputStream("garbage garbage garbage".getBytes()), oldFile, new File(dir, "n"), 1, null));
    }
}
