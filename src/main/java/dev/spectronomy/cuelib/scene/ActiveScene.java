package dev.spectronomy.cuelib.scene;

import dev.spectronomy.cuelib.Network;
import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.CueEvents;
import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.CueLook;
import dev.spectronomy.cuelib.api.CueScene;
import dev.spectronomy.cuelib.api.SceneDef;
import dev.spectronomy.cuelib.api.Shot;
import dev.spectronomy.cuelib.api.Transition;
import dev.spectronomy.cuelib.api.Weather;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** an open scene. Scenes keeps track of them and ticks them. */
public final class ActiveScene implements CueScene {
    /** marks our seats, so leftovers (after a crash) can be told apart from anyone else's entities */
    static final String SEAT_TAG = "cuelib.seat";
    /** seats made since the server started. a tagged one that isn't in here was left behind by a crash */
    private static final Set<Entity> LIVE_SEATS = Collections.newSetFromMap(new WeakHashMap<>());
    /** how long the picture takes to go black before a leaving player gets moved */
    static final int FADE_OUT = 12;
    /** how long a skipped cutscene takes to go black before the rest of it runs at once */
    static final int SKIP_FADE = 10;

    private final ResourceLocation id;
    private final SceneDef def;
    private final ServerLevel level;
    private final BlockPos origin;
    private final Vec3 base;
    private final Map<UUID, Member> members = new LinkedHashMap<>();
    private final Map<String, Act> placeActs = new HashMap<>();
    private final Map<String, Mannequin> mannequins = new LinkedHashMap<>();
    private Shot shot;
    private int shotStart;
    private CueLook look = CueLook.SCENE;
    private long time = -1;
    private @Nullable Weather weather;
    private Network.Music music = Network.Music.NONE;
    private boolean open = true, actsDirty;
    private @Nullable Run run;

    private static final class Member {
        String place;
        @Nullable Entity seat;
        int leaveAt = -1; // server tick when they get moved out, -1 while they stay
        @Nullable Shot own; // their own shot instead of the shared one
        int ownStart;
        @Nullable Act act; // over their place's act
        Member(String place) { this.place = place; }
    }

    /** a cutscene that's running */
    private static final class Run {
        final Cutscene.Def def;
        int next, waitUntil;
        boolean skipping;
        final Set<UUID> votes = new HashSet<>();
        Run(Cutscene.Def def) { this.def = def; }
    }

    ActiveScene(SceneDef def, ServerLevel level, BlockPos origin) {
        this.id = def.id();
        this.def = def;
        this.level = level;
        this.origin = origin;
        this.base = Vec3.atLowerCornerOf(origin);
        // "main" if there is one, otherwise whichever camera comes first
        this.shot = Shot.still(cameraPose(def.cameras().containsKey("main") ? "main" : def.cameras().keySet().iterator().next()));
        this.shotStart = Scenes.now();
        for (SceneDef.Place p : def.places().values())
            if (p.mannequin() != null) mannequins.put(p.name(), new Mannequin(level, id.toString(), p.name(), p.mannequin()));
    }

    @Override public ResourceLocation id() { return id; }
    @Override public SceneDef def() { return def; }
    @Override public ServerLevel level() { return level; }
    @Override public BlockPos origin() { return origin; }
    @Override public boolean isOpen() { return open; }
    @Override public Shot shot() { return shot; }
    @Override public CueLook look() { return look; }
    @Override public long time() { return time; }
    @Override public @Nullable Weather weather() { return weather; }
    @Override public @Nullable ResourceLocation cutscene() { return run == null ? null : run.def.id(); }

    // ---------------------------------------------------------------- who's in

    @Override
    public boolean join(ServerPlayer p) {
        Member m = members.get(p.getUUID());
        if (m != null && m.leaveAt < 0) return true; // already here
        String free = freePlaces().stream().findFirst().orElse(null);
        return free != null && join(p, free);
    }

