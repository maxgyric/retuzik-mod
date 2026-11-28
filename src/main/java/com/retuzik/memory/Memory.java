package com.retuzik.memory;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Памʼять Ретузіка.
 *  - Коротка: останні події (до 48) з часом і «предметом» (напр. тип моба). Не зберігається між сесіями.
 *  - Довга: лічильники для кожного типу події (скільки разів, коли вперше, коли востаннє) —
 *    повтори стискаються в число, тож памʼять не росте безмежно.
 *  - Перші рази («бачив кріпера», «вперше погодували») — окремий набір, з них складається журнал пригод
 *    (до 200 записів; найменш важливі витісняються першими).
 * Памʼять зберігається між сесіями й впливає на поведінку та репліки.
 */
public final class Memory {
    public record Recent(MemoryEvent type, String subject, long time) {}

    public static final class Counter {
        public int count;
        public long first;
        public long last;
    }

    public record JournalEntry(MemoryEvent type, String subject, long time) {}

    private static final int SHORT_CAP = 48;
    private static final int JOURNAL_CAP = 200;

    private final Deque<Recent> recent = new ArrayDeque<>();
    private final EnumMap<MemoryEvent, Counter> counters = new EnumMap<>(MemoryEvent.class);
    private final Set<String> firsts = new HashSet<>();
    private final List<JournalEntry> journal = new ArrayList<>();

    /** Записати подію. @return true, якщо це перший раз (для цього типу й предмета). */
    public boolean record(MemoryEvent type, String subject, long time) {
        return this.record(type, subject, time, type.importance >= 2);
    }

    /** toJournal — чи вартий перший раз запису в журнал пригод (напр. лише цінні знахідки). */
    public boolean record(MemoryEvent type, String subject, long time, boolean toJournal) {
        recent.addFirst(new Recent(type, subject, time));
        while (recent.size() > SHORT_CAP) recent.removeLast();

        Counter c = counters.computeIfAbsent(type, t -> new Counter());
        if (c.count == 0) c.first = time;
        c.count++;
        c.last = time;

        String key = type.key() + ":" + subject;
        boolean first = firsts.add(key);
        if (first && toJournal) {
            journal.add(new JournalEntry(type, subject, time));
            if (journal.size() > JOURNAL_CAP) this.trimJournal();
        }
        return first;
    }

    private void trimJournal() {
        // витісняємо найменш важливий із найстаріших
        int worst = 0;
        for (int i = 1; i < journal.size(); i++) {
            if (journal.get(i).type().importance < journal.get(worst).type().importance) worst = i;
        }
        journal.remove(worst);
    }

    public int count(MemoryEvent type) {
        Counter c = counters.get(type);
        return c == null ? 0 : c.count;
    }

    /** Чи була подія за останні ticks тіків (за короткою памʼяттю). */
    public boolean recentlyHappened(MemoryEvent type, long now, long ticks) {
        for (Recent r : recent) {
            if (now - r.time() > ticks) break;
            if (r.type() == type) return true;
        }
        return false;
    }

    public boolean hasFirst(MemoryEvent type, String subject) {
        return firsts.contains(type.key() + ":" + subject);
    }

    public long lastTime(MemoryEvent type) {
        Counter c = counters.get(type);
        return c == null ? -1 : c.last;
    }

    /** Додати запис у журнал без підрахунку (для подій, що вже враховані). */
    public void journalAdd(MemoryEvent type, String subject, long time) {
        journal.add(new JournalEntry(type, subject, time));
        if (journal.size() > JOURNAL_CAP) this.trimJournal();
    }

    public boolean hasFirstKey(String key) {
        return firsts.contains(key);
    }

    public int firstsCount() {
        return firsts.size();
    }

    public List<JournalEntry> journal() {
        return Collections.unmodifiableList(journal);
    }

    public Iterable<Recent> recent() {
        return recent;
    }

    // ------------------------------------------------------------ збереження
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("Version", 1);
        CompoundTag cnt = new CompoundTag();
        for (Map.Entry<MemoryEvent, Counter> e : counters.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putInt("n", e.getValue().count);
            c.putLong("first", e.getValue().first);
            c.putLong("last", e.getValue().last);
            cnt.put(e.getKey().key(), c);
        }
        t.put("Counters", cnt);
        ListTag f = new ListTag();
        for (String s : firsts) {
            CompoundTag x = new CompoundTag();
            x.putString("k", s);
            f.add(x);
        }
        t.put("Firsts", f);
        ListTag j = new ListTag();
        for (JournalEntry e : journal) {
            CompoundTag x = new CompoundTag();
            x.putString("type", e.type().key());
            x.putString("subject", e.subject());
            x.putLong("time", e.time());
            j.add(x);
        }
        t.put("Journal", j);
        return t;
    }

    public void load(CompoundTag t) {
        counters.clear();
        firsts.clear();
        journal.clear();
        recent.clear();
        CompoundTag cnt = t.getCompound("Counters");
        for (String k : cnt.getAllKeys()) {
            MemoryEvent ev = MemoryEvent.byKey(k);
            if (ev == null) continue; // невідомий тип зі старої версії — пропускаємо, а не падаємо
            CompoundTag c = cnt.getCompound(k);
            Counter counter = new Counter();
            counter.count = Math.max(0, c.getInt("n"));
            counter.first = c.getLong("first");
            counter.last = c.getLong("last");
            counters.put(ev, counter);
        }
        ListTag f = t.getList("Firsts", Tag.TAG_COMPOUND);
        for (int i = 0; i < f.size(); i++) firsts.add(f.getCompound(i).getString("k"));
        ListTag j = t.getList("Journal", Tag.TAG_COMPOUND);
        for (int i = 0; i < j.size() && i < JOURNAL_CAP; i++) {
            CompoundTag x = j.getCompound(i);
            MemoryEvent ev = MemoryEvent.byKey(x.getString("type"));
            if (ev != null) journal.add(new JournalEntry(ev, x.getString("subject"), x.getLong("time")));
        }
    }
}
