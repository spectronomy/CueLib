package dev.spectronomy.cuelib.scene;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * what cuelib keeps in the world save: which scene is built where on the stage, and where each player has to go
 * back to. the second part is what gets people out of the stage after a crash or a restart.
 */
final class StageData extends SavedData {
    record Slot(int index, int fingerprint) {}

    record Return(ResourceKey<Level> level, Vec3 pos, float yaw, float pitch) {}

    private static final Codec<Slot> SLOT = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("index").forGetter(Slot::index),
            Codec.INT.fieldOf("fingerprint").forGetter(Slot::fingerprint)).apply(i, Slot::new));
    private static final Codec<Return> RETURN = RecordCodecBuilder.create(i -> i.group(
            ResourceKey.codec(Registries.DIMENSION).fieldOf("level").forGetter(Return::level),
            Codec.DOUBLE.fieldOf("x").forGetter(r -> r.pos.x),
            Codec.DOUBLE.fieldOf("y").forGetter(r -> r.pos.y),
            Codec.DOUBLE.fieldOf("z").forGetter(r -> r.pos.z),
            Codec.FLOAT.fieldOf("yaw").forGetter(Return::yaw),
            Codec.FLOAT.fieldOf("pitch").forGetter(Return::pitch)).apply(i, (level, x, y, z, yaw, pitch) -> new Return(level, new Vec3(x, y, z), yaw, pitch)));
    // a codec works on every version: 1.21.5 saves through one, before that it goes through nbt by hand
    private static final Codec<StageData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("next_slot", 0).forGetter(d -> d.nextSlot),
            Codec.unboundedMap(ResourceLocation.CODEC, SLOT).optionalFieldOf("slots", Map.of()).forGetter(d -> d.slots),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, RETURN).optionalFieldOf("returns", Map.of()).forGetter(d -> d.returns)
    ).apply(i, StageData::new));

    final Map<ResourceLocation, Slot> slots = new HashMap<>();
    final Map<UUID, Return> returns = new HashMap<>();
    int nextSlot;

    StageData() {}

    private StageData(int nextSlot, Map<ResourceLocation, Slot> slots, Map<UUID, Return> returns) {
        this.nextSlot = nextSlot;
        this.slots.putAll(slots);
        this.returns.putAll(returns);
    }

    //? if >=1.21.5 {
    /*private static final net.minecraft.world.level.saveddata.SavedDataType<StageData> TYPE =
            new net.minecraft.world.level.saveddata.SavedDataType<>("cuelib", StageData::new, CODEC, null);

    static StageData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }
    *///?} else {
    static StageData get(MinecraftServer server) {
        //? if >=1.21 {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(StageData::new, (tag, registries) -> load(tag), null), "cuelib");
        //?} else
        /*return server.overworld().getDataStorage().computeIfAbsent(StageData::load, StageData::new, "cuelib");*/
    }

    @Override
    //? if >=1.21 {
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
    //?} else
    /*public CompoundTag save(CompoundTag tag) {*/
        return tag.merge((CompoundTag) CODEC.encodeStart(NbtOps.INSTANCE, this).result().orElseThrow()); // our own few numbers, they always encode
    }

    private static StageData load(CompoundTag tag) {
        // a broken entry (someone edited the file by hand) gets dropped, the rest still loads
        return CODEC.parse(NbtOps.INSTANCE, tag).resultOrPartial(e -> LogUtils.getLogger().warn("cuelib stage data: {}", e)).orElseGet(StageData::new);
    }
    //?}
}
