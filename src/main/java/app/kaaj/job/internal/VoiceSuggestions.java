package app.kaaj.job.internal;

import app.kaaj.job.Shift;
import app.kaaj.shared.ScamPatterns;
import app.kaaj.shared.Term;
import app.kaaj.shared.WagePeriod;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
class VoiceSuggestions {
    record Draft(String transcript, Term occupation, Shift shift, Integer monthlyMinimum) {}

    private static final Map<String, String> THOUSANDS = Map.ofEntries(
            Map.entry("ten", "10"), Map.entry("fifteen", "15"), Map.entry("twenty", "20"),
            Map.entry("sixteen", "16"), Map.entry("eighteen", "18"), Map.entry("thirty", "30"),
            Map.entry("forty", "40"), Map.entry("fifty", "50"),
            Map.entry("twenty five", "25"), Map.entry("twenty-five", "25"),
            Map.entry("দশ", "10"), Map.entry("পনেরো", "15"), Map.entry("পনের", "15"),
            Map.entry("ষোল", "16"), Map.entry("ষোলো", "16"), Map.entry("আঠারো", "18"),
            Map.entry("বিশ", "20"), Map.entry("পঁচিশ", "25"), Map.entry("ত্রিশ", "30"),
            Map.entry("চল্লিশ", "40"), Map.entry("পঞ্চাশ", "50"));
    private static final Pattern MONTH = Pattern.compile("\\b(month|monthly)\\b|মাস|মাইনে");
    private static final Pattern OTHER_PERIOD = Pattern.compile("per (day|hour|week)|\\b(daily|hourly|weekly)\\b|দৈনিক|প্রতি ঘণ্টা|সাপ্তাহিক");
    private static final Pattern CLAUSE = Pattern.compile("[.!?;।,]|\\bbut\\b|কিন্তু");
    private static final Pattern NEGATED = Pattern.compile("\\b(?:no|not|never|avoid|cannot|can't|don't)\\b|(?:^|\\s)না(?:\\s|$)");
    private static final Map<Shift, Pattern> SHIFTS = Map.of(
            Shift.DAY, Pattern.compile("\\b(day|morning)[ -]+shifts?\\b|দিন(?:ের|ে)? শিফট|ডে শিফট|সকাল(?:ের|ে)? শিফট"),
            Shift.NIGHT, Pattern.compile("\\bnight[ -]+shifts?\\b|রাত(?:ের|ে)? শিফট|নাইট শিফট"),
            Shift.ROTATING, Pattern.compile("rotating shift|রোটেটিং শিফট"),
            Shift.FLEXIBLE, Pattern.compile("flexible shift|ফ্লেক্সিবল শিফট"));

    private final OccupationFinder occupations;

    VoiceSuggestions(OccupationFinder occupations) {
        this.occupations = occupations;
    }

    Draft from(String transcript) {
        String text = ScamPatterns.normalise(transcript).toLowerCase(Locale.ROOT);
        var shifts = EnumSet.noneOf(Shift.class);
        for (String clause : CLAUSE.split(text)) {
            if (!NEGATED.matcher(clause).find()) {
                SHIFTS.forEach((shift, pattern) -> {
                    if (pattern.matcher(clause).find()) shifts.add(shift);
                });
            }
        }
        var occupation = occupations.occupationIn(text).map(OccupationFinder.Match::term).orElse(null);
        return new Draft(transcript, occupation, shifts.size() == 1 ? shifts.iterator().next() : null, monthlyPay(text));
    }

    private static Integer monthlyPay(String text) {
        for (String sentence : text.split("(?<![0-9])\\.|\\.(?![0-9])|[!?;।]")) {
            if (MONTH.matcher(sentence).find() && !OTHER_PERIOD.matcher(sentence).find()) {
                Integer amount = amountIn(sentence);
                if (amount != null) return amount;
            }
        }
        return null;
    }

    private static Integer amountIn(String text) {
        for (var word : THOUSANDS.entrySet()) {
            text = text.replaceAll("(?<![\\p{L}\\p{M}])" + Pattern.quote(word.getKey()) + "(?=\\s+(?:thousand|হাজার))", word.getValue());
        }
        // Whisper can return “20,000 a month” without a currency word.
        text = text.replaceAll("(\\d[\\d,]*)\\s+(?=(?:a |per )?month\\b)", "$1 taka ");
        var facts = SentenceFacts.read(text);
        return facts.wagePeriod() == WagePeriod.MONTH && facts.wageMin() != null && facts.wageMin() > 0
                && facts.wageMin() <= 10_000_000 ? facts.wageMin() : null;
    }
}
