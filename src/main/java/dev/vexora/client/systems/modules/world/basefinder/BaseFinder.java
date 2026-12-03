/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.systems.modules.world.basefinder;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.events.render.Render2DEvent;
import dev.vexora.client.events.render.Render3DEvent;
import dev.vexora.client.events.world.BlockUpdateEvent;
import dev.vexora.client.events.world.ChunkDataEvent;
import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.pathing.PathManagers;
import dev.vexora.client.renderer.Renderer2D;
import dev.vexora.client.renderer.ShapeMode;
import dev.vexora.client.renderer.text.TextRenderer;
import dev.vexora.client.settings.*;
import dev.vexora.client.systems.modules.Categories;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.systems.modules.world.basefinder.BaseAreas.Area;
import dev.vexora.client.systems.modules.world.basefinder.BaseAreas.Hidden;
import dev.vexora.client.systems.modules.world.basefinder.BaseAreas.Terrain;
import dev.vexora.client.systems.modules.world.basefinder.BaseScanner.ChunkHits;
import dev.vexora.client.systems.modules.world.basefinder.BaseScanner.Kind;
import dev.vexora.client.utils.Utils;
import dev.vexora.client.utils.misc.text.RunnableClickEvent;
import dev.vexora.client.utils.player.ChatUtils;
import dev.vexora.client.utils.render.NametagUtils;
import dev.vexora.client.utils.render.RenderUtils;
import dev.vexora.client.utils.render.VexoraToast;
import dev.vexora.client.utils.render.color.Color;
import dev.vexora.client.utils.render.color.SettingColor;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.*;

/**
 * Looks through the chunks around the player for the blocks a base is made of, tells where each possible base is, whether it
 * is underground, on the surface or in the sky, and warns once about every new one. It only knows what the server sends.
 */
public class BaseFinder extends Module {
    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 32;
    /** A place with a block this close to an ignored spot is not reported. */
    public static final int IGNORE_RANGE = 48;

    private static final long SCAN_BUDGET_NANOS = 1_000_000;
    private static final int QUIET_TICKS = 20;
    private static final int MAX_WAIT_TICKS = 100;
    private static final int REFRESH_TICKS = 200;
    private static final int SAVE_TICKS = 600;
    private static final int SAME_ALERT_RANGE = 32;
    /** A new place is announced once the chunks this close to it are read, so that a village bell is not missed. */
    private static final int SETTLE_CHUNKS = 6;
    private static final int CHAT_ALERTS = 3;
    private static final int DRAWN = 50;
    private static final int POINTED_AT = 5;
    private static final int HIGHLIGHTED = 500;
    private static final double TITLE_SCALE = 1.5;

    private static final Color BANNER = new Color(200, 28, 28, 225);
    private static final Color BANNER_EDGE = new Color(255, 90, 90, 255);
    private static final Color WHITE = new Color(255, 255, 255);
    private static final Color PALE = new Color(255, 215, 215);
    private static final Color LABEL = new Color(255, 70, 70);

    /** How many of the three main groups, storage, furnaces and beds, a place needs. */
    public enum Requirement {
        TwoOfThree("2 of 3", 2),
        AllThree("All 3", 3);

        private final String title;
        private final int groups;

