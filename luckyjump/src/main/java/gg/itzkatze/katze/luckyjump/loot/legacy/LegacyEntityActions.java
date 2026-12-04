package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Sittable;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Firework;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.SplashPotion;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

public final class LegacyEntityActions {

    private static final Map<String, String> MOB_NAMES = Map.ofEntries(Map.entry("villager_golem", "iron_golem"),
            Map.entry("snow_man", "snow_golem"), Map.entry("entity_horse", "horse"), Map.entry("ozelot", "ocelot"),
            Map.entry("mushroom_cow", "mooshroom"), Map.entry("pig_zombie", "zombified_piglin"),
            Map.entry("lava_slime", "magma_cube"), Map.entry("wither_boss", "wither"));
    private static final EquipmentSlot[] OLD_EQUIPMENT = {EquipmentSlot.HAND, EquipmentSlot.FEET, EquipmentSlot.LEGS,
            EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    private static final NamespacedKey ORIGIN = new NamespacedKey("katzegames", "legacy_hazard_origin");
    private static final NamespacedKey FALLING_LUCKY = new NamespacedKey("katzegames", "legacy_falling_lucky");
    private static final Pattern HEIGHT = Pattern.compile("#([bp])PosY(?:\\s*([+-])\\s*(.+))?");
    private static final Pattern RANDOM_INT = Pattern.compile("#rand=?\\(\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s*\\)");
    private static final Pattern CIRCLE = Pattern.compile("#?circleOffset\\(\\s*([^,()]+)\\s*(?:,\\s*([^,()]+)\\s*)?\\)");
    private static final Pattern LAUNCH = Pattern.compile("#randLaunchMotion(?:\\(\\s*([^,()]+)\\s*,\\s*([^,()]+)\\s*\\))?");
    private static final DyeColor[] COLORS = {
            DyeColor.WHITE, DyeColor.ORANGE, DyeColor.MAGENTA, DyeColor.LIGHT_BLUE, DyeColor.YELLOW, DyeColor.LIME,
            DyeColor.PINK, DyeColor.GRAY, DyeColor.LIGHT_GRAY, DyeColor.CYAN, DyeColor.PURPLE, DyeColor.BLUE,
            DyeColor.BROWN, DyeColor.GREEN, DyeColor.RED, DyeColor.BLACK
    };

    private LegacyEntityActions() {}

    static Consumer<LuckyDropContext> compile(String id, Map<String, String> fields, BiFunction<String, String, ItemStack> itemFactory,
                                               BiFunction<String, String, Material> itemMaterial) {
        return compile(id, fields, itemFactory, itemMaterial, note -> {});
    }

    static Consumer<LuckyDropContext> compile(String id, Map<String, String> fields, BiFunction<String, String, ItemStack> itemFactory,
                                              BiFunction<String, String, Material> itemMaterial, Consumer<String> note) {
        requireFields(fields, "ID", "NBTTag", "amount", "posOffset", "posOffsetX", "posOffsetY", "posOffsetZ", "posY", "pos", "reinitialize");
        Map<String, String> tags = compound(fields.getOrDefault("NBTTag", "()"));
        IntRange amount = IntRange.parse(fields.getOrDefault("amount", "1"), 1, 4096);
        Position position = position(fields);
        var ids = choices(id);
        var variants = ids.stream().map(choice -> spawn(choice, tags, itemFactory, itemMaterial, note, 0)).toList();
        boolean aerial = ids.stream().allMatch(choice -> Set.of("fallingsand", "falling_block", "fireball").contains(
                choice.toLowerCase(Locale.ROOT).replaceFirst("^minecraft:", "")));
        return context -> {
            Block origin = context.origin().getBlock();
            int count = Math.min(amount.roll(context.random()), 64);
            for (int i = 0; i < count; i++) {
                var where = position.at(context);
                if (aerial) {
                    where.setY(Math.min(where.getY(), where.getWorld().getMaxHeight() - 1));
                    while (where.getBlockY() > origin.getY() && !context.mutations().inSamePlayArea(origin, where.getBlock())) {
                        where.subtract(0, 1, 0);
                    }
                }
                if (context.mutations().inSamePlayArea(origin, where.getBlock())) {
                    var variant = variants.size() == 1 ? variants.getFirst() : variants.get(context.random().nextInt(variants.size()));
                    variant.at(context, where);
                }
            }
        };
    }

    private static Spawn spawn(String id, Map<String, String> source, BiFunction<String, String, ItemStack> itemFactory,
                               BiFunction<String, String, Material> itemMaterial, Consumer<String> note, int depth) {
        if (depth > 16) throw new IllegalArgumentException("Legacy entity mount chain exceeds sixteen layers");
        var tags = new LinkedHashMap<>(source);
        String riding = tags.remove("Riding");
        String forge = tags.remove("ForgeData");
        if (forge != null) note.accept("Omitted mod-specific Forge entity data while keeping the entity");
        if (tags.containsKey("CustomVisible") && !tags.containsKey("CustomNameVisible")) tags.put("CustomNameVisible", tags.remove("CustomVisible"));
        String type = entityId(id);
        Function<RandomGenerator, Vector> motion = motion(tags.get("Motion"));
        Spawn mount;
        if (riding == null) mount = null;
        else {
            var payload = new LinkedHashMap<>(compound(riding));
            String mountId = payload.remove("id");
            if (mountId == null) throw new IllegalArgumentException("Missing legacy mount entity ID");
            mount = spawn(mountId, payload, itemFactory, itemMaterial, note, depth + 1);
        }
        Spawn spawn = switch (type) {
            case "fireworks_rocket_entity", "firework_rocket" -> fireworks(tags);
            case "thrown_egg", "egg" -> projectile(EntityType.EGG, tags);
            case "thrown_exp_bottle", "experience_bottle" -> projectile(EntityType.EXPERIENCE_BOTTLE, tags);
            case "xp_orb", "xporb", "experience_orb" -> experienceOrb(tags);
            case "ender_crystal", "endercrystal", "end_crystal" -> endCrystal(tags);
            case "fireball" -> fireball(tags, note);
            case "primed_tnt", "tnt" -> tnt(tags);
            case "item" -> item(tags, itemFactory, itemMaterial);
            case "falling_sand", "falling_block" -> fallingBlock(tags, itemFactory, itemMaterial, note);
            case "lightning_bolt" -> {
                requireFields(tags);
                yield (context, location) -> location.getWorld().strikeLightningEffect(location);
            }
            case "lootplusplus.thrown_item" -> thrownItem(tags, itemFactory, itemMaterial);
            case "thrown_potion", "splash_potion", "potioncore.custom_potion", "potioncore:custom_potion" -> thrownPotion(tags, itemFactory, itemMaterial);
            default -> mob(type, tags, itemFactory, itemMaterial, note);
        };
        return (context, where) -> {
            Entity entity = spawn.at(context, where);
            if (motion != null) entity.setVelocity(motion.apply(context.random()));
            if (entity instanceof LivingEntity) markHazard(entity, context.origin().getBlock());
            if (mount != null) mount.at(context, where).addPassenger(entity);
            return entity;
        };
    }

    private static Function<RandomGenerator, Vector> motion(String raw) {
        if (raw == null) return null;
        if (!raw.startsWith("[")) return Motion.parse(raw)::velocity;
        Vector velocity = vector(raw, 4);
        return random -> velocity.clone();
    }

    private static Spawn experienceOrb(Map<String, String> tags) {
        requireFields(tags, "Value", "Age", "Health", "Motion");
        var amount = IntRange.parse(numeric(tags.getOrDefault("Value", "1")), 1, 32767);
        return (context, location) -> location.getWorld().spawn(location, ExperienceOrb.class,
                orb -> orb.setExperience(amount.roll(context.random())));
    }

    private static Spawn endCrystal(Map<String, String> tags) {
        requireFields(tags, "ShowBottom", "Motion");
        return (context, location) -> location.getWorld().spawn(location, EnderCrystal.class, crystal -> {
            crystal.setShowingBottom(!tags.containsKey("ShowBottom") || flag(tags.get("ShowBottom")));
            markHazard(crystal, context.origin().getBlock());
        });
    }

    private static Spawn fireball(Map<String, String> tags, Consumer<String> note) {
        requireFields(tags, "direction", "Motion", "ExplosionPower");
        var direction = vector(tags.getOrDefault("direction", tags.getOrDefault("Motion", "[0,-1,0]")), 4);
        if (direction.lengthSquared() > 1) direction.normalize();
        double power = number(tags.getOrDefault("ExplosionPower", "1"));
        if (power > 4) note.accept("Capped legacy fireball explosion power at 4");
        return (context, location) -> location.getWorld().spawn(location, LargeFireball.class, fireball -> {
            fireball.setDirection(direction.clone());
            fireball.setYield((float) Math.clamp(power, 0, 4));
            fireball.setIsIncendiary(false);
            fireball.setShooter(context.player());
            markHazard(fireball, context.origin().getBlock());
        });
    }

    private static Vector vector(String raw, double limit) {
        var components = LegacyItemMetadata.list(raw);
        if (components.size() != 3) throw new IllegalArgumentException("Expected a three-component entity vector");
        return new Vector(Math.clamp(number(components.get(0)), -limit, limit),
                Math.clamp(number(components.get(1)), -limit, limit), Math.clamp(number(components.get(2)), -limit, limit));
    }

    private static Spawn thrownPotion(Map<String, String> tags, BiFunction<String, String, ItemStack> factory,
                                      BiFunction<String, String, Material> materials) {
        requireFields(tags, "Potion", "Motion", "OwnerName");
        var payload = mobItem(compound(tags.getOrDefault("Potion", "()")), materials);
        if (payload == null) throw new IllegalArgumentException("Missing legacy thrown potion payload");
        return (context, location) -> location.getWorld().spawn(location, SplashPotion.class, potion -> {
            var stack = payload.create(factory, context).withType(Material.SPLASH_POTION).asOne();
            potion.setItem(stack);
            potion.setShooter(context.player());
            markHazard(potion, context.origin().getBlock());
        });
    }

    private static Spawn fallingBlock(Map<String, String> tags, BiFunction<String, String, ItemStack> items,
                                      BiFunction<String, String, Material> materials, Consumer<String> note) {
        requireFields(tags, "Block", "Tile", "TileID", "Data", "Time", "DropItem", "HurtEntities", "Motion", "TileEntityData");
        String block = tags.getOrDefault("Block", tags.getOrDefault("TileID", tags.get("Tile")));
        if (block == null) throw new IllegalArgumentException("Missing legacy falling block");
        String damage = tags.containsKey("Data") ? numeric(tags.get("Data")) : null;
        var states = new ArrayList<FallingState>();
        for (String id : choices(block)) for (String data : LegacyVanillaMaterials.damageChoices(damage)) {
            if (states.size() >= 256) throw new IllegalArgumentException("Too many legacy falling block variants");
            states.add(new FallingState(OverpoweredLuckyDrops.legacyBlock(id, data), OverpoweredLuckyDrops.isLuckyBlockId(id)));
        }
        if (states.stream().anyMatch(state -> state.block().material() == Material.AIR)) throw new IllegalArgumentException("Cannot spawn falling air");
        var tile = tags.get("TileEntityData");
        var contents = tile == null ? null : LegacyBlockEntityPayload.compile(tile,
                states.stream().map(state -> state.block().material()).toList(), items, materials, note);
        return (context, location) -> {
            var state = states.get(context.random().nextInt(states.size()));
            FallingBlock entity = location.getWorld().spawnFallingBlock(location, state.block().data());
            if (contents != null) {
                var blockState = state.block().data().createBlockState();
                contents.accept(blockState, context);
                entity.setBlockState(blockState);
            }
            entity.setDropItem(flag(tags.get("DropItem")));
            entity.setHurtEntities(flag(tags.get("HurtEntities")));
            markHazard(entity, context.origin().getBlock());
            if (state.lucky()) entity.getPersistentDataContainer().set(FALLING_LUCKY, PersistentDataType.STRING, context.roundId().toString());
            return entity;
        };
    }

    private record FallingState(LegacyVanillaMaterials.Block block, boolean lucky) {}

    private static Spawn thrownItem(Map<String, String> tags, BiFunction<String, String, ItemStack> factory,
                                    BiFunction<String, String, Material> materials) {
        requireFields(tags, "ItemThrown", "Motion", "CustomName", "CustomNameVisible");
        String id = tags.get("ItemThrown");
        if (id == null) throw new IllegalArgumentException("Missing Loot++ thrown item");
        var payload = choices(id);
        for (String item : payload) materials.apply(item, null);
        return (context, location) -> location.getWorld().spawn(location, Snowball.class, projectile -> {
            projectile.setItem(factory.apply(payload.get(context.random().nextInt(payload.size())), null));
            projectile.setShooter(context.player());
            if (tags.containsKey("CustomName")) projectile.customName(name(tags.get("CustomName"), context));
            projectile.setCustomNameVisible(flag(tags.get("CustomNameVisible")));
            markHazard(projectile, context.origin().getBlock());
        });
    }

    private static String entityId(String id) {
        return id.replaceFirst("^minecraft:", "").replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    static EntityType livingType(String id) {
        String type = entityId(id);
        EntityType entityType;
        try {entityType = EntityType.valueOf(MOB_NAMES.getOrDefault(type, type).toUpperCase(Locale.ROOT));}
        catch (IllegalArgumentException exception) {throw new IllegalArgumentException("Unsupported entity ID: " + type);}
        if (entityType == EntityType.PLAYER || entityType.getEntityClass() == null || !LivingEntity.class.isAssignableFrom(entityType.getEntityClass())) {
            throw new IllegalArgumentException("Unsupported entity ID: " + type);
        }
        return entityType;
    }

    private static Spawn mob(String type, Map<String, String> tags, BiFunction<String, String, ItemStack> itemFactory,
                             BiFunction<String, String, Material> itemMaterial, Consumer<String> note) {
        EntityType entityType = livingType(type);
        Set<String> known = Set.of("CustomName", "CustomNameVisible", "Motion", "Color", "Silent", "NoAI", "Age", "IsBaby",
                "PersistenceRequired", "Health", "HealF", "Equipment", "DropChances", "ActiveEffects", "Attributes",
                "RabbitType", "Tame", "Owner", "Sitting", "CollarColor", "CatType", "SkeletonType", "IsVillager", "Type",
                "Small", "NoBasePlate", "ShowArms", "Invisible", "Marker", "NoGravity", "Invulnerable", "Saddle", "Size",
                "powered", "ignited", "ExplosionRadius", "Fuse", "PlayerCreated", "ArmorItem", "SaddleItem", "ChestedHorse",
                "Variant", "Elder", "Angry", "Offers", "Profession", "Rotation");
        var additional = tags.keySet().stream().filter(key -> !known.contains(key)).sorted().toList();
        if (!additional.isEmpty()) note.accept("Omitted unsupported vanilla entity properties " + String.join(", ", additional));
        IntRange colors = tags.containsKey("Color") ? IntRange.parse(normalize(tags.get("Color")), 0, 15) : null;
        if (colors != null && !type.equals("sheep")) throw new IllegalArgumentException("Legacy colors require sheep");
        String rawName = tags.get("CustomName");
        boolean visible = flag(tags.get("CustomNameVisible"));
        boolean baby = flag(tags.get("IsBaby")) || tags.containsKey("Age") && numeric(tags.get("Age")).startsWith("-");
        List<Equipment> equipment = equipment(tags, itemMaterial);
        List<MobEffect> effects = mobEffects(tags);
        var attributes = attributes(tags);
        var traits = traits(type, entityType, tags, itemMaterial);
        var trades = LegacyTrades.compile(tags.get("Offers"), itemMaterial);
        var rotation = orientation(tags.get("Rotation"));
        double health = tags.containsKey("Health") ? number(tags.get("Health")) : tags.containsKey("HealF") ? number(tags.get("HealF")) : -1;
        return (context, location) -> {
            var entity = (LivingEntity) location.getWorld().spawnEntity(location, traits.entityType(context.random()));
            if (rotation != null) rotation.accept(entity, context);
            if (rawName != null) entity.customName(name(rawName, context));
            entity.setCustomNameVisible(visible);
            if (flag(tags.get("Silent"))) entity.setSilent(true);
            if (flag(tags.get("NoAI"))) entity.setAI(false);
            if (flag(tags.get("PersistenceRequired"))) entity.setRemoveWhenFarAway(false);
            if (baby && entity instanceof Ageable ageable) ageable.setBaby();
            if (baby && entity instanceof Zombie zombie) zombie.setBaby(true);
            if (colors != null && entity instanceof Sheep sheep) sheep.setColor(COLORS[colors.roll(context.random())]);
            attributes.forEach((key, value) -> {
                var attribute = org.bukkit.Registry.ATTRIBUTE.get(NamespacedKey.minecraft(key));
                var instance = attribute == null ? null : entity.getAttribute(attribute);
                if (instance != null) instance.setBaseValue(Math.clamp(value.applyAsDouble(context.random()), key.equals("max_health") ? 1 : 0, 1024));
            });
            var maxHealth = entity.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            if (maxHealth != null && (health >= 0 || attributes.containsKey("max_health"))) {
                entity.setHealth(Math.min(maxHealth.getValue(), health < 0 ? maxHealth.getValue() : health));
            }
            var inventory = entity.getEquipment();
            if (inventory != null) for (Equipment equipped : equipment) {
                var item = equipped.item().create(itemFactory, context);
                inventory.setItem(equipped.slot(), item);
                inventory.setDropChance(equipped.slot(), (float) Math.clamp(equipped.dropChance().applyAsDouble(context.random()), 0, 1));
            }
            for (MobEffect effect : effects) effect.apply(entity, context.random());
            traits.apply(entity, context, itemFactory);
            if (entity instanceof Villager villager) trades.apply(villager, context, itemFactory);
            return entity;
        };
    }

    private static java.util.function.BiConsumer<Entity, LuckyDropContext> orientation(String source) {
        if (source == null) return null;
        var axes = LegacyItemMetadata.list(source);
        if (axes.size() != 2) throw new IllegalArgumentException("Invalid legacy entity rotation");
        String yaw = axes.getFirst().strip();
        boolean player = yaw.startsWith("#pYaw");
        String suffix = player ? yaw.substring(5).strip() : yaw;
        var yawValue = LegacyNumbers.parse(suffix.isEmpty() ? "0" : suffix, 3600);
        var pitch = LegacyNumbers.parse(axes.getLast(), 360);
        return (entity, context) -> entity.setRotation(
                (float) ((player ? context.player().getLocation().getYaw() : 0) + yawValue.applyAsDouble(context.random())),
                (float) Math.clamp(pitch.applyAsDouble(context.random()), -90, 90));
    }

    private static Traits traits(String legacyType, EntityType type, Map<String, String> tags,
                                 BiFunction<String, String, Material> materials) {
        var variant = tags.containsKey("Type") ? IntRange.parse(numeric(tags.get("Type")), 0, 4) : new IntRange(0, 0);
        var collar = tags.containsKey("CollarColor") ? IntRange.parse(numeric(tags.get("CollarColor")), 0, 15) : null;
        var rabbit = tags.containsKey("RabbitType") ? IntRange.parse(numeric(tags.get("RabbitType")), 0, 99) : null;
        var size = tags.containsKey("Size") ? IntRange.parse(numeric(tags.get("Size")), 0, 32767) : null;
        var armor = tags.containsKey("ArmorItem") ? mobItem(compound(tags.get("ArmorItem")), materials) : null;
        var saddle = tags.containsKey("SaddleItem") ? mobItem(compound(tags.get("SaddleItem")), materials) : null;
        var horseStyle = tags.containsKey("Variant") ? LegacyEnchantments.expression(tags.get("Variant")) : null;
        var catStyle = tags.containsKey("CatType") ? LegacyEnchantments.expression(tags.get("CatType")) : null;
        var profession = tags.containsKey("Profession") ? LegacyEnchantments.expression(tags.get("Profession")) : null;
        return new Traits(legacyType, type, tags, variant, collar, rabbit, size, armor, saddle, horseStyle, catStyle, profession);
    }

    private record Traits(String legacyType, EntityType base, Map<String, String> tags, IntRange variant, IntRange collar, IntRange rabbit,
                          IntRange size, MobItem armor, MobItem saddle, LegacyEnchantments.NumberExpression horseStyle,
                          LegacyEnchantments.NumberExpression catStyle, LegacyEnchantments.NumberExpression profession) {
        EntityType entityType(RandomGenerator random) {
            if (legacyType.equals("entity_horse")) return switch (variant.roll(random)) {
                case 1 -> EntityType.DONKEY;
                case 2 -> EntityType.MULE;
                case 3 -> EntityType.ZOMBIE_HORSE;
                case 4 -> EntityType.SKELETON_HORSE;
                default -> EntityType.HORSE;
            };
            if (base == EntityType.SKELETON && flag(tags.get("SkeletonType"))) return EntityType.WITHER_SKELETON;
            if (base == EntityType.ZOMBIE && flag(tags.get("IsVillager"))) return EntityType.ZOMBIE_VILLAGER;
            if (base == EntityType.GUARDIAN && flag(tags.get("Elder"))) return EntityType.ELDER_GUARDIAN;
            if (base == EntityType.OCELOT && (tags.containsKey("CatType") || tags.containsKey("Owner"))) return EntityType.CAT;
            return base;
        }

        void apply(LivingEntity entity, LuckyDropContext context, BiFunction<String, String, ItemStack> factory) {
            var random = context.random();
            if (flag(tags.get("NoGravity"))) entity.setGravity(false);
            if (flag(tags.get("Invulnerable"))) entity.setInvulnerable(true);
            if (flag(tags.get("Invisible"))) entity.setInvisible(true);
            if (entity instanceof Tameable tameable) {
                if ("#pName".equals(tags.get("Owner"))) tameable.setOwner(context.player());
                else if (flag(tags.get("Tame"))) tameable.setTamed(true);
            }
            if (entity instanceof Sittable sittable && flag(tags.get("Sitting"))) sittable.setSitting(true);
            if (entity instanceof Wolf wolf) {
                if (collar != null) wolf.setCollarColor(COLORS[15 - collar.roll(random)]);
                if (flag(tags.get("Angry"))) wolf.setAngry(true);
            }
            if (entity instanceof Rabbit animal && rabbit != null) animal.setRabbitType(switch (rabbit.roll(random)) {
                case 1 -> Rabbit.Type.WHITE;
                case 2 -> Rabbit.Type.BLACK;
                case 3 -> Rabbit.Type.BLACK_AND_WHITE;
                case 4 -> Rabbit.Type.GOLD;
                case 5 -> Rabbit.Type.SALT_AND_PEPPER;
                case 99 -> Rabbit.Type.THE_KILLER_BUNNY;
                default -> Rabbit.Type.BROWN;
            });
            if (entity instanceof ArmorStand stand) {
                stand.setSmall(flag(tags.get("Small")));
                stand.setMarker(flag(tags.get("Marker")));
                stand.setBasePlate(!flag(tags.get("NoBasePlate")));
                stand.setArms(flag(tags.get("ShowArms")));
            }
            if (entity instanceof Pig pig && flag(tags.get("Saddle"))) pig.setSaddle(true);
            if (entity instanceof Slime slime && size != null) slime.setSize(Math.min(32, size.roll(random) + 1));
            if (entity instanceof AbstractHorse horse) {
                if (saddle != null) horse.getInventory().setSaddle(saddle.create(factory, context));
                if (horse instanceof org.bukkit.entity.Horse equipped) {
                    if (armor != null) equipped.getInventory().setArmor(armor.create(factory, context));
                    if (horseStyle != null) {
                        int style = horseStyle.roll(random);
                        var colors = org.bukkit.entity.Horse.Color.values();
                        var markings = org.bukkit.entity.Horse.Style.values();
                        equipped.setColor(colors[Math.min(colors.length - 1, style & 255)]);
                        equipped.setStyle(markings[Math.min(markings.length - 1, (style >>> 8) & 255)]);
                    }
                }
                if (horse instanceof org.bukkit.entity.ChestedHorse chested && flag(tags.get("ChestedHorse"))) chested.setCarryingChest(true);
            }
            if (entity instanceof org.bukkit.entity.Cat cat && catStyle != null) {
                cat.setCatType(switch (catStyle.roll(random)) {
                    case 2 -> org.bukkit.entity.Cat.Type.RED;
                    case 3 -> org.bukkit.entity.Cat.Type.SIAMESE;
                    default -> org.bukkit.entity.Cat.Type.BLACK;
                });
            }
            if (entity instanceof Villager villager && profession != null) {
                villager.setProfession(switch (profession.roll(random)) {
                    case 1 -> Villager.Profession.LIBRARIAN;
                    case 2 -> Villager.Profession.CLERIC;
                    case 3 -> Villager.Profession.ARMORER;
                    case 4 -> Villager.Profession.BUTCHER;
                    case 5 -> Villager.Profession.NITWIT;
                    default -> Villager.Profession.FARMER;
                });
            }
            if (entity instanceof org.bukkit.entity.IronGolem golem) golem.setPlayerCreated(flag(tags.get("PlayerCreated")));
            if (entity instanceof Creeper creeper) {
                if (flag(tags.get("powered"))) creeper.setPowered(true);
                if (tags.containsKey("ExplosionRadius")) creeper.setExplosionRadius(Math.clamp((int) number(tags.get("ExplosionRadius")), 0, 8));
                if (tags.containsKey("Fuse")) creeper.setMaxFuseTicks(Math.clamp((int) number(tags.get("Fuse")), 1, 200));
                if (flag(tags.get("ignited"))) creeper.ignite();
            }
        }
    }

    private static Spawn projectile(EntityType type, Map<String, String> tags) {
        requireFields(tags, "Motion");
        return (context, location) -> location.getWorld().spawnEntity(location, type);
    }

    private static Spawn tnt(Map<String, String> tags) {
        requireFields(tags, "Fuse", "Motion");
        int fuse = IntRange.parse(numeric(tags.getOrDefault("Fuse", "80")), 1, 200).min();
        return (context, location) -> location.getWorld().spawn(location, TNTPrimed.class, tnt -> {
            tnt.setIsIncendiary(false);
            tnt.setFuseTicks(fuse);
            tnt.setSource(context.player());
            markHazard(tnt, context.origin().getBlock());
        });
    }

    private static Spawn item(Map<String, String> tags, BiFunction<String, String, ItemStack> itemFactory,
                              BiFunction<String, String, Material> itemMaterial) {
        requireFields(tags, "Item", "Motion", "CustomName", "CustomNameVisible", "PickupDelay", "Health", "Age");
        var item = mobItem(compound(tags.getOrDefault("Item", "()")), itemMaterial);
        if (item == null) throw new IllegalArgumentException("Unsupported legacy entity item");
        int pickupDelay = tags.containsKey("PickupDelay") ? IntRange.parse(numeric(tags.get("PickupDelay")), 0, 32767).min() : -1;
        return (context, location) -> {
            var entity = location.getWorld().dropItem(location, item.create(itemFactory, context));
            if (tags.containsKey("CustomName")) entity.customName(name(tags.get("CustomName"), context));
            if (pickupDelay >= 0) entity.setPickupDelay(pickupDelay);
            if (tags.containsKey("Health") && number(tags.get("Health")) > 20) entity.setInvulnerable(true);
            entity.setCustomNameVisible(flag(tags.get("CustomNameVisible")));
            return entity;
        };
    }

    private static List<Equipment> equipment(Map<String, String> tags, BiFunction<String, String, Material> itemMaterial) {
        List<String> items = LegacyItemMetadata.list(tags.get("Equipment"));
        List<String> dropChances = LegacyItemMetadata.list(tags.get("DropChances"));
        if (items.size() > OLD_EQUIPMENT.length) throw new IllegalArgumentException("Too many legacy equipment slots");
        List<Equipment> result = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            var item = mobItem(compound(items.get(index).strip()), itemMaterial);
            if (item == null) continue;
            var chance = LegacyNumbers.parse(index < dropChances.size() ? dropChances.get(index) : "0.085", 1024);
            result.add(new Equipment(OLD_EQUIPMENT[index], item, chance));
        }
        return List.copyOf(result);
    }

    static MobItem mobItem(Map<String, String> item, BiFunction<String, String, Material> itemMaterial) {
        String id = item.get("id");
        if (id == null || id.equals("none") || id.equals("air")) return null;
        String damage = item.getOrDefault("Damage", item.get("damage"));
        List<String> candidates = choices(id);
        List<ItemKey> keys = new ArrayList<>();
        for (String candidate : candidates) for (String data : LegacyVanillaMaterials.damageChoices(damage)) {
            if (keys.size() >= 256) throw new IllegalArgumentException("Too many legacy entity item variants");
            itemMaterial.apply(candidate, data);
            keys.add(new ItemKey(candidate, data));
        }
        var count = IntRange.parse(numeric(item.getOrDefault("Count", "1")), 1, 4096);
        return new MobItem(List.copyOf(keys), count, LegacyItemMetadata.parse(item.get("tag")));
    }

    static List<String> choices(String raw) {
        String normalized = normalize(raw);
        int start = normalized.indexOf("#randList(");
        if (start < 0 || !normalized.endsWith(")")) return List.of(normalized);
        var choices = LegacyLuckyBlockParser.split(normalized.substring(start + 10, normalized.length() - 1), ',');
        if (choices.size() > 64 || choices.stream().anyMatch(String::isBlank)) throw new IllegalArgumentException("Invalid legacy random ID list");
        String prefix = normalized.substring(0, start);
        return choices.stream().map(String::strip).map(LegacyLuckyBlockParser::unquote).map(prefix::concat).toList();
    }

    private static List<MobEffect> mobEffects(Map<String, String> tags) {
        List<MobEffect> result = new ArrayList<>();
        for (String entry : LegacyItemMetadata.list(tags.get("ActiveEffects"))) {
            var effect = compound(entry.strip());
            String id = LegacyItemEffects.vanillaEffectId(effect.getOrDefault("Id", ""));
            if (id == null) throw new IllegalArgumentException("Unsupported legacy mob effect");
            var duration = LegacyNumbers.parse(effect.getOrDefault("Duration", "1"), 1_000_000);
            var amplifier = LegacyNumbers.parse(effect.getOrDefault("Amplifier", "0"), 1024);
            result.add(new MobEffect(id, duration, amplifier, flag(effect.get("Ambient")),
                    !effect.containsKey("ShowParticles") || flag(effect.get("ShowParticles"))));
        }
        return List.copyOf(result);
    }

    private static Map<String, ToDoubleFunction<RandomGenerator>> attributes(Map<String, String> tags) {
        var result = new LinkedHashMap<String, ToDoubleFunction<RandomGenerator>>();
        for (String raw : LegacyItemMetadata.list(tags.get("Attributes"))) {
            var fields = compound(raw.strip());
            String key = switch (fields.getOrDefault("Name", "")) {
                case "generic.maxHealth" -> "max_health";
                case "generic.movementSpeed" -> "movement_speed";
                case "generic.attackDamage" -> "attack_damage";
                case "generic.knockbackResistance" -> "knockback_resistance";
                case "generic.followRange" -> "follow_range";
                default -> throw new IllegalArgumentException("Unsupported legacy mob attribute");
            };
            String base = fields.getOrDefault("Base", "0");
            if (base.startsWith("#")) result.put(key, LegacyNumbers.parse(base, 1_000_000));
            else {
                double value = number(base);
                result.put(key, random -> value);
            }
        }
        return result;
    }

    private static double number(String value) {
        return LegacyEventActions.decimal(value.strip().replaceFirst("(?<=\\d)[bBsSfFdDlL]$", ""), -Double.MAX_VALUE, Double.MAX_VALUE);
    }

    private static Component name(String raw, LuckyDropContext context) {
        return LegacyText.component(raw.replace("#pName", context.player().getName()), context.random());
    }

    private static boolean flag(String raw) {return raw != null && (raw.equalsIgnoreCase("true") || numeric(raw).equals("1"));}

    private record Equipment(EquipmentSlot slot, MobItem item, ToDoubleFunction<RandomGenerator> dropChance) {}

    private record ItemKey(String id, String damage) {}

    record MobItem(List<ItemKey> items, IntRange count, LegacyItemMetadata metadata) {
        ItemStack create(BiFunction<String, String, ItemStack> factory, LuckyDropContext context) {
            var key = items.get(context.random().nextInt(items.size()));
            var stack = factory.apply(key.id(), key.damage());
            var meta = stack.getItemMeta();
            metadata.apply(meta, stack.getType(), null, org.bukkit.inventory.EquipmentSlotGroup.ANY, context.random());
            stack.setItemMeta(meta);
            stack.setAmount(Math.min(count.roll(context.random()), stack.getMaxStackSize()));
            LegacyText.personalize(stack, context.player().getName());
            return stack;
        }
    }

    private record MobEffect(String id, ToDoubleFunction<RandomGenerator> duration, ToDoubleFunction<RandomGenerator> amplifier,
                             boolean ambient, boolean particles) {
        void apply(LivingEntity entity, RandomGenerator random) {
            var effect = org.bukkit.Registry.EFFECT.get(NamespacedKey.fromString(id));
            if (effect != null) entity.addPotionEffect(new org.bukkit.potion.PotionEffect(effect,
                    Math.clamp((int) duration.applyAsDouble(random), 1, 120000),
                    Math.clamp((int) amplifier.applyAsDouble(random), 0, 255), ambient, particles));
        }
    }

    private static Spawn fireworks(Map<String, String> tags) {
        requireFields(tags, "LifeTime", "FireworksItem", "Motion");
        int life = IntRange.parse(numeric(tags.getOrDefault("LifeTime", "20")), 1, 200).min();
        Map<String, String> item = compound(tags.getOrDefault("FireworksItem", "()"));
        requireFields(item, "id", "tag");
        String id = item.getOrDefault("id", "fireworks").replaceFirst("^minecraft:", "");
        if (!id.equals("fireworks") || !normalize(item.getOrDefault("tag", "#randFireworksRocket")).equals("#randFireworksRocket")) {
            throw new IllegalArgumentException("Unsupported legacy firework payload");
        }
        return (context, location) -> location.getWorld().spawn(location, Firework.class, firework -> {
            var random = context.random();
            var meta = firework.getFireworkMeta();
            var types = FireworkEffect.Type.values();
            meta.addEffect(FireworkEffect.builder().with(types[random.nextInt(types.length)])
                    .withColor(Color.fromRGB(random.nextInt(0x1000000)))
                    .withFade(Color.fromRGB(random.nextInt(0x1000000))).trail(random.nextBoolean()).flicker(random.nextBoolean()).build());
            firework.setFireworkMeta(meta);
            firework.setTicksToDetonate(life);
            markHazard(firework, context.origin().getBlock());
        });
    }

    static void markHazard(Entity entity, Block origin) {
        entity.getPersistentDataContainer().set(ORIGIN, PersistentDataType.INTEGER_ARRAY,
                new int[]{origin.getX(), origin.getY(), origin.getZ()});
    }

    private static Map<String, String> compound(String raw) {
        return LegacyItemMetadata.compound(raw);
    }

    private static String normalize(String expression) {return expression.replace("'#'", "#").strip();}

    static Position position(Map<String, String> fields) {
        String base = normalize(fields.getOrDefault("pos", "#bPos"));
        if (!Set.of("#bPos", "#bExactPos", "#pPos", "#pExactPos").contains(base)) {
            throw new IllegalArgumentException("Unsupported legacy position " + base);
        }
        var matcher = HEIGHT.matcher(normalize(fields.getOrDefault("posY", base.startsWith("#p") ? "#pPosY" : "#bPosY")));
        if (!matcher.matches()) throw new IllegalArgumentException("Unsupported legacy entity height");
        boolean relativeToPlayer = matcher.group(1).equals("p");
        boolean below = "-".equals(matcher.group(2));
        var height = height(matcher.group(3));
        var xOffset = height(fields.get("posOffsetX"));
        var yOffset = height(fields.get("posOffsetY"));
        var zOffset = height(fields.get("posOffsetZ"));
        String rawOffset = normalize(fields.getOrDefault("posOffset", ""));
        Function<RandomGenerator, Vector> offset;
        if (rawOffset.startsWith("(") && rawOffset.endsWith(")")) {
            String[] values = rawOffset.substring(1, rawOffset.length() - 1).split(",", -1);
            if (values.length != 3) throw new IllegalArgumentException("Expected a three-component entity offset");
            double x = LegacyEventActions.decimal(values[0], -64, 64);
            double y = LegacyEventActions.decimal(values[1], -256, 256);
            double z = LegacyEventActions.decimal(values[2], -64, 64);
            offset = random -> new Vector(x, y, z);
        } else offset = Radius.parse(rawOffset)::offset;
        return new Position(base.startsWith("#p"), relativeToPlayer, below, height, xOffset, yOffset, zOffset, offset);
    }

    private static ToDoubleFunction<RandomGenerator> height(String raw) {
        if (raw == null) return random -> 0;
        return LegacyNumbers.parse(raw, 1024);
    }

    record Position(boolean usePlayerHorizontal, boolean relativeToPlayer, boolean below, ToDoubleFunction<RandomGenerator> height,
                    ToDoubleFunction<RandomGenerator> xOffset, ToDoubleFunction<RandomGenerator> yOffset,
                    ToDoubleFunction<RandomGenerator> zOffset, Function<RandomGenerator, Vector> offset) {
        Location at(LuckyDropContext context) {
            var random = context.random();
            double baseline = relativeToPlayer ? context.player().getLocation().getY() - context.origin().getY() : 0;
            double amount = height.applyAsDouble(random);
            var where = context.origin().clone().add(0.5, 0.5 + baseline + (below ? -amount : amount) + yOffset.applyAsDouble(random), 0.5);
            if (usePlayerHorizontal) {
                var player = context.player().getLocation();
                where.setX(player.getX());
                where.setZ(player.getZ());
            }
            return where.add(xOffset.applyAsDouble(random), 0, zOffset.applyAsDouble(random)).add(offset.apply(random));
        }
    }

    private static String numeric(String value) {return value.replaceFirst("(?<=[)0-9])[bBsS]$", "");}

    private static void requireFields(Map<String, String> fields, String... allowed) {
        if (!Set.of(allowed).containsAll(fields.keySet())) throw new IllegalArgumentException("Unsupported legacy entity fields");
    }

    @FunctionalInterface
    private interface Spawn {Entity at(LuckyDropContext context, Location location);}

    record IntRange(int min, int max) {
        static IntRange parse(String raw, int lower, int upper) {
            var matcher = RANDOM_INT.matcher(normalize(raw));
            boolean ranged = matcher.matches();
            int min = Integer.parseInt(ranged ? matcher.group(1) : raw);
            int max = ranged ? Integer.parseInt(matcher.group(2)) : min;
            if (min < lower || max > upper || min > max) throw new IllegalArgumentException("Legacy integer range out of bounds");
            return new IntRange(min, max);
        }

        int roll(RandomGenerator random) {return min == max ? min : random.nextInt(min, max + 1);}
    }

    record Radius(double min, double max) {
        static Radius parse(String raw) {
            if (raw.isBlank()) return new Radius(0, 0);
            var matcher = CIRCLE.matcher(normalize(raw));
            if (!matcher.matches()) throw new IllegalArgumentException("Unsupported legacy entity offset");
            double min = LegacyEventActions.decimal(matcher.group(1), 0, 256);
            double max = matcher.group(2) == null ? min : LegacyEventActions.decimal(matcher.group(2), min, 256);
            return new Radius(min, max);
        }

        Vector offset(RandomGenerator random) {
            if (max == 0) return new Vector();
            double angle = random.nextDouble(2 * Math.PI);
            double radius = min == max ? min : random.nextDouble(min, max);
            return new Vector(radius * Math.cos(angle), 0, radius * Math.sin(angle));
        }
    }

    record Motion(double speed, double tilt) {
        static Motion parse(String raw) {
            var matcher = LAUNCH.matcher(normalize(raw));
            if (!matcher.matches()) throw new IllegalArgumentException("Unsupported legacy entity launch motion");
            if (matcher.group(1) == null) return new Motion(0.5, 30);
            return new Motion(LegacyEventActions.decimal(matcher.group(1), 0, 2), LegacyEventActions.decimal(matcher.group(2), 0, 90));
        }

        Vector velocity(RandomGenerator random) {
            double azimuth = random.nextDouble(2 * Math.PI);
            double pitch = Math.toRadians(tilt == 0 ? 0 : random.nextDouble(tilt));
            double horizontal = speed * Math.sin(pitch);
            return new Vector(horizontal * Math.cos(azimuth), speed * Math.cos(pitch), horizontal * Math.sin(azimuth));
        }
    }

    public static final class Protection implements Listener {
        private final BlockMutationTracker mutations;
        private final BiConsumer<UUID, Block> registerLucky;

        public Protection(BlockMutationTracker mutations, BiConsumer<UUID, Block> registerLucky) {
            this.mutations = mutations;
            this.registerLucky = registerLucky;
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void explode(EntityExplodeEvent event) {
            if (event.getEntity().getPersistentDataContainer().has(ORIGIN, PersistentDataType.INTEGER_ARRAY)) event.blockList().clear();
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void damage(EntityDamageByEntityEvent event) {
            Entity hazard = event.getDamager();
            int[] origin = hazard.getPersistentDataContainer().get(ORIGIN, PersistentDataType.INTEGER_ARRAY);
            if (origin == null && hazard instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
                origin = shooter.getPersistentDataContainer().get(ORIGIN, PersistentDataType.INTEGER_ARRAY);
            }
            if (origin == null || origin.length != 3) return;
            var source = hazard.getWorld().getBlockAt(origin[0], origin[1], origin[2]);
            if (!mutations.inSamePlayArea(source, event.getEntity().getLocation().getBlock())) event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void splash(PotionSplashEvent event) {
            var potion = event.getPotion();
            int[] origin = potion.getPersistentDataContainer().get(ORIGIN, PersistentDataType.INTEGER_ARRAY);
            if (origin == null || origin.length != 3) return;
            var source = potion.getWorld().getBlockAt(origin[0], origin[1], origin[2]);
            for (var target : event.getAffectedEntities()) {
                if (!mutations.inSamePlayArea(source, target.getLocation().getBlock())) event.setIntensity(target, 0);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void spawnFromImportedSpawner(SpawnerSpawnEvent event) {
            var spawner = event.getSpawner();
            if (spawner == null || !mutations.isMutable(spawner.getBlock())) return;
            var origin = spawner.getBlock();
            if (mutations.inSamePlayArea(origin, event.getLocation().getBlock())) markHazard(event.getEntity(), origin);
            else event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void fallingBlock(EntityChangeBlockEvent event) {
            if (!(event.getEntity() instanceof FallingBlock hazard)) return;
            int[] origin = hazard.getPersistentDataContainer().get(ORIGIN, PersistentDataType.INTEGER_ARRAY);
            if (origin == null || origin.length != 3) return;
            var source = hazard.getWorld().getBlockAt(origin[0], origin[1], origin[2]);
            if (!mutations.inSamePlayArea(source, event.getBlock())) event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void afterFallingBlock(EntityChangeBlockEvent event) {
            if (event.getEntity() instanceof FallingBlock hazard && hazard.getPersistentDataContainer().has(ORIGIN, PersistentDataType.INTEGER_ARRAY)) {
                mutations.markPlaced(event.getBlock());
                String id = hazard.getPersistentDataContainer().get(FALLING_LUCKY, PersistentDataType.STRING);
                if (id != null && event.getTo() == Material.SPONGE) {
                    UUID round = UUID.fromString(id);
                    Block block = event.getBlock();
                    Bukkit.getScheduler().runTask(KatzeGames.get(), () -> registerLucky.accept(round, block));
                }
            }
        }
    }
}
