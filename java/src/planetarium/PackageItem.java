package planetarium;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/** A package file and its manifest entry; its content hash is calculated at most once. */
public final class PackageItem {
    private final String name;
    private final String extension;
    private final Path path;
    private final ManifestReader.Entry entry;
    private String checksum;
    private RuntimeException checksumFailure;

    public PackageItem(String name, String extension, Path path, ManifestReader.Entry entry) {
        this.name = name; this.extension = extension; this.path = path; this.entry = entry;
    }

    public String name() { return name; }
    public String extension() { return extension; }
    public Path path() { return path; }
    public ManifestReader.Entry entry() { return entry; }

    public static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(dot).toLowerCase(Locale.ROOT) : "";
    }

    /** SHA-256 in lowercase; input is streamed in bounded chunks. */
    public synchronized String sha256() {
        if (checksum != null) return checksum;
        if (checksumFailure != null) throw checksumFailure;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(path)) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
            }
            checksum = HexFormat.of().formatHex(md.digest());
            return checksum;
        } catch (NoSuchAlgorithmException e) {
            checksumFailure = new IllegalStateException("SHA-256 недоступен в этой JVM", e);
            throw checksumFailure;
        } catch (IOException e) {
            checksumFailure = new UncheckedIOException(e);
            throw checksumFailure;
        }
    }
}
