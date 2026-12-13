package net.fly.adrenaline.optimization;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.platform.BuildTarget;

public final class OptimizationRegistry {

    public static final OptimizationRegistry WORLDGEN = create();
    private final Map<Optimization, Definition> definitions;
    private final Map<String, SourceSet> sourceSets;

    public OptimizationRegistry(Collection<Definition> definitions) {
        this(definitions, Map.of());
    }

    public OptimizationRegistry(Collection<Definition> definitions, Map<String, SourceSet> sourceSets) {
        this.sourceSets = Map.copyOf(sourceSets);
        EnumMap<Optimization, Definition> entries = new EnumMap<>(Optimization.class);
        for (Definition definition : definitions) {
            if (entries.putIfAbsent(definition.optimization(), definition) != null) {
                throw new IllegalArgumentException("Duplicate optimization: " + definition.optimization());
            }
            for (Implementation implementation : definition.implementations()) {
                for (String source : implementation.requiredSources()) {
                    if (!this.sourceSets.containsKey(source)) throw new IllegalArgumentException("Unknown implementation sources: " + source);
                }
            }
        }
        this.definitions = Collections.unmodifiableMap(entries);
    }

    public Collection<Definition> definitions() {
        return this.definitions.values();
    }

    public Map<String, SourceSet> sourceSets() {
        return this.sourceSets;
    }

    public CompiledOptimizations compile(BuildTarget target) {
        return new CompiledOptimizations(target, this.definitions.values(), this.sourceSets);
    }

    private static OptimizationRegistry create() {
        try (InputStream input = OptimizationRegistry.class.getResourceAsStream("/adrenaline/optimizations.json")) {
            if (input == null) throw new IllegalStateException("Adrenaline optimization catalog is missing");
            JsonObject catalog = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, TargetSelector> targets = new LinkedHashMap<>();
            for (var entry : catalog.getAsJsonObject("targets").entrySet()) {
                BuildTarget[] allowed = entry.getValue().getAsJsonArray().asList().stream().map(JsonElement::getAsString).map(value -> {
                    String[] parts = value.split("/", -1);
                    if (parts.length != 2) throw new IllegalArgumentException("Invalid build target: " + value);
                    return BuildTarget.of(parts[0], parts[1]);
                }).toArray(BuildTarget[]::new);
                targets.put(entry.getKey(), TargetSelector.targets(allowed));
            }
            Map<String, SourceSet> sources = new LinkedHashMap<>();
            for (var entry : catalog.getAsJsonObject("sources").entrySet()) {
                JsonObject source = entry.getValue().getAsJsonObject();
                sources.put(entry.getKey(), new SourceSet(targets(source, targets), source.get("directory").getAsString(), strings(source, "mixins")));
            }
            List<Definition> definitions = new ArrayList<>();
            for (var entry : catalog.getAsJsonObject("optimizations").entrySet()) {
                List<Implementation> implementations = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    JsonObject implementation = element.getAsJsonObject();
                    implementations.add(new Implementation(targets(implementation, targets), strings(implementation, "mixins"), strings(implementation, "sources")));
                }
                definitions.add(new Definition(Optimization.valueOf(entry.getKey()), implementations));
            }
            OptimizationRegistry registry = new OptimizationRegistry(definitions, sources);
            EnumSet<Optimization> missing = EnumSet.allOf(Optimization.class);
            missing.removeAll(registry.definitions.keySet());
            if (!missing.isEmpty()) throw new IllegalStateException("Missing optimization definitions: " + missing);
            return registry;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read Adrenaline optimization catalog", exception);
        }
    }

    private static TargetSelector targets(JsonObject value, Map<String, TargetSelector> targets) {
        String name = value.get("targets").getAsString();
        TargetSelector selected = targets.get(name);
        if (selected == null) throw new IllegalArgumentException("Unknown target profile: " + name);
        return selected;
    }

    private static Set<String> strings(JsonObject value, String key) {
        JsonArray array = value.getAsJsonArray(key);
        return array == null ? Set.of() : array.asList().stream().map(JsonElement::getAsString).collect(Collectors.toUnmodifiableSet());
    }

    public record Definition(Optimization optimization, List<Implementation> implementations) {
        public Definition {
            Objects.requireNonNull(optimization);
            implementations = List.copyOf(implementations);
        }

        public Definition(Optimization optimization, TargetSelector targets) {
            this(optimization, new Implementation(targets, Set.of()));
        }

        public Definition(Optimization optimization, Implementation... implementations) {
            this(optimization, List.of(implementations));
        }
    }

    public record Implementation(TargetSelector targets, Set<String> mixins, Set<String> requiredSources) {
        public Implementation {
            Objects.requireNonNull(targets);
            mixins = Set.copyOf(mixins);
            requiredSources = Set.copyOf(requiredSources);
        }

        public Implementation(TargetSelector targets, Set<String> mixins) {
            this(targets, mixins, Set.of());
        }
    }

    public record SourceSet(TargetSelector targets, String directory, Set<String> mixins) {
        public SourceSet {
            Objects.requireNonNull(targets);
            Objects.requireNonNull(directory);
            mixins = Set.copyOf(mixins);
        }
    }
}
