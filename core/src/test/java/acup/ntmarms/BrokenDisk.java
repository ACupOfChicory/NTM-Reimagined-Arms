package acup.ntmarms;

import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.AccessMode;
import java.nio.file.CopyOption;
import java.nio.file.DirectoryStream;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.StandardOpenOption;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import java.util.Map;
import java.util.Set;

/** A folder of the real disk that takes only so many bytes more and then fails, as a full one does: for the settings files' tests. */
final class BrokenDisk extends FileSystemProvider {
    private final FileSystem fs = new Fs();
    /** the bytes that still go in */
    long left = Long.MAX_VALUE;

    /** the real path, on this disk */
    Path on(Path real) {
        return (Path) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Path.class, Real.class}, (o, m, a) -> {
            switch (m.getName()) {
                case "real": return real;
                case "getFileSystem": return fs;
                case "hashCode": return real.hashCode();
                case "equals": return a[0] instanceof Real r && r.real().equals(real);
                default:
            }
            Object[] args = a == null ? null : a.clone();
            if (args != null) for (int i = 0; i < args.length; i++) if (args[i] instanceof Path p) args[i] = real(p);
            Object got;
            try {
                got = m.invoke(real, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw e.getCause();
            }
            return got instanceof Path p ? on(p) : got;
        });
    }

    interface Real {
        Path real();
    }

    static Path real(Path p) {
        return p instanceof Real r ? r.real() : p;
    }

    private static FileSystemProvider disk() {
        return java.nio.file.FileSystems.getDefault().provider();
    }

    @Override
    public SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options, FileAttribute<?>... attrs) throws IOException {
        SeekableByteChannel c = disk().newByteChannel(real(path), options, attrs);
        if (!options.contains(StandardOpenOption.WRITE)) return c;
        return new SeekableByteChannel() {
            @Override
            public int write(ByteBuffer src) throws IOException {
                int n = (int) Math.min(left, src.remaining());
                left -= n;
                ByteBuffer part = src.duplicate();
                part.limit(part.position() + n);
                while (part.hasRemaining()) c.write(part);
                if (n < src.remaining()) throw new IOException("no space left on the test's disk");
                src.position(src.limit());
                return n;
            }

            @Override public int read(ByteBuffer dst) throws IOException { return c.read(dst); }
            @Override public long position() throws IOException { return c.position(); }
            @Override public SeekableByteChannel position(long at) throws IOException { c.position(at); return this; }
            @Override public long size() throws IOException { return c.size(); }
            @Override public SeekableByteChannel truncate(long size) throws IOException { c.truncate(size); return this; }
            @Override public boolean isOpen() { return c.isOpen(); }
            @Override public void close() throws IOException { c.close(); }
        };
    }

    @Override public String getScheme() { return "broken"; }
    @Override public FileSystem newFileSystem(URI uri, Map<String, ?> env) { throw new UnsupportedOperationException(); }
    @Override public FileSystem getFileSystem(URI uri) { throw new UnsupportedOperationException(); }
    @Override public Path getPath(URI uri) { throw new UnsupportedOperationException(); }
    @Override public DirectoryStream<Path> newDirectoryStream(Path dir, DirectoryStream.Filter<? super Path> filter) throws IOException { return disk().newDirectoryStream(real(dir), filter); }
    @Override public void createDirectory(Path dir, FileAttribute<?>... attrs) throws IOException { disk().createDirectory(real(dir), attrs); }
    @Override public void delete(Path path) throws IOException { disk().delete(real(path)); }
    @Override public void copy(Path from, Path to, CopyOption... options) throws IOException { disk().copy(real(from), real(to), options); }
    @Override public void move(Path from, Path to, CopyOption... options) throws IOException { disk().move(real(from), real(to), options); }
    @Override public boolean isSameFile(Path a, Path b) throws IOException { return disk().isSameFile(real(a), real(b)); }
    @Override public boolean isHidden(Path path) throws IOException { return disk().isHidden(real(path)); }
    @Override public FileStore getFileStore(Path path) throws IOException { return disk().getFileStore(real(path)); }
    @Override public void checkAccess(Path path, AccessMode... modes) throws IOException { disk().checkAccess(real(path), modes); }
    @Override public <V extends FileAttributeView> V getFileAttributeView(Path path, Class<V> type, LinkOption... options) { return disk().getFileAttributeView(real(path), type, options); }
    @Override public <A extends BasicFileAttributes> A readAttributes(Path path, Class<A> type, LinkOption... options) throws IOException { return disk().readAttributes(real(path), type, options); }
    @Override public Map<String, Object> readAttributes(Path path, String attributes, LinkOption... options) throws IOException { return disk().readAttributes(real(path), attributes, options); }
    @Override public void setAttribute(Path path, String attribute, Object value, LinkOption... options) throws IOException { disk().setAttribute(real(path), attribute, value, options); }

    private final class Fs extends FileSystem {
        @Override public FileSystemProvider provider() { return BrokenDisk.this; }
        @Override public void close() {}
        @Override public boolean isOpen() { return true; }
        @Override public boolean isReadOnly() { return false; }
        @Override public String getSeparator() { return "/"; }
        @Override public Iterable<Path> getRootDirectories() { throw new UnsupportedOperationException(); }
        @Override public Iterable<FileStore> getFileStores() { throw new UnsupportedOperationException(); }
        @Override public Set<String> supportedFileAttributeViews() { return Set.of("basic"); }
        @Override public Path getPath(String first, String... more) { throw new UnsupportedOperationException(); }
        @Override public PathMatcher getPathMatcher(String pattern) { throw new UnsupportedOperationException(); }
        @Override public UserPrincipalLookupService getUserPrincipalLookupService() { throw new UnsupportedOperationException(); }
        @Override public WatchService newWatchService() { throw new UnsupportedOperationException(); }
    }
}
