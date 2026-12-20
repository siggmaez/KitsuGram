package app.kitsugram.update;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Arrays;
import java.util.zip.InflaterInputStream;

/**
 * Applies a KitsuGram patch (.tgapatch / .tgpcpatch, format KGPATCH1, see docs/PATCHES.md):
 * old file + patch = new file. The patch is checked against the old file's SHA-256, the new file
 * against its SHA-256 and, when a key is given, the release signature.
 */
public final class PatchApplier {
    private PatchApplier() {}

    public static final int PLATFORM_ANDROID = 1;
    public static final int PLATFORM_WINDOWS = 2;
    private static final byte[] MAGIC = "KGPATCH1".getBytes(StandardCharsets.US_ASCII);

    public static final class PatchException extends IOException {
        public PatchException(String message) {
            super(message);
        }
    }

    public static final class Info {
        public int platform;
        public String from;
        public String to;
        public byte[] oldSha;
        public byte[] newSha;
        public long oldSize;
        public long newSize;
        public byte[] signature;
    }

    private static int u16(DataInputStream in) throws IOException {
        int a = in.readUnsignedByte(), b = in.readUnsignedByte();
        return a | (b << 8);
    }

    private static long u32(DataInputStream in) throws IOException {
        long v = 0;
        for (int i = 0; i < 4; i++) {
            v |= ((long) in.readUnsignedByte()) << (8 * i);
        }
        return v;
    }

    private static long u64(DataInputStream in) throws IOException {
        long v = 0;
        for (int i = 0; i < 8; i++) {
            v |= ((long) in.readUnsignedByte()) << (8 * i);
        }
        return v;
    }

    private static String str(DataInputStream in) throws IOException {
        int len = u16(in);
        byte[] b = new byte[len];
        in.readFully(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    public static Info readHeader(DataInputStream in) throws IOException {
        byte[] magic = new byte[8];
        try {
            in.readFully(magic);
        } catch (EOFException e) {
            throw new PatchException("not a KitsuGram patch");
        }
        if (!Arrays.equals(magic, MAGIC)) {
            throw new PatchException("not a KitsuGram patch");
        }
        Info info = new Info();
        info.platform = in.readUnsignedByte();
        info.from = str(in);
        info.to = str(in);
        info.oldSha = new byte[32];
        info.newSha = new byte[32];
        in.readFully(info.oldSha);
        in.readFully(info.newSha);
        info.oldSize = u64(in);
        info.newSize = u64(in);
        int sigLen = u16(in);
        info.signature = new byte[sigLen];
        in.readFully(info.signature);
        return info;
    }

    public static byte[] sha256(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            return md.digest();
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    /**
     * @param patch     the patch stream
     * @param oldFile   the currently installed file (APK / exe)
     * @param out       where the new file is written
     * @param platform  PLATFORM_ANDROID or PLATFORM_WINDOWS
     * @param key       release public key, null only in tests
     */
    public static Info apply(InputStream patch, File oldFile, File out, int platform, PublicKey key)
            throws IOException, GeneralSecurityException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(patch, 1 << 16));
        Info info = readHeader(in);
        if (info.platform != platform) {
            throw new PatchException("patch is for another platform");
        }
        if (key != null) {
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(key);
            byte[] msg = new byte[MAGIC.length + 1 + 32];
            System.arraycopy(MAGIC, 0, msg, 0, MAGIC.length);
            msg[MAGIC.length] = (byte) info.platform;
            System.arraycopy(info.newSha, 0, msg, MAGIC.length + 1, 32);
            s.update(msg);
            if (!s.verify(info.signature)) {
                throw new PatchException("bad signature: the patch is not from the KitsuGram release key");
            }
        }
        if (oldFile.length() != info.oldSize || !Arrays.equals(sha256(oldFile), info.oldSha)) {
            throw new PatchException("the patch is not for the installed version (" + info.from + " -> " + info.to + ")");
        }
        File dir = out.getParentFile();
        if (dir != null) {
            dir.mkdirs();
        }
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        long written = 0;
        boolean ok = false;
        try (DataInputStream ops = new DataInputStream(new BufferedInputStream(new InflaterInputStream(in), 1 << 16));
             RandomAccessFile old = new RandomAccessFile(oldFile, "r");
             OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[1 << 16];
            while (true) {
                int type = ops.readUnsignedByte();
                if (type == 0) {
                    break;
                } else if (type == 1) {
                    long off = u64(ops);
                    long len = u32(ops);
                    if (off < 0 || len < 0 || off + len > info.oldSize || written + len > info.newSize) {
                        throw new PatchException("corrupt patch (copy)");
                    }
                    old.seek(off);
                    long left = len;
                    while (left > 0) {
                        int n = old.read(buf, 0, (int) Math.min(buf.length, left));
                        if (n <= 0) {
                            throw new PatchException("corrupt patch (short read)");
                        }
                        os.write(buf, 0, n);
                        md.update(buf, 0, n);
                        left -= n;
                    }
                    written += len;
                } else if (type == 2) {
                    long len = u32(ops);
                    if (len < 0 || written + len > info.newSize) {
                        throw new PatchException("corrupt patch (insert)");
                    }
                    long left = len;
                    while (left > 0) {
                        int n = ops.read(buf, 0, (int) Math.min(buf.length, left));
                        if (n <= 0) {
                            throw new PatchException("corrupt patch (short insert)");
                        }
                        os.write(buf, 0, n);
                        md.update(buf, 0, n);
                        left -= n;
                    }
                    written += len;
                } else {
                    throw new PatchException("corrupt patch (op " + type + ")");
                }
            }
            if (written != info.newSize || !Arrays.equals(md.digest(), info.newSha)) {
                throw new PatchException("the result does not match the expected checksum");
            }
            ok = true;
        } finally {
            if (!ok) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
            }
        }
        return info;
    }

    /** Command line helper for CI tests: PatchApplier OLD PATCH OUT [platform] */
    public static void main(String[] args) throws Exception {
        int platform = args.length > 3 ? Integer.parseInt(args[3]) : PLATFORM_ANDROID;
        try (InputStream in = new FileInputStream(args[1])) {
            String pub = System.getenv("KG_PUBKEY_B64");
            PublicKey key = pub == null ? null : java.security.KeyFactory.getInstance("EC").generatePublic(
                    new java.security.spec.X509EncodedKeySpec(java.util.Base64.getDecoder().decode(pub)));
            Info info = apply(in, new File(args[0]), new File(args[2]), platform, key);
            System.out.println("ok " + info.from + " -> " + info.to);
        }
    }
}
