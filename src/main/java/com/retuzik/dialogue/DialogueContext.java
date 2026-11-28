package com.retuzik.dialogue;

import com.retuzik.entity.Expression;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.memory.Memory;
import com.retuzik.mind.Mind;
import com.retuzik.mind.Relationship;
import org.jetbrains.annotations.Nullable;

/** Знімок стану на момент вибору репліки: усе, від чого можуть залежати умови. */
public record DialogueContext(
        RetuzikEntity cat,
        Mind mind,
        Memory memory,
        Expression expression,
        @Nullable Relationship relationship,
        @Nullable String playerName,
        long gameTime,
        long dayTime,
        boolean night,
        boolean raining,
        boolean thundering,
        String dimension,
        String biome,
        SpeechArgs args) {

    public float trust() {
        return relationship == null ? 0.3f : relationship.trust;
    }

    public float attachment() {
        return relationship == null ? 0f : relationship.attachment;
    }
}
