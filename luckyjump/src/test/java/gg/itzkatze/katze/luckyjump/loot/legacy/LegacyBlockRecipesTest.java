package gg.itzkatze.katze.luckyjump.loot.legacy;

import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyBlockRecipesTest {
    @TempDir Path data;

    @Test
    void importsTheExactNineGemConversionWithoutTreatingOrdinaryRecipesAsBlockDecrafting() throws Exception {
        Path folder = data.resolve(LegacyPackSource.DIRECTORY);
        Files.createDirectories(folder.resolve("config/recipes"));
        Files.createDirectories(folder.resolve("config/block_additions"));
        Files.createDirectories(folder.resolve("config/item_additions"));
        Files.writeString(folder.resolve("drops.txt"), "ID=lootplusplus:theta_block\n");
        Files.writeString(folder.resolve("config/block_additions/generic.txt"), "theta_block_____Theta Block_____rock\n");
        Files.writeString(folder.resolve("config/item_additions/generic_items.txt"), "theta_gem_____Theta Gem_____true\n");
        Files.writeString(folder.resolve("config/recipes/add_shapeless.txt"), """
                lootplusplus:theta_gem_____9_____0_____{}_____lootplusplus:theta_block_____0_____{}
                lootplusplus:theta_gem_____3_____0_____{}_____minecraft:netherite_block_____0_____{}
                """);
        Files.writeString(folder.resolve("config/recipes/add_shaped.txt"), """
                lootplusplus:theta_block_____1_____0_____{}_____mmm,mmm,mmm_____m_____lootplusplus:theta_gem_____0_____{}
                """);
        var source = LegacyPackSource.read(data, "");
        var book = LegacyBlockRecipes.read(source, LegacyCustomItems.read(source, Set.of()), (id, metadata) -> null);
        assertEquals(List.of(new LegacyBlockRecipes.Conversion("lootplusplus:theta_block", "lootplusplus:theta_gem", 9, true)), book.conversions());
    }

    @Test
    void importsTheDeclaredGearRecipesWithTheirOutputMetadata() throws Exception {
        Path folder = data.resolve(LegacyPackSource.DIRECTORY);
        Files.createDirectories(folder.resolve("config/recipes"));
        Files.createDirectories(folder.resolve("config/item_additions"));
        Files.writeString(folder.resolve("drops.txt"), "ID=lootplusplus:shade_sword\n");
        Files.writeString(folder.resolve("config/item_additions/generic_items.txt"), "shade_material_____Shade Material_____true\n");
        Files.writeString(folder.resolve("config/item_additions/swords.txt"), "shade_sword_____Shade Sword_____lootplusplus:shade_material\n");
        Files.writeString(folder.resolve("config/item_additions/helmets.txt"), "shade_helmet_____Shade Helmet_____lootplusplus:shade_material\n");
        Files.writeString(folder.resolve("config/recipes/add_shaped.txt"), """
                lootplusplus:shade_sword_____1_____0_____{ench:[{id:20,lvl:10}],display:{Name:"Ultimate Shade Sword",Lore:["Use it: wisely"]},Unbreakable:true}_____ g , g , s ,_____g_____lootplusplus:shade_material_____0_____{}_____s_____minecraft:stick_____0_____{}
                lootplusplus:shade_helmet_____1_____0_____{ench:[{id:0,lvl:10}]}_____ggg,g g_____g_____shade_material_____0_____{}
                lootplusplus:shade_material_____5_____0_____{}_____ , h , _____h_____lootplusplus:shade_helmet_____0_____{}
                lootplusplus:shade_material_____5_____0_____{}_____h  ,   ,   _____h_____lootplusplus:shade_helmet_____0_____{}
                lootplusplus:shade_material_____1_____0_____{}_____r_____r_____minecraft:redtsone_____0_____{}
                """);
        var source = LegacyPackSource.read(data, "");
        var book = LegacyBlockRecipes.read(source, LegacyCustomItems.read(source, Set.of()), (id, metadata) -> null);
        assertTrue(book.conversions().isEmpty());
        assertEquals(4, book.shaped().size());
        var sword = book.shaped().getFirst();
        assertEquals("lootplusplus:shade_sword", sword.result());
        assertEquals(List.of("g", "g", "s"), sword.rows());
        assertEquals(new LegacyBlockRecipes.Ingredient(Material.NETHERITE_INGOT, "lootplusplus:shade_material"), sword.ingredients().get('g'));
        assertEquals(new LegacyBlockRecipes.Ingredient(Material.STICK, ""), sword.ingredients().get('s'));
        assertEquals("Ultimate Shade Sword", sword.metadata().name());
        assertEquals(List.of("Use it: wisely"), sword.metadata().lore());
        assertEquals(List.of(new LegacyItemMetadata.Enchant("fire_aspect", 10)), sword.metadata().enchants());
        assertTrue(sword.metadata().unbreakable());
        assertEquals(sword.ingredients().get('g'), book.shaped().get(1).ingredients().get('g'));
        assertEquals(List.of("h"), book.shaped().get(2).rows());
        assertEquals(Material.REDSTONE, book.shaped().getLast().ingredients().get('r').material());
    }

    @Test
    void matchesTheCustomMaterialIdWhenSeveralItemsShareTheSameVanillaCarrier() {
        var ingredient = new LegacyBlockRecipes.Ingredient(Material.NETHERITE_INGOT, "lootplusplus:shade_material");
        assertTrue(ingredient.matches(ingot("lootplusplus:shade_material")));
        assertFalse(ingredient.matches(ingot("lootplusplus:ghost_shade_material")));
        assertFalse(ingredient.matches(ingot(null)));
    }

    private static ItemStack ingot(String id) {
        return new ItemStack() {
            @Override public Material getType() {return Material.NETHERITE_INGOT;}
            @Override public boolean isEmpty() {return false;}
            @Override public PersistentDataContainerView getPersistentDataContainer() {
                return (PersistentDataContainerView) Proxy.newProxyInstance(PersistentDataContainerView.class.getClassLoader(),
                        new Class<?>[]{PersistentDataContainerView.class}, (proxy, method, args) -> id);
            }
        };
    }
}
