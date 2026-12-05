package dev.spectronomy.cuelib;

import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.CueLook;
import dev.spectronomy.cuelib.api.Ease;
import dev.spectronomy.cuelib.api.Shot;
import dev.spectronomy.cuelib.api.Transition;
import dev.spectronomy.cuelib.api.Weather;
import dev.spectronomy.cuelib.client.SceneView;
import dev.spectronomy.cuelib.scene.Scenes;
import net.minecraft.core.Holder;
import net.minecraft.network.FriendlyByteBuf;
//? if >=1.21 {
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * what goes over the wire, the same bytes on every loader and version. players without cuelib never get any of it:
 * they sit in the scene without the camera, see subtitles in the action bar and hear sounds the vanilla way.
 */
public final class Network {
    /**
     * the camera. PLAY: show this shot, elapsed ticks in already (wait: stay black until the world around the
     * camera has loaded, for players who just got teleported). STOP: give the player their own eyes back. FADE: fade
     * the screen to black (1) or back (0).
     */
    public record View(Op op, Shot shot, int elapsed, Transition transition, CueLook look, boolean waitForWorld, float black, int ticks)
            implements CustomPacketPayload {
        public enum Op { PLAY, STOP, FADE }

        private static final Shot NO_SHOT = Shot.still(CamPose.of(Vec3.ZERO, 0, 0));

        public static View play(Shot shot, int elapsed, Transition t, CueLook look, boolean waitForWorld) { return new View(Op.PLAY, shot, elapsed, t, look, waitForWorld, 0, 0); }

        public static View stop(Transition t) { return new View(Op.STOP, NO_SHOT, 0, t, CueLook.SCENE, false, 0, 0); }

        public static View fade(float black, int ticks) { return new View(Op.FADE, NO_SHOT, 0, Transition.CUT, CueLook.SCENE, false, black, ticks); }

        void write(FriendlyByteBuf b) {
            b.writeEnum(op);
            b.writeVarInt(shot.points().size());
            for (CamPose p : shot.points()) pose(b, p);
            b.writeVarInt(shot.ticks());
            b.writeEnum(shot.ease());
            b.writeBoolean(shot.pingPong());
            b.writeBoolean(shot.lookAt() != null);
            if (shot.lookAt() != null) {
                b.writeVarInt(shot.lookAt().entity());
                vec(b, shot.lookAt().point());
            }
            b.writeVarInt(shot.follow());
            b.writeFloat(shot.shake());
            b.writeVarInt(elapsed);
            b.writeEnum(transition.kind());
            b.writeVarInt(transition.ticks());
            b.writeEnum(transition.ease());
            b.writeBoolean(look.self());
            b.writeBoolean(look.chat());
            b.writeBoolean(look.bars());
            b.writeBoolean(waitForWorld);
            b.writeFloat(black);
            b.writeVarInt(ticks);
        }

        static View read(FriendlyByteBuf b) {
            Op op = b.readEnum(Op.class);
            int n = Math.min(b.readVarInt(), 4096);
            List<CamPose> points = new ArrayList<>();
            for (int i = 0; i < n; i++) points.add(pose(b));
            if (points.isEmpty()) points.add(NO_SHOT.first());
            int ticks = b.readVarInt();
            Ease ease = b.readEnum(Ease.class);
            boolean pingPong = b.readBoolean();
            Shot.Target lookAt = b.readBoolean() ? new Shot.Target(b.readVarInt(), vec(b)) : null;
            Shot shot = new Shot(points, ticks, ease, pingPong, lookAt, b.readVarInt(), Math.max(0, b.readFloat()));
            int elapsed = b.readVarInt();
            Transition t = new Transition(b.readEnum(Transition.Kind.class), b.readVarInt(), b.readEnum(Ease.class));
            CueLook look = new CueLook(b.readBoolean(), b.readBoolean(), b.readBoolean());
            return new View(op, shot, elapsed, t, look, b.readBoolean(), b.readFloat(), b.readVarInt());
        }

        private static void pose(FriendlyByteBuf b, CamPose p) {
            vec(b, p.pos());
            b.writeFloat(p.yaw());
            b.writeFloat(p.pitch());
            b.writeFloat(p.roll());
            b.writeFloat(p.fov());
        }

        private static CamPose pose(FriendlyByteBuf b) {
            return new CamPose(vec(b), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
        }

        // three doubles, the same bytes writeVec3 writes (1.20.1 has no writeVec3, 26.1 moved it)
        private static void vec(FriendlyByteBuf b, Vec3 v) { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); }

        private static Vec3 vec(FriendlyByteBuf b) { return new Vec3(b.readDouble(), b.readDouble(), b.readDouble()); }

        public static final Type<View> TYPE = new Type<>(CueLib.id("view"));
        public static final StreamCodec<FriendlyByteBuf, View> CODEC = CustomPacketPayload.codec(View::write, View::read);

        @Override public Type<View> type() { return TYPE; }
    }

