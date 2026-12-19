package net.fly.adrenaline.util;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fly.adrenaline.natives.NativeGroupStats;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

public final class NativeGroupCommands {
    private static final DynamicCommandExceptionType UNKNOWN_STAGE = new DynamicCommandExceptionType(
        stage -> Component.literal("Unknown worldgen stage: " + stage));

    private NativeGroupCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> groups() {
        return groups(source -> message -> source.sendSuccess(() -> message, false));
    }

    public static <S> LiteralArgumentBuilder<S> groups(Function<S, Consumer<Component>> feedback) {
        return LiteralArgumentBuilder.<S>literal("groups")
            .then(RequiredArgumentBuilder.<S, String>argument("stage", StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                    WorldgenStageStats.NATIVE_GROUPS.stream().map(NativeGroupStats::name), builder))
                .executes(context -> {
                    String name = StringArgumentType.getString(context, "stage");
                    for (NativeGroupStats stage : WorldgenStageStats.NATIVE_GROUPS) {
                        if (!stage.name().equalsIgnoreCase(name)) continue;
                        Consumer<Component> output = feedback.apply(context.getSource());
                        for (String line : stage.lines()) output.accept(Component.literal(line));
                        return 1;
                    }
                    throw UNKNOWN_STAGE.create(name);
                }));
    }
}
