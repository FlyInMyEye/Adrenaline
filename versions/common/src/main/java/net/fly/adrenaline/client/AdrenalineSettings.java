package net.fly.adrenaline.client;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.config.AdrenalineConfig;
import net.fly.adrenaline.config.ConfigSettings.AdaptiveWorkerMode;
import net.fly.adrenaline.config.ConfigSettings.Data;
import net.fly.adrenaline.config.ConfigSettings.StagePriority;
import net.fly.adrenaline.config.SettingsCatalog;
import net.fly.adrenaline.config.SettingsCatalog.Group;
import net.fly.adrenaline.config.SettingsCatalog.Impact;
import net.fly.adrenaline.config.SettingsCatalog.Requirement;
import net.fly.adrenaline.natives.AdrenalineNatives;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

final class AdrenalineSettings {
    static final Data DEFAULTS = new Data();
    static final List<Setting> ALL = SettingsCatalog.create(BuildConfig.DEBUG, AdrenalineConfig::isOptimizationAvailable).stream()
        .map(Setting::new).toList();

    private AdrenalineSettings() {
    }

    static Component groupTitle(Group group) {
        return Component.translatable(group.translationKey());
    }

    static Component impactLabel(Impact impact) {
        return Component.translatable(impact.translationKey()).withStyle(style -> style.withColor(impact.color()));
    }

    private static Component integerLabel(String key, int value) {
        if (key.endsWith("threads") && value == 0) {
            return Component.translatable("gui.adrenaline.value.auto").append(" (" + AdrenalineConfig.recommendedWorkerThreads() + ")");
        }
        if (key.equals("spawn_zone_radius")) {
            return Component.translatable("gui.adrenaline.value.spawn_area", value * 2 - 1, value * 2 - 1);
        }
        return Component.literal(Integer.toString(value));
    }

    private static Component label(String key, Object value) {
        if (value instanceof Boolean enabled) {
            return Component.translatable(enabled ? "gui.adrenaline.toggle.on" : "gui.adrenaline.toggle.off")
                .withStyle(style -> style.withColor(enabled ? 0x55FF55 : 0xFF5555));
        }
        if (value instanceof AdaptiveWorkerMode mode) {
            MutableComponent text = switch (mode) {
                case ONE -> Component.literal("1");
                case QUARTER -> Component.literal("25%");
                case HALF -> Component.literal("50%");
                case THREE_QUARTERS -> Component.literal("75%");
                case OFF -> Component.translatable("gui.adrenaline.toggle.off");
            };
            return text.withStyle(style -> style.withColor(mode == AdaptiveWorkerMode.OFF ? 0xFF5555 : 0xFFFF55));
        }
        if (value instanceof StagePriority priority) {
            return Component.translatable("gui.adrenaline.stage_priority." + priority.name().toLowerCase(Locale.ROOT))
                .withStyle(style -> style.withColor(switch (priority) { case FIFO -> 0xAAAAAA; case HIGHEST -> 0xFFFF55; case NEAREST -> 0x55FF55; }));
        }
        if (value instanceof Enum<?> mode) {
            String name = mode.name().toLowerCase(Locale.ROOT);
            int color = switch (name) { case "off" -> 0xFF5555; case "on", "blocking" -> 0x55FF55; default -> 0xFFFF55; };
            return Component.translatable("gui.adrenaline.toggle." + name).withStyle(style -> style.withColor(color));
        }
        return value.equals(0) ? Component.translatable("gui.adrenaline.toggle.off").withStyle(style -> style.withColor(0xFF5555))
            : Component.literal(value.toString()).withStyle(style -> style.withColor(0xFFFF55));
    }

    static final class Setting extends SettingsCatalog.Setting {
        final Function<Data, Component> label;

        private Setting(SettingsCatalog.Setting definition) {
            super(definition);
            this.label = this.numeric ? d -> integerLabel(this.key, (Integer) this.value.apply(d))
                : d -> label(this.key, this.value.apply(d));
        }

        Component title() {
            if (this.group == Group.STAGES) {
                String stage = this.key.substring("parallelize_".length());
                int color = switch (stage) {
                    case "structure_starts" -> 10066329;
                    case "structure_references" -> 6250897;
                    case "biomes" -> 8434258;
                    case "noise" -> 13750737;
                    case "surface" -> 7497737;
                    case "carvers" -> 3159410;
                    case "features" -> 2213376;
                    case "initialize_light" -> 13421772;
                    case "light" -> 16769184;
                    case "spawn" -> 15884384;
                    default -> 16777215;
                };
                return Component.translatable("gui.adrenaline.parallelize")
                    .append(Component.translatable("gui.adrenaline.chunk_status." + stage).withStyle(style -> style.withColor(color)));
            }
            return Component.translatable("gui.adrenaline.config." + this.key);
        }

        Component description() {
            if (this.id.equals("featureSafetyRadius") && AdrenalineConfig.featureSafetyRadiusAppliesNextWorld()) {
                return Component.translatable("tooltip.adrenaline.config." + this.key)
                    .append("\n").append(Component.translatable("gui.adrenaline.config.applies_next_world"));
            }
            return Component.translatable("tooltip.adrenaline.config." + this.key);
        }

        Component inactiveReason(Data draft) {
            if (this.workInProgress) {
                return Component.translatable("gui.adrenaline.config.work_in_progress");
            }
            for (Optimization operation : this.controlled) {
                String controller = OptimizationTakeoverRegistry.controller(operation).orElse(null);
                if (controller != null) {
                    return Component.translatable("tooltip.adrenaline.config.optimization_controlled", controller);
                }
            }
            for (Feature feature : this.nativeFeatures) {
                if (!AdrenalineNatives.isAvailable(feature)) {
                    return Component.translatable("gui.adrenaline.config.native_unavailable");
                }
            }
            Requirement required = this.unmetRequirement(draft);
            if (required != null) {
                MutableComponent names = Component.empty();
                for (SettingsCatalog.Setting parent : required.anyOf()) {
                    if (!names.getString().isEmpty()) names.append(" / ");
                    names.append(Component.translatable("gui.adrenaline.config." + parent.key));
                }
                return Component.translatable("gui.adrenaline.config.requires", names);
            }
            if (this.key.equals("surface_noise_optimizations") && draft.nativePerlinBatching && draft.approximateNativePerlin && AdrenalineNatives.isAvailable(Feature.PERLIN)) {
                return Component.translatable("gui.adrenaline.config.requires_exact_noise");
            }
            return null;
        }
    }
}
