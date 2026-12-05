package dev.spectronomy.cuelib.scene;

import dev.spectronomy.cuelib.api.Cue;
import dev.spectronomy.cuelib.api.CueEvents;
import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.SceneDef;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** all open scenes on this server, and the hooks the mixins call (login, logout, tick, damage, stop). */
public final class Scenes {
    /** scenes on the stage sit this far apart, so nobody in one can see into another */
    static final int SLOT_SPACING = 1024, STAGE_Y = 64;

    private static final Map<ResourceLocation, ActiveScene> OPEN = new LinkedHashMap<>();
    private static final Map<UUID, ActiveScene> BY_PLAYER = new HashMap<>();
    private static int now;

    static int now() { return now; }

    public static ActiveScene open(MinecraftServer server, ResourceLocation id) throws CueException {
        ActiveScene a = existing(id);
        if (a != null) return a;
        return add(build(server, SceneLoader.load(server, id)));
    }

    /** the scene on the stage, built into its slot first if the structure is new or changed */
    private static ActiveScene build(MinecraftServer server, SceneLoader.Loaded loaded) throws CueException {
        ResourceLocation id = loaded.def().id();
        ServerLevel stage = server.getLevel(Cue.STAGE);
        if (stage == null) throw new CueException("the cuelib:stage dimension is missing. is cuelib's own data pack turned off?");
        StageData data = StageData.get(server);
        StageData.Slot slot = data.slots.get(id);
        BlockPos origin;
        if (slot == null || slot.fingerprint() != loaded.fingerprint()) {
            // a new or changed scene gets a fresh empty slot: nothing to clear, the old build just stays out there
            slot = new StageData.Slot(data.nextSlot++, loaded.fingerprint());
            data.slots.put(id, slot);
            data.setDirty();
            origin = slotOrigin(slot.index());
            loaded.blocks().placeInWorld(stage, origin, origin, new StructurePlaceSettings(), stage.getRandom(), Block.UPDATE_CLIENTS);
        } else origin = slotOrigin(slot.index());
        return new ActiveScene(loaded.def(), stage, origin);
    }

    /**
     * reads the structure again (an edited file, or a fresh /cuelib export). an open scene gets rebuilt and everyone
     * in it moves over, keeping their places. returns the new scene, or null when it wasn't open
     */
    public static @Nullable ActiveScene reload(MinecraftServer server, ResourceLocation id) throws CueException {
        ActiveScene old = OPEN.get(id);
        if (old != null && old.level().dimension() != Cue.STAGE) throw new CueException("scene " + id + " was opened in place, there's no structure to reload");
        server.getStructureManager().remove(id); // forget the cached one, so the file gets read again
        SceneLoader.Loaded loaded = SceneLoader.load(server, id); // a broken file throws here and the old scene stays as it is
        if (old == null) return null;
        ActiveScene next = build(server, loaded);
        OPEN.put(id, next);
        old.handOver(next);
        CueEvents.closed(old);
        CueEvents.opened(next);
        return next;
    }

    public static ActiveScene openAt(ServerLevel level, BlockPos origin, SceneDef def) throws CueException {
        if (def.cameras().isEmpty()) throw new CueException("scene " + def.id() + " has no cameras");
        ActiveScene a = existing(def.id());
        return a != null ? a : add(new ActiveScene(def, level, origin));
    }

    private static @Nullable ActiveScene existing(ResourceLocation id) throws CueException {
        ActiveScene a = OPEN.get(id);
        if (a != null && !a.isOpen()) throw new CueException("scene " + id + " is still closing, try again in a moment");
        return a;
    }

    private static ActiveScene add(ActiveScene a) {
        OPEN.put(a.id(), a);
        CueEvents.opened(a);
        return a;
    }

    static BlockPos slotOrigin(int slot) { return new BlockPos(slot * SLOT_SPACING, STAGE_Y, 0); }

    public static @Nullable ActiveScene find(ResourceLocation id) { return OPEN.get(id); }

    public static @Nullable ActiveScene of(ServerPlayer p) { return BY_PLAYER.get(p.getUUID()); }

