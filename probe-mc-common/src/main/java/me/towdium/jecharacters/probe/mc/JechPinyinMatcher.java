package me.towdium.jecharacters.probe.mc;

import me.towdium.jecharacters.probe.runtime.PinyinMatcher;
import me.towdium.jecharacters.utils.Match;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@link PinyinMatcher} implementation backed by JECh's live {@link Match} class.
 */
public final class JechPinyinMatcher implements PinyinMatcher {

    private final boolean available;

    public JechPinyinMatcher() {
        boolean ok;
        try {
            Class.forName("me.towdium.jecharacters.utils.Match", false, JechPinyinMatcher.class.getClassLoader());
            ok = Match.context != null;
        } catch (Throwable t) {
            ok = false;
        }
        this.available = ok;
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    @Override
    public boolean contains(String haystack, CharSequence query) {
        return Match.contains(haystack, query);
    }

    @Override
    public boolean contains(CharSequence a, CharSequence b) {
        return Match.contains(a, b);
    }

    @Override
    public boolean contains(CharSequence a, CharSequence b, boolean ignoreCase) {
        return Match.contains(a, b, ignoreCase);
    }

    @Override
    public boolean startsWith(String haystack, String prefix) {
        return Match.startsWith(haystack, prefix);
    }

    @Override
    public boolean startsWith(String haystack, String prefix, int offset) {
        return Match.startsWith(haystack, prefix, offset);
    }

    @Override
    public boolean matches(String haystack, String regex) {
        return Match.matches(haystack, regex);
    }

    @Override
    public Matcher matcher(Pattern pattern, CharSequence haystack) {
        return Match.matcher(pattern, haystack);
    }

    @Override
    public boolean equalsMatch(String haystack, Object other) {
        return Match.equals(haystack, other);
    }
}
