package dev.spectronomy.cuelib.scene;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.spectronomy.cuelib.mixin.PassengersPacketAccess;
import dev.spectronomy.cuelib.mixin.PlayerAccess;
import dev.spectronomy.cuelib.mixin.PlayerInfoPacketAccess;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * someone's skin sitting in for a player at a free place. it only exists in packets: the clients see a player, the
 * server has nothing to tick or save. its name is empty, so no nametag (cuelib clients hide even the empty one).
 */
final class Mannequin {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    final String place, skin;
    final int id;
    final UUID uuid;
    /** null until the skin lookup is done (or gave up), nobody sees it before that */
    @Nullable GameProfile profile;
    /** a real seat on the server, the mannequin rides it only on the clients */
    @Nullable Entity seat;
    final Set<UUID> shownTo = new HashSet<>();

    Mannequin(ServerLevel level, String scene, String place, String skin) {
        this.place = place;
        this.skin = skin;
        this.id = EntityType.MARKER.create(level).getId(); // a fresh id from the shared counter, the marker never gets added
        this.uuid = UUID.nameUUIDFromBytes(("cuelib mannequin " + scene + " " + place + " " + id).getBytes(StandardCharsets.UTF_8));
        lookup(level.getServer(), skin)
                .completeOnTimeout(Optional.empty(), 5, TimeUnit.SECONDS)
                .exceptionally(e -> Optional.empty())
                .thenAcceptAsync(found -> {
                    //? if >=1.21.9 {
                    /*GameProfile p = new GameProfile(uuid, "", found.map(GameProfile::properties).orElse(com.mojang.authlib.properties.PropertyMap.EMPTY));
                    *///?} else {
                    GameProfile p = new GameProfile(uuid, "");
                    found.ifPresent(f -> p.getProperties().putAll(f.getProperties()));
                    //?}
                    if (!p.getProperties().containsKey("textures")) LOG.warn("no skin found for {} (mannequin at {} in {}), it gets a default one", skin, place, scene);
                    profile = p;
                }, level.getServer());
    }

    /** the same lookup player heads use */
    private static java.util.concurrent.CompletableFuture<Optional<GameProfile>> lookup(net.minecraft.server.MinecraftServer server, String name) {
        //? if >=1.21.9 {
        /*return java.util.concurrent.CompletableFuture.supplyAsync(() -> server.services().profileResolver().fetchByName(name), net.minecraft.Util.backgroundExecutor());
        *///?} else if >=1.21 {
        return SkullBlockEntity.fetchGameProfile(name).copy(); // a copy, so the timeout doesn't spoil the shared cached one
        //?} else {
        /*// 1.20 calls back on the server thread, with the profile it was given when nothing turned up
        java.util.concurrent.CompletableFuture<Optional<GameProfile>> out = new java.util.concurrent.CompletableFuture<>();
        SkullBlockEntity.updateGameprofile(new GameProfile(null, name), p -> out.complete(Optional.of(p)));
        return out;
        *///?}
    }

    boolean ready() { return profile != null; }

    void show(ServerPlayer viewer, double x, double y, double z, float yaw, float pitch) {
        ClientboundPlayerInfoUpdatePacket info = new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER), List.of());
        ((PlayerInfoPacketAccess) info).cuelib$setEntries(List.of(new ClientboundPlayerInfoUpdatePacket.Entry(uuid, profile, false, 0, GameType.SURVIVAL, null, null)));
        viewer.connection.send(info);
        //? if >=1.21 {
        viewer.connection.send(new ClientboundAddEntityPacket(id, uuid, x, y, z, pitch, yaw, EntityType.PLAYER, 0, net.minecraft.world.phys.Vec3.ZERO, yaw));
        //?} else {
        /*// 1.20.1 adds players with a packet of their own (the client skips a player in AddEntity), and it can only be
        // made from bytes. the head turn comes separately too
        net.minecraft.network.FriendlyByteBuf b = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        b.writeVarInt(id).writeUUID(uuid);
        b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
        b.writeByte((int) (yaw * 256 / 360)); b.writeByte((int) (pitch * 256 / 360));
        viewer.connection.send(new net.minecraft.network.protocol.game.ClientboundAddPlayerPacket(b));
        net.minecraft.network.FriendlyByteBuf head = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        head.writeVarInt(id).writeByte((int) (yaw * 256 / 360));
        viewer.connection.send(new net.minecraft.network.protocol.game.ClientboundRotateHeadPacket(head));
        *///?}
        viewer.connection.send(new ClientboundSetEntityDataPacket(id, List.of(SynchedEntityData.DataValue.create(PlayerAccess.cuelib$skinParts(), (byte) 0x7F))));
        shownTo.add(viewer.getUUID());
        ride(viewer);
    }

    /** puts it on its seat. sent again every now and then, since the seat may reach the client after the mannequin */
    void ride(ServerPlayer viewer) {
        if (seat == null) return;
        ClientboundSetPassengersPacket p = new ClientboundSetPassengersPacket(seat);
        ((PassengersPacketAccess) p).cuelib$setPassengers(new int[]{id});
        viewer.connection.send(p);
    }

    void hide(ServerPlayer viewer) {
        if (!shownTo.remove(viewer.getUUID())) return;
        viewer.connection.send(new ClientboundRemoveEntitiesPacket(id));
        viewer.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(uuid)));
    }
}
