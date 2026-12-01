/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package meteordevelopment.meteorclient.systems.modules.render.seedxray;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import meteordevelopment.meteorclient.events.game.GameJoinedEvent;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.Dimension;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Marks ores that the world seed says are there, whether or not the server sends them. Servers with anti-xray never
 * send the real blocks of hidden ores, so no change to rendering can reveal them; this module instead replays vanilla
 * ore generation locally ({@link OreSimulator}) and draws the result.
 */
public class SeedXray extends Module {
    private static final int MAX_QUEUED_CHUNKS = 24;
    private static final int SCAN_INTERVAL_TICKS = 4;
    private static final int REFRESH_INTERVAL_TICKS = 20;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");
    private final SettingGroup sgMaterials = settings.createGroup("Materials");

    private boolean applyingStoredSeed;

    private final Setting<String> seed = sgGeneral.add(new StringSetting.Builder()
        .name("seed")
        .description("World seed of the current server: a number, or text (hashed like the world creation screen does). Remembered per server.")
        .defaultValue("")
        .onChanged(value -> {
            if (!applyingStoredSeed) rememberSeed(value);
        })
        .build()
    );

    private final Setting<Boolean> useSingleplayerSeed = sgGeneral.add(new BoolSetting.Builder()
        .name("use-singleplayer-seed")
        .description("In singleplayer, read the real seed from the integrated server. Also the way to check the module against the real world.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> autoDetect = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-detect-seed")
        .description("On servers, find the seed automatically: seeds you already know, numbers seen in chat, the server's /seed answer, and a search of every 32-bit seed against the hash the server sends.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> trySeedCommand = sgGeneral.add(new BoolSetting.Builder()
        .name("try-seed-command")
        .description("Sends /seed once per join when the seed is still unknown. Only works where the server lets you use it.")
        .defaultValue(true)
        .visible(autoDetect::get)
        .build()
    );

    private final Setting<Boolean> deepSearch = sgGeneral.add(new BoolSetting.Builder()
        .name("deep-search")
        .description("Checks every 32-bit seed against the server's seed hash in the background. Finds seeds typed as text and short numeric seeds, never a random 64-bit seed.")
        .defaultValue(true)
        .visible(autoDetect::get)
        .build()
    );

    private final Setting<Integer> searchThreads = sgGeneral.add(new IntSetting.Builder()
        .name("search-threads")
        .description("Threads used by the deep search.")
        .defaultValue(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)))
        .range(1, 8)
        .sliderRange(1, 8)
        .visible(() -> autoDetect.get() && deepSearch.get())
        .build()
    );

    private final Setting<Integer> radius = sgGeneral.add(new IntSetting.Builder()
        .name("radius")
        .description("Chunk radius around you that is simulated and drawn.")
        .defaultValue(6)
        .range(1, 16)
        .sliderRange(1, 16)
        .build()
    );

    private final Setting<Integer> verticalRange = sgGeneral.add(new IntSetting.Builder()
        .name("vertical-range")
        .description("Only draw ores this many blocks above or below you. 0 means unlimited.")
        .defaultValue(48)
        .min(0)
        .sliderMax(320)
        .build()
    );

    private final Setting<Integer> maxMarks = sgGeneral.add(new IntSetting.Builder()
        .name("max-marks")
        .description("Most ores drawn at once, nearest first.")
        .defaultValue(2500)
        .range(100, 20000)
        .sliderRange(100, 10000)
        .build()
    );

    private final Setting<Boolean> showVisible = sgGeneral.add(new BoolSetting.Builder()
        .name("show-visible")
        .description("Also mark predicted ores that the client already shows as that ore. Off keeps only the hidden ones.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> simulateVeins = sgGeneral.add(new BoolSetting.Builder()
        .name("simulate-veins")
        .description("Overworld only: also run the game's terrain pass to find the large copper and iron veins. Costs more CPU per chunk.")
        .defaultValue(true)
        .onChanged(_ -> {
            if (isActive()) reset();
        })
        .build()
    );

    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode")
        .description("How the marks are rendered.")
        .defaultValue(ShapeMode.Both)
        .build()
    );

    private final Setting<Integer> fillOpacity = sgRender.add(new IntSetting.Builder()
        .name("fill-opacity")
        .description("Opacity of the filled sides.")
        .defaultValue(45)
        .range(0, 255)
        .sliderRange(0, 255)
        .build()
    );

    private final Setting<Boolean> tracers = sgRender.add(new BoolSetting.Builder()
        .name("tracers")
        .description("Draw a line from the crosshair to every mark.")
        .defaultValue(false)
        .build()
    );

    private final Map<OreCategory, Setting<Boolean>> materialEnabled = new EnumMap<>(OreCategory.class);
    private final Map<OreCategory, Setting<SettingColor>> materialColor = new EnumMap<>(OreCategory.class);

    private record Mark(BlockPos pos, OreCategory category, boolean visible, double distanceSq) {
    }

    private record ChunkResult(List<OreHit> hits, SeedTools.Calibration calibration) {
    }

    private final Map<String, String> serverSeeds = new HashMap<>();

    private final Map<Long, ChunkResult> results = new ConcurrentHashMap<>();
    private final Set<Long> pending = ConcurrentHashMap.newKeySet();
    private @Nullable ExecutorService worker;
    private volatile int generation;
    private volatile @Nullable String lastError;

    private @Nullable ClientLevel activeLevel;
    private @Nullable Dimension activeDimension;
    private OptionalLong activeSeed = OptionalLong.empty();
    private volatile List<Mark> marks = List.of();
    private volatile Map<OreCategory, Integer> counts = Map.of();
    private volatile @Nullable Mark nearest;
    private final Map<OreCategory, Color[]> palette = new EnumMap<>(OreCategory.class);
    private int tickCounter;
    private boolean warnedNoSeed;

    public SeedXray() {
        super(Categories.Render, "seed-xray", "Marks ores predicted from the world seed. Works on servers whose anti-xray hides ores from the client.", "ore-sim", "seed-esp");

        for (OreCategory category : OreCategory.values()) {
            boolean defaultOn = category == OreCategory.DIAMOND || category == OreCategory.EMERALD || category == OreCategory.ANCIENT_DEBRIS
                || category == OreCategory.GOLD || category == OreCategory.LAPIS || category == OreCategory.REDSTONE;

            materialEnabled.put(category, sgMaterials.add(new BoolSetting.Builder()
                .name(category.settingName)
                .description("Mark " + category.title + ".")
                .defaultValue(defaultOn)
                .build()
            ));

            materialColor.put(category, sgMaterials.add(new ColorSetting.Builder()
                .name(category.settingName + "-color")
                .description("Colour of " + category.title + " marks.")
                .defaultValue(new SettingColor((category.rgb >> 16) & 0xFF, (category.rgb >> 8) & 0xFF, category.rgb & 0xFF, 255))
                .build()
            ));
        }
    }

    // Lifecycle

    @Override
    public void onActivate() {
        worker = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "Vexora SeedXray");
            thread.setDaemon(true);
            return thread;
        });
        warnedNoSeed = false;
        reset();
    }

    @Override
    public void onDeactivate() {
        generation++;
        if (worker != null) worker.shutdownNow();
        worker = null;
        results.clear();
        pending.clear();
        marks = List.of();
        activeLevel = null;
        activeDimension = null;
        resetAutoDetect();
    }

    private void reset() {
        generation++;
        results.clear();
        pending.clear();
        marks = List.of();
        lastError = null;
        tickCounter = 0;
    }

    // Per-server seed memory

    private void rememberSeed(String value) {
        String key = Utils.canUpdate() ? Utils.getWorldName() : "";
        if (key.isEmpty()) return;

        if (value.isBlank()) serverSeeds.remove(key);
        else serverSeeds.put(key, value.trim());
    }

    @EventHandler
    private void onGameJoined(GameJoinedEvent event) {
        String key = Utils.getWorldName();
        String stored = key.isEmpty() ? "" : serverSeeds.getOrDefault(key, "");

        applyingStoredSeed = true;
        try {
            seed.set(stored);
        } finally {
            applyingStoredSeed = false;
        }
        warnedNoSeed = false;
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = super.toTag();
        if (tag == null) return null;

        CompoundTag seeds = new CompoundTag();
        serverSeeds.forEach(seeds::putString);
        tag.put("serverSeeds", seeds);
        return tag;
    }

    @Override
    public Module fromTag(CompoundTag tag) {
        CompoundTag seeds = tag.getCompoundOrEmpty("serverSeeds");
        serverSeeds.clear();
        for (String key : seeds.keySet()) serverSeeds.put(key, seeds.getStringOr(key, ""));

        applyingStoredSeed = true;
        try {
            return super.fromTag(tag);
        } finally {
            applyingStoredSeed = false;
        }
    }

    // Seed resolution

    private OptionalLong resolveSeed() {
        if (useSingleplayerSeed.get() && mc.isLocalServer() && mc.getSingleplayerServer() != null) {
            return OptionalLong.of(mc.getSingleplayerServer().overworld().getSeed());
        }

        return SeedTools.parseSeed(seed.get());
    }

    // Simulation scheduling

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!Utils.canUpdate() || worker == null) return;

        ClientLevel level = mc.level;
        Dimension dimension = PlayerUtils.getDimension();

        if (level != activeLevel) resetAutoDetect();
        if (autoDetect.get() && !mc.isLocalServer()) runAutoDetect(level);

        OptionalLong resolved = resolveSeed();

        if (level != activeLevel || dimension != activeDimension || !resolved.equals(activeSeed)) {
            activeLevel = level;
            activeDimension = dimension;
            activeSeed = resolved;
            reset();
        }

        if (dimension == Dimension.End) return;

        if (resolved.isEmpty()) {
            boolean stillLooking = autoDetect.get() && !mc.isLocalServer() && autoState != AutoState.FAILED;
            if (!warnedNoSeed && !stillLooking) {
                warning("No seed set. Enter the world seed in the module settings.");
                warnedNoSeed = true;
            }
            return;
        }

        tickCounter++;
        if (tickCounter % SCAN_INTERVAL_TICKS == 0) schedule(level, dimension, resolved.getAsLong());
        if (tickCounter % REFRESH_INTERVAL_TICKS == 0) refreshMarks(level);
    }

    // Automatic seed detection

    private enum AutoState {
        /** Waiting for the join to settle. */
        WAITING,
        /** /seed sent, waiting for the answer. */
        ASKING,
        /** Checking every 32-bit seed against the server's hash. */
        SEARCHING,
        /** The seed in use is confirmed by the server's hash, or came from the server's own /seed answer. */
        DONE,
        /** Nothing found. */
        FAILED
    }

    private static final int SETTLE_TICKS = 40;
    private static final int COMMAND_TIMEOUT_TICKS = 100;
    private static final int MAX_CHAT_CANDIDATES = 64;

    private AutoState autoState = AutoState.WAITING;
    private int autoTicks;
    private SeedFinder.@Nullable Search search;
    private final Set<Long> chatCandidates = new java.util.LinkedHashSet<>();

    private void resetAutoDetect() {
        if (search != null) search.cancel();
        search = null;
        autoState = AutoState.WAITING;
        autoTicks = 0;
        chatCandidates.clear();
    }

    private long serverSeedHash(ClientLevel level) {
        return level.getBiomeManager().biomeZoomSeed;
    }

    private void runAutoDetect(ClientLevel level) {
        long serverHash = serverSeedHash(level);

        if (autoState != AutoState.DONE && activeSeed.isPresent() && SeedFinder.matches(activeSeed.getAsLong(), serverHash)) {
            finishAutoDetect();
            return;
        }

        autoTicks++;

        switch (autoState) {
            case WAITING -> {
                if (autoTicks < SETTLE_TICKS) return;

                Long known = findKnownSeed(serverHash);
                if (known != null) applyDetectedSeed(known, "known seed");
                else if (trySeedCommand.get()) {
                    autoState = AutoState.ASKING;
                    autoTicks = 0;
                    ChatUtils.sendPlayerMsg("/seed", false);
                } else startSearchOrFail(serverHash);
            }
            case ASKING -> {
                if (autoTicks < COMMAND_TIMEOUT_TICKS) return;

                Long known = findKnownSeed(serverHash);
                if (known != null) applyDetectedSeed(known, "chat");
                else startSearchOrFail(serverHash);
            }
            case SEARCHING -> {
                SeedFinder.Search current = search;
                if (current == null) return;

                if (current.isFound()) {
                    applyDetectedSeed(current.foundSeed(), "hash search");
                } else if (current.isFinished()) {
                    search = null;
                    autoState = AutoState.FAILED;
                    info("Seed not found: it is not a 32-bit seed, or the server hides its seed hash. Enter it manually.");
                }
            }
            default -> {
            }
        }
    }

    /** Seeds this client already knows (other servers, current text, numbers seen in chat) that the server's hash confirms. */
    private @Nullable Long findKnownSeed(long serverHash) {
        List<Long> candidates = new ArrayList<>(chatCandidates);

        OptionalLong typed = SeedTools.parseSeed(seed.get());
        if (typed.isPresent()) candidates.add(typed.getAsLong());
        for (String stored : serverSeeds.values()) {
            OptionalLong parsed = SeedTools.parseSeed(stored);
            if (parsed.isPresent()) candidates.add(parsed.getAsLong());
        }

        for (Long candidate : candidates) {
            if (SeedFinder.matches(candidate, serverHash)) return candidate;
        }
        return null;
    }

    private void startSearchOrFail(long serverHash) {
        if (!deepSearch.get()) {
            autoState = AutoState.FAILED;
            return;
        }

        autoState = AutoState.SEARCHING;
        search = new SeedFinder.Search(serverHash);
        search.start(searchThreads.get());
    }

    private void applyDetectedSeed(long detected, String source) {
        if (search != null) search.cancel();
        search = null;

        seed.set(Long.toString(detected));
        info("Seed found (%s): %d", source, detected);
        finishAutoDetect();
    }

    private void finishAutoDetect() {
        if (search != null) search.cancel();
        search = null;
        autoState = AutoState.DONE;
    }

    @EventHandler
    private void onChatMessage(ReceiveMessageEvent event) {
        if (!autoDetect.get() || mc.isLocalServer() || mc.level == null) return;
        if (autoState == AutoState.DONE || autoState == AutoState.FAILED) return;

        String text = event.getMessage().getString();

        // The server's own answer to /seed is authoritative, even when the server hides its hash.
        if (autoState == AutoState.ASKING) {
            OptionalLong answer = SeedFinder.seedFromCommandAnswer(text);
            if (answer.isPresent()) {
                applyDetectedSeed(answer.getAsLong(), "/seed");
                return;
            }
        }

        for (Long number : SeedFinder.numbersIn(text)) {
            if (chatCandidates.size() >= MAX_CHAT_CANDIDATES) break;
            chatCandidates.add(number);
        }
    }

    private @Nullable String autoStatus() {
        return switch (autoState) {
            case ASKING -> "asking /seed";
            case SEARCHING -> search == null ? "searching" : "searching %d%%".formatted(Math.round(search.progress() * 100));
            case FAILED -> "seed not found";
            default -> null;
        };
    }

    private void schedule(ClientLevel level, Dimension dimension, long worldSeed) {
        ExecutorService executor = worker;
        if (executor == null || pending.size() >= MAX_QUEUED_CHUNKS) return;

        ChunkPos center = mc.player.chunkPosition();
        int range = radius.get();
        int taskGeneration = generation;

        // Drop results that left the area, so memory and drawing follow the player.
        results.keySet().removeIf(key -> Math.abs(ChunkPos.getX(key) - center.x()) > range + 1 || Math.abs(ChunkPos.getZ(key) - center.z()) > range + 1);

        List<ChunkPos> wanted = new ArrayList<>();
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                ChunkPos pos = new ChunkPos(center.x() + dx, center.z() + dz);
                long key = pos.pack();
                if (!results.containsKey(key) && !pending.contains(key) && hasLoadedNeighbourhood(level, pos)) wanted.add(pos);
            }
        }

        wanted.sort(Comparator.comparingInt(pos -> (pos.x() - center.x()) * (pos.x() - center.x()) + (pos.z() - center.z()) * (pos.z() - center.z())));

        for (ChunkPos pos : wanted) {
            if (pending.size() >= MAX_QUEUED_CHUNKS) break;

            long key = pos.pack();
            if (!pending.add(key)) continue;

            try {
                executor.execute(() -> simulate(taskGeneration, level, dimension, worldSeed, pos));
            } catch (RejectedExecutionException e) {
                pending.remove(key);
                return;
            }
        }
    }

    private record SimulatorKey(ClientLevel level, Dimension dimension, long seed, boolean veins) {
    }

    private @Nullable SimulatorKey simulatorKey;
    private @Nullable OreSimulator simulator;

    /** Worker thread only. The simulator and its terrain state are built once per level, dimension, seed and veins setting. */
    private OreSimulator simulatorFor(ClientLevel level, Dimension dimension, long worldSeed, FeaturePlan plan) {
        SimulatorKey key = new SimulatorKey(level, dimension, worldSeed, simulateVeins.get());
        if (simulator == null || !key.equals(simulatorKey)) {
            VeinTerrain veins = key.veins() && dimension == Dimension.Overworld ? new VeinTerrain(worldSeed, level.palettedContainerFactory()) : null;
            simulator = new OreSimulator(plan, worldSeed, veins);
            simulatorKey = key;
        }
        return simulator;
    }

    private static boolean hasLoadedNeighbourhood(ClientLevel level, ChunkPos pos) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (level.getChunk(pos.x() + dx, pos.z() + dz, ChunkStatus.FULL, false) == null) return false;
            }
        }
        return true;
    }

    private void simulate(int taskGeneration, ClientLevel level, Dimension dimension, long worldSeed, ChunkPos pos) {
        long key = pos.pack();

        try {
            if (taskGeneration != generation) return;

            FeaturePlan plan = FeaturePlan.get(dimension);
            if (plan == null) return;

            ClientOreView view = new ClientOreView(level);
            List<OreHit> hits = simulatorFor(level, dimension, worldSeed, plan).simulateChunk(view, pos.x(), pos.z());
            SeedTools.Calibration calibration = compare(view, pos, hits);

            if (taskGeneration == generation) results.put(key, new ChunkResult(hits, calibration));
        } catch (OreSimulator.MissingTerrainException e) {
            // A neighbouring chunk unloaded while we worked; the next scan retries.
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            meteordevelopment.meteorclient.MeteorClient.LOG.error("SeedXray simulation failed for chunk {}", pos, t);
        } finally {
            pending.remove(key);
        }
    }

    /**
     * Compares the real chunk with the prediction. Only ores next to air count: servers never hide those, so they are
     * the real ground truth even on anti-xray servers. Noise-based large ore veins are not simulated and show up as misses.
     */
    private static SeedTools.Calibration compare(ClientOreView view, ChunkPos pos, List<OreHit> hits) {
        ChunkAccess chunk = view.chunk(pos.x(), pos.z());
        if (chunk == null) return new SeedTools.Calibration(0, 0);

        Long2ObjectOpenHashMap<OreCategory> predicted = new Long2ObjectOpenHashMap<>();
        for (OreHit hit : hits) predicted.put(hit.pos().asLong(), hit.category());

        int seen = 0;
        int matched = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        LevelChunkSection[] sections = chunk.getSections();

        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            LevelChunkSection section = sections[sectionIndex];
            if (section.hasOnlyAir() || !section.maybeHas(state -> OreCategory.of(state) != null)) continue;

            int baseY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        OreCategory category = OreCategory.of(section.getBlockState(x, y, z));
                        if (category == null) continue;

                        int worldX = (pos.x() << 4) + x;
                        int worldY = baseY + y;
                        int worldZ = (pos.z() << 4) + z;
                        if (!isExposedToAir(view, cursor, worldX, worldY, worldZ)) continue;

                        seen++;
                        if (predicted.get(BlockPos.asLong(worldX, worldY, worldZ)) == category) matched++;
                    }
                }
            }
        }

        return new SeedTools.Calibration(seen, matched);
    }

    private static boolean isExposedToAir(ClientOreView view, BlockPos.MutableBlockPos cursor, int x, int y, int z) {
        int[][] offsets = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] offset : offsets) {
            BlockState neighbour = view.blockState(x + offset[0], y + offset[1], z + offset[2]);
            if (neighbour != null && neighbour.isAir()) return true;
        }
        return false;
    }

    // Marks

    private void refreshMarks(ClientLevel level) {
        palette.clear();
        for (OreCategory category : OreCategory.values()) {
            Color line = new Color(materialColor.get(category).get());
            Color side = new Color(line).a(fillOpacity.get());
            palette.put(category, new Color[]{side, line});
        }

        double px = mc.player.getX();
        double py = mc.player.getY();
        double pz = mc.player.getZ();
        int vertical = verticalRange.get();
        boolean includeVisible = showVisible.get();

        List<Mark> next = new ArrayList<>();
        for (ChunkResult result : results.values()) {
            for (OreHit hit : result.hits()) {
                if (!materialEnabled.get(hit.category()).get()) continue;

                BlockPos pos = hit.pos();
                if (vertical > 0 && Math.abs(pos.getY() - py) > vertical) continue;

                BlockState current = level.getBlockState(pos);
                if (current.isAir() || !current.getFluidState().isEmpty()) continue;

                boolean visible = OreCategory.of(current) == hit.category();
                if (visible && !includeVisible) continue;

                double dx = pos.getX() + 0.5 - px;
                double dy = pos.getY() + 0.5 - py;
                double dz = pos.getZ() + 0.5 - pz;
                next.add(new Mark(pos, hit.category(), visible, dx * dx + dy * dy + dz * dz));
            }
        }

        next.sort(Comparator.comparingDouble(Mark::distanceSq));

        Map<OreCategory, Integer> counted = new EnumMap<>(OreCategory.class);
        for (Mark mark : next) counted.merge(mark.category(), 1, Integer::sum);
        counts = counted;
        nearest = next.isEmpty() ? null : next.getFirst();

        marks = next.size() > maxMarks.get() ? List.copyOf(next.subList(0, maxMarks.get())) : List.copyOf(next);
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        List<Mark> current = marks;
        if (current.isEmpty()) return;

        boolean drawTracers = tracers.get();
        ShapeMode mode = shapeMode.get();

        for (Mark mark : current) {
            Color[] colors = palette.get(mark.category());
            if (colors == null) continue;

            event.renderer.box(mark.pos(), colors[0], colors[1], mode, 0);

            if (drawTracers) {
                event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z,
                    mark.pos().getX() + 0.5, mark.pos().getY() + 0.5, mark.pos().getZ() + 0.5, colors[1]);
            }
        }
    }

    // Status

    private SeedTools.Calibration totalCalibration() {
        SeedTools.Calibration total = new SeedTools.Calibration(0, 0);
        for (ChunkResult result : results.values()) total = total.plus(result.calibration());
        return total;
    }

    /**
     * Servers send the biome zoom seed, which is a hash of the world seed. If it equals the hash of the seed in use, the
     * seed is right with certainty. A different value only means "wrong seed or the server hides the hash".
     */
    private boolean hashMatches() {
        return activeSeed.isPresent() && mc.level != null
            && mc.level.getBiomeManager().biomeZoomSeed == BiomeManager.obfuscateSeed(activeSeed.getAsLong());
    }

    /** What the HUD shows; every field is read from the render thread, so the snapshot is immutable. */
    public record HudSnapshot(boolean active, String status, int statusRgb, int chunksReady, int chunksPending,
                              Map<OreCategory, Integer> counts, @Nullable OreCategory nearest, double nearestDistance) {
    }

    public HudSnapshot snapshot() {
        Map<OreCategory, Integer> shown = counts;
        Mark closest = nearest;
        double distance = closest == null ? 0 : Math.sqrt(closest.distanceSq());
        OreCategory closestCategory = closest == null ? null : closest.category();

        if (!isActive()) return new HudSnapshot(false, "off", 0x9A9A9A, 0, 0, shown, closestCategory, distance);

        String status = getInfoString();
        int rgb;
        if (status == null || status.equals("checking")) rgb = 0xFFD54A;
        else if (status.startsWith("seed ok") || status.equals("seed verified")) rgb = 0x3DDC84;
        else if (status.startsWith("seed?") || status.startsWith("searching") || status.startsWith("asking")) rgb = 0xFFD54A;
        else rgb = 0xFF5252;

        return new HudSnapshot(true, status == null ? "" : status, rgb, results.size(), pending.size(), shown, closestCategory, distance);
    }

    @Override
    public String getInfoString() {
        if (activeDimension == Dimension.End) return "no ores";
        if (lastError != null) return "error";
        if (hashMatches()) return "seed verified";

        String auto = autoStatus();
        if (auto != null && (activeSeed.isEmpty() || autoState != AutoState.FAILED)) return auto;
        if (activeSeed.isEmpty()) return "no seed";

        SeedTools.Calibration calibration = totalCalibration();
        return switch (calibration.status()) {
            case UNKNOWN -> "checking";
            case LIKELY_MATCH -> "seed ok %d%%".formatted(Math.round(calibration.ratio() * 100));
            case DOUBTFUL -> "seed? %d%%".formatted(Math.round(calibration.ratio() * 100));
            case MISMATCH -> "seed wrong %d%%".formatted(Math.round(calibration.ratio() * 100));
        };
    }
}