        Requirement(String title, int groups) {
            this.title = title;
            this.groups = groups;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgCounts = settings.createGroup("What counts");
    private final SettingGroup sgAlerts = settings.createGroup("Alerts");
    private final SettingGroup sgRender = settings.createGroup("Render");

    public final Setting<Integer> radius = sgGeneral.add(new IntSetting.Builder()
        .name("radius")
        .description("How many chunks around you are searched. The server only sends what is within its view distance.")
        .defaultValue(8)
        .range(MIN_RADIUS, MAX_RADIUS)
        .sliderRange(MIN_RADIUS, MAX_RADIUS)
        .build()
    );

    public final Setting<Requirement> requirement = sgGeneral.add(new EnumSetting.Builder<Requirement>()
        .name("a-base-needs")
        .description("How many of the three main groups, storage, furnaces and beds, a place needs to be reported.")
        .defaultValue(Requirement.TwoOfThree)
        .onChanged(_ -> reevaluate = true)
        .build()
    );

    public final Setting<Boolean> hideVillages = sgGeneral.add(new BoolSetting.Builder()
        .name("hide-villages")
        .description("Leaves out places near a village bell, unless they have a shulker box or an enchanting table, or are underground or in the sky.")
        .defaultValue(true)
        .onChanged(_ -> reevaluate = true)
        .build()
    );

    public final Setting<Boolean> hideStructures = sgGeneral.add(new BoolSetting.Builder()
        .name("hide-generated-structures")
        .description("Leaves out abandoned camps, trial chambers, ancient cities, igloos and spawner rooms.")
        .defaultValue(true)
        .onChanged(_ -> reevaluate = true)
        .build()
    );

    private final Map<Kind, Setting<Boolean>> counted = new LinkedHashMap<>();

    public final Setting<Boolean> alertOnScreen = sgAlerts.add(new BoolSetting.Builder()
        .name("on-screen-alert")
        .description("Shows a red \"possible base\" banner and a notification for every new place.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> alertChat = sgAlerts.add(new BoolSetting.Builder()
        .name("chat-alert")
        .description("Writes every new place in chat, with buttons to go there or to ignore it.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> bannerSeconds = sgAlerts.add(new IntSetting.Builder()
        .name("banner-seconds")
        .description("How long the red banner stays on screen.")
        .defaultValue(8)
        .range(2, 30)
        .sliderRange(2, 30)
        .visible(alertOnScreen::get)
        .build()
    );

    private final Setting<Boolean> boxes = sgRender.add(new BoolSetting.Builder()
        .name("boxes")
        .description("Draws a box around every possible base and marks its exact spot.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> highlight = sgRender.add(new BoolSetting.Builder()
        .name("highlight-nearest")
        .description("Marks every block found in the nearest possible base.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> tracers = sgRender.add(new BoolSetting.Builder()
        .name("tracers")
        .description("Draws a line to the exact spot of the nearest possible bases.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> labels = sgRender.add(new BoolSetting.Builder()
        .name("labels")
        .description("Writes the distance over the nearest possible bases.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color of the boxes and lines.")
        .defaultValue(new SettingColor(255, 40, 40, 220))
        .build()
    );

    private final LongLinkedOpenHashSet pending = new LongLinkedOpenHashSet();
    private final LongOpenHashSet scanned = new LongOpenHashSet();
    private final Color fill = new Color();
    private final Color mark = new Color();

    private BaseStore store = new BaseStore();
    /** Where the store of the current world and dimension is kept; null while there is none. */
    private @Nullable Path file;
    private @Nullable ChunkPos center;
    private int scannedRadius;

    private List<Area> bases = new ArrayList<>();
    private int hiddenVillages, hiddenStructures, ignoredPlaces;
    private int version;

    private boolean changed, reevaluate, unsaved;
    private int quiet, waited, sinceRead, sinceSave;
    private long worstScanNanos;

    private @Nullable Area banner;
    private int bannerOthers;
    private long bannerUntil;

    public BaseFinder() {
        super(Categories.World, "base-finder", "Finds possible player bases around you from their storage, furnaces and beds.");

        count(Kind.CHEST, "chests", "Chests, trapped and copper chests.");
        count(Kind.BARREL, "barrels", "Barrels.");
        count(Kind.SHULKER, "shulker-boxes", "Shulker boxes of every color.");
        count(Kind.FURNACE, "furnaces", "Furnaces, blast furnaces and smokers.");
        count(Kind.BED, "beds", "Beds, straw beds included.");
        count(Kind.ENCHANTING, "enchanting-tables", "Enchanting tables raise the score of a place.");
        count(Kind.BOOKSHELF, "bookshelves", "Bookshelves and chiseled bookshelves raise the score of a place.");
    }

    private void count(Kind kind, String name, String description) {
        counted.put(kind, sgCounts.add(new BoolSetting.Builder()
            .name("count-" + name)
            .description(description)
            .defaultValue(true)
            .onChanged(_ -> reevaluate = true)
            .build()
        ));
    }

    @Override
    public void onActivate() {
        forget();
        worstScanNanos = 0;
    }

    @Override
    public void onDeactivate() {
        save();
        forget();
    }

    // What the tab shows and does

    /** The kinds the user can switch on and off, with their settings. */
    public Map<Kind, Setting<Boolean>> counted() {
        return Collections.unmodifiableMap(counted);
    }

    /** The possible bases, nearest first. */
    public List<Area> bases() {
        return Collections.unmodifiableList(bases);
    }

    public int pendingChunks() {
        return pending.size();
    }

    public int hiddenVillages() {
        return hiddenVillages;
    }

    public int hiddenStructures() {
        return hiddenStructures;
    }

    public int ignoredPlaces() {
        return ignoredPlaces;
    }

    /** Changes whenever the list of possible bases is read again. */
    public int version() {
        return version;
    }

    /** The place the red banner is about, while it is on screen. */
    public @Nullable Area banner() {
        return System.currentTimeMillis() < bannerUntil ? banner : null;
    }

    /** The longest a tick has spent reading chunks since the module was switched on. */
    public double worstScanMillis() {
        return worstScanNanos / 1_000_000.0;
    }

    public void ignore(BlockPos spot) {
        if (file == null) return;

        store.ignored.add(spot.asLong());
        if (banner != null && BaseAreas.isCloseTo(banner, store.ignored, IGNORE_RANGE)) banner = null;
        reevaluate = true;
        unsaved = true;
        save();
    }

    public void ignoreHere() {
        if (mc.player != null) ignore(mc.player.blockPosition());
    }

    public void resetIgnored() {
        if (file == null) return;

        store.ignored.clear();
        reevaluate = true;
        unsaved = true;
        save();
    }

    /** Forgets everything found in this dimension and reads the chunks around again. */
    public void clearResults() {
        if (file == null) return;

        store.chunks.clear();
        store.alerted.clear();
        scanned.clear();
        center = null;
        banner = null;
        contentChanged();
        reevaluate = true;
        save();
    }

    public void goTo(Area area) {
        PathManagers.get().moveTo(area.point(), false);
    }

    public double distanceTo(Area area) {
        return mc.player == null ? 0 : Math.sqrt(area.point().distToCenterSqr(mc.player.position()));
    }

    /** What the place holds of the kinds that are counted, e.g. "6 chests, 2 furnaces, 1 bed". */
    public String contents(Area area) {
        StringJoiner text = new StringJoiner(", ");
        counted.forEach((kind, setting) -> {
            if (!setting.get()) return;

            int found = kind == Kind.BED ? area.beds() : area.count(kind);
            if (found > 0) text.add(found + " " + (found == 1 ? kind.one : kind.many));
        });
        return text.toString();
    }

    @Override
    public String getInfoString() {
        return Integer.toString(bases.size());
    }

    // Reading the chunks

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!Utils.canUpdate()) return;
        enterWorld();

        ChunkPos here = mc.player.chunkPosition();
        if (!here.equals(center) || radius.get() != scannedRadius) {
            center = here;
            scannedRadius = radius.get();
            queueAround();
        }
        readPending();

        if (changed) {
            quiet++;
            waited++;
        }
        sinceRead++;
        boolean ready = changed && (pending.isEmpty() && quiet >= QUIET_TICKS || waited >= MAX_WAIT_TICKS);
        if (reevaluate || ready || sinceRead >= REFRESH_TICKS) evaluate();
        else if (sinceRead % 10 == 0) sortByDistance();

        if (unsaved && ++sinceSave >= SAVE_TICKS) save();
    }

    @EventHandler
    private void onChunkData(ChunkDataEvent event) {
        if (!Utils.canUpdate()) return;
        enterWorld();

        ChunkPos pos = event.chunk().getPos();
        scanned.remove(pos.pack());
        if (inRange(pos.x(), pos.z())) pending.add(pos.pack());
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        if (!Utils.canUpdate()) return;

        Kind before = BaseScanner.classify(event.oldState);
        Kind after = BaseScanner.classify(event.newState);
        if (before == after) return;
        enterWorld();

        long key = ChunkPos.pack(event.pos);
        // A chunk not read yet is read whole when its turn comes
        if (!scanned.contains(key)) return;

        ChunkHits hits = store.chunks.get(key);
        if (hits == null) {
            if (after == null) return;
            hits = new ChunkHits();
            hits.put(event.pos.asLong(), after);
            hits.readBiome(mc.level);
            store.chunks.put(key, hits);
        } else {
            if (after == null) hits.blocks.remove(event.pos.asLong());
            else hits.put(event.pos.asLong(), after);
            if (hits.blocks.isEmpty()) store.chunks.remove(key);
        }
        contentChanged();
    }

    /** Where what is found in the current world and dimension is remembered. */
    public static Path storeFile() {
        String dimension = VexoraClient.mc.level.dimension().identifier().toString().replace(':', '_').replace('/', '_');
        return VexoraClient.FOLDER.toPath().resolve("bases").resolve(Utils.getFileWorldName()).resolve(dimension + ".json");
    }

    /** Switches to what is remembered about the world and dimension the player is in. */
    private void enterWorld() {
        Path current = storeFile();
        if (current.equals(file)) return;

        save();
        forget();
        file = current;
        store = BaseStore.load(current);
        reevaluate = true;
    }

    private void forget() {
        store = new BaseStore();
        file = null;
        center = null;
        pending.clear();
        scanned.clear();
        bases = new ArrayList<>();
        hiddenVillages = hiddenStructures = ignoredPlaces = 0;
        changed = reevaluate = unsaved = false;
        quiet = waited = sinceRead = sinceSave = 0;
        banner = null;
        bannerUntil = 0;
        version++;
    }

    private boolean inRange(int chunkX, int chunkZ) {
        ChunkPos here = mc.player.chunkPosition();
        return Math.max(Math.abs(chunkX - here.x()), Math.abs(chunkZ - here.z())) <= radius.get();
    }

    /** Lines up the loaded chunks in range that are not read yet, nearest first. */
    private void queueAround() {
        pending.clear();
        for (int ring = 0; ring <= radius.get(); ring++) {
            for (int x = -ring; x <= ring; x++) {
                // Only the rim of the square: the inside came with the smaller rings
                int step = Math.abs(x) == ring ? 1 : 2 * ring;
                for (int z = -ring; z <= ring; z += Math.max(step, 1)) {
                    long key = ChunkPos.pack(center.x() + x, center.z() + z);
                    if (!scanned.contains(key) && mc.level.getChunkSource().getChunkNow(center.x() + x, center.z() + z) != null) pending.add(key);
                }
            }
        }
    }

    private void readPending() {
        if (pending.isEmpty()) return;

        long start = System.nanoTime();
        do {
            long key = pending.removeFirstLong();
            int x = ChunkPos.getX(key);
            int z = ChunkPos.getZ(key);
            LevelChunk chunk = mc.level.getChunkSource().getChunkNow(x, z);
            if (chunk == null || !inRange(x, z)) continue;

            remember(key, BaseScanner.scan(chunk));
            scanned.add(key);
        } while (!pending.isEmpty() && System.nanoTime() - start < SCAN_BUDGET_NANOS);

        worstScanNanos = Math.max(worstScanNanos, System.nanoTime() - start);
    }

    private void remember(long key, ChunkHits hits) {
        ChunkHits old = store.chunks.get(key);
        if (hits.blocks.isEmpty()) {
            if (old == null) return;
            store.chunks.remove(key);
            contentChanged();
            return;
        }

        if (old != null) hits.ground = old.ground;
        store.chunks.put(key, hits);
        if (old == null || !old.sameBlocks(hits)) contentChanged();
    }

    private void contentChanged() {
        changed = true;
        unsaved = true;
        quiet = 0;
    }

    private void save() {
        if (!unsaved || file == null) return;

        store.save(file);
        unsaved = false;
        sinceSave = 0;
    }

    // Judging what was read

    private void evaluate() {
        changed = reevaluate = false;
        waited = sinceRead = 0;

        Set<Kind> kinds = EnumSet.noneOf(Kind.class);
        counted.forEach((kind, setting) -> {
            if (setting.get()) kinds.add(kind);
        });
        if (kinds.contains(Kind.BED)) kinds.add(Kind.STRAW_BED);

        BaseAreas.Rules rules = new BaseAreas.Rules(kinds, requirement.get().groups, hideVillages.get(), hideStructures.get());

        List<Area> found = new ArrayList<>();
        hiddenVillages = hiddenStructures = ignoredPlaces = 0;
        for (Area area : BaseAreas.find(store.chunks.values(), rules, this::terrainOf)) {
            if (BaseAreas.isCloseTo(area, store.ignored, IGNORE_RANGE)) ignoredPlaces++;
            else if (area.hidden() == Hidden.VILLAGE) hiddenVillages++;
            else if (area.hidden() != null) hiddenStructures++;
            else found.add(area);
        }

        bases = found;
        sortByDistance();
        announce();
        version++;
    }

    private void sortByDistance() {
        bases.sort(Comparator.comparingDouble(this::distanceTo));
    }

    private Terrain terrainOf(Area area) {
        // Under a ceiling there is no surface to compare with
        if (mc.level.dimensionType().hasCeiling()) return Terrain.UNKNOWN;

        BlockPos point = area.point();
        ChunkHits hits = store.chunks.get(ChunkPos.pack(point));
        boolean loaded = isLoaded(point.getX(), point.getZ());
        if (loaded) {
            int ground = groundAround(point.getX(), point.getZ());
            if (ground != ChunkHits.NO_GROUND && ground != hits.ground) {
                hits.ground = ground;
                unsaved = true;
            }
        }
        if (hits.ground == ChunkHits.NO_GROUND) return Terrain.UNKNOWN;

        boolean covered = !loaded || mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, point.getX(), point.getZ()) > point.getY() + 4;
        if (point.getY() < hits.ground - 5 && covered) return Terrain.UNDERGROUND;
        if (point.getY() >= hits.ground + 20 && (!loaded || floats(point))) return Terrain.SKY;
        return Terrain.SURFACE;
    }

    private boolean isLoaded(int x, int z) {
        return mc.level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
    }

    /** The middle height of the terrain on two circles around the spot, far enough not to be the build itself. */
    private int groundAround(int x, int z) {
        int[] heights = new int[16];
        int count = 0;
        for (int i = 0; i < heights.length; i++) {
            double angle = i * Math.PI / 4;
            int distance = i < 8 ? 24 : 40;
            int sampleX = x + (int) Math.round(Math.cos(angle) * distance);
            int sampleZ = z + (int) Math.round(Math.sin(angle) * distance);
            if (isLoaded(sampleX, sampleZ)) heights[count++] = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, sampleX, sampleZ);
        }
        if (count == 0) return ChunkHits.NO_GROUND;

        Arrays.sort(heights, 0, count);
        return heights[count / 2];
    }

    /** Whether there is open air under the floor of the build. */
    private boolean floats(BlockPos point) {
        BlockPos.MutableBlockPos pos = point.mutable().move(0, -1, 0);
        for (int floor = 0; floor < 8 && !mc.level.getBlockState(pos).isAir(); floor++) pos.move(0, -1, 0);

        int air = 0;
        while (air < 10 && pos.getY() >= mc.level.getMinY() && mc.level.getBlockState(pos).isAir()) {
            air++;
            pos.move(0, -1, 0);
        }
        return air >= 10 || pos.getY() < mc.level.getMinY();
    }

    // Warning the user

    private void announce() {
        List<Area> fresh = new ArrayList<>();
        for (Area area : bases) {
            if (BaseAreas.isCloseTo(area, store.alerted, SAME_ALERT_RANGE)) continue;
            if (!isSettled(area.point())) {
                changed = true;
                continue;
            }
            store.alerted.add(area.point().asLong());
            fresh.add(area);
        }
        if (fresh.isEmpty()) return;

        unsaved = true;
        save();

        if (alertChat.get()) {
            fresh.stream().limit(CHAT_ALERTS).forEach(this::tellInChat);
            if (fresh.size() > CHAT_ALERTS) warning("%d more possible bases: see the Base Finder tab.", fresh.size() - CHAT_ALERTS);
        }
        if (alertOnScreen.get()) {
            banner = fresh.getFirst();
            bannerOthers = fresh.size() - 1;
            bannerUntil = System.currentTimeMillis() + bannerSeconds.get() * 1000L;
            mc.gui.toastManager().addToast(new VexoraToast.Builder(title).icon(Items.CHEST).text("Possible base found!").build());
        }
    }

    private boolean isSettled(BlockPos point) {
        for (int x = -SETTLE_CHUNKS; x <= SETTLE_CHUNKS; x++) {
            for (int z = -SETTLE_CHUNKS; z <= SETTLE_CHUNKS; z++) {
                if (pending.contains(ChunkPos.pack((point.getX() >> 4) + x, (point.getZ() >> 4) + z))) return false;
            }
        }
        return true;
    }

    private void tellInChat(Area area) {
        Path shownIn = file;
        BlockPos point = area.point();
        String where = area.terrain().title.isEmpty() ? "" : area.terrain().title + ", ";

        MutableComponent message = Component.empty()
            .append(Component.literal("POSSIBLE BASE ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
            .append(link(coordinates(point), "Go to this spot", ChatFormatting.WHITE, () -> goTo(area)))
            .append(Component.literal(" (" + where + Math.round(distanceTo(area)) + " blocks): " + contents(area) + " ").withStyle(ChatFormatting.RED))
            .append(link("[Ignore]", "Never report this place again", ChatFormatting.GRAY, () -> {
                // A line clicked after leaving that world must not mark the same spot in another
                if (Objects.equals(shownIn, file)) ignore(point);
            }));

        ChatUtils.sendMsg(message);
    }

    private static MutableComponent link(String text, String hover, ChatFormatting color, Runnable action) {
        return Component.literal(text).setStyle(Style.EMPTY
            .withColor(color)
            .applyFormat(ChatFormatting.UNDERLINE)
            .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover)))
            .withClickEvent(new RunnableClickEvent(action)));
    }

    public static String coordinates(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    // Drawing

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (bases.isEmpty()) return;

        Color line = color.get();
        fill.set(line).a(line.a / 10);
        mark.set(line).a(line.a / 3);

        for (int i = 0; i < Math.min(bases.size(), DRAWN); i++) {
            Area area = bases.get(i);
            BlockPos point = area.point();

            if (boxes.get()) {
                BlockPos min = area.min();
                BlockPos max = area.max();
                event.renderer.box(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1, fill, line, ShapeMode.Both, 0);
                event.renderer.box(point, mark, line, ShapeMode.Both, 0);
            }
            if (tracers.get() && i < POINTED_AT) {
                event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z,
                    point.getX() + 0.5, point.getY() + 0.5, point.getZ() + 0.5, line);
            }
        }

        if (highlight.get()) {
            LongArrayList blocks = bases.getFirst().blocks();
            for (int i = 0; i < Math.min(blocks.size(), HIGHLIGHTED); i++) {
                long packed = blocks.getLong(i);
                int x = BlockPos.getX(packed), y = BlockPos.getY(packed), z = BlockPos.getZ(packed);
                event.renderer.box(x, y, z, x + 1, y + 1, z + 1, fill, line, ShapeMode.Lines, 0);
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        TextRenderer text = TextRenderer.get();

        if (labels.get()) {
            for (int i = 0; i < Math.min(bases.size(), POINTED_AT); i++) {
                Area area = bases.get(i);
                BlockPos point = area.point();
                Vector3d pos = new Vector3d(point.getX() + 0.5, point.getY() + 1.8, point.getZ() + 0.5);
                if (!NametagUtils.to2D(pos, 1.2, false)) continue;

                NametagUtils.begin(pos, event.graphics);
                text.begin(event.graphics);
                String title = "Possible base";
                String distance = Math.round(distanceTo(area)) + " blocks";
                text.render(title, -text.getWidth(title, true) / 2, -text.getHeight(true), LABEL, true);
                text.render(distance, -text.getWidth(distance, true) / 2, 0, WHITE, true);
                text.end();
                NametagUtils.end(event.graphics);
            }
        }

        Area announced = banner();
        if (announced != null) drawBanner(event, text, announced);
    }

    private void drawBanner(Render2DEvent event, TextRenderer text, Area area) {
        String title = "POSSIBLE BASE  " + coordinates(area.point());
        StringJoiner detail = new StringJoiner("  |  ");
        detail.add(Math.round(distanceTo(area)) + " blocks");
        if (!area.terrain().title.isEmpty()) detail.add(area.terrain().title);
        detail.add(contents(area));
        if (bannerOthers > 0) detail.add(bannerOthers + " more");

        double screenWidth = mc.getWindow().getWidth();
        double top = mc.getWindow().getHeight() * 0.16;
        double pad = 12;

        text.begin(event.graphics, TITLE_SCALE, true, false);
        double titleWidth = text.getWidth(title, true);
        double titleHeight = text.getHeight(true);
        text.end();
        text.begin(event.graphics, 1, true, false);
        double detailWidth = text.getWidth(detail.toString(), true);
        double detailHeight = text.getHeight(true);
        text.end();

        double width = Math.max(titleWidth, detailWidth) + 2 * pad;
        double height = titleHeight + detailHeight + 2 * pad;
        double left = (screenWidth - width) / 2;

        Renderer2D.COLOR.begin();
        Renderer2D.COLOR.quad(left, top, width, height, BANNER);
        Renderer2D.COLOR.boxLines(left, top, width, height, BANNER_EDGE);
        Renderer2D.COLOR.render();

        text.begin(event.graphics, TITLE_SCALE);
        text.render(title, (screenWidth - titleWidth) / 2, top + pad, WHITE, true);
        text.end();
        text.begin(event.graphics);
        text.render(detail.toString(), (screenWidth - detailWidth) / 2, top + pad + titleHeight, PALE, true);
        text.end();
    }
}
