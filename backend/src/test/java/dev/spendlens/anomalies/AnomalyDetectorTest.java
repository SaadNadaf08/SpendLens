package dev.spendlens.anomalies;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static dev.spendlens.anomalies.AnomalyDetector.*;

class AnomalyDetectorTest {
    Entry entry(int day, String key, long amount, String category) {
        return new Entry(UUID.randomUUID(),LocalDate.of(2025,1,day),key,amount,true,category,true);
    }

    List<String> types(Entry... entries) {
        return new AnomalyDetector().detect(List.of(entries)).stream().map(Flag::type).toList();
    }

    @Test
    void duplicate() {
        Entry a = entry(1,"A",100,"Travel");
        assertThat(types(a,entry(2,"A",100,"Travel"))).containsExactly("POSSIBLE_DUPLICATE");
        assertThat(types(a,entry(3,"A",100,"Travel"))).isEmpty();
        assertThat(types(a,entry(1,"B",100,"Travel"))).isEmpty();
        assertThat(types(a,entry(1,"A",101,"Travel"))).isEmpty();
        assertThat(types(a,entry(1,"A",100,"Cash Withdrawal"))).isEmpty();
        assertThat(types(a,new Entry(UUID.randomUUID(),a.day(),"A",100,false,"Travel",true))).isEmpty();
    }

    @Test
    void firstMerchant() {
        Entry a = entry(1,"A",60000,"Travel");
        assertThat(types(a,entry(2,"B",200000,"Travel"))).containsExactly("NEW_MERCHANT_LARGE");
        assertThat(types(a,entry(2,"B",199999,"Travel"))).isEmpty();
        assertThat(types(a,entry(2,"A",200001,"Travel"))).isEmpty();
        assertThat(types(entry(1,"A",70000,"Travel"),entry(2,"B",210000,"Travel"))).isEmpty();
    }

    @Test
    void categoryThreshold() {
        Entry[] rows = new Entry[9];
        for (int i=0;i<8;i++) rows[i]=entry(1,"M"+i,30000,"Travel");
        rows[8]=entry(2,"A",50000,"Travel");
        assertThat(types(rows)).containsExactly("LARGE_FOR_CATEGORY");
        rows[8]=entry(2,"A",49999,"Travel");
        assertThat(types(rows)).isEmpty();
        rows[8]=entry(2,"A",50000,"Travel");
        rows[0]=entry(1,"M",100,"Food");
        assertThat(types(rows)).isEmpty();
        for (int i=0;i<8;i++) rows[i]=entry(1,"M"+i,i<4 ? 10000 : 30000,"Travel");
        rows[8]=entry(2,"A",64478,"Travel");
        assertThat(types(rows)).isEmpty();
        rows[8]=entry(2,"A",64479,"Travel");
        assertThat(types(rows)).containsExactly("LARGE_FOR_CATEGORY");
    }
}
