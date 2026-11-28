package com.retuzik.registry;

import com.retuzik.RetuzikMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Звуки Ретузіка (ТЗ п. 25): нявкання й мурчання з записів авторки (assets/retuzik/sounds/cat/).
 * Нявкання підняте на кілька півтонів і вкорочене — звучить як кошеня; «трель» — муркотіння,
 * що переходить у тонке «мяу». Тон кожної події задано в sounds.json, а ще він залежить від настрою
 * (RetuzikEntity#playVoice). Замінити звуки можна ресурспаком з тими самими шляхами.
 */
public final class ModSounds {
    public enum Kind { MEOW, CONTENT, DISPLEASED, FEAR, PAIN, JOY, SURPRISE, SLEEP, EAT, WARN, HELP, PET;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, RetuzikMod.MOD_ID);
    private static final Map<Kind, DeferredHolder<SoundEvent, SoundEvent>> EVENTS = new EnumMap<>(Kind.class);

    static {
        for (Kind k : Kind.values()) {
            EVENTS.put(k, SOUNDS.register("cat." + k.key(), () -> SoundEvent.createVariableRangeEvent(RetuzikMod.id("cat." + k.key()))));
        }
    }

    private ModSounds() {}

    public static SoundEvent get(Kind k) {
        return EVENTS.get(k).get();
    }

    /** До якого звуку пасує категорія репліки (null — без звуку). */
    public static Kind forCategory(String cat) {
        if (cat.startsWith("hurt") || cat.startsWith("death")) return Kind.PAIN;
        if (cat.startsWith("fear") || cat.startsWith("swim.scared") || cat.startsWith("dark.scared") || cat.startsWith("hide.")
                || cat.startsWith("first.mob") || cat.startsWith("weather.thunder")) return Kind.FEAR;
        if (cat.startsWith("danger") || cat.startsWith("prep.") || cat.startsWith("player_low_health")) return Kind.WARN;
        if (cat.startsWith("faint.warn") || cat.startsWith("hungry") || cat.startsWith("sleep.no_bed") || cat.startsWith("fail")) return Kind.HELP;
        if (cat.startsWith("thanks") || cat.startsWith("petted") || cat.startsWith("bed.") || cat.startsWith("apology.accepted")
                || cat.startsWith("offended.forgive")) return Kind.CONTENT;
        if (cat.startsWith("refuse") || cat.startsWith("offended") || cat.startsWith("talk.annoyed") || cat.startsWith("mood.irritated")) return Kind.DISPLEASED;
        if (cat.startsWith("skill.up") || cat.startsWith("plan.done") || cat.startsWith("fight.win") || cat.startsWith("boss.")
                && cat.contains("victory") || cat.startsWith("player.reunion") || cat.startsWith("mood.joy")) return Kind.JOY;
        if (cat.startsWith("item.first") || cat.startsWith("biome.first") || cat.startsWith("structure.first") || cat.startsWith("dim.first")
                || cat.startsWith("end.")) return Kind.SURPRISE;
        if (cat.startsWith("greeting") || cat.startsWith("order.accept") || cat.startsWith("talk") || cat.startsWith("chatter")) return Kind.MEOW;
        return null;
    }
}
