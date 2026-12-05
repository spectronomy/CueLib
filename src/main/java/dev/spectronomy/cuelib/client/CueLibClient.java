package dev.spectronomy.cuelib.client;

//? if fabric {
/*import dev.spectronomy.cuelib.Network;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/^** fabric's client entrypoint: a client listens for what the server sends (neoforge does this in Network) *^/
public final class CueLibClient implements net.fabricmc.api.ClientModInitializer {
    @Override
    public void onInitializeClient() {
        for (Network.ToClient<?> m : Network.TO_CLIENT) listen(m);
    }

    private static <T extends CustomPacketPayload> void listen(Network.ToClient<T> m) {
        //? if >=1.21 {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(m.type(), (v, ctx) -> m.onClient().accept(v));
        //?} else {
        /^net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(m.type().id(), (client, handler, buf, out) -> {
            T v = m.codec().decode(buf);
            client.execute(() -> m.onClient().accept(v)); // 1.20 hands it to us on the netty thread
        });
        ^///?}
    }
}
*///?}
