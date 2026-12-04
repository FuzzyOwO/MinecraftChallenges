package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.configuration.ChallengeSettingsManager;
import gg.itzkatze.katze.configuration.Setting;
import gg.itzkatze.katze.configuration.states.ConfigurableSettingState;
import gg.itzkatze.katze.configuration.states.SettingStateType;
import gg.itzkatze.katze.luckyjump.course.CourseDefinition;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyPackSource;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.List;

public enum LuckyJumpSettings implements Setting {
    EASY,
    MEDIUM,
    HARD,
    LOOT_MODE,
    LOOT_PACK;

    public static CourseDefinition courseDefinition(ChallengeSettingsManager settings) {
        return new CourseDefinition(((Count) settings.getState(EASY)).value(), ((Count) settings.getState(MEDIUM)).value(), ((Count) settings.getState(HARD)).value());
    }

    @Override
    public String getId() {return name();}

    @Override
    public Component getDisplayName() {return Component.translatable("katze.luckyjump.setting." + name().toLowerCase(Locale.ROOT));}

    @Override
    public SettingStateType getDefaultState() {
        return switch (this) {
            case LOOT_MODE -> LootMode.NORMAL;
            case LOOT_PACK -> new PackChoice("");
            default -> new Count(1);
        };
    }

    @Override
    public boolean shouldUpdateOnChange() {return false;}

    public static LootMode lootMode(ChallengeSettingsManager settings) {return (LootMode) settings.getState(LOOT_MODE);}

    public static PackChoice lootPack(ChallengeSettingsManager settings) {return (PackChoice) settings.getState(LOOT_PACK);}

    public record PackChoice(String archive) implements ConfigurableSettingState {
        static final String RANDOM = "random";
        @Override public @NotNull String serialize() {return archive;}

        @Override public SettingStateType parse(@NotNull String raw) {
            return raw.isEmpty() || RANDOM.equals(raw) || LegacyPackSource.isArchiveName(raw) ? new PackChoice(raw) : null;
        }

        @Override public @NotNull Component getDisplayName() {
            return switch (archive) {
                case "" -> Component.translatable("katze.luckyjump.loot_pack.automatic");
                case RANDOM -> Component.translatable("katze.luckyjump.loot_pack.random");
                default -> Component.text(archive);
            };
        }

        @Override public @NotNull PackChoice next() {return this;}

        PackChoice next(List<String> archives) {
            if (archive.isEmpty() && !archives.isEmpty()) return new PackChoice(RANDOM);
            int index = archives.indexOf(archive) + 1;
            return new PackChoice(index < archives.size() ? archives.get(index) : "");
        }
    }

    public enum LootMode implements SettingStateType {
        NORMAL,
        OVERPOWERED;

        @Override
        public @NotNull Component getDisplayName() {
            return Component.translatable("katze.luckyjump.loot_mode." + name().toLowerCase(Locale.ROOT));
        }

        @Override
        public @NotNull LootMode next() {return this == NORMAL ? OVERPOWERED : NORMAL;}
    }

    public record Count(int value) implements ConfigurableSettingState {

        public Count {if (value < 0 || value > 62) throw new IllegalArgumentException("Count must be between 0 and 62");}

        @Override
        public @NotNull String serialize() {return Integer.toString(value);}

        @Override
        public SettingStateType parse(@NotNull String raw) {try {return new Count(Integer.parseInt(raw));} catch (IllegalArgumentException e) {return null;}}

        @Override
        public @NotNull Component getDisplayName() {return Component.text(value);}

        @Override
        public @NotNull SettingStateType next() {return this;}

    }
}
