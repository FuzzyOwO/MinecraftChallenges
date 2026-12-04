package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyLuckyBlockParserTest {

    @TempDir Path pack;

    @Test
    void parsesContinuedGroupsWithoutSplittingLegacyValues() throws IOException {
        Files.writeString(pack.resolve("drops.txt"), """
                / A legacy reward
                group(ID=apple,amount=#rand(2,5);\\
                group:1:(type=command,ID="say @a \\"hi;there\\"";type=nothing);\\
                ID=iron_sword,NBTTag=(display=(Name="Old sword",Lore=["a,b"])))@chance=0.5@luck=-2
                ID=apple
                ID=apple
                """);
        Files.writeString(pack.resolve("bow_drops.txt"), "type=entity,ID=Arrow,pos=#bowPos\n");

        var catalog = LegacyLuckyBlockParser.parse(pack);
        assertTrue(catalog.issues().isEmpty());
        var outcomes = catalog.tables().get("drops.txt");
        assertEquals(List.of("drops.txt:2", "drops.txt:5", "drops.txt:6"),
                outcomes.stream().map(LegacyLuckyBlockParser.Drop::id).toList());
        var drop = outcomes.getFirst();
        assertEquals(4, drop.lastLine());
        assertEquals(new BigDecimal("0.5"), drop.chance());
        assertEquals(-2, drop.luck());
        assertEquals("group", drop.action().type());
        var actions = drop.action().children();
        assertEquals("item", actions.getFirst().type());
        assertEquals("#rand(2,5)", actions.getFirst().fields().get("amount"));
        assertEquals("1", actions.get(1).fields().get("modifier"));
        assertEquals("say @a \"hi;there\"", actions.get(1).children().getFirst().fields().get("ID"));
        assertEquals("(display=(Name=\"Old sword\",Lore=[\"a,b\"]))", actions.get(2).fields().get("NBTTag"));
        assertEquals("Arrow", catalog.tables().get("bow_drops.txt").getFirst().action().fields().get("ID"));
    }

    @Test
    void recoversOldQuotingAndUnwrappedActionSequences() throws IOException {
        Files.writeString(pack.resolve("drops.txt"), """
                group(type=command,ID=\\"/fill ~ ~ ~ ~ ~80 ~ air\\",delay=0.1;ID=apple)@luck=2
                type=item,ID=emerald;type=message,ID="A reward")@chanche=0.5
                group(ID="minecraft:apple,NBTTag=(display=(Name="Fruit"));type=nothing)
                """);
        var catalog = LegacyLuckyBlockParser.parse(pack);
        assertTrue(catalog.issues().isEmpty(), catalog.issues().toString());
        var drops = catalog.tables().get("drops.txt");
        assertEquals("/fill ~ ~ ~ ~ ~80 ~ air", drops.getFirst().action().children().getFirst().fields().get("ID"));
        assertEquals(new BigDecimal("0.5"), drops.get(1).chance());
        assertEquals("minecraft:apple", drops.getLast().action().children().getFirst().fields().get("ID"));
    }

    @Test
    void readsLegacyEncodingAndReportsBadEntriesWithoutLosingTheNextDrop() throws IOException {
        Files.writeString(pack.resolve("drops.txt"), """
                ID=iron_sword,NBTTag=(display=(Name="§6Gold"))@chance=0.5luck=2
                ID=apple,amount=#rand(2,5
                ID=diamond@luck=1
                """, Charset.forName("windows-1252"));

        var catalog = LegacyLuckyBlockParser.parse(pack);
        var outcomes = catalog.tables().get("drops.txt");
        assertEquals(2, outcomes.size());
        assertEquals(2, outcomes.getFirst().luck());
        assertEquals(new BigDecimal("0.5"), outcomes.getFirst().chance());
        assertTrue(outcomes.getFirst().action().fields().get("NBTTag").contains("§6Gold"));
        assertEquals("diamond", outcomes.getLast().action().fields().get("ID"));
        assertEquals(1, catalog.issues().size());
        assertEquals(2, catalog.issues().getFirst().line());
        assertEquals("ID=apple,amount=#rand(2,5", catalog.issues().getFirst().source());
    }
}
