package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;

public class VectorXmlTest {
    private static VectorXml.Spec spec() {
        VectorXml.Spec s = new VectorXml.Spec();
        VectorXml.PathSpec a = new VectorXml.PathSpec();
        a.d = "M3,3L17,3L17,17Z";
        a.s = 1.6f;
        VectorXml.PathSpec b = new VectorXml.PathSpec();
        b.d = "M1,1L2,2Z";
        b.a = 0.3f;
        s.paths.add(a);
        s.paths.add(b);
        return s;
    }

    /** Walks the binary XML the way the framework's parser does: every chunk's size must land exactly on the next one. */
    @Test
    public void everyChunkSizeLandsOnTheNextAndAttributesAreInIdOrder() {
        for (String fill : new String[]{"@0x7f0601fa", "#ff000000", "#00ff00"}) {
            ByteBuffer b = ByteBuffer.wrap(VectorXml.build(spec(), fill)).order(ByteOrder.LITTLE_ENDIAN);
            assertEquals(0x0003, b.getShort(0));
            assertEquals(b.capacity(), b.getInt(4));
            int pos = 8;
            int tags = 0;
            int[] ids = null;
            while (pos < b.capacity()) {
                int type = b.getShort(pos) & 0xFFFF;
                int size = b.getInt(pos + 4);
                assertTrue("chunk size at " + pos, size >= 8 && size % 4 == 0 && pos + size <= b.capacity());
                if (type == 0x0180) {
                    ids = new int[(size - 8) / 4];
                    for (int i = 0; i < ids.length; i++) {
                        ids[i] = b.getInt(pos + 8 + 4 * i);
                    }
                } else if (type == 0x0102) {
                    tags++;
                    int count = b.getShort(pos + 28) & 0xFFFF;
                    assertEquals(36 + 20 * count, size);
                    int last = 0;
                    for (int i = 0; i < count; i++) {
                        int name = b.getInt(pos + 36 + 20 * i + 4);
                        assertTrue("attribute " + i + " in id order", ids[name] > last);
                        last = ids[name];
                    }
                }
                pos += size;
            }
            assertEquals(pos, b.capacity());
            assertEquals(3, tags); // vector + two paths
        }
    }

    @Test
    public void aFillMustBeAResourceReferenceOrAColour() {
        assertTrue(VectorXml.validFill("@0x7f0601fa"));
        assertTrue(VectorXml.validFill("#ff000000"));
        assertTrue(!VectorXml.validFill("@color/x"));
        assertTrue(!VectorXml.validFill(null));
    }

    /** Every vector the material3e pack ships composes into the SystemUI table as a file entry the writer points at. */
    @Test
    public void theMaterial3ePackGlyphsComposeIntoFileEntriesOfTheSystemUiTable() throws IOException {
        StyleTable ui = TestTables.systemui();
        int files = 0;
        for (StyleTable.Entry e : ui.entries) {
            if (e.isVector()) {
                files++;
                assertTrue(e.name, e.xml != null && e.xml.length > 100 && e.file.endsWith(e.name + ".xml"));
            }
        }
        assertEquals(27, files);
        byte[] arsc = ArscWriter.build(ui, java.util.Set.of("shapes"), java.util.Set.of("statusicons"));
        String text = new String(arsc, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertTrue(text.contains("res/drawable/ht_stat_sys_wifi_signal_3.xml"));
        Path out = Path.of("build", "ht-vector-sample.xml");
        Files.write(out, VectorXml.build(TestTables.pack("material3e").vectors.get("signal.2"), "@0x7f0601fa"));
        assertTrue(Files.size(out) > 0);
    }
}
