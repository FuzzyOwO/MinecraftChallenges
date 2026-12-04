package gg.itzkatze.katze.schematic;

import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.junit.jupiter.api.Test;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class SpongeSchematicTest {
    private InputStream fixture(int size, byte[] data) throws IOException {
        CompoundBinaryTag root = CompoundBinaryTag.builder().putInt("Version", 2).putInt("DataVersion", 5023)
                .putShort("Width", (short) size).putShort("Height", (short) size).putShort("Length", (short) size)
                .put("Palette", CompoundBinaryTag.builder().putInt("minecraft:stone", 0).build())
                .putByteArray("BlockData", data).build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryTagIO.writer().write(root, out, BinaryTagIO.Compression.GZIP);
        return new ByteArrayInputStream(out.toByteArray());
    }
    @Test void preservesContainerDataInIndividualEntityPart() throws Exception {
        net.kyori.adventure.nbt.ListBinaryTag entities = net.kyori.adventure.nbt.ListBinaryTag.builder(net.kyori.adventure.nbt.BinaryTagTypes.COMPOUND)
                .add(CompoundBinaryTag.builder().putString("Id", "minecraft:chest").putIntArray("Pos", new int[]{0,0,0})
                        .putString("CustomName", "example").build()).build();
        CompoundBinaryTag root = CompoundBinaryTag.builder().putInt("Version", 2).putInt("DataVersion", 5023)
                .putShort("Width", (short) 1).putShort("Height", (short) 1).putShort("Length", (short) 1)
                .put("Palette", CompoundBinaryTag.builder().putInt("minecraft:chest", 0).build())
                .putByteArray("BlockData", new byte[]{0}).put("BlockEntities", entities).build();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        BinaryTagIO.writer().write(root, bytes, BinaryTagIO.Compression.GZIP);
        SpongeSchematic schematic = SpongeSchematic.read(new ByteArrayInputStream(bytes.toByteArray()));
        SpongeSchematic.EntityPart part = schematic.blockEntityParts().getFirst();
        CompoundBinaryTag structure = BinaryTagIO.reader(100000).read(new ByteArrayInputStream(part.nbt()), BinaryTagIO.Compression.GZIP);
        assertEquals("example", structure.getList("blocks").getCompound(0).getCompound("nbt").getString("CustomName"));
        assertEquals("minecraft:chest", structure.getList("blocks").getCompound(0).getCompound("nbt").getString("id"));
    }    @Test void acceptsSmallSchematicAndRejectsTruncatedData() throws Exception {
        SpongeSchematic schematic = SpongeSchematic.read(fixture(1, new byte[]{0}));
        assertEquals("minecraft:stone", schematic.block(0, 0, 0));
        assertEquals(1, schematic.parts().size());
        assertThrows(IOException.class, () -> SpongeSchematic.read(fixture(2, new byte[]{0})));
    }
}
