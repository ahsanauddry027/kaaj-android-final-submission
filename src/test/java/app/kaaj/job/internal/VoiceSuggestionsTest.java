package app.kaaj.job.internal;

import app.kaaj.job.Shift;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class VoiceSuggestionsTest {
    private final VoiceSuggestions suggestions = new VoiceSuggestions(
            new OccupationFinder(new JobDraftsTest.FakeTaxonomy(), Clock.systemUTC()));

    @Test
    void suggestsOnlyPositiveUnambiguousShifts() {
        assertThat(suggestions.from("I cannot work night shifts, but I want day shifts.").shift()).isEqualTo(Shift.DAY);
        assertThat(suggestions.from("রাতের শিফট চাই না").shift()).isNull();
        assertThat(suggestions.from("I can do night shift or day shift").shift()).isNull();
    }

    @Test
    void takesPayFromTheMonthlySentence() {
        assertThat(suggestions.from("I worked 2020-2023. I want eighteen thousand taka per month.").monthlyMinimum())
                .isEqualTo(18000);
        assertThat(suggestions.from("মাসে আঠারো হাজার টাকা চাই।").monthlyMinimum()).isEqualTo(18000);
        assertThat(suggestions.from("I earn 800 taka per day. A monthly contract would suit me.").monthlyMinimum()).isNull();
    }

    @Test
    void readsPayThatWhisperWritesWithoutTheUsualCurrencyWord() {
        assertThat(suggestions.from("My minimum monthly salary is 20,000 Bangladeshi taka.").monthlyMinimum())
                .isEqualTo(20000);
        assertThat(suggestions.from("I want 15,000 BDT per month.").monthlyMinimum()).isEqualTo(15000);
        assertThat(suggestions.from("My monthly salary should be 20,000.").monthlyMinimum()).isEqualTo(20000);
        assertThat(suggestions.from("Since 2019 my monthly salary is 15000.").monthlyMinimum()).isEqualTo(15000);
        assertThat(suggestions.from("I have worked monthly jobs since 2019.").monthlyMinimum()).isNull();
        assertThat(suggestions.from("My monthly salary was paid on time in 2021.").monthlyMinimum()).isNull();
    }
}