    public static Collection<ActiveScene> all() { return List.copyOf(OPEN.values()); }

    static void track(ServerPlayer p, ActiveScene a) { BY_PLAYER.put(p.getUUID(), a); }

    static void untrack(ServerPlayer p) { BY_PLAYER.remove(p.getUUID()); }

    // ---------------------------------------------------------------- the way back

    /** remembers where the player is now, unless an older spot is still waiting (they never made it back from it) */
    static void rememberReturn(ServerPlayer p) {
        StageData d = StageData.get(p.level().getServer());
        if (d.returns.putIfAbsent(p.getUUID(), new StageData.Return(p.level().dimension(), p.position(), p.getYRot(), p.getXRot())) == null) d.setDirty();
    }

    static void forgetReturn(ServerPlayer p) {
        StageData d = StageData.get(p.level().getServer());
        if (d.returns.remove(p.getUUID()) != null) d.setDirty();
    }

    /** off the seat (and the seat gone, if it's one of ours) and back where they were. nothing to do without a return spot */
    static void restore(ServerPlayer p) {
        Entity vehicle = p.getVehicle();
        if (vehicle != null && vehicle.getTags().contains(ActiveScene.SEAT_TAG)) {
            p.stopRiding();
            vehicle.discard();
        }
        StageData d = StageData.get(p.level().getServer());
        StageData.Return r = d.returns.remove(p.getUUID());
        if (r == null) return;
        d.setDirty();
        ServerLevel level = p.level().getServer().getLevel(r.level());
        if (level == null) { // their dimension is gone (a mod got removed): world spawn then
            level = p.level().getServer().overworld();
            Vec3 spawn = Vec3.atBottomCenterOf(level.getSharedSpawnPos());
            r = new StageData.Return(level.dimension(), spawn, 0, 0);
        }
        teleport(p, level, r.pos(), r.yaw(), r.pitch());
    }

    static void teleport(ServerPlayer p, ServerLevel level, Vec3 at, float yaw, float pitch) {
        //? if >=1.21.2 {
        /*p.teleportTo(level, at.x, at.y, at.z, java.util.Set.of(), yaw, pitch, true);
        *///?} else
        p.teleportTo(level, at.x, at.y, at.z, yaw, pitch);
    }

    // ---------------------------------------------------------------- hooks (mixins)

    public static void onTick(MinecraftServer server) {
        now++;
        for (ActiveScene a : new ArrayList<>(OPEN.values())) {
            a.tick();
            if (!a.isOpen() && a.isEmpty()) {
                OPEN.remove(a.id());
                CueEvents.closed(a);
            }
        }
    }

    /** someone who was in a scene when the server went down (or crashed) comes back where they were */
    public static void onLogin(ServerPlayer p) {
        if (!BY_PLAYER.containsKey(p.getUUID())) restore(p);
    }

    /** their way back stays saved, they come back there at the next login */
    public static void onLogout(ServerPlayer p) {
        ActiveScene a = BY_PLAYER.get(p.getUUID());
        if (a != null) a.drop(p, false);
    }

    /** a player held the skip key (the network thread hands it over to the server thread first) */
    public static void onSkip(ServerPlayer p) {
        ActiveScene a = BY_PLAYER.get(p.getUUID());
        if (a != null) a.skip(p);
    }

    /** nothing hurts a player in a scene, apart from things nothing can stop (/kill, the void) */
    public static boolean shielded(ServerPlayer p, DamageSource source) {
        return BY_PLAYER.containsKey(p.getUUID()) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    /**
     * players in a scene don't touch it: no breaking, placing, opening, hitting or using items. cuelib clients can't
     * anyway, this is for vanilla ones (and cheaters), so a lobby can't get wrecked
     */
    public static boolean handsOff(ServerPlayer p) { return BY_PLAYER.containsKey(p.getUUID()); }

    public static void onStop() {
        for (ActiveScene a : OPEN.values()) a.shutdown();
        OPEN.clear();
        BY_PLAYER.clear();
    }

    private Scenes() {}
}