    /** the scene's time of day (-1: the world's own) and weather (null: the world's own) */
    public record Env(long time, @Nullable Weather weather) implements CustomPacketPayload {
        public static final Env NONE = new Env(-1, null);
        public static final Type<Env> TYPE = new Type<>(CueLib.id("env"));
        public static final StreamCodec<FriendlyByteBuf, Env> CODEC = CustomPacketPayload.codec(
                (e, b) -> { b.writeVarLong(e.time + 1); b.writeVarInt(e.weather == null ? 0 : e.weather.ordinal() + 1); },
                b -> { long t = b.readVarLong() - 1; int w = b.readVarInt(); return new Env(t, w <= 0 || w > Weather.values().length ? null : Weather.values()[w - 1]); });

        @Override public Type<Env> type() { return TYPE; }
    }

    /** what everyone in the scene is doing, by entity id. replaces whatever the client had */
    public record Acts(Map<Integer, Act> acts) implements CustomPacketPayload {
        public static final Acts NONE = new Acts(Map.of());
        public static final Type<Acts> TYPE = new Type<>(CueLib.id("acts"));
        public static final StreamCodec<FriendlyByteBuf, Acts> CODEC = CustomPacketPayload.codec(
                (a, b) -> {
                    b.writeVarInt(a.acts.size());
                    a.acts.forEach((id, act) -> {
                        b.writeVarInt(id);
                        b.writeEnum(act.kind());
                        b.writeNullable(act.held(), FriendlyByteBuf::writeResourceLocation);
                    });
                },
                b -> {
                    Map<Integer, Act> acts = new HashMap<>();
                    for (int n = b.readVarInt(); n > 0; n--) acts.put(b.readVarInt(), new Act(b.readEnum(Act.Kind.class), b.readNullable(FriendlyByteBuf::readResourceLocation)));
                    return new Acts(acts);
                });

        @Override public Type<Acts> type() { return TYPE; }
    }

    /** a line at the bottom of the screen for some ticks; an empty one clears it */
    public record Subtitle(Component text, int ticks) implements CustomPacketPayload {
        public static final Type<Subtitle> TYPE = new Type<>(CueLib.id("subtitle"));
        //? if >=1.21 {
        public static final StreamCodec<RegistryFriendlyByteBuf, Subtitle> CODEC = CustomPacketPayload.codec(
                (s, b) -> { ComponentSerialization.TRUSTED_STREAM_CODEC.encode(b, s.text); b.writeVarInt(s.ticks); },
                b -> new Subtitle(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(b), b.readVarInt()));
        //?} else {
        /*public static final StreamCodec<FriendlyByteBuf, Subtitle> CODEC = CustomPacketPayload.codec(
                (s, b) -> { b.writeComponent(s.text); b.writeVarInt(s.ticks); },
                b -> new Subtitle(b.readComponent(), b.readVarInt()));
        *///?}

        @Override public Type<Subtitle> type() { return TYPE; }
    }

    /** a sound played as music or a voice over: no position, same loudness everywhere */
    public record Sound(ResourceLocation id, float volume, float pitch) implements CustomPacketPayload {
        public static final Type<Sound> TYPE = new Type<>(CueLib.id("sound"));
        public static final StreamCodec<FriendlyByteBuf, Sound> CODEC = CustomPacketPayload.codec(
                (s, b) -> { b.writeResourceLocation(s.id); b.writeFloat(s.volume); b.writeFloat(s.pitch); },
                b -> new Sound(b.readResourceLocation(), b.readFloat(), b.readFloat()));

        @Override public Type<Sound> type() { return TYPE; }
    }

    /** the scene's music: this track instead of the game's (null: back to the game's), faded in and out */
    public record Music(@Nullable ResourceLocation id, float volume) implements CustomPacketPayload {
        public static final Music NONE = new Music(null, 1);
        public static final Type<Music> TYPE = new Type<>(CueLib.id("music"));
        public static final StreamCodec<FriendlyByteBuf, Music> CODEC = CustomPacketPayload.codec(
                (m, b) -> { b.writeNullable(m.id, FriendlyByteBuf::writeResourceLocation); b.writeFloat(m.volume); },
                b -> new Music(b.readNullable(FriendlyByteBuf::readResourceLocation), b.readFloat()));

