package dev.spectronomy.cuelib.scene;

import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.SceneDef;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * a structure file becomes a scene: its markers get read and taken out, the rest is what gets built.
 * reads the file's own data, so nothing has to be placed in a world to check a scene.
 */
public final class SceneLoader {
    /** blocks: the structure without its markers. fingerprint changes whenever what gets built changes */
    public record Loaded(SceneDef def, StructureTemplate blocks, int fingerprint) {}

    public static Loaded load(MinecraftServer server, ResourceLocation id) throws CueException {
        StructureTemplate template = server.getStructureManager().get(id).orElseThrow(() -> new CueException(
                "can't find structure " + id + ". put it in data/" + id.getNamespace() + "/structure/" + id.getPath()
                        + ".nbt, or save it in this world with a structure block or /cuelib export"));
        CompoundTag tag = template.save(new CompoundTag());
        ListTag kept = new ListTag();
        List<Markers.Placed> placed = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Tag t : list(tag, "entities")) {
            CompoundTag entry = (CompoundTag) t, nbt = compound(entry, "nbt");
            String name = nameOf(nbt, server.registryAccess());
            if (name == null || !name.contains(":")) { kept.add(entry); continue; }
            int before = problems.size();
            Markers.Marker m = Markers.parse(name, problems);
            if (m == null) {
                if (problems.size() == before) kept.add(entry); // just a named entity, like a pet in the scene
                continue;
            }
            String hold = m.words().get("hold");
            if (hold != null && !BuiltInRegistries.ITEM.containsKey(ResourceLocation.tryParse(hold)))
                problems.add("marker '" + name + "': there's no item " + hold);
            ListTag pos = list(entry, "pos");
            placed.add(new Markers.Placed(m, new Vec3(num(pos, 0), num(pos, 1), num(pos, 2)),
                    (float) num(list(nbt, "Rotation"), 0),
                    (float) num(list(compound(nbt, "Pose"), "Head"), 0))); // 0 when the stand has no head pose
        }
        SceneDef def = Markers.build(id, template.getSize(), placed, problems);
        tag.put("entities", kept);
        StructureTemplate blocks = new StructureTemplate();
        blocks.load(server.overworld().holderLookup(Registries.BLOCK), tag);
        return new Loaded(def, blocks, tag.hashCode());
    }

    /** the entity's custom name as plain text, or null */
    private static @Nullable String nameOf(CompoundTag nbt, HolderLookup.Provider registries) {
        Tag name = nbt.get("CustomName");
        if (name == null) return null;
        //? if >=1.21.5 {
        /*// a text component written out as nbt (a bare string is plain text too)
        return net.minecraft.network.chat.ComponentSerialization.CODEC.parse(registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), name)
                .result().map(Component::getString).orElse(null);
        *///?} else {
        if (!(name instanceof net.minecraft.nbt.StringTag)) return null;
        String raw = name.getAsString(); // json
        try {
            Component c = Component.Serializer.fromJson(raw, registries);
            return c == null ? raw : c.getString();
        } catch (RuntimeException e) {
            return raw; // hand-written nbt with a bare name
        }
        //?}
    }

    // nbt reads where a missing or odd value is just empty or 0 (the getters changed in 1.21.5, plain get didn't)
    private static ListTag list(CompoundTag t, String key) { return t.get(key) instanceof ListTag l ? l : new ListTag(); }

    private static CompoundTag compound(CompoundTag t, String key) { return t.get(key) instanceof CompoundTag c ? c : new CompoundTag(); }

    private static double num(ListTag l, int i) {
        //? if >=1.21.5 {
        /*return l.getDoubleOr(i, 0);
        *///?} else
        return i < l.size() && l.get(i) instanceof net.minecraft.nbt.NumericTag n ? n.getAsDouble() : 0;
    }

    private SceneLoader() {}
}