    @Override
    public boolean join(ServerPlayer p, String placeName) {
        SceneDef.Place place = def.places().get(placeName);
        if (!open || place == null) return false;
        for (Map.Entry<UUID, Member> e : members.entrySet())
            if (e.getValue().place.equals(placeName) && !e.getKey().equals(p.getUUID())) return false;
        Member m = members.get(p.getUUID());
        actsDirty = true;
        if (m != null && m.leaveAt < 0) { // just changing places
            dropSeat(p, m);
            m.place = placeName;
            moveTo(p, m);
            return true;
        }
        if (m != null) dropSeat(p, m); // was on the way out, and now stays after all
        ActiveScene other = Scenes.of(p);
        if (other != null && other != this) other.drop(p, false); // straight from one scene into another
        else if (other == null) Scenes.rememberReturn(p);
        m = new Member(placeName);
        members.put(p.getUUID(), m);
        Scenes.track(p, this);
        moveTo(p, m);
        Network.send(p, Network.View.play(shot, Scenes.now() - shotStart, Transition.CUT, look, true));
        Network.send(p, env());
        if (music.id() != null) Network.send(p, music);
        if (run != null && run.def.skippable() && !run.skipping) Network.send(p, new Network.Skippable(true));
        CueEvents.joined(this, p);
        return true;
    }

    @Override
    public void leave(ServerPlayer p) {
        Member m = members.get(p.getUUID());
        if (m == null || m.leaveAt >= 0) return;
        m.leaveAt = Scenes.now() + FADE_OUT;
        Network.send(p, Network.View.fade(1, FADE_OUT));
    }

    @Override
    public void close() {
        open = false;
        if (run != null) {
            Run r = run;
            run = null;
            CueEvents.cutsceneEnded(this, r.def.id());
        }
        for (ServerPlayer p : players()) leave(p);
    }