        @Override public Type<Music> type() { return TYPE; }
    }

    /** a cutscene that can be skipped is running (the client shows "hold to skip") or not */
    public record Skippable(boolean on) implements CustomPacketPayload {
        public static final Type<Skippable> TYPE = new Type<>(CueLib.id("skippable"));
        public static final StreamCodec<FriendlyByteBuf, Skippable> CODEC = CustomPacketPayload.codec((s, b) -> b.writeBoolean(s.on), b -> new Skippable(b.readBoolean()));

        @Override public Type<Skippable> type() { return TYPE; }
    }

    /** client to server: this player held the skip key long enough */
    public record Skip() implements CustomPacketPayload {
        public static final Type<Skip> TYPE = new Type<>(CueLib.id("skip"));
        public static final StreamCodec<FriendlyByteBuf, Skip> CODEC = StreamCodec.unit(new Skip());

        @Override public Type<Skip> type() { return TYPE; }
    }

    /** a message from the server: its type, how it's written, and what a client does with it */
    //? if >=1.21 {
    public record ToClient<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, Consumer<T> onClient) {}
    //?} else
    /*public record ToClient<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, StreamCodec<? super FriendlyByteBuf, T> codec, Consumer<T> onClient) {}*/

    /** all of them, for both loaders. lambdas on purpose: SceneView is a client class and must only load on a client */
    public static final List<ToClient<?>> TO_CLIENT = List.of(
            new ToClient<>(View.TYPE, View.CODEC, v -> SceneView.view(v)),
            new ToClient<>(Env.TYPE, Env.CODEC, v -> SceneView.env(v)),
            new ToClient<>(Acts.TYPE, Acts.CODEC, v -> SceneView.acts(v)),
            new ToClient<>(Subtitle.TYPE, Subtitle.CODEC, v -> SceneView.subtitle(v)),
            new ToClient<>(Sound.TYPE, Sound.CODEC, v -> SceneView.sound(v)),
            new ToClient<>(Music.TYPE, Music.CODEC, v -> SceneView.music(v)),
            new ToClient<>(Skippable.TYPE, Skippable.CODEC, v -> SceneView.skippable(v)));

    static void register() {
        //? if fabric && >=1.21 {
        /*for (ToClient<?> m : TO_CLIENT) fabricType(m);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playC2S().register(Skip.TYPE, Skip.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(Skip.TYPE, (v, ctx) -> Scenes.onSkip(ctx.player()));
        *///?} else if fabric {
        /*// 1.20: plain channels, and the handler runs on the netty thread
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(Skip.TYPE.id(),
                (server, player, handler, buf, out) -> server.execute(() -> Scenes.onSkip(player)));
        *///?} else if forge {
        /*CHANNEL.messageBuilder(ForgeMessage.class, 0, net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeVarInt(m.i()); encode(TO_CLIENT.get(m.i()), m.v(), b); })
                .decoder(b -> { int i = b.readVarInt(); return new ForgeMessage(i, TO_CLIENT.get(i).codec().decode(b)); })
                .consumerMainThread((m, ctx) -> { if (Platform.isClient()) onClient(TO_CLIENT.get(m.i()), m.v()); })
                .add();
        CHANNEL.messageBuilder(Skip.class, 1, net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER)
                .encoder((v, b) -> {}).decoder(b -> new Skip())
                .consumerMainThread((v, ctx) -> { if (ctx.get().getSender() != null) Scenes.onSkip(ctx.get().getSender()); })
                .add();
        *///?} else {
        net.neoforged.fml.ModLoadingContext.get().getActiveContainer().getEventBus().addListener(
                (net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e) -> {
                    var r = e.registrar("1").optional(); // vanilla players can still join
                    for (ToClient<?> m : TO_CLIENT) neoforge(r, m);
                    r.playToServer(Skip.TYPE, Skip.CODEC, (v, ctx) -> { if (ctx.player() instanceof ServerPlayer p) Scenes.onSkip(p); });
                });
        //?}
    }

    //? if fabric && >=1.21 {
    /*private static <T extends CustomPacketPayload> void fabricType(ToClient<T> m) {
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(m.type(), m.codec());
    }
    *///?} else if neoforge {
    private static <T extends CustomPacketPayload> void neoforge(net.neoforged.neoforge.network.registration.PayloadRegistrar r, ToClient<T> m) {
        r.playToClient(m.type(), m.codec(), (v, ctx) -> { if (Platform.isClient()) m.onClient().accept(v); });
    }
    //?}

    //? if forge {
    /*// forge 1.20: one channel, and a message to the client is its place in TO_CLIENT and then its own bytes
    private static final net.minecraftforge.network.simple.SimpleChannel CHANNEL = net.minecraftforge.network.NetworkRegistry.newSimpleChannel(
            CueLib.id("main"), () -> "1", net.minecraftforge.network.NetworkRegistry.acceptMissingOr("1"),
            net.minecraftforge.network.NetworkRegistry.acceptMissingOr("1")); // vanilla players can still join

    private record ForgeMessage(int i, CustomPacketPayload v) {}

    @SuppressWarnings("unchecked")
    private static <T extends CustomPacketPayload> void onClient(ToClient<T> m, CustomPacketPayload v) { m.onClient().accept((T) v); }
    *///?}

    //? if <1.21 {
    /*/^* where a message to the client sits in TO_CLIENT: 1.20.1 knows nothing about our payloads, so we look them up ^/
    private static int index(CustomPacketPayload v) {
        for (int i = 0; i < TO_CLIENT.size(); i++) if (TO_CLIENT.get(i).type().equals(v.type())) return i;
        throw new IllegalArgumentException("not a message to the client: " + v);
    }

    @SuppressWarnings("unchecked")
    private static <T extends CustomPacketPayload> void encode(ToClient<T> m, CustomPacketPayload v, FriendlyByteBuf b) { m.codec().encode(b, (T) v); }

    // just as much of the payload classes as this file uses (they came in 1.20.5), so the code above reads the same everywhere
    public interface CustomPacketPayload {
        Type<? extends CustomPacketPayload> type();

        record Type<T extends CustomPacketPayload>(ResourceLocation id) {}

        static <B extends FriendlyByteBuf, T extends CustomPacketPayload> StreamCodec<B, T> codec(java.util.function.BiConsumer<T, B> write, java.util.function.Function<B, T> read) {
            return new StreamCodec<>() {
                @Override public T decode(B b) { return read.apply(b); }
                @Override public void encode(B b, T v) { write.accept(v, b); }
            };
        }
    }

    public interface StreamCodec<B, T> {
        T decode(B b);

        void encode(B b, T v);

        static <B, T> StreamCodec<B, T> unit(T v) {
            return new StreamCodec<>() {
                @Override public T decode(B b) { return v; }
                @Override public void encode(B b, T t) {}
            };
        }
    }
    *///?}

    public static boolean hasCueLib(ServerPlayer p) { return canSend(p, View.TYPE); }

    public static void send(ServerPlayer p, CustomPacketPayload v) {
        if (!canSend(p, v.type())) return;
        //? if fabric && >=1.21 {
        /*net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, v);
        *///?} else if fabric {
        /*var b = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
        encode(TO_CLIENT.get(index(v)), v, b);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, v.type().id(), b);
        *///?} else if forge {
        /*CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new ForgeMessage(index(v), v));
        *///?} else {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, v);
        //?}
    }

    private static boolean canSend(ServerPlayer p, CustomPacketPayload.Type<?> type) {
        //? if fabric && >=1.21 {
        /*return net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, type);
        *///?} else if fabric {
        /*return net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, type.id());
        *///?} else if forge {
        /*return CHANNEL.isRemotePresent(p.connection.connection); // one channel for all of them
        *///?} else {
        return p.connection.hasChannel(type);
        //?}
    }

    /** client only, to the server */
    public static void sendToServer(CustomPacketPayload v) {
        //? if fabric && >=1.21 {
        /*net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(v);
        *///?} else if fabric {
        /*// shortcut: Skip is the only message to the server and it has no bytes. write them here once there's another one
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(v.type().id(), net.fabricmc.fabric.api.networking.v1.PacketByteBufs.empty());
        *///?} else if forge {
        /*CHANNEL.sendToServer(v);
        *///?} else if >=1.21.11 {
        /*net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(v); // the client half moved out
        *///?} else {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(v);
        //?}
    }
    /** a subtitle, or the action bar for players without cuelib */
    public static void subtitle(ServerPlayer p, Component text, int ticks) {
        if (hasCueLib(p)) send(p, new Subtitle(text, ticks));
        else p.connection.send(new ClientboundSetActionBarTextPacket(text));
    }

    /** a sound with no position, or for players without cuelib, played right at their head */
    public static void sound(ServerPlayer p, ResourceLocation id, float volume, float pitch) {
        if (hasCueLib(p)) send(p, new Sound(id, volume, pitch));
        else p.connection.send(new ClientboundSoundPacket(Holder.direct(SoundEvent.createVariableRangeEvent(id)), SoundSource.MASTER,
                p.getX(), p.getEyeY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }

    private Network() {}
}
