package dev.spawnerhunter;

import baritone.api.IBaritone;
import baritone.api.command.Command;
import baritone.api.command.ICommand;
import baritone.api.command.argument.IArgConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Replaces Baritone's "#mine". "#mine &lt;mob&gt; spawner" starts a spawner hunt; anything else goes to the
 * original command unchanged.
 */
final class SpawnerMineCommand extends Command {
    private final ICommand original;
    private final HunterProcess process;
    private final HunterConfig config;

    SpawnerMineCommand(IBaritone baritone, ICommand original, HunterProcess process, HunterConfig config) {
        super(baritone, "mine");
        this.original = original;
        this.process = process;
        this.config = config;
    }

    @Override
    public void execute(String label, IArgConsumer args) {
        String[] words = args.rawRest().trim().toLowerCase(Locale.ROOT).split("[\\s,]+");
        String last = words[words.length - 1];
        if (words.length < 2 || !(last.equals("spawner") || last.equals("spawners"))) {
            process.stop("Switching to Baritone's mine command."); // otherwise the hunt would outrank it
            original.execute(label, args);
            return;
        }
        String[] names = Arrays.copyOf(words, words.length - 1);
        List<String> targets = new ArrayList<>();
        // "cave spider" is one mob; "skeleton zombie" is two.
        String joined = mobId(String.join("_", names));
        if (joined != null) {
            targets.add(joined);
        } else {
            for (String name : names) {
                String id = mobId(name);
                if (id == null) {
                    logDirect("[SpawnerHunter] Unknown mob: " + name);
                    return;
                }
                targets.add(id);
            }
        }
        process.stop("Restarting.");
        config.targets = targets;
        config.save();
        process.start(config.globalRange, true);
    }

    /** The full entity id for a name such as "zombie", or null if there is no such entity. */
    private static String mobId(String name) {
        Identifier id = Identifier.tryParse(name);
        return id != null && BuiltInRegistries.ENTITY_TYPE.getOptional(id).isPresent() ? id.toString() : null;
    }

    @Override
    public Stream<String> tabComplete(String label, IArgConsumer args) {
        return original.tabComplete(label, args);
    }

    @Override
    public String getShortDesc() {
        return "Mine blocks, or hunt mob spawners";
    }

    @Override
    public List<String> getLongDesc() {
        List<String> lines = new ArrayList<>(original.getLongDesc());
        lines.add("> mine <mob> spawner - Finds and mines that mob's spawners.");
        return lines;
    }
}