    @Override
    public List<ServerPlayer> players() {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID u : members.keySet()) {
            ServerPlayer p = player(u);
            if (p != null) out.add(p);
        }
        return out;
    }

    /** the players who are here and staying, the ones who see what happens */
    List<ServerPlayer> viewers() {
        List<ServerPlayer> out = new ArrayList<>();
        for (Map.Entry<UUID, Member> e : members.entrySet()) {
            ServerPlayer p = e.getValue().leaveAt < 0 ? player(e.getKey()) : null;
            if (p != null) out.add(p);
        }
        return out;
    }

    private @Nullable ServerPlayer player(UUID u) { return level.getServer().getPlayerList().getPlayer(u); }

    private @Nullable Member present(ServerPlayer p) {
        Member m = members.get(p.getUUID());
        return m != null && m.leaveAt < 0 ? m : null;
    }

    @Override
    public @Nullable String placeOf(ServerPlayer p) {
        Member m = members.get(p.getUUID());
        return m == null ? null : m.place;
    }

    @Override
    public List<String> freePlaces() {
        List<String> free = new ArrayList<>(def.places().keySet());
        for (Member m : members.values()) free.remove(m.place);
        return free;
    }

    private boolean taken(String place) {
        for (Member m : members.values()) if (m.place.equals(place)) return true;
        return false;
    }

    boolean isEmpty() { return members.isEmpty(); }

    // ---------------------------------------------------------------- the camera

    @Override
    public void camera(String name, Transition transition) { show(Shot.still(cameraPose(name)), transition); }

    @Override
    public void show(Shot shot, Transition transition) { showAll(shot, transition, 0); }

    /** the shared shot, elapsed ticks in already (a skipped cutscene jumps to the end of a move) */
    void showAll(Shot shot, Transition transition, int elapsed) {
        this.shot = shot;
        this.shotStart = Scenes.now() - elapsed;
        Network.View v = Network.View.play(shot, elapsed, transition, look, false);
        for (ServerPlayer p : viewers()) if (members.get(p.getUUID()).own == null) Network.send(p, v);
    }

    @Override
    public void camera(ServerPlayer p, String name, Transition transition) { show(p, Shot.still(cameraPose(name)), transition); }

    @Override
    public void show(ServerPlayer p, Shot shot, Transition transition) {
        Member m = present(p);
        if (m == null) return;
        m.own = shot;
        m.ownStart = Scenes.now();
        Network.send(p, Network.View.play(shot, 0, transition, look, false));
    }

    @Override
    public void showShared(ServerPlayer p, Transition transition) {
        Member m = present(p);
        if (m == null || m.own == null) return;
        m.own = null;
        Network.send(p, Network.View.play(shot, Scenes.now() - shotStart, transition, look, false));
    }

    @Override
    public Shot shot(ServerPlayer p) {
        Member m = members.get(p.getUUID());
        return m != null && m.own != null ? m.own : shot;
    }

    @Override
    public void look(CueLook look) {
        this.look = look;
        for (ServerPlayer p : viewers()) { // the same shot again only changes the look
            Member m = members.get(p.getUUID());
            Network.send(p, m.own != null ? Network.View.play(m.own, Scenes.now() - m.ownStart, Transition.CUT, look, false)
                    : Network.View.play(shot, Scenes.now() - shotStart, Transition.CUT, look, false));
        }
    }

    @Override
    public void fade(float black, int ticks) { broadcast(Network.View.fade(black, ticks)); }

    @Override
    public CamPose cameraPose(String name) {
        CamPose c = def.cameras().get(name);
        if (c == null) throw new IllegalArgumentException("scene " + id + " has no camera '" + name + "' (it has " + String.join(", ", def.cameras().keySet()) + ")");
        return c.moved(base);
    }

    @Override
    public Vec3 placePos(String name) { return at(place(name)); }

    private SceneDef.Place place(String name) {
        SceneDef.Place p = def.places().get(name);
        if (p == null) throw new IllegalArgumentException("scene " + id + " has no place '" + name + "' (it has " + String.join(", ", def.places().keySet()) + ")");
        return p;
    }

    /** whoever is at the place (a player or the mannequin) to aim at, or just where their eyes would be */
    Shot.Target target(String placeName) {
        for (Map.Entry<UUID, Member> e : members.entrySet()) {
            ServerPlayer p = e.getValue().place.equals(placeName) ? player(e.getKey()) : null;
            if (p != null) return new Shot.Target(p.getId(), Vec3.ZERO);
        }
        Mannequin q = mannequins.get(placeName);
        if (q != null) return new Shot.Target(q.id, Vec3.ZERO);
        SceneDef.Place place = place(placeName);
        return new Shot.Target(-1, at(place).add(0, place.sit() ? 1.0 : Markers.EYES, 0));
    }

    private void broadcast(CustomPacketPayload v) {
        for (ServerPlayer p : viewers()) Network.send(p, v);
    }

    // ---------------------------------------------------------------- what it looks like

    @Override
    public void act(ServerPlayer p, @Nullable Act act) {
        Member m = members.get(p.getUUID());
        if (m == null) return;
        m.act = act;
        actsDirty = true;
    }

    @Override
    public void act(String placeName, Act act) {
        place(placeName);
        placeActs.put(placeName, act == null ? Act.NONE : act);
        actsDirty = true;
    }

    private Act placeAct(String placeName) { return placeActs.getOrDefault(placeName, def.places().get(placeName).act()); }

    /** everyone's act by entity id, the mannequins' too (even hidden ones, it's just a few bytes) */
    private Map<Integer, Act> acts() {
        Map<Integer, Act> out = new HashMap<>();
        for (Map.Entry<UUID, Member> e : members.entrySet()) {
            ServerPlayer p = player(e.getKey());
            Act a = e.getValue().act != null ? e.getValue().act : placeAct(e.getValue().place);
            if (p != null && !a.equals(Act.NONE)) out.put(p.getId(), a);
        }
        for (Mannequin q : mannequins.values()) {
            Act a = placeAct(q.place);
            if (!a.equals(Act.NONE)) out.put(q.id, a);
        }
        return out;
    }

    @Override
    public void mannequin(String placeName, @Nullable String skin) {
        place(placeName);
        Mannequin old = mannequins.remove(placeName);
        if (old != null) removeMannequin(old);
        if (skin != null) mannequins.put(placeName, new Mannequin(level, id.toString(), placeName, skin));
        actsDirty = true;
    }

    private void removeMannequin(Mannequin q) {
        for (UUID u : List.copyOf(q.shownTo)) {
            ServerPlayer p = player(u);
            if (p != null) q.hide(p);
        }
        if (q.seat != null) q.seat.discard();
    }

    @Override
    public void time(long time) {
        this.time = time < 0 ? -1 : Math.floorMod(time, 24000L);
        broadcast(env());
    }

    @Override
    public void weather(@Nullable Weather weather) {
        this.weather = weather;
        broadcast(env());
    }

    private Network.Env env() { return new Network.Env(time, weather); }

    @Override
    public void music(@Nullable ResourceLocation id, float volume) {
        Network.Music next = new Network.Music(id, Math.max(0, volume));
        if (next.equals(music)) return;
        music = next;
        broadcast(music);
    }

    @Override public @Nullable ResourceLocation music() { return music.id(); }

    // ---------------------------------------------------------------- cutscenes

    @Override
    public void play(ResourceLocation cutscene) throws CueException {
        Cutscene.Def d = Cutscene.load(level.getServer(), cutscene, def);
        if (run != null) CueEvents.cutsceneEnded(this, run.def.id()); // the old one is over too
        for (Member m : members.values()) m.own = null; // a cutscene is for everyone
        run = new Run(d);
        broadcast(new Network.Skippable(d.skippable()));
        tickCutscene(); // the first steps go out right away
    }

    private void tickCutscene() {
        Run r = run;
        if (r == null) return;
        // a step can replace the cutscene (a command playing another one) or close the scene, so check run each time
        while (run == r && r.next < r.def.steps().size() && Scenes.now() >= r.waitUntil) {
            int wait = r.def.steps().get(r.next++).run(this, r.skipping);
            if (!r.skipping) r.waitUntil = Scenes.now() + Math.max(0, wait);
        }
        if (run != r || r.next < r.def.steps().size() || Scenes.now() < r.waitUntil) return;
        run = null;
        broadcast(new Network.Skippable(false));
        if (r.skipping && !r.def.close()) fade(0, 20); // a closing scene stays black, leaving fades anyway
        CueEvents.cutsceneEnded(this, r.def.id());
        if (r.def.close()) close();
    }

    /** someone held the skip key. it skips once everyone who can (they have cuelib) wants it */
    void skip(ServerPlayer p) {
        Run r = run;
        if (r == null || !r.def.skippable() || r.skipping || present(p) == null) return;
        r.votes.add(p.getUUID());
        for (ServerPlayer v : viewers()) if (Network.hasCueLib(v) && !r.votes.contains(v.getUUID())) return;
        r.skipping = true;
        broadcast(new Network.Skippable(false));
        broadcast(new Network.Subtitle(Component.empty(), 0)); // a line from the skipped part shouldn't hang around after it
        fade(1, SKIP_FADE);
        r.waitUntil = Scenes.now() + SKIP_FADE; // then the rest runs in one go, under the black
    }

    /** a cutscene's "command" step, as the server at the scene's corner, or as each player in it */
    void runCommand(String command, boolean asPlayers) {
        MinecraftServer server = level.getServer();
        if (asPlayers) {
            for (ServerPlayer p : viewers())
                server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2).withSuppressedOutput(), command);
        } else {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withPosition(base).withSuppressedOutput(), command);
        }
    }

    // ---------------------------------------------------------------- keeping everyone in place

    private Vec3 at(SceneDef.Place place) { return base.add(place.pos()); }

    private void moveTo(ServerPlayer p, Member m) {
        SceneDef.Place place = def.places().get(m.place);
        Vec3 at = at(place);
        p.stopRiding();
        Scenes.teleport(p, level, at, place.yaw(), place.pitch());
        if (place.sit()) m.seat = seat(at, place.yaw()); // they climb on next tick, once the seat exists for their client too
    }

    private Entity seat(Vec3 at, float yaw) {
        // a block display with no block: draws nothing, and needs nothing registered, so vanilla players can join too
        // seats are saved with the chunk like any entity, so after a crash the old ones are still here. they go first
        for (Entity old : level.getEntities((Entity) null, new AABB(at, at).inflate(0.5), e -> e.getTags().contains(SEAT_TAG) && !LIVE_SEATS.contains(e)))
            old.discard();
        Display.BlockDisplay seat = EntityType.BLOCK_DISPLAY.create(level);
        seat.moveTo(at.x, at.y, at.z, yaw, 0);
        seat.addTag(SEAT_TAG);
        level.addFreshEntity(seat);
        LIVE_SEATS.add(seat);
        return seat;
    }

    void tick() {
        int now = Scenes.now();
        for (Map.Entry<UUID, Member> e : new ArrayList<>(members.entrySet())) {
            Member m = e.getValue();
            ServerPlayer p = player(e.getKey());
            if (p == null) continue; // logging out is handled by Scenes.onLogout
            if (m.leaveAt >= 0) {
                if (now >= m.leaveAt) drop(p, true);
                continue;
            }
            if (p.level() != level || p.isRemoved()) { // someone else took them away (a portal, /tp to another dimension)
                Scenes.forgetReturn(p);
                drop(p, false);
                Network.send(p, Network.View.stop(Transition.CUT));
                continue;
            }
            SceneDef.Place place = def.places().get(m.place);
            Vec3 at = at(place);
            if (place.sit()) {
                if (m.seat == null || m.seat.isRemoved()) m.seat = seat(at, place.yaw());
                if (p.getVehicle() != m.seat) {
                    if (p.position().distanceToSqr(at) > 4) Scenes.teleport(p, level, at, place.yaw(), place.pitch());
                    else p.startRiding(m.seat, true);
                }
            } else if (p.position().distanceToSqr(at) > 0.25) {
                Scenes.teleport(p, level, at, place.yaw(), place.pitch());
            }
        }
        tickMannequins();
        tickCutscene();
        if (actsDirty) {
            actsDirty = false;
            broadcast(new Network.Acts(acts()));
        }
    }

    /** shows each mannequin to whoever doesn't see it yet, while its place is free, and hides it once it's taken */
    private void tickMannequins() {
        if (mannequins.isEmpty()) return;
        List<ServerPlayer> viewers = viewers();
        boolean ride = Scenes.now() % 10 == 0;
        for (Mannequin q : mannequins.values()) {
            SceneDef.Place place = def.places().get(q.place);
            Vec3 at = at(place);
            if (place.sit() && (q.seat == null || q.seat.isRemoved())) q.seat = seat(at, place.yaw());
            boolean free = !taken(q.place);
            for (ServerPlayer v : viewers) {
                boolean shown = q.shownTo.contains(v.getUUID());
                if (free && !shown && q.ready()) q.show(v, at.x, at.y, at.z, place.yaw(), place.pitch());
                else if (!free && shown) q.hide(v);
                else if (shown && ride) q.ride(v);
            }
        }
    }

    /** takes the player out. back: to where they were before, with their own view fading in once they're there */
    void drop(ServerPlayer p, boolean back) {
        Member m = members.remove(p.getUUID());
        if (m == null) return;
        Scenes.untrack(p);
        dropSeat(p, m);
        for (Mannequin q : mannequins.values()) q.hide(p);
        Network.send(p, Network.Acts.NONE);
        Network.send(p, Network.Env.NONE);
        if (music.id() != null) Network.send(p, Network.Music.NONE);
        if (run != null) Network.send(p, new Network.Skippable(false));
        actsDirty = true;
        if (back) {
            Scenes.restore(p);
            Network.send(p, Network.View.stop(Transition.fade(24)));
        }
        CueEvents.left(this, p);
    }

    private static void dropSeat(ServerPlayer p, Member m) {
        if (m.seat == null) return;
        if (p.getVehicle() == m.seat) p.stopRiding();
        m.seat.discard();
        m.seat = null;
    }

    /** /cuelib reload: everyone moves on into the rebuilt scene, at the same places where those still exist */
    void handOver(ActiveScene next) {
        open = false;
        if (run != null) {
            Run r = run;
            run = null;
            CueEvents.cutsceneEnded(this, r.def.id());
        } else next.look = look; // a cutscene's look ends with it, so the new scene starts with its own

        next.time = time;
        next.weather = weather;
        next.music = music;
        placeActs.forEach((place, act) -> { if (next.def.places().containsKey(place)) next.placeActs.put(place, act); });
        for (ServerPlayer p : players()) {
            Member m = members.get(p.getUUID());
            boolean moved = m.leaveAt < 0 && (next.def.places().containsKey(m.place) ? next.join(p, m.place) : next.join(p));
            if (!moved) drop(p, true); // no room for them anymore (or they were leaving anyway)
            else next.members.get(p.getUUID()).act = m.act;
        }
        next.actsDirty = true;
        shutdown();
    }

    /** the server is stopping: no seats left behind in the save, the players' way back stays in StageData */
    void shutdown() {
        for (ServerPlayer p : players()) dropSeat(p, members.get(p.getUUID()));
        for (Member m : members.values()) if (m.seat != null) m.seat.discard();
        for (Mannequin q : mannequins.values()) if (q.seat != null) q.seat.discard();
        members.clear();
    }
}
