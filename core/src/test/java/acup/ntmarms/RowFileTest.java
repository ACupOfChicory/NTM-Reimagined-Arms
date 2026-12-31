package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RowFileTest {
    private static final List<String> THINGS = List.of("a:one", "a:two", "b:three"), OTHER = List.of("a:one", "a:two", "c:four");
    private static final byte[] PICTURE = {1, 2, 3};

    @AfterEach
    void shut() {
        RowFile.close();
    }

    private static byte[] sealed() throws Exception {
        var zipped = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(zipped)) {
            zip.putNextEntry(new ZipEntry("rows.tsv"));
            zip.write("row\tx\tName\ta:gun\t20\t8\nlevel\tx\t-\tt:0.png\t20\t1\t2\t0\t1.25\nlevel\tx\ta:thing\tt:1.png\t15\t0.6\t4\t1\t2\nshot\tx_0\tr\nby\ten_us\tOf %s\nat\ten_us\t%s there: %k\n".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("t:0.png"));
            zip.write(PICTURE);
        }
        byte[] salt = new byte[16], one = new byte[32];
        int rounds = 10;
        one[5] = 7;
        byte[] body = sealed(one, zipped.toByteArray());
        ByteBuffer out = ByteBuffer.allocate(16 + 4 + 1 + 3 * 60 + body.length).put(salt).putInt(rounds).put((byte) 3);
        out.put(sealed(group(salt, rounds, THINGS), one)).put(new byte[60]).put(sealed(group(salt, rounds, OTHER), one));
        return out.put(body).array();
    }

    private static byte[] group(byte[] salt, int rounds, List<String> things) throws Exception {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(String.join("\n", things).toCharArray(), salt, rounds, 256)).getEncoded();
    }

    private static byte[] sealed(byte[] key, byte[] what) throws Exception {
        byte[] iv = new byte[12];
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] body = c.doFinal(what);
        return ByteBuffer.allocate(12 + body.length).put(iv).put(body).array();
    }

    @Test
    void aTextIsReadWithItsThingsAlone() throws Exception {
        byte[] salt = new byte[16], body = sealed(group(salt, 10, THINGS), "en_us\tOne.\nru_ru\tРаз.\nen_us\tTwo.\n".getBytes(StandardCharsets.UTF_8));
        byte[] seal = ByteBuffer.allocate(21 + body.length).put(salt).putInt(10).put((byte) 0).put(body).array();
        assertEquals(java.util.Map.of("en_us", List.of("One.", "Two."), "ru_ru", List.of("Раз.")), RowText.of(seal, List.of("b:three", "a:one", "a:two")));
        assertEquals(java.util.Map.of(), RowText.of(seal, OTHER));
    }

    @Test
    void onlyItsOwnThingsOpenIt() throws Exception {
        byte[] seal = sealed();
        assertNull(RowFile.key(seal, List.of("a:one", "a:two")));
        assertNull(RowFile.key(seal, List.of("a:one", "a:two", "b:three", "b:three")));
        byte[] key = RowFile.key(seal, List.of("b:three", "a:one", "a:two"));
        assertNotNull(key, "in any order");
        assertArrayEquals(key, RowFile.key(seal, OTHER), "the same key by either");
        assertNull(RowFile.key(seal, List.of("a:one", "a:two", "b:three", "c:four")));
        RowFile.Read read = RowFile.unsealed(seal, key);
        assertNotNull(read);
        RowFile.Row row = read.rows().get("x");
        assertEquals("Name", row.name());
        assertEquals(new RowFile.Level(1, "a:thing", "t:1.png", 15, 0.6F, 4, true, 2F), row.level(1));
        assertEquals("x_1", row.line(7));
        assertEquals(List.of("shot\tx_0\tr"), read.shots());
        assertEquals("Of %s", read.by().get("en_us"));
        assertEquals("%s there: %k", read.kept().get("en_us"));
        assertArrayEquals(PICTURE, read.pictures().get("t:0.png"));
        key[0]++;
        assertNull(RowFile.unsealed(seal, key));
    }

    @Test
    void theJarsAreShut() {
        assertTrue(RowFile.now().rows().isEmpty());
        assertNull(RowFile.key(List.of("minecraft:stick")));
        assertFalse(RowFile.open(new byte[32]));
        assertFalse(RowFile.open(new byte[0]));
        assertTrue(RowFile.now().rows().isEmpty());
        HurtNumbers numbers = HurtNumbers.get();
        assertSame(numbers, HurtNumbers.get(), "read once");
    }
}
