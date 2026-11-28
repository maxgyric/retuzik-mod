package com.retuzik.dialogue;

/** Одна репліка: текст (можна з {player}, {fed}, {petted}), вага для випадкового вибору, умови. */
public record DialogueLine(String text, float weight, Condition when) {}
