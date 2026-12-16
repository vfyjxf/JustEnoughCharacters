package me.towdium.jecharacters.probe.runtime;

import me.towdium.jecharacters.utils.Match;
import me.towdium.pinin.searchers.TreeSearcher;
import net.minecraft.client.searchtree.SuffixArray;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Instrumented drop-in replacement for Minecraft's {@link SuffixArray} constructed by
 * {@code ProbeClassTransformer} for {@code suffix} candidates.
 *
 * <p>Maintains both the vanilla {@link SuffixArray} and JECh's {@link TreeSearcher} so it can
 * measure exact pinyin deltas ({@code jechResults.size() > vanillaResults.size()}) and honor
 * active vs observe mode cleanly.
 */
public class ProbedSuffixArray<T> extends SuffixArray<T> {

    private final int probeId;
    private final TreeSearcher<T> tree;
    private volatile String sampleCjkKey = "";

    public ProbedSuffixArray(int probeId) {
        this.probeId = probeId;
        TreeSearcher<T> searcher = null;
        try {
            searcher = Match.searcher();
        } catch (Throwable ignored) {
        }
        this.tree = searcher;
    }

    @Override
    public void add(@NotNull T value, @NotNull String key) {
        super.add(value, key);
        if (tree != null) {
            tree.put(key, value);
        }
        if (sampleCjkKey.isEmpty() && ProbeRuntimeEngine.containsCjk(key)) {
            sampleCjkKey = key;
        }
    }

    @Override
    public void generate() {
        super.generate();
    }

    @Override
    public @NotNull List<T> search(String query) {
        List<T> vanilla = super.search(query);
        List<T> jech = (tree != null && query != null) ? tree.search(query) : vanilla;
        ProbeRuntimeEngine engine = ProbeRuntime.getEngine();
        engine.recordSuffixSearch(probeId, query, vanilla.size(), jech.size(), sampleCjkKey);
        return engine.shouldReturnJech(probeId) ? jech : vanilla;
    }
}
